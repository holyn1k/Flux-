package com.flux.shared.max

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import com.flux.shared.AndroidSharedStorageHolder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.Socket
import java.net.URI
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.Inflater
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedTrustManager
import javax.net.ssl.X509TrustManager

/**
 * Routes MAX sockets, media uploads, WebRTC calls, and file downloads directly over
 * a physical non-VPN network (Wi-Fi / Cellular / Ethernet) whenever VPN bypass is enabled.
 * Uses live ConnectivityManager.NetworkCallback tracking (Android 10-15 safe) AND
 * ConnectivityManager.bindProcessToNetwork so native WebRTC/MediaPlayer/Coil also bypass VPN.
 */
internal object MaxNetworkRouter {
    @Volatile
    var vpnBypassEnabled: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            strictVpnLockdownUntilMs = 0L
            directBypassFailedUntilMs = 0L
            lastWorkingDirectNetwork = null
            ensureCallbacksRegistered()
            applyProcessNetworkBinding()
        }

    @Volatile
    var legacyConnectionMode: Boolean = false

    @Volatile
    private var strictVpnLockdownUntilMs: Long = 0L

    @Volatile
    private var directBypassFailedUntilMs: Long = 0L

    @Volatile
    private var lastWorkingDirectNetwork: Network? = null

    @Volatile
    var onDefaultNetworkChanged: (() -> Unit)? = null

    private val isStrictVpnLockdown: Boolean
        get() = strictVpnLockdownUntilMs > System.currentTimeMillis()

    private val isDirectBypassCoolingDown: Boolean
        get() = directBypassFailedUntilMs > System.currentTimeMillis()

    private val callbacksRegistered = AtomicBoolean(false)
    private val directNetworks = ConcurrentHashMap<Network, NetworkCapabilities>()
    private val vpnNetworks = ConcurrentHashMap<Network, NetworkCapabilities>()
    private val dnsExecutor = Executors.newCachedThreadPool()

    private fun connectivityManager(): ConnectivityManager? = runCatching {
        AndroidSharedStorageHolder.appContext?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    }.getOrNull()

    fun ensureCallbacksRegistered() {
        if (callbacksRegistered.get()) return
        val cm = connectivityManager() ?: return
        if (!callbacksRegistered.compareAndSet(false, true)) return

        // Seed from existing networks if available
        runCatching {
            @Suppress("DEPRECATION")
            cm.allNetworks.forEach { net ->
                val caps = cm.getNetworkCapabilities(net) ?: return@forEach
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    vpnNetworks[net] = caps
                } else if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                ) {
                    directNetworks[net] = caps
                }
            }
        }

        fun registerDirectCallback(request: NetworkRequest) {
            runCatching {
                cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull()
                        if (caps != null && !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                            directNetworks[network] = caps
                        }
                        // Only clear OS lockdown flag when VPN is NOT active; while always-on VPN lockdown
                        // is enforced by Android, secondary Wi-Fi/cell onAvailable events must NOT reset it.
                        if (vpnNetworks.isEmpty()) {
                            strictVpnLockdownUntilMs = 0L
                        }
                    }

                    override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                        if (!networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                            networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                        ) {
                            directNetworks[network] = networkCapabilities
                        } else {
                            directNetworks.remove(network)
                        }
                    }

                    override fun onLost(network: Network) {
                        directNetworks.remove(network)
                        if (lastWorkingDirectNetwork == network) {
                            lastWorkingDirectNetwork = null
                        }
                    }
                })
            }
        }

        // Live tracking of physical non-VPN networks (Wi-Fi / Cellular / Ethernet)
        // without requiring NET_CAPABILITY_VALIDATED, which VPNs often suppress on cellular.
        registerDirectCallback(
            NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()
        )

        // Live tracking of active VPN transports
        runCatching {
            val vpnReq = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()
            cm.registerNetworkCallback(vpnReq, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val wasEmpty = vpnNetworks.isEmpty()
                    val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull()
                    if (caps != null) vpnNetworks[network] = caps
                    if (wasEmpty) {
                        applyProcessNetworkBinding()
                    }
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    vpnNetworks[network] = networkCapabilities
                }

                override fun onLost(network: Network) {
                    vpnNetworks.remove(network)
                    if (vpnNetworks.isEmpty()) {
                        strictVpnLockdownUntilMs = 0L
                        directBypassFailedUntilMs = 0L
                        applyProcessNetworkBinding()
                    }
                }
            })
        }

        // Only gently nudge engine when a new default network becomes available AND engine is disconnected.
        // Never evict active connection pools or kill working sockets!
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    runCatching { onDefaultNetworkChanged?.invoke() }
                }
            })
        }

        applyProcessNetworkBinding()
    }

    fun isVpnActive(): Boolean {
        ensureCallbacksRegistered()
        if (vpnNetworks.isNotEmpty()) return true
        val cm = connectivityManager() ?: return false
        return runCatching {
            val active = cm.activeNetwork
            val activeCaps = active?.let { cm.getNetworkCapabilities(it) }
            if (activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) return@runCatching true
            @Suppress("DEPRECATION")
            cm.allNetworks.any { net ->
                cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }
        }.getOrDefault(false)
    }

    fun findActiveVpnNetwork(): Network? {
        ensureCallbacksRegistered()
        vpnNetworks.keys.firstOrNull()?.let { return it }
        val cm = connectivityManager() ?: return null
        return runCatching {
            val active = cm.activeNetwork
            if (active != null && cm.getNetworkCapabilities(active)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) {
                return@runCatching active
            }
            @Suppress("DEPRECATION")
            cm.allNetworks.firstOrNull { net ->
                cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }
        }.getOrNull()
    }

    fun findAllDirectNonVpnNetworks(): List<Network> {
        ensureCallbacksRegistered()
        if (!vpnBypassEnabled || isStrictVpnLockdown || isDirectBypassCoolingDown) return emptyList()
        val cm = connectivityManager() ?: return emptyList()
        return runCatching {
            val pool = LinkedHashMap<Network, NetworkCapabilities>()
            directNetworks.forEach { (net, caps) -> pool[net] = caps }
            @Suppress("DEPRECATION")
            cm.allNetworks.forEach { net ->
                val caps = cm.getNetworkCapabilities(net) ?: return@forEach
                val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                val notVpn = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                if (hasInternet && notVpn) {
                    pool[net] = caps
                }
            }
            val proven = lastWorkingDirectNetwork
            val candidates = pool.entries.mapNotNull { (net, caps) ->
                val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                val notVpn = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                if (!hasInternet || !notVpn) return@mapNotNull null
                val provenBonus = if (net == proven) -20 else 0
                val priority = when {
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> 0
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> 1
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> 2
                    else -> 3
                }
                val validatedBonus = if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) 0 else 5
                Triple(provenBonus + priority + validatedBonus, net, caps)
            }.sortedBy { it.first }
            candidates.map { it.second }
        }.getOrDefault(emptyList())
    }

    fun findDirectNonVpnNetwork(): Network? = findAllDirectNonVpnNetworks().firstOrNull()

    fun markWorkingDirectNetwork(network: Network) {
        lastWorkingDirectNetwork = network
        strictVpnLockdownUntilMs = 0L
        directBypassFailedUntilMs = 0L
    }

    /**
     * Keep process-level network unbound (null) so OS DNS, non-MAX services, and cellular handoffs
     * never stall; MAX sockets, WebSockets, and OkHttp clients bind per-socket to physical non-VPN
     * networks with automatic multi-interface fallback.
     */
    fun applyProcessNetworkBinding() {
        val cm = connectivityManager() ?: return
        runCatching {
            if (cm.boundNetworkForProcess != null) {
                cm.bindProcessToNetwork(null)
            }
        }
    }

    fun resetCooldowns() {
        strictVpnLockdownUntilMs = 0L
        directBypassFailedUntilMs = 0L
        lastWorkingDirectNetwork = null
        ensureCallbacksRegistered()
        applyProcessNetworkBinding()
    }

    fun reportDirectNetworkBlockedByOs(err: Throwable?) {
        val msg = err?.message?.lowercase().orEmpty()
        val isHardOsBlock = err is SecurityException ||
            msg.contains("eperm") ||
            msg.contains("eacces") ||
            msg.contains("operation not permitted") ||
            msg.contains("permission denied")
        if (isHardOsBlock) {
            strictVpnLockdownUntilMs = System.currentTimeMillis() + 15 * 60_000L
        } else {
            // Direct bypass timed out or unreachable over cellular/VPN: back off for 5 minutes
            // so normal system routing connects immediately with zero delay.
            directBypassFailedUntilMs = System.currentTimeMillis() + 5 * 60_000L
        }
        lastWorkingDirectNetwork = null
        applyProcessNetworkBinding()
    }

    fun routeLabel(): String {
        if (legacyConnectionMode) {
            return "Старый протокол (1.1 / 1.2) • api.oneme.ru"
        }
        val vpnOn = isVpnActive()
        val cm = connectivityManager()
        val directNet = lastWorkingDirectNetwork?.takeIf { directNetworks.containsKey(it) }
            ?: findDirectNonVpnNetwork()
        return when {
            vpnOn && vpnBypassEnabled && isStrictVpnLockdown ->
                "VPN активен • Включён режим «Без VPN блокировать» в ОС"
            vpnOn && vpnBypassEnabled && directNet != null -> {
                val caps = directNetworks[directNet] ?: cm?.getNetworkCapabilities(directNet)
                val medium = when {
                    caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
                    caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Мобильная сеть"
                    caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "Ethernet"
                    else -> "Прямой канал"
                }
                "VPN активен • Обход через $medium"
            }
            vpnOn && vpnBypassEnabled -> "VPN активен • Прямой шлюз (поиск сети…)"
            vpnOn -> "VPN активен • Обход выключен"
            else -> "Прямое соединение MAX"
        }
    }

    fun resolveHost(hostname: String, network: Network?): List<InetAddress> {
        // Use standard OS DNS (InetAddress.getAllByName) for system route so Android handles
        // Wi-Fi, 4G/5G, IPv6/NAT64, and VPN resolvers natively, just like v1.1/v1.2.
        val resolved = runCatching {
            val future = dnsExecutor.submit<List<InetAddress>> {
                runCatching {
                    if (network != null) network.getAllByName(hostname).toList()
                    else InetAddress.getAllByName(hostname).toList()
                }.getOrDefault(emptyList())
            }
            try {
                future.get(3_000L, TimeUnit.MILLISECONDS)
            } catch (_: Throwable) {
                future.cancel(true)
                emptyList()
            }
        }.getOrDefault(emptyList())

        val extraIps = when (hostname.lowercase()) {
            MaxEndpoints.TCP_HOST, MaxEndpoints.ALT_TCP_HOST -> MaxEndpoints.TCP_FALLBACK_IPS
            "ws-api.oneme.ru" -> MaxEndpoints.WS_FALLBACK_IPS
            else -> emptyList()
        }
        val combined = LinkedHashMap<String, InetAddress>()
        // Always prefer live OS/carrier DNS results (IPv4 then IPv6/NAT64).
        // Only fall back to hardcoded IPs when DNS returned nothing so we never waste connect budget on stale IPs.
        resolved.filterIsInstance<Inet4Address>().forEach { addr ->
            addr.hostAddress?.let { combined[it] = addr }
        }
        resolved.filterNot { it is Inet4Address }.forEach { addr ->
            addr.hostAddress?.let { combined.putIfAbsent(it, addr) }
        }
        if (combined.isEmpty()) {
            extraIps.forEach { ip ->
                runCatching { InetAddress.getByName(ip) }.getOrNull()?.let { addr ->
                    addr.hostAddress?.let { combined.putIfAbsent(it, addr) }
                }
            }
        }
        return combined.values.toList()
    }
}

