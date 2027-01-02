package com.example.notifications

import android.content.Context
import android.os.PowerManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.FluxApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * WorkManager background "Service Worker" that periodically wakes up the MAX socket,
 * syncs unread chats/messages, re-arms Doze-proof AlarmManager wakeups, and keeps
 * MaxBackgroundService alive for instant push notifications across Android & Huawei/Honor.
 */
class MaxSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? FluxApp ?: return Result.success()
        val prefs = runCatching { app.preferencesRepository.preferencesFlow.first() }.getOrNull()
        val bgEnabled = prefs?.backgroundSyncEnabled != false
        val showBanner = prefs?.showBackgroundNotification != false
        MaxBackgroundService.saveKeepAlivePrefs(applicationContext, bgEnabled, showBanner)
        if (!bgEnabled) {
            MaxBackgroundService.cancelKeepAliveAlarm(applicationContext)
            MaxBackgroundService.stop(applicationContext)
            return Result.success()
        }
        val wakeLock = runCatching {
            val pm = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "flux:sync_worker")?.apply {
                setReferenceCounted(false)
                acquire(14_000L)
            }
        }.getOrNull()

        return try {
            val synced = withContext(Dispatchers.Main.immediate) {
                app.maxEngine.setVpnBypassEnabled(prefs?.vpnBypassEnabled ?: true)
                if (app.maxEngine.hasSavedAuthToken()) {
                    app.maxEngine.start(prefs?.activeAccountId ?: "default")
                    MaxBackgroundService.scheduleKeepAliveAlarm(applicationContext, delayMs = 60_000L)
                }
                app.maxEngine.syncNowOnce()
            }
            if (showBanner && app.maxEngine.hasSavedAuthToken()) {
                if (!MaxBackgroundService.isRunning.value) {
                    MaxBackgroundService.start(applicationContext)
                }
            } else if (!showBanner) {
                MaxBackgroundService.stop(applicationContext)
            }
            if (prefs?.storyArchiveEnabled == true) {
                runCatching {
                    com.example.data.FluxStoryArchiveManager.processStories(
                        context = applicationContext,
                        activeStories = app.maxEngine.stories.value,
                        enabled = true,
                        // WorkManager periodic interval is ~15m; use extra 10m lead in background so Doze doesn't miss the 5m window.
                        extraLeadWindowMs = 10L * 60L * 1000L
                    )
                }
            }
            // Allow emitted incomingMessageAlerts to finish dispatching to NotificationManager
            // before OEM power managers (Huawei PowerGenie / Xiaomi MIUI) freeze the worker.
            if (!app.isUiInForeground) {
                delay(if (synced) 2_500L else 4_500L)
            }
            Result.success()
        } catch (_: Throwable) {
            Result.retry()
        } finally {
            runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "flux_max_background_sync_worker"
        private const val IMMEDIATE_WORK_NAME = "flux_max_immediate_sync_worker"

        fun schedule(context: Context) {
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()

                val periodicRequest = PeriodicWorkRequestBuilder<MaxSyncWorker>(
                    15,
                    TimeUnit.MINUTES
                )
                    .setConstraints(constraints)
                    .build()

                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    periodicRequest
                )
            }
        }

        fun triggerImmediate(context: Context) {
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val oneShot = OneTimeWorkRequestBuilder<MaxSyncWorker>()
                    .setConstraints(constraints)
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .build()
                WorkManager.getInstance(context).enqueueUniqueWork(
                    IMMEDIATE_WORK_NAME,
                    ExistingWorkPolicy.KEEP,
                    oneShot
                )
            }
        }

        fun cancel(context: Context) {
            runCatching {
                WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK_NAME)
                WorkManager.getInstance(context).cancelUniqueWork(IMMEDIATE_WORK_NAME)
            }
        }
    }
}
