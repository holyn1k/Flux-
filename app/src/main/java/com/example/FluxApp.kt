package com.example

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.calls.MaxCallEngine
import com.example.data.FluxCacheManager
import com.example.data.PreferencesRepository
import com.example.notifications.FluxNotificationHelper
import com.example.notifications.MaxBackgroundService
import com.example.notifications.MaxSyncWorker
import com.flux.shared.AndroidSharedStorageHolder
import com.flux.shared.badges.FluxBadgesService
import com.flux.shared.max.MaxCallPhase
import com.flux.shared.max.MaxClientEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

class FluxApp : Application(), ImageLoaderFactory {
    lateinit var preferencesRepository: PreferencesRepository
        private set
    lateinit var maxEngine: MaxClientEngine
        private set
    lateinit var callEngine: MaxCallEngine
        private set

    var isLowEndDevice: Boolean = false
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    var isUiInForeground: Boolean = false

    private fun detectLowEndDevice(): Boolean = runCatching {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return@runCatching false
        if (am.isLowRamDevice) return@runCatching true
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalRamGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
        val cpuCores = Runtime.getRuntime().availableProcessors()
        totalRamGb <= 4.2 || cpuCores <= 4
    }.getOrDefault(false)

    override fun newImageLoader(): ImageLoader {
        val lowEnd = isLowEndDevice
        return ImageLoader.Builder(this)
            .callFactory { request ->
                com.flux.shared.max.platformMaxOkHttpClient().newCall(request)
            }
            .components {
                add(SvgDecoder.Factory())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(if (lowEnd) 0.10 else 0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "image_cache"))
                    .maxSizeBytes(if (lowEnd) 35L * 1024L * 1024L else 55L * 1024L * 1024L)
                    .build()
            }
            .allowRgb565(false)
            .respectCacheHeaders(false)
            .crossfade(false)
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        isLowEndDevice = detectLowEndDevice()
        AndroidSharedStorageHolder.init(this)
        com.example.ui.components.FluxLottieSetup.install(this)
        preferencesRepository = PreferencesRepository(this)
        maxEngine = MaxClientEngine()
        // Always start in background mode until MainActivity actually enters foreground;
        // otherwise cold background wakes (WorkManager / Alarm / Boot) falsely think UI is open.
        maxEngine.setAppInForeground(false)
        callEngine = MaxCallEngine(this, maxEngine)
        FluxBadgesService.startAutoRefresh()

        FluxNotificationHelper.ensureChannels(this)

        // Keep WebRTC call engine subscribed to engine.activeCall across Activity lifecycles
        // and immediately ring in background via high-priority insistent call notification
        appScope.launch {
            maxEngine.activeCall.collect { call ->
                callEngine.onCallStateUpdated(call)
                if (call != null && call.phase == MaxCallPhase.INCOMING_RINGING && !isUiInForeground) {
                    FluxNotificationHelper.showIncomingCallNotification(
                        context = this@FluxApp,
                        callerName = call.peerName,
                        isVideo = call.isVideo
                    )
                } else if (call == null || call.phase != MaxCallPhase.INCOMING_RINGING) {
                    FluxNotificationHelper.cancelIncomingCallNotification(this@FluxApp)
                }
            }
        }

        // Application-scoped incoming message alert collector (critical for Huawei/Honor EMUI/HarmonyOS
        // where PowerGenie may kill MaxBackgroundService or when background banner is hidden,
        // ensuring MaxSyncWorker & background WebSocket events still fire notifications reliably!)
        appScope.launch {
            maxEngine.incomingMessageAlerts.collect { msg ->
                FluxNotificationHelper.dispatchIncomingMessageAlert(this@FluxApp, msg)
            }
        }

        appScope.launch {
            val prefs = runCatching { preferencesRepository.preferencesFlow.first() }.getOrNull()
            maxEngine.setVpnBypassEnabled(prefs?.vpnBypassEnabled ?: true)
            maxEngine.setKeepDeletedMessages(prefs?.privacyKeepDeletedMessages ?: false)
            maxEngine.setKeepEditHistory(prefs?.privacyKeepEditHistory ?: false)
            val bgEnabled = prefs?.backgroundSyncEnabled != false
            val showBanner = prefs?.showBackgroundNotification != false
            MaxBackgroundService.saveKeepAlivePrefs(this@FluxApp, bgEnabled, showBanner)
            if (bgEnabled) {
                MaxSyncWorker.schedule(this@FluxApp)
                if (maxEngine.hasSavedAuthToken()) {
                    MaxBackgroundService.scheduleKeepAliveAlarm(this@FluxApp, delayMs = 60_000L)
                    if (showBanner) {
                        MaxBackgroundService.start(this@FluxApp)
                    }
                }
            } else {
                MaxBackgroundService.cancelKeepAliveAlarm(this@FluxApp)
            }
            if (prefs?.cacheAutoCleanEnabled != false) {
                val maxMb = (prefs?.cacheMaxSizeMb ?: 100).coerceIn(30, 500)
                launch(Dispatchers.IO) {
                    FluxCacheManager.autoCleanIfNeeded(this@FluxApp, maxMb * 1024L * 1024L)
                }
            }
        }

        // Local-only story archive ("Публикации"): tracks active stories and saves them locally
        // ~5 minutes before expiration (never uses Firebase/Cloudflare).
        com.example.data.FluxStoryArchiveManager.ensureLoaded(this)
        var storyArchiveOn = false
        appScope.launch {
            preferencesRepository.preferencesFlow.collect { p ->
                val wasOn = storyArchiveOn
                storyArchiveOn = p.storyArchiveEnabled
                if (storyArchiveOn && !wasOn) {
                    launch(Dispatchers.IO) {
                        com.example.data.FluxStoryArchiveManager.processStories(
                            context = this@FluxApp,
                            activeStories = maxEngine.stories.value,
                            enabled = true
                        )
                    }
                }
            }
        }
        appScope.launch {
            maxEngine.stories.collect { active ->
                if (storyArchiveOn) {
                    launch(Dispatchers.IO) {
                        com.example.data.FluxStoryArchiveManager.processStories(
                            context = this@FluxApp,
                            activeStories = active,
                            enabled = true
                        )
                    }
                }
            }
        }
        appScope.launch(Dispatchers.IO) {
            while (true) {
                kotlinx.coroutines.delay(60_000L)
                if (storyArchiveOn) {
                    com.example.data.FluxStoryArchiveManager.processStories(
                        context = this@FluxApp,
                        activeStories = maxEngine.stories.value,
                        enabled = true
                    )
                }
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_MODERATE) {
            runCatching { maxEngine.trimMemoryCaches() }
        }
    }
}