private class MaxNetworkBoundDns(private val boundNetwork: Network?) : okhttp3.Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        if (MaxNetworkRouter.legacyConnectionMode) {
            return okhttp3.Dns.SYSTEM.lookup(hostname)
        }
        if (boundNetwork == null) {
            val sys = runCatching { okhttp3.Dns.SYSTEM.lookup(hostname) }.getOrDefault(emptyList())
            if (sys.isNotEmpty()) {
                val ipv4 = sys.filterIsInstance<Inet4Address>()
                val other = sys.filterNot { it is Inet4Address }
                return ipv4 + other
            }
        }
        val list = MaxNetworkRouter.resolveHost(hostname, boundNetwork)
        return list.ifEmpty { okhttp3.Dns.SYSTEM.lookup(hostname) }
    }
}

internal object MaxTlsTrust {
    val trustManager: X509TrustManager by lazy { buildCompositeTrustManager() }
    val sslContext: SSLContext by lazy {
        SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(trustManager), SecureRandom())
        }
    }
    val socketFactory: SSLSocketFactory by lazy { sslContext.socketFactory }

    private fun buildCompositeTrustManager(): X509TrustManager {
        val defaultTmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
            init(null as KeyStore?)
        }
        val systemTm = defaultTmf.trustManagers.filterIsInstance<X509TrustManager>().first()

        val customTm = runCatching {
            val cf = CertificateFactory.getInstance("X.509")
            val cert = cf.generateCertificate(MaxEndpoints.russianTrustedRootCaPem().byteInputStream())
            val ks = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
                load(null, null)
                setCertificateEntry("russian_trusted_root_ca_2022", cert)
            }
            TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
                init(ks)
            }.trustManagers.filterIsInstance<X509TrustManager>().first()
        }.getOrNull() ?: return systemTm

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val sysExt = systemTm as? X509ExtendedTrustManager
            val customExt = customTm as? X509ExtendedTrustManager
            return object : X509ExtendedTrustManager() {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                    systemTm.checkClientTrusted(chain, authType)
                }

                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?, socket: Socket?) {
                    if (sysExt != null) sysExt.checkClientTrusted(chain, authType, socket)
                    else systemTm.checkClientTrusted(chain, authType)
                }

                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?, engine: SSLEngine?) {
                    if (sysExt != null) sysExt.checkClientTrusted(chain, authType, engine)
                    else systemTm.checkClientTrusted(chain, authType)
                }

                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                    try {
                        systemTm.checkServerTrusted(chain, authType)
                    } catch (sysErr: CertificateException) {
                        try {
                            customTm.checkServerTrusted(chain, authType)
                        } catch (_: CertificateException) {
                            throw sysErr
                        }
                    }
                }

                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?, socket: Socket?) {
                    try {
                        if (sysExt != null) sysExt.checkServerTrusted(chain, authType, socket)
                        else systemTm.checkServerTrusted(chain, authType)
                    } catch (sysErr: CertificateException) {
                        try {
                            if (customExt != null) customExt.checkServerTrusted(chain, authType, socket)
                            else customTm.checkServerTrusted(chain, authType)
                        } catch (_: CertificateException) {
                            throw sysErr
                        }
                    }
                }

                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?, engine: SSLEngine?) {
                    try {
                        if (sysExt != null) sysExt.checkServerTrusted(chain, authType, engine)
                        else systemTm.checkServerTrusted(chain, authType)
                    } catch (sysErr: CertificateException) {
                        try {
                            if (customExt != null) customExt.checkServerTrusted(chain, authType, engine)
                            else customTm.checkServerTrusted(chain, authType)
                        } catch (_: CertificateException) {
                            throw sysErr
                        }
                    }
                }

                override fun getAcceptedIssuers(): Array<X509Certificate> =
                    systemTm.acceptedIssuers + customTm.acceptedIssuers
            }
        }

        return object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                systemTm.checkClientTrusted(chain, authType)
            }

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                try {
                    systemTm.checkServerTrusted(chain, authType)
                } catch (sysErr: CertificateException) {
                    try {
                        customTm.checkServerTrusted(chain, authType)
                    } catch (_: CertificateException) {
                        throw sysErr
                    }
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> =
                systemTm.acceptedIssuers + customTm.acceptedIssuers
        }
    }
}

