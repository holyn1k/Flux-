package com.flux.shared

import android.os.Build
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets

actual fun platformLabel(): String = "Android ${Build.VERSION.RELEASE}"

actual fun decodeUtf8Base64(encoded: String): String? {
    return runCatching {
        val clean = encoded.trim()
            .filterNot { it.isWhitespace() }
            .replace('-', '+')
            .replace('_', '/')
        val padded = when (clean.length % 4) {
            2 -> "$clean=="
            3 -> "$clean="
            else -> clean
        }
        val bytes = Base64.decode(padded, Base64.DEFAULT)
        String(bytes, StandardCharsets.UTF_8)
    }.getOrNull()
}

private data class AndroidRankedNode(
    val node: SharedVpnNode,
    val priority: Int,
    val orderIndex: Int
)

actual fun parsePlatformJsonConfigs(jsonText: String): List<SharedVpnNode> {
    val ranked = mutableListOf<AndroidRankedNode>()
    var seq = 0
    runCatching {
        if (jsonText.startsWith("[")) {
            val arr = JSONArray(jsonText)
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { obj ->
                    if (obj.has("outbounds") || obj.has("endpoints") || obj.has("proxies") || obj.has("servers")) {
                        for (item in parseAndroidRootObject(obj)) {
                            ranked += item.copy(orderIndex = seq++)
                        }
                    } else {
                        val rem = obj.optString("remarks").ifBlank { obj.optString("name") }
                        parseAndroidOutbound(obj, rem, isPrimary = true)?.let {
                            ranked += AndroidRankedNode(it, 0, seq++)
                        }
                    }
                }
            }
        } else {
            val root = JSONObject(jsonText)
            for (item in parseAndroidRootObject(root)) {
                ranked += item.copy(orderIndex = seq++)
            }
        }
    }
    if (ranked.isEmpty()) return emptyList()
    val byPriority = ranked.sortedWith(compareBy<AndroidRankedNode> { it.priority }.thenBy { it.orderIndex })
    val winning = LinkedHashMap<String, AndroidRankedNode>()
    for (entry in byPriority) {
        if (!SharedSubscriptionParser.isValidServerHost(entry.node.host) || entry.node.port !in 1..65535) continue
        val sig = SharedSubscriptionParser.buildEndpointSignature(entry.node)
        if (!winning.containsKey(sig)) winning[sig] = entry
    }
    return winning.values.sortedBy { it.orderIndex }.map { it.node }
}

private fun parseAndroidRootObject(root: JSONObject): List<AndroidRankedNode> {
    val list = mutableListOf<AndroidRankedNode>()
    val remarks = root.optString("remarks").ifBlank { root.optString("name") }.trim()
    val isAuto = SharedSubscriptionParser.isAutoGroupRemarks(remarks)
    var idx = 0

    fun addArray(arr: JSONArray?) {
        if (arr == null) return
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.let { obj ->
                val tag = obj.optString("tag").trim()
                val isPrimary = idx == 0 || tag.equals("proxy", ignoreCase = true)
                parseAndroidOutbound(obj, remarks, isPrimary)?.let { node ->
                    val prio = when {
                        isPrimary && !isAuto -> 0
                        !isPrimary && !isAuto -> 1
                        isPrimary && isAuto -> 2
                        else -> 3
                    }
                    list += AndroidRankedNode(node, prio, 0)
                    idx++
                }
            }
        }
    }
    addArray(root.optJSONArray("outbounds") ?: root.optJSONArray("servers") ?: root.optJSONArray("proxies"))
    addArray(root.optJSONArray("endpoints"))
    if (list.isEmpty()) {
        parseAndroidOutbound(root, remarks, isPrimary = true)?.let {
            list += AndroidRankedNode(it, if (isAuto) 2 else 0, 0)
        }
    }
    return list
}

