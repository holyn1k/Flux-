package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object FluxNotificationHelper {

    const val EXTRA_OPEN_CHAT_ID = "extra_open_chat_id"
    private const val CHANNEL_MESSAGES = "flux_messages_channel"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(NotificationManager::class.java) ?: return
            if (mgr.getNotificationChannel(CHANNEL_MESSAGES) == null) {
                val channel = NotificationChannel(
                    CHANNEL_MESSAGES,
                    "Сообщения",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Уведомления о входящих сообщениях"
                    enableVibration(true)
                }
                mgr.createNotificationChannel(channel)
            }
        }
    }

    fun showIncomingMessage(
        context: Context,
        chatId: Long,
        chatTitle: String,
        senderName: String,
        messageText: String,
        isGroupOrChannel: Boolean
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannels(context)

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

        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(chatTitle.ifBlank { "flux" })
            .setContentText(body.ifBlank { "Новое сообщение" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(body.ifBlank { "Новое сообщение" }))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(requestCode, notification)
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
