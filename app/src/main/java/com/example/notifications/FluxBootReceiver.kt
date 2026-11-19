package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Restores WorkManager periodic MAX background sync and foreground notification service
 * after device reboot or app update.
 */
class FluxBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            MaxSyncWorker.schedule(context.applicationContext)
            MaxSyncWorker.triggerImmediate(context.applicationContext)
        }
    }
}
