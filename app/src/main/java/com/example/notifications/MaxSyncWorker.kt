package com.example.notifications

import android.content.Context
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
 * syncs unread chats/messages, and keeps MaxBackgroundService alive for instant push notifications.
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
            MaxBackgroundService.stop(applicationContext)
            return Result.success()
        }
        return runCatching {
            withContext(Dispatchers.Main.immediate) {
                app.maxEngine.setVpnBypassEnabled(prefs?.vpnBypassEnabled ?: true)
                if (app.maxEngine.hasSavedAuthToken()) {
                    app.maxEngine.start(prefs?.activeAccountId ?: "default")
                }
                app.maxEngine.syncNowOnce()
            }
            if (showBanner) {
                if (!MaxBackgroundService.isRunning.value) {
                    MaxBackgroundService.start(applicationContext)
                }
            } else {
                MaxBackgroundService.stop(applicationContext)
            }
            // Give the MAX socket enough time to finish handshake & emit incomingMessageAlerts
            // before Huawei/Honor PowerGenie freezes the background worker process.
            if (!app.isUiInForeground) {
                delay(6_000L)
            }
            Result.success()
        }.getOrElse {
            Result.retry()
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
