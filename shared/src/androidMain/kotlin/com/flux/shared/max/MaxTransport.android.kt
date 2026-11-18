package com.flux.shared.max

import android.os.Build
import com.flux.shared.AndroidSharedStorageHolder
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
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

private object MaxFallbackDns : okhttp3.Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val system = runCatching { okhttp3.Dns.SYSTEM.lookup(hostname) }.getOrNull().orEmpty()
        val extraIps = when (hostname.lowercase()) {
            MaxEndpoints.TCP_HOST, MaxEndpoints.ALT_TCP_HOST -> MaxEndpoints.TCP_FALLBACK_IPS
            "ws-api.oneme.ru" -> MaxEndpoints.WS_FALLBACK_IPS
            else -> emptyList()
        }
        if (extraIps.isEmpty()) {
            return system.ifEmpty { okhttp3.Dns.SYSTEM.lookup(hostname) }
        }
        val combined = LinkedHashMap<String, InetAddress>()
        system.sortedBy { if (it is Inet4Address) 0 else 1 }.forEach { addr ->
            addr.hostAddress?.let { combined[it] = addr }
        }
        extraIps.forEach { ip ->
            runCatching { InetAddress.getByName(ip) }.getOrNull()?.let { addr ->
                addr.hostAddress?.let { combined.putIfAbsent(it, addr) }
            }
        }
        return combined.values.toList().ifEmpty { okhttp3.Dns.SYSTEM.lookup(hostname) }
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
    val client: OkHttpClient = OkHttpClient.Builder()
        .dns(MaxFallbackDns)
        .sslSocketFactory(MaxTlsTrust.socketFactory, MaxTlsTrust.trustManager)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .dns(MaxFallbackDns)
        .sslSocketFactory(MaxTlsTrust.socketFactory, MaxTlsTrust.trustManager)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
}

actual class PlatformWebSocket actual constructor() {
    private var webSocket: WebSocket? = null

    actual fun connect(url: String, origin: String, userAgent: String, listener: MaxWebSocketListener) {
        close()
        val request = Request.Builder()
            .url(url)
            .header("Origin", origin)
            .header("User-Agent", userAgent)
            .build()

        webSocket = SharedOkHttp.client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                listener.onOpen()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                listener.onMessage(text)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                listener.onClosed(reason.ifBlank { "code=$code" })
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                listener.onFailure(t.message ?: t::class.simpleName ?: "WebSocket error")
            }
        })
    }

    actual fun send(text: String): Boolean {
        return webSocket?.send(text) ?: false
    }

    actual fun close() {
        runCatching { webSocket?.close(1000, "client close") }
        webSocket = null
    }
}

