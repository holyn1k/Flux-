package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object FluxNotificationHelper {

    const val EXTRA_OPEN_CHAT_ID = "extra_open_chat_id"
    const val ACTION_DIRECT_REPLY = "ru.flux.app.ACTION_DIRECT_REPLY"
    const val ACTION_MARK_READ = "ru.flux.app.ACTION_MARK_READ"
    const val KEY_TEXT_REPLY = "key_flux_text_reply"
    const val BG_SYNC_NOTIFICATION_ID = 4001
    private const val CHANNEL_MESSAGES = "flux_messages_channel"
    private const val CHANNEL_MESSAGES_VIBRATE = "flux_messages_vibrate_channel"
    private const val CHANNEL_MESSAGES_SILENT = "flux_messages_silent_channel"
    private const val CHANNEL_CALLS = "flux_calls_channel"
    private const val CHANNEL_BACKGROUND_SYNC = "flux_bg_sync_channel_v2"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(NotificationManager::class.java) ?: return
            if (mgr.getNotificationChannel(CHANNEL_MESSAGES) == null) {
                mgr.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_MESSAGES,
                        "Сообщения MAX",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "Уведомления о входящих сообщениях со звуком"
                        enableVibration(true)
                    }
                )
            }
            if (mgr.getNotificationChannel(CHANNEL_MESSAGES_VIBRATE) == null) {
                mgr.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_MESSAGES_VIBRATE,
                        "Сообщения MAX (только вибрация)",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "Уведомления без звука с вибрацией"
                        setSound(null, null)
                        enableVibration(true)
                    }
                )
            }
            if (mgr.getNotificationChannel(CHANNEL_MESSAGES_SILENT) == null) {
                mgr.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_MESSAGES_SILENT,
                        "Сообщения MAX (без звука)",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Тихие уведомления о сообщениях"
                        setSound(null, null)
                        enableVibration(false)
                    }
                )
            }
            if (mgr.getNotificationChannel(CHANNEL_CALLS) == null) {
                mgr.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_CALLS,
                        "Входящие звонки MAX",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "Уведомления о входящих звонках"
                        enableVibration(true)
                    }
                )
            }
            if (mgr.getNotificationChannel(CHANNEL_BACKGROUND_SYNC) == null) {
                mgr.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_BACKGROUND_SYNC,
                        "Фоновое подключение MAX",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Поддержка фонового получения сообщений и звонков"
                        setShowBadge(false)
                        setSound(null, null)
                        enableVibration(false)
                        enableLights(false)
                    }
                )
            }
        }
    }

    fun buildBackgroundSyncNotification(context: Context, statusText: String): Notification {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            BG_SYNC_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val hideIntent = Intent(context, MaxBackgroundService::class.java).apply {
            action = MaxBackgroundService.ACTION_HIDE_BANNER
        }
        val hidePi = PendingIntent.getService(
            context,
            BG_SYNC_NOTIFICATION_ID + 1,
            hideIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_BACKGROUND_SYNC)
            .setSmallIcon(R.drawable.ic_stat_flux)
            .setContentTitle("flux • MAX")
            .setContentText(statusText)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(pi)
            .addAction(0, "Скрыть", hidePi)
            .build()
            .apply {
                flags = flags or Notification.FLAG_NO_CLEAR or Notification.FLAG_ONGOING_EVENT
            }
    }

    fun buildActiveCallNotification(
        context: Context,
        peerName: String,
        statusText: String,
        isVideo: Boolean
    ): Notification {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            BG_SYNC_NOTIFICATION_ID + 2,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (isVideo) "Видеозвонок • $peerName" else "Звонок • $peerName"
        return NotificationCompat.Builder(context, CHANNEL_BACKGROUND_SYNC)
            .setSmallIcon(R.drawable.ic_stat_flux)
            .setContentTitle(title)
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(pi)
            .build()
    }

    fun showIncomingMessage(
        context: Context,
        chatId: Long,
        chatTitle: String,
        senderName: String,
        messageText: String,
        isGroupOrChannel: Boolean,
        hideLockScreenPreview: Boolean = false,
        playSound: Boolean = true,
        vibrate: Boolean = true,
        showBadge: Boolean = true
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannels(context)

        val channelId = when {
            playSound -> CHANNEL_MESSAGES
            vibrate -> CHANNEL_MESSAGES_VIBRATE
            else -> CHANNEL_MESSAGES_SILENT
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_CHAT_ID, chatId)
        }
        val requestCode = notificationIdForChat(chatId)
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val body = if (isGroupOrChannel && senderName.isNotBlank() && senderName != chatTitle) {
            "$senderName: $messageText"
        } else {
            messageText
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_flux)
            .setContentTitle(chatTitle.ifBlank { "flux" })
            .setContentText(body.ifBlank { "Новое сообщение" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(body.ifBlank { "Новое сообщение" }))
            .setPriority(if (playSound || vibrate) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
            .setSilent(!playSound && !vibrate)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyIntent = Intent(context, FluxNotificationActionReceiver::class.java).apply {
            action = ACTION_DIRECT_REPLY
            putExtra(EXTRA_OPEN_CHAT_ID, chatId)
        }
        val replyPi = PendingIntent.getBroadcast(
            context,
            requestCode + 100_000,
            replyIntent,
            replyFlags
        )
        val remoteInput = RemoteInput.Builder(KEY_TEXT_REPLY)
            .setLabel("Ответить…")
            .build()
        val replyAction = NotificationCompat.Action.Builder(
            R.drawable.ic_stat_flux,
            "Ответить",
            replyPi
        ).addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(true)
            .build()

        val markReadIntent = Intent(context, FluxNotificationActionReceiver::class.java).apply {
            action = ACTION_MARK_READ
            putExtra(EXTRA_OPEN_CHAT_ID, chatId)
        }
        val markReadPi = PendingIntent.getBroadcast(
            context,
            requestCode + 200_000,
            markReadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val markReadAction = NotificationCompat.Action.Builder(
            0,
            "Прочитано",
            markReadPi
        ).build()

        builder
            .addAction(replyAction)
            .addAction(markReadAction)

        if (!showBadge) {
            builder.setNumber(0)
        }

        if (hideLockScreenPreview) {
            val publicVersion = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_stat_flux)
                .setContentTitle("flux")
                .setContentText("Новое сообщение")
                .build()
            builder
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(requestCode, builder.build())
        }
    }

    const val EXTRA_INCOMING_CALL = "flux_incoming_call"
    const val NOTIFICATION_ID_INCOMING_CALL = 4002

    fun canUseFullScreenCallIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        return runCatching { nm?.canUseFullScreenIntent() != false }.getOrDefault(true)
    }

    fun createFullScreenIntentSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = android.net.Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun showIncomingCallNotification(context: Context, callerName: String, isVideo: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_INCOMING_CALL, true)
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_INCOMING_CALL,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (isVideo) "Входящий видеозвонок MAX" else "Входящий звонок MAX"
        val builder = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_stat_flux)
            .setContentTitle(title)
            .setContentText(callerName.ifBlank { "Абонент MAX" })
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_INCOMING_CALL, builder.build())
        }
    }

    fun cancelIncomingCallNotification(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_INCOMING_CALL)
        }
    }

    fun cancelChatNotification(context: Context, chatId: Long) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(notificationIdForChat(chatId))
        }
    }

    private fun notificationIdForChat(chatId: Long): Int =
        10_000 + ((chatId xor (chatId ushr 32)).toInt() and 0x00FFFFFF)
}
