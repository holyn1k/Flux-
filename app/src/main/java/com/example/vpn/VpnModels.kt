package com.example.vpn

const val DEFAULT_VPN_SUBSCRIPTION_URL = "https://mishagin-vpn.holyn1k3.workers.dev/"

enum class ProxyProtocol(val label: String, val directBridgeSupported: Boolean = true) {
    VLESS("VLESS", true),
    TROJAN("TROJAN", true),
    VMESS("VMESS", false),
    SHADOWSOCKS("SS", true),
    SOCKS5("SOCKS5", true),
    HTTP("HTTP", true),
    MTPROTO("MTPROTO", true),
    HYSTERIA2("HY2", false),
    TUIC("TUIC", false),
    WIREGUARD("WG", false),
    ANYTLS("ANYTLS", true),
    SSR("SSR", false),
    OTHER("PROXY", false)
}

data class VpnServerNode(
    val id: String,
    val name: String,
    val protocol: ProxyProtocol,
    val host: String,
    val port: Int,
    val uuidOrPassword: String = "",
    val secret: String = "",
    val username: String = "",
    val network: String = "tcp",
    val security: String = "none",
    val sni: String = "",
    val wsPath: String = "/",
    val wsHost: String = "",
    val allowInsecure: Boolean = false,
    val alpn: String = "",
    val flow: String = "",
    val fingerprint: String = "",
    val publicKey: String = "",
    val shortId: String = "",
    val extraInfo: String = "",
    val pingMs: Int = Int.MAX_VALUE,
    val rawUri: String = ""
) {
    val isLocallyTunnelable: Boolean
        get() = when (protocol) {
            ProxyProtocol.MTPROTO, ProxyProtocol.SOCKS5, ProxyProtocol.HTTP -> true
            ProxyProtocol.VLESS, ProxyProtocol.TROJAN, ProxyProtocol.ANYTLS -> {
                val net = network.lowercase()
                val sec = security.lowercase()
                (net in listOf("", "tcp", "raw", "ws", "httpupgrade")) && sec != "reality"
            }
            ProxyProtocol.SHADOWSOCKS -> {
                val cipher = secret.lowercase().ifBlank { "aes-256-gcm" }
                cipher in setOf(
                    "aes-128-gcm",
                    "aes-256-gcm",
                    "chacha20-ietf-poly1305",
                    "chacha20-poly1305",
                    "2022-blake3-aes-128-gcm",
                    "2022-blake3-aes-256-gcm",
                    "none",
                    "plain"
                )
            }
            else -> false
        }
}

sealed interface VpnConnectionState {
    data object Disconnected : VpnConnectionState
    data object WaitingPermission : VpnConnectionState
    data object FetchingSubscription : VpnConnectionState
    data class TestingServers(val total: Int) : VpnConnectionState
    data class Connecting(val server: VpnServerNode) : VpnConnectionState
    data class Connected(val server: VpnServerNode, val localSocksPort: Int) : VpnConnectionState
    data class SwitchingServer(val failedServer: VpnServerNode, val nextServer: VpnServerNode) : VpnConnectionState
    data class Error(val message: String) : VpnConnectionState
}

data class VpnUiState(
    val enabled: Boolean = false,
    val autoBypassEnabled: Boolean = true,
    val subscriptionUrl: String = DEFAULT_VPN_SUBSCRIPTION_URL,
    val connectionState: VpnConnectionState = VpnConnectionState.Disconnected,
    val servers: List<VpnServerNode> = emptyList(),
    val activeServerId: String? = null,
    val lastUpdatedMillis: Long = 0L
)
