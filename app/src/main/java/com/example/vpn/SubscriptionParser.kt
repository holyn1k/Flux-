package com.example.vpn

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

object SubscriptionParser {

    suspend fun fetchAndParseSubscription(subscriptionUrl: String): Result<List<VpnServerNode>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val targetUrl = subscriptionUrl.trim().ifBlank { DEFAULT_VPN_SUBSCRIPTION_URL }
                val rawBody = downloadRawSubscription(targetUrl)
                val parsed = parseSubscriptionContent(rawBody)
                if (parsed.isEmpty()) {
                    throw IllegalStateException("Подписка не содержит поддерживаемых серверов")
                }
                parsed
            }
        }

    private fun downloadRawSubscription(urlString: String): String {
        val url = URL(urlString)
        val conn = (url.openConnection(Proxy.NO_PROXY) as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "v2rayNG/1.8.5 flux-telegram/1.0")
            setRequestProperty("Accept", "*/*")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { input ->
                BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).readText()
            }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code при загрузке подписки")
            }
            text.trim()
        } finally {
            conn.disconnect()
        }
    }

    fun parseSubscriptionContent(rawBody: String): List<VpnServerNode> {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) return emptyList()

        val results = mutableListOf<VpnServerNode>()

        // 1) Try JSON (Sing-box / Xray / generic array)
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            results += parseJsonConfig(trimmed)
        }

        // 2) Try Clash / Mihomo YAML proxies
        if (results.isEmpty() && (trimmed.contains("proxies:") || trimmed.contains("- name:"))) {
            results += parseClashYaml(trimmed)
        }

        // 3) Plain URI lines or Base64-encoded URI lines
        if (results.isEmpty()) {
            val decoded = decodeBase64IfPossible(trimmed)
            val candidates = listOf(trimmed, decoded)
            for (text in candidates) {
                val lines = text.lines()
                    .map { it.trim() }
                    .filter { it.isNotBlank() && !it.startsWith("#") }
                for (line in lines) {
                    parseSingleUri(line)?.let { results.add(it) }
                }
                if (results.isNotEmpty()) break
            }
        }

        return results.distinctBy { "${it.protocol}:${it.host}:${it.port}:${it.uuidOrPassword}:${it.secret}" }
    }

    private fun parseSingleUri(uri: String): VpnServerNode? {
        return when {
            uri.startsWith("vless://", ignoreCase = true) -> parseVlessOrTrojan(uri, ProxyProtocol.VLESS)
            uri.startsWith("trojan://", ignoreCase = true) -> parseVlessOrTrojan(uri, ProxyProtocol.TROJAN)
            uri.startsWith("vmess://", ignoreCase = true) -> parseVmess(uri)
            uri.startsWith("ss://", ignoreCase = true) -> parseShadowsocks(uri)
            uri.startsWith("socks5://", ignoreCase = true) ||
                uri.startsWith("socks://", ignoreCase = true) -> parseSocksOrHttp(uri, ProxyProtocol.SOCKS5)
            uri.startsWith("http://", ignoreCase = true) ||
                uri.startsWith("https://", ignoreCase = true) -> {
                if (uri.contains("t.me/proxy", ignoreCase = true)) parseMtproto(uri)
                else parseSocksOrHttp(uri, ProxyProtocol.HTTP)
            }
            uri.startsWith("tg://proxy", ignoreCase = true) -> parseMtproto(uri)
            else -> null
        }
    }

    private fun parseVlessOrTrojan(raw: String, protocol: ProxyProtocol): VpnServerNode? {
        return runCatching {
            val withoutScheme = raw.substringAfter("://")
            val fragment = withoutScheme.substringAfter("#", "")
            val mainAndQuery = withoutScheme.substringBefore("#")
            val queryStr = mainAndQuery.substringAfter("?", "")
            val authority = mainAndQuery.substringBefore("?")

            val userInfo = authority.substringBefore("@")
            val hostPort = authority.substringAfter("@", "")
            if (hostPort.isBlank()) return null

            val (host, port) = splitHostPort(hostPort, 443)
            if (host.isBlank() || port <= 0) return null

            val params = parseQueryParams(queryStr)
            val displayName = urlDecode(fragment).ifBlank { "$host:$port" }
            val security = params["security"].orEmpty().lowercase().ifBlank {
                if (protocol == ProxyProtocol.TROJAN) "tls" else "none"
            }
            val network = params["type"].orEmpty().lowercase().ifBlank { "tcp" }
            val sni = params["sni"].orEmpty().ifBlank { params["peer"].orEmpty() }.ifBlank { host }
            val wsHost = params["host"].orEmpty().ifBlank { sni }
            val wsPath = urlDecode(params["path"].orEmpty()).ifBlank { "/" }
            val insecure = params["allowInsecure"] == "1" || params["allowInsecure"] == "true" || params["insecure"] == "1"

            VpnServerNode(
                id = "${protocol.name}_${host}_$port",
                name = displayName,
                protocol = protocol,
                host = host,
                port = port,
                uuidOrPassword = urlDecode(userInfo),
                network = network,
                security = security,
                sni = sni,
                wsPath = wsPath,
                wsHost = wsHost,
                allowInsecure = insecure,
                rawUri = raw
            )
        }.getOrNull()
    }

    private fun parseVmess(raw: String): VpnServerNode? {
        return runCatching {
            val payload = raw.substringAfter("vmess://").trim()
            val jsonText = decodeBase64Flexible(payload)
            val json = JSONObject(jsonText)
            val host = json.optString("add").trim()
            val port = json.optInt("port", json.optString("port").toIntOrNull() ?: 443)
            val id = json.optString("id").trim()
            if (host.isBlank() || id.isBlank()) return null
            val tls = json.optString("tls").lowercase()
            val sni = json.optString("sni").ifBlank { json.optString("host") }.ifBlank { host }
            VpnServerNode(
                id = "VMESS_${host}_$port",
                name = json.optString("ps").ifBlank { "$host:$port" },
                protocol = ProxyProtocol.VMESS,
                host = host,
                port = port,
                uuidOrPassword = id,
                network = json.optString("net").lowercase().ifBlank { "tcp" },
                security = if (tls == "tls") "tls" else "none",
                sni = sni,
                wsPath = json.optString("path").ifBlank { "/" },
                wsHost = json.optString("host").ifBlank { sni },
                rawUri = raw
            )
        }.getOrNull()
    }

    private fun parseShadowsocks(raw: String): VpnServerNode? {
        return runCatching {
            val body = raw.substringAfter("ss://")
            val name = urlDecode(body.substringAfter("#", ""))
            val core = body.substringBefore("#").substringBefore("?")
            val method: String
            val password: String
            val host: String
            val port: Int

            if (core.contains("@")) {
                val userPart = core.substringBefore("@")
                val hostPart = core.substringAfter("@")
                val decodedUser = if (userPart.contains(":")) userPart else decodeBase64Flexible(userPart)
                method = decodedUser.substringBefore(":").lowercase()
                password = decodedUser.substringAfter(":", "")
                val hp = splitHostPort(hostPart, 8388)
                host = hp.first
                port = hp.second
            } else {
                val decodedAll = decodeBase64Flexible(core)
                val userPart = decodedAll.substringBeforeLast("@")
                val hostPart = decodedAll.substringAfterLast("@")
                method = userPart.substringBefore(":").lowercase()
                password = userPart.substringAfter(":", "")
                val hp = splitHostPort(hostPart, 8388)
                host = hp.first
                port = hp.second
            }

            if (host.isBlank() || port <= 0) return null
            VpnServerNode(
                id = "SS_${host}_$port",
                name = name.ifBlank { "$host:$port" },
                protocol = ProxyProtocol.SHADOWSOCKS,
                host = host,
                port = port,
                uuidOrPassword = password,
                secret = method,
                rawUri = raw
            )
        }.getOrNull()
    }

    private fun parseSocksOrHttp(raw: String, protocol: ProxyProtocol): VpnServerNode? {
        return runCatching {
            val parsed = URI(raw)
            var host = parsed.host.orEmpty()
            var port = parsed.port
            var user = ""
            var pass = ""

            if (host.isBlank()) {
                // Handle base64 socks://b64#name format
                val body = raw.substringAfter("://").substringBefore("#").substringBefore("?")
                val decoded = if (body.contains("@")) body else decodeBase64Flexible(body)
                val userPart = if (decoded.contains("@")) decoded.substringBefore("@") else ""
                val hostPart = if (decoded.contains("@")) decoded.substringAfter("@") else decoded
                if (userPart.contains(":")) {
                    user = urlDecode(userPart.substringBefore(":"))
                    pass = urlDecode(userPart.substringAfter(":"))
                }
                val hp = splitHostPort(hostPart, if (protocol == ProxyProtocol.SOCKS5) 1080 else 8080)
                host = hp.first
                port = hp.second
            } else {
                val ui = parsed.userInfo.orEmpty()
                if (ui.contains(":")) {
                    user = urlDecode(ui.substringBefore(":"))
                    pass = urlDecode(ui.substringAfter(":"))
                } else if (ui.isNotBlank()) {
                    val decodedUi = decodeBase64Flexible(ui)
                    if (decodedUi.contains(":")) {
                        user = decodedUi.substringBefore(":")
                        pass = decodedUi.substringAfter(":")
                    } else {
                        user = ui
                    }
                }
                if (port <= 0) {
                    port = if (protocol == ProxyProtocol.SOCKS5) 1080 else 8080
                }
            }
            if (host.isBlank() || port <= 0) return null
            val frag = urlDecode(raw.substringAfter("#", ""))
            VpnServerNode(
                id = "${protocol.name}_${host}_$port",
                name = frag.ifBlank { "$host:$port" },
                protocol = protocol,
                host = host,
                port = port,
                username = user,
                uuidOrPassword = pass,
                security = if (raw.startsWith("https://", ignoreCase = true)) "tls" else "none",
                rawUri = raw
            )
        }.getOrNull()
    }

    private fun parseMtproto(raw: String): VpnServerNode? {
        return runCatching {
            val query = raw.substringAfter("?", "")
            val params = parseQueryParams(query)
            val server = params["server"].orEmpty().trim()
            val port = params["port"]?.toIntOrNull() ?: 443
            val secret = params["secret"].orEmpty().trim()
            if (server.isBlank() || secret.isBlank()) return null
            VpnServerNode(
                id = "MTPROTO_${server}_$port",
                name = "Telegram MTProto ($server)",
                protocol = ProxyProtocol.MTPROTO,
                host = server,
                port = port,
                secret = secret,
                rawUri = raw
            )
        }.getOrNull()
    }

    private fun parseJsonConfig(jsonText: String): List<VpnServerNode> {
        val list = mutableListOf<VpnServerNode>()
        runCatching {
            if (jsonText.startsWith("[")) {
                val arr = JSONArray(jsonText)
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { obj ->
                        parseGenericJsonServer(obj)?.let { list.add(it) }
                    }
                }
            } else {
                val root = JSONObject(jsonText)
                val outbounds = root.optJSONArray("outbounds")
                    ?: root.optJSONArray("servers")
                    ?: root.optJSONArray("proxies")
                if (outbounds != null) {
                    for (i in 0 until outbounds.length()) {
                        outbounds.optJSONObject(i)?.let { obj ->
                            parseOutboundJson(obj)?.let { list.add(it) }
                        }
                    }
                } else {
                    parseGenericJsonServer(root)?.let { list.add(it) }
                }
            }
        }
        return list
    }

    private fun parseOutboundJson(obj: JSONObject): VpnServerNode? {
        val type = obj.optString("type").ifBlank { obj.optString("protocol") }.lowercase()
        if (type in listOf("direct", "block", "dns", "selector", "urltest", "freedom", "blackhole")) {
            return null
        }
        // Sing-box outbound
        val server = obj.optString("server").trim()
        val port = obj.optInt("server_port", obj.optInt("port", 443))
        if (server.isNotBlank() && port > 0) {
            val protocol = when (type) {
                "vless" -> ProxyProtocol.VLESS
                "trojan" -> ProxyProtocol.TROJAN
                "vmess" -> ProxyProtocol.VMESS
                "shadowsocks" -> ProxyProtocol.SHADOWSOCKS
                "socks" -> ProxyProtocol.SOCKS5
                "http" -> ProxyProtocol.HTTP
                else -> return null
            }
            val tlsObj = obj.optJSONObject("tls")
            val transportObj = obj.optJSONObject("transport")
            val sni = tlsObj?.optString("server_name").orEmpty().ifBlank { server }
            val sec = if (tlsObj?.optBoolean("enabled") == true) "tls" else "none"
            val net = transportObj?.optString("type").orEmpty().ifBlank { "tcp" }
            val path = transportObj?.optString("path").orEmpty().ifBlank { "/" }
            return VpnServerNode(
                id = "${protocol.name}_${server}_$port",
                name = obj.optString("tag").ifBlank { "$server:$port" },
                protocol = protocol,
                host = server,
                port = port,
                uuidOrPassword = obj.optString("uuid").ifBlank { obj.optString("password") },
                secret = obj.optString("method"),
                username = obj.optString("username"),
                network = net,
                security = sec,
                sni = sni,
                wsPath = path,
                wsHost = sni,
                allowInsecure = tlsObj?.optBoolean("insecure") == true
            )
        }
        return parseGenericJsonServer(obj)
    }

    private fun parseGenericJsonServer(obj: JSONObject): VpnServerNode? {
        val uri = obj.optString("uri").ifBlank { obj.optString("link") }.ifBlank { obj.optString("url") }
        if (uri.isNotBlank() && uri.contains("://")) {
            parseSingleUri(uri)?.let { return it }
        }
        val host = obj.optString("host").ifBlank { obj.optString("server") }.ifBlank { obj.optString("address") }.trim()
        val port = obj.optInt("port", obj.optInt("server_port", 0))
        if (host.isBlank() || port <= 0) return null
        val protoStr = obj.optString("protocol").ifBlank { obj.optString("type") }.lowercase()
        val protocol = when {
            protoStr.contains("vless") -> ProxyProtocol.VLESS
            protoStr.contains("trojan") -> ProxyProtocol.TROJAN
            protoStr.contains("vmess") -> ProxyProtocol.VMESS
            protoStr.contains("ss") || protoStr.contains("shadowsocks") -> ProxyProtocol.SHADOWSOCKS
            protoStr.contains("http") -> ProxyProtocol.HTTP
            protoStr.contains("mtproto") -> ProxyProtocol.MTPROTO
            else -> ProxyProtocol.SOCKS5
        }
        return VpnServerNode(
            id = "${protocol.name}_${host}_$port",
            name = obj.optString("name").ifBlank { obj.optString("tag") }.ifBlank { "$host:$port" },
            protocol = protocol,
            host = host,
            port = port,
            uuidOrPassword = obj.optString("password").ifBlank { obj.optString("uuid") },
            secret = obj.optString("secret").ifBlank { obj.optString("method") },
            username = obj.optString("username")
        )
    }

    private fun parseClashYaml(yaml: String): List<VpnServerNode> {
        val list = mutableListOf<VpnServerNode>()
        val lines = yaml.lines()
        var current: MutableMap<String, String>? = null

        fun flushCurrent() {
            val map = current ?: return
            val host = map["server"].orEmpty().trim()
            val port = map["port"]?.toIntOrNull() ?: return
            if (host.isBlank() || port <= 0) return
            val type = map["type"].orEmpty().lowercase()
            val protocol = when (type) {
                "vless" -> ProxyProtocol.VLESS
                "trojan" -> ProxyProtocol.TROJAN
                "vmess" -> ProxyProtocol.VMESS
                "ss" -> ProxyProtocol.SHADOWSOCKS
                "socks5" -> ProxyProtocol.SOCKS5
                "http" -> ProxyProtocol.HTTP
                else -> return
            }
            val tls = map["tls"] == "true" || protocol == ProxyProtocol.TROJAN
            val sni = map["sni"].orEmpty().ifBlank { map["servername"].orEmpty() }.ifBlank { host }
            list += VpnServerNode(
                id = "${protocol.name}_${host}_$port",
                name = map["name"].orEmpty().ifBlank { "$host:$port" },
                protocol = protocol,
                host = host,
                port = port,
                uuidOrPassword = map["uuid"].orEmpty().ifBlank { map["password"].orEmpty() },
                secret = map["cipher"].orEmpty(),
                username = map["username"].orEmpty(),
                network = map["network"].orEmpty().lowercase().ifBlank { "tcp" },
                security = if (tls) "tls" else "none",
                sni = sni,
                wsPath = map["ws-path"].orEmpty().ifBlank { map["path"].orEmpty() }.ifBlank { "/" },
                wsHost = map["ws-host"].orEmpty().ifBlank { sni },
                allowInsecure = map["skip-cert-verify"] == "true"
            )
        }

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.startsWith("- {") && line.endsWith("}")) {
                flushCurrent()
                current = null
                val inner = line.removePrefix("- {").removeSuffix("}")
                val map = mutableMapOf<String, String>()
                inner.split(",").forEach { pair ->
                    val k = pair.substringBefore(":").trim().trim('"', '\'')
                    val v = pair.substringAfter(":", "").trim().trim('"', '\'')
                    if (k.isNotEmpty()) map[k] = v
                }
                current = map
                flushCurrent()
                current = null
            } else if (line.startsWith("- name:")) {
                flushCurrent()
                current = mutableMapOf("name" to line.substringAfter("- name:").trim().trim('"', '\''))
            } else if (current != null && line.contains(":") && !line.startsWith("#")) {
                val k = line.substringBefore(":").trim().trim('"', '\'')
                val v = line.substringAfter(":", "").trim().trim('"', '\'')
                current?.put(k, v)
            }
        }
        flushCurrent()
        return list
    }

    suspend fun measureServersPing(servers: List<VpnServerNode>): List<VpnServerNode> = coroutineScope {
        servers.map { node ->
            async(Dispatchers.IO) {
                val ms = measureTcpPing(node.host, node.port)
                node.copy(pingMs = ms)
            }
        }.awaitAll().sortedWith(
            compareBy<VpnServerNode> { if (it.pingMs >= 0) 0 else 1 }
                .thenBy { if (it.pingMs >= 0) it.pingMs else Int.MAX_VALUE }
        )
    }

    fun measureTcpPing(host: String, port: Int, timeoutMs: Int = 2200): Int {
        return try {
            val socket = Socket()
            val start = System.nanoTime()
            socket.connect(InetSocketAddress(host, port), timeoutMs)
            val elapsedMs = ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
            socket.close()
            elapsedMs
        } catch (_: Exception) {
            -1
        }
    }

    private fun decodeBase64IfPossible(input: String): String {
        val compact = input.replace("\\s".toRegex(), "")
        if (compact.contains("://")) return input
        return runCatching { decodeBase64Flexible(compact) }.getOrElse { input }
    }

    private fun decodeBase64Flexible(encoded: String): String {
        val clean = encoded.trim().replace('-', '+').replace('_', '/')
        val padded = when (clean.length % 4) {
            2 -> "$clean=="
            3 -> "$clean="
            else -> clean
        }
        val bytes = Base64.decode(padded, Base64.DEFAULT)
        return String(bytes, StandardCharsets.UTF_8)
    }

    private fun splitHostPort(hostPort: String, defaultPort: Int): Pair<String, Int> {
        return if (hostPort.startsWith("[")) {
            val host = hostPort.substringAfter("[").substringBefore("]")
            val portStr = hostPort.substringAfter("]:", "")
            host to (portStr.toIntOrNull() ?: defaultPort)
        } else {
            val lastColon = hostPort.lastIndexOf(':')
            if (lastColon > 0) {
                val host = hostPort.substring(0, lastColon)
                val port = hostPort.substring(lastColon + 1).toIntOrNull() ?: defaultPort
                host to port
            } else {
                hostPort to defaultPort
            }
        }
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split("&").mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) null
            else urlDecode(part.substring(0, idx)) to urlDecode(part.substring(idx + 1))
        }.toMap()
    }

    private fun urlDecode(value: String): String {
        return runCatching { URLDecoder.decode(value, "UTF-8") }.getOrElse { value }
    }
}
