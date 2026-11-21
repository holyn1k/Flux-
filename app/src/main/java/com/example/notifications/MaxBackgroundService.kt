package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.FluxApp
import com.flux.shared.gif.FluxGifProtocol
import com.flux.shared.max.MaxActiveCall
import com.flux.shared.max.MaxCallPhase
import com.flux.shared.max.MaxChatKind
import com.flux.shared.max.MaxConnectionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MaxBackgroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectJob: Job? = null
    private var watchdogJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var wakeLock: PowerManager.WakeLock? = null

    @Volatile
    private var lastStatusText: String = "Подключение к MAX…"

    @Volatile
    private var activeCallForFgs: MaxActiveCall? = null

    override fun onBind(intent: Intent?): IBinder? = null

    private fun acquireBriefWakeLock(durationMs: Long = 6_000L) {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            if (wakeLock == null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "flux:max_bg_sync").apply {
                    setReferenceCounted(false)
                }
            }
            wakeLock?.acquire(durationMs)
        }
    }

    private fun currentFgsNotification(): Notification {
        val call = activeCallForFgs
        if (call != null && call.phase != MaxCallPhase.ENDED) {
            val callStatus = when (call.phase) {
                MaxCallPhase.OUTGOING_RINGING -> "Вызов…"
                MaxCallPhase.INCOMING_RINGING -> "Входящий звонок"
                MaxCallPhase.CONNECTING -> "Соединение…"
                MaxCallPhase.ACTIVE -> "Идёт разговор • нажмите, чтобы вернуться"
                MaxCallPhase.ENDED -> "Звонок завершён"
            }
            return FluxNotificationHelper.buildActiveCallNotification(
                context = this,
                peerName = call.peerName,
                statusText = callStatus,
                isVideo = call.isVideo
            )
        }
        return FluxNotificationHelper.buildBackgroundSyncNotification(this, lastStatusText)
    }

    private fun promoteForeground(statusText: String = lastStatusText) {
        lastStatusText = statusText
        FluxNotificationHelper.ensureChannels(this)
        val notification = currentFgsNotification()

        val hasActiveCall = activeCallForFgs != null && activeCallForFgs?.phase != MaxCallPhase.ENDED
        val hasMicPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val primaryType = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                if (hasActiveCall && hasMicPerm) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
                }
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                if (hasActiveCall && hasMicPerm) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                }
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            else -> 0
        }

        val startedPrimary = runCatching {
            ServiceCompat.startForeground(
                this,
                FluxNotificationHelper.BG_SYNC_NOTIFICATION_ID,
                notification,
                primaryType
            )
            true
        }.getOrDefault(false)

        if (!startedPrimary) {
            val fallbackType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            runCatching {
                ServiceCompat.startForeground(
                    this,
                    FluxNotificationHelper.BG_SYNC_NOTIFICATION_ID,
                    notification,
                    fallbackType
                )
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        _isRunning.value = true
        promoteForeground("Подключение к MAX…")
        registerNetworkWakeupCallback()
        observeEngine()
        startKeepAliveWatchdog()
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
        _isRunning.value = true
        promoteForeground(lastStatusText)
        if (collectJob == null || collectJob?.isActive != true) {
            observeEngine()
        }
        if (watchdogJob == null || watchdogJob?.isActive != true) {
            startKeepAliveWatchdog()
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
                MaxSyncWorker.triggerImmediate(applicationContext)
                if (prefs?.showBackgroundNotification != false) {
                    promoteForeground(lastStatusText)
                }
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        MaxSyncWorker.schedule(applicationContext)
        MaxSyncWorker.triggerImmediate(applicationContext)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        stopSelf(startId)
    }

    private fun registerNetworkWakeupCallback() {
        if (networkCallback != null) return
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                acquireBriefWakeLock(5_000L)
                (application as? FluxApp)?.maxEngine?.ensureConnectedNow()
            }

            override fun onLost(network: Network) {
                acquireBriefWakeLock(4_000L)
                (application as? FluxApp)?.maxEngine?.ensureConnectedNow()
            }
        }
        networkCallback = cb
        runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, cb)
        }
    }

    private fun startKeepAliveWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = serviceScope.launch {
            while (isActive) {
                delay(25_000L)
                val app = application as? FluxApp ?: continue
                if (!app.isUiInForeground) {
                    acquireBriefWakeLock(4_000L)
                }
                app.maxEngine.keepAliveTick()
            }
        }
    }

    private fun observeEngine() {
        val app = application as? FluxApp ?: return
        val engine = app.maxEngine

        collectJob?.cancel()
        collectJob = serviceScope.launch {
            launch {
                val prefs = runCatching { app.preferencesRepository.preferencesFlow.first() }.getOrNull()
                if (prefs != null && (!prefs.showBackgroundNotification || !prefs.backgroundSyncEnabled)) {
                    val hasCall = engine.activeCall.value != null && engine.activeCall.value?.phase != MaxCallPhase.ENDED
                    if (!hasCall) {
                        ServiceCompat.stopForeground(this@MaxBackgroundService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return@launch
                    }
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
                        MaxConnectionStatus.READY -> "MAX на связи • сообщения и звонки активны"
                        MaxConnectionStatus.SYNCING -> "Синхронизация чатов MAX…"
                        MaxConnectionStatus.CONNECTING -> "Подключение к MAX…"
                        MaxConnectionStatus.RECONNECTING -> "Восстановление сети MAX…"
                    }
                    lastStatusText = statusText
                    val mgr = getSystemService(NotificationManager::class.java)
                    mgr?.notify(
                        FluxNotificationHelper.BG_SYNC_NOTIFICATION_ID,
                        currentFgsNotification()
                    )
                }
            }

            launch {
                engine.incomingMessageAlerts.collect { msg ->
                    if (app.isUiInForeground) return@collect
                    acquireBriefWakeLock(5_000L)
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
                    activeCallForFgs = call
                    promoteForeground(lastStatusText)
                    if (call != null && !app.isUiInForeground && call.phase == MaxCallPhase.INCOMING_RINGING && call.callId != lastNotifiedCallId) {
                        lastNotifiedCallId = call.callId
                        acquireBriefWakeLock(15_000L)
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
        _isRunning.value = false
        networkCallback?.let { cb ->
            runCatching {
                (getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager)
                    ?.unregisterNetworkCallback(cb)
            }
        }
        networkCallback = null
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
        watchdogJob?.cancel()
        collectJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_HIDE_BANNER = "ru.flux.app.ACTION_HIDE_BG_BANNER"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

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
