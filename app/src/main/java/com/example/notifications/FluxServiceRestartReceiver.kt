package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Revives MaxBackgroundService shortly after Android/MIUI/HyperOS removes the task
 * when the user swipes the app away from Recents, as long as background sync and
 * the persistent notification banner remain enabled by the user.
 */
class FluxServiceRestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val appCtx = context.applicationContext
        if (!MaxBackgroundService.shouldKeepAlive(appCtx)) return
        MaxBackgroundService.start(appCtx)
        MaxSyncWorker.schedule(appCtx)
        MaxSyncWorker.triggerImmediate(appCtx)
    }

    companion object {
        const val ACTION_RESTART_BG_SERVICE = "ru.flux.app.ACTION_RESTART_BG_SERVICE"
    }
}
