package com.example.vpn

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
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
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

object SubscriptionParser {

    private val URI_EXTRACT_REGEX = Regex(
        """(?:vless|trojan|vmess|ss|ssr|socks5|socks4|socks|hy2|hysteria2|tuic|wireguard|wg|anytls)://[^\s"'<>)]+|tg://proxy\?[^\s"'<>)]+|https?://t\.me/proxy\?[^\s"'<>)]+""",
        RegexOption.IGNORE_CASE
    )

    private val SUB_URL_IN_HTML_REGEX = Regex(
        """(?:href|src|value|data-url|url)\s*[:=]\s*["']([^"']*(?:sub|xray|v2ray|singbox|clash|bpb)[^"']*)["']""",
        RegexOption.IGNORE_CASE
    )

    suspend fun fetchAndParseSubscription(subscriptionUrl: String): Result<List<VpnServerNode>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val targetUrl = subscriptionUrl.trim().ifBlank { DEFAULT_VPN_SUBSCRIPTION_URL }
                val collected = mutableListOf<VpnServerNode>()
                var lastHttpError: Throwable? = null

                val userAgents = listOf(
                    "v2rayNG/1.9.16",
                    "HiddifyNext/2.0.5",
                    "sing-box/1.10.0",
                    "clash-verge/v1.7.7"
                )

                val triedUrls = LinkedHashSet<String>()
                suspend fun tryFetch(url: String, ua: String): String? {
                    if (!triedUrls.add("$url|$ua")) return null
                    return runCatching { downloadRawSubscription(url, ua) }
                        .onFailure { lastHttpError = it }
                        .getOrNull()
                }

                // 1) Primary fetch
                val primaryBody = tryFetch(targetUrl, userAgents[0])
                if (!primaryBody.isNullOrBlank()) {
                    collected += parseSubscriptionContent(primaryBody)
                }

                // 2) If primary body returned HTML / panel page with 0 direct nodes, check embedded sub links and common Worker paths
                if (collected.isEmpty()) {
                    val discoveredUrls = mutableListOf<String>()
                    if (!primaryBody.isNullOrBlank()) {
                        SUB_URL_IN_HTML_REGEX.findAll(primaryBody).forEach { match ->
                            val rawLink = match.groupValues.getOrNull(1)?.trim().orEmpty()
                            if (rawLink.isNotBlank()) {
                                runCatching { URL(URL(targetUrl), rawLink).toString() }
                                    .getOrNull()
                                    ?.let { discoveredUrls.add(it) }
                            }
                        }
                    }

                    val parsedRoot = runCatching { URI(targetUrl) }.getOrNull()
                    if (parsedRoot != null && parsedRoot.scheme != null && parsedRoot.host != null) {
                        val origin = buildString {
                            append(parsedRoot.scheme).append("://").append(parsedRoot.host)
                            if (parsedRoot.port > 0) append(":").append(parsedRoot.port)
                        }
                        val baseNoSlash = targetUrl.trimEnd('/')
                        discoveredUrls += listOf(
                            "$baseNoSlash/sub",
                            "$baseNoSlash/sub/",
                            "$origin/sub",
                            "$origin/xray",
                            "$origin/singbox",
                            "$origin/clash",
                            "$targetUrl${if ('?' in targetUrl) "&" else "?"}format=v2ray"
                        )
                    }

                    for (altUa in userAgents.drop(1)) {
                        val body = tryFetch(targetUrl, altUa)
                        if (!body.isNullOrBlank()) {
                            collected += parseSubscriptionContent(body)
                            if (collected.isNotEmpty()) break
                        }
                    }

                    if (collected.isEmpty()) {
                        for (subUrl in discoveredUrls.distinct().take(10)) {
                            val body = tryFetch(subUrl, userAgents[0])
                            if (!body.isNullOrBlank()) {
                                collected += parseSubscriptionContent(body)
                                if (collected.isNotEmpty()) break
                            }
                        }
                    }
                }

