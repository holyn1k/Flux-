package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.example.FluxApp

class FluxNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val chatId = intent.getLongExtra(FluxNotificationHelper.EXTRA_OPEN_CHAT_ID, 0L)
        if (chatId == 0L) return
        val fluxApp = context.applicationContext as? FluxApp ?: return

        when (intent.action) {
            FluxNotificationHelper.ACTION_DIRECT_REPLY -> {
                val results = RemoteInput.getResultsFromIntent(intent)
                val replyText = results?.getCharSequence(FluxNotificationHelper.KEY_TEXT_REPLY)
                    ?.toString()
                    ?.trim()
                    .orEmpty()
                if (replyText.isNotEmpty()) {
                    fluxApp.maxEngine.sendTextMessage(chatId = chatId, text = replyText)
                    fluxApp.maxEngine.markChatRead(chatId = chatId)
                }
                NotificationManagerCompat.from(context).cancel((chatId.hashCode() and 0x7FFFFFFF) + 5000)
            }
            FluxNotificationHelper.ACTION_MARK_READ -> {
                fluxApp.maxEngine.markChatRead(chatId = chatId)
                NotificationManagerCompat.from(context).cancel((chatId.hashCode() and 0x7FFFFFFF) + 5000)
            }
        }
    }
}
