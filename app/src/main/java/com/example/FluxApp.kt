package com.example

import android.app.Application
import com.example.data.PreferencesRepository
import com.example.data.TdLibClientManager
import com.example.vpn.FluxVpnController

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class FluxApp : Application() {
    lateinit var preferencesRepository: PreferencesRepository
        private set
    lateinit var tdLibManager: TdLibClientManager
        private set
    lateinit var vpnController: FluxVpnController
        private set

    override fun onCreate() {
        super.onCreate()
        preferencesRepository = PreferencesRepository(this)
        val initialPrefs = runBlocking(Dispatchers.IO) {
            runCatching { preferencesRepository.preferencesFlow.first() }.getOrNull()
        }
        val activeDbDir = initialPrefs?.accounts
            ?.firstOrNull { it.id == initialPrefs.activeAccountId }
            ?.dbDirName
            ?: "tdlib"
        tdLibManager = TdLibClientManager(this)
        tdLibManager.initialize(activeDbDir)
        vpnController = FluxVpnController(this, tdLibManager, preferencesRepository)
    }
}