private object SharedOkHttp {
    private val defaultWsClient: OkHttpClient = OkHttpClient.Builder()
        .dns(MaxNetworkBoundDns(null))
        .sslSocketFactory(MaxTlsTrust.socketFactory, MaxTlsTrust.trustManager)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        // NOTE: Do NOT set OkHttp RFC6455 .pingInterval()! MAX WebSocket servers use
        // application-level opcode=1 PING frames (like web.max.ru) and do not always reply
        // to WS control pings, causing OkHttp to drop healthy sockets every 20-40s.
        .retryOnConnectionFailure(true)
        .build()

    private val defaultHttpClient: OkHttpClient = OkHttpClient.Builder()
        .dns(MaxNetworkBoundDns(null))
        .sslSocketFactory(MaxTlsTrust.socketFactory, MaxTlsTrust.trustManager)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val directWsClientCache = ConcurrentHashMap<Network, OkHttpClient>()
    private val directHttpClientCache = ConcurrentHashMap<Network, OkHttpClient>()

    fun wsClientsForCurrentRoute(): List<Pair<Network?, OkHttpClient>> {
        if (MaxNetworkRouter.legacyConnectionMode) {
            return listOf(null to defaultWsClient)
        }
        val list = mutableListOf<Pair<Network?, OkHttpClient>>()
        if (MaxNetworkRouter.vpnBypassEnabled && MaxNetworkRouter.isVpnActive()) {
            MaxNetworkRouter.findAllDirectNonVpnNetworks().take(1).forEach { directNet ->
                val cached = directWsClientCache.computeIfAbsent(directNet) { net ->
                    defaultWsClient.newBuilder()
                        .connectTimeout(4, TimeUnit.SECONDS)
                        .socketFactory(net.socketFactory)
                        .dns(MaxNetworkBoundDns(net))
                        .proxy(Proxy.NO_PROXY)
                        .build()
                }
                list.add(directNet to cached)
            }
        }
        list.add(null to defaultWsClient)
        return list
    }

    fun wsClientForCurrentRoute(): OkHttpClient = wsClientsForCurrentRoute().first().second

    fun httpClientsForCurrentRoute(): List<Pair<Network?, OkHttpClient>> {
        if (MaxNetworkRouter.legacyConnectionMode) {
            return listOf(null to defaultHttpClient)
        }
        val list = mutableListOf<Pair<Network?, OkHttpClient>>()
        if (MaxNetworkRouter.vpnBypassEnabled && MaxNetworkRouter.isVpnActive()) {
            MaxNetworkRouter.findAllDirectNonVpnNetworks().take(1).forEach { directNet ->
                val cached = directHttpClientCache.computeIfAbsent(directNet) { net ->
                    defaultHttpClient.newBuilder()
                        .connectTimeout(6, TimeUnit.SECONDS)
                        .socketFactory(net.socketFactory)
                        .dns(MaxNetworkBoundDns(net))
                        .proxy(Proxy.NO_PROXY)
                        .build()
                }
                list.add(directNet to cached)
            }
        }
        list.add(null to defaultHttpClient)
        return list
    }

    // Use standard defaultHttpClient for Coil images/general HTTP so image loading never stalls on VPN bypass
    fun httpClientForCurrentRoute(): OkHttpClient = defaultHttpClient
}

fun platformMaxOkHttpClient(): OkHttpClient = SharedOkHttp.httpClientForCurrentRoute()

