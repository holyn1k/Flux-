package com.example.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object VpnRuntimeBridge {
    private val _localSocksPort = MutableStateFlow<Int?>(null)
    val localSocksPort: StateFlow<Int?> = _localSocksPort.asStateFlow()

    private val _activeNode = MutableStateFlow<VpnServerNode?>(null)
    val activeNode: StateFlow<VpnServerNode?> = _activeNode.asStateFlow()

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    @Volatile
    var pendingNode: VpnServerNode? = null

    internal fun updateRuntime(running: Boolean, node: VpnServerNode?, port: Int?) {
        _isServiceRunning.value = running
        _activeNode.value = node
        _localSocksPort.value = port
    }
}

class FluxVpnService : VpnService() {

    companion object {
        const val ACTION_START = "com.flux.org.vpn.START"
        const val ACTION_SWITCH = "com.flux.org.vpn.SWITCH"
        const val ACTION_STOP = "com.flux.org.vpn.STOP"
        private const val CHANNEL_ID = "flux_vpn_channel"
        private const val NOTIFICATION_ID = 4107

        fun startOrSwitch(context: Context, node: VpnServerNode) {
            val isRunning = VpnRuntimeBridge.isServiceRunning.value
            VpnRuntimeBridge.pendingNode = node
            val intent = Intent(context, FluxVpnService::class.java).apply {
                action = if (isRunning) ACTION_SWITCH else ACTION_START
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !isRunning) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }.onFailure {
                // Fallback if service wasn't started yet
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(intent)
                    } else {
                        context.startService(intent)
                    }
                }
            }
        }

        fun stop(context: Context) {
            VpnRuntimeBridge.pendingNode = null
            if (!VpnRuntimeBridge.isServiceRunning.value) return
            val intent = Intent(context, FluxVpnService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
                .onFailure {
                    runCatching { context.stopService(Intent(context, FluxVpnService::class.java)) }
                }
        }
    }

    private var tunInterface: ParcelFileDescriptor? = null
    private var proxyBridge: LocalProxyBridge? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopVpnSession()
                return START_NOT_STICKY
            }
            ACTION_SWITCH -> {
                val node = VpnRuntimeBridge.pendingNode
                if (node != null) {
                    switchActiveNode(node)
                } else {
                    startPlaceholderForegroundIfNeeded()
                    stopVpnSession()
                }
                return START_NOT_STICKY
            }
            else -> {
                val node = VpnRuntimeBridge.pendingNode
                if (node != null) {
                    startVpnSession(node)
                } else {
                    startPlaceholderForegroundIfNeeded()
                    stopVpnSession()
                }
                return START_NOT_STICKY
            }
        }
    }

    private fun startPlaceholderForegroundIfNeeded() {
        runCatching {
            ensureNotificationChannel()
            val notification = NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle("flux VPN")
                .setOngoing(false)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }
    }

    private fun startVpnSession(node: VpnServerNode) {
        ensureNotificationChannel()
        val notification = buildNotification(node)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }

        if (tunInterface == null) {
            tunInterface = runCatching {
                Builder()
                    .setSession("flux VPN")
                    .setMtu(1500)
                    .addAddress("10.8.0.2", 32)
                    // Exclude our own app from TUN capture so protected direct sockets & local bridge never loop
                    .apply {
                        runCatching { addDisallowedApplication(packageName) }
                    }
                    .establish()
            }.getOrNull()
        }

        val bridge = proxyBridge ?: LocalProxyBridge { socket -> protect(socket) }.also {
            proxyBridge = it
        }
        val port = if (node.protocol == ProxyProtocol.MTPROTO) {
            0
        } else {
            runCatching { bridge.start(node) }.getOrElse { 0 }
        }

        VpnRuntimeBridge.updateRuntime(
            running = true,
            node = node,
            port = port.takeIf { it > 0 }
        )
    }

    private fun switchActiveNode(node: VpnServerNode) {
        val bridge = proxyBridge ?: LocalProxyBridge { socket -> protect(socket) }.also {
            proxyBridge = it
        }
        val port = if (node.protocol == ProxyProtocol.MTPROTO) {
            0
        } else {
            runCatching { bridge.start(node) }.getOrElse { 0 }
        }
        ensureNotificationChannel()
        runCatching {
            val mgr = getSystemService(NotificationManager::class.java)
            mgr?.notify(NOTIFICATION_ID, buildNotification(node))
        }

        VpnRuntimeBridge.updateRuntime(
            running = true,
            node = node,
            port = port.takeIf { it > 0 }
        )
    }

    private fun stopVpnSession() {
        VpnRuntimeBridge.pendingNode = null
        VpnRuntimeBridge.updateRuntime(running = false, node = null, port = null)
        runCatching { proxyBridge?.stop() }
        proxyBridge = null
        runCatching { tunInterface?.close() }
        tunInterface = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onRevoke() {
        stopVpnSession()
        super.onRevoke()
    }

    override fun onDestroy() {
        runCatching { proxyBridge?.stop() }
        runCatching { tunInterface?.close() }
        VpnRuntimeBridge.updateRuntime(running = false, node = null, port = null)
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "flux VPN",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Обход блокировки Telegram"
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(node: VpnServerNode): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FluxVpnService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val pingText = if (node.pingMs > 0) " (${node.pingMs} мс)" else ""
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("flux VPN подключён")
            .setContentText("${node.name}$pingText")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Отключить", stopIntent)
            .build()
    }
}
