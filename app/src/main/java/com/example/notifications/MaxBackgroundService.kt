package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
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
import android.os.SystemClock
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

    @Volatile
    private var isScreenSharingForFgs: Boolean = false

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
            val callStatus = when {
                isScreenSharingForFgs -> "Трансляция экрана активна • нажмите, чтобы вернуться"
                call.phase == MaxCallPhase.OUTGOING_RINGING -> "Вызов…"
                call.phase == MaxCallPhase.INCOMING_RINGING -> "Входящий звонок"
                call.phase == MaxCallPhase.CONNECTING -> "Соединение…"
                call.phase == MaxCallPhase.ACTIVE -> "Идёт разговор • нажмите, чтобы вернуться"
                else -> "Звонок завершён"
            }
            return FluxNotificationHelper.buildActiveCallNotification(
                context = this,
                peerName = call.peerName,
                statusText = callStatus,
                isVideo = call.isVideo || isScreenSharingForFgs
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
        val wantsProjection = isScreenSharingForFgs

        val primaryType = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                var t = ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
                if (hasActiveCall && hasMicPerm) {
                    t = t or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                }
                if (wantsProjection) {
                    t = t or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                }
                t
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                var t = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                if (hasActiveCall && hasMicPerm) {
                    t = t or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                }
                if (wantsProjection) {
                    t = t or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                }
                t
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                if (wantsProjection) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                }
            }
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
            markUserStopped(applicationContext, true)
            cancelScheduledRestart(applicationContext)
            serviceScope.launch {
                val app = application as? FluxApp
                runCatching { app?.preferencesRepository?.setShowBackgroundNotification(false) }
                if (shouldBackgroundSync(applicationContext)) {
                    scheduleKeepAliveAlarm(applicationContext, delayMs = 60_000L)
                    MaxSyncWorker.schedule(applicationContext)
                }
                ServiceCompat.stopForeground(this@MaxBackgroundService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_SET_SCREEN_SHARING) {
            isScreenSharingForFgs = intent.getBooleanExtra(EXTRA_SCREEN_SHARING, false)
            _isRunning.value = true
            promoteForeground(lastStatusText)
            return START_STICKY
        }
        markUserStopped(applicationContext, false)
        cancelScheduledRestart(applicationContext)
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
        val appCtx = applicationContext
        if (shouldKeepAlive(appCtx)) {
            // Schedule synchronous AlarmManager restart BEFORE the OS can terminate the process
            // after swiping the app out of Recents (critical for Xiaomi MIUI/HyperOS, Huawei EMUI & Android 14).
            scheduleServiceRestart(appCtx, delayMs = 1_200L)
            scheduleKeepAliveAlarm(appCtx, delayMs = 45_000L)
            MaxSyncWorker.schedule(appCtx)
            MaxSyncWorker.triggerImmediate(appCtx)
            promoteForeground(lastStatusText)
        } else if (shouldBackgroundSync(appCtx)) {
            scheduleKeepAliveAlarm(appCtx, delayMs = 45_000L)
            MaxSyncWorker.schedule(appCtx)
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        val appCtx = applicationContext
        if (shouldKeepAlive(appCtx)) {
            scheduleServiceRestart(appCtx, delayMs = 2_000L)
        }
        if (shouldBackgroundSync(appCtx)) {
            scheduleKeepAliveAlarm(appCtx, delayMs = 45_000L)
        }
        MaxSyncWorker.schedule(appCtx)
        MaxSyncWorker.triggerImmediate(appCtx)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        stopSelf(startId)
    }

    private var lastNetworkWakeupMs: Long = 0L

    private fun registerNetworkWakeupCallback() {
        if (networkCallback != null) return
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val now = System.currentTimeMillis()
                if (now - lastNetworkWakeupMs < 4_000L) return
                lastNetworkWakeupMs = now
                val app = application as? FluxApp ?: return
                if (!app.isUiInForeground) {
                    acquireBriefWakeLock(4_000L)
                }
                app.maxEngine.ensureConnectedNow()
            }

            override fun onLost(network: Network) {
                // Do not forcibly tear down an already healthy socket on transient secondary interface loss
                val app = application as? FluxApp ?: return
                if (!app.isUiInForeground) {
                    acquireBriefWakeLock(3_000L)
                    app.maxEngine.ensureConnectedNow()
                }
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
        if (shouldBackgroundSync(applicationContext)) {
            scheduleKeepAliveAlarm(applicationContext, delayMs = 60_000L)
        }
        watchdogJob = serviceScope.launch {
            while (isActive) {
                delay(20_000L)
                val app = application as? FluxApp ?: continue
                if (!app.isUiInForeground) {
                    acquireBriefWakeLock(5_000L)
                    app.maxEngine.keepAliveTick()
                    if (shouldBackgroundSync(applicationContext)) {
                        scheduleKeepAliveAlarm(applicationContext, delayMs = 60_000L)
                    }
                }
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
                if (prefs != null) {
                    saveKeepAlivePrefs(
                        context = applicationContext,
                        backgroundSyncEnabled = prefs.backgroundSyncEnabled,
                        showBanner = prefs.showBackgroundNotification
                    )
                }
                if (prefs != null && (!prefs.showBackgroundNotification || !prefs.backgroundSyncEnabled)) {
                    val hasCall = engine.activeCall.value != null && engine.activeCall.value?.phase != MaxCallPhase.ENDED
                    if (!hasCall) {
                        markUserStopped(applicationContext, true)
                        cancelScheduledRestart(applicationContext)
                        ServiceCompat.stopForeground(this@MaxBackgroundService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return@launch
                    }
                }
                engine.setVpnBypassEnabled(prefs?.vpnBypassEnabled ?: true)
                engine.setKeepDeletedMessages(prefs?.privacyKeepDeletedMessages ?: false)
                engine.setKeepEditHistory(prefs?.privacyKeepEditHistory ?: false)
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
                    FluxNotificationHelper.dispatchIncomingMessageAlert(app, msg)
                }
            }

            launch {
                var lastNotifiedCallId: String? = null
                engine.activeCall.collect { call ->
                    activeCallForFgs = call
                    if (call == null || call.phase == MaxCallPhase.ENDED) {
                        isScreenSharingForFgs = false
                    }
                    promoteForeground(lastStatusText)
                    if (call != null && !app.isUiInForeground && call.phase == MaxCallPhase.INCOMING_RINGING && call.callId != lastNotifiedCallId) {
                        val prefs = runCatching { app.preferencesRepository.preferencesFlow.first() }.getOrNull()
                        if (prefs?.notificationsMasterEnabled == false || prefs?.notifCallsEnabled == false) return@collect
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
        val appCtx = applicationContext
        val revive = shouldKeepAlive(appCtx)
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
        if (revive) {
            scheduleServiceRestart(appCtx, delayMs = 1_500L)
            scheduleKeepAliveAlarm(appCtx, delayMs = 45_000L)
            MaxSyncWorker.triggerImmediate(appCtx)
        } else if (shouldBackgroundSync(appCtx)) {
            scheduleKeepAliveAlarm(appCtx, delayMs = 60_000L)
        }
        super.onDestroy()
    }

    companion object {
        const val ACTION_HIDE_BANNER = "ru.flux.app.ACTION_HIDE_BG_BANNER"
        const val ACTION_SET_SCREEN_SHARING = "ru.flux.app.ACTION_SET_SCREEN_SHARING"
        const val EXTRA_SCREEN_SHARING = "extra_screen_sharing"
        private const val BG_PREFS_NAME = "flux_bg_service_state"
        private const val KEY_USER_STOPPED = "user_stopped"
        private const val KEY_BG_SYNC_ENABLED = "bg_sync_enabled"
        private const val KEY_SHOW_BANNER = "show_banner"
        private const val RESTART_ALARM_REQUEST_CODE = 4099
        private const val KEEPALIVE_ALARM_REQUEST_CODE = 4100

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private fun prefs(context: Context) =
            context.applicationContext.getSharedPreferences(BG_PREFS_NAME, Context.MODE_PRIVATE)

        fun saveKeepAlivePrefs(context: Context, backgroundSyncEnabled: Boolean, showBanner: Boolean) {
            prefs(context).edit()
                .putBoolean(KEY_BG_SYNC_ENABLED, backgroundSyncEnabled)
                .putBoolean(KEY_SHOW_BANNER, showBanner)
                .apply()
        }

        fun markUserStopped(context: Context, stopped: Boolean) {
            prefs(context).edit().putBoolean(KEY_USER_STOPPED, stopped).apply()
        }

        fun shouldBackgroundSync(context: Context): Boolean {
            val sp = prefs(context)
            return sp.getBoolean(KEY_BG_SYNC_ENABLED, true)
        }

        fun shouldKeepAlive(context: Context): Boolean {
            val sp = prefs(context)
            return !sp.getBoolean(KEY_USER_STOPPED, false) &&
                sp.getBoolean(KEY_BG_SYNC_ENABLED, true) &&
                sp.getBoolean(KEY_SHOW_BANNER, true)
        }

        fun scheduleKeepAliveAlarm(context: Context, delayMs: Long = 60_000L) {
            runCatching {
                val appCtx = context.applicationContext
                if (!shouldBackgroundSync(appCtx)) return
                val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                val intent = Intent(appCtx, FluxServiceRestartReceiver::class.java).apply {
                    action = FluxServiceRestartReceiver.ACTION_BG_KEEPALIVE_TICK
                }
                val pi = PendingIntent.getBroadcast(
                    appCtx,
                    KEEPALIVE_ALARM_REQUEST_CODE,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val triggerAt = SystemClock.elapsedRealtime() + delayMs.coerceAtLeast(30_000L)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
                } else {
                    am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
                }
            }
        }

        fun cancelKeepAliveAlarm(context: Context) {
            runCatching {
                val appCtx = context.applicationContext
                val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                val intent = Intent(appCtx, FluxServiceRestartReceiver::class.java).apply {
                    action = FluxServiceRestartReceiver.ACTION_BG_KEEPALIVE_TICK
                }
                val pi = PendingIntent.getBroadcast(
                    appCtx,
                    KEEPALIVE_ALARM_REQUEST_CODE,
                    intent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                if (pi != null) am.cancel(pi)
            }
        }

        fun scheduleServiceRestart(context: Context, delayMs: Long = 1_500L) {
            runCatching {
                val appCtx = context.applicationContext
                val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                val intent = Intent(appCtx, FluxServiceRestartReceiver::class.java).apply {
                    action = FluxServiceRestartReceiver.ACTION_RESTART_BG_SERVICE
                }
                val pi = PendingIntent.getBroadcast(
                    appCtx,
                    RESTART_ALARM_REQUEST_CODE,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val triggerAt = SystemClock.elapsedRealtime() + delayMs
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
                } else {
                    am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
                }
            }
        }

        fun cancelScheduledRestart(context: Context) {
            runCatching {
                val appCtx = context.applicationContext
                val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                val intent = Intent(appCtx, FluxServiceRestartReceiver::class.java).apply {
                    action = FluxServiceRestartReceiver.ACTION_RESTART_BG_SERVICE
                }
                val pi = PendingIntent.getBroadcast(
                    appCtx,
                    RESTART_ALARM_REQUEST_CODE,
                    intent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                if (pi != null) am.cancel(pi)
            }
        }

        fun start(context: Context) {
            val appCtx = context.applicationContext
            markUserStopped(appCtx, false)
            saveKeepAlivePrefs(appCtx, backgroundSyncEnabled = true, showBanner = true)
            cancelScheduledRestart(appCtx)
            scheduleKeepAliveAlarm(appCtx, delayMs = 60_000L)
            runCatching {
                val intent = Intent(appCtx, MaxBackgroundService::class.java)
                ContextCompat.startForegroundService(appCtx, intent)
            }
        }

        fun setScreenSharingActive(context: Context, active: Boolean) {
            val appCtx = context.applicationContext
            runCatching {
                val intent = Intent(appCtx, MaxBackgroundService::class.java).apply {
                    action = ACTION_SET_SCREEN_SHARING
                    putExtra(EXTRA_SCREEN_SHARING, active)
                }
                if (active || _isRunning.value) {
                    ContextCompat.startForegroundService(appCtx, intent)
                }
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            markUserStopped(appCtx, true)
            cancelScheduledRestart(appCtx)
            runCatching {
                appCtx.stopService(Intent(appCtx, MaxBackgroundService::class.java))
            }
        }
    }
}
