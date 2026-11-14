package com.flux.shared

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSJSONSerialization
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.UIKit.UIDevice

actual fun platformLabel(): String = "${UIDevice.currentDevice.systemName} ${UIDevice.currentDevice.systemVersion}"

@OptIn(ExperimentalForeignApi::class)
actual fun decodeUtf8Base64(encoded: String): String? {
    val clean = encoded.trim()
        .filterNot { it.isWhitespace() }
        .replace('-', '+')
        .replace('_', '/')
    if (clean.isEmpty()) return null
    val padded = when (clean.length % 4) {
        2 -> "$clean=="
        3 -> "$clean="
        else -> clean
    }
    val data = NSData.create(base64EncodedString = padded, options = 0u) ?: return null
    return NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
}

private data class IosRankedNode(
    val node: SharedVpnNode,
    val priority: Int,
    val orderIndex: Int
)

@OptIn(ExperimentalForeignApi::class)
actual fun parsePlatformJsonConfigs(jsonText: String): List<SharedVpnNode> {
    val bytes = jsonText.encodeToByteArray()
    if (bytes.isEmpty()) return emptyList()
    val data = bytes.usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
    }
    val parsed = NSJSONSerialization.JSONObjectWithData(data, options = 0u, error = null) ?: return emptyList()

    val ranked = mutableListOf<IosRankedNode>()
    var seq = 0

    when (parsed) {
        is List<*> -> {
            for (item in parsed) {
                val map = item as? Map<*, *> ?: continue
                if (map.containsKey("outbounds") || map.containsKey("endpoints") || map.containsKey("proxies") || map.containsKey("servers")) {
                    for (r in parseIosRootObject(map)) {
                        ranked += r.copy(orderIndex = seq++)
                    }
                } else {
                    val rem = (map["remarks"] as? String).orEmpty().ifBlank { (map["name"] as? String).orEmpty() }
                    parseIosOutbound(map, rem, isPrimary = true)?.let {
                        ranked += IosRankedNode(it, 0, seq++)
                    }
                }
            }
        }
        is Map<*, *> -> {
            for (r in parseIosRootObject(parsed)) {
                ranked += r.copy(orderIndex = seq++)
            }
        }
    }

    if (ranked.isEmpty()) return emptyList()
    val byPriority = ranked.sortedWith(compareBy<IosRankedNode> { it.priority }.thenBy { it.orderIndex })
    val winning = LinkedHashMap<String, IosRankedNode>()
    for (entry in byPriority) {
        if (!SharedSubscriptionParser.isValidServerHost(entry.node.host) || entry.node.port !in 1..65535) continue
        val sig = SharedSubscriptionParser.buildEndpointSignature(entry.node)
        if (!winning.containsKey(sig)) winning[sig] = entry
    }
    return winning.values.sortedBy { it.orderIndex }.map { it.node }
}

private fun parseIosRootObject(root: Map<*, *>): List<IosRankedNode> {
    val list = mutableListOf<IosRankedNode>()
    val remarks = ((root["remarks"] as? String).orEmpty().ifBlank { (root["name"] as? String).orEmpty() }).trim()
    val isAuto = SharedSubscriptionParser.isAutoGroupRemarks(remarks)
    var idx = 0

    fun addArray(arr: List<*>?) {
        if (arr == null) return
        for (raw in arr) {
            val obj = raw as? Map<*, *> ?: continue
            val tag = (obj["tag"] as? String).orEmpty().trim()
            val isPrimary = idx == 0 || tag.equals("proxy", ignoreCase = true)
            parseIosOutbound(obj, remarks, isPrimary)?.let { node ->
                val prio = when {
                    isPrimary && !isAuto -> 0
                    !isPrimary && !isAuto -> 1
                    isPrimary && isAuto -> 2
                    else -> 3
                }
                list += IosRankedNode(node, prio, 0)
                idx++
            }
        }
    }

    addArray((root["outbounds"] as? List<*>) ?: (root["servers"] as? List<*>) ?: (root["proxies"] as? List<*>))
    addArray(root["endpoints"] as? List<*>)
    if (list.isEmpty()) {
        parseIosOutbound(root, remarks, isPrimary = true)?.let {
            list += IosRankedNode(it, if (isAuto) 2 else 0, 0)
        }
    }
    return list
}

private fun asInt(v: Any?, fallback: Int): Int = when (v) {
    is Number -> v.toInt()
    is String -> v.toIntOrNull() ?: fallback
    else -> fallback
}

private fun asBool(v: Any?): Boolean = when (v) {
    is Boolean -> v
    is Number -> v.toInt() != 0
    is String -> v.equals("true", true) || v == "1"
    else -> false
}

