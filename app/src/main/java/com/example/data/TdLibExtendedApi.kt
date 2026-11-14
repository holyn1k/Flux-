package com.example.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import org.webrtc.EglBase
import org.webrtc.VideoSink
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

internal fun TdLibClientManager.refreshActiveGroupCallIfMatched(groupCallId: Int) {
    val current = _activeGroupCall.value
    val gc = groupCallsMap[groupCallId] ?: return
    val chatId = current?.takeIf { it.callId == groupCallId }?.chatId
        ?: chatsMap.values.firstOrNull { it.videoChat.groupCallId == groupCallId }?.id
        ?: 0L

    if (current != null && current.callId != groupCallId && !gc.isJoined) return
    if (current == null && !gc.isJoined) return

    val rawParticipants = groupCallParticipantsMap[groupCallId]?.let { synchronized(it) { it.toList() } }.orEmpty()
    val participantsUi = rawParticipants.map { p ->
        val uid = (p.participantId as? TdApi.MessageSenderUser)?.userId
        val name = when (val s = p.participantId) {
            is TdApi.MessageSenderUser -> TdLibMappers.getUserFullName(usersMap[s.userId]).ifBlank { "User #${s.userId}" }
            is TdApi.MessageSenderChat -> chatsMap[s.chatId]?.title ?: "Channel"
            else -> "Участник"
        }
        val avatar = if (uid != null) resolveFilePath(usersMap[uid]?.profilePhoto?.small) else null
        GroupCallParticipantUi(
            name = name,
            avatarPath = avatar,
            isSpeaking = p.isSpeaking,
            isMuted = p.isMutedForCurrentUser || p.isMutedForAllUsers || !p.canUnmuteSelf,
            isHandRaised = p.isHandRaised,
            isCurrentUser = p.isCurrentUser,
            senderUserId = uid
        )
    }
    val myPart = participantsUi.firstOrNull { it.isCurrentUser }
    _activeGroupCall.value = GroupCallUi(
        callId = gc.id,
        chatId = chatId,
        title = gc.title.ifBlank { chatsMap[chatId]?.title ?: "Голосовой чат" },
        isJoined = gc.isJoined,
        isVideoChat = gc.isVideoChat,
        participantCount = gc.participantCount.coerceAtLeast(participantsUi.size),
        isMyMuted = myPart?.isMuted ?: false,
        participants = participantsUi
    )
}

suspend fun TdLibClientManager.loadGroupCallDetails(chatId: Long, groupCallId: Int): GroupCallUi? {
    val gc = sendRequest(TdApi.GetGroupCall(groupCallId)).getOrNull() ?: return null
    groupCallsMap[gc.id] = gc
    sendRequest(TdApi.LoadGroupCallParticipants(groupCallId, 40))
    val chat = chatsMap[chatId]
    val rawParticipants = groupCallParticipantsMap[groupCallId]?.let { synchronized(it) { it.toList() } }.orEmpty()
    val participantsUi = rawParticipants.map { p ->
        val uid = (p.participantId as? TdApi.MessageSenderUser)?.userId
        val name = when (val s = p.participantId) {
            is TdApi.MessageSenderUser -> TdLibMappers.getUserFullName(usersMap[s.userId]).ifBlank { "User #${s.userId}" }
            is TdApi.MessageSenderChat -> chatsMap[s.chatId]?.title ?: "Channel"
            else -> "Участник"
        }
        GroupCallParticipantUi(
            name = name,
            avatarPath = uid?.let { resolveFilePath(usersMap[it]?.profilePhoto?.small) },
            isSpeaking = p.isSpeaking,
            isMuted = p.isMutedForCurrentUser || p.isMutedForAllUsers || !p.canUnmuteSelf,
            isHandRaised = p.isHandRaised,
            isCurrentUser = p.isCurrentUser,
            senderUserId = uid
        )
    }
    val ui = GroupCallUi(
        callId = gc.id,
        chatId = chatId,
        title = gc.title.ifBlank { chat?.title ?: "Голосовой чат" },
        isJoined = gc.isJoined,
        isVideoChat = gc.isVideoChat,
        participantCount = gc.participantCount.coerceAtLeast(participantsUi.size),
        isMyMuted = participantsUi.firstOrNull { it.isCurrentUser }?.isMuted ?: false,
        participants = participantsUi
    )
    if (gc.isJoined) {
        _activeGroupCall.value = ui
    }
    return ui
}