actual class PlatformWebSocket actual constructor() {
    @Volatile
    private var webSocket: WebSocket? = null
    private val connectGen = AtomicInteger(0)
    @Volatile
    private var closedManually = false

    actual fun connect(url: String, origin: String, userAgent: String, listener: MaxWebSocketListener) {
        close()
        closedManually = false
        val myGen = connectGen.incrementAndGet()
        val request = Request.Builder()
            .url(url)
            .header("Origin", origin)
            .header("User-Agent", userAgent)
            .build()

        val routeCandidates = SharedOkHttp.wsClientsForCurrentRoute()
        fun attemptConnect(index: Int) {
            if (closedManually || connectGen.get() != myGen || index >= routeCandidates.size) return
            val (boundNet, client) = routeCandidates[index]
            var opened = false
            webSocket = client.newWebSocket(request, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (closedManually || connectGen.get() != myGen) {
                        runCatching { webSocket.close(1000, "stale") }
                        return
                    }
                    opened = true
                    if (boundNet != null) MaxNetworkRouter.markWorkingDirectNetwork(boundNet)
                    listener.onOpen()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (closedManually || connectGen.get() != myGen) return
                    listener.onMessage(text)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (closedManually || connectGen.get() != myGen) return
                    listener.onClosed(reason.ifBlank { "code=$code" })
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(code, reason)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (closedManually || connectGen.get() != myGen) return
                    if (!opened) {
                        if (boundNet != null && MaxNetworkRouter.isVpnActive()) {
                            MaxNetworkRouter.reportDirectNetworkBlockedByOs(t)
                        }
                        if (index + 1 < routeCandidates.size) {
                            attemptConnect(index + 1)
                            return
                        }
                    }
                    listener.onFailure(t.message ?: t::class.simpleName ?: "WebSocket error")
                }
            })
        }
        attemptConnect(0)
    }

    actual fun send(text: String): Boolean {
        return webSocket?.send(text) ?: false
    }

    actual fun close() {
        closedManually = true
        connectGen.incrementAndGet()
        val prev = webSocket
        webSocket = null
        runCatching { prev?.close(1000, "client close") }
    }
}

