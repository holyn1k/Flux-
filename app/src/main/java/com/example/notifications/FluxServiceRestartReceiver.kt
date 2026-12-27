package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.example.FluxApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Handles both:
 * 1. Reviving MaxBackgroundService after Android/MIUI/HyperOS/EMUI task removal or FGS timeout.
 * 2. Doze-proof ELAPSED_REALTIME_WAKEUP keep-alive ticks that wake the CPU even when
 *    coroutines/delays are frozen in Doze or when the persistent banner is hidden,
 *    probing the MAX socket and syncing missed messages immediately.
 */
class FluxServiceRestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val appCtx = context.applicationContext
        val action = intent?.action ?: ACTION_RESTART_BG_SERVICE

        if (action == ACTION_BG_KEEPALIVE_TICK) {
            if (!MaxBackgroundService.shouldBackgroundSync(appCtx)) {
                MaxBackgroundService.cancelKeepAliveAlarm(appCtx)
                return
            }
            // Immediately re-arm next Doze wakeup tick before doing async work
            MaxBackgroundService.scheduleKeepAliveAlarm(appCtx, delayMs = 60_000L)

            val app = appCtx as? FluxApp ?: return
            if (!app.maxEngine.hasSavedAuthToken()) return
            if (app.isUiInForeground) return

            if (MaxBackgroundService.shouldKeepAlive(appCtx) && !MaxBackgroundService.isRunning.value) {
                runCatching { MaxBackgroundService.start(appCtx) }
            }

            val pendingResult = goAsync()
            val wakeLock = runCatching {
                val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
                pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "flux:bg_alarm_tick")?.apply {
                    setReferenceCounted(false)
                    acquire(12_000L)
                }
            }.getOrNull()

            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
                try {
                    withTimeoutOrNull(9_500L) {
                        val prefs = runCatching { app.preferencesRepository.preferencesFlow.first() }.getOrNull()
                        if (prefs?.backgroundSyncEnabled == false) {
                            MaxBackgroundService.cancelKeepAliveAlarm(appCtx)
                            return@withTimeoutOrNull
                        }
                        app.maxEngine.setVpnBypassEnabled(prefs?.vpnBypassEnabled ?: true)
                        app.maxEngine.start(prefs?.activeAccountId ?: "default")
                        app.maxEngine.syncNowOnce()
                        // Brief grace window so emitted incomingMessageAlerts finish posting notifications
                        delay(1_200L)
                    }
                } finally {
                    runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
                    runCatching { pendingResult.finish() }
                }
            }
            return
        }

        if (MaxBackgroundService.shouldKeepAlive(appCtx)) {
            MaxBackgroundService.start(appCtx)
            MaxSyncWorker.schedule(appCtx)
            MaxSyncWorker.triggerImmediate(appCtx)
        } else if (MaxBackgroundService.shouldBackgroundSync(appCtx)) {
            MaxBackgroundService.scheduleKeepAliveAlarm(appCtx, delayMs = 60_000L)
            MaxSyncWorker.schedule(appCtx)
            MaxSyncWorker.triggerImmediate(appCtx)
        }
    }

    companion object {
        const val ACTION_RESTART_BG_SERVICE = "ru.flux.app.ACTION_RESTART_BG_SERVICE"
        const val ACTION_BG_KEEPALIVE_TICK = "ru.flux.app.ACTION_BG_KEEPALIVE_TICK"
    }
}
