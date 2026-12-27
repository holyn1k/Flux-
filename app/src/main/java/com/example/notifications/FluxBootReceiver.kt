package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Restores WorkManager periodic MAX background sync and foreground notification service
 * after device reboot (including Huawei/Honor EMUI quick-boot) or app update.
 */
class FluxBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (
            action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == "android.intent.action.QUICKBOOT_POWERON" ||
            action == "com.htc.intent.action.QUICKBOOT_POWERON" ||
            action == "huawei.intent.action.BOOT_COMPLETED"
        ) {
            val appCtx = context.applicationContext
            MaxSyncWorker.schedule(appCtx)
            MaxSyncWorker.triggerImmediate(appCtx)
            if (MaxBackgroundService.shouldBackgroundSync(appCtx)) {
                MaxBackgroundService.scheduleKeepAliveAlarm(appCtx, delayMs = 60_000L)
            }
            if (MaxBackgroundService.shouldKeepAlive(appCtx)) {
                runCatching { MaxBackgroundService.start(appCtx) }
            }
        }
    }
}
