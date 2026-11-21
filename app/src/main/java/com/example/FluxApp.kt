package com.example

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.FluxCacheManager
import com.example.data.PreferencesRepository
import com.example.notifications.MaxSyncWorker
import com.flux.shared.AndroidSharedStorageHolder
import com.flux.shared.badges.FluxBadgesService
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

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    var isUiInForeground: Boolean = false

    override fun newImageLoader(): ImageLoader {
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
                    .maxSizePercent(0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "image_cache"))
                    .maxSizeBytes(50L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(true)
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        AndroidSharedStorageHolder.init(this)
        preferencesRepository = PreferencesRepository(this)
        maxEngine = MaxClientEngine()
        FluxBadgesService.startAutoRefresh()
        appScope.launch {
            val prefs = runCatching { preferencesRepository.preferencesFlow.first() }.getOrNull()
            maxEngine.setVpnBypassEnabled(prefs?.vpnBypassEnabled ?: true)
            maxEngine.setKeepDeletedMessages(prefs?.privacyKeepDeletedMessages ?: false)
            if (prefs?.backgroundSyncEnabled != false) {
                MaxSyncWorker.schedule(this@FluxApp)
            }
            if (prefs?.cacheAutoCleanEnabled != false) {
                val maxMb = (prefs?.cacheMaxSizeMb ?: 100).coerceIn(30, 500)
                launch(Dispatchers.IO) {
                    FluxCacheManager.autoCleanIfNeeded(this@FluxApp, maxMb * 1024L * 1024L)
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