actual class PlatformBinarySocket actual constructor() {
    private class BinarySession(
        val listener: MaxBinarySocketListener
    ) {
        @Volatile
        var closedByClient: Boolean = false

        @Volatile
        var rawPendingSocket: Socket? = null

        @Volatile
        var sslSocket: SSLSocket? = null

        @Volatile
        var outputStream: OutputStream? = null

        val writeExecutor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "max-bin-writer").apply { isDaemon = true }
        }

        var readerJob: Job? = null

        fun closeQuietly() {
            closedByClient = true
            readerJob?.cancel()
            readerJob = null
            val out = outputStream
            val sock = sslSocket
            val raw = rawPendingSocket
            outputStream = null
            sslSocket = null
            rawPendingSocket = null
            runCatching { writeExecutor.shutdownNow() }
            Thread({
                runCatching { out?.close() }
                runCatching { sock?.close() }
                if (raw !== sock) runCatching { raw?.close() }
            }, "max-bin-closer").apply { isDaemon = true }.start()
        }
    }

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        if (MaxPacketCodec.platformBinaryFallbackDecoder == null) {
            MaxPacketCodec.platformBinaryFallbackDecoder = { bytes, compFlag ->
                decodeWithZlibFallback(bytes, compFlag)
            }
        }
    }

    @Volatile
    private var currentSession: BinarySession? = null

    actual fun connect(host: String, port: Int, listener: MaxBinarySocketListener) {
        close()
        val session = BinarySession(listener)
        currentSession = session

        session.readerJob = ioScope.launch {
            var socket: SSLSocket? = null
            try {
                socket = openTlsSocket(host, port, session)
                if (session.closedByClient || currentSession !== session) {
                    runCatching { socket.close() }
                    return@launch
                }

                session.rawPendingSocket = null
                session.sslSocket = socket
                session.outputStream = socket.outputStream
                listener.onOpen()

                val dis = DataInputStream(BufferedInputStream(socket.inputStream, 16 * 1024))
                val headerBuf = ByteArray(MaxPacketCodec.BINARY_HEADER_SIZE)
                var consecutiveReadTimeouts = 0

                while (!session.closedByClient && currentSession === session && !socket.isClosed) {
                    var headerRead = 0
                    while (headerRead < headerBuf.size) {
                        try {
                            val n = dis.read(headerBuf, headerRead, headerBuf.size - headerRead)
                            if (n < 0) throw EOFException("EOF")
                            headerRead += n
                            consecutiveReadTimeouts = 0
                        } catch (ste: java.net.SocketTimeoutException) {
                            // Only tolerate idle timeout between frames (headerRead == 0) so we never desync a partial frame.
                            if (headerRead == 0) {
                                consecutiveReadTimeouts++
                                if (consecutiveReadTimeouts < 2 && !session.closedByClient && currentSession === session && !socket.isClosed) {
                                    continue
                                }
                            }
                            throw ste
                        }
                    }
                    val header = MaxPacketCodec.decodeBinaryHeader(headerBuf)
                    if (header == null) {
                        if (!session.closedByClient && currentSession === session) {
                            listener.onFailure("Некорректный заголовок пакета MAX")
                        }
                        break
                    }
                    val payloadBuf = ByteArray(header.payloadLength)
                    if (header.payloadLength > 0) {
                        dis.readFully(payloadBuf)
                    }
                    val payloadObj = MaxPacketCodec.decodeBinaryPayload(payloadBuf, header.compFlag)
                        ?: kotlinx.serialization.json.JsonObject(emptyMap())
                    if (!session.closedByClient && currentSession === session) {
                        listener.onFrame(
                            MaxFrame(
                                ver = header.ver,
                                cmd = header.cmd,
                                seq = header.seq,
                                opcode = header.opcode,
                                payload = payloadObj
                            )
                        )
                    }
                }
                if (!session.closedByClient && currentSession === session) {
                    listener.onClosed("EOF")
                }
            } catch (_: EOFException) {
                if (!session.closedByClient && currentSession === session) {
                    listener.onClosed("EOF")
                }
            } catch (t: Throwable) {
                if (!session.closedByClient && currentSession === session) {
                    listener.onFailure(t.message ?: t::class.simpleName ?: "TLS TCP error")
                }
            } finally {
                runCatching { socket?.close() }
                if (session.sslSocket === socket) {
                    session.sslSocket = null
                    session.outputStream = null
                }
            }
        }
    }

    private fun openTlsSocket(host: String, port: Int, session: BinarySession): SSLSocket {
        val factory = MaxTlsTrust.socketFactory
        val rawSocket = openTcpWithFallback(host, port, session)
        if (session.closedByClient || currentSession !== session) {
            runCatching { rawSocket.close() }
            throw IOException("Соединение отменено")
        }
        val ssl = (factory.createSocket(rawSocket, host, port, true) as SSLSocket).apply {
            tcpNoDelay = true
            keepAlive = true
            soTimeout = 15_000
            runCatching {
                val params = sslParameters
                params.serverNames = listOf(SNIHostName(host))
                params.endpointIdentificationAlgorithm = "HTTPS"
                sslParameters = params
            }
        }
        session.rawPendingSocket = ssl
        try {
            ssl.startHandshake()
            // Keep blocking stream with TCP keepalive; application-level 25s PING heartbeat
            // detects dead sockets cleanly without false idle SocketTimeoutException drops.
            runCatching { rawSocket.soTimeout = 0 }
            ssl.soTimeout = 0
            return ssl
        } catch (t: Throwable) {
            runCatching { ssl.close() }
            runCatching { rawSocket.close() }
            throw t
        }
    }

    private fun openTcpWithFallback(host: String, port: Int, session: BinarySession): Socket {
        fun checkNotCancelled() {
            if (session.closedByClient || currentSession !== session) {
                throw IOException("Соединение отменено")
            }
        }

        fun connectDirectSystemHost(connectTimeoutMs: Int): Socket {
            checkNotCancelled()
            val s = Socket()
            session.rawPendingSocket = s
            try {
                s.tcpNoDelay = true
                s.keepAlive = true
                s.soTimeout = 12_000
                s.connect(InetSocketAddress(host, port), connectTimeoutMs)
                return s
            } catch (t: Throwable) {
                runCatching { s.close() }
                throw t
            }
        }

        if (MaxNetworkRouter.legacyConnectionMode) {
            // Classic 1.1 / 1.2 direct system socket: native OS DNS & routing, zero VPN bypass or IP shuffling.
            return connectDirectSystemHost(connectTimeoutMs = 8_000)
        }
        var lastError: Throwable? = null

        // 1. Optional fast direct bypass attempt ONLY when VPN is actually active and not cooling down.
        val vpnActive = MaxNetworkRouter.vpnBypassEnabled && MaxNetworkRouter.isVpnActive()
        val directNet = if (vpnActive) MaxNetworkRouter.findDirectNonVpnNetwork() else null
        if (directNet != null) {
            checkNotCancelled()
            val directAddr = MaxNetworkRouter.resolveHost(host, directNet).firstOrNull()
            if (directAddr != null) {
                var candidate: Socket? = null
                try {
                    candidate = directNet.socketFactory.createSocket().apply {
                        tcpNoDelay = true
                        keepAlive = true
                        soTimeout = 10_000
                    }
                    session.rawPendingSocket = candidate
                    candidate.connect(InetSocketAddress(directAddr, port), 2_500)
                    MaxNetworkRouter.markWorkingDirectNetwork(directNet)
                    return candidate
                } catch (t: Throwable) {
                    runCatching { candidate?.close() }
                    lastError = t
                    MaxNetworkRouter.reportDirectNetworkBlockedByOs(t)
                }
            }
        }

        // 2. Fast native OS Socket(host, port) first — matches v1.1/v1.2 behavior and lets Android
        // pick the healthiest route (Wi-Fi / 4G / dual-stack) in one hop without 32s sequential IP loops.
        try {
            return connectDirectSystemHost(connectTimeoutMs = 6_000)
        } catch (t: Throwable) {
            lastError = t
        }

        // 3. Secondary explicit resolved IP fallback (max 2 addresses, tight 4s timeout each)
        val resolvedAll = MaxNetworkRouter.resolveHost(host, null)
        val fallbackAddrs = buildList {
            resolvedAll.filterIsInstance<Inet4Address>().take(1).forEach { add(it) }
            resolvedAll.filterNot { it is Inet4Address }.take(1).forEach { add(it) }
            resolvedAll.forEach { if (size < 2 && !contains(it)) add(it) }
        }
        for (addr in fallbackAddrs) {
            checkNotCancelled()
            var candidate: Socket? = null
            try {
                candidate = Socket().apply {
                    tcpNoDelay = true
                    keepAlive = true
                    soTimeout = 10_000
                }
                session.rawPendingSocket = candidate
                candidate.connect(InetSocketAddress(addr, port), 4_000)
                return candidate
            } catch (t: Throwable) {
                runCatching { candidate?.close() }
                lastError = t
            }
        }

        // 4. System proxy fallback (only when an explicit HTTP/SOCKS proxy is configured on the device)
        val proxies = runCatching {
            ProxySelector.getDefault()?.select(URI("https://$host:$port")).orEmpty()
        }.getOrDefault(emptyList())

        for (proxy in proxies) {
            checkNotCancelled()
            if (proxy.type() == Proxy.Type.HTTP) {
                val proxyAddr = proxy.address() as? InetSocketAddress ?: continue
                runCatching {
                    val s = Socket()
                    session.rawPendingSocket = s
                    s.tcpNoDelay = true
                    s.keepAlive = true
                    s.soTimeout = 10_000
                    s.connect(proxyAddr, 5_000)
                    performHttpConnectTunnel(s, host, port)
                    return s
                }.onFailure { lastError = it }
            } else if (proxy.type() == Proxy.Type.SOCKS) {
                runCatching {
                    val s = Socket(proxy)
                    session.rawPendingSocket = s
                    s.tcpNoDelay = true
                    s.keepAlive = true
                    s.soTimeout = 10_000
                    s.connect(InetSocketAddress.createUnresolved(host, port), 5_000)
                    return s
                }.onFailure { lastError = it }
            }
        }

        throw (lastError ?: IOException("Не удалось подключиться к $host:$port"))
    }

    private fun decodeWithZlibFallback(payloadBytes: ByteArray, compFlag: Int): kotlinx.serialization.json.JsonObject? {
        if (compFlag == 0 || payloadBytes.isEmpty()) return null
        return runCatching {
            val inflater = Inflater()
            try {
                inflater.setInput(payloadBytes)
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                while (!inflater.finished()) {
                    val count = inflater.inflate(buf)
                    if (count == 0) {
                        if (inflater.needsInput() || inflater.needsDictionary()) break
                    } else {
                        out.write(buf, 0, count)
                    }
                    if (out.size() > MaxPacketCodec.MAX_BINARY_PAYLOAD_BYTES) return@runCatching null
                }
                MaxMessagePackCodec.decodeObject(out.toByteArray())
            } finally {
                inflater.end()
            }
        }.getOrNull()
    }

    private fun performHttpConnectTunnel(socket: Socket, host: String, port: Int) {
        val req = "CONNECT $host:$port HTTP/1.1\r\nHost: $host:$port\r\n\r\n".toByteArray(Charsets.US_ASCII)
        socket.outputStream.write(req)
        socket.outputStream.flush()
        val input = socket.inputStream
        val headerBytes = ByteArrayOutputStream()
        var matched = 0
        while (headerBytes.size() < 8192) {
            val b = input.read()
            if (b == -1) throw EOFException("Proxy closed during CONNECT")
            headerBytes.write(b)
            matched = when {
                (matched == 0 || matched == 2) && b == '\r'.code -> matched + 1
                (matched == 1 || matched == 3) && b == '\n'.code -> matched + 1
                b == '\r'.code -> 1
                else -> 0
            }
            if (matched == 4) break
        }
        val statusLine = headerBytes.toString(Charsets.US_ASCII.name()).lineSequence().firstOrNull().orEmpty()
        if (!statusLine.contains(" 200")) {
            throw IOException("HTTP CONNECT proxy error: $statusLine")
        }
    }

    actual fun sendFrame(frameBytes: ByteArray): Boolean {
        val session = currentSession ?: return false
        val out = session.outputStream ?: return false
        if (session.closedByClient || session.sslSocket?.isClosed == true) return false
        return runCatching {
            session.writeExecutor.execute {
                if (session.closedByClient || currentSession !== session) return@execute
                try {
                    out.write(frameBytes)
                    out.flush()
                } catch (t: Throwable) {
                    if (!session.closedByClient && currentSession === session) {
                        session.listener.onFailure(t.message ?: "Ошибка записи TCP")
                    }
                }
            }
            true
        }.getOrDefault(false)
    }

    actual fun close() {
        val prev = currentSession
        currentSession = null
        prev?.closeQuietly()
    }
}