private fun parseIosOutbound(obj: Map<*, *>, parentRemarks: String, isPrimary: Boolean): SharedVpnNode? {
    val type = ((obj["type"] as? String).orEmpty().ifBlank { (obj["protocol"] as? String).orEmpty() }).lowercase()
    if (type in listOf("direct", "block", "dns", "selector", "urltest", "freedom", "blackhole", "fragment")) {
        return null
    }
    val rawTag = (obj["tag"] as? String).orEmpty().trim()
    val settings = obj["settings"] as? Map<*, *>
    if (settings != null) {
        val stream = obj["streamSettings"] as? Map<*, *>
        val network = (stream?.get("network") as? String).orEmpty().lowercase().ifBlank { "tcp" }
        val security = (stream?.get("security") as? String).orEmpty().lowercase().ifBlank { "none" }
        val tlsObj = (stream?.get("tlsSettings") as? Map<*, *>) ?: (stream?.get("realitySettings") as? Map<*, *>)
        val wsObj = (stream?.get("wsSettings") as? Map<*, *>) ?: (stream?.get("httpupgradeSettings") as? Map<*, *>)
        val wsHeaders = wsObj?.get("headers") as? Map<*, *>
        val grpcObj = stream?.get("grpcSettings") as? Map<*, *>
        val alpn = when (val rawAlpn = tlsObj?.get("alpn")) {
            is List<*> -> rawAlpn.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }.joinToString(",")
            is String -> rawAlpn.trim()
            else -> ""
        }
        val vnext = settings["vnext"] as? List<*>
        if (!vnext.isNullOrEmpty()) {
            val n = vnext[0] as? Map<*, *>
            val addr = (n?.get("address") as? String).orEmpty().trim()
            val port = asInt(n?.get("port"), 443)
            val users = n?.get("users") as? List<*>
            val u = users?.firstOrNull() as? Map<*, *>
            val uuid = (u?.get("id") as? String).orEmpty().trim()
            if (addr.isNotBlank() && port > 0) {
                val proto = when (type) {
                    "vmess" -> SharedProxyProtocol.VMESS
                    "trojan" -> SharedProxyProtocol.TROJAN
                    else -> SharedProxyProtocol.VLESS
                }
                val sni = (tlsObj?.get("serverName") as? String).orEmpty().ifBlank { addr }
                val wsHost = (wsHeaders?.get("Host") as? String).orEmpty()
                    .ifBlank { (wsHeaders?.get("host") as? String).orEmpty() }
                    .ifBlank { (wsObj?.get("host") as? String).orEmpty() }
                    .ifBlank { sni }
                val wsPath = (wsObj?.get("path") as? String).orEmpty()
                    .ifBlank { (grpcObj?.get("serviceName") as? String).orEmpty() }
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
                    allowInsecure = asBool(tlsObj?.get("allowInsecure")),
                    alpn = alpn,
                    flow = (u?.get("flow") as? String).orEmpty(),
                    fingerprint = (tlsObj?.get("fingerprint") as? String).orEmpty(),
                    publicKey = (tlsObj?.get("publicKey") as? String).orEmpty(),
                    shortId = (tlsObj?.get("shortId") as? String).orEmpty(),
                    extraInfo = SharedSubscriptionParser.buildExtraInfo(network, security)
                )
            }
        }
    }

    val server = ((obj["server"] as? String).orEmpty()
        .ifBlank { (obj["host"] as? String).orEmpty() }
        .ifBlank { (obj["address"] as? String).orEmpty() }).trim()
    val port = asInt(obj["server_port"] ?: obj["port"], 443)
    if (server.isNotBlank() && port > 0) {
        val proto = SharedSubscriptionParser.mapProtocolType(type)
        val tlsObj = obj["tls"] as? Map<*, *>
        val transportObj = obj["transport"] as? Map<*, *>
        val realityObj = tlsObj?.get("reality") as? Map<*, *>
        val sec = when {
            asBool(realityObj?.get("enabled")) -> "reality"
            asBool(tlsObj?.get("enabled")) -> "tls"
            else -> "none"
        }
        val net = (transportObj?.get("type") as? String).orEmpty().lowercase().ifBlank { "tcp" }
        return SharedVpnNode(
            id = "${proto.name}_${server}_${port}_$net",
            name = SharedSubscriptionParser.resolveOutboundDisplayName(rawTag, parentRemarks, server, port, isPrimary),
            protocol = proto,
            host = server,
            port = port,
            uuidOrPassword = ((obj["uuid"] as? String).orEmpty().ifBlank { (obj["password"] as? String).orEmpty() }),
            secret = ((obj["method"] as? String).orEmpty().ifBlank { (obj["secret"] as? String).orEmpty() }),
            username = (obj["username"] as? String).orEmpty(),
            network = net,
            security = sec,
            sni = (tlsObj?.get("server_name") as? String).orEmpty().ifBlank { server },
            wsPath = (transportObj?.get("path") as? String).orEmpty().ifBlank { "/" },
            publicKey = (realityObj?.get("public_key") as? String).orEmpty(),
            shortId = (realityObj?.get("short_id") as? String).orEmpty(),
            extraInfo = SharedSubscriptionParser.buildExtraInfo(net, sec)
        )
    }

    val vmessHost = (obj["add"] as? String).orEmpty().trim()
    val vmessPort = asInt(obj["port"], 0)
    val vmessId = (obj["id"] as? String).orEmpty().trim()
    if (vmessHost.isNotBlank() && vmessPort > 0 && vmessId.isNotBlank()) {
        val net = (obj["net"] as? String).orEmpty().lowercase().ifBlank { "tcp" }
        val sec = if ((obj["tls"] as? String).equals("tls", true)) "tls" else "none"
        val sni = (obj["sni"] as? String).orEmpty().ifBlank { (obj["host"] as? String).orEmpty() }.ifBlank { vmessHost }
        return SharedVpnNode(
            id = "VMESS_${vmessHost}_${vmessPort}_${vmessId.take(8)}_$net",
            name = (obj["ps"] as? String).orEmpty().ifBlank { "$vmessHost:$vmessPort" },
            protocol = SharedProxyProtocol.VMESS,
            host = vmessHost,
            port = vmessPort,
            uuidOrPassword = vmessId,
            network = net,
            security = sec,
            sni = sni,
            wsPath = (obj["path"] as? String).orEmpty().ifBlank { "/" },
            wsHost = (obj["host"] as? String).orEmpty().ifBlank { sni },
            extraInfo = SharedSubscriptionParser.buildExtraInfo(net, sec)
        )
    }
    return null
}
