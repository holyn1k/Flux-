package com.example.vpn

const val DEFAULT_VPN_SUBSCRIPTION_URL = "https://mishagin-vpn.holyn1k3.workers.dev/"

enum class ProxyProtocol(val label: String) {
    VLESS("VLESS"),
    TROJAN("TROJAN"),
    VMESS("VMESS"),
    SHADOWSOCKS("SS"),
    SOCKS5("SOCKS5"),
    HTTP("HTTP"),
    MTPROTO("MTPROTO")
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
    val pingMs: Int = Int.MAX_VALUE,
    val rawUri: String = ""
)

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
