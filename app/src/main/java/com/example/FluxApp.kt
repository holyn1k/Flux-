package com.example

import android.app.Application
import com.example.data.PreferencesRepository
import com.example.data.TdLibClientManager
import com.example.vpn.FluxVpnController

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
        tdLibManager = TdLibClientManager(this)
        tdLibManager.initialize()
        vpnController = FluxVpnController(this, tdLibManager, preferencesRepository)
    }
}
