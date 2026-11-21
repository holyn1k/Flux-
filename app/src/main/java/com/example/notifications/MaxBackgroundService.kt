package com.example.notifications

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.FluxApp
import com.flux.shared.gif.FluxGifProtocol
import com.flux.shared.max.MaxCallPhase
import com.flux.shared.max.MaxChatKind
import com.flux.shared.max.MaxConnectionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MaxBackgroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectJob: Job? = null

    @Volatile
    private var lastStatusText: String = "Подключение к MAX…"

    override fun onBind(intent: Intent?): IBinder? = null

    private fun promoteForeground(statusText: String = lastStatusText) {
        lastStatusText = statusText
        FluxNotificationHelper.ensureChannels(this)
        val notification = FluxNotificationHelper.buildBackgroundSyncNotification(this, statusText)
        val type = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            else -> 0
        }
        val startedPrimary = runCatching {
            ServiceCompat.startForeground(
                this,
                FluxNotificationHelper.BG_SYNC_NOTIFICATION_ID,
                notification,
                type
            )
            true
        }.getOrDefault(false)
        if (!startedPrimary && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                ServiceCompat.startForeground(
                    this,
                    FluxNotificationHelper.BG_SYNC_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        promoteForeground("Подключение к MAX…")
        observeEngine()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_HIDE_BANNER) {
            serviceScope.launch {
                val app = application as? FluxApp
                runCatching { app?.preferencesRepository?.setShowBackgroundNotification(false) }
                ServiceCompat.stopForeground(this@MaxBackgroundService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            return START_NOT_STICKY
        }
        promoteForeground(lastStatusText)
        if (collectJob == null || collectJob?.isActive != true) {
            observeEngine()
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val app = application as? FluxApp ?: return
        serviceScope.launch {
            val prefs = runCatching { app.preferencesRepository.preferencesFlow.first() }.getOrNull()
            if (prefs?.backgroundSyncEnabled != false) {
                MaxSyncWorker.schedule(applicationContext)
                if (prefs?.showBackgroundNotification != false) {
                    promoteForeground(lastStatusText)
                }
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15 safety callback if a time-limited FGS type hits its quota
        MaxSyncWorker.schedule(applicationContext)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        stopSelf(startId)
    }

    private fun observeEngine() {
        val app = application as? FluxApp ?: return
        val engine = app.maxEngine

        collectJob?.cancel()
        collectJob = serviceScope.launch {
            launch {
                val prefs = runCatching { app.preferencesRepository.preferencesFlow.first() }.getOrNull()
                if (prefs != null && (!prefs.showBackgroundNotification || !prefs.backgroundSyncEnabled)) {
                    ServiceCompat.stopForeground(this@MaxBackgroundService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return@launch
                }
                engine.setVpnBypassEnabled(prefs?.vpnBypassEnabled ?: true)
                engine.setKeepDeletedMessages(prefs?.privacyKeepDeletedMessages ?: false)
                engine.start(prefs?.activeAccountId ?: "default")
                if (prefs?.backgroundSyncEnabled != false) {
                    MaxSyncWorker.schedule(this@MaxBackgroundService)
                }
            }

            launch {
                engine.connectionStatus.collect { status ->
                    val statusText = when (status) {
                        MaxConnectionStatus.READY -> "MAX на связи • уведомления активны"
                        MaxConnectionStatus.SYNCING -> "Синхронизация чатов MAX…"
                        MaxConnectionStatus.CONNECTING -> "Подключение к MAX…"
                        MaxConnectionStatus.RECONNECTING -> "Ожидание сети…"
                    }
                    lastStatusText = statusText
                    val mgr = getSystemService(NotificationManager::class.java)
                    mgr?.notify(
                        FluxNotificationHelper.BG_SYNC_NOTIFICATION_ID,
                        FluxNotificationHelper.buildBackgroundSyncNotification(this@MaxBackgroundService, statusText)
                    )
                }
            }

            launch {
                engine.incomingMessageAlerts.collect { msg ->
                    if (app.isUiInForeground) return@collect
                    val prefs = runCatching { app.preferencesRepository.preferencesFlow.first() }.getOrNull()
                    val chat = engine.chats.value.firstOrNull { it.id == msg.chatId }
                    if (chat?.isMuted == true) return@collect
                    val isGroupOrChannel = chat?.kind == MaxChatKind.GROUP || chat?.kind == MaxChatKind.CHANNEL
                    val showPreview = when (chat?.kind) {
                        MaxChatKind.CHANNEL -> !(prefs?.notifChannelMuted ?: false) && (prefs?.notifChannelPreview ?: true)
                        MaxChatKind.GROUP -> !(prefs?.notifGroupMuted ?: false) && (prefs?.notifGroupPreview ?: true)
                        else -> !(prefs?.notifPrivateMuted ?: false) && (prefs?.notifPrivatePreview ?: true)
                    }
                    val enabledForScope = when (chat?.kind) {
                        MaxChatKind.CHANNEL -> !(prefs?.notifChannelMuted ?: false)
                        MaxChatKind.GROUP -> !(prefs?.notifGroupMuted ?: false)
                        else -> !(prefs?.notifPrivateMuted ?: false)
                    }
                    if (!enabledForScope) return@collect
                    val previewText = if (showPreview) {
                        when {
                            FluxGifProtocol.isGifMessage(msg.text) -> "🎞 GIF"
                            msg.text.isNotBlank() -> msg.text
                            else -> "Новое вложение"
                        }
                    } else {
                        "Новое сообщение"
                    }
                    FluxNotificationHelper.showIncomingMessage(
                        context = this@MaxBackgroundService,
                        chatId = msg.chatId,
                        chatTitle = chat?.title ?: msg.senderName,
                        senderName = msg.senderName,
                        messageText = previewText,
                        isGroupOrChannel = isGroupOrChannel,
                        hideLockScreenPreview = prefs?.privacyLockScreenHidePreview ?: false
                    )
                }
            }

            launch {
                var lastNotifiedCallId: String? = null
                engine.activeCall.collect { call ->
                    if (call != null && !app.isUiInForeground && call.phase == MaxCallPhase.INCOMING_RINGING && call.callId != lastNotifiedCallId) {
                        lastNotifiedCallId = call.callId
                        FluxNotificationHelper.showIncomingCallNotification(
                            context = this@MaxBackgroundService,
                            callerName = call.peerName,
                            isVideo = call.isVideo
                        )
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        collectJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_HIDE_BANNER = "ru.flux.app.ACTION_HIDE_BG_BANNER"

        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, MaxBackgroundService::class.java)
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, MaxBackgroundService::class.java))
            }
        }
    }
}
