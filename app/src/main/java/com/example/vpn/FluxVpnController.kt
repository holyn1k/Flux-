package com.example.vpn

import android.app.Application
import android.content.Intent
import android.net.VpnService
import com.example.data.ConnectionUiState
import com.example.data.PreferencesRepository
import com.example.data.TdLibClientManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class FluxVpnController(
    private val app: Application,
    private val td: TdLibClientManager,
    private val prefsRepo: PreferencesRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _vpnState = MutableStateFlow(VpnUiState())
    val vpnState: StateFlow<VpnUiState> = _vpnState.asStateFlow()

    private val _vpnPermissionRequest = MutableSharedFlow<Intent>(extraBufferCapacity = 4)
    val vpnPermissionRequest = _vpnPermissionRequest.asSharedFlow()

    private var connectJob: Job? = null
    private var refreshJob: Job? = null
    private var watchdogJob: Job? = null
    private var userDeniedAutoPromptThisSession = false
    private var lastAutoAttemptMs = 0L
    private val failedServerIds = mutableSetOf<String>()
    private var pendingTargetServerId: String? = null

    init {
        observePreferences()
        observeTelegramReachability()
    }

    private fun observePreferences() {
        scope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                _vpnState.update {
                    it.copy(
                        autoBypassEnabled = prefs.autoVpnBypass,
                        subscriptionUrl = prefs.vpnSubscriptionUrl.ifBlank { DEFAULT_VPN_SUBSCRIPTION_URL }
                    )
                }
            }
        }
    }

    private fun observeTelegramReachability() {
        scope.launch {
            var blockedSinceMs = 0L
            while (true) {
                delay(1500)
                val conn = td.connectionState.value
                val ui = _vpnState.value
                if (conn == ConnectionUiState.READY) {
                    blockedSinceMs = 0L
                } else {
                    val now = System.currentTimeMillis()
                    if (blockedSinceMs == 0L) {
                        blockedSinceMs = now
                    }
                    val elapsed = now - blockedSinceMs
                    // If Telegram stays unreachable for > 6s (e.g. blocked in Russia) and autoBypass is on:
                    if (elapsed >= 6000L &&
                        ui.autoBypassEnabled &&
                        !ui.enabled &&
                        !userDeniedAutoPromptThisSession &&
                        ui.connectionState !is VpnConnectionState.WaitingPermission &&
                        connectJob?.isActive != true &&
                        refreshJob?.isActive != true &&
                        (now - lastAutoAttemptMs >= 60_000L)
                    ) {
                        lastAutoAttemptMs = now
                        connectBestServer(manualTrigger = false)
                        blockedSinceMs = now
                    }
                }
            }
        }
    }

    fun setAutoBypassEnabled(enabled: Boolean) {
        _vpnState.update { it.copy(autoBypassEnabled = enabled) }
        scope.launch { prefsRepo.setAutoVpnBypass(enabled) }
        if (enabled && td.connectionState.value != ConnectionUiState.READY && !_vpnState.value.enabled) {
            connectBestServer(manualTrigger = true)
        }
    }

    fun updateSubscriptionUrl(url: String) {
        val cleaned = url.trim().ifBlank { DEFAULT_VPN_SUBSCRIPTION_URL }
        val changed = cleaned != _vpnState.value.subscriptionUrl
        _vpnState.update {
            if (changed) it.copy(subscriptionUrl = cleaned, servers = emptyList())
            else it.copy(subscriptionUrl = cleaned)
        }
        scope.launch {
            prefsRepo.setVpnSubscriptionUrl(cleaned)
        }
    }

    fun refreshSubscriptionAndPing() {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            val url = _vpnState.value.subscriptionUrl.ifBlank { DEFAULT_VPN_SUBSCRIPTION_URL }
            _vpnState.update { it.copy(connectionState = VpnConnectionState.FetchingSubscription) }
            val fetched = SubscriptionParser.fetchAndParseSubscription(url)
            fetched.onSuccess { rawNodes ->
                _vpnState.update { it.copy(connectionState = VpnConnectionState.TestingServers(rawNodes.size)) }
                val pinged = SubscriptionParser.measureServersPing(rawNodes)
                _vpnState.update {
                    it.copy(
                        servers = pinged,
                        lastUpdatedMillis = System.currentTimeMillis(),
                        connectionState = if (it.enabled && VpnRuntimeBridge.activeNode.value != null) {
                            val active = VpnRuntimeBridge.activeNode.value!!
                            VpnConnectionState.Connected(active, VpnRuntimeBridge.localSocksPort.value ?: 0)
                        } else {
                            VpnConnectionState.Disconnected
                        }
                    )
                }
            }.onFailure { err ->
                _vpnState.update {
                    it.copy(connectionState = VpnConnectionState.Error(err.message ?: "Ошибка загрузки подписки"))
                }
            }
        }
    }

    fun connectBestServer(manualTrigger: Boolean = true, specificServerId: String? = null) {
        if (manualTrigger) {
            userDeniedAutoPromptThisSession = false
        }
        pendingTargetServerId = specificServerId
        val prepareIntent = runCatching { VpnService.prepare(app) }.getOrNull()
        if (prepareIntent != null) {
            _vpnState.update { it.copy(connectionState = VpnConnectionState.WaitingPermission) }
            _vpnPermissionRequest.tryEmit(prepareIntent)
            return
        }
        startConnectFlow(specificServerId)
    }

    fun onVpnPermissionGranted() {
        userDeniedAutoPromptThisSession = false
        startConnectFlow(pendingTargetServerId)
    }

    fun onVpnPermissionDenied() {
        userDeniedAutoPromptThisSession = true
        pendingTargetServerId = null
        _vpnState.update {
            it.copy(
                enabled = false,
                connectionState = VpnConnectionState.Disconnected
            )
        }
    }

    fun disconnectVpn() {
        connectJob?.cancel()
        watchdogJob?.cancel()
        failedServerIds.clear()
        pendingTargetServerId = null
        FluxVpnService.stop(app)
        scope.launch {
            td.clearProxies()
        }
        _vpnState.update {
            it.copy(
                enabled = false,
                activeServerId = null,
                connectionState = VpnConnectionState.Disconnected
            )
        }
    }

    private fun startConnectFlow(specificServerId: String?) {
        connectJob?.cancel()
        watchdogJob?.cancel()
        connectJob = scope.launch {
            if (specificServerId == null) {
                failedServerIds.clear()
            }
            var servers = _vpnState.value.servers
            if (servers.isEmpty() || specificServerId == null) {
                _vpnState.update {
                    it.copy(enabled = true, connectionState = VpnConnectionState.FetchingSubscription)
                }
                val url = _vpnState.value.subscriptionUrl.ifBlank { DEFAULT_VPN_SUBSCRIPTION_URL }
                val fetched = SubscriptionParser.fetchAndParseSubscription(url)
                if (fetched.isFailure) {
                    val err = fetched.exceptionOrNull()?.message ?: "Не удалось загрузить подписку"
                    if (servers.isEmpty()) {
                        _vpnState.update {
                            it.copy(enabled = false, connectionState = VpnConnectionState.Error(err))
                        }
                        return@launch
                    }
                } else {
                    val raw = fetched.getOrThrow()
                    _vpnState.update {
                        it.copy(connectionState = VpnConnectionState.TestingServers(raw.size))
                    }
                    servers = SubscriptionParser.measureServersPing(raw)
                    _vpnState.update {
                        it.copy(servers = servers, lastUpdatedMillis = System.currentTimeMillis())
                    }
                }
            }

            // Pick candidate queue: specific server first (if chosen manually and tunnelable), then directly tunnelable servers sorted by lowest ping
            val orderedCandidates = buildList {
                if (specificServerId != null) {
                    servers.firstOrNull { it.id == specificServerId && it.isLocallyTunnelable }?.let { add(it) }
                }
                servers.filter { it.id != specificServerId && it.isLocallyTunnelable && it.pingMs >= 0 }.forEach { add(it) }
                servers.filter { it.id != specificServerId && it.isLocallyTunnelable && it.pingMs < 0 }.forEach { add(it) }
            }

            if (orderedCandidates.isEmpty()) {
                _vpnState.update {
                    it.copy(
                        enabled = false,
                        connectionState = VpnConnectionState.Error(
                            if (servers.isEmpty()) "Нет доступных серверов в подписке"
                            else "Найдено серверов: ${servers.size}, но они используют REALITY/gRPC без совместимого WS/TCP/Trojan/SS/SOCKS5/MTProto-транспорта"
                        )
                    )
                }
                return@launch
            }

            tryCandidatesWithFailover(orderedCandidates)
        }
    }

    private suspend fun tryCandidatesWithFailover(candidates: List<VpnServerNode>) {
        var lastFailed: VpnServerNode? = null
        val queue = candidates.filterNot { it.id in failedServerIds }.ifEmpty {
            failedServerIds.clear()
            candidates
        }

        for (node in queue) {
            if (!_vpnState.value.enabled && VpnService.prepare(app) != null) return

            if (lastFailed != null) {
                _vpnState.update {
                    it.copy(connectionState = VpnConnectionState.SwitchingServer(lastFailed!!, node))
                }
            } else {
                _vpnState.update {
                    it.copy(enabled = true, connectionState = VpnConnectionState.Connecting(node))
                }
            }

            val connectedOk = connectSingleNodeAndVerifyTelegram(node)
            if (connectedOk) {
                startConnectedWatchdog(node)
                return
            } else {
                failedServerIds.add(node.id)
                lastFailed = node
            }
        }

        // All candidates failed in this pass -> clean up service & proxy cleanly
        FluxVpnService.stop(app)
        runCatching { td.clearProxies() }
        _vpnState.update {
            it.copy(
                enabled = false,
                activeServerId = null,
                connectionState = VpnConnectionState.Error(
                    "Telegram по-прежнему недоступен через найденные серверы. Нажмите «Обновить» для повторного поиска."
                )
            )
        }
    }

    private suspend fun connectSingleNodeAndVerifyTelegram(node: VpnServerNode): Boolean {
        if (!node.isLocallyTunnelable) return false
        FluxVpnService.startOrSwitch(app, node)

        val switched = kotlinx.coroutines.withTimeoutOrNull(3500L) {
            VpnRuntimeBridge.activeNode.first { it?.id == node.id }
        } ?: return false

        if (switched.protocol == ProxyProtocol.MTPROTO) {
            td.applyMtprotoProxy(switched.host, switched.port, switched.secret)
        } else {
            val localPort = kotlinx.coroutines.withTimeoutOrNull(3500L) {
                VpnRuntimeBridge.localSocksPort.first { it != null && it > 0 }
            } ?: return false

            // End-to-end tunnel probe to Telegram DC before handing off to TDLib
            val tunnelReachable = LocalProxyBridge.probeLocalSocksTarget(localPort)
            if (!tunnelReachable) return false

            td.applySocks5Proxy("127.0.0.1", localPort)
        }

        // Verify whether Telegram reaches READY within 7.5 seconds
        val deadline = System.currentTimeMillis() + 7500L
        while (System.currentTimeMillis() < deadline) {
            if (td.connectionState.value == ConnectionUiState.READY) {
                val port = VpnRuntimeBridge.localSocksPort.value ?: 0
                _vpnState.update {
                    it.copy(
                        enabled = true,
                        activeServerId = node.id,
                        connectionState = VpnConnectionState.Connected(node, port)
                    )
                }
                return true
            }
            delay(350)
        }
        return false
    }

    private fun startConnectedWatchdog(activeNode: VpnServerNode) {
        watchdogJob?.cancel()
        watchdogJob = scope.launch {
            var disconnectedSince = 0L
            while (true) {
                delay(2000)
                if (!_vpnState.value.enabled) break
                if (td.connectionState.value == ConnectionUiState.READY) {
                    disconnectedSince = 0L
                } else {
                    if (disconnectedSince == 0L) {
                        disconnectedSince = System.currentTimeMillis()
                    } else if (System.currentTimeMillis() - disconnectedSince >= 10_000L) {
                        // Active server lost reachability to Telegram -> fail over automatically!
                        failedServerIds.add(activeNode.id)
                        val remaining = _vpnState.value.servers.filter { it.id !in failedServerIds }
                        if (remaining.isNotEmpty()) {
                            tryCandidatesWithFailover(remaining)
                        } else {
                            connectBestServer(manualTrigger = false)
                        }
                        break
                    }
                }
            }
        }
    }
}