private fun extractAndroidAlpn(tlsObj: JSONObject?): String {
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

private fun parseAndroidOutbound(obj: JSONObject, parentRemarks: String, isPrimary: Boolean): SharedVpnNode? {
    val type = obj.optString("type").ifBlank { obj.optString("protocol") }.lowercase()
    if (type in listOf("direct", "block", "dns", "selector", "urltest", "freedom", "blackhole", "fragment")) {
        return null
    }
    val rawTag = obj.optString("tag").trim()

    val settingsObj = obj.optJSONObject("settings")
    if (settingsObj != null) {
        val stream = obj.optJSONObject("streamSettings")
        val network = stream?.optString("network").orEmpty().lowercase().ifBlank { "tcp" }
        val security = stream?.optString("security").orEmpty().lowercase().ifBlank { "none" }
        val tlsObj = stream?.optJSONObject("tlsSettings") ?: stream?.optJSONObject("realitySettings")
        val wsObj = stream?.optJSONObject("wsSettings") ?: stream?.optJSONObject("httpupgradeSettings")
        val wsHeaders = wsObj?.optJSONObject("headers")
        val grpcObj = stream?.optJSONObject("grpcSettings")
        val alpn = extractAndroidAlpn(tlsObj)

        val vnext = settingsObj.optJSONArray("vnext")
        if (vnext != null && vnext.length() > 0) {
            val n = vnext.optJSONObject(0)
            val addr = n?.optString("address").orEmpty().trim()
            val port = n?.optInt("port", 443) ?: 443
            val u = n?.optJSONArray("users")?.optJSONObject(0)
            val uuid = u?.optString("id").orEmpty().trim()
            if (addr.isNotBlank() && port > 0) {
                val proto = when (type) {
                    "vmess" -> SharedProxyProtocol.VMESS
                    "trojan" -> SharedProxyProtocol.TROJAN
                    else -> SharedProxyProtocol.VLESS
                }
                val sni = tlsObj?.optString("serverName").orEmpty().ifBlank { addr }
                val wsHost = wsHeaders?.optString("Host").orEmpty()
                    .ifBlank { wsHeaders?.optString("host").orEmpty() }
                    .ifBlank { wsObj?.optString("host").orEmpty() }
                    .ifBlank { sni }
                val wsPath = wsObj?.optString("path").orEmpty()
                    .ifBlank { grpcObj?.optString("serviceName").orEmpty() }
                    .ifBlank { "/" }
                return SharedVpnNode(
                    id = "${proto.name}_${addr}_${port}_${uuid.take(8)}_$network",
                    name = SharedSubscriptionParser.resolveOutboundDisplayName(rawTag, parentRemarks, addr, port, isPrimary),
                    protocol = proto,
                    host = addr,
                    port = port,
                    uuidOrPassword = uuid,
                    network = network,
                    security = security,
                    sni = sni,
                    wsPath = wsPath,
                    wsHost = wsHost,
                    allowInsecure = tlsObj?.optBoolean("allowInsecure") == true,
                    alpn = alpn,
                    flow = u?.optString("flow").orEmpty(),
                    fingerprint = tlsObj?.optString("fingerprint").orEmpty(),
                    publicKey = tlsObj?.optString("publicKey").orEmpty(),
                    shortId = tlsObj?.optString("shortId").orEmpty(),
                    extraInfo = SharedSubscriptionParser.buildExtraInfo(network, security)
                )
            }
        }
    }

    // Sing-box / generic fallback
    val server = obj.optString("server").ifBlank { obj.optString("host") }.ifBlank { obj.optString("address") }.trim()
    val port = obj.optInt("server_port", obj.optInt("port", 443))
    if (server.isNotBlank() && port > 0) {
        val proto = SharedSubscriptionParser.mapProtocolType(type)
        val tlsObj = obj.optJSONObject("tls")
        val transportObj = obj.optJSONObject("transport")
        val sni = tlsObj?.optString("server_name").orEmpty().ifBlank { server }
        val realityObj = tlsObj?.optJSONObject("reality")
        val sec = when {
            realityObj?.optBoolean("enabled") == true -> "reality"
            tlsObj?.optBoolean("enabled") == true -> "tls"
            else -> "none"
        }
        val net = transportObj?.optString("type").orEmpty().lowercase().ifBlank { "tcp" }
        return SharedVpnNode(
            id = "${proto.name}_${server}_${port}_$net",
            name = SharedSubscriptionParser.resolveOutboundDisplayName(rawTag, parentRemarks, server, port, isPrimary),
            protocol = proto,
            host = server,
            port = port,
            uuidOrPassword = obj.optString("uuid").ifBlank { obj.optString("password") },
            secret = obj.optString("method").ifBlank { obj.optString("secret") },
            username = obj.optString("username"),
            network = net,
            security = sec,
            sni = sni,
            wsPath = transportObj?.optString("path").orEmpty().ifBlank { "/" },
            publicKey = realityObj?.optString("public_key").orEmpty(),
            shortId = realityObj?.optString("short_id").orEmpty(),
            extraInfo = SharedSubscriptionParser.buildExtraInfo(net, sec)
        )
    }

    // VMess flat JSON ("add", "port", "id", "ps")
    val vmessHost = obj.optString("add").trim()
    val vmessPort = obj.optInt("port", obj.optString("port").toIntOrNull() ?: 0)
    val vmessId = obj.optString("id").trim()
    if (vmessHost.isNotBlank() && vmessPort > 0 && vmessId.isNotBlank()) {
        val net = obj.optString("net").lowercase().ifBlank { "tcp" }
        val sec = if (obj.optString("tls").equals("tls", true)) "tls" else "none"
        val sni = obj.optString("sni").ifBlank { obj.optString("host") }.ifBlank { vmessHost }
        return SharedVpnNode(
            id = "VMESS_${vmessHost}_${vmessPort}_${vmessId.take(8)}_$net",
            name = obj.optString("ps").ifBlank { "$vmessHost:$vmessPort" },
            protocol = SharedProxyProtocol.VMESS,
            host = vmessHost,
            port = vmessPort,
            uuidOrPassword = vmessId,
            network = net,
            security = sec,
            sni = sni,
            wsPath = obj.optString("path").ifBlank { "/" },
            wsHost = obj.optString("host").ifBlank { sni },
            extraInfo = SharedSubscriptionParser.buildExtraInfo(net, sec)
        )
    }
    return null
}
