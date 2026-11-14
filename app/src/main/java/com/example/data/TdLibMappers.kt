package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.drinkless.tdlib.TdApi
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object TdLibMappers {

    fun formatTimestamp(unixSeconds: Int): String {
        if (unixSeconds <= 0) return ""
        val msgDate = Date(unixSeconds * 1000L)
        val calMsg = Calendar.getInstance().apply { time = msgDate }
        val calNow = Calendar.getInstance()
        return when {
            calMsg.get(Calendar.YEAR) == calNow.get(Calendar.YEAR) &&
                calMsg.get(Calendar.DAY_OF_YEAR) == calNow.get(Calendar.DAY_OF_YEAR) -> {
                SimpleDateFormat("HH:mm", Locale.getDefault()).format(msgDate)
            }
            calMsg.get(Calendar.YEAR) == calNow.get(Calendar.YEAR) &&
                calNow.get(Calendar.DAY_OF_YEAR) - calMsg.get(Calendar.DAY_OF_YEAR) < 7 -> {
                SimpleDateFormat("EEE", Locale.getDefault()).format(msgDate)
            }
            else -> {
                SimpleDateFormat("dd.MM.yy", Locale.getDefault()).format(msgDate)
            }
        }
    }

    fun formatDateDivider(unixSeconds: Int): String {
        if (unixSeconds <= 0) return ""
        val date = Date(unixSeconds * 1000L)
        return SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(date)
    }

    fun getUserFullName(user: TdApi.User?): String {
        if (user == null) return ""
        return listOf(user.firstName, user.lastName).filter { it.isNotBlank() }.joinToString(" ").ifBlank {
            user.usernames?.editableUsername?.let { "@$it" } ?: "Telegram User"
        }
    }

    fun getUserHandle(user: TdApi.User?): String {
        if (user == null) return ""
        val active = user.usernames?.activeUsernames?.firstOrNull()
            ?: user.usernames?.editableUsername
        return if (!active.isNullOrBlank()) "@$active" else ""
    }

    fun formatMessagePreview(content: TdApi.MessageContent?): String {
        return when (content) {
            null -> ""
            is TdApi.MessageText -> content.text?.text.orEmpty()
            is TdApi.MessagePhoto -> {
                val cap = content.caption?.text.orEmpty()
                if (cap.isNotBlank()) "📷 $cap" else "📷 Фото"
            }
            is TdApi.MessageVideo -> {
                val cap = content.caption?.text.orEmpty()
                if (cap.isNotBlank()) "🎬 $cap" else "🎬 Видео"
            }
            is TdApi.MessageVoiceNote -> "🎤 Голосовое сообщение (${content.voiceNote.duration}с)"
            is TdApi.MessageVideoNote -> "📹 Видеосообщение"
            is TdApi.MessageDocument -> {
                val name = content.document.fileName.ifBlank { "Файл" }
                "📎 $name"
            }
            is TdApi.MessageSticker -> "${content.sticker.emoji} Стикер"
            is TdApi.MessageAnimation -> "GIF"
            is TdApi.MessageAudio -> "🎵 ${content.audio.title.ifBlank { content.audio.fileName }}"
            is TdApi.MessageCall -> "📞 Звонок"
            is TdApi.MessageLocation -> "📍 Геопозиция"
            is TdApi.MessageContact -> "👤 Контакт: ${content.contact.firstName}"
            is TdApi.MessagePoll -> "📊 ${content.poll.question.text}"
            is TdApi.MessageGift -> "🎁 Подарок (${content.gift.sticker.emoji})"
            is TdApi.MessageUpgradedGift -> "✨ Подарок: ${content.gift.title} #${content.gift.number}"
            is TdApi.MessagePinMessage -> "📌 Закреплено сообщение"
            is TdApi.MessageChatAddMembers -> "👥 Добавлен участник"
            is TdApi.MessageChatJoinByLink -> "👥 Вступил(а) по ссылке"
            is TdApi.MessageChatDeleteMember -> "👤 Участник вышел"
            is TdApi.MessageChatChangeTitle -> "Изменено название: ${content.title}"
            else -> "Сообщение"
        }
    }

    fun extractMessageText(content: TdApi.MessageContent?): String {
        return when (content) {
            is TdApi.MessageText -> content.text?.text.orEmpty()
            is TdApi.MessagePhoto -> content.caption?.text.orEmpty()
            is TdApi.MessageVideo -> content.caption?.text.orEmpty()
            is TdApi.MessageDocument -> content.caption?.text.orEmpty()
            is TdApi.MessageVoiceNote -> content.caption?.text.orEmpty()
            is TdApi.MessageAnimation -> content.caption?.text.orEmpty()
            is TdApi.MessageAudio -> content.caption?.text.orEmpty()
            is TdApi.MessageGift -> content.text?.text.orEmpty()
            is TdApi.MessageUpgradedGift -> ""
            is TdApi.MessagePoll -> ""
            is TdApi.MessageCall -> "📞 Звонок (${content.duration}с)"
            is TdApi.MessagePinMessage -> "📌 Сообщение закреплено"
            is TdApi.MessageChatAddMembers -> "👥 Новый участник в чате"
            is TdApi.MessageChatJoinByLink -> "👥 Присоединился по ссылке"
            is TdApi.MessageChatChangeTitle -> "Название изменено: ${content.title}"
            is TdApi.MessageLocation -> "📍 ${content.location.latitude}, ${content.location.longitude}"
            is TdApi.MessageContact -> "👤 ${content.contact.firstName} ${content.contact.lastName} (${content.contact.phoneNumber})"
            else -> ""
        }
    }

    fun extractLocalFilePath(file: TdApi.File?): String? {
        if (file == null) return null
        val local = file.local ?: return null
        return if (local.isDownloadingCompleted && local.path.isNotBlank() && File(local.path).exists()) {
            local.path
        } else {
            null
        }
    }

    fun copyUriToTempFile(context: Context, uri: Uri, prefix: String): File? {
        return try {
            val resolver = context.contentResolver
            var displayName = "${prefix}_${System.currentTimeMillis()}"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) displayName = name
                    }
                }
            }
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val outDir = File(context.cacheDir, "td_uploads").apply { mkdirs() }
            val outFile = File(outDir, safeName)
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            }
            if (outFile.exists() && outFile.length() > 0L) outFile else null
        } catch (_: Exception) {
            null
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.1f MB", mb)
    }

    fun formatDuration(seconds: Int): String {
        val m = seconds / 60
        val s = seconds % 60
        return String.format(Locale.US, "%d:%02d", m, s)
    }
}