actual class PlatformStorage actual constructor() {
    actual fun getString(key: String): String? = AndroidSharedStorageHolder.get(key)
    actual fun putString(key: String, value: String) = AndroidSharedStorageHolder.put(key, value)
    actual fun remove(key: String) = AndroidSharedStorageHolder.remove(key)
}

private fun isUploadBodyValid(body: String?, expectPhotoToken: Boolean): Boolean {
    if (body == null) return false
    val trimmed = body.trim()
    val lower = trimmed.lowercase()
    if (lower.startsWith("<!doctype") || lower.startsWith("<html")) {
        return false
    }
    if (lower.contains("\"error_code\"") ||
        lower.contains("\"error_msg\"") ||
        lower.contains("\"error\":") ||
        lower.contains("<error>")
    ) {
        return false
    }
    if (expectPhotoToken && !lower.contains("token") && !lower.contains("photos")) {
        return false
    }
    return true
}

private fun asciiSafeHeaderFileName(raw: String): String {
    val cleaned = raw
        .replace("\"", "")
        .replace("\r", "")
        .replace("\n", "")
        .trim()
        .ifBlank { "file.bin" }
    val dotIdx = cleaned.lastIndexOf('.')
    val ext = if (dotIdx in 1 until cleaned.length - 1) {
        cleaned.substring(dotIdx).filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '.' }.take(12)
    } else ""
    val stem = (if (dotIdx > 0) cleaned.substring(0, dotIdx) else cleaned)
        .map { ch ->
            if (ch.code in 0x20..0x7E && ch != '\\' && ch != '/' && ch != ';') ch else '_'
        }
        .joinToString("")
        .replace(Regex("_+"), "_")
        .trim('_')
        .ifBlank { "file" }
        .take(64)
    return "$stem$ext"
}

private fun rfc5987Encode(raw: String): String {
    val bytes = raw.encodeToByteArray()
    val sb = StringBuilder(bytes.size * 2)
    val hex = "0123456789ABCDEF"
    for (b in bytes) {
        val u = b.toInt() and 0xFF
        val isUnreserved = (u in 'a'.code..'z'.code) ||
            (u in 'A'.code..'Z'.code) ||
            (u in '0'.code..'9'.code) ||
            u == '-'.code || u == '.'.code || u == '_'.code || u == '~'.code
        if (isUnreserved) {
            sb.append(u.toChar())
        } else {
            sb.append('%')
            sb.append(hex[(u ushr 4) and 0x0F])
            sb.append(hex[u and 0x0F])
        }
    }
    return sb.toString()
}