suspend fun TdLibClientManager.startOrJoinVideoChat(chatId: Long, title: String = ""): Result<GroupCallUi> {
    val chat = chatsMap[chatId] ?: sendRequest(TdApi.GetChat(chatId)).getOrNull()
    val existingCallId = chat?.videoChat?.groupCallId ?: 0
    val targetCallId = if (existingCallId > 0) {
        existingCallId
    } else {
        val created = sendRequest(TdApi.CreateVideoChat(chatId, title.ifBlank { chat?.title ?: "Voice Chat" }, 0, false))
        if (created.isFailure) return Result.failure(created.exceptionOrNull()!!)
        created.getOrThrow().id
    }

    val joinRes = sendRequest(
        TdApi.JoinVideoChat(
            targetCallId,
            null,
            TdApi.GroupCallJoinParameters(0, "", false, false),
            ""
        )
    )
    if (joinRes.isFailure) return Result.failure(joinRes.exceptionOrNull()!!)
    val ui = loadGroupCallDetails(chatId, targetCallId)
        ?: GroupCallUi(targetCallId, chatId, title.ifBlank { chat?.title ?: "Voice Chat" }, true, false, 1, false)
    _activeGroupCall.value = ui
    return Result.success(ui)
}

suspend fun TdLibClientManager.toggleGroupCallMyMute(groupCallId: Int, mute: Boolean) {
    if (myUserId == 0L) myUserId = sendRequest(TdApi.GetMe()).getOrNull()?.id ?: 0L
    sendRequest(TdApi.ToggleGroupCallParticipantIsMuted(groupCallId, TdApi.MessageSenderUser(myUserId), mute))
    _activeGroupCall.value = _activeGroupCall.value?.let { cur ->
        if (cur.callId == groupCallId) cur.copy(isMyMuted = mute) else cur
    }
}

suspend fun TdLibClientManager.leaveActiveGroupCall(groupCallId: Int) {
    sendRequest(TdApi.LeaveGroupCall(groupCallId))
    _activeGroupCall.value = null
}

suspend fun TdLibClientManager.endActiveGroupCall(groupCallId: Int) {
    sendRequest(TdApi.EndGroupCall(groupCallId))
    _activeGroupCall.value = null
}

// --- Chat Folders ---
suspend fun TdLibClientManager.createChatFolder(
    title: String,
    includeGroups: Boolean,
    includeChannels: Boolean,
    includeContacts: Boolean,
    includeBots: Boolean
): Result<Unit> {
    val folder = TdApi.ChatFolder(
        TdApi.ChatFolderName(TdApi.FormattedText(title.trim(), emptyArray()), false),
        TdApi.ChatFolderIcon("Custom"),
        0,
        false,
        longArrayOf(),
        longArrayOf(),
        longArrayOf(),
        false,
        false,
        false,
        includeContacts,
        includeContacts,
        includeBots,
        includeGroups,
        includeChannels
    )
    return sendRequest(TdApi.CreateChatFolder(folder)).map { }
}

// --- Forum Topics & Message Threads (Channel Comments) ---
suspend fun TdLibClientManager.getForumTopics(chatId: Long): List<ForumTopicUi> {
    val res = sendRequest(TdApi.GetForumTopics(chatId, "", 0, 0L, 0, 50)).getOrNull() ?: return emptyList()
    return res.topics.map { t ->
        ForumTopicUi(
            topicId = t.info.forumTopicId,
            name = t.info.name,
            unreadCount = t.unreadCount,
            lastMessagePreview = t.lastMessage?.let { TdLibMappers.formatMessagePreview(it.content) }.orEmpty(),
            isClosed = t.info.isClosed,
            isPinned = t.isPinned
        )
    }
}

suspend fun TdLibClientManager.createForumTopic(chatId: Long, name: String): Result<ForumTopicUi> {
    return sendRequest(TdApi.CreateForumTopic(chatId, name.trim(), false, TdApi.ForumTopicIcon(0x6FB9F0, 0L)))
        .map { info ->
            ForumTopicUi(
                topicId = info.forumTopicId,
                name = info.name,
                unreadCount = 0,
                lastMessagePreview = "",
                isClosed = info.isClosed,
                isPinned = false
            )
        }
}

