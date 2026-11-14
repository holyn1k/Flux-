package com.flux.shared

object SharedSubscriptionParser {

    private val URI_EXTRACT_REGEX = Regex(
        """(?:vless|trojan|vmess|ss|ssr|socks5|socks4|socks|hy2|hysteria2|tuic|wireguard|wg|anytls)://[^\s"'<>)]+|tg://proxy\?[^\s"'<>)]+|https?://t\.me/proxy\?[^\s"'<>)]+""",
        RegexOption.IGNORE_CASE
    )

    fun isValidServerHost(host: String): Boolean {
        val h = host.trim()
        if (h.isBlank() || h.length > 253) return false
        if (h.any { it.isWhitespace() || it in setOf('{', '}', '$', '<', '>', '"', '\'', '\\', '`', ';') }) {
            return false
        }
        val lower = h.lowercase()
        if (lower == "localhost" || lower.contains(':')) return true
        if (!lower.contains('.') || lower.startsWith('.') || lower.endsWith('.')) return false
        return lower.all { it.isLetterOrDigit() || it == '.' || it == '-' || it == '_' }
    }

    fun isGenericOutboundTag(tag: String): Boolean {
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

    fun isAutoGroupRemarks(remarks: String): Boolean {
        val r = remarks.lowercase()
        return r.contains("авто") || r.contains("случайный") || r.contains("auto") || r.contains("random")
    }

    fun resolveOutboundDisplayName(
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

    fun mapProtocolType(type: String): SharedProxyProtocol {
        val t = type.lowercase()
        return when {
            t.contains("vless") -> SharedProxyProtocol.VLESS
            t.contains("trojan") -> SharedProxyProtocol.TROJAN
            t.contains("vmess") -> SharedProxyProtocol.VMESS
            t.contains("shadowsocksr") || t == "ssr" -> SharedProxyProtocol.SSR
            t == "ss" || t.contains("shadowsocks") -> SharedProxyProtocol.SHADOWSOCKS
            t.contains("hysteria2") || t == "hy2" -> SharedProxyProtocol.HYSTERIA2
            t.contains("tuic") -> SharedProxyProtocol.TUIC
            t.contains("wireguard") || t == "wg" -> SharedProxyProtocol.WIREGUARD
            t.contains("anytls") -> SharedProxyProtocol.ANYTLS
            t.contains("http") -> SharedProxyProtocol.HTTP
            t.contains("mtproto") -> SharedProxyProtocol.MTPROTO
            t.contains("socks") -> SharedProxyProtocol.SOCKS5
            else -> SharedProxyProtocol.OTHER
        }
    }

    fun buildExtraInfo(network: String, security: String): String {
        val parts = buildList {
            if (network.isNotBlank()) add(network.uppercase())
            if (security.isNotBlank() && security != "none") add(security.uppercase())
        }
        return parts.joinToString(" • ")
    }

    fun parseSubscriptionContent(rawBody: String): List<SharedVpnNode> {
        val trimmed = rawBody.removePrefix("\uFEFF").trim()
        if (trimmed.isEmpty()) return emptyList()

        val results = mutableListOf<SharedVpnNode>()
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
            val layerNodes = mutableListOf<SharedVpnNode>()

            if (t.startsWith("{") || t.startsWith("[")) {
                layerNodes += parsePlatformJsonConfigs(t)
            }
            if (layerNodes.isEmpty() && (t.contains("proxies:") || t.contains("- name:") || t.contains("- {"))) {
                layerNodes += parseClashYaml(t)
            }
            if (layerNodes.isEmpty() && t.contains("[Interface]", ignoreCase = true) && t.contains("[Peer]", ignoreCase = true)) {
                parseWireGuardIni(t)?.let { layerNodes += it }
            }
            if (layerNodes.isEmpty()) {
                val lines = t.lines()
                    .map { cleanLineToken(it) }
                    .filter { it.isNotBlank() && !it.startsWith("#") && !it.startsWith("//") }
                for (line in lines) {
                    parseSingleUri(line)?.let { layerNodes += it }
                }
            }
            if (layerNodes.isEmpty()) {
                val normalized = t.replace("\\/", "/").replace("\\u0026", "&").replace("&amp;", "&")
                URI_EXTRACT_REGEX.findAll(normalized).forEach { match ->
                    val token = match.value.trimEnd(',', ';', '"', '\'', ')', ']')
                    parseSingleUri(token)?.let { layerNodes += it }
                }
            }
            results += layerNodes
        }
        return deduplicateNodes(results)
    }

    fun deduplicateNodes(nodes: List<SharedVpnNode>): List<SharedVpnNode> {
        val filtered = nodes.filter { isValidServerHost(it.host) && it.port in 1..65535 }
        val byEndpoint = LinkedHashMap<String, SharedVpnNode>()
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
            val hash = buildEndpointSignature(node).hashCode().toUInt().toString(16)
            var uid = "${node.protocol.name}_${node.host}_${node.port}_$hash"
            if (!usedIds.add(uid)) {
                uid = "${uid}_$idx"
                usedIds.add(uid)
            }
            node.copy(id = uid)
        }
    }

