package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.example.FluxApp
import com.example.MainActivity
import com.example.R
import com.flux.shared.max.MaxChatKind
import com.flux.shared.max.MaxMappers
import com.flux.shared.max.MaxMessage
import kotlinx.coroutines.flow.first

object FluxNotificationHelper {

    const val EXTRA_OPEN_CHAT_ID = "extra_open_chat_id"
    const val ACTION_DIRECT_REPLY = "ru.flux.app.ACTION_DIRECT_REPLY"
    const val ACTION_MARK_READ = "ru.flux.app.ACTION_MARK_READ"
    const val KEY_TEXT_REPLY = "key_flux_text_reply"
    const val BG_SYNC_NOTIFICATION_ID = 4001
    private const val CHANNEL_MESSAGES = "flux_messages_channel_v3"
    private const val CHANNEL_MESSAGES_VIBRATE = "flux_messages_vibrate_channel_v3"
    private const val CHANNEL_MESSAGES_SILENT = "flux_messages_silent_channel_v3"
    private const val CHANNEL_CALLS = "flux_calls_channel_v4"
    private const val CHANNEL_BACKGROUND_SYNC = "flux_bg_sync_channel_v2"

    private val notifiedMessageIds = LinkedHashSet<Long>()

    fun isHuaweiOrHonorDevice(): Boolean {
        val m = Build.MANUFACTURER.orEmpty().lowercase()
        val b = Build.BRAND.orEmpty().lowercase()
        return m.contains("huawei") || b.contains("huawei") || m.contains("honor") || b.contains("honor")
    }

    fun openOemAutoLaunchSettings(context: Context): Boolean {
        val candidates = listOf(
            // Huawei EMUI / HarmonyOS App Launch & Protected Apps
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
            // Honor MagicOS
            ComponentName("com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            ComponentName("com.hihonor.systemmanager", "com.hihonor.systemmanager.optimize.process.ProtectActivity"),
            // Xiaomi MIUI / HyperOS
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            // Oppo / Realme / OnePlus
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.oplus.battery", "com.oplus.powermanager.fuelgaue.PowerUsageModelActivity"),
            // Vivo
            ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")
        )
        for (comp in candidates) {
            val intent = Intent().apply {
                component = comp
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(intent) }.isSuccess) return true
        }
        return runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.isSuccess
    }