suspend fun TdLibClientManager.getForumTopicMessages(chatId: Long, forumTopicId: Int): List<MessageItemUi> {
    val res = sendRequest(TdApi.GetForumTopicHistory(chatId, forumTopicId, 0L, 0, 40)).getOrNull() ?: return emptyList()
    val chat = chatsMap[chatId]
    val sorted = res.messages.sortedBy { it.id }
    val mapById = sorted.associateBy { it.id }
    return sorted.map { mapMessageToUi(it, chat, mapById) }
}

suspend fun TdLibClientManager.getThreadComments(chatId: Long, postMessageId: Long): Pair<Long, List<MessageItemUi>>? {
    val info = sendRequest(TdApi.GetMessageThread(chatId, postMessageId)).getOrNull() ?: return null
    val hist = sendRequest(TdApi.GetMessageThreadHistory(chatId, postMessageId, 0L, 0, 40)).getOrNull()
    val combined = ((hist?.messages?.toList().orEmpty()) + info.messages.toList())
        .distinctBy { it.id }
        .sortedBy { it.id }
    val chat = chatsMap[info.chatId] ?: sendRequest(TdApi.GetChat(info.chatId)).getOrNull()?.also { chatsMap[it.id] = it }
    val mapById = combined.associateBy { it.id }
    return info.chatId to combined.map { mapMessageToUi(it, chat, mapById) }
}

// --- Secret Chats & Auto-Delete Timer ---
suspend fun TdLibClientManager.createSecretChat(userId: Long): Result<Long> {
    return sendRequest(TdApi.CreateNewSecretChat(userId)).map { chat ->
        chatsMap[chat.id] = chat
        chat.id
    }
}

suspend fun TdLibClientManager.setChatAutoDeleteTime(chatId: Long, seconds: Int): Result<Unit> =
    sendRequest(TdApi.SetChatMessageAutoDeleteTime(chatId, seconds.coerceAtLeast(0))).map { }

// --- Rich Text Formatting, Spoilers, Silent & Scheduled Send ---
private fun toTdEntities(entities: List<TextEntityUi>): Array<TdApi.TextEntity> {
    return entities.map { e ->
        val type: TdApi.TextEntityType = when (e.kind) {
            TextEntityKind.BOLD -> TdApi.TextEntityTypeBold()
            TextEntityKind.ITALIC -> TdApi.TextEntityTypeItalic()
            TextEntityKind.STRIKETHROUGH -> TdApi.TextEntityTypeStrikethrough()
            TextEntityKind.UNDERLINE -> TdApi.TextEntityTypeUnderline()
            TextEntityKind.CODE -> TdApi.TextEntityTypeCode()
            TextEntityKind.SPOILER -> TdApi.TextEntityTypeSpoiler()
            TextEntityKind.URL -> if (e.url.isNotBlank()) TdApi.TextEntityTypeTextUrl(e.url) else TdApi.TextEntityTypeUrl()
        }
        TdApi.TextEntity(e.offset, e.length, type)
    }.toTypedArray()
}

private fun buildSendOptions(
    disableNotification: Boolean = false,
    scheduleDate: Int? = null,
    sendWhenOnline: Boolean = false
): TdApi.MessageSendOptions {
    val sched: TdApi.MessageSchedulingState? = when {
        sendWhenOnline -> TdApi.MessageSchedulingStateSendWhenOnline()
        scheduleDate != null && scheduleDate > 0 -> TdApi.MessageSchedulingStateSendAtDate(scheduleDate)
        else -> null
    }
    return TdApi.MessageSendOptions().apply {
        this.disableNotification = disableNotification
        this.schedulingState = sched
    }
}

private fun buildTopic(forumTopicId: Int? = null, messageThreadId: Long? = null): TdApi.MessageTopic? = when {
    forumTopicId != null && forumTopicId > 0 -> TdApi.MessageTopicForum(forumTopicId)
    messageThreadId != null && messageThreadId > 0L -> TdApi.MessageTopicThread(messageThreadId)
    else -> null
}

