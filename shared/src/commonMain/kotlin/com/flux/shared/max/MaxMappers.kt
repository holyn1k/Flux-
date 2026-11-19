package com.flux.shared.max

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

object MaxMappers {
    fun normalizeTimestampSec(raw: Long): Long =
        if (raw > 10_000_000_000L) raw / 1000L else raw

    fun formatPhoneDisplay(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank()) return ""
        return if (clean.startsWith("+")) clean else "+$clean"
    }

    fun parseUser(obj: JsonObject, existing: MaxUser? = null): MaxUser? {
        val id = obj.longOrNull("id") ?: existing?.id ?: return null
        var firstName = obj.str("firstName").orEmpty()
        var lastName = obj.str("lastName").orEmpty()

        val namesArr = obj.arr("names")
        if (namesArr != null) {
            for (el in namesArr) {
                val nObj = el.asObjOrNull() ?: continue
                val f = nObj.str("firstName").orEmpty()
                val l = nObj.str("lastName").orEmpty()
                val full = nObj.str("name").orEmpty()
                if (f.isNotBlank() || l.isNotBlank()) {
                    firstName = f
                    lastName = l
                    break
                } else if (full.isNotBlank() && firstName.isBlank()) {
                    val split = full.trim().split(" ", limit = 2)
                    firstName = split[0]
                    lastName = split.getOrElse(1) { "" }
                }
            }
        }
        if (firstName.isBlank()) {
            val rawName = obj.str("name").orEmpty()
            if (rawName.isNotBlank()) {
                val split = rawName.trim().split(" ", limit = 2)
                firstName = split[0]
                if (lastName.isBlank()) lastName = split.getOrElse(1) { "" }
            }
        }

        val options = obj.arr("options")?.mapNotNull {
            runCatching { it.jsonPrimitive.contentOrNull }.getOrNull()?.uppercase()
        }?.toSet() ?: emptySet()

        val presence = obj.obj("presence")
        val seenRaw = presence?.longOrNull("seen") ?: obj.longOrNull("lastSeen") ?: 0L
        val lastSeenSec = normalizeTimestampSec(seenRaw)
        val statusStr = presence?.str("status")?.uppercase()
        val nowSec = platformEpochMillis() / 1000L
        val isOnline = statusStr == "ONLINE" ||
            (lastSeenSec > 0L && (nowSec - lastSeenSec) in -30L..90L)

        val phoneRaw = obj.str("phone") ?: obj.longOrNull("phone")?.toString()
        val phoneFormatted = formatPhoneDisplay(phoneRaw).ifBlank { existing?.phone.orEmpty() }

        val avatar = obj.str("baseUrl")
            ?: obj.str("baseRawUrl")
            ?: obj.str("photoUrl")
            ?: obj.str("avatarUrl")
            ?: existing?.avatarUrl

        return MaxUser(
            id = id,
            firstName = firstName.ifBlank { existing?.firstName.orEmpty() },
            lastName = lastName.ifBlank { existing?.lastName.orEmpty() },
            username = obj.str("link")?.removePrefix("https://max.ru/")?.removePrefix("@")
                ?: obj.str("username")
                ?: existing?.username.orEmpty(),
            phone = phoneFormatted,
            bio = obj.str("description") ?: obj.str("bio") ?: existing?.bio.orEmpty(),
            avatarUrl = avatar,
            isOnline = isOnline,
            lastSeenSeconds = if (lastSeenSec > 0L) lastSeenSec else existing?.lastSeenSeconds ?: 0L,
            isBot = "BOT" in options || (obj.boolOrNull("bot") ?: existing?.isBot ?: false),
            isContact = "CONTACT" in options || (obj.boolOrNull("contact") ?: existing?.isContact ?: false),
            isBlocked = "BLOCKED" in options || (obj.boolOrNull("blocked") ?: existing?.isBlocked ?: false),
            isVerified = "OFFICIAL" in options ||
                "VERIFIED" in options ||
                "TRUSTED" in options ||
                (obj.boolOrNull("official") ?: obj.boolOrNull("verified") ?: obj.boolOrNull("isVerified") ?: existing?.isVerified ?: false)
        )
    }

    fun parseChat(
        obj: JsonObject,
        myUserId: Long,
        usersById: Map<Long, MaxUser>
    ): MaxChat? {
        val id = obj.longOrNull("id") ?: return null
        val typeStr = obj.str("type")?.uppercase().orEmpty()
        val participantsObj = obj.obj("participants")
        val participantIds = participantsObj?.keys?.mapNotNull { it.toLongOrNull() }.orEmpty()
        val peerId = if (typeStr == "DIALOG" || (typeStr.isBlank() && participantIds.size <= 2)) {
            participantIds.firstOrNull { it != myUserId }
                ?: obj.longOrNull("owner")
                ?: obj.longOrNull("peerId")
        } else {
            null
        }
        val peerUser = peerId?.let { usersById[it] }

        val kind = when {
            id == 0L || typeStr == "SAVED" || (peerId != null && peerId == myUserId) -> MaxChatKind.SAVED
            typeStr == "CHANNEL" -> MaxChatKind.CHANNEL
            typeStr == "CHAT" || typeStr == "GROUP" -> MaxChatKind.GROUP
            peerUser?.isBot == true -> MaxChatKind.BOT
            else -> MaxChatKind.DIALOG
        }

        val lastMsgObj = obj.obj("lastMessage")
        val parsedLastMsg = lastMsgObj?.let { parseMessage(it, id, myUserId, usersById) }

        val rawTitle = obj.str("title").orEmpty()
        val title = when {
            kind == MaxChatKind.SAVED -> "Избранное"
            rawTitle.isNotBlank() -> rawTitle
            peerUser != null -> peerUser.fullName
            else -> "Чат #$id"
        }

        val lastTs = parsedLastMsg?.timestampSec
            ?: normalizeTimestampSec(obj.longOrNull("lastEventTime") ?: obj.longOrNull("modified") ?: 0L)

        val preview = when {
            parsedLastMsg != null -> formatMessagePreview(parsedLastMsg)
            else -> obj.str("lastMessageText").orEmpty()
        }

        val avatar = obj.str("baseIconUrl")
            ?: obj.str("iconUrl")
            ?: obj.str("avatarUrl")
            ?: peerUser?.avatarUrl

        val notifObj = obj.obj("notifications")
        val dontDisturbUntil = notifObj?.longOrNull("dontDisturbUntil") ?: 0L
        val isMuted = (obj.boolOrNull("muted") ?: obj.boolOrNull("mute") ?: false) ||
            dontDisturbUntil > platformEpochMillis() || dontDisturbUntil < 0L

        val isPinned = (obj.boolOrNull("pinned") ?: obj.boolOrNull("isPinned") ?: false) ||
            (obj.longOrNull("pinnedTime") ?: 0L) > 0L

        val statusStr = obj.str("status")?.uppercase().orEmpty()
        val isArchived = statusStr == "ARCHIVED" || (obj.boolOrNull("archived") ?: false)

        val unread = obj.intOrNull("newMessages") ?: obj.intOrNull("unreadCount") ?: 0

        val memberCount = obj.intOrNull("participantsCount")
            ?: obj.intOrNull("membersCount")
            ?: participantIds.size

        val folderIds = obj.arr("folderIds")?.mapNotNull {
            runCatching { it.jsonPrimitive.contentOrNull }.getOrNull()
        }?.toSet() ?: emptySet()

        val chatOptions = obj.arr("options")?.mapNotNull {
            runCatching { it.jsonPrimitive.contentOrNull }.getOrNull()?.uppercase()
        }?.toSet() ?: emptySet()
        val isVerified = "OFFICIAL" in chatOptions ||
            "VERIFIED" in chatOptions ||
            "TRUSTED" in chatOptions ||
            (obj.boolOrNull("official") ?: obj.boolOrNull("verified") ?: obj.boolOrNull("isVerified") ?: (peerUser?.isVerified == true))

        return MaxChat(
            id = id,
            title = title,
            kind = kind,
            avatarUrl = avatar,
            lastMessagePreview = preview,
            lastMessageTimestampSec = lastTs,
            unreadCount = unread.coerceAtLeast(0),
            isPinned = isPinned,
            isMuted = isMuted,
            isArchived = isArchived,
            isLastOutgoing = parsedLastMsg?.isOutgoing == true,
            isLastRead = parsedLastMsg?.isRead ?: false,
            peerUserId = peerId,
            isOnline = peerUser?.isOnline == true,
            isVerified = isVerified,
            memberCount = memberCount,
            description = obj.str("description").orEmpty(),
            inviteLink = obj.str("link").orEmpty(),
            folderIds = folderIds,
            orderScore = lastTs
        )
    }

    fun formatMessagePreview(msg: MaxMessage): String {
        if (msg.text.isNotBlank()) return msg.text
        val first = msg.attachments.firstOrNull() ?: return ""
        return when (first) {
            is MaxAttachment.Photo -> "Фото"
            is MaxAttachment.Video -> if (first.isVideoNote) "Видеосообщение" else "Видео"
            is MaxAttachment.Audio -> if (first.isVoice) "Голосовое сообщение" else "Аудио"
            is MaxAttachment.File -> "Файл: ${first.fileName}"
            is MaxAttachment.Sticker -> "Стикер ${first.emoji}".trim()
            is MaxAttachment.Location -> "Геопозиция"
            is MaxAttachment.Contact -> "Контакт: ${first.name}"
            is MaxAttachment.Call -> "Звонок"
        }
    }

    fun parseMessage(
        obj: JsonObject,
        fallbackChatId: Long,
        myUserId: Long,
        usersById: Map<Long, MaxUser>
    ): MaxMessage? {
        val msgId = obj.longOrNull("id") ?: return null
        val chatId = obj.longOrNull("chatId") ?: fallbackChatId
        val senderId = obj.longOrNull("sender") ?: obj.longOrNull("fromId") ?: 0L
        val senderUser = usersById[senderId]
        val senderName = obj.str("senderName")
            ?: senderUser?.fullName
            ?: if (senderId == myUserId && myUserId != 0L) "Вы" else "Пользователь"

        val timeSec = normalizeTimestampSec(obj.longOrNull("time") ?: obj.longOrNull("createdAt") ?: 0L)
        val text = obj.str("text").orEmpty()
        val status = obj.str("status")?.uppercase().orEmpty()
        val isEdited = status == "EDITED" || (obj.longOrNull("updateTime") ?: 0L) > 0L

        val entities = parseEntities(obj.arr("elements"))
        val (attachments, inlineButtons) = parseAttachmentsAndButtons(obj.arr("attaches"))

        var replyPreview: MaxReplyPreview? = null
        var forwardedFrom: String? = null
        val linkObj = obj.obj("link")
        if (linkObj != null) {
            val linkType = linkObj.str("type")?.uppercase().orEmpty()
            val linkedMsg = linkObj.obj("message")
            val linkedSenderId = linkObj.longOrNull("sender") ?: linkedMsg?.longOrNull("sender") ?: 0L
            val linkedSenderName = usersById[linkedSenderId]?.fullName ?: "Пользователь"
            if (linkType == "FORWARD") {
                forwardedFrom = linkedSenderName
            } else if (linkType == "REPLY") {
                val linkedId = linkedMsg?.longOrNull("id") ?: linkObj.longOrNull("messageId") ?: 0L
                val snippet = linkedMsg?.str("text")?.ifBlank { "Медиа" } ?: "Сообщение"
                replyPreview = MaxReplyPreview(
                    messageId = linkedId,
                    senderName = linkedSenderName,
                    snippet = snippet
                )
            }
        }

        val reactions = parseReactions(obj.obj("reactionInfo") ?: obj.obj("reactions"))
        val views = obj.obj("stats")?.intOrNull("views") ?: obj.intOrNull("views") ?: 0

        return MaxMessage(
            id = msgId,
            chatId = chatId,
            senderId = senderId,
            senderName = senderName,
            senderAvatarUrl = senderUser?.avatarUrl,
            isOutgoing = senderId == myUserId && myUserId != 0L,
            text = text,
            timestampSec = timeSec,
            isEdited = isEdited,
            isRead = obj.boolOrNull("read") ?: false,
            isPinned = obj.boolOrNull("pinned") ?: false,
            views = views,
            forwardedFrom = forwardedFrom,
            replyTo = replyPreview,
            attachments = attachments,
            reactions = reactions,
            entities = entities,
            inlineButtons = inlineButtons
        )
    }

    private fun parseEntities(arr: JsonArray?): List<MaxTextEntity> {
        if (arr == null) return emptyList()
        return arr.mapNotNull { el ->
            val obj = el.asObjOrNull() ?: return@mapNotNull null
            val offset = obj.intOrNull("from") ?: obj.intOrNull("offset") ?: return@mapNotNull null
            val length = obj.intOrNull("length") ?: return@mapNotNull null
            val typeStr = obj.str("type")?.uppercase().orEmpty()
            val kind = when (typeStr) {
                "STRONG", "BOLD" -> MaxTextEntityKind.BOLD
                "EMPHASIS", "ITALIC" -> MaxTextEntityKind.ITALIC
                "UNDERLINE" -> MaxTextEntityKind.UNDERLINE
                "STRIKETHROUGH" -> MaxTextEntityKind.STRIKETHROUGH
                "CODE", "MONOSPACE" -> MaxTextEntityKind.CODE
                "SPOILER" -> MaxTextEntityKind.SPOILER
                "LINK", "URL" -> MaxTextEntityKind.URL
                else -> return@mapNotNull null
            }
            val url = obj.obj("attributes")?.str("url") ?: obj.str("url").orEmpty()
            MaxTextEntity(offset = offset, length = length, kind = kind, url = url)
        }
    }

    private fun parseAttachmentsAndButtons(
        arr: JsonArray?
    ): Pair<List<MaxAttachment>, List<List<MaxInlineButton>>> {
        if (arr == null) return emptyList<MaxAttachment>() to emptyList()
        val attaches = mutableListOf<MaxAttachment>()
        val buttonRows = mutableListOf<List<MaxInlineButton>>()

        for (el in arr) {
            val obj = el.asObjOrNull() ?: continue
            val type = (obj.str("_type") ?: obj.str("type"))?.uppercase().orEmpty()
            when (type) {
                "PHOTO" -> {
                    attaches.add(
                        MaxAttachment.Photo(
                            url = obj.str("baseUrl") ?: obj.str("url"),
                            photoToken = obj.str("photoToken").orEmpty(),
                            width = obj.intOrNull("width") ?: 0,
                            height = obj.intOrNull("height") ?: 0,
                            hasSpoiler = obj.boolOrNull("spoiler") ?: false
                        )
                    )
                }
                "VIDEO" -> {
                    val vType = obj.str("videoType")?.uppercase().orEmpty()
                    attaches.add(
                        MaxAttachment.Video(
                            videoId = obj.longOrNull("videoId") ?: obj.longOrNull("id") ?: 0L,
                            url = obj.str("url") ?: obj.str("baseUrl"),
                            thumbUrl = obj.str("thumbnail"),
                            durationSec = ((obj.longOrNull("duration") ?: 0L).let {
                                if (it > 10_000L) it / 1000L else it
                            }).toInt(),
                            width = obj.intOrNull("width") ?: 0,
                            height = obj.intOrNull("height") ?: 0,
                            isVideoNote = vType == "VIDEO_NOTE" || (obj.boolOrNull("isCircle") ?: false),
                            hasSpoiler = obj.boolOrNull("spoiler") ?: false
                        )
                    )
                }
                "AUDIO" -> {
                    attaches.add(
                        MaxAttachment.Audio(
                            audioId = obj.longOrNull("audioId") ?: obj.longOrNull("id") ?: 0L,
                            url = obj.str("url"),
                            durationSec = ((obj.longOrNull("duration") ?: 0L).let {
                                if (it > 10_000L) it / 1000L else it
                            }).toInt(),
                            isVoice = (obj.str("audioType")?.uppercase() != "MUSIC"),
                            title = obj.str("title").orEmpty(),
                            performer = obj.str("artist").orEmpty()
                        )
                    )
                }
                "FILE" -> {
                    attaches.add(
                        MaxAttachment.File(
                            fileId = obj.longOrNull("fileId") ?: obj.longOrNull("id") ?: 0L,
                            url = obj.str("url"),
                            fileName = obj.str("name") ?: "file",
                            sizeBytes = obj.longOrNull("size") ?: 0L
                        )
                    )
                }
                "STICKER" -> {
                    attaches.add(
                        MaxAttachment.Sticker(
                            stickerId = obj.longOrNull("stickerId") ?: obj.longOrNull("id") ?: 0L,
                            url = obj.str("url") ?: obj.str("lottieUrl"),
                            emoji = obj.str("emoji").orEmpty()
                        )
                    )
                }
                "LOCATION" -> {
                    val lat = obj.doubleOrNull("latitude") ?: obj.doubleOrNull("lat") ?: 0.0
                    val lon = obj.doubleOrNull("longitude") ?: obj.doubleOrNull("lng") ?: 0.0
                    attaches.add(MaxAttachment.Location(lat, lon))
                }
                "CONTACT" -> {
                    attaches.add(
                        MaxAttachment.Contact(
                            name = obj.str("name") ?: "Контакт",
                            phone = obj.str("phone").orEmpty(),
                            userId = obj.longOrNull("contactId") ?: 0L
                        )
                    )
                }
                "CALL" -> {
                    attaches.add(
                        MaxAttachment.Call(
                            callId = obj.str("callId").orEmpty(),
                            isVideo = obj.str("callType")?.uppercase() == "VIDEO",
                            durationSec = obj.intOrNull("duration") ?: 0
                        )
                    )
                }
                "INLINE_KEYBOARD" -> {
                    val keyboard = obj.obj("keyboard")?.arr("buttons") ?: obj.arr("buttons")
                    if (keyboard != null) {
                        for (rowEl in keyboard) {
                            val rowArr = rowEl as? JsonArray ?: continue
                            val row = rowArr.mapNotNull { btnEl ->
                                val bObj = btnEl.asObjOrNull() ?: return@mapNotNull null
                                val text = bObj.str("text") ?: return@mapNotNull null
                                val rawType = bObj.str("type")?.uppercase() ?: "CALLBACK"
                                val resolvedUrl = bObj.str("url")
                                    ?: bObj.str("webAppUrl")
                                    ?: bObj.str("appUrl")
                                    ?: bObj.obj("webApp")?.str("url")
                                    ?: ""
                                val normalizedType = when {
                                    rawType in setOf("WEB_APP", "WEBAPP", "OPEN_APP", "MINI_APP", "APP") -> "WEB_APP"
                                    rawType in setOf("URL", "LINK") -> "URL"
                                    bObj.str("webAppUrl") != null || bObj.obj("webApp") != null -> "WEB_APP"
                                    resolvedUrl.isNotBlank() && bObj.str("payload").isNullOrBlank() -> "URL"
                                    else -> rawType
                                }
                                MaxInlineButton(
                                    text = text,
                                    type = normalizedType,
                                    payload = bObj.str("payload").orEmpty(),
                                    url = resolvedUrl
                                )
                            }
                            if (row.isNotEmpty()) buttonRows.add(row)
                        }
                    }
                }
            }
        }
        return attaches to buttonRows
    }

    private fun parseReactions(obj: JsonObject?): List<MaxReaction> {
        if (obj == null) return emptyList()
        val chosenId = obj.obj("yourReaction")?.str("id") ?: obj.str("yourReaction")
        val counters = obj.arr("counters") ?: return emptyList()
        return counters.mapNotNull { el ->
            val cObj = el.asObjOrNull() ?: return@mapNotNull null
            val emoji = cObj.obj("reaction")?.str("id")
                ?: cObj.str("reaction")
                ?: return@mapNotNull null
            val count = cObj.intOrNull("count") ?: 0
            if (count <= 0) return@mapNotNull null
            MaxReaction(
                emoji = emoji,
                count = count,
                isChosen = emoji == chosenId
            )
        }
    }

    fun parseFolder(obj: JsonObject): MaxFolder? {
        val id = obj.str("id") ?: return null
        val title = obj.str("title") ?: return null
        return MaxFolder(
            id = id,
            title = title,
            includeGroups = obj.boolOrNull("includeGroups") ?: true,
            includeChannels = obj.boolOrNull("includeChannels") ?: true,
            includeContacts = obj.boolOrNull("includeContacts") ?: true,
            includeBots = obj.boolOrNull("includeBots") ?: true
        )
    }

    fun parseStory(obj: JsonObject, usersById: Map<Long, MaxUser>): MaxStory? {
        val id = obj.longOrNull("id") ?: return null
        val authorId = obj.longOrNull("authorId") ?: obj.longOrNull("ownerId") ?: 0L
        val author = usersById[authorId]
        return MaxStory(
            id = id,
            chatId = obj.longOrNull("chatId") ?: authorId,
            authorName = obj.str("authorName") ?: author?.fullName ?: "История",
            authorAvatarUrl = author?.avatarUrl,
            mediaUrl = obj.str("url") ?: obj.str("mediaUrl"),
            isVideo = obj.boolOrNull("isVideo") ?: false,
            caption = obj.str("caption").orEmpty(),
            createdAtSec = normalizeTimestampSec(obj.longOrNull("createdAt") ?: 0L),
            isViewed = obj.boolOrNull("viewed") ?: false
        )
    }

    fun parseSession(obj: JsonObject): MaxSession? {
        val id = obj.longOrNull("id")
            ?: obj.longOrNull("sessionId")
            ?: obj.longOrNull("tokenId")
            ?: obj.str("id")?.hashCode()?.toLong()
            ?: return null
        val clientName = obj.str("client")
            ?: obj.str("deviceName")
            ?: obj.str("name")
            ?: obj.str("deviceModel")
            ?: "MAX App / Web"
        val osInfo = obj.str("info")
            ?: obj.str("osVersion")
            ?: obj.str("os")
            ?: obj.str("appVersion").orEmpty()
        val loc = obj.str("location")
            ?: obj.str("country")
            ?: obj.str("city").orEmpty()
        val ip = obj.str("ip") ?: obj.str("ipAddress").orEmpty()
        val activeTs = obj.longOrNull("time")
            ?: obj.longOrNull("lastActivityTime")
            ?: obj.longOrNull("lastActive")
            ?: 0L
        return MaxSession(
            id = id,
            clientName = clientName,
            info = osInfo,
            location = loc,
            ip = ip,
            lastActiveSec = normalizeTimestampSec(activeTs),
            isCurrent = obj.boolOrNull("current") ?: obj.boolOrNull("isCurrent") ?: false
        )
    }
}
