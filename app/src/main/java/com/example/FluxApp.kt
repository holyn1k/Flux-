package com.example

import android.app.Application
import com.example.data.PreferencesRepository
import com.example.notifications.MaxSyncWorker
import com.flux.shared.AndroidSharedStorageHolder
import com.flux.shared.max.MaxClientEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class FluxApp : Application() {
    lateinit var preferencesRepository: PreferencesRepository
        private set
    lateinit var maxEngine: MaxClientEngine
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    var isUiInForeground: Boolean = false

    override fun onCreate() {
        super.onCreate()
        AndroidSharedStorageHolder.init(this)
        preferencesRepository = PreferencesRepository(this)
        maxEngine = MaxClientEngine()
        appScope.launch {
            val prefs = runCatching { preferencesRepository.preferencesFlow.first() }.getOrNull()
            maxEngine.setVpnBypassEnabled(prefs?.vpnBypassEnabled ?: true)
            if (prefs?.backgroundSyncEnabled != false) {
                MaxSyncWorker.schedule(this@FluxApp)
            }
        }
    }
}