suspend fun TdLibClientManager.sendFormattedTextMessage(
    chatId: Long,
    text: String,
    entities: List<TextEntityUi>,
    replyToMessageId: Long? = null,
    disableNotification: Boolean = false,
    scheduleDate: Int? = null,
    sendWhenOnline: Boolean = false,
    forumTopicId: Int? = null,
    messageThreadId: Long? = null
): Result<TdApi.Message> {
    val formatted = TdApi.FormattedText(text, toTdEntities(entities))
    val content = TdApi.InputMessageText(formatted, null, true)
    val reply = replyToMessageId?.let { TdApi.InputMessageReplyToMessage(it, null, 0) }
    val options = buildSendOptions(disableNotification, scheduleDate, sendWhenOnline)
    val topic = buildTopic(forumTopicId, messageThreadId)
    return sendRequest(TdApi.SendMessage(chatId, topic, reply, options, null, content))
}

suspend fun TdLibClientManager.sendPhotoMessageEx(
    chatId: Long,
    filePath: String,
    caption: String = "",
    entities: List<TextEntityUi> = emptyList(),
    hasSpoiler: Boolean = false,
    disableNotification: Boolean = false,
    scheduleDate: Int? = null,
    sendWhenOnline: Boolean = false,
    forumTopicId: Int? = null
): Result<TdApi.Message> {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(filePath, opts)
    val content = TdApi.InputMessagePhoto().apply {
        photo = TdApi.InputFileLocal(filePath)
        width = opts.outWidth.coerceAtLeast(0)
        height = opts.outHeight.coerceAtLeast(0)
        this.caption = TdApi.FormattedText(caption, toTdEntities(entities))
        this.hasSpoiler = hasSpoiler
    }
    return sendRequest(
        TdApi.SendMessage(
            chatId,
            buildTopic(forumTopicId),
            null,
            buildSendOptions(disableNotification, scheduleDate, sendWhenOnline),
            null,
            content
        )
    )
}

private fun createVideoThumbnail(videoPath: String): Triple<String?, Int, Int> {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(videoPath)
        val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 720
        val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1280
        val bmp = retriever.getFrameAtTime(0L)
        if (bmp != null) {
            val out = File(File(videoPath).parentFile, "thumb_${System.currentTimeMillis()}.jpg")
            FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            Triple(out.absolutePath, w, h)
        } else {
            Triple(null, w, h)
        }
    } catch (_: Throwable) {
        Triple(null, 720, 1280)
    } finally {
        runCatching { retriever.release() }
    }
}

suspend fun TdLibClientManager.sendVideoMessage(
    chatId: Long,
    filePath: String,
    caption: String = "",
    hasSpoiler: Boolean = false,
    durationSec: Int = 0,
    disableNotification: Boolean = false,
    scheduleDate: Int? = null,
    forumTopicId: Int? = null
): Result<TdApi.Message> {
    val (thumbPath, w, h) = createVideoThumbnail(filePath)
    val thumb = thumbPath?.let { TdApi.InputThumbnail(TdApi.InputFileLocal(it), w.coerceAtMost(320), h.coerceAtMost(320)) }
    val actualDuration = if (durationSec > 0) durationSec else run {
        val r = MediaMetadataRetriever()
        val ms = runCatching { r.setDataSource(filePath); r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L }.getOrDefault(0L)
        runCatching { r.release() }
        (ms / 1000L).toInt().coerceAtLeast(1)
    }
    val content = TdApi.InputMessageVideo().apply {
        video = TdApi.InputFileLocal(filePath)
        thumbnail = thumb
        duration = actualDuration
        width = w
        height = h
        supportsStreaming = true
        this.caption = TdApi.FormattedText(caption, emptyArray())
        this.hasSpoiler = hasSpoiler
    }
    return sendRequest(
        TdApi.SendMessage(
            chatId,
            buildTopic(forumTopicId),
            null,
            buildSendOptions(disableNotification, scheduleDate),
            null,
            content
        )
    )
}

suspend fun TdLibClientManager.sendVideoNoteMessage(
    chatId: Long,
    filePath: String,
    durationSec: Int,
    forumTopicId: Int? = null
): Result<TdApi.Message> {
    val (thumbPath, _, _) = createVideoThumbnail(filePath)
    val thumb = thumbPath?.let { TdApi.InputThumbnail(TdApi.InputFileLocal(it), 240, 240) }
    val content = TdApi.InputMessageVideoNote().apply {
        videoNote = TdApi.InputFileLocal(filePath)
        thumbnail = thumb
        duration = durationSec.coerceAtLeast(1)
        length = 480
    }
    return sendRequest(
        TdApi.SendMessage(chatId, buildTopic(forumTopicId), null, TdApi.MessageSendOptions(), null, content)
    )
}