private class ProgressBytesRequestBody(
    private val bytes: ByteArray,
    private val mediaType: okhttp3.MediaType?,
    private val onProgress: (Float) -> Unit
) : okhttp3.RequestBody() {
    override fun contentType(): okhttp3.MediaType? = mediaType
    override fun contentLength(): Long = bytes.size.toLong()
    override fun writeTo(sink: okio.BufferedSink) {
        val total = bytes.size.coerceAtLeast(1)
        val chunkSize = 16 * 1024
        var offset = 0
        var lastReported = -1f
        while (offset < bytes.size) {
            val len = minOf(chunkSize, bytes.size - offset)
            sink.write(bytes, offset, len)
            offset += len
            val frac = (offset.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            if (frac - lastReported >= 0.02f || offset >= bytes.size) {
                lastReported = frac
                onProgress(frac)
            }
        }
        sink.flush()
    }
}

actual suspend fun platformHttpUpload(
    uploadUrl: String,
    fieldName: String,
    fileName: String,
    mimeType: String,
    bytes: ByteArray,
    onProgress: (Float) -> Unit
): String? = withContext(Dispatchers.IO) {
    runCatching {
        val clients = SharedOkHttp.httpClientsForCurrentRoute()
        val mediaType = mimeType.toMediaTypeOrNull() ?: "application/octet-stream".toMediaTypeOrNull()
        val originalClean = fileName.replace("\"", "").replace("\r", "").replace("\n", "").trim().ifBlank { "file.bin" }
        val asciiName = asciiSafeHeaderFileName(originalClean)
        // MAX fu./vu./au. upload servers naively take everything after `filename=` verbatim as the stored filename.
        // Do NOT wrap in quotes or append `; filename*=UTF-8''...` (exact UTF-8 name is already sent in MSG_SEND FILE attach).
        val contentDispositionHeader = "attachment; filename=$asciiName"
        val urlLower = uploadUrl.lowercase()
        val isFileEndpoint = urlLower.contains("fu.") || urlLower.contains("uploadfile")
        val isAudioEndpoint = urlLower.contains("uploadaudio") ||
            urlLower.contains("au.") ||
            mimeType.startsWith("audio/", ignoreCase = true)
        val isImage = mimeType.startsWith("image/", ignoreCase = true) &&
            !urlLower.contains("vu.") &&
            !isFileEndpoint &&
            !isAudioEndpoint

        fun uploadClientFor(base: OkHttpClient): OkHttpClient =
            base.newBuilder()
                .writeTimeout(180, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(180, java.util.concurrent.TimeUnit.SECONDS)
                .callTimeout(240, java.util.concurrent.TimeUnit.SECONDS)
                .build()

        fun tryMultipart(client: OkHttpClient, formField: String): String? {
            onProgress(0.02f)
            val multipartBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    formField,
                    asciiName,
                    ProgressBytesRequestBody(bytes, mediaType, onProgress)
                )
                .build()
            val multipartReq = Request.Builder()
                .url(uploadUrl)
                .header("Origin", MaxEndpoints.ORIGIN)
                .header("User-Agent", MaxEndpoints.DEFAULT_MOBILE_USER_AGENT)
                .header("Connection", "close")
                .post(multipartBody)
                .build()
            return runCatching {
                uploadClientFor(client).newCall(multipartReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        onProgress(1f)
                        resp.body?.string().orEmpty()
                    } else null
                }
            }.getOrNull()
        }

        fun tryRawBinary(client: OkHttpClient, contentTypeOverride: String? = null, includeContentRange: Boolean = true): String? {
            onProgress(0.02f)
            val endByte = (bytes.size - 1).coerceAtLeast(0)
            val ct = (contentTypeOverride ?: "application/octet-stream").toMediaTypeOrNull()
            val builder = Request.Builder()
                .url(uploadUrl)
                .header("Origin", MaxEndpoints.ORIGIN)
                .header("User-Agent", MaxEndpoints.DEFAULT_MOBILE_USER_AGENT)
                .header("Content-Disposition", contentDispositionHeader)
                .header("X-File-Name", asciiName)
                .header("Connection", "close")
            if (includeContentRange) {
                builder.header("Content-Range", "bytes 0-$endByte/${bytes.size}")
            }
            val rawReq = builder.post(ProgressBytesRequestBody(bytes, ct, onProgress)).build()
            return runCatching {
                uploadClientFor(client).newCall(rawReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        onProgress(1f)
                        resp.body?.string().orEmpty()
                    } else null
                }
            }.getOrNull()
        }

        var bestFallback: String? = null
        for ((boundNet, client) in clients) {
            if (isImage) {
                val mp1 = tryMultipart(client, fieldName)
                if (isUploadBodyValid(mp1, expectPhotoToken = true)) {
                    if (boundNet != null) MaxNetworkRouter.markWorkingDirectNetwork(boundNet)
                    return@runCatching mp1
                }
                val mp2 = if (fieldName != "data") tryMultipart(client, "data") else null
                if (isUploadBodyValid(mp2, expectPhotoToken = true)) {
                    if (boundNet != null) MaxNetworkRouter.markWorkingDirectNetwork(boundNet)
                    return@runCatching mp2
                }
                val raw = tryRawBinary(client)
                if (isUploadBodyValid(raw, expectPhotoToken = false)) {
                    if (boundNet != null) MaxNetworkRouter.markWorkingDirectNetwork(boundNet)
                    return@runCatching raw
                }
                if (bestFallback == null) bestFallback = mp1 ?: mp2 ?: raw
            } else if (isFileEndpoint) {
                // fu.mycdn.me / fu.oneme.ru stores raw HTTP body bytes verbatim!
                // NEVER wrap files/archives in multipart/form-data or the boundary headers corrupt the archive!
                val raw = tryRawBinary(client, contentTypeOverride = "application/octet-stream", includeContentRange = true)
                if (isUploadBodyValid(raw, expectPhotoToken = false)) {
                    if (boundNet != null) MaxNetworkRouter.markWorkingDirectNetwork(boundNet)
                    return@runCatching raw
                }
                val rawNoRange = tryRawBinary(client, contentTypeOverride = "application/octet-stream", includeContentRange = false)
                if (isUploadBodyValid(rawNoRange, expectPhotoToken = false)) {
                    if (boundNet != null) MaxNetworkRouter.markWorkingDirectNetwork(boundNet)
                    return@runCatching rawNoRange
                }
                val rawMime = tryRawBinary(client, contentTypeOverride = mimeType, includeContentRange = true)
                if (isUploadBodyValid(rawMime, expectPhotoToken = false)) {
                    if (boundNet != null) MaxNetworkRouter.markWorkingDirectNetwork(boundNet)
                    return@runCatching rawMime
                }
                val mpFallback = if (raw == null && rawNoRange == null && rawMime == null) {
                    tryMultipart(client, fieldName)
                } else null
                if (isUploadBodyValid(mpFallback, expectPhotoToken = false)) {
                    if (boundNet != null) MaxNetworkRouter.markWorkingDirectNetwork(boundNet)
                    return@runCatching mpFallback
                }
                if (bestFallback == null) bestFallback = raw ?: rawNoRange ?: rawMime ?: mpFallback
            } else if (isAudioEndpoint && urlLower.contains("uploadaudio")) {
                // au.oneme.ru/uploadAudio accepts raw binary (with or without Content-Range),
                // with multipart ("file"/"data") fallback for shards expecting form-data.
                val raw = tryRawBinary(client, contentTypeOverride = "application/octet-stream", includeContentRange = true)
                if (isUploadBodyValid(raw, expectPhotoToken = false)) {
                    if (boundNet != null) MaxNetworkRouter.markWorkingDirectNetwork(boundNet)
                    return@runCatching raw
                }
                val rawNoRange = tryRawBinary(client, contentTypeOverride = "application/octet-stream", includeContentRange = false)
                if (isUploadBodyValid(rawNoRange, expectPhotoToken = false)) {
                    if (boundNet != null) MaxNetworkRouter.markWorkingDirectNetwork(boundNet)
                    return@runCatching rawNoRange
                }
                val rawMime = tryRawBinary(client, contentTypeOverride = mimeType, includeContentRange = true)
                if (isUploadBodyValid(rawMime, expectPhotoToken = false)) {
                    if (boundNet != null) MaxNetworkRouter.markWorkingDirectNetwork(boundNet)
                    return@runCatching rawMime
                }
                val mp1 = tryMultipart(client, fieldName)
                if (isUploadBodyValid(mp1, expectPhotoToken = false)) {
                    if (boundNet != null) MaxNetworkRouter.markWorkingDirectNetwork(boundNet)
                    return@runCatching mp1
                }
                val mp2 = if (fieldName != "data") tryMultipart(client, "data") else null
                if (isUploadBodyValid(mp2, expectPhotoToken = false)) {
                    if (boundNet != null) MaxNetworkRouter.markWorkingDirectNetwork(boundNet)
                    return@runCatching mp2
                }
                if (bestFallback == null) bestFallback = raw ?: rawNoRange ?: rawMime ?: mp1 ?: mp2
            } else {
                // vu.mycdn.me / vu.okcdn.ru (voice, video notes, videos):
                // raw binary with Content-Range FIRST (matching Komet/kolibri), then raw with mimeType, then multipart
                val raw = tryRawBinary(client, contentTypeOverride = "application/octet-stream", includeContentRange = true)
                if (isUploadBodyValid(raw, expectPhotoToken = false)) {
                    if (boundNet != null) MaxNetworkRouter.markWorkingDirectNetwork(boundNet)
                    return@runCatching raw
                }
                val rawMime = tryRawBinary(client, contentTypeOverride = mimeType, includeContentRange = true)
                if (isUploadBodyValid(rawMime, expectPhotoToken = false)) {
                    if (boundNet != null) MaxNetworkRouter.markWorkingDirectNetwork(boundNet)
                    return@runCatching rawMime
                }
                val mp1 = tryMultipart(client, fieldName)
                if (isUploadBodyValid(mp1, expectPhotoToken = false)) {
                    if (boundNet != null) MaxNetworkRouter.markWorkingDirectNetwork(boundNet)
                    return@runCatching mp1
                }
                val mp2 = if (fieldName != "data") tryMultipart(client, "data") else null
                if (isUploadBodyValid(mp2, expectPhotoToken = false)) {
                    if (boundNet != null) MaxNetworkRouter.markWorkingDirectNetwork(boundNet)
                    return@runCatching mp2
                }
                if (bestFallback == null) bestFallback = raw ?: rawMime ?: mp1 ?: mp2
            }
        }
        bestFallback
    }.getOrNull()
}

