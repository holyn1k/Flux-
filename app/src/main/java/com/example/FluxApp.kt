package com.example

import android.app.Application
import com.example.data.PreferencesRepository
import com.flux.shared.AndroidSharedStorageHolder
import com.flux.shared.max.MaxClientEngine

class FluxApp : Application() {
    lateinit var preferencesRepository: PreferencesRepository
        private set
    lateinit var maxEngine: MaxClientEngine
        private set

    @Volatile
    var isUiInForeground: Boolean = false

    override fun onCreate() {
        super.onCreate()
        AndroidSharedStorageHolder.init(this)
        preferencesRepository = PreferencesRepository(this)
        maxEngine = MaxClientEngine()
    }
}