suspend fun TdLibClientManager.sendAudioMessage(
    chatId: Long,
    filePath: String,
    title: String,
    performer: String,
    durationSec: Int,
    forumTopicId: Int? = null
): Result<TdApi.Message> {
    val content = TdApi.InputMessageAudio().apply {
        audio = TdApi.InputFileLocal(filePath)
        duration = durationSec.coerceAtLeast(0)
        this.title = title
        this.performer = performer
        caption = TdApi.FormattedText("", emptyArray())
    }
    return sendRequest(
        TdApi.SendMessage(chatId, buildTopic(forumTopicId), null, TdApi.MessageSendOptions(), null, content)
    )
}

suspend fun TdLibClientManager.sendLocationMessage(
    chatId: Long,
    latitude: Double,
    longitude: Double,
    accuracyMeters: Double = 10.0,
    forumTopicId: Int? = null
): Result<TdApi.Message> {
    val content = TdApi.InputMessageLocation(
        TdApi.Location(latitude, longitude, accuracyMeters),
        0,
        0,
        0
    )
    return sendRequest(
        TdApi.SendMessage(chatId, buildTopic(forumTopicId), null, TdApi.MessageSendOptions(), null, content)
    )
}

suspend fun TdLibClientManager.sendContactMessage(
    chatId: Long,
    phoneNumber: String,
    firstName: String,
    lastName: String,
    userId: Long,
    forumTopicId: Int? = null
): Result<TdApi.Message> {
    val content = TdApi.InputMessageContact(
        TdApi.Contact(phoneNumber, firstName, lastName, "", userId)
    )
    return sendRequest(
        TdApi.SendMessage(chatId, buildTopic(forumTopicId), null, TdApi.MessageSendOptions(), null, content)
    )
}

// --- GIFs (Saved Animations + @gif Inline Search) ---
suspend fun TdLibClientManager.getSavedGifs(): List<GifItemUi> {
    val res = sendRequest(TdApi.GetSavedAnimations()).getOrNull() ?: return emptyList()
    return res.animations.take(24).mapIndexed { idx, anim ->
        anim.thumbnail?.file?.let { updateAndDownloadFile(it) }
        updateAndDownloadFile(anim.animation)
        GifItemUi(
            queryId = 0L,
            resultId = "saved_$idx",
            fileId = anim.animation.id,
            localPath = resolveFilePath(anim.animation),
            thumbPath = resolveFilePath(anim.thumbnail?.file),
            width = anim.width,
            height = anim.height
        )
    }
}

suspend fun TdLibClientManager.searchInlineGifs(chatId: Long, query: String): List<GifItemUi> {
    val botChat = sendRequest(TdApi.SearchPublicChat("gif")).getOrNull() ?: return emptyList()
    val botUserId = (botChat.type as? TdApi.ChatTypePrivate)?.userId ?: return emptyList()
    val inline = sendRequest(
        TdApi.GetInlineQueryResults(botUserId, chatId, null, query.trim(), "")
    ).getOrNull() ?: return emptyList()

    return inline.results.mapNotNull { r ->
        when (r) {
            is TdApi.InlineQueryResultAnimation -> {
                r.animation.thumbnail?.file?.let { updateAndDownloadFile(it) }
                updateAndDownloadFile(r.animation.animation)
                GifItemUi(
                    queryId = inline.inlineQueryId,
                    resultId = r.id,
                    fileId = r.animation.animation.id,
                    localPath = resolveFilePath(r.animation.animation),
                    thumbPath = resolveFilePath(r.animation.thumbnail?.file),
                    width = r.animation.width,
                    height = r.animation.height
                )
            }
            else -> null
        }
    }
}