                val deduped = deduplicateNodes(collected)
                if (deduped.isEmpty()) {
                    throw lastHttpError
                        ?: IllegalStateException("Подписка не содержит поддерживаемых серверов")
                }
                deduped
            }
        }

    private fun downloadRawSubscription(urlString: String, userAgent: String): String {
        val url = URL(urlString)
        val conn = (url.openConnection(Proxy.NO_PROXY) as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 12_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("Accept", "text/plain, application/json, application/yaml, */*")
            setRequestProperty("Cache-Control", "no-cache")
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
            text.removePrefix("\uFEFF").trim()
        } finally {
            conn.disconnect()
        }
    }

    fun parseSubscriptionContent(rawBody: String): List<VpnServerNode> {
        val trimmed = rawBody.removePrefix("\uFEFF").trim()
        if (trimmed.isEmpty()) return emptyList()

        val results = mutableListOf<VpnServerNode>()

        // Prepare decoded layers (up to 3 recursive Base64 passes)
        val textLayers = mutableListOf(trimmed)
        var current = trimmed
        repeat(3) {
            val decoded = decodeBase64IfPossible(current)
            if (decoded != current && decoded.isNotBlank() && decoded !in textLayers) {
                textLayers += decoded
                current = decoded
            }
        }

        for (layer in textLayers) {
            val t = layer.trim()
            if (t.isEmpty()) continue

            val layerNodes = mutableListOf<VpnServerNode>()

            // 1) Try JSON (Sing-box / Xray / array of Xray configs / server JSON)
            if (t.startsWith("{") || t.startsWith("[")) {
                layerNodes += parseJsonConfig(t)
            }

            // 2) Try Clash / Mihomo YAML (only if JSON yielded nothing)
            if (layerNodes.isEmpty() && (t.contains("proxies:") || t.contains("- name:") || t.contains("- {"))) {
                layerNodes += parseClashYaml(t)
            }

            // 3) Try WireGuard [Interface] / [Peer] INI
            if (layerNodes.isEmpty() && t.contains("[Interface]", ignoreCase = true) && t.contains("[Peer]", ignoreCase = true)) {
                parseWireGuardIni(t)?.let { layerNodes += it }
            }

            // 4) Line-by-line URI parsing (including http/https proxies on clean lines)
            if (layerNodes.isEmpty()) {
                val lines = t.lines()
                    .map { cleanLineToken(it) }
                    .filter { it.isNotBlank() && !it.startsWith("#") && !it.startsWith("//") }
                for (line in lines) {
                    parseSingleUri(line)?.let { layerNodes += it }
                }
            }

            // 5) Fallback regex extraction ONLY when structured & line-by-line parsers found nothing
            // (e.g. HTML panel page with embedded links). Never re-run on already-parsed configs,
            // otherwise URIs containing spaces in #remarks get parsed twice with truncated names.
            if (layerNodes.isEmpty()) {
                val normalizedText = t
                    .replace("\\/", "/")
                    .replace("\\u0026", "&")
                    .replace("&amp;", "&")
                URI_EXTRACT_REGEX.findAll(normalizedText).forEach { match ->
                    val token = match.value.trimEnd(',', ';', '"', '\'', ')', ']')
                    parseSingleUri(token)?.let { layerNodes += it }
                }
            }

            results += layerNodes
        }

        return deduplicateNodes(results)
    }

    private fun cleanLineToken(raw: String): String {
        var s = raw.trim()
        if (s.startsWith("- ")) s = s.removePrefix("- ").trim()
        if ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'"))) {
            s = s.substring(1, s.length - 1).trim()
        }
        return s.replace("&amp;", "&").replace("\\u0026", "&")
    }

    private fun isValidServerHost(host: String): Boolean =
        com.flux.shared.SharedSubscriptionParser.isValidServerHost(host)

    private fun deduplicateNodes(nodes: List<VpnServerNode>): List<VpnServerNode> {
        val filtered = nodes.filter { isValidServerHost(it.host) && it.port in 1..65535 }
        val byEndpoint = LinkedHashMap<String, VpnServerNode>()
        for (node in filtered) {
            val sig = buildEndpointSignature(node)
            val existing = byEndpoint[sig]
            if (existing == null) {
                byEndpoint[sig] = node
            } else if (node.name.length > existing.name.length && existing.name == "${existing.host}:${existing.port}") {
                byEndpoint[sig] = node
            }
        }
        val usedIds = HashSet<String>(byEndpoint.size)
        return byEndpoint.values.mapIndexed { idx, node ->
            val baseHash = sha256Short(buildEndpointSignature(node))
            var uniqueId = "${node.protocol.name}_${node.host}_${node.port}_$baseHash"
            if (!usedIds.add(uniqueId)) {
                uniqueId = "${uniqueId}_$idx"
                usedIds.add(uniqueId)
            }
            node.copy(id = uniqueId)
        }
    }

    private fun buildEndpointSignature(node: VpnServerNode): String = listOf(
        node.protocol.name,
        node.host.trim().lowercase(),
        node.port.toString(),
        node.uuidOrPassword.trim(),
        node.secret.trim(),
        node.username.trim(),
        node.network.trim().lowercase(),
        node.security.trim().lowercase(),
        node.sni.trim().lowercase(),
        node.wsHost.trim().lowercase(),
        node.wsPath.trim().ifBlank { "/" },
        node.flow.trim(),
        node.publicKey.trim(),
        node.shortId.trim()
    ).joinToString("|")

    private fun sha256Short(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(StandardCharsets.UTF_8))
        return digest.take(6).joinToString("") { "%02x".format(it) }
    }

    private fun parseSingleUri(uri: String): VpnServerNode? {
        val lower = uri.lowercase()
        return when {
            lower.startsWith("vless://") -> parseStandardProxyUri(uri, ProxyProtocol.VLESS, 443, "none")
            lower.startsWith("trojan://") -> parseStandardProxyUri(uri, ProxyProtocol.TROJAN, 443, "tls")
            lower.startsWith("hy2://") || lower.startsWith("hysteria2://") ->
                parseStandardProxyUri(uri, ProxyProtocol.HYSTERIA2, 443, "tls")
            lower.startsWith("tuic://") ->
                parseStandardProxyUri(uri, ProxyProtocol.TUIC, 443, "tls")
            lower.startsWith("anytls://") ->
                parseStandardProxyUri(uri, ProxyProtocol.ANYTLS, 443, "tls")
            lower.startsWith("wireguard://") || lower.startsWith("wg://") ->
                parseStandardProxyUri(uri, ProxyProtocol.WIREGUARD, 51820, "none")
            lower.startsWith("vmess://") -> parseVmess(uri)
            lower.startsWith("ss://") -> parseShadowsocks(uri)
            lower.startsWith("ssr://") -> parseShadowsocksR(uri)
            lower.startsWith("socks5://") || lower.startsWith("socks4://") || lower.startsWith("socks://") ->
                parseSocksOrHttp(uri, ProxyProtocol.SOCKS5)
            lower.startsWith("http://") || lower.startsWith("https://") -> {
                if (lower.contains("t.me/proxy")) parseMtproto(uri)
                else parseHttpProxyLine(uri)
            }
            lower.startsWith("tg://proxy") -> parseMtproto(uri)
            else -> null
        }
    }

    private fun parseHttpProxyLine(raw: String): VpnServerNode? {
        // Only treat http:// or https:// as a proxy node when it explicitly contains credentials OR a non-standard port,
        // so normal website links in HTML aren't mistaken for proxies.
        val parsed = runCatching { URI(raw) }.getOrNull() ?: return null
        val hasCreds = !parsed.userInfo.isNullOrBlank()
        val hasPort = parsed.port > 0
        if (!hasCreds && !hasPort) return null
        return parseSocksOrHttp(raw, ProxyProtocol.HTTP)
    }

    private fun parseStandardProxyUri(
        raw: String,
        protocol: ProxyProtocol,
        defaultPort: Int,
        defaultSecurity: String
    ): VpnServerNode? {
        return runCatching {
            val withoutScheme = raw.substringAfter("://")
            val fragment = withoutScheme.substringAfter("#", "")
            val mainAndQuery = withoutScheme.substringBefore("#")
            val queryStr = mainAndQuery.substringAfter("?", "")
            val authority = mainAndQuery.substringBefore("?")

            val userInfo = if ('@' in authority) authority.substringBeforeLast("@") else ""
            val hostPort = if ('@' in authority) authority.substringAfterLast("@") else authority
            if (hostPort.isBlank()) return null

            val (host, port) = splitHostPort(hostPort, defaultPort)
            if (host.isBlank() || port <= 0) return null

            val params = parseQueryParams(queryStr)
            val displayName = urlDecode(fragment).ifBlank { "$host:$port" }
            val security = params["security"].orEmpty().lowercase().ifBlank { defaultSecurity }
            val network = params["type"].orEmpty().lowercase()
                .ifBlank { params["net"].orEmpty().lowercase() }
                .ifBlank {
                    when (protocol) {
                        ProxyProtocol.HYSTERIA2, ProxyProtocol.TUIC, ProxyProtocol.WIREGUARD -> "udp"
                        else -> "tcp"
                    }
                }
            val sni = params["sni"].orEmpty()
                .ifBlank { params["peer"].orEmpty() }
                .ifBlank { params["servername"].orEmpty() }
                .ifBlank { host }
            val wsHost = params["host"].orEmpty().ifBlank { sni }
            val wsPath = urlDecode(params["path"].orEmpty().ifBlank { params["serviceName"].orEmpty() }).ifBlank { "/" }
            val insecure = params["allowInsecure"] == "1" ||
                params["allowInsecure"] == "true" ||
                params["insecure"] == "1" ||
                params["insecure"] == "true"
            val alpn = params["alpn"].orEmpty()
            val flow = params["flow"].orEmpty()
            val fp = params["fp"].orEmpty()
            val pbk = params["pbk"].orEmpty().ifBlank { params["publickey"].orEmpty() }
            val sid = params["sid"].orEmpty()

            val uuidOrPass = if (protocol == ProxyProtocol.TUIC && userInfo.contains(":")) {
                urlDecode(userInfo.substringBefore(":"))
            } else {
                urlDecode(userInfo)
            }
            val secret = if (protocol == ProxyProtocol.TUIC && userInfo.contains(":")) {
                urlDecode(userInfo.substringAfter(":"))
            } else {
                params["obfs-password"].orEmpty()
            }

            VpnServerNode(
                id = "${protocol.name}_${host}_${port}_${uuidOrPass.take(8)}_${network}",
                name = displayName,
                protocol = protocol,
                host = host,
                port = port,
                uuidOrPassword = uuidOrPass,
                secret = secret,
                network = network,
                security = security,
                sni = sni,
                wsPath = wsPath,
                wsHost = wsHost,
                allowInsecure = insecure,
                alpn = alpn,
                flow = flow,
                fingerprint = fp,
                publicKey = pbk,
                shortId = sid,
                extraInfo = buildExtraInfo(network, security),
                rawUri = raw
            )
        }.getOrNull()
    }

    private fun parseVmess(raw: String): VpnServerNode? {
        return runCatching {
            val payload = raw.substringAfter("://").trim()
            // Some panels provide vmess://uuid@host:port?...#name instead of Base64 JSON
            if (payload.contains("@") && !payload.startsWith("ey")) {
                return@runCatching parseStandardProxyUri(raw, ProxyProtocol.VMESS, 443, "none")
            }
            val jsonText = decodeBase64Flexible(payload.substringBefore("#"))
            val json = JSONObject(jsonText)
            val host = json.optString("add").trim()
            val port = json.optInt("port", json.optString("port").toIntOrNull() ?: 443)
            val id = json.optString("id").trim()
            if (host.isBlank() || id.isBlank() || port <= 0) return null
            val tls = json.optString("tls").lowercase()
            val sni = json.optString("sni").ifBlank { json.optString("host") }.ifBlank { host }
            val net = json.optString("net").lowercase().ifBlank { "tcp" }
            val sec = if (tls == "tls") "tls" else "none"
            VpnServerNode(
                id = "VMESS_${host}_${port}_${id.take(8)}_$net",
                name = json.optString("ps").ifBlank { "$host:$port" },
                protocol = ProxyProtocol.VMESS,
                host = host,
                port = port,
                uuidOrPassword = id,
                network = net,
                security = sec,
                sni = sni,
                wsPath = json.optString("path").ifBlank { "/" },
                wsHost = json.optString("host").ifBlank { sni },
                alpn = json.optString("alpn"),
                fingerprint = json.optString("fp"),
                extraInfo = buildExtraInfo(net, sec),
                rawUri = raw
            )
        }.getOrNull()
    }

    private fun parseShadowsocks(raw: String): VpnServerNode? {
        return runCatching {
            val body = raw.substringAfter("://")
            val name = urlDecode(body.substringAfter("#", ""))
            val withoutFrag = body.substringBefore("#")
            val queryStr = withoutFrag.substringAfter("?", "")
            val core = withoutFrag.substringBefore("?")
            val method: String
            val password: String
            val host: String
            val port: Int

            if (core.contains("@")) {
                val userPart = urlDecode(core.substringBeforeLast("@"))
                val hostPart = core.substringAfterLast("@")
                val decodedUser = if (userPart.contains(":")) userPart else decodeBase64Flexible(userPart)
                method = decodedUser.substringBefore(":").lowercase().trim()
                password = decodedUser.substringAfter(":", "")
                val hp = splitHostPort(hostPart, 8388)
                host = hp.first
                port = hp.second
            } else {
                val decodedAll = decodeBase64Flexible(core)
                val userPart = decodedAll.substringBeforeLast("@")
                val hostPart = decodedAll.substringAfterLast("@")
                method = userPart.substringBefore(":").lowercase().trim()
                password = userPart.substringAfter(":", "")
                val hp = splitHostPort(hostPart, 8388)
                host = hp.first
                port = hp.second
            }

            if (host.isBlank() || port <= 0) return null
            val params = parseQueryParams(queryStr)
            val plugin = params["plugin"].orEmpty()
            VpnServerNode(
                id = "SS_${host}_${port}_$method",
                name = name.ifBlank { "$host:$port" },
                protocol = ProxyProtocol.SHADOWSOCKS,
                host = host,
                port = port,
                uuidOrPassword = password,
                secret = method,
                extraInfo = if (plugin.isNotBlank()) "plugin" else method,
                rawUri = raw
            )
        }.getOrNull()
    }

    private fun parseShadowsocksR(raw: String): VpnServerNode? {
        return runCatching {
            val payload = raw.substringAfter("://").trim()
            val decoded = decodeBase64Flexible(payload)
            val main = decoded.substringBefore("/?")
            val query = decoded.substringAfter("/?", "")
            val parts = main.split(":")
            if (parts.size < 6) return null
            val host = parts[0]
            val port = parts[1].toIntOrNull() ?: return null
            val method = parts[3]
            val password = decodeBase64Flexible(parts[5])
            val params = parseQueryParams(query)
            val remarks = params["remarks"]?.let { decodeBase64Flexible(it) }.orEmpty()
            VpnServerNode(
                id = "SSR_${host}_$port",
                name = remarks.ifBlank { "$host:$port" },
                protocol = ProxyProtocol.SSR,
                host = host,
                port = port,
                uuidOrPassword = password,
                secret = method,
                extraInfo = method,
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
                val body = raw.substringAfter("://").substringBefore("#").substringBefore("?")
                val decoded = if (body.contains("@")) body else decodeBase64Flexible(body)
                val userPart = if (decoded.contains("@")) decoded.substringBeforeLast("@") else ""
                val hostPart = if (decoded.contains("@")) decoded.substringAfterLast("@") else decoded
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
                    port = if (protocol == ProxyProtocol.SOCKS5) 1080
                    else if (raw.startsWith("https://", true)) 443 else 8080
                }
            }
            if (host.isBlank() || port <= 0) return null
            val frag = urlDecode(raw.substringAfter("#", ""))
            val sec = if (raw.startsWith("https://", ignoreCase = true)) "tls" else "none"
            VpnServerNode(
                id = "${protocol.name}_${host}_${port}_$user",
                name = frag.ifBlank { "$host:$port" },
                protocol = protocol,
                host = host,
                port = port,
                username = user,
                uuidOrPassword = pass,
                security = sec,
                sni = host,
                extraInfo = if (sec == "tls") "HTTPS" else protocol.label,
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
                extraInfo = "TG native",
                rawUri = raw
            )
        }.getOrNull()
    }

    private fun parseWireGuardIni(iniText: String): VpnServerNode? {
        val lines = iniText.lines().map { it.trim() }
        var endpoint = ""
        var pubKey = ""
        var privKey = ""
        for (line in lines) {
            when {
                line.startsWith("Endpoint", ignoreCase = true) -> endpoint = line.substringAfter("=").trim()
                line.startsWith("PublicKey", ignoreCase = true) -> pubKey = line.substringAfter("=").trim()
                line.startsWith("PrivateKey", ignoreCase = true) -> privKey = line.substringAfter("=").trim()
            }
        }
        if (endpoint.isBlank()) return null
        val (host, port) = splitHostPort(endpoint, 51820)
        if (host.isBlank() || port <= 0) return null
        return VpnServerNode(
            id = "WG_${host}_$port",
            name = "WireGuard ($host)",
            protocol = ProxyProtocol.WIREGUARD,
            host = host,
            port = port,
            uuidOrPassword = privKey,
            publicKey = pubKey,
            network = "udp",
            extraInfo = "WireGuard",
            rawUri = iniText
        )
    }

    private data class RankedNode(
        val node: VpnServerNode,
        val priority: Int,
        val orderIndex: Int
    )

    private fun isGenericOutboundTag(tag: String): Boolean {
        val t = tag.trim().lowercase()
        if (t.isEmpty()) return true
        return t == "proxy" ||
            t.startsWith("proxy-") ||
            t.startsWith("proxy_") ||
            t == "outbound" ||
            t.startsWith("outbound-") ||
            t == "main" ||
            t == "default" ||
            t == "server" ||
            t == "node"
    }

    private fun isAutoGroupRemarks(remarks: String): Boolean {
        val r = remarks.lowercase()
        return r.contains("авто") || r.contains("случайный") || r.contains("auto") || r.contains("random")
    }

    private fun parseJsonConfig(jsonText: String): List<VpnServerNode> {
        val ranked = mutableListOf<RankedNode>()
        var orderSeq = 0
        runCatching {
            if (jsonText.startsWith("[")) {
                val arr = JSONArray(jsonText)
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { obj ->
                        if (obj.has("outbounds") || obj.has("endpoints") || obj.has("proxies") || obj.has("servers")) {
                            val items = parseRootJsonObjectRanked(obj)
                            for (item in items) {
                                ranked += item.copy(orderIndex = orderSeq++)
                            }
                        } else {
                            val rem = obj.optString("remarks").ifBlank { obj.optString("name") }
                            parseOutboundJson(obj, rem, isPrimary = true)?.let {
                                ranked += RankedNode(it, priority = 0, orderIndex = orderSeq++)
                            }
                        }
                    }
                }
            } else {
                val root = JSONObject(jsonText)
                for (item in parseRootJsonObjectRanked(root)) {
                    ranked += item.copy(orderIndex = orderSeq++)
                }
            }
        }
        if (ranked.isEmpty()) return emptyList()

        // Sort so dedicated profile primary outbounds win endpoint deduplication over "Авто" pools
        val byPriority = ranked.sortedWith(compareBy<RankedNode> { it.priority }.thenBy { it.orderIndex })
        val winningNodes = LinkedHashMap<String, RankedNode>()
        for (entry in byPriority) {
            if (!isValidServerHost(entry.node.host) || entry.node.port !in 1..65535) continue
            val sig = buildEndpointSignature(entry.node)
            if (!winningNodes.containsKey(sig)) {
                winningNodes[sig] = entry
            }
        }
        // Restore subscription appearance order
        return winningNodes.values
            .sortedBy { it.orderIndex }
            .map { it.node }
    }

    private fun parseRootJsonObjectRanked(root: JSONObject): List<RankedNode> {
        val list = mutableListOf<RankedNode>()
        val remarks = root.optString("remarks").ifBlank { root.optString("name") }.trim()
        val isAuto = isAutoGroupRemarks(remarks)
        var proxyIdx = 0

        fun addArray(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { obj ->
                    val tag = obj.optString("tag").trim()
                    val isPrimary = proxyIdx == 0 || tag.equals("proxy", ignoreCase = true)
                    val parsed = parseOutboundJson(obj, remarks, isPrimary = isPrimary)
                    if (parsed != null) {
                        val prio = when {
                            isPrimary && !isAuto -> 0
                            !isPrimary && !isAuto -> 1
                            isPrimary && isAuto -> 2
                            else -> 3
                        }
                        list += RankedNode(parsed, prio, 0)
                        proxyIdx++
                    }
                }
            }
        }

        addArray(root.optJSONArray("outbounds") ?: root.optJSONArray("servers") ?: root.optJSONArray("proxies"))
        addArray(root.optJSONArray("endpoints"))

        if (list.isEmpty()) {
            parseOutboundJson(root, remarks, isPrimary = true)?.let {
                list += RankedNode(it, if (isAuto) 2 else 0, 0)
            }
        }
        return list
    }

    private fun resolveOutboundDisplayName(
        rawTag: String,
        parentRemarks: String,
        host: String,
        port: Int,
        isPrimary: Boolean
    ): String {
        val tag = rawTag.trim()
        val rem = parentRemarks.trim()
        return when {
            rem.isNotBlank() && isGenericOutboundTag(tag) -> {
                if (isPrimary) rem else "$rem • $host"
            }
            rem.isNotBlank() && tag.isNotBlank() && !tag.equals(rem, ignoreCase = true) -> {
                "$rem • $tag"
            }
            rem.isNotBlank() -> rem
            tag.isNotBlank() && !isGenericOutboundTag(tag) -> tag
            else -> "$host:$port"
        }
    }

    private fun extractAlpnString(tlsObj: JSONObject?): String {
        if (tlsObj == null) return ""
        val arr = tlsObj.optJSONArray("alpn")
        if (arr != null && arr.length() > 0) {
            return buildList {
                for (i in 0 until arr.length()) {
                    arr.optString(i).trim().takeIf { it.isNotEmpty() }?.let { add(it) }
                }
            }.joinToString(",")
        }
        return tlsObj.optString("alpn").trim()
    }

    private fun parseOutboundJson(
        obj: JSONObject,
        parentRemarks: String = "",
        isPrimary: Boolean = true
    ): VpnServerNode? {
        val type = obj.optString("type").ifBlank { obj.optString("protocol") }.lowercase()
        if (type in listOf("direct", "block", "dns", "selector", "urltest", "freedom", "blackhole", "fragment")) {
            return null
        }

        val rawTag = obj.optString("tag").trim()

        // A) Xray / V2Ray outbound schema (settings.vnext or settings.servers)
        val settingsObj = obj.optJSONObject("settings")
        if (settingsObj != null) {
            val stream = obj.optJSONObject("streamSettings")
            val network = stream?.optString("network").orEmpty().lowercase().ifBlank { "tcp" }
            val security = stream?.optString("security").orEmpty().lowercase().ifBlank { "none" }
            val tlsObj = stream?.optJSONObject("tlsSettings") ?: stream?.optJSONObject("realitySettings")
            val wsObj = stream?.optJSONObject("wsSettings") ?: stream?.optJSONObject("httpupgradeSettings")
            val wsHeaders = wsObj?.optJSONObject("headers")
            val grpcObj = stream?.optJSONObject("grpcSettings")
            val alpnStr = extractAlpnString(tlsObj)

            val vnext = settingsObj.optJSONArray("vnext")
            if (vnext != null && vnext.length() > 0) {
                val nodeObj = vnext.optJSONObject(0)
                val address = nodeObj?.optString("address").orEmpty().trim()
                val port = nodeObj?.optInt("port", 443) ?: 443
                val userObj = nodeObj?.optJSONArray("users")?.optJSONObject(0)
                val uuid = userObj?.optString("id").orEmpty().trim()
                if (address.isNotBlank() && port > 0) {
                    val protocol = when (type) {
                        "vmess" -> ProxyProtocol.VMESS
                        "trojan" -> ProxyProtocol.TROJAN
                        else -> ProxyProtocol.VLESS
                    }
                    val sni = tlsObj?.optString("serverName").orEmpty().ifBlank { address }
                    val wsHost = wsHeaders?.optString("Host").orEmpty()
                        .ifBlank { wsHeaders?.optString("host").orEmpty() }
                        .ifBlank { wsObj?.optString("host").orEmpty() }
                        .ifBlank { sni }
                    val wsPath = wsObj?.optString("path").orEmpty()
                        .ifBlank { grpcObj?.optString("serviceName").orEmpty() }
                        .ifBlank { "/" }
                    return VpnServerNode(
                        id = "${protocol.name}_${address}_${port}_${uuid.take(8)}_$network",
                        name = resolveOutboundDisplayName(rawTag, parentRemarks, address, port, isPrimary),
                        protocol = protocol,
                        host = address,
                        port = port,
                        uuidOrPassword = uuid,
                        network = network,
                        security = security,
                        sni = sni,
                        wsPath = wsPath,
                        wsHost = wsHost,
                        allowInsecure = tlsObj?.optBoolean("allowInsecure") == true,
                        alpn = alpnStr,
                        flow = userObj?.optString("flow").orEmpty(),
                        fingerprint = tlsObj?.optString("fingerprint").orEmpty(),
                        publicKey = tlsObj?.optString("publicKey").orEmpty(),
                        shortId = tlsObj?.optString("shortId").orEmpty(),
                        extraInfo = buildExtraInfo(network, security)
                    )
                }
            }

            val serversArr = settingsObj.optJSONArray("servers")
            if (serversArr != null && serversArr.length() > 0) {
                val nodeObj = serversArr.optJSONObject(0)
                val address = nodeObj?.optString("address").orEmpty().trim()
                val port = nodeObj?.optInt("port", 443) ?: 443
                if (address.isNotBlank() && port > 0) {
                    val protocol = when (type) {
                        "trojan" -> ProxyProtocol.TROJAN
                        "shadowsocks" -> ProxyProtocol.SHADOWSOCKS
                        "socks" -> ProxyProtocol.SOCKS5
                        "http" -> ProxyProtocol.HTTP
                        else -> ProxyProtocol.VLESS
                    }
                    val sni = tlsObj?.optString("serverName").orEmpty().ifBlank { address }
                    val wsHost = wsHeaders?.optString("Host").orEmpty()
                        .ifBlank { wsObj?.optString("host").orEmpty() }
                        .ifBlank { sni }
                    val wsPath = wsObj?.optString("path").orEmpty().ifBlank { "/" }
                    return VpnServerNode(
                        id = "${protocol.name}_${address}_${port}_$network",
                        name = resolveOutboundDisplayName(rawTag, parentRemarks, address, port, isPrimary),
                        protocol = protocol,
                        host = address,
                        port = port,
                        uuidOrPassword = nodeObj?.optString("password").orEmpty(),
                        secret = nodeObj?.optString("method").orEmpty(),
                        network = network,
                        security = security,
                        sni = sni,
                        wsPath = wsPath,
                        wsHost = wsHost,
                        allowInsecure = tlsObj?.optBoolean("allowInsecure") == true,
                        alpn = alpnStr,
                        extraInfo = buildExtraInfo(network, security)
                    )
                }
            }
        }

        // B) Sing-box outbound / endpoint schema
        var server = obj.optString("server").trim()
        var port = obj.optInt("server_port", obj.optInt("port", 443))
        if (server.isBlank() && type == "wireguard") {
            val peer0 = obj.optJSONArray("peers")?.optJSONObject(0)
            if (peer0 != null) {
                server = peer0.optString("address").ifBlank { peer0.optString("server") }.trim()
                port = peer0.optInt("port", 51820)
            }
        }
        if (server.isNotBlank() && port > 0) {
            val protocol = mapProtocolType(type)
            val tlsObj = obj.optJSONObject("tls")
            val transportObj = obj.optJSONObject("transport")
            val sni = tlsObj?.optString("server_name").orEmpty().ifBlank { server }
            val realityObj = tlsObj?.optJSONObject("reality")
            val sec = when {
                realityObj?.optBoolean("enabled") == true -> "reality"
                tlsObj?.optBoolean("enabled") == true || protocol in listOf(
                    ProxyProtocol.TROJAN,
                    ProxyProtocol.HYSTERIA2,
                    ProxyProtocol.TUIC,
                    ProxyProtocol.ANYTLS
                ) -> "tls"
                else -> "none"
            }
            val net = transportObj?.optString("type").orEmpty().lowercase().ifBlank {
                if (protocol in listOf(ProxyProtocol.HYSTERIA2, ProxyProtocol.TUIC, ProxyProtocol.WIREGUARD)) "udp" else "tcp"
            }
            val headersObj = transportObj?.optJSONObject("headers")
            val wsHost = headersObj?.optString("Host").orEmpty().ifBlank { sni }
            val path = transportObj?.optString("path").orEmpty().ifBlank { "/" }
            val uuidOrPass = obj.optString("uuid")
                .ifBlank { obj.optString("password") }
                .ifBlank { obj.optString("private_key") }
            return VpnServerNode(
                id = "${protocol.name}_${server}_${port}_${uuidOrPass.take(8)}_$net",
                name = resolveOutboundDisplayName(rawTag, parentRemarks, server, port, isPrimary),
                protocol = protocol,
                host = server,
                port = port,
                uuidOrPassword = uuidOrPass,
                secret = obj.optString("method"),
                username = obj.optString("username"),
                network = net,
                security = sec,
                sni = sni,
                wsPath = path,
                wsHost = wsHost,
                allowInsecure = tlsObj?.optBoolean("insecure") == true,
                flow = obj.optString("flow"),
                publicKey = realityObj?.optString("public_key").orEmpty(),
                shortId = realityObj?.optString("short_id").orEmpty(),
                extraInfo = buildExtraInfo(net, sec)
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
        val protocol = mapProtocolType(protoStr)
        return VpnServerNode(
            id = "${protocol.name}_${host}_$port",
            name = obj.optString("name").ifBlank { obj.optString("tag") }.ifBlank { "$host:$port" },
            protocol = protocol,
            host = host,
            port = port,
            uuidOrPassword = obj.optString("password").ifBlank { obj.optString("uuid") },
            secret = obj.optString("secret").ifBlank { obj.optString("method") },
            username = obj.optString("username"),
            extraInfo = protocol.label
        )
    }

    private fun mapProtocolType(type: String): ProxyProtocol {
        val t = type.lowercase()
        return when {
            t.contains("vless") -> ProxyProtocol.VLESS
            t.contains("trojan") -> ProxyProtocol.TROJAN
            t.contains("vmess") -> ProxyProtocol.VMESS
            t.contains("shadowsocksr") || t == "ssr" -> ProxyProtocol.SSR
            t == "ss" || t.contains("shadowsocks") -> ProxyProtocol.SHADOWSOCKS
            t.contains("hysteria2") || t == "hy2" -> ProxyProtocol.HYSTERIA2
            t.contains("tuic") -> ProxyProtocol.TUIC
            t.contains("wireguard") || t == "wg" -> ProxyProtocol.WIREGUARD
            t.contains("anytls") -> ProxyProtocol.ANYTLS
            t.contains("http") -> ProxyProtocol.HTTP
            t.contains("mtproto") -> ProxyProtocol.MTPROTO
            t.contains("socks") -> ProxyProtocol.SOCKS5
            else -> ProxyProtocol.OTHER
        }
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
            if (type.isBlank()) return
            val protocol = mapProtocolType(type)
            val tls = map["tls"] == "true" || protocol in listOf(
                ProxyProtocol.TROJAN,
                ProxyProtocol.HYSTERIA2,
                ProxyProtocol.TUIC,
                ProxyProtocol.ANYTLS
            )
            val sec = if (map["public-key"] != null && protocol == ProxyProtocol.VLESS) "reality" else if (tls) "tls" else "none"
            val sni = map["sni"].orEmpty().ifBlank { map["servername"].orEmpty() }.ifBlank { host }
            val net = map["network"].orEmpty().lowercase().ifBlank {
                if (protocol in listOf(ProxyProtocol.HYSTERIA2, ProxyProtocol.TUIC, ProxyProtocol.WIREGUARD)) "udp" else "tcp"
            }
            list += VpnServerNode(
                id = "${protocol.name}_${host}_${port}_${map["name"].orEmpty().take(8)}",
                name = map["name"].orEmpty().ifBlank { "$host:$port" },
                protocol = protocol,
                host = host,
                port = port,
                uuidOrPassword = map["uuid"].orEmpty().ifBlank { map["password"].orEmpty() }.ifBlank { map["private-key"].orEmpty() },
                secret = map["cipher"].orEmpty(),
                username = map["username"].orEmpty(),
                network = net,
                security = sec,
                sni = sni,
                wsPath = map["ws-path"].orEmpty().ifBlank { map["path"].orEmpty() }.ifBlank { "/" },
                wsHost = map["ws-host"].orEmpty().ifBlank { map["Host"].orEmpty() }.ifBlank { sni },
                allowInsecure = map["skip-cert-verify"] == "true",
                publicKey = map["public-key"].orEmpty(),
                shortId = map["short-id"].orEmpty(),
                extraInfo = buildExtraInfo(net, sec)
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
                if (v.isNotEmpty() && !v.startsWith("{")) {
                    current?.put(k, v)
                }
            }
        }
        flushCurrent()
        return list
    }

    private fun buildExtraInfo(network: String, security: String): String {
        val parts = buildList {
            if (network.isNotBlank()) add(network.uppercase())
            if (security.isNotBlank() && security != "none") add(security.uppercase())
        }
        return parts.joinToString(" • ")
    }

    suspend fun measureServersPing(servers: List<VpnServerNode>): List<VpnServerNode> = coroutineScope {
        val semaphore = Semaphore(16)
        servers.map { node ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val ms = measureNodePing(node, timeoutMs = 2000)
                    node.copy(pingMs = ms)
                }
            }
        }.awaitAll().sortedWith(
            compareBy<VpnServerNode> { if (it.isLocallyTunnelable) 0 else 1 }
                .thenBy { if (it.pingMs >= 0) 0 else 1 }
                .thenBy { if (it.pingMs >= 0) it.pingMs else Int.MAX_VALUE }
        )
    }

    fun measureNodePing(node: VpnServerNode, timeoutMs: Int = 2000): Int {
        if (!isValidServerHost(node.host) || node.port !in 1..65535) return -1
        val tcpMs = measureTcpPing(node.host, node.port, timeoutMs)
        if (tcpMs < 0) return -1
        if (!node.isLocallyTunnelable) return tcpMs

        val usesTls = node.security.equals("tls", ignoreCase = true) ||
            node.protocol == ProxyProtocol.TROJAN ||
            node.protocol == ProxyProtocol.ANYTLS
        val net = node.network.lowercase()
        val isWs = net == "ws" || net == "httpupgrade"
        if (!usesTls && !isWs) return tcpMs

        return runCatching {
            val socket = Socket()
            try {
                socket.soTimeout = timeoutMs
                val start = System.nanoTime()
                socket.connect(InetSocketAddress(node.host, node.port), timeoutMs)
                val activeSocket: Socket = if (usesTls) {
                    val sniHost = node.sni.ifBlank { node.host }
                    val factory: SSLSocketFactory = if (node.allowInsecure) {
                        val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
                            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
                            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
                            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
                        })
                        SSLContext.getInstance("TLS").apply { init(null, trustAll, SecureRandom()) }.socketFactory
                    } else {
                        SSLSocketFactory.getDefault() as SSLSocketFactory
                    }
                    val ssl = factory.createSocket(socket, sniHost, node.port, true) as SSLSocket
                    val params = ssl.sslParameters
                    if (sniHost.isNotBlank() && !sniHost.all { it.isDigit() || it == '.' || it == ':' }) {
                        runCatching { params.serverNames = listOf(SNIHostName(sniHost)) }
                    }
                    if (isWs) {
                        params.applicationProtocols = arrayOf("http/1.1")
                    }
                    ssl.sslParameters = params
                    ssl.startHandshake()
                    ssl
                } else {
                    socket
                }

                if (isWs) {
                    val keyBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
                    val wsKey = Base64.encodeToString(keyBytes, Base64.NO_WRAP)
                    val path = node.wsPath.ifBlank { "/" }.let { if (it.startsWith("/")) it else "/$it" }
                    val hostHeader = node.wsHost.ifBlank { node.sni.ifBlank { node.host } }
                    val req = buildString {
                        append("GET ").append(path).append(" HTTP/1.1\r\n")
                        append("Host: ").append(hostHeader).append("\r\n")
                        append("Upgrade: websocket\r\n")
                        append("Connection: Upgrade\r\n")
                        append("Sec-WebSocket-Key: ").append(wsKey).append("\r\n")
                        append("Sec-WebSocket-Version: 13\r\n\r\n")
                    }
                    val out = activeSocket.getOutputStream()
                    out.write(req.toByteArray(StandardCharsets.US_ASCII))
                    out.flush()
                    val firstLine = BufferedReader(InputStreamReader(activeSocket.getInputStream(), StandardCharsets.ISO_8859_1))
                        .readLine().orEmpty()
                    if (!firstLine.contains("101")) {
                        return@runCatching -1
                    }
                }
                ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
            } finally {
                runCatching { socket.close() }
            }
        }.getOrElse { -1 }
    }

    fun measureTcpPing(host: String, port: Int, timeoutMs: Int = 1500): Int {
        if (!isValidServerHost(host) || port !in 1..65535) return -1
        val socket = Socket()
        return try {
            val start = System.nanoTime()
            socket.connect(InetSocketAddress(host, port), timeoutMs)
            ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
        } catch (_: Exception) {
            -1
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun decodeBase64IfPossible(input: String): String {
        val compact = input.replace("\\s".toRegex(), "")
        if (compact.length < 12) return input
        if (compact.startsWith("{") || compact.startsWith("[")) return input
        if (compact.contains("://") && !compact.matches(Regex("^[A-Za-z0-9+/_=-]+$"))) return input
        return runCatching {
            val decoded = decodeBase64Flexible(compact)
            if (decoded.any { it.code < 9 || (it.code in 14..31) }) input else decoded
        }.getOrElse { input }
    }

    private fun decodeBase64Flexible(encoded: String): String {
        val clean = encoded.trim()
            .replace("\\s".toRegex(), "")
            .replace('-', '+')
            .replace('_', '/')
        val padded = when (clean.length % 4) {
            2 -> "$clean=="
            3 -> "$clean="
            else -> clean
        }
        val bytes = Base64.decode(padded, Base64.DEFAULT)
        return String(bytes, StandardCharsets.UTF_8)
    }

    private fun splitHostPort(hostPort: String, defaultPort: Int): Pair<String, Int> {
        val clean = hostPort.trim()
        return if (clean.startsWith("[")) {
            val host = clean.substringAfter("[").substringBefore("]")
            val portStr = clean.substringAfter("]:", "")
            if (portStr.isNotEmpty() && portStr.toIntOrNull() == null) return "" to -1
            host to (portStr.toIntOrNull() ?: defaultPort)
        } else {
            val lastColon = clean.lastIndexOf(':')
            if (lastColon > 0) {
                val host = clean.substring(0, lastColon)
                val portStr = clean.substring(lastColon + 1)
                val port = portStr.toIntOrNull() ?: return "" to -1
                host to port
            } else {
                clean to defaultPort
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