actual class PlatformBinarySocket actual constructor() {
    private class BinarySession(
        val listener: MaxBinarySocketListener
    ) {
        @Volatile
        var closedByClient: Boolean = false

        @Volatile
        var sslSocket: SSLSocket? = null

        @Volatile
        var outputStream: OutputStream? = null

        var readerJob: Job? = null

        fun closeQuietly() {
            closedByClient = true
            readerJob?.cancel()
            readerJob = null
            runCatching { outputStream?.close() }
            runCatching { sslSocket?.close() }
            outputStream = null
            sslSocket = null
        }
    }

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeExecutor = Executors.newSingleThreadExecutor()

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
                socket = openTlsSocket(host, port)
                if (session.closedByClient || currentSession !== session) {
                    runCatching { socket.close() }
                    return@launch
                }

                session.sslSocket = socket
                session.outputStream = socket.outputStream
                listener.onOpen()

                val dis = DataInputStream(BufferedInputStream(socket.inputStream, 16 * 1024))
                val headerBuf = ByteArray(MaxPacketCodec.BINARY_HEADER_SIZE)

                while (!session.closedByClient && currentSession === session && !socket.isClosed) {
                    dis.readFully(headerBuf)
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
                    if (payloadObj != null) {
                        listener.onFrame(
                            MaxFrame(
                                ver = header.ver,
                                cmd = header.cmd,
                                seq = header.seq,
                                opcode = header.opcode,
                                payload = payloadObj
                            )
                        )
                    } else if (!session.closedByClient && currentSession === session) {
                        listener.onFailure("Ошибка декодирования пакета MAX (opcode=${header.opcode}, comp=${header.compFlag})")
                        break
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

    private fun openTlsSocket(host: String, port: Int): SSLSocket {
        val factory = MaxTlsTrust.socketFactory
        val rawSocket = openTcpWithFallback(host, port)
        val ssl = (factory.createSocket(rawSocket, host, port, true) as SSLSocket).apply {
            tcpNoDelay = true
            soTimeout = 15_000
            runCatching {
                val params = sslParameters
                params.serverNames = listOf(SNIHostName(host))
                params.endpointIdentificationAlgorithm = "HTTPS"
                sslParameters = params
            }
        }
        try {
            ssl.startHandshake()
            ssl.soTimeout = 0
            return ssl
        } catch (t: Throwable) {
            runCatching { ssl.close() }
            runCatching { rawSocket.close() }
            throw t
        }
    }

    private fun openTcpWithFallback(host: String, port: Int): Socket {
        var lastError: Throwable? = null
        val proxies = runCatching {
            ProxySelector.getDefault()?.select(URI("https://$host:$port")).orEmpty()
        }.getOrDefault(emptyList())

        for (proxy in proxies) {
            if (proxy.type() == Proxy.Type.HTTP) {
                val proxyAddr = proxy.address() as? InetSocketAddress ?: continue
                runCatching {
                    val s = Socket()
                    s.tcpNoDelay = true
                    s.soTimeout = 10_000
                    s.connect(proxyAddr, 8_000)
                    performHttpConnectTunnel(s, host, port)
                    return s
                }.onFailure { lastError = it }
            } else if (proxy.type() == Proxy.Type.SOCKS) {
                runCatching {
                    val s = Socket(proxy)
                    s.tcpNoDelay = true
                    s.soTimeout = 10_000
                    s.connect(InetSocketAddress.createUnresolved(host, port), 8_000)
                    return s
                }.onFailure { lastError = it }
            }
        }

        val candidates = LinkedHashMap<String, InetAddress>()
        runCatching {
            InetAddress.getAllByName(host)
                .sortedBy { if (it is Inet4Address) 0 else 1 }
                .forEach { addr -> addr.hostAddress?.let { candidates[it] = addr } }
        }.onFailure { lastError = it }

        if (host.equals(MaxEndpoints.TCP_HOST, ignoreCase = true) ||
            host.equals(MaxEndpoints.ALT_TCP_HOST, ignoreCase = true)
        ) {
            MaxEndpoints.TCP_FALLBACK_IPS.forEach { ip ->
                runCatching { InetAddress.getByName(ip) }.getOrNull()?.let { addr ->
                    addr.hostAddress?.let { candidates.putIfAbsent(it, addr) }
                }
            }
        }

        if (candidates.isEmpty()) {
            throw (lastError ?: IOException("DNS не вернул адреса для $host"))
        }

        for (addr in candidates.values) {
            var candidate: Socket? = null
            try {
                candidate = Socket().apply {
                    tcpNoDelay = true
                    soTimeout = 10_000
                }
                candidate.connect(InetSocketAddress(addr, port), 4_500)
                return candidate
            } catch (t: Throwable) {
                runCatching { candidate?.close() }
                lastError = t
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
            writeExecutor.execute {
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

actual suspend fun platformHttpUpload(
    uploadUrl: String,
    fieldName: String,
    fileName: String,
    mimeType: String,
    bytes: ByteArray
): String? = withContext(Dispatchers.IO) {
    runCatching {
        val mediaType = mimeType.toMediaTypeOrNull()
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                fieldName,
                fileName,
                bytes.toRequestBody(mediaType)
            )
            .build()

        val request = Request.Builder()
            .url(uploadUrl)
            .header("Origin", MaxEndpoints.ORIGIN)
            .header("User-Agent", MaxEndpoints.DEFAULT_MOBILE_USER_AGENT)
            .post(body)
            .build()

        SharedOkHttp.httpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    }.getOrNull()
}

actual suspend fun platformHttpDownload(url: String): ByteArray? = withContext(Dispatchers.IO) {
    runCatching {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", MaxEndpoints.DEFAULT_MOBILE_USER_AGENT)
            .get()
            .build()
        SharedOkHttp.httpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.bytes()
        }
    }.getOrNull()
}

actual fun platformRandomUuid(): String = UUID.randomUUID().toString()

actual fun platformEpochMillis(): Long = System.currentTimeMillis()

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