actual suspend fun platformHttpDownload(url: String): ByteArray? = withContext(Dispatchers.IO) {
    val request = Request.Builder()
        .url(url)
        .header("User-Agent", MaxEndpoints.DEFAULT_MOBILE_USER_AGENT)
        .get()
        .build()
    val primary = runCatching {
        SharedOkHttp.httpClientForCurrentRoute().newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.bytes()
        }
    }.getOrNull()
    if (primary != null && primary.isNotEmpty()) return@withContext primary
    runCatching {
        publicWebHttpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.bytes()
        }
    }.getOrNull()
}

private val publicWebHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()
}

private fun isMaxEcosystemHost(url: String): Boolean {
    val lower = url.lowercase()
    return lower.contains("oneme.ru") ||
        lower.contains("max.ru") ||
        lower.contains("okcdn.ru") ||
        lower.contains("mycdn.me") ||
        lower.contains("ok.ru")
}

private fun executePublicWebRequest(request: Request): String? {
    val useMaxClientFirst = isMaxEcosystemHost(request.url.toString())
    val primaryClient = if (useMaxClientFirst) {
        SharedOkHttp.httpClientForCurrentRoute()
    } else {
        publicWebHttpClient
    }
    val primary = runCatching {
        primaryClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    }.getOrNull()
    if (primary != null) return primary

    if (useMaxClientFirst) {
        val defaultFallback = runCatching {
            publicWebHttpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        }.getOrNull()
        if (defaultFallback != null) return defaultFallback
    }

    // If process is bound to direct non-VPN network and a global service (badges/GIFs)
    // is blocked on the direct network, retry via the active VPN network if present.
    val vpnNet = MaxNetworkRouter.findActiveVpnNetwork() ?: return null
    return runCatching {
        val vpnClient = publicWebHttpClient.newBuilder()
            .socketFactory(vpnNet.socketFactory)
            .dns(MaxNetworkBoundDns(vpnNet))
            .build()
        vpnClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    }.getOrNull()
}

actual suspend fun platformHttpGetText(
    url: String,
    headers: Map<String, String>
): String? = withContext(Dispatchers.IO) {
    val reqBuilder = Request.Builder()
        .url(url)
        .get()
    if (headers.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
        reqBuilder.header("User-Agent", "FluxMessenger/1.0 (Android)")
    }
    headers.forEach { (k, v) -> reqBuilder.header(k, v) }
    executePublicWebRequest(reqBuilder.build())
}

actual suspend fun platformHttpPostJson(
    url: String,
    jsonBody: String,
    headers: Map<String, String>
): String? = withContext(Dispatchers.IO) {
    val customContentType = headers.entries
        .firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }
        ?.value
        ?.takeIf { it.isNotBlank() }
    val mediaType = (customContentType ?: "application/json; charset=utf-8").toMediaTypeOrNull()
    val body = jsonBody.toRequestBody(mediaType)
    val reqBuilder = Request.Builder()
        .url(url)
        .header("Content-Type", customContentType ?: "application/json")
        .post(body)
    if (headers.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
        reqBuilder.header("User-Agent", "FluxMessenger/1.0 (Android)")
    }
    headers.forEach { (k, v) -> reqBuilder.header(k, v) }
    executePublicWebRequest(reqBuilder.build())
}

actual fun platformRandomUuid(): String = UUID.randomUUID().toString()

actual fun platformEpochMillis(): Long = System.currentTimeMillis()

actual fun platformSetVpnBypassEnabled(enabled: Boolean) {
    MaxNetworkRouter.vpnBypassEnabled = enabled
}

actual fun platformIsVpnActive(): Boolean = MaxNetworkRouter.isVpnActive()

actual fun platformNetworkRouteLabel(): String = MaxNetworkRouter.routeLabel()

actual fun platformSetNetworkChangeListener(listener: () -> Unit) {
    MaxNetworkRouter.onDefaultNetworkChanged = listener
    MaxNetworkRouter.ensureCallbacksRegistered()
}

actual fun platformResetNetworkCooldowns() {
    MaxNetworkRouter.resetCooldowns()
}

actual fun platformSetLegacyConnectionMode(enabled: Boolean) {
    MaxNetworkRouter.legacyConnectionMode = enabled
    if (enabled) {
        MaxNetworkRouter.applyProcessNetworkBinding()
    }
}

actual fun platformDeviceProfile(): MaxDeviceProfile {
    val lang = runCatching { Locale.getDefault()?.language }.getOrNull()
        ?.takeIf { it.isNotBlank() } ?: "ru"
    val androidVer = runCatching { Build.VERSION.RELEASE }.getOrNull()
        ?.takeIf { it.isNotBlank() } ?: "15"
    val model = listOfNotNull(
        runCatching { Build.MANUFACTURER }.getOrNull(),
        runCatching { Build.MODEL }.getOrNull()
    )
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(" ")
        .ifBlank { "Pixel 8" }
    val tz = runCatching { TimeZone.getDefault()?.id }.getOrNull()
        ?.takeIf { it.isNotBlank() } ?: "Europe/Moscow"
    return MaxDeviceProfile(
        deviceType = "ANDROID",
        locale = lang,
        deviceLocale = lang,
        osVersion = "Android $androidVer",
        deviceName = model,
        headerUserAgent = "OKMessages/${MaxEndpoints.MOBILE_APP_VERSION} (Android $androidVer; $model; $lang)",
        appVersion = MaxEndpoints.MOBILE_APP_VERSION,
        buildNumber = MaxEndpoints.MOBILE_BUILD_NUMBER,
        screen = "xxhdpi 440dpi 1080x2400",
        timezone = tz,
        pushDeviceType = "GCM",
        arch = "arm64-v8a"
    )
}