    fun buildEndpointSignature(node: SharedVpnNode): String = listOf(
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

    fun parseSingleUri(uri: String): SharedVpnNode? {
        val lower = uri.lowercase()
        return when {
            lower.startsWith("vless://") -> parseStandardProxyUri(uri, SharedProxyProtocol.VLESS, 443, "none")
            lower.startsWith("trojan://") -> parseStandardProxyUri(uri, SharedProxyProtocol.TROJAN, 443, "tls")
            lower.startsWith("hy2://") || lower.startsWith("hysteria2://") ->
                parseStandardProxyUri(uri, SharedProxyProtocol.HYSTERIA2, 443, "tls")
            lower.startsWith("tuic://") -> parseStandardProxyUri(uri, SharedProxyProtocol.TUIC, 443, "tls")
            lower.startsWith("anytls://") -> parseStandardProxyUri(uri, SharedProxyProtocol.ANYTLS, 443, "tls")
            lower.startsWith("wireguard://") || lower.startsWith("wg://") ->
                parseStandardProxyUri(uri, SharedProxyProtocol.WIREGUARD, 51820, "none")
            lower.startsWith("socks5://") || lower.startsWith("socks4://") || lower.startsWith("socks://") ->
                parseSocksOrHttp(uri, SharedProxyProtocol.SOCKS5)
            lower.startsWith("http://") || lower.startsWith("https://") -> {
                if (lower.contains("t.me/proxy")) parseMtproto(uri)
                else parseSocksOrHttp(uri, SharedProxyProtocol.HTTP)
            }
            lower.startsWith("tg://proxy") -> parseMtproto(uri)
            lower.startsWith("ss://") -> parseShadowsocks(uri)
            lower.startsWith("vmess://") -> parseVmess(uri)
            else -> null
        }
    }

    private fun parseStandardProxyUri(
        raw: String,
        protocol: SharedProxyProtocol,
        defaultPort: Int,
        defaultSecurity: String
    ): SharedVpnNode? {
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
                    SharedProxyProtocol.HYSTERIA2, SharedProxyProtocol.TUIC, SharedProxyProtocol.WIREGUARD -> "udp"
                    else -> "tcp"
                }
            }
        val sni = params["sni"].orEmpty()
            .ifBlank { params["peer"].orEmpty() }
            .ifBlank { params["servername"].orEmpty() }
            .ifBlank { host }
        val wsHost = params["host"].orEmpty().ifBlank { sni }
        val wsPath = urlDecode(params["path"].orEmpty().ifBlank { params["serviceName"].orEmpty() }).ifBlank { "/" }
        val insecure = params["allowInsecure"] == "1" || params["allowInsecure"] == "true" ||
            params["insecure"] == "1" || params["insecure"] == "true"
        val uuidOrPass = if (protocol == SharedProxyProtocol.TUIC && userInfo.contains(":")) {
            urlDecode(userInfo.substringBefore(":"))
        } else {
            urlDecode(userInfo)
        }
        val secret = if (protocol == SharedProxyProtocol.TUIC && userInfo.contains(":")) {
            urlDecode(userInfo.substringAfter(":"))
        } else {
            params["obfs-password"].orEmpty()
        }
        return SharedVpnNode(
            id = "${protocol.name}_${host}_${port}_${uuidOrPass.take(8)}_$network",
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
            alpn = params["alpn"].orEmpty(),
            flow = params["flow"].orEmpty(),
            fingerprint = params["fp"].orEmpty(),
            publicKey = params["pbk"].orEmpty().ifBlank { params["publickey"].orEmpty() },
            shortId = params["sid"].orEmpty(),
            extraInfo = buildExtraInfo(network, security),
            rawUri = raw
        )
    }

    private fun parseVmess(raw: String): SharedVpnNode? {
        val payload = raw.substringAfter("://").trim()
        if (payload.contains("@") && !payload.startsWith("ey")) {
            return parseStandardProxyUri(raw, SharedProxyProtocol.VMESS, 443, "none")
        }
        val decoded = decodeUtf8Base64(payload.substringBefore("#")) ?: return null
        return parsePlatformJsonConfigs(decoded).firstOrNull()?.copy(rawUri = raw)
    }

    private fun parseShadowsocks(raw: String): SharedVpnNode? {
        val body = raw.substringAfter("://")
        val name = urlDecode(body.substringAfter("#", ""))
        val core = body.substringBefore("#").substringBefore("?")
        val method: String
        val password: String
        val host: String
        val port: Int
        if (core.contains("@")) {
            val userPart = urlDecode(core.substringBeforeLast("@"))
            val decodedUser = if (userPart.contains(":")) userPart else (decodeUtf8Base64(userPart) ?: return null)
            method = decodedUser.substringBefore(":").lowercase().trim()
            password = decodedUser.substringAfter(":", "")
            val hp = splitHostPort(core.substringAfterLast("@"), 8388)
            host = hp.first; port = hp.second
        } else {
            val decodedAll = decodeUtf8Base64(core) ?: return null
            if (!decodedAll.contains("@")) return null
            val userPart = decodedAll.substringBeforeLast("@")
            method = userPart.substringBefore(":").lowercase().trim()
            password = userPart.substringAfter(":", "")
            val hp = splitHostPort(decodedAll.substringAfterLast("@"), 8388)
            host = hp.first; port = hp.second
        }
        if (host.isBlank() || port <= 0) return null
        return SharedVpnNode(
            id = "SS_${host}_${port}_$method",
            name = name.ifBlank { "$host:$port" },
            protocol = SharedProxyProtocol.SHADOWSOCKS,
            host = host,
            port = port,
            uuidOrPassword = password,
            secret = method,
            extraInfo = method,
            rawUri = raw
        )
    }

    private fun parseSocksOrHttp(raw: String, protocol: SharedProxyProtocol): SharedVpnNode? {
        val scheme = raw.substringBefore("://").lowercase()
        val after = raw.substringAfter("://")
        val frag = urlDecode(after.substringAfter("#", ""))
        val main = after.substringBefore("#").substringBefore("?")
        val userPart = if ('@' in main) main.substringBeforeLast("@") else ""
        val hostPart = if ('@' in main) main.substringAfterLast("@") else main
        val defaultPort = when {
            protocol == SharedProxyProtocol.SOCKS5 -> 1080
            scheme == "https" -> 443
            else -> 8080
        }
        val (host, port) = splitHostPort(hostPart, defaultPort)
        if (host.isBlank() || port <= 0) return null
        if (protocol == SharedProxyProtocol.HTTP && userPart.isBlank() && ':' !in hostPart) return null

        val user = if (':' in userPart) urlDecode(userPart.substringBefore(":")) else urlDecode(userPart)
        val pass = if (':' in userPart) urlDecode(userPart.substringAfter(":")) else ""
        val sec = if (scheme == "https") "tls" else "none"
        return SharedVpnNode(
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
    }

    private fun parseMtproto(raw: String): SharedVpnNode? {
        val params = parseQueryParams(raw.substringAfter("?", ""))
        val server = params["server"].orEmpty().trim()
        val port = params["port"]?.toIntOrNull() ?: 443
        val secret = params["secret"].orEmpty().trim()
        if (server.isBlank() || secret.isBlank()) return null
        return SharedVpnNode(
            id = "MTPROTO_${server}_$port",
            name = "Telegram MTProto ($server)",
            protocol = SharedProxyProtocol.MTPROTO,
            host = server,
            port = port,
            secret = secret,
            extraInfo = "TG native",
            rawUri = raw
        )
    }

    private fun parseWireGuardIni(iniText: String): SharedVpnNode? {
        var endpoint = ""
        var pubKey = ""
        var privKey = ""
        for (line in iniText.lines().map { it.trim() }) {
            when {
                line.startsWith("Endpoint", ignoreCase = true) -> endpoint = line.substringAfter("=").trim()
                line.startsWith("PublicKey", ignoreCase = true) -> pubKey = line.substringAfter("=").trim()
                line.startsWith("PrivateKey", ignoreCase = true) -> privKey = line.substringAfter("=").trim()
            }
        }
        if (endpoint.isBlank()) return null
        val (host, port) = splitHostPort(endpoint, 51820)
        if (host.isBlank() || port <= 0) return null
        return SharedVpnNode(
            id = "WG_${host}_$port",
            name = "WireGuard ($host)",
            protocol = SharedProxyProtocol.WIREGUARD,
            host = host,
            port = port,
            uuidOrPassword = privKey,
            publicKey = pubKey,
            network = "udp",
            extraInfo = "WireGuard",
            rawUri = iniText
        )
    }

    private fun parseClashYaml(yaml: String): List<SharedVpnNode> {
        val list = mutableListOf<SharedVpnNode>()
        var current: MutableMap<String, String>? = null
        fun flush() {
            val map = current ?: return
            val host = map["server"].orEmpty().trim()
            val port = map["port"]?.toIntOrNull() ?: return
            val type = map["type"].orEmpty().lowercase()
            if (host.isBlank() || port <= 0 || type.isBlank()) return
            val protocol = mapProtocolType(type)
            val tls = map["tls"] == "true" || protocol in listOf(
                SharedProxyProtocol.TROJAN,
                SharedProxyProtocol.HYSTERIA2,
                SharedProxyProtocol.TUIC,
                SharedProxyProtocol.ANYTLS
            )
            val sec = if (map["public-key"] != null && protocol == SharedProxyProtocol.VLESS) "reality" else if (tls) "tls" else "none"
            val sni = map["sni"].orEmpty().ifBlank { map["servername"].orEmpty() }.ifBlank { host }
            val net = map["network"].orEmpty().lowercase().ifBlank {
                if (protocol in listOf(SharedProxyProtocol.HYSTERIA2, SharedProxyProtocol.TUIC, SharedProxyProtocol.WIREGUARD)) "udp" else "tcp"
            }
            list += SharedVpnNode(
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
        for (rawLine in yaml.lines()) {
            val line = rawLine.trim()
            if (line.startsWith("- {") && line.endsWith("}")) {
                flush()
                val map = mutableMapOf<String, String>()
                line.removePrefix("- {").removeSuffix("}").split(",").forEach { pair ->
                    val k = pair.substringBefore(":").trim().trim('"', '\'')
                    val v = pair.substringAfter(":", "").trim().trim('"', '\'')
                    if (k.isNotEmpty()) map[k] = v
                }
                current = map
                flush()
                current = null
            } else if (line.startsWith("- name:")) {
                flush()
                current = mutableMapOf("name" to line.substringAfter("- name:").trim().trim('"', '\''))
            } else if (current != null && line.contains(":") && !line.startsWith("#")) {
                val k = line.substringBefore(":").trim().trim('"', '\'')
                val v = line.substringAfter(":", "").trim().trim('"', '\'')
                if (v.isNotEmpty() && !v.startsWith("{")) current[k] = v
            }
        }
        flush()
        return list
    }

    private fun cleanLineToken(raw: String): String {
        var s = raw.trim()
        if (s.startsWith("- ")) s = s.removePrefix("- ").trim()
        if ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'"))) {
            s = s.substring(1, s.length - 1).trim()
        }
        return s.replace("&amp;", "&").replace("\\u0026", "&")
    }

    private fun decodeBase64IfPossible(input: String): String {
        val compact = input.filterNot { it.isWhitespace() }
        if (compact.length < 12 || compact.startsWith("{") || compact.startsWith("[")) return input
        if (compact.contains("://") && !compact.all { it.isLetterOrDigit() || it in "+/_=-" }) return input
        val decoded = decodeUtf8Base64(compact) ?: return input
        return if (decoded.any { it.code < 9 || (it.code in 14..31) }) input else decoded
    }

    private fun splitHostPort(hostPort: String, defaultPort: Int): Pair<String, Int> {
        val clean = hostPort.trim()
        return if (clean.startsWith("[")) {
            val host = clean.substringAfter("[").substringBefore("]")
            val portStr = clean.substringAfter("]:", "")
            if (portStr.isNotEmpty() && portStr.toIntOrNull() == null) "" to -1
            else host to (portStr.toIntOrNull() ?: defaultPort)
        } else {
            val lastColon = clean.lastIndexOf(':')
            if (lastColon > 0) {
                val host = clean.substring(0, lastColon)
                val port = clean.substring(lastColon + 1).toIntOrNull() ?: return "" to -1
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
        val sb = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            when {
                c == '+' -> {
                    sb.append(' ')
                    i++
                }
                c == '%' && i + 2 < value.length -> {
                    val bytes = mutableListOf<Byte>()
                    while (i + 2 < value.length && value[i] == '%') {
                        val hex = value.substring(i + 1, i + 3).toIntOrNull(16) ?: break
                        bytes.add(hex.toByte())
                        i += 3
                    }
                    if (bytes.isNotEmpty()) {
                        sb.append(bytes.toByteArray().decodeToString())
                    } else {
                        sb.append(c)
                        i++
                    }
                }
                else -> {
                    sb.append(c)
                    i++
                }
            }
        }
        return sb.toString()
    }
}