    fun openAppNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(intent) }.isFailure) {
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    private fun isDeviceUnlockedAndInteractive(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
        val interactive = runCatching { pm?.isInteractive != false }.getOrDefault(true)
        val locked = runCatching { km?.isKeyguardLocked == true }.getOrDefault(false)
        return interactive && !locked
    }

    suspend fun dispatchIncomingMessageAlert(app: FluxApp, msg: MaxMessage) {
        // Only suppress system notification if UI is truly in foreground AND screen is unlocked & interactive.
        if (app.isUiInForeground && isDeviceUnlockedAndInteractive(app)) return
        val dedupKey = if (msg.id != 0L) msg.id else (msg.chatId * 31L + msg.timestampSec)
        val shouldNotify = synchronized(notifiedMessageIds) {
            if (dedupKey in notifiedMessageIds) {
                false
            } else {
                notifiedMessageIds.add(dedupKey)
                if (notifiedMessageIds.size > 160) {
                    val iter = notifiedMessageIds.iterator()
                    if (iter.hasNext()) {
                        iter.next()
                        iter.remove()
                    }
                }
                true
            }
        }
        if (!shouldNotify) return

        val prefs = runCatching { app.preferencesRepository.preferencesFlow.first() }.getOrNull()
        if (prefs?.notificationsMasterEnabled == false) return
        val chat = app.maxEngine.chats.value.firstOrNull { it.id == msg.chatId }
        if (chat?.isMuted == true) return
        val isGroupOrChannel = chat?.kind == MaxChatKind.GROUP || chat?.kind == MaxChatKind.CHANNEL
        val enabledForScope = when (chat?.kind) {
            MaxChatKind.CHANNEL -> !(prefs?.notifChannelMuted ?: false)
            MaxChatKind.GROUP -> !(prefs?.notifGroupMuted ?: false)
            else -> !(prefs?.notifPrivateMuted ?: false)
        }
        if (!enabledForScope) return
        val showPreview = when (chat?.kind) {
            MaxChatKind.CHANNEL -> prefs?.notifChannelPreview ?: true
            MaxChatKind.GROUP -> prefs?.notifGroupPreview ?: true
            else -> prefs?.notifPrivatePreview ?: true
        }
        val playSound = when (chat?.kind) {
            MaxChatKind.CHANNEL -> prefs?.notifChannelSound ?: false
            MaxChatKind.GROUP -> prefs?.notifGroupSound ?: true
            else -> prefs?.notifPrivateSound ?: true
        }
        val vibrate = when (chat?.kind) {
            MaxChatKind.CHANNEL -> prefs?.notifChannelVibrate ?: false
            MaxChatKind.GROUP -> prefs?.notifGroupVibrate ?: true
            else -> prefs?.notifPrivateVibrate ?: true
        }
        val previewText = if (showPreview) {
            MaxMappers.formatMessagePreview(msg).ifBlank { "Новое сообщение" }
        } else {
            "Новое сообщение"
        }
        val resolvedTitle = app.maxEngine.resolveAlertDisplayTitle(
            chatId = msg.chatId,
            senderId = msg.senderId,
            fallbackSenderName = msg.senderName
        )
        showIncomingMessage(
            context = app.applicationContext,
            chatId = msg.chatId,
            chatTitle = resolvedTitle,
            senderName = msg.senderName,
            messageText = previewText,
            isGroupOrChannel = isGroupOrChannel,
            hideLockScreenPreview = prefs?.privacyLockScreenHidePreview ?: true,
            playSound = playSound,
            vibrate = vibrate,
            showBadge = prefs?.notifBadgeCount ?: true
        )
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(NotificationManager::class.java) ?: return
            val defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val notifAudioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val callSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val callAudioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            if (mgr.getNotificationChannel(CHANNEL_MESSAGES) == null) {
                mgr.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_MESSAGES,
                        "Сообщения MAX",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "Уведомления о входящих сообщениях со звуком"
                        setSound(defaultSoundUri, notifAudioAttrs)
                        enableVibration(true)
                        vibrationPattern = longArrayOf(0L, 180L, 100L, 180L)
                        enableLights(true)
                        setShowBadge(true)
                        lockscreenVisibility = Notification.VISIBILITY_PRIVATE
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
                        vibrationPattern = longArrayOf(0L, 180L, 100L, 180L)
                        enableLights(true)
                        setShowBadge(true)
                        lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                    }
                )
            }
            if (mgr.getNotificationChannel(CHANNEL_MESSAGES_SILENT) == null) {
                mgr.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_MESSAGES_SILENT,
                        "Сообщения MAX (без звука)",
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "Тихие уведомления о сообщениях"
                        setSound(null, null)
                        enableVibration(false)
                        setShowBadge(true)
                        lockscreenVisibility = Notification.VISIBILITY_PRIVATE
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
                        description = "Уведомления о входящих звонках со звуком рингтона"
                        setSound(callSoundUri, callAudioAttrs)
                        enableVibration(true)
                        vibrationPattern = longArrayOf(0L, 600L, 400L, 600L)
                        enableLights(true)
                        setBypassDnd(true)
                        lockscreenVisibility = Notification.VISIBILITY_PRIVATE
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
        hideLockScreenPreview: Boolean = true,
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

        val preferredChannelId = when {
            playSound -> CHANNEL_MESSAGES
            vibrate -> CHANNEL_MESSAGES_VIBRATE
            else -> CHANNEL_MESSAGES_SILENT
        }
        val channelId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(NotificationManager::class.java)
            val preferred = mgr?.getNotificationChannel(preferredChannelId)
            if (preferred != null && preferred.importance == NotificationManager.IMPORTANCE_NONE) {
                listOf(CHANNEL_MESSAGES, CHANNEL_MESSAGES_VIBRATE, CHANNEL_MESSAGES_SILENT)
                    .firstOrNull { id ->
                        (mgr.getNotificationChannel(id)?.importance ?: NotificationManager.IMPORTANCE_NONE) != NotificationManager.IMPORTANCE_NONE
                    } ?: preferredChannelId
            } else {
                preferredChannelId
            }
        } else {
            preferredChannelId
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

        val defaults = buildDefaultsMask(playSound = playSound, vibrate = vibrate)

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_flux)
            .setContentTitle(chatTitle.ifBlank { "flux" })
            .setContentText(body.ifBlank { "Новое сообщение" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(body.ifBlank { "Новое сообщение" }))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(if (playSound || vibrate) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (!playSound && !vibrate) {
            builder.setSilent(true)
        } else {
            builder.setDefaults(defaults)
        }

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
                .setContentText("Новое уведомление")
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .build()
            builder
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
        } else {
            builder.setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        }

        val built = builder.build()
        runCatching {
            val mgr = context.getSystemService(NotificationManager::class.java)
            if (mgr != null) {
                mgr.notify(requestCode, built)
            } else {
                NotificationManagerCompat.from(context).notify(requestCode, built)
            }
        }
    }

    private fun buildDefaultsMask(playSound: Boolean, vibrate: Boolean): Int {
        var mask = NotificationCompat.DEFAULT_LIGHTS
        if (playSound) mask = mask or NotificationCompat.DEFAULT_SOUND
        if (vibrate) mask = mask or NotificationCompat.DEFAULT_VIBRATE
        return mask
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
        val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val publicCallVersion = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_stat_flux)
            .setContentTitle("flux")
            .setContentText("Новое уведомление")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
        val builder = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_stat_flux)
            .setContentTitle(title)
            .setContentText(callerName.ifBlank { "Абонент MAX" })
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicCallVersion)
            .setSound(ringtoneUri)
            .setVibrate(longArrayOf(0L, 600L, 400L, 600L))
            .setOngoing(true)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)

        val notif = builder.build().apply {
            flags = flags or Notification.FLAG_INSISTENT
        }

        runCatching {
            val mgr = context.getSystemService(NotificationManager::class.java)
            if (mgr != null) {
                mgr.notify(NOTIFICATION_ID_INCOMING_CALL, notif)
            } else {
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_INCOMING_CALL, notif)
            }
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