suspend fun TdLibClientManager.sendGifItem(chatId: Long, gif: GifItemUi): Result<TdApi.Message> {
    return if (gif.queryId != 0L) {
        sendRequest(
            TdApi.SendInlineQueryResultMessage(chatId, null, null, TdApi.MessageSendOptions(), gif.queryId, gif.resultId, false)
        )
    } else {
        val local = gif.localPath ?: return Result.failure(IllegalStateException("GIF downloading..."))
        val content = TdApi.InputMessageAnimation().apply {
            animation = TdApi.InputFileLocal(local)
            width = gif.width
            height = gif.height
            caption = TdApi.FormattedText("", emptyArray())
        }
        sendRequest(TdApi.SendMessage(chatId, null, null, TdApi.MessageSendOptions(), null, content))
    }
}

// --- Post Own Stories ---
suspend fun TdLibClientManager.postPhotoStory(filePath: String, caption: String): Result<TdApi.Story> {
    if (myUserId == 0L) myUserId = sendRequest(TdApi.GetMe()).getOrNull()?.id ?: 0L
    val myChatId = sendRequest(TdApi.CreatePrivateChat(myUserId, false)).getOrNull()?.id ?: myUserId
    val content = TdApi.InputStoryContentPhoto(TdApi.InputFileLocal(filePath), intArrayOf())
    return sendRequest(
        TdApi.PostStory(
            myChatId,
            content,
            null,
            TdApi.FormattedText(caption.trim(), emptyArray()),
            TdApi.StoryPrivacySettingsEveryone(longArrayOf()),
            intArrayOf(),
            86400,
            null,
            true,
            false
        )
    )
}

suspend fun TdLibClientManager.postVideoStory(filePath: String, durationSec: Double, caption: String): Result<TdApi.Story> {
    if (myUserId == 0L) myUserId = sendRequest(TdApi.GetMe()).getOrNull()?.id ?: 0L
    val myChatId = sendRequest(TdApi.CreatePrivateChat(myUserId, false)).getOrNull()?.id ?: myUserId
    val content = TdApi.InputStoryContentVideo(TdApi.InputFileLocal(filePath), intArrayOf(), durationSec, 0.0, false)
    return sendRequest(
        TdApi.PostStory(
            myChatId,
            content,
            null,
            TdApi.FormattedText(caption.trim(), emptyArray()),
            TdApi.StoryPrivacySettingsEveryone(longArrayOf()),
            intArrayOf(),
            86400,
            null,
            true,
            false
        )
    )
}

// --- Bot Inline Callbacks, Mini Apps & Message Translation ---
suspend fun TdLibClientManager.triggerInlineCallback(
    chatId: Long,
    messageId: Long,
    data: ByteArray
): Result<String> {
    return sendRequest(
        TdApi.GetCallbackQueryAnswer(chatId, messageId, TdApi.CallbackQueryPayloadData(data))
    ).map { ans -> ans.text.orEmpty() }
}

suspend fun TdLibClientManager.openMiniAppUrl(
    chatId: Long,
    botUserId: Long,
    url: String
): Result<String> {
    val uid = if (botUserId != 0L) botUserId else (chatsMap[chatId]?.type as? TdApi.ChatTypePrivate)?.userId ?: 0L
    val params = TdApi.WebAppOpenParameters(null, "flux", TdApi.WebAppOpenModeFullSize())
    return sendRequest(
        TdApi.OpenWebApp(chatId, uid, url, null, null, params)
    ).map { it.url }
}

suspend fun TdLibClientManager.translateMessageText(
    chatId: Long,
    messageId: Long,
    targetLanguageCode: String = Locale.getDefault().language.ifBlank { "ru" }
): Result<String> {
    return sendRequest(TdApi.TranslateMessageText(chatId, messageId, targetLanguageCode)).map { formatted ->
        val text = formatted.text
        translatedMessagesMap[messageId] = text
        emitMessagesForChat(chatId)
        text
    }
}

// --- WebRTC Call Engine Controls ---
fun TdLibClientManager.setCallMicMuted(muted: Boolean) = callEngine.setLocalAudioEnabled(!muted)
fun TdLibClientManager.switchCallCamera() = callEngine.switchCamera()
fun TdLibClientManager.toggleCallVideo(enabled: Boolean) = callEngine.setLocalVideoEnabled(enabled)
fun TdLibClientManager.attachCallVideoSinks(local: VideoSink?, remote: VideoSink?) =
    callEngine.attachVideoSinks(local, remote)
fun TdLibClientManager.getCallEglContext(): EglBase.Context? = callEngine.eglContext
