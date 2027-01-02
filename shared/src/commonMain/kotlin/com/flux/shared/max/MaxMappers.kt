package com.flux.shared.max

import com.flux.shared.gif.FluxGifProtocol
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

object MaxMappers {
    val knownVideoNoteIds: MutableSet<Long> = mutableSetOf()

    fun normalizeTimestampSec(raw: Long): Long =
        if (raw > 10_000_000_000L) raw / 1000L else raw

    fun normalizeDurationSec(raw: Long?): Int {
        if (raw == null || raw <= 0L) return 0
        // MAX protocol sends video/audio/call attachment durations in milliseconds (>= 1000ms for >= 1s).
        // Values in 600..999 are sub-second ms clips -> round to 1s; values 1..599 stay seconds if an older field uses seconds.
        return when {
            raw >= 1000L -> ((raw + 500L) / 1000L).toInt().coerceAtLeast(1)
            raw >= 600L -> 1
            else -> raw.toInt()
        }
    }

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

        val phoneRaw = obj.str("phone")?.takeIf { it.isNotBlank() }
            ?: obj.longOrNull("phone")?.takeIf { it > 0L }?.toString()
            ?: obj.str("phoneNumber")?.takeIf { it.isNotBlank() }
            ?: obj.longOrNull("phoneNumber")?.takeIf { it > 0L }?.toString()
            ?: obj.obj("contact")?.str("phone")?.takeIf { it.isNotBlank() }
            ?: obj.obj("contact")?.longOrNull("phone")?.takeIf { it > 0L }?.toString()
        val phoneFormatted = formatPhoneDisplay(phoneRaw).ifBlank { existing?.phone.orEmpty() }

        val rawPhotoCandidates = buildList {
            obj.str("baseUrl")?.takeIf { it.isNotBlank() }?.let { add(it) }
            obj.str("baseRawUrl")?.takeIf { it.isNotBlank() }?.let { add(it) }
            obj.str("photoUrl")?.takeIf { it.isNotBlank() }?.let { add(it) }
            obj.str("avatarUrl")?.takeIf { it.isNotBlank() }?.let { add(it) }
            listOfNotNull(
                obj.arr("photos"),
                obj.arr("avatars"),
                obj.arr("profilePhotos"),
                obj.arr("photoUrls")
            ).forEach { arr ->
                arr.forEach { el ->
                    val prim = runCatching { el.jsonPrimitive.contentOrNull }.getOrNull()
                    if (!prim.isNullOrBlank() && prim.startsWith("http", ignoreCase = true)) {
                        add(prim)
                    } else {
                        el.asObjOrNull()?.let { pObj ->
                            val u = pObj.str("baseUrl")
                                ?: pObj.str("baseRawUrl")
                                ?: pObj.str("url")
                                ?: pObj.str("photoUrl")
                                ?: pObj.str("originalUrl")
                                ?: pObj.str("src")
                            if (!u.isNullOrBlank()) add(u)
                        }
                    }
                }
            }
            existing?.avatarUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
            existing?.photoUrls?.forEach { u -> if (u.isNotBlank()) add(u) }
        }

        val dedupPhotos = mutableListOf<String>()
        val seenKeys = HashSet<String>()
        for (url in rawPhotoCandidates) {
            val clean = url.trim()
            if (clean.isEmpty()) continue
            val key = clean.substringBefore("&w=").substringBefore("&h=").substringBefore("&size=")
            if (seenKeys.add(key)) {
                dedupPhotos.add(clean)
            }
        }

        val avatar = dedupPhotos.firstOrNull() ?: existing?.avatarUrl

        val webAppUrl = sanitizeGenuineWebAppUrl(
            obj.str("webApp")
                ?: obj.str("webAppUrl")
                ?: obj.str("appUrl")
                ?: obj.obj("webApp")?.str("url")
                ?: obj.obj("botInfo")?.str("webApp")
                ?: obj.obj("botInfo")?.str("webAppUrl")
                ?: obj.obj("menuButton")?.obj("webApp")?.str("url")
                ?: obj.obj("menuButton")?.str("url")
                ?: existing?.webAppUrl
        )

        val isBot = "BOT" in options ||
            (obj.boolOrNull("bot") ?: existing?.isBot ?: false) ||
            !webAppUrl.isNullOrBlank()

        fun cleanHandle(raw: String?): String {
            val s = raw?.trim().orEmpty()
            if (s.isBlank()) return ""
            val cleaned = s
                .removePrefix("https://max.ru/")
                .removePrefix("http://max.ru/")
                .removePrefix("https://www.max.ru/")
                .removePrefix("max.ru/")
                .substringBefore("?")
                .substringBefore("#")
                .trim('/')
                .removePrefix("@")
                .trim()
            return if (cleaned.isNotBlank() && !cleaned.startsWith("join/", ignoreCase = true) && !cleaned.contains('/')) {
                cleaned
            } else {
                ""
            }
        }

        val resolvedUsername = listOf(
            cleanHandle(obj.str("link")),
            cleanHandle(obj.str("username")),
            cleanHandle(obj.str("nick")),
            cleanHandle(obj.obj("botInfo")?.str("username")),
            cleanHandle(obj.obj("botInfo")?.str("link")),
            cleanHandle(existing?.username)
        ).firstOrNull { it.isNotBlank() }.orEmpty()

        fun normalizeProfileLink(raw: String?): String {
            val s = raw?.trim().orEmpty()
            if (s.isBlank()) return ""
            return when {
                s.startsWith("https://", ignoreCase = true) -> s
                s.startsWith("http://", ignoreCase = true) -> "https://" + s.substring(7)
                s.startsWith("max.ru/", ignoreCase = true) -> "https://$s"
                s.startsWith("/u/", ignoreCase = true) -> "https://max.ru$s"
                s.startsWith("u/", ignoreCase = true) -> "https://max.ru/$s"
                !s.contains(' ') && !s.contains('/') -> "https://max.ru/${s.removePrefix("@")}"
                else -> ""
            }
        }
        val resolvedProfileLink = listOf(
            normalizeProfileLink(obj.str("link")),
            normalizeProfileLink(obj.obj("contact")?.str("link")),
            normalizeProfileLink(obj.obj("botInfo")?.str("link")),
            normalizeProfileLink(existing?.profileLink),
            if (resolvedUsername.isNotBlank()) "https://max.ru/$resolvedUsername" else ""
        ).firstOrNull { it.isNotBlank() }.orEmpty()

        return MaxUser(
            id = id,
            firstName = firstName.ifBlank { existing?.firstName.orEmpty() },
            lastName = lastName.ifBlank { existing?.lastName.orEmpty() },
            username = resolvedUsername,
            phone = phoneFormatted,
            bio = obj.str("description")?.takeIf { it.isNotBlank() }
                ?: obj.str("bio")?.takeIf { it.isNotBlank() }
                ?: obj.obj("botInfo")?.str("description")?.takeIf { it.isNotBlank() }
                ?: existing?.bio.orEmpty(),
            avatarUrl = avatar,
            photoUrls = dedupPhotos,
            isOnline = if (isBot) false else isOnline,
            lastSeenSeconds = if (isBot) 0L else if (lastSeenSec > 0L) lastSeenSec else existing?.lastSeenSeconds ?: 0L,
            isBot = isBot,
            isContact = "CONTACT" in options || (obj.boolOrNull("contact") ?: existing?.isContact ?: false),
            isBlocked = "BLOCKED" in options || (obj.boolOrNull("blocked") ?: existing?.isBlocked ?: false),
            isVerified = "OFFICIAL" in options ||
                "VERIFIED" in options ||
                "TRUSTED" in options ||
                (obj.boolOrNull("official") ?: obj.boolOrNull("verified") ?: obj.boolOrNull("isVerified") ?: existing?.isVerified ?: false),
            webAppUrl = webAppUrl,
            profileLink = resolvedProfileLink
        )
    }

    private fun sanitizeGenuineWebAppUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase()
        val normalized = when {
            lower.startsWith("https://") -> trimmed
            lower.startsWith("http://") -> "https://" + trimmed.substring(7)
            else -> return null
        }
        val normLower = normalized.lowercase()
        if (normLower.contains("webappdata=")) return normalized
        val host = normLower.removePrefix("https://").substringBefore("/").substringBefore("?").substringBefore("#")
        if (host == "max.ru" || host == "www.max.ru" || host == "web.max.ru") return null
        return normalized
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
        val isDialogLike = typeStr == "DIALOG" || (typeStr.isBlank() && participantIds.size <= 2)
        val peerId = if (isDialogLike) {
            when {
                myUserId > 0L -> participantIds.firstOrNull { it != myUserId }
                    ?: obj.longOrNull("peerId")?.takeIf { it != myUserId }
                    ?: obj.longOrNull("owner")?.takeIf { it != myUserId }
                // When myUserId is not known yet, NEVER pick participantIds.first() on a 2-user dialog
                // because MAX frequently lists the logged-in user first, which would paint bots/dialogs
                // with the user's own name & avatar. Leave peerId = null until identity is resolved.
                participantIds.size >= 2 -> null
                else -> obj.longOrNull("peerId")
            }
        } else {
            null
        }
        val peerUser = peerId?.takeIf { myUserId == 0L || it != myUserId }?.let { usersById[it] }

        val kind = when {
            id == 0L || typeStr == "SAVED" || (myUserId > 0L && peerId != null && peerId == myUserId) -> MaxChatKind.SAVED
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

        val rawEventTime = obj.longOrNull("lastEventTime") ?: obj.longOrNull("modified") ?: 0L
        val lastTs = parsedLastMsg?.timestampSec
            ?: normalizeTimestampSec(rawEventTime)
        val rawLastMsgMs = parsedLastMsg?.timestampMs
            ?: lastMsgObj?.longOrNull("time")?.let { if (it in 1L..9_999_999_999L) it * 1000L else it }
            ?: (if (rawEventTime in 1L..9_999_999_999L) rawEventTime * 1000L else rawEventTime)
        val lastMsgId = parsedLastMsg?.id
            ?: lastMsgObj?.longOrNull("id")
            ?: obj.longOrNull("lastMessageId")
            ?: 0L

        val preview = when {
            parsedLastMsg != null -> formatMessagePreview(parsedLastMsg)
            else -> obj.str("lastMessageText").orEmpty()
        }

        val avatar = obj.str("baseIconUrl")
            ?: obj.str("iconUrl")
            ?: obj.str("avatarUrl")
            ?: if (kind == MaxChatKind.DIALOG || kind == MaxChatKind.BOT) peerUser?.avatarUrl else null

        val chatOptions = obj.arr("options")?.mapNotNull {
            runCatching { it.jsonPrimitive.contentOrNull }.getOrNull()?.uppercase()
        }?.toSet() ?: emptySet()

        val notifObj = obj.obj("notifications") ?: obj.obj("chatNotifications")
        val rawDontDisturb = notifObj?.longOrNull("dontDisturbUntil")
            ?: notifObj?.longOrNull("muteUntil")
            ?: obj.longOrNull("dontDisturbUntil")
            ?: obj.longOrNull("muteUntil")
            ?: 0L
        val dontDisturbMs = when {
            rawDontDisturb < 0L -> -1L
            rawDontDisturb in 1L..9_999_999_999L -> rawDontDisturb * 1000L
            else -> rawDontDisturb
        }
        val isMuted = (obj.boolOrNull("muted")
            ?: obj.boolOrNull("mute")
            ?: obj.boolOrNull("isMuted")
            ?: notifObj?.boolOrNull("muted")
            ?: notifObj?.boolOrNull("mute")
            ?: false) ||
            "MUTED" in chatOptions ||
            "MUTE" in chatOptions ||
            dontDisturbMs < 0L ||
            dontDisturbMs > platformEpochMillis()

        val isPinned = (obj.boolOrNull("pinned")
            ?: obj.boolOrNull("isPinned")
            ?: obj.boolOrNull("favorite")
            ?: obj.boolOrNull("isFavorite")
            ?: false) ||
            (obj.longOrNull("pinnedTime") ?: 0L) > 0L ||
            (obj.longOrNull("favoriteIndex") ?: 0L) > 0L ||
            "PINNED" in chatOptions ||
            "FAVORITE" in chatOptions

        val statusStr = obj.str("status")?.uppercase().orEmpty()
        val isArchived = statusStr == "ARCHIVED" || (obj.boolOrNull("archived") ?: false)

        val unread = obj.intOrNull("newMessages") ?: obj.intOrNull("unreadCount") ?: 0

        val memberCount = obj.intOrNull("participantsCount")
            ?: obj.intOrNull("membersCount")
            ?: participantIds.size

        val folderIds = obj.arr("folderIds")?.mapNotNull {
            runCatching { it.jsonPrimitive.contentOrNull }.getOrNull()
        }?.toSet() ?: emptySet()

        val isVerified = "OFFICIAL" in chatOptions ||
            "VERIFIED" in chatOptions ||
            "TRUSTED" in chatOptions ||
            (obj.boolOrNull("official") ?: obj.boolOrNull("verified") ?: obj.boolOrNull("isVerified") ?: (peerUser?.isVerified == true))

        val chatWebAppUrl = sanitizeGenuineWebAppUrl(
            obj.str("webApp")
                ?: obj.str("webAppUrl")
                ?: obj.obj("webApp")?.str("url")
                ?: obj.obj("botInfo")?.str("webApp")
                ?: peerUser?.webAppUrl
        )

        val parsedPinnedMessagesList = extractPinnedMessagesFromChatObject(obj, id, myUserId, usersById)
        val parsedPinnedMessage = parsedPinnedMessagesList.lastOrNull()

        val pinnedMessageId = (
            parsedPinnedMessage?.id
                ?: obj.obj("pinnedMessage")?.let { pm ->
                    pm.longOrNull("id") ?: pm.str("id")?.toLongOrNull()
                }
                ?: obj.obj("lastPinnedMessage")?.let { pm ->
                    pm.longOrNull("id") ?: pm.str("id")?.toLongOrNull()
                }
                ?: obj.longOrNull("pinnedMessageId")
                ?: obj.str("pinnedMessageId")?.toLongOrNull()
                ?: obj.longOrNull("pinnedMsgId")
                ?: obj.str("pinnedMsgId")?.toLongOrNull()
                ?: obj.longOrNull("pinMessageId")
                ?: obj.str("pinMessageId")?.toLongOrNull()
            )?.takeIf { it > 0L }

        val pinnedMessageIds = buildList {
            fun addUnique(mid: Long?) {
                if (mid != null && mid > 0L && mid !in this) add(mid)
            }
            fun collectFromArray(arr: JsonArray?) {
                arr?.forEach { el ->
                    val o = el.asObjOrNull()
                    if (o != null) {
                        val inner = o.obj("message") ?: o
                        addUnique(
                            inner.longOrNull("id")
                                ?: inner.str("id")?.toLongOrNull()
                                ?: o.longOrNull("messageId")
                                ?: o.str("messageId")?.toLongOrNull()
                        )
                    } else {
                        addUnique(runCatching { el.jsonPrimitive.longOrNull ?: el.jsonPrimitive.contentOrNull?.toLongOrNull() }.getOrNull())
                    }
                }
            }
            collectFromArray(obj.arr("pinnedMessageIds"))
            collectFromArray(obj.arr("pinMessageIds"))
            collectFromArray(obj.arr("pinnedIds"))
            collectFromArray(obj.arr("pinnedMessages"))
            collectFromArray(obj.arr("pins"))
            collectFromArray(obj.arr("pinned"))
            obj.obj("pinnedMessages")?.forEach { (k, v) ->
                val o = v.asObjOrNull()
                addUnique(
                    o?.longOrNull("id")
                        ?: o?.str("id")?.toLongOrNull()
                        ?: k.toLongOrNull()
                )
            }
            parsedPinnedMessagesList.forEach { addUnique(it.id) }
            addUnique(pinnedMessageId)
        }

        val draftText = obj.obj("draft")?.str("text")
            ?: obj.str("draft")
            ?: ""

        val linkedChatId = (
            obj.longOrNull("linkedChatId")
                ?: obj.longOrNull("commentsChatId")
                ?: obj.longOrNull("commentChatId")
                ?: obj.longOrNull("discussionChatId")
                ?: obj.longOrNull("discussionId")
                ?: obj.obj("linkedChat")?.longOrNull("id")
                ?: obj.obj("commentsChat")?.longOrNull("id")
                ?: obj.obj("discussion")?.longOrNull("chatId")
                ?: obj.obj("discussion")?.longOrNull("id")
                ?: obj.obj("comments")?.longOrNull("chatId")
                ?: obj.obj("chatLink")?.longOrNull("chatId")
                ?: obj.obj("link")?.longOrNull("chatId")
                ?: obj.obj("options")?.longOrNull("linkedChatId")
                ?: obj.obj("options")?.longOrNull("commentsChatId")
                ?: parsedLastMsg?.commentChatId
            )?.takeIf { it != 0L && it != id }

        val commentsEnabled = linkedChatId != null ||
            "COMMENTS" in chatOptions ||
            "HAS_COMMENTS" in chatOptions ||
            "COMMENTS_ENABLED" in chatOptions ||
            "DISCUSSION" in chatOptions ||
            (obj.boolOrNull("commentsEnabled") == true) ||
            (obj.boolOrNull("hasComments") == true) ||
            (obj.boolOrNull("allowComments") == true) ||
            (obj.boolOrNull("comments") == true) ||
            (obj.obj("options")?.boolOrNull("COMMENTS") == true) ||
            (obj.obj("options")?.boolOrNull("commentsEnabled") == true) ||
            (parsedLastMsg?.commentChatId != null) ||
            ((parsedLastMsg?.replyCount ?: 0) > 0)

        val ownerId = obj.longOrNull("owner") ?: 0L
        val adminIds = buildSet {
            if (ownerId > 0L) add(ownerId)
            obj.obj("admins")?.keys?.mapNotNull { it.toLongOrNull() }?.let { addAll(it) }
            obj.arr("admins")?.mapNotNull {
                runCatching { it.jsonPrimitive.longOrNull }.getOrNull()
            }?.let { addAll(it) }
            obj.obj("adminParticipants")?.keys?.mapNotNull { it.toLongOrNull() }?.let { addAll(it) }
        }
        val myAdminObj = if (myUserId > 0L) {
            obj.obj("admins")?.obj(myUserId.toString())
                ?: obj.obj("adminParticipants")?.obj(myUserId.toString())
        } else null
        val isAdmin = (myUserId > 0L && (myUserId == ownerId || myUserId in adminIds)) ||
            "OWNER" in chatOptions ||
            "ADMIN" in chatOptions ||
            (obj.boolOrNull("isAdmin") == true) ||
            (obj.boolOrNull("admin") == true) ||
            (myAdminObj != null) ||
            ((obj.intOrNull("permissions") ?: 0) > 0)

        val explicitCanWrite = obj.boolOrNull("canWrite")
            ?: obj.obj("permissions")?.boolOrNull("POST_MESSAGES")
            ?: obj.obj("options")?.boolOrNull("CAN_WRITE")
        val isReadOnly = "READ_ONLY" in chatOptions ||
            "RESTRICTED" in chatOptions ||
            "ONLY_ADMIN_CAN_POST" in chatOptions ||
            (obj.obj("options")?.boolOrNull("ONLY_ADMIN_CAN_ADD_MEMBER") == true && kind == MaxChatKind.CHANNEL)
        val canWrite = when {
            kind == MaxChatKind.CHANNEL -> explicitCanWrite ?: isAdmin
            explicitCanWrite != null -> explicitCanWrite || isAdmin
            isReadOnly -> isAdmin
            else -> true
        }
        val onlyAdminCanCall = "ONLY_ADMIN_CAN_CALL" in chatOptions ||
            (obj.obj("options")?.boolOrNull("ONLY_ADMIN_CAN_CALL") == true) ||
            (obj.boolOrNull("onlyAdminCanCall") == true)
        val explicitCanCall = obj.boolOrNull("canCall")
            ?: obj.obj("options")?.boolOrNull("CAN_CALL")
        val hasActiveGroupCall = obj.obj("videoConversation")?.str("conversationId")?.isNotBlank() == true
        val canCall = when (kind) {
            MaxChatKind.DIALOG -> true
            MaxChatKind.GROUP -> when {
                explicitCanCall == false -> false
                hasActiveGroupCall -> true
                onlyAdminCanCall -> isAdmin
                else -> isAdmin || canWrite
            }
            MaxChatKind.CHANNEL, MaxChatKind.BOT, MaxChatKind.SAVED -> false
        }

        val resolvedInviteLink = listOfNotNull(
            obj.str("link"),
            obj.str("inviteLink"),
            obj.str("joinLink"),
            obj.str("publicLink"),
            obj.str("url")
        ).firstOrNull { it.isNotBlank() }.orEmpty()

        val noForwards = "NO_FORWARDS" in chatOptions ||
            "NO_FORWARD" in chatOptions ||
            "PROTECT_CONTENT" in chatOptions ||
            "RESTRICT_SAVING" in chatOptions ||
            "NO_COPY" in chatOptions ||
            (obj.boolOrNull("noForwards") == true) ||
            (obj.boolOrNull("protectContent") == true) ||
            (obj.obj("options")?.boolOrNull("NO_FORWARDS") == true) ||
            (obj.obj("options")?.boolOrNull("PROTECT_CONTENT") == true) ||
            (obj.obj("options")?.boolOrNull("RESTRICT_SAVING") == true)

        val isLeftOrRemoved = statusStr in setOf("LEFT", "REMOVED", "CLOSED", "BANNED", "KICKED", "INACTIVE") ||
            (obj.boolOrNull("left") == true) ||
            (obj.boolOrNull("isLeft") == true)
        val explicitSubscribed = obj.boolOrNull("isSubscribed")
            ?: obj.boolOrNull("subscribed")
            ?: obj.boolOrNull("isMember")
            ?: obj.boolOrNull("member")
        val hasMeInParticipants = myUserId > 0L && (myUserId in participantIds || myUserId == ownerId || myUserId in adminIds)
        val hasJoinTime = (obj.longOrNull("joinTime") ?: 0L) > 0L
        val isSubscribed = when {
            isLeftOrRemoved -> false
            explicitSubscribed != null -> explicitSubscribed
            kind == MaxChatKind.CHANNEL && !hasMeInParticipants && !hasJoinTime && statusStr.isNotBlank() && statusStr != "ACTIVE" && statusStr != "ARCHIVED" -> false
            else -> true
        }
        val allowPresence = kind == MaxChatKind.DIALOG && peerUser?.isBot != true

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
            peerUserId = if (kind == MaxChatKind.DIALOG || kind == MaxChatKind.BOT) peerId else null,
            isOnline = if (allowPresence) (peerUser?.isOnline == true) else false,
            isVerified = isVerified,
            memberCount = memberCount,
            description = obj.str("description").orEmpty(),
            inviteLink = resolvedInviteLink,
            folderIds = folderIds,
            orderScore = lastTs,
            webAppUrl = if (kind == MaxChatKind.DIALOG || kind == MaxChatKind.BOT) chatWebAppUrl else null,
            pinnedMessageId = pinnedMessageId,
            draftText = draftText,
            lastMessageTimestampMs = rawLastMsgMs,
            lastMessageId = lastMsgId,
            linkedChatId = linkedChatId,
            commentsEnabled = commentsEnabled,
            ownerId = ownerId,
            adminIds = adminIds,
            isAdmin = isAdmin,
            canWrite = canWrite,
            canCall = canCall && isSubscribed,
            lastSeenSeconds = if (allowPresence) (peerUser?.lastSeenSeconds ?: 0L) else 0L,
            noForwards = noForwards,
            isSubscribed = isSubscribed,
            lastMessageThumbUrl = extractPreviewThumbUrl(parsedLastMsg),
            pinnedMessageIds = pinnedMessageIds,
            pinnedMessage = parsedPinnedMessage
        )
    }

    fun extractPreviewThumbUrl(msg: MaxMessage?): String? {
        if (msg == null) return null
        for (att in msg.attachments) {
            when (att) {
                is MaxAttachment.Photo -> {
                    val u = att.localPath?.takeIf { it.isNotBlank() } ?: att.url?.takeIf { it.isNotBlank() }
                    if (u != null) return u
                }
                is MaxAttachment.Video -> {
                    val u = att.thumbUrl?.takeIf { it.isNotBlank() }
                        ?: att.localPath?.takeIf { it.isNotBlank() }
                        ?: att.url?.takeIf { it.isNotBlank() }
                    if (u != null) return u
                }
                is MaxAttachment.Sticker -> {
                    val u = att.url?.takeIf { it.isNotBlank() }
                    if (u != null) return u
                }
                else -> Unit
            }
        }
        return null
    }

    fun formatMessagePreview(msg: MaxMessage): String {
        if (FluxGifProtocol.isGifMessage(msg.text)) return "🎞 GIF"
        val cleanText = msg.text.trim()
        val first = msg.attachments.firstOrNull()
        if (first != null) {
            val attachLabel = when (first) {
                is MaxAttachment.Photo -> "📷 Фото"
                is MaxAttachment.Video -> if (first.isVideoNote) "⭕ Видеосообщение" else "🎬 Видео"
                is MaxAttachment.Audio -> if (first.isVoice) "🎤 Голосовое сообщение" else "🎵 Аудио"
                is MaxAttachment.File -> {
                    val name = first.fileName.trim()
                    if (name.isNotBlank() && name != "file") "📎 $name" else "📎 Файл"
                }
                is MaxAttachment.Sticker -> "✨ Стикер ${first.emoji}".trim()
                is MaxAttachment.Location -> if (first.isLive) "🟢 Живая геопозиция" else "📍 Геопозиция"
                is MaxAttachment.Contact -> "👤 Контакт: ${first.name}"
                is MaxAttachment.Call -> if (first.isVideo) "📹 Видеозвонок" else "📞 Звонок"
                is MaxAttachment.Poll -> "📊 Опрос: ${first.question}"
            }
            return if (cleanText.isNotBlank() && first !is MaxAttachment.Sticker && first !is MaxAttachment.Poll) {
                "$attachLabel: $cleanText"
            } else {
                attachLabel
            }
        }
        if (cleanText.isNotBlank()) return cleanText
        return ""
    }

    fun isMessageRemovedStatus(obj: JsonObject): Boolean {
        val status = obj.str("status")?.uppercase().orEmpty()
        return status == "REMOVED" || status == "DELETED"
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

        val rawTime = obj.longOrNull("time") ?: obj.longOrNull("createdAt") ?: 0L
        val timeSec = normalizeTimestampSec(rawTime)
        val timeMs = when {
            rawTime <= 0L -> 0L
            rawTime > 10_000_000_000L -> rawTime
            else -> rawTime * 1000L
        }
        var text = obj.str("text").orEmpty()
        val status = obj.str("status")?.uppercase().orEmpty()
        val isEdited = status == "EDITED" || (obj.longOrNull("updateTime") ?: 0L) > 0L

        var entities = parseEntities(obj.arr("elements"))
        var (attachments, inlineButtons) = parseAttachmentsAndButtons(obj.arr("attaches"))
        if (inlineButtons.isEmpty()) {
            val rootKeyboard = obj.obj("keyboard")?.arr("buttons")
                ?: obj.obj("replyMarkup")?.arr("buttons")
                ?: obj.obj("reply_markup")?.arr("inline_keyboard")
            if (rootKeyboard != null) {
                val (_, rootButtons) = parseAttachmentsAndButtons(
                    JsonArray(listOf(buildJsonObject {
                        put("_type", JsonPrimitive("INLINE_KEYBOARD"))
                        put("buttons", rootKeyboard)
                    }))
                )
                if (rootButtons.isNotEmpty()) {
                    inlineButtons = rootButtons
                }
            }
        }

        var replyPreview: MaxReplyPreview? = null
        var forwardedFrom: String? = null
        var forwardedFromUserId: Long? = null
        var forwardedFromChatId: Long? = null
        var forwardedFromMessageId: Long? = null
        val linkObj = obj.obj("link")
        if (linkObj != null) {
            val linkType = linkObj.str("type")?.uppercase().orEmpty()
            val linkedMsg = linkObj.obj("message")
            val linkedSenderId = linkObj.longOrNull("sender")
                ?: linkedMsg?.longOrNull("sender")
                ?: linkedMsg?.longOrNull("fromId")
                ?: 0L
            val linkedSenderName = linkedMsg?.str("senderName")
                ?: linkObj.str("senderName")
                ?: usersById[linkedSenderId]?.fullName
                ?: linkObj.str("chatTitle")
                ?: linkObj.str("title")
                ?: "Пользователь"
            if (linkType == "FORWARD") {
                forwardedFrom = linkedSenderName
                if (linkedSenderId > 0L) forwardedFromUserId = linkedSenderId
                forwardedFromChatId = linkObj.longOrNull("chatId") ?: linkedMsg?.longOrNull("chatId")
                forwardedFromMessageId = linkedMsg?.longOrNull("id") ?: linkObj.longOrNull("messageId")
                // Unwrap forwarded message content (including nested forwards) so forwarded messages are fully readable
                var sourceMsg = linkedMsg
                var depth = 0
                while (sourceMsg != null && depth < 3) {
                    val nestedLink = sourceMsg.obj("link")
                    val nestedForward = nestedLink?.takeIf { it.str("type")?.equals("FORWARD", ignoreCase = true) == true }?.obj("message")
                    val hasOwnContent = !sourceMsg.str("text").isNullOrBlank() || !sourceMsg.arr("attaches").isNullOrEmpty()
                    if (!hasOwnContent && nestedForward != null) {
                        val nestedSender = nestedLink.longOrNull("sender")
                            ?: nestedForward.longOrNull("sender")
                            ?: nestedForward.longOrNull("fromId")
                            ?: 0L
                        if (forwardedFromUserId == null && nestedSender > 0L) {
                            forwardedFromUserId = nestedSender
                        }
                        sourceMsg = nestedForward
                        depth++
                    } else {
                        break
                    }
                }
                if (forwardedFromUserId == null) {
                    val srcSender = sourceMsg?.longOrNull("sender") ?: sourceMsg?.longOrNull("fromId") ?: 0L
                    if (srcSender > 0L) forwardedFromUserId = srcSender
                }
                if (sourceMsg != null) {
                    val fwdText = sourceMsg.str("text").orEmpty()
                    val fwdEntities = parseEntities(sourceMsg.arr("elements"))
                    val (fwdAttaches, fwdButtons) = parseAttachmentsAndButtons(sourceMsg.arr("attaches"))
                    if (text.isBlank()) {
                        text = fwdText
                        if (entities.isEmpty()) entities = fwdEntities
                    } else if (fwdText.isNotBlank() && fwdText != text) {
                        val prefix = "$fwdText\n\n"
                        val shiftedOuter = entities.map { it.copy(offset = it.offset + prefix.length) }
                        text = prefix + text
                        entities = fwdEntities + shiftedOuter
                    }
                    if (attachments.isEmpty() && fwdAttaches.isNotEmpty()) {
                        attachments = fwdAttaches
                    }
                    if (inlineButtons.isEmpty() && fwdButtons.isNotEmpty()) {
                        inlineButtons = fwdButtons
                    }
                }
            } else if (linkType == "REPLY") {
                val linkedId = linkedMsg?.longOrNull("id") ?: linkObj.longOrNull("messageId") ?: 0L
                val linkedAttaches = linkedMsg?.arr("attaches")
                val firstAttachObj = linkedAttaches?.firstOrNull()?.asObjOrNull()
                val firstAttachType = firstAttachObj?.let { it.str("_type") ?: it.str("type") }?.uppercase()
                val fallbackMediaLabel = when (firstAttachType) {
                    "PHOTO" -> "Фото"
                    "VIDEO" -> if (firstAttachObj.intOrNull("videoType") == 1 || firstAttachObj.boolOrNull("isVideoMessage") == true) "Кружок" else "Видео"
                    "VIDEO_MSG" -> "Кружок"
                    "AUDIO", "VOICE", "AUDIO_MSG" -> {
                        val isVoiceAttach = firstAttachType != "AUDIO" ||
                            firstAttachObj.boolOrNull("isVoice") != false && firstAttachObj.str("title").isNullOrBlank()
                        if (isVoiceAttach) "Голосовое сообщение" else (firstAttachObj.str("title").orEmpty().ifBlank { "Аудиосообщение" })
                    }
                    "FILE" -> firstAttachObj.str("name").orEmpty().ifBlank { "Файл" }
                    "STICKER" -> "Стикер"
                    "POLL" -> firstAttachObj.str("question").orEmpty().ifBlank { "Опрос" }
                    "LOCATION" -> "Геолокация"
                    "CONTACT" -> "Контакт"
                    "CALL" -> "Звонок"
                    else -> "Медиа"
                }
                val snippet = linkedMsg?.str("text")?.ifBlank { fallbackMediaLabel } ?: "Сообщение"
                replyPreview = MaxReplyPreview(
                    messageId = linkedId,
                    senderName = linkedSenderName,
                    snippet = snippet
                )
            }
        }

        // MAX server automatically attaches a static link-preview Photo when a Flux GIF URL is sent.
        // Strip photo attachments for Flux GIF messages so the client renders only the animated GIF bubble.
        if (FluxGifProtocol.isGifMessage(text) && attachments.isNotEmpty()) {
            attachments = attachments.filterNot { it is MaxAttachment.Photo }
        }

        val rawAttaches = obj.arr("attaches")
        val hasControlAttach = rawAttaches?.any { el ->
            val t = el.asObjOrNull()?.let { it.str("_type") ?: it.str("type") }?.uppercase().orEmpty()
            t == "CONTROL"
        } == true
        val rawMsgType = (obj.str("type") ?: obj.str("_type"))?.uppercase().orEmpty()
        val isSystemMessage = hasControlAttach || rawMsgType in setOf("SYSTEM", "CONTROL", "SERVICE")

        // Extract human-readable text for CONTROL, SHARE, STORY, PRESENT, APP, or other server attachments
        // so messages never render as blank empty bubbles with only a timestamp.
        if (hasControlAttach) {
            val controlText = extractFallbackTextFromAttaches(
                arr = rawAttaches,
                usersById = usersById,
                actorName = senderName,
                isActorMe = senderId == myUserId && myUserId != 0L
            )
            if (controlText.isNotBlank()) {
                text = controlText
            }
        } else if (text.isBlank() && attachments.isEmpty()) {
            val fallbackAttachText = extractFallbackTextFromAttaches(
                arr = rawAttaches,
                usersById = usersById,
                actorName = senderName,
                isActorMe = senderId == myUserId && myUserId != 0L
            )
                .ifBlank {
                    obj.obj("link")?.obj("message")?.arr("attaches")?.let {
                        extractFallbackTextFromAttaches(it, usersById, senderName, senderId == myUserId && myUserId != 0L)
                    }.orEmpty()
                }
            if (fallbackAttachText.isNotBlank()) {
                text = fallbackAttachText
            } else if (inlineButtons.isNotEmpty()) {
                text = "Интерактивное сообщение"
            }
        } else if (text.isBlank()) {
            // Even when a SHARE attach accompanies a Photo preview, preserve its title/url if text is empty
            val shareText = extractShareTextFromAttaches(rawAttaches)
            if (shareText.isNotBlank()) {
                text = shareText
            }
        }

        val reactions = parseReactions(obj.obj("reactionInfo") ?: obj.obj("reactions"))
        val statsObj = obj.obj("stats") ?: obj.obj("stat")
        val views = statsObj?.intOrNull("views")
            ?: statsObj?.intOrNull("viewsCount")
            ?: statsObj?.intOrNull("viewCount")
            ?: statsObj?.intOrNull("count")
            ?: obj.intOrNull("views")
            ?: obj.intOrNull("viewsCount")
            ?: obj.intOrNull("viewCount")
            ?: 0
        val threadObj = obj.obj("thread")
            ?: obj.obj("comments")
            ?: obj.obj("commentInfo")
            ?: obj.obj("discussion")
            ?: obj.obj("discussionInfo")
        val replyCount = statsObj?.intOrNull("comments")
            ?: statsObj?.intOrNull("replies")
            ?: threadObj?.intOrNull("count")
            ?: threadObj?.intOrNull("messagesCount")
            ?: threadObj?.intOrNull("commentsCount")
            ?: obj.intOrNull("commentsCount")
            ?: obj.intOrNull("commentCount")
            ?: obj.intOrNull("repliesCount")
            ?: obj.intOrNull("replyCount")
            ?: linkObj?.intOrNull("commentsCount")
            ?: 0
        val commentChatId = (
            threadObj?.longOrNull("chatId")
                ?: threadObj?.longOrNull("discussionChatId")
                ?: obj.longOrNull("commentsChatId")
                ?: obj.longOrNull("commentChatId")
                ?: obj.longOrNull("discussionChatId")
                ?: obj.longOrNull("discussionId")
                ?: obj.longOrNull("linkedChatId")
            )?.takeIf { it != 0L }
        val commentThreadId = (
            threadObj?.longOrNull("id")
                ?: threadObj?.longOrNull("threadId")
                ?: threadObj?.longOrNull("messageId")
                ?: threadObj?.longOrNull("rootMessageId")
                ?: obj.longOrNull("threadId")
            )?.takeIf { it != 0L }
        val delayedFireRaw = obj.obj("delayedAttributes")?.longOrNull("timeToFire") ?: 0L
        val scheduledAtSec = if (delayedFireRaw > 0L) normalizeTimestampSec(delayedFireRaw) else 0L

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
            isPinned = (obj.boolOrNull("pinned")
                ?: obj.boolOrNull("isPinned")
                ?: obj.boolOrNull("pin")
                ?: false) || ((obj.longOrNull("pinnedTime") ?: 0L) > 0L),
            views = views.coerceAtLeast(0),
            forwardedFrom = forwardedFrom,
            forwardedFromUserId = forwardedFromUserId,
            forwardedFromChatId = forwardedFromChatId,
            forwardedFromMessageId = forwardedFromMessageId,
            replyTo = replyPreview,
            attachments = attachments,
            reactions = reactions,
            entities = entities,
            inlineButtons = inlineButtons,
            replyCount = replyCount.coerceAtLeast(0),
            commentChatId = commentChatId,
            commentThreadId = commentThreadId,
            isScheduled = scheduledAtSec > 0L,
            scheduledAtSec = scheduledAtSec,
            timestampMs = timeMs,
            isSystem = isSystemMessage
        )
    }

    fun extractPinnedMessagesFromChatObject(
        obj: JsonObject,
        chatId: Long,
        myUserId: Long,
        usersById: Map<Long, MaxUser>
    ): List<MaxMessage> {
        val byId = LinkedHashMap<Long, MaxMessage>()
        fun addMsgObj(pmObj: JsonObject?) {
            if (pmObj == null) return
            val inner = pmObj.obj("message") ?: pmObj
            parseMessage(inner, chatId, myUserId, usersById)?.let { parsed ->
                if (parsed.id > 0L) byId[parsed.id] = parsed.copy(isPinned = true)
            }
        }
        listOfNotNull(
            obj.arr("pinnedMessages"),
            obj.arr("pins"),
            obj.arr("pinned")
        ).forEach { arr ->
            arr.forEach { el -> addMsgObj(el.asObjOrNull()) }
        }
        obj.obj("pinnedMessages")?.values?.forEach { el ->
            addMsgObj(el.asObjOrNull())
        }
        addMsgObj(obj.obj("pinnedMessage"))
        addMsgObj(obj.obj("lastPinnedMessage"))
        return byId.values.toList()
    }

    fun extractPinEventFromMessageObject(obj: JsonObject): Pair<Long, Boolean>? {
        val attaches = obj.arr("attaches") ?: return null
        for (el in attaches) {
            val att = el.asObjOrNull() ?: continue
            val type = (att.str("_type") ?: att.str("type") ?: "").uppercase()
            if (type != "CONTROL") continue
            val event = (att.str("event") ?: att.str("controlType") ?: "").uppercase()
            val isPinEvent = event == "PIN_MESSAGE" || event == "PIN"
            val isUnpinEvent = event == "UNPIN_MESSAGE" || event == "UNPIN"
            if (!isPinEvent && !isUnpinEvent) continue
            val linkObj = obj.obj("link")
            val targetId = att.longOrNull("messageId")
                ?: att.str("messageId")?.toLongOrNull()
                ?: att.longOrNull("pinnedMessageId")
                ?: att.str("pinnedMessageId")?.toLongOrNull()
                ?: att.obj("message")?.let { it.longOrNull("id") ?: it.str("id")?.toLongOrNull() }
                ?: linkObj?.obj("message")?.let { it.longOrNull("id") ?: it.str("id")?.toLongOrNull() }
                ?: linkObj?.longOrNull("messageId")
                ?: linkObj?.str("messageId")?.toLongOrNull()
                ?: 0L
            if (targetId > 0L) {
                return targetId to isPinEvent
            }
        }
        return null
    }

    private fun parseEntities(arr: JsonArray?): List<MaxTextEntity> {
        if (arr == null) return emptyList()
        return arr.mapNotNull { el ->
            val obj = el.asObjOrNull() ?: return@mapNotNull null
            // MAX protocol omits default zero values in MsgPack/JSON, so missing "from" means offset 0.
            val offset = (obj.intOrNull("from") ?: obj.intOrNull("offset") ?: 0).coerceAtLeast(0)
            val length = obj.intOrNull("length")
                ?: obj.intOrNull("len")
                ?: obj.intOrNull("to")?.let { it - offset }
                ?: return@mapNotNull null
            if (length <= 0) return@mapNotNull null
            val typeStr = (obj.str("type") ?: obj.str("_type"))?.trim()?.uppercase().orEmpty()
            val intType = obj.intOrNull("type")
            val attrs = obj.obj("attributes")
            val entityId = obj.longOrNull("entityId")
                ?: attrs?.longOrNull("entityId")
                ?: attrs?.longOrNull("userId")
                ?: obj.longOrNull("userId")
            val mentionChatId = attrs?.longOrNull("chatId") ?: obj.longOrNull("chatId")
            val animojiLottieUrl = attrs?.str("animojiLottieUrl")
                ?: obj.str("animojiLottieUrl")
                ?: ""
            val rawUrl = attrs?.str("url")
                ?: attrs?.str("href")
                ?: attrs?.str("link")
                ?: obj.str("url")
                ?: obj.str("href")
                ?: obj.str("link")
                ?: ""
            val kind = when (typeStr) {
                "ANIMOJI" -> MaxTextEntityKind.ANIMOJI
                "STRONG", "BOLD", "HEADING" -> MaxTextEntityKind.BOLD
                "EMPHASIS", "EMPHASIZED", "ITALIC", "QUOTE", "BLOCKQUOTE" -> MaxTextEntityKind.ITALIC
                "UNDERLINE", "UNDERLINED" -> MaxTextEntityKind.UNDERLINE
                "STRIKETHROUGH", "STRIKE", "STRIKEOUT", "DEL", "CROSSED" -> MaxTextEntityKind.STRIKETHROUGH
                "CODE", "MONOSPACE", "MONOSPACED", "PRE" -> MaxTextEntityKind.CODE
                "SPOILER" -> MaxTextEntityKind.SPOILER
                "USER_MENTION", "MENTION", "BOT_MENTION" -> MaxTextEntityKind.MENTION
                "LINK", "URL", "TEXT_LINK", "HYPERLINK", "CHAT_MENTION" -> MaxTextEntityKind.URL
                else -> when (intType) {
                    1 -> when {
                        entityId != null && entityId > 0L && rawUrl.isBlank() -> MaxTextEntityKind.MENTION
                        rawUrl.isNotBlank() || (mentionChatId != null && mentionChatId != 0L) -> MaxTextEntityKind.URL
                        else -> return@mapNotNull null
                    }
                    2, 9 -> MaxTextEntityKind.CODE
                    3, 8 -> MaxTextEntityKind.BOLD
                    4, 12 -> MaxTextEntityKind.ITALIC
                    5 -> MaxTextEntityKind.URL
                    6 -> MaxTextEntityKind.STRIKETHROUGH
                    7 -> MaxTextEntityKind.UNDERLINE
                    10 -> MaxTextEntityKind.ANIMOJI
                    11 -> MaxTextEntityKind.SPOILER
                    else -> if (animojiLottieUrl.isNotBlank()) MaxTextEntityKind.ANIMOJI
                    else if (rawUrl.isNotBlank()) MaxTextEntityKind.URL
                    else return@mapNotNull null
                }
            }
            val resolvedUrl = when {
                kind == MaxTextEntityKind.ANIMOJI -> animojiLottieUrl.ifBlank { rawUrl }.trim()
                rawUrl.isNotBlank() -> rawUrl.trim()
                (kind == MaxTextEntityKind.MENTION || kind == MaxTextEntityKind.URL) && entityId != null && entityId > 0L -> "https://max.ru/u/$entityId"
                kind == MaxTextEntityKind.URL && mentionChatId != null && mentionChatId != 0L -> "https://max.ru/chat/$mentionChatId"
                else -> ""
            }
            MaxTextEntity(
                offset = offset,
                length = length,
                kind = kind,
                url = resolvedUrl,
                entityId = entityId ?: 0L
            )
        }
    }

    fun encodeEntitiesToJson(entities: List<MaxTextEntity>, textLength: Int): JsonArray {
        if (entities.isEmpty() || textLength <= 0) return JsonArray(emptyList())
        return buildJsonArray {
            for (e in entities) {
                val from = e.offset.coerceIn(0, textLength)
                val len = e.length.coerceAtMost(textLength - from)
                if (len <= 0) continue
                if (e.kind == MaxTextEntityKind.ANIMOJI) {
                    add(
                        buildJsonObject {
                            put("type", JsonPrimitive("ANIMOJI"))
                            put("from", JsonPrimitive(from))
                            put("length", JsonPrimitive(len))
                            if (e.entityId > 0L) {
                                put("entityId", JsonPrimitive(e.entityId))
                            }
                            if (e.url.isNotBlank()) {
                                put("attributes", buildJsonObject {
                                    put("animojiLottieUrl", JsonPrimitive(e.url))
                                })
                            }
                        }
                    )
                    continue
                }
                if (e.kind == MaxTextEntityKind.MENTION && e.entityId > 0L) {
                    add(
                        buildJsonObject {
                            put("type", JsonPrimitive("USER_MENTION"))
                            put("from", JsonPrimitive(from))
                            put("length", JsonPrimitive(len))
                            put("entityId", JsonPrimitive(e.entityId))
                        }
                    )
                    continue
                }
                val typeName = when (e.kind) {
                    MaxTextEntityKind.BOLD -> "STRONG"
                    MaxTextEntityKind.ITALIC -> "EMPHASIZED"
                    MaxTextEntityKind.UNDERLINE -> "UNDERLINE"
                    MaxTextEntityKind.STRIKETHROUGH -> "STRIKETHROUGH"
                    MaxTextEntityKind.CODE -> "MONOSPACED"
                    MaxTextEntityKind.SPOILER -> "SPOILER"
                    MaxTextEntityKind.URL, MaxTextEntityKind.MENTION -> "LINK"
                    MaxTextEntityKind.ANIMOJI -> "ANIMOJI"
                }
                add(
                    buildJsonObject {
                        put("type", JsonPrimitive(typeName))
                        put("from", JsonPrimitive(from))
                        put("length", JsonPrimitive(len))
                        if ((e.kind == MaxTextEntityKind.URL || e.kind == MaxTextEntityKind.MENTION) && e.url.isNotBlank()) {
                            put("attributes", buildJsonObject {
                                put("url", JsonPrimitive(e.url))
                            })
                        }
                    }
                )
            }
        }
    }

    /**
     * Parses common Telegram/MAX inline markdown tokens (**bold**, *italic*, __underline__,
     * ~~strike~~, `code`, ||spoiler||) — including multiline and nested/combined styles
     * (e.g. ***bold italic***, **__bold underline__**) — into clean display text + MaxTextEntity spans.
     * Skips Flux GIF markers so URLs are never mangled.
     */
    fun parseMarkdownEntities(rawText: String): Pair<String, List<MaxTextEntity>> {
        if (rawText.isEmpty() || FluxGifProtocol.isGifMessage(rawText)) {
            return rawText to emptyList()
        }

        data class SpanSpec(val marker: String, val kind: MaxTextEntityKind)

        // Order matters: longest/double markers before single markers.
        val specs = listOf(
            SpanSpec("**", MaxTextEntityKind.BOLD),
            SpanSpec("__", MaxTextEntityKind.UNDERLINE),
            SpanSpec("~~", MaxTextEntityKind.STRIKETHROUGH),
            SpanSpec("||", MaxTextEntityKind.SPOILER),
            SpanSpec("`", MaxTextEntityKind.CODE),
            SpanSpec("*", MaxTextEntityKind.ITALIC)
        )

        val currentChars = StringBuilder(rawText)
        val entities = mutableListOf<MaxTextEntity>()

        fun shiftEntitiesAfterRemoval(removalPos: Int, removedLen: Int) {
            for (i in entities.indices) {
                val e = entities[i]
                val eStart = e.offset
                val eEnd = e.offset + e.length
                val remEnd = removalPos + removedLen
                val newStart = when {
                    eStart >= remEnd -> eStart - removedLen
                    eStart > removalPos -> removalPos
                    else -> eStart
                }
                val newEnd = when {
                    eEnd >= remEnd -> eEnd - removedLen
                    eEnd > removalPos -> removalPos
                    else -> eEnd
                }
                entities[i] = e.copy(offset = newStart, length = (newEnd - newStart).coerceAtLeast(0))
            }
        }

        // Pass 0: Markdown hyperlinks [display text](https://...) -> clean text + URL entity
        var mdLinkSearch = 0
        while (mdLinkSearch < currentChars.length) {
            val openBracket = currentChars.indexOf("[", mdLinkSearch)
            if (openBracket < 0) break
            val closeBracket = currentChars.indexOf("](", openBracket + 1)
            if (closeBracket < 0) break
            val closeParen = currentChars.indexOf(")", closeBracket + 2)
            if (closeParen < 0) break
            val label = currentChars.substring(openBracket + 1, closeBracket)
            val rawLink = currentChars.substring(closeBracket + 2, closeParen).trim()
            if (label.isNotEmpty() && !label.contains('\n') && rawLink.isNotBlank() && !rawLink.contains(' ') &&
                (rawLink.startsWith("http://", ignoreCase = true) ||
                    rawLink.startsWith("https://", ignoreCase = true) ||
                    rawLink.startsWith("max://", ignoreCase = true) ||
                    rawLink.contains('.'))
            ) {
                val normalizedLink = if (rawLink.contains("://")) rawLink else "https://$rawLink"
                val suffixLen = (closeParen + 1) - closeBracket
                currentChars.deleteRange(closeBracket, closeParen + 1)
                shiftEntitiesAfterRemoval(closeBracket, suffixLen)
                currentChars.deleteRange(openBracket, openBracket + 1)
                shiftEntitiesAfterRemoval(openBracket, 1)
                entities.add(
                    MaxTextEntity(
                        offset = openBracket,
                        length = label.length,
                        kind = MaxTextEntityKind.URL,
                        url = normalizedLink
                    )
                )
                mdLinkSearch = openBracket + label.length
            } else {
                mdLinkSearch = openBracket + 1
            }
        }

        // Up to 4 passes handle nested combinations like **__~~text~~__** cleanly.
        for (pass in 0 until 4) {
            var changed = false
            for (spec in specs) {
                val m = spec.marker
                val mLen = m.length
                var searchFrom = 0
                while (searchFrom < currentChars.length) {
                    val openIdx = currentChars.indexOf(m, searchFrom)
                    if (openIdx < 0) break
                    // For single '*', don't match part of '**'
                    if (m == "*" && (
                            (openIdx > 0 && currentChars[openIdx - 1] == '*') ||
                            (openIdx + 1 < currentChars.length && currentChars[openIdx + 1] == '*')
                        )
                    ) {
                        searchFrom = openIdx + 1
                        continue
                    }
                    // For single '`', don't match triple code fence
                    if (m == "`" && openIdx + 2 < currentChars.length &&
                        currentChars[openIdx + 1] == '`' && currentChars[openIdx + 2] == '`'
                    ) {
                        searchFrom = openIdx + 3
                        continue
                    }
                    var closeSearch = openIdx + mLen
                    var closeIdx = -1
                    while (closeSearch < currentChars.length) {
                        val cand = currentChars.indexOf(m, closeSearch)
                        if (cand < 0) break
                        if (m == "*" && (
                                (cand > 0 && currentChars[cand - 1] == '*') ||
                                (cand + 1 < currentChars.length && currentChars[cand + 1] == '*')
                            )
                        ) {
                            closeSearch = cand + 1
                            continue
                        }
                        if (cand > openIdx + mLen) {
                            closeIdx = cand
                            break
                        }
                        closeSearch = cand + 1
                    }
                    if (closeIdx < 0) {
                        searchFrom = openIdx + mLen
                        continue
                    }
                    val innerLen = closeIdx - (openIdx + mLen)
                    if (innerLen <= 0) {
                        searchFrom = closeIdx + mLen
                        continue
                    }
                    // Remove closing marker first, then opening marker, keeping offsets exact.
                    currentChars.deleteRange(closeIdx, closeIdx + mLen)
                    shiftEntitiesAfterRemoval(closeIdx, mLen)
                    currentChars.deleteRange(openIdx, openIdx + mLen)
                    shiftEntitiesAfterRemoval(openIdx, mLen)

                    entities.add(
                        MaxTextEntity(
                            offset = openIdx,
                            length = innerLen,
                            kind = spec.kind
                        )
                    )
                    changed = true
                    searchFrom = openIdx + innerLen
                }
            }
            if (!changed) break
        }

        val cleaned = entities.filter { it.length > 0 && it.offset >= 0 && it.offset + it.length <= currentChars.length }
            .distinctBy { Triple(it.offset, it.length, it.kind) }
            .sortedWith(compareBy<MaxTextEntity> { it.offset }.thenByDescending { it.length })

        if (cleaned.isEmpty()) return rawText to emptyList()
        return currentChars.toString() to cleaned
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
                "VIDEO", "VIDEO_NOTE", "VIDEO_MESSAGE", "ROUND_VIDEO", "PTV" -> {
                    val vType = (obj.str("videoType") ?: obj.str("video_type"))?.uppercase().orEmpty()
                    val vTypeInt = obj.intOrNull("videoType")
                        ?: obj.intOrNull("video_type")
                        ?: obj.intOrNull("type")
                        ?: 0
                    val vidId = obj.longOrNull("videoId") ?: obj.longOrNull("id") ?: 0L
                    val width = obj.intOrNull("width") ?: 0
                    val height = obj.intOrNull("height") ?: 0
                    val durationSec = normalizeDurationSec(obj.longOrNull("duration"))
                    val isSquareLegacyCircle = width in 160..720 &&
                        height in 160..720 &&
                        kotlin.math.abs(width - height) <= 24 &&
                        durationSec in 1..65
                    val isCircle = type in setOf("VIDEO_NOTE", "VIDEO_MESSAGE", "ROUND_VIDEO", "PTV") ||
                        vTypeInt == 1 ||
                        vTypeInt == 2 ||
                        vType in setOf("VIDEO_NOTE", "VIDEO_MESSAGE", "CIRCLE", "ROUND", "ROUND_VIDEO", "PTV") ||
                        (obj.boolOrNull("asCircle") == true) ||
                        (obj.boolOrNull("isCircle") == true) ||
                        (obj.boolOrNull("videoMessage") == true) ||
                        (obj.boolOrNull("isVideoMessage") == true) ||
                        (obj.boolOrNull("round") == true) ||
                        (obj.boolOrNull("isRound") == true) ||
                        (obj.boolOrNull("circle") == true) ||
                        (vidId > 0L && vidId in knownVideoNoteIds) ||
                        isSquareLegacyCircle
                    val embeddedUrl = obj.str("url")
                        ?: obj.str("mp4Url")
                        ?: obj.str("mp4_720")
                        ?: obj.str("mp4_480")
                        ?: obj.str("mp4_360")
                        ?: obj.str("baseUrl")
                        ?: obj.str("externalUrl")
                        ?: obj.obj("urls")?.let { uObj ->
                            uObj.str("MP4_720") ?: uObj.str("MP4_480") ?: uObj.str("MP4_360")
                                ?: uObj.str("MP4_1080") ?: uObj.str("HLS")
                                ?: uObj.values.firstOrNull()?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
                        }
                    attaches.add(
                        MaxAttachment.Video(
                            videoId = vidId,
                            url = embeddedUrl,
                            thumbUrl = obj.str("thumbnail") ?: obj.str("previewUrl") ?: obj.str("baseThumbUrl"),
                            durationSec = durationSec,
                            width = width,
                            height = height,
                            isVideoNote = isCircle,
                            hasSpoiler = obj.boolOrNull("spoiler") ?: false,
                            token = obj.str("token").orEmpty()
                        )
                    )
                }
                "AUDIO", "VOICE", "AUDIO_MESSAGE", "VOICE_MESSAGE", "MUSIC" -> {
                    val audioTypeUpper = obj.str("audioType")?.uppercase().orEmpty()
                    val isMusic = type == "MUSIC" || audioTypeUpper == "MUSIC" || audioTypeUpper == "TRACK"
                    attaches.add(
                        MaxAttachment.Audio(
                            audioId = obj.longOrNull("audioId") ?: obj.longOrNull("id") ?: obj.longOrNull("fileId") ?: 0L,
                            url = obj.str("url") ?: obj.str("audioUrl") ?: obj.str("mp3Url") ?: obj.str("baseUrl"),
                            durationSec = normalizeDurationSec(obj.longOrNull("duration")),
                            isVoice = !isMusic,
                            title = obj.str("title").orEmpty(),
                            performer = obj.str("artist") ?: obj.str("performer") ?: "",
                            token = obj.str("token").orEmpty()
                        )
                    )
                }
                "GIF", "ANIMATION" -> {
                    val vidId = obj.longOrNull("videoId") ?: obj.longOrNull("id") ?: 0L
                    val embeddedUrl = obj.str("url")
                        ?: obj.str("mp4Url")
                        ?: obj.str("baseUrl")
                        ?: obj.str("gifUrl")
                        ?: obj.obj("urls")?.let { uObj ->
                            uObj.str("MP4_480") ?: uObj.str("MP4_360") ?: uObj.str("MP4_720")
                                ?: uObj.values.firstOrNull()?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
                        }
                    attaches.add(
                        MaxAttachment.Video(
                            videoId = vidId,
                            url = embeddedUrl,
                            thumbUrl = obj.str("thumbnail") ?: obj.str("previewUrl") ?: obj.str("baseThumbUrl"),
                            durationSec = normalizeDurationSec(obj.longOrNull("duration")).coerceIn(1, 5),
                            width = obj.intOrNull("width") ?: 0,
                            height = obj.intOrNull("height") ?: 0,
                            isVideoNote = false,
                            hasSpoiler = obj.boolOrNull("spoiler") ?: false,
                            token = obj.str("token").orEmpty()
                        )
                    )
                }
                "FILE" -> {
                    attaches.add(
                        MaxAttachment.File(
                            fileId = obj.longOrNull("fileId") ?: obj.longOrNull("id") ?: 0L,
                            url = obj.str("url") ?: obj.str("downloadUrl"),
                            fileName = sanitizeUploadedFileName(obj.str("name") ?: "file"),
                            sizeBytes = obj.longOrNull("size") ?: 0L,
                            token = obj.str("token").orEmpty()
                        )
                    )
                }
                "STICKER" -> {
                    val lottie = obj.str("lottieUrl")
                        ?: obj.str("animationUrl")
                        ?: obj.str("tgsUrl")
                        ?: obj.str("animUrl")
                        ?: listOfNotNull(obj.str("url"), obj.str("baseUrl"), obj.str("mp4Url"), obj.str("webmUrl"))
                            .firstOrNull { cand ->
                                val low = cand.substringBefore("?").lowercase()
                                low.endsWith(".tgs") || low.endsWith(".json") || low.endsWith(".lottie") || low.contains("lottie")
                            }
                    val videoStickerUrl = obj.str("mp4Url")
                        ?: obj.str("webmUrl")
                        ?: obj.str("videoUrl")
                    val staticUrl = obj.str("webpUrl")
                        ?: obj.str("url")
                        ?: obj.str("baseUrl")
                        ?: obj.str("imageUrl")
                        ?: obj.str("staticUrl")
                        ?: obj.str("previewUrl")
                        ?: obj.str("thumbnailUrl")
                        ?: videoStickerUrl
                        ?: lottie
                    val lowStatic = staticUrl?.substringBefore("?")?.lowercase().orEmpty()
                    val animated = !lottie.isNullOrBlank() ||
                        !videoStickerUrl.isNullOrBlank() ||
                        (obj.boolOrNull("animated") == true) ||
                        (obj.boolOrNull("isAnimated") == true) ||
                        (obj.str("stickerType")?.uppercase() in setOf("LOTTIE", "TGS", "ANIMATED", "ANIMOJI", "GIF", "VIDEO")) ||
                        lowStatic.endsWith(".gif") ||
                        lowStatic.endsWith(".webp") ||
                        lowStatic.endsWith(".mp4") ||
                        lowStatic.endsWith(".webm")
                    attaches.add(
                        MaxAttachment.Sticker(
                            stickerId = obj.longOrNull("stickerId") ?: obj.longOrNull("id") ?: 0L,
                            url = staticUrl ?: videoStickerUrl,
                            emoji = obj.str("emoji").orEmpty(),
                            setId = obj.longOrNull("setId") ?: obj.longOrNull("stickerSetId") ?: 0L,
                            lottieUrl = lottie,
                            isAnimated = animated
                        )
                    )
                }
                "LOCATION" -> {
                    val lat = obj.doubleOrNull("latitude") ?: obj.doubleOrNull("lat") ?: 0.0
                    val lon = obj.doubleOrNull("longitude") ?: obj.doubleOrNull("lng") ?: 0.0
                    val livePeriod = obj.intOrNull("livePeriod")
                        ?: obj.intOrNull("livePeriodSec")
                        ?: obj.intOrNull("live_period")
                        ?: 0
                    val liveUntilRaw = obj.longOrNull("liveUntil")
                        ?: obj.longOrNull("liveExpiresAt")
                        ?: obj.longOrNull("liveExpiresAtSec")
                        ?: 0L
                    val liveExpiresSec = when {
                        liveUntilRaw > 10_000_000_000L -> liveUntilRaw / 1000L
                        liveUntilRaw > 0L -> liveUntilRaw
                        else -> 0L
                    }
                    val isLive = (obj.boolOrNull("isLive") == true) || (obj.boolOrNull("live") == true) || livePeriod > 0 || liveExpiresSec > 0L
                    val addr = obj.str("address") ?: obj.str("title") ?: ""
                    attaches.add(
                        MaxAttachment.Location(
                            latitude = lat,
                            longitude = lon,
                            isLive = isLive,
                            livePeriodSec = livePeriod,
                            liveExpiresAtSec = liveExpiresSec,
                            address = addr
                        )
                    )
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
                            durationSec = normalizeDurationSec(obj.longOrNull("duration"))
                        )
                    )
                }
                "POLL" -> {
                    val question = obj.str("title") ?: obj.str("question") ?: "Опрос"
                    val rawAnswers = obj.arr("answers") ?: obj.arr("options")
                    val rawOptions = rawAnswers?.mapIndexedNotNull { idx, aEl ->
                        val aObj = aEl.asObjOrNull()
                        if (aObj != null) {
                            val optText = aObj.str("text") ?: aObj.str("title") ?: return@mapIndexedNotNull null
                            val optId = aObj.intOrNull("answerId") ?: aObj.intOrNull("id") ?: idx
                            val votes = aObj.intOrNull("voteCount")
                                ?: aObj.intOrNull("voters")
                                ?: aObj.intOrNull("votes")
                                ?: aObj.intOrNull("count")
                                ?: 0
                            val chosen = aObj.boolOrNull("voted")
                                ?: aObj.boolOrNull("chosen")
                                ?: aObj.boolOrNull("isChosen")
                                ?: false
                            MaxPollOption(id = optId, text = optText, votes = votes, isChosen = chosen)
                        } else {
                            val textPrim = runCatching { aEl.jsonPrimitive.contentOrNull }.getOrNull()
                            if (!textPrim.isNullOrBlank()) MaxPollOption(id = idx, text = textPrim) else null
                        }
                    }.orEmpty()
                    val total = (obj.intOrNull("voters") ?: obj.intOrNull("totalVoters") ?: rawOptions.sumOf { it.votes }).coerceAtLeast(0)
                    val withPercent = rawOptions.map { opt ->
                        val pct = if (total > 0) ((opt.votes * 100) / total).coerceIn(0, 100) else 0
                        opt.copy(percent = pct)
                    }
                    // MAX poll settings bitmask:
                    // bit 0 (1) = multiple choice, bit 2 (4) = anonymous
                    val settingsFlags = obj.intOrNull("settings") ?: 0
                    val isMulti = obj.boolOrNull("multiple")
                        ?: obj.boolOrNull("allowMultiple")
                        ?: ((settingsFlags and 1) != 0)
                    val isAnon = obj.boolOrNull("anonymous")
                        ?: ((settingsFlags and 4) != 0)
                    val basePoll = MaxAttachment.Poll(
                        pollId = obj.longOrNull("pollId") ?: obj.longOrNull("id") ?: 0L,
                        question = question,
                        options = withPercent,
                        totalVoters = total,
                        isAnonymous = isAnon,
                        allowMultiple = isMulti,
                        isClosed = obj.boolOrNull("closed") ?: obj.boolOrNull("isClosed") ?: false
                    )
                    val stateObj = obj.obj("state")
                    attaches.add(if (stateObj != null) applyPollState(basePoll, stateObj) else basePoll)
                }
                "INLINE_KEYBOARD", "KEYBOARD", "BUTTONS" -> {
                    val attachCallbackId = obj.str("callbackId")
                        ?: obj.longOrNull("callbackId")?.toString()
                        ?: obj.obj("keyboard")?.str("callbackId")
                        ?: obj.obj("keyboard")?.longOrNull("callbackId")?.toString()
                        ?: ""
                    val keyboard = obj.obj("keyboard")?.arr("buttons")
                        ?: obj.arr("buttons")
                        ?: obj.arr("inline_keyboard")
                    if (keyboard != null) {
                        for (rowEl in keyboard) {
                            val rowArr = rowEl as? JsonArray ?: continue
                            val row = rowArr.mapNotNull { btnEl ->
                                val bObj = btnEl.asObjOrNull() ?: return@mapNotNull null
                                val text = bObj.str("text") ?: bObj.str("title") ?: return@mapNotNull null
                                val rawType = bObj.str("type")?.uppercase() ?: "CALLBACK"
                                val resolvedButtonCallbackId = bObj.str("callbackId")
                                    ?: bObj.longOrNull("callbackId")?.toString()
                                    ?: attachCallbackId
                                val webAppObj = bObj.obj("webApp") ?: bObj.obj("quickApp") ?: bObj.obj("app")
                                val resolvedUrl = bObj.str("url")
                                    ?: bObj.str("link")
                                    ?: bObj.str("webAppUrl")
                                    ?: bObj.str("appUrl")
                                    ?: webAppObj?.str("url")
                                    ?: ""
                                val resolvedPayload = bObj.str("payload")
                                    ?: bObj["payload"]?.let { el ->
                                        runCatching { el.jsonPrimitive.contentOrNull }.getOrNull() ?: el.toString()
                                    }
                                    ?: bObj.str("data")
                                    ?: bObj.str("callbackData")
                                    ?: bObj.str("callback")
                                    ?: bObj.str("id")
                                    ?: ""
                                val resolvedIntent = bObj.str("intent")?.uppercase()?.takeIf { it.isNotBlank() } ?: "DEFAULT"
                                val resolvedBotId = bObj.longOrNull("botId")
                                    ?: bObj.longOrNull("webAppId")
                                    ?: bObj.longOrNull("contactId")
                                    ?: bObj.longOrNull("appId")
                                    ?: bObj.longOrNull("userId")
                                    ?: webAppObj?.longOrNull("botId")
                                    ?: webAppObj?.longOrNull("id")
                                    ?: webAppObj?.longOrNull("contactId")
                                    ?: 0L
                                val urlStartApp = (
                                    resolvedUrl.substringAfter("?", "").substringBefore("#").split("&") +
                                        resolvedUrl.substringAfter("#", "").split("&")
                                    )
                                    .firstOrNull { p ->
                                        p.startsWith("startapp=", ignoreCase = true) ||
                                            p.startsWith("startApp=", ignoreCase = true) ||
                                            p.startsWith("start_param=", ignoreCase = true) ||
                                            p.startsWith("startParam=", ignoreCase = true) ||
                                            p.startsWith("start=", ignoreCase = true) ||
                                            p.startsWith("tgWebAppStartParam=", ignoreCase = true) ||
                                            p.startsWith("webAppStartParam=", ignoreCase = true)
                                    }
                                    ?.substringAfter("=")
                                    .orEmpty()
                                val isMaxStartAppLink = resolvedUrl.contains("max.ru/", ignoreCase = true) &&
                                    (resolvedUrl.contains("startapp", ignoreCase = true) ||
                                        resolvedUrl.contains("start=", ignoreCase = true) ||
                                        resolvedUrl.contains("/app", ignoreCase = true))
                                val normalizedType = when {
                                    rawType in setOf("WEB_APP", "WEBAPP", "OPEN_APP", "MINI_APP", "APP", "QUICK_APP") -> "WEB_APP"
                                    rawType == "CALLBACK" && webAppObj == null && bObj.str("webAppUrl") == null && !isMaxStartAppLink -> "CALLBACK"
                                    bObj.str("webAppUrl") != null || webAppObj != null || isMaxStartAppLink -> "WEB_APP"
                                    resolvedBotId > 0L && resolvedPayload.isBlank() -> "WEB_APP"
                                    rawType in setOf("URL", "LINK") -> "URL"
                                    resolvedUrl.isNotBlank() && resolvedPayload.isBlank() -> "URL"
                                    else -> rawType
                                }
                                val explicitStartParam = bObj.str("startParam")
                                    ?: bObj.str("startApp")
                                    ?: bObj.str("startapp")
                                    ?: bObj.str("start_param")
                                    ?: bObj.str("appParam")
                                    ?: bObj.str("webAppStartParam")
                                    ?: bObj.str("start")
                                    ?: webAppObj?.str("startParam")
                                    ?: webAppObj?.str("startApp")
                                    ?: webAppObj?.str("startapp")
                                    ?: webAppObj?.str("payload")
                                    ?: urlStartApp
                                val resolvedStartParam = explicitStartParam.ifBlank {
                                    if (normalizedType == "WEB_APP" && resolvedPayload.isNotBlank()) resolvedPayload else ""
                                }
                                MaxInlineButton(
                                    text = text,
                                    type = normalizedType,
                                    payload = resolvedPayload,
                                    url = resolvedUrl,
                                    botId = resolvedBotId,
                                    startParam = resolvedStartParam,
                                    intent = resolvedIntent,
                                    callbackId = resolvedButtonCallbackId
                                )
                            }
                            if (row.isNotEmpty()) buttonRows.add(row)
                        }
                    }
                }
                "SHARE" -> {
                    val shareImg = obj.obj("image")
                    val imgUrl = shareImg?.str("baseUrl") ?: shareImg?.str("url") ?: obj.str("imageUrl")
                    if (!imgUrl.isNullOrBlank()) {
                        attaches.add(
                            MaxAttachment.Photo(
                                url = imgUrl,
                                photoToken = shareImg?.str("photoToken").orEmpty(),
                                width = shareImg?.intOrNull("width") ?: 0,
                                height = shareImg?.intOrNull("height") ?: 0
                            )
                        )
                    }
                }
                "REPLY_KEYBOARD" -> {
                    val replyCallbackId = obj.str("callbackId")
                        ?: obj.longOrNull("callbackId")?.toString()
                        ?: obj.obj("keyboard")?.str("callbackId")
                        ?: obj.obj("keyboard")?.longOrNull("callbackId")?.toString()
                        ?: ""
                    val rows = obj.arr("buttons") ?: obj.obj("keyboard")?.arr("buttons")
                    if (rows != null) {
                        for (rowEl in rows) {
                            val rowArr = rowEl as? JsonArray ?: continue
                            val row = rowArr.mapNotNull { btnEl ->
                                val bObj = btnEl.asObjOrNull() ?: return@mapNotNull null
                                val text = bObj.str("text") ?: bObj.str("title") ?: return@mapNotNull null
                                MaxInlineButton(
                                    text = text,
                                    type = bObj.str("type")?.uppercase() ?: "CALLBACK",
                                    payload = bObj.str("payload") ?: text,
                                    url = bObj.str("url").orEmpty(),
                                    callbackId = bObj.str("callbackId")
                                        ?: bObj.longOrNull("callbackId")?.toString()
                                        ?: replyCallbackId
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

    /**
     * Strips broken MAX Content-Disposition artifacts like `"report.pdf"; filename*=UTF-8''report.pdf`.
     */
    fun sanitizeUploadedFileName(raw: String): String {
        var name = raw.trim()
        val rfcIdx = name.indexOf("; filename*=", ignoreCase = true)
        if (rfcIdx > 0) {
            name = name.substring(0, rfcIdx).trim()
        }
        val semiIdx = name.indexOf("; filename=", ignoreCase = true)
        if (semiIdx > 0) {
            name = name.substring(0, semiIdx).trim()
        }
        if (name.length >= 2 && name.startsWith("\"") && name.endsWith("\"")) {
            name = name.substring(1, name.length - 1).trim()
        }
        return name.ifBlank { "file" }
    }

    private fun extractShareTextFromAttaches(arr: JsonArray?): String {
        if (arr == null) return ""
        for (el in arr) {
            val obj = el.asObjOrNull() ?: continue
            val type = (obj.str("_type") ?: obj.str("type"))?.uppercase().orEmpty()
            if (type == "SHARE") {
                val title = obj.str("title").orEmpty().trim()
                val body = (obj.str("text") ?: obj.str("description")).orEmpty().trim()
                val url = obj.str("url").orEmpty().trim()
                val parts = listOf(title, body, url).filter { it.isNotBlank() }.distinct()
                if (parts.isNotEmpty()) return parts.joinToString("\n")
            }
        }
        return ""
    }

    private fun extractFallbackTextFromAttaches(
        arr: JsonArray?,
        usersById: Map<Long, MaxUser>,
        actorName: String = "",
        isActorMe: Boolean = false
    ): String {
        if (arr == null) return ""
        val actorPrefix = when {
            isActorMe -> "Вы"
            actorName.isNotBlank() && actorName != "Пользователь" -> actorName
            else -> ""
        }
        fun withActor(verbMe: String, verbOther: String): String = when {
            isActorMe -> "Вы $verbMe"
            actorPrefix.isNotBlank() -> "$actorPrefix $verbOther"
            else -> verbOther.replaceFirstChar { it.uppercase() }
        }
        val parts = mutableListOf<String>()
        for (el in arr) {
            val obj = el.asObjOrNull() ?: continue
            val type = (obj.str("_type") ?: obj.str("type"))?.uppercase().orEmpty()
            when (type) {
                "CONTROL" -> {
                    val event = (obj.str("event") ?: obj.str("controlType") ?: "").uppercase()
                    val title = obj.str("title").orEmpty().trim()
                    val uid = obj.longOrNull("userId")
                        ?: obj.arr("userIds")?.firstOrNull()?.let { runCatching { it.jsonPrimitive.longOrNull }.getOrNull() }
                        ?: 0L
                    val targetName = usersById[uid]?.fullName?.takeIf { it.isNotBlank() }
                    val controlText = when (event) {
                        "NEW", "CREATE", "CHAT_CREATED" ->
                            if (title.isNotBlank()) withActor("создали чат «$title»", "создал(а) чат «$title»")
                            else withActor("создали чат", "создал(а) чат")
                        "ADD" ->
                            if (targetName != null) withActor("добавили $targetName", "добавил(а) $targetName")
                            else withActor("добавили участника", "добавил(а) участника")
                        "REMOVE" ->
                            if (targetName != null) withActor("удалили $targetName", "удалил(а) $targetName")
                            else withActor("удалили участника", "удалил(а) участника")
                        "LEAVE" -> withActor("покинули чат", "покинул(а) чат")
                        "JOIN_BY_LINK", "JOIN" -> withActor("присоединились по ссылке", "присоединился(лась) по ссылке")
                        "TITLE" ->
                            if (title.isNotBlank()) withActor("изменили название на «$title»", "изменил(а) название на «$title»")
                            else withActor("изменили название чата", "изменил(а) название чата")
                        "ICON", "PHOTO" -> withActor("обновили фото чата", "обновил(а) фото чата")
                        "PIN_MESSAGE", "PIN" -> withActor("закрепили сообщение", "закрепил(а) сообщение")
                        "UNPIN_MESSAGE", "UNPIN" -> withActor("открепили сообщение", "открепил(а) сообщение")
                        "HELLO", "SYSTEM" -> obj.str("message") ?: obj.str("text") ?: "Системное сообщение"
                        "CALL" -> "Звонок в чате"
                        else -> obj.str("message") ?: obj.str("text") ?: title.ifBlank { "Событие чата" }
                    }
                    parts.add(controlText)
                }
                "SHARE" -> {
                    val title = obj.str("title").orEmpty().trim()
                    val body = (obj.str("text") ?: obj.str("description")).orEmpty().trim()
                    val url = obj.str("url").orEmpty().trim()
                    val line = listOf(title, body, url).filter { it.isNotBlank() }.distinct().joinToString("\n")
                    if (line.isNotBlank()) parts.add(line)
                }
                "PRESENT", "GIFT" -> {
                    val title = obj.str("title") ?: obj.str("name") ?: ""
                    parts.add(if (title.isNotBlank()) "🎁 Подарок: $title" else "🎁 Подарок")
                }
                "STORY", "MOMENT" -> {
                    val caption = obj.str("text") ?: obj.str("caption") ?: ""
                    parts.add(if (caption.isNotBlank()) "✨ История: $caption" else "✨ История")
                }
                "VIDEO_CONFERENCE", "GROUP_CALL", "CALL_CONFERENCE" -> {
                    val url = obj.str("joinLink") ?: obj.str("url") ?: ""
                    parts.add(if (url.isNotBlank()) "📹 Групповой звонок\n$url" else "📹 Групповой звонок")
                }
                "WIDGET", "APP", "MINI_APP", "WEB_APP" -> {
                    val title = obj.str("title") ?: obj.str("name") ?: "Мини-приложение"
                    val url = obj.str("url") ?: obj.str("appUrl") ?: ""
                    parts.add(if (url.isNotBlank()) "🧩 $title\n$url" else "🧩 $title")
                }
                "INLINE_KEYBOARD", "KEYBOARD", "BUTTONS", "REPLY_KEYBOARD" -> {
                    // Handled separately
                }
                else -> {
                    val title = obj.str("title") ?: obj.str("name") ?: obj.str("text") ?: obj.str("description") ?: ""
                    val url = obj.str("url") ?: obj.str("link") ?: ""
                    val combined = listOf(title.trim(), url.trim()).filter { it.isNotBlank() }.joinToString("\n")
                    if (combined.isNotBlank()) {
                        parts.add(combined)
                    } else if (type.isNotBlank()) {
                        parts.add("Вложение ($type)")
                    }
                }
            }
        }
        return parts.joinToString("\n")
    }

    fun applyPollState(poll: MaxAttachment.Poll, stateObj: JsonObject): MaxAttachment.Poll {
        val resultArr = stateObj.arr("result") ?: stateObj.arr("results") ?: stateObj.arr("answers")
        val statsByAnswerId = HashMap<Int, Triple<Int, Int?, Boolean>>()
        resultArr?.forEach { el ->
            val rObj = el.asObjOrNull() ?: return@forEach
            val answerId = rObj.intOrNull("answerId") ?: rObj.intOrNull("id") ?: return@forEach
            val voteCount = rObj.intOrNull("voteCount")
                ?: rObj.intOrNull("votes")
                ?: rObj.intOrNull("count")
                ?: 0
            val rawRate = rObj.doubleOrNull("rate")
            val ratePct = when {
                rawRate == null -> null
                rawRate in 0.0..1.0 && voteCount > 0 && rawRate < 1.0 -> (rawRate * 100.0).toInt().coerceIn(0, 100)
                else -> rawRate.toInt().coerceIn(0, 100)
            }
            val optionsFlags = rObj.intOrNull("options") ?: 0
            val isMine = rObj.boolOrNull("voted")
                ?: rObj.boolOrNull("mine")
                ?: rObj.boolOrNull("chosen")
                ?: ((optionsFlags and 1) != 0)
            statsByAnswerId[answerId] = Triple(voteCount.coerceAtLeast(0), ratePct, isMine)
        }
        val stateTotal = stateObj.intOrNull("total")
            ?: stateObj.intOrNull("voters")
            ?: stateObj.intOrNull("totalVoters")
            ?: statsByAnswerId.values.sumOf { it.first }
        val total = stateTotal.coerceAtLeast(0)
        val updatedOptions = poll.options.map { opt ->
            val stat = statsByAnswerId[opt.id]
            val votes = stat?.first ?: 0
            val pct = stat?.second ?: if (total > 0) ((votes * 100) / total).coerceIn(0, 100) else 0
            val chosen = stat?.third ?: false
            opt.copy(votes = votes, percent = pct, isChosen = chosen)
        }
        val isClosed = stateObj.boolOrNull("closed")
            ?: stateObj.boolOrNull("isClosed")
            ?: poll.isClosed
        return poll.copy(
            options = updatedOptions,
            totalVoters = total,
            isClosed = isClosed
        )
    }

    fun parseReactions(
        obj: JsonObject?,
        previousChosenEmojis: Set<String> = emptySet()
    ): List<MaxReaction> {
        if (obj == null) return emptyList()
        val info = obj.obj("reactionInfo") ?: obj
        val hasYourField = info.containsKey("yourReaction")
        val chosenId = info.obj("yourReaction")?.str("id") ?: info.str("yourReaction")
        val counters = info.arr("counters") ?: info.arr("reactions") ?: return emptyList()
        return counters.mapNotNull { el ->
            val cObj = el.asObjOrNull() ?: return@mapNotNull null
            val emoji = cObj.obj("reaction")?.str("id")
                ?: cObj.str("reaction")
                ?: cObj.str("id")
                ?: return@mapNotNull null
            val count = cObj.intOrNull("count") ?: 0
            if (count <= 0) return@mapNotNull null
            val isChosen = if (hasYourField) {
                !chosenId.isNullOrBlank() && emoji == chosenId
            } else {
                emoji in previousChosenEmojis
            }
            MaxReaction(
                emoji = emoji,
                count = count,
                isChosen = isChosen
            )
        }
    }

    fun parseFolder(obj: JsonObject): MaxFolder? {
        val id = obj.str("id") ?: return null
        val title = obj.str("title") ?: ""
        val favIds = obj.arr("favorites")?.mapNotNull { el ->
            runCatching { el.jsonPrimitive.longOrNull ?: el.jsonPrimitive.contentOrNull?.toLongOrNull() }.getOrNull()
        }.orEmpty()
        return MaxFolder(
            id = id,
            title = title,
            includeGroups = obj.boolOrNull("includeGroups") ?: true,
            includeChannels = obj.boolOrNull("includeChannels") ?: true,
            includeContacts = obj.boolOrNull("includeContacts") ?: true,
            includeBots = obj.boolOrNull("includeBots") ?: true,
            favoriteChatIds = favIds
        )
    }

    fun parseStory(
        obj: JsonObject,
        usersById: Map<Long, MaxUser>,
        fallbackAuthorId: Long = 0L,
        fallbackOwnerType: Int = 0
    ): MaxStory? {
        val id = obj.longOrNull("id")
            ?: obj.longOrNull("storyId")
            ?: obj.longOrNull("momentId")
            ?: obj.str("id")?.toLongOrNull()
            ?: obj.str("storyId")?.toLongOrNull()
            ?: return null
        val ownerObj = obj.obj("owner")
        val ownerType = ownerObj?.intOrNull("type") ?: fallbackOwnerType
        val authorId = ownerObj?.longOrNull("ownerId")
            ?: obj.longOrNull("authorId")
            ?: obj.longOrNull("ownerId")
            ?: obj.longOrNull("sender")
            ?: obj.longOrNull("userId")
            ?: obj.longOrNull("contactId")
            ?: obj.obj("author")?.longOrNull("id")
            ?: fallbackAuthorId
        val author = usersById[authorId]
        val firstAttach = obj.arr("attaches")?.firstOrNull()?.asObjOrNull()
            ?: obj.arr("attachments")?.firstOrNull()?.asObjOrNull()
            ?: obj.obj("attach")
        val mediaObj = obj.obj("media")
        val photoObj = obj.obj("photo")
            ?: obj.obj("image")
            ?: mediaObj?.obj("photo")
            ?: firstAttach?.obj("photo")
        val videoObj = obj.obj("video")
            ?: mediaObj?.obj("video")
            ?: firstAttach?.obj("video")
        val mediaType = (mediaObj?.str("_type") ?: mediaObj?.str("type") ?: "").uppercase()
        val mediaFromPayloadObj = when (mediaType) {
            "PHOTO" -> mediaObj?.str("photoUrl")
                ?: mediaObj?.str("baseUrl")
                ?: mediaObj?.str("baseRawUrl")
                ?: mediaObj?.str("originalUrl")
                ?: mediaObj?.str("fullUrl")
                ?: mediaObj?.str("url")
                ?: mediaObj?.str("previewUrl")
            "VIDEO" -> mediaObj?.str("mp4Url")
                ?: mediaObj?.str("videoUrl")
                ?: mediaObj?.str("MP4_1080")
                ?: mediaObj?.str("MP4_720")
                ?: mediaObj?.str("MP4_480")
                ?: mediaObj?.str("MP4_360")
                ?: mediaObj?.str("hls")
                ?: mediaObj?.str("baseUrl")
                ?: mediaObj?.str("url")
                ?: mediaObj?.str("thumbnail")
            else -> mediaObj?.str("photoUrl")
                ?: mediaObj?.str("mp4Url")
                ?: mediaObj?.str("videoUrl")
                ?: mediaObj?.str("MP4_1080")
                ?: mediaObj?.str("MP4_720")
                ?: mediaObj?.str("baseUrl")
                ?: mediaObj?.str("baseRawUrl")
                ?: mediaObj?.str("url")
                ?: mediaObj?.str("previewUrl")
        }
        val mediaUrl = mediaFromPayloadObj
            ?: obj.str("url")
            ?: obj.str("mediaUrl")
            ?: obj.str("photoUrl")
            ?: obj.str("imageUrl")
            ?: obj.str("baseUrl")
            ?: obj.str("baseRawUrl")
            ?: obj.str("mp4Url")
            ?: obj.str("hls")
            ?: photoObj?.str("baseUrl")
            ?: photoObj?.str("baseRawUrl")
            ?: photoObj?.str("originalUrl")
            ?: photoObj?.str("url")
            ?: videoObj?.str("mp4Url")
            ?: videoObj?.str("videoUrl")
            ?: videoObj?.str("MP4_1080")
            ?: videoObj?.str("MP4_720")
            ?: videoObj?.str("url")
            ?: videoObj?.str("externalUrl")
            ?: videoObj?.str("hls")
            ?: firstAttach?.str("mp4Url")
            ?: firstAttach?.str("baseUrl")
            ?: firstAttach?.str("baseRawUrl")
            ?: firstAttach?.str("url")
            ?: firstAttach?.str("previewUrl")
        val attachType = (firstAttach?.str("_type") ?: firstAttach?.str("type") ?: obj.str("type") ?: "").uppercase()
        val isVideo = obj.boolOrNull("isVideo")
            ?: (mediaType == "VIDEO" || videoObj != null || attachType == "VIDEO" || attachType == "STORY_VIDEO")
        val authorName = obj.str("authorName")
            ?: obj.obj("author")?.str("name")
            ?: author?.fullName
            ?: "История"
        val authorAvatar = obj.str("authorAvatarUrl")
            ?: obj.obj("author")?.str("baseUrl")
            ?: author?.avatarUrl
        val rawTime = obj.longOrNull("time")
            ?: obj.longOrNull("createdAt")
            ?: obj.longOrNull("createTime")
            ?: obj.longOrNull("updateTime")
            ?: obj.longOrNull("date")
            ?: (platformEpochMillis() / 1000L)
        val statObj = obj.obj("stats") ?: obj.obj("stat") ?: obj.obj("storyStats") ?: obj.obj("counters")
        val reactionInfoObj = obj.obj("reactionInfo")
            ?: statObj?.obj("reactionInfo")
            ?: obj.obj("reactions")
        val reactionCountersSum = (reactionInfoObj?.arr("counters") ?: obj.arr("reactionCounters") ?: statObj?.arr("reactionCounters"))
            ?.sumOf { el -> el.asObjOrNull()?.intOrNull("count") ?: 0 } ?: 0
        val parsedViewsCount = obj.intOrNull("viewsCount")
            ?: obj.intOrNull("views")
            ?: obj.intOrNull("viewCount")
            ?: obj.intOrNull("viewersCount")
            ?: statObj?.intOrNull("viewsCount")
            ?: statObj?.intOrNull("views")
            ?: statObj?.intOrNull("viewCount")
            ?: statObj?.intOrNull("viewersCount")
            ?: statObj?.intOrNull("totalViews")
            ?: obj.arr("viewers")?.size
            ?: 0
        val parsedReactionsCount = obj.intOrNull("reactionsCount")
            ?: obj.intOrNull("reactionCount")
            ?: obj.intOrNull("likesCount")
            ?: statObj?.intOrNull("reactionsCount")
            ?: statObj?.intOrNull("reactions")
            ?: statObj?.intOrNull("reactionCount")
            ?: statObj?.intOrNull("likesCount")
            ?: reactionInfoObj?.intOrNull("totalCount")
            ?: reactionInfoObj?.intOrNull("count")
            ?: reactionCountersSum
        val parsedMyReaction = reactionInfoObj?.str("yourReaction")
            ?: reactionInfoObj?.obj("yourReaction")?.str("id")
            ?: obj.str("yourReaction")
            ?: obj.obj("myReaction")?.str("id")
            ?: obj.str("myReaction")
            ?: ""
        val createdAtNormalized = normalizeTimestampSec(rawTime)
        val rawExpiration = obj.longOrNull("expireTime")
            ?: obj.longOrNull("expiresAt")
            ?: obj.longOrNull("expireDate")
            ?: obj.longOrNull("expirationTime")
            ?: obj.longOrNull("expiration")
            ?: obj.longOrNull("ttl")
        val parsedExpiresAtSec = when {
            rawExpiration == null || rawExpiration <= 0L -> createdAtNormalized + 86_400L
            // Relative TTL in milliseconds (e.g. 86400000)
            rawExpiration in 60_000L..604_800_000L -> createdAtNormalized + (rawExpiration / 1000L)
            // Relative TTL in seconds (e.g. 86400)
            rawExpiration in 60L..604_800L -> createdAtNormalized + rawExpiration
            // Absolute epoch seconds or milliseconds
            else -> normalizeTimestampSec(rawExpiration)
        }
        return MaxStory(
            id = id,
            chatId = obj.longOrNull("chatId") ?: authorId,
            authorId = authorId,
            authorName = authorName,
            authorAvatarUrl = authorAvatar,
            mediaUrl = mediaUrl,
            isVideo = isVideo,
            caption = obj.str("caption") ?: obj.str("text") ?: obj.str("description").orEmpty(),
            createdAtSec = createdAtNormalized,
            expiresAtSec = parsedExpiresAtSec,
            isViewed = obj.boolOrNull("viewed") ?: obj.boolOrNull("isViewed") ?: obj.boolOrNull("seen") ?: false,
            isPublishedToServer = true,
            ownerType = ownerType,
            viewsCount = parsedViewsCount.coerceAtLeast(0),
            reactionsCount = parsedReactionsCount.coerceAtLeast(0),
            myReaction = parsedMyReaction
        )
    }

    fun extractStoriesFromContainer(payload: JsonObject, usersById: Map<Long, MaxUser>): List<MaxStory> {
        val result = mutableListOf<MaxStory>()
        fun collectList(arr: JsonArray?, fallbackAuthorId: Long = 0L, fallbackOwnerType: Int = 0) {
            arr?.forEach { el ->
                val o = el.asObjOrNull() ?: return@forEach
                val ownerObj = o.obj("owner")
                val nestedOwnerType = ownerObj?.intOrNull("type") ?: fallbackOwnerType
                val nestedAuthor = ownerObj?.longOrNull("ownerId")
                    ?: o.longOrNull("authorId")
                    ?: o.longOrNull("ownerId")
                    ?: o.longOrNull("userId")
                    ?: o.longOrNull("contactId")
                    ?: fallbackAuthorId
                parseStory(o, usersById, nestedAuthor, nestedOwnerType)?.let { result.add(it) }
                collectList(o.arr("stories"), nestedAuthor, nestedOwnerType)
                collectList(o.arr("items"), nestedAuthor, nestedOwnerType)
                collectList(o.arr("moments"), nestedAuthor, nestedOwnerType)
            }
        }
        // Official MAX STORIES_GET_BY_OWNER (210) peerStories structure
        payload.arr("peerStories")?.forEach { el ->
            val peerObj = el.asObjOrNull() ?: return@forEach
            val ownerObj = peerObj.obj("owner")
            val ownerId = ownerObj?.longOrNull("ownerId") ?: peerObj.longOrNull("ownerId") ?: 0L
            val ownerType = ownerObj?.intOrNull("type") ?: 0
            collectList(peerObj.arr("stories"), ownerId, ownerType)
        }
        payload.obj("story")?.let { parseStory(it, usersById)?.let { s -> result.add(s) } }
        payload.obj("activeStory")?.let { parseStory(it, usersById)?.let { s -> result.add(s) } }
        payload.obj("lastStory")?.let { parseStory(it, usersById)?.let { s -> result.add(s) } }
        collectList(payload.arr("stories"))
        collectList(payload.arr("storyFeeds"))
        collectList(payload.arr("feeds"))
        collectList(payload.arr("feed"))
        collectList(payload.arr("moments"))
        collectList(payload.arr("statuses"))
        collectList(payload.arr("contactStories"))
        collectList(payload.arr("userStories"))
        collectList(payload.arr("items"))
        payload.arr("contacts")?.forEach { el ->
            val c = el.asObjOrNull() ?: return@forEach
            val uid = c.longOrNull("id") ?: 0L
            c.obj("story")?.let { parseStory(it, usersById, uid)?.let { s -> result.add(s) } }
            c.obj("activeStory")?.let { parseStory(it, usersById, uid)?.let { s -> result.add(s) } }
            c.obj("lastStory")?.let { parseStory(it, usersById, uid)?.let { s -> result.add(s) } }
            collectList(c.arr("stories"), uid)
        }
        payload.arr("chats")?.forEach { el ->
            val ch = el.asObjOrNull() ?: return@forEach
            val cid = ch.longOrNull("id") ?: 0L
            ch.obj("story")?.let { parseStory(it, usersById, cid)?.let { s -> result.add(s) } }
            ch.obj("activeStory")?.let { parseStory(it, usersById, cid)?.let { s -> result.add(s) } }
            collectList(ch.arr("stories"), cid)
        }
        return result
    }

    fun parseSession(obj: JsonObject, index: Int = 0): MaxSession? {
        val rawClient = obj.str("client")
            ?: obj.str("deviceName")
            ?: obj.str("name")
            ?: obj.str("deviceModel")
            ?: obj.str("appName")
            ?: obj.str("application")
            ?: obj.str("device")
            ?: ""
        val rawInfo = obj.str("info")
            ?: obj.str("osVersion")
            ?: obj.str("os")
            ?: obj.str("platform")
            ?: obj.str("appVersion")
            ?: obj.str("version")
            ?: ""
        val loc = obj.str("location")
            ?: obj.str("country")
            ?: obj.str("city")
            ?: obj.str("region")
            ?: ""
        val ip = obj.str("ip")
            ?: obj.str("ipAddress")
            ?: obj.str("host")
            ?: ""
        val activeTs = obj.longOrNull("time")
            ?: obj.longOrNull("lastActivityTime")
            ?: obj.longOrNull("lastActive")
            ?: obj.longOrNull("lastActiveTime")
            ?: obj.longOrNull("timestamp")
            ?: 0L
        val isCurrent = obj.boolOrNull("current")
            ?: obj.boolOrNull("isCurrent")
            ?: obj.boolOrNull("active")
            ?: false

        if (rawClient.isBlank() && rawInfo.isBlank() && loc.isBlank() && ip.isBlank() && activeTs == 0L) {
            return null
        }

        val clientName = rawClient.ifBlank {
            rawInfo.ifBlank { "MAX App / Web" }
        }
        val osInfo = if (rawInfo.equals(clientName, ignoreCase = true)) "" else rawInfo

        // MAX SESSIONS_INFO (opcode 96) frequently omits a numeric "id" field and identifies
        // sessions via client/info/time. Never drop valid sessions when "id" is absent.
        val id = obj.longOrNull("id")
            ?: obj.longOrNull("sessionId")
            ?: obj.longOrNull("tokenId")
            ?: obj.str("id")?.toLongOrNull()
            ?: obj.str("sessionId")?.toLongOrNull()
            ?: obj.str("deviceId")?.hashCode()?.toLong()
            ?: obj.str("hash")?.hashCode()?.toLong()
            ?: obj.str("id")?.hashCode()?.toLong()
            ?: activeTs.takeIf { it > 0L }?.let { (it xor (clientName.hashCode().toLong() shl 16)) }
            ?: "$clientName|$osInfo|$loc|$ip|$index".hashCode().toLong().let { if (it == 0L) (index + 1).toLong() else it }

        return MaxSession(
            id = id,
            clientName = clientName,
            info = osInfo,
            location = loc,
            ip = ip,
            lastActiveSec = normalizeTimestampSec(activeTs),
            isCurrent = isCurrent
        )
    }

    fun normalizePhoneDigits(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.length == 11 && digits.startsWith("8") -> "7" + digits.drop(1)
            digits.length == 10 && digits.startsWith("9") -> "7$digits"
            else -> digits
        }
    }

    fun normalizePhoneLookupCandidates(rawPhone: String): List<String> {
        val digits = rawPhone.filter { it.isDigit() }
        if (digits.length < 7) return emptyList()
        return buildList {
            when {
                digits.length == 11 && (digits.startsWith("8") || digits.startsWith("7")) -> {
                    val ru7 = "7" + digits.drop(1)
                    add("+$ru7")
                    add(ru7)
                    add("8" + ru7.drop(1))
                }
                digits.length == 10 && digits.startsWith("9") -> {
                    val ru7 = "7$digits"
                    add("+$ru7")
                    add(ru7)
                    add("8$digits")
                }
                else -> {
                    add("+$digits")
                    add(digits)
                }
            }
        }.distinct()
    }

    fun phoneMatchesQuery(userPhone: String, rawQuery: String): Boolean {
        if (userPhone.isBlank()) return false
        val qTrim = rawQuery.trim()
        if (qTrim.isEmpty()) return false
        if (userPhone.contains(qTrim, ignoreCase = true)) return true
        val qDigits = qTrim.filter { it.isDigit() }
        if (qDigits.length < 4) return false
        val uDigits = userPhone.filter { it.isDigit() }
        if (uDigits.isEmpty()) return false
        val qNorm = normalizePhoneDigits(qTrim)
        val uNorm = normalizePhoneDigits(userPhone)
        if (qNorm.length >= 10 && uNorm.length >= 10) {
            if (uNorm == qNorm || uNorm.takeLast(10) == qNorm.takeLast(10)) return true
        }
        return uNorm.contains(qDigits) || uDigits.contains(qDigits)
    }

    fun extractExactJoinHash(rawUrl: String): String? {
        val cleaned = stripMaxDomainAndQuery(rawUrl)
        if (cleaned.isEmpty()) return null
        return when {
            cleaned.startsWith("join/", ignoreCase = true) -> {
                cleaned.substringAfter("join/", "").substringBefore("/").trim().takeIf { it.isNotEmpty() }
            }
            cleaned.startsWith("+") -> {
                cleaned.drop(1).substringBefore("/").trim().takeIf { it.isNotEmpty() }
            }
            else -> null
        }
    }

    private fun stripMaxDomainAndQuery(rawUrl: String): String {
        val t = rawUrl.trim()
        if (t.isEmpty()) return ""
        val lower = t.lowercase()
        val afterHost = when {
            lower.startsWith("https://max.ru/") -> t.substringAfter("max.ru/")
            lower.startsWith("http://max.ru/") -> t.substringAfter("max.ru/")
            lower.startsWith("https://www.max.ru/") -> t.substringAfter("www.max.ru/")
            lower.startsWith("http://www.max.ru/") -> t.substringAfter("www.max.ru/")
            lower.startsWith("https://web.max.ru/") -> t.substringAfter("web.max.ru/")
            lower.startsWith("http://web.max.ru/") -> t.substringAfter("web.max.ru/")
            lower.startsWith("https://m.max.ru/") -> t.substringAfter("m.max.ru/")
            lower.startsWith("http://m.max.ru/") -> t.substringAfter("m.max.ru/")
            lower.startsWith("https://app.max.ru/") -> t.substringAfter("app.max.ru/")
            lower.startsWith("http://app.max.ru/") -> t.substringAfter("app.max.ru/")
            lower.startsWith("https://oneme.ru/") -> t.substringAfter("oneme.ru/")
            lower.startsWith("http://oneme.ru/") -> t.substringAfter("oneme.ru/")
            lower.startsWith("https://www.oneme.ru/") -> t.substringAfter("www.oneme.ru/")
            lower.startsWith("http://www.oneme.ru/") -> t.substringAfter("www.oneme.ru/")
            lower.startsWith("max.ru/") -> t.substringAfter("max.ru/")
            lower.startsWith("www.max.ru/") -> t.substringAfter("www.max.ru/")
            lower.startsWith("oneme.ru/") -> t.substringAfter("oneme.ru/")
            lower.startsWith("max://") -> t.substringAfter("max://")
            lower.startsWith("oneme://") -> t.substringAfter("oneme://")
            lower.startsWith("flux://") -> t.substringAfter("flux://")
            else -> t
        }
        return afterHost.trimStart('/').substringBefore("?").substringBefore("#").trimEnd('/').trim()
    }

    /**
     * Extracts the exact public username/channel/bot slug from a MAX URL or handle.
     * Never returns bare routing prefixes like "join", "c", "channel", "bot", "app", or "s".
     * For invite links (max.ru/join/<hash> or max.ru/+<hash>), returns empty string so they are
     * matched exclusively via [extractExactJoinHash] and never collide with unrelated chats.
     */
    fun extractExactLinkSlug(rawUrl: String): String {
        val cleaned = stripMaxDomainAndQuery(rawUrl)
        if (cleaned.isEmpty()) return ""
        if (cleaned.startsWith("join/", ignoreCase = true) ||
            cleaned.equals("join", ignoreCase = true) ||
            cleaned.startsWith("+")
        ) {
            return ""
        }
        val segments = cleaned.split("/").filter { it.isNotBlank() }
        if (segments.isEmpty()) return ""
        val first = segments[0].removePrefix("@")
        val routingPrefixes = setOf("c", "channel", "bot", "app", "s", "chat", "u", "user", "id")
        return if (first.lowercase() in routingPrefixes) {
            segments.getOrNull(1)?.removePrefix("@").orEmpty().trim()
        } else {
            first.trim()
        }
    }

    /**
     * Returns true when a PUBLIC_SEARCH / LINK_INFO item represents a flat User/Contact/Bot object
     * rather than a Chat/Channel/Group container.
     */
    fun isSearchItemUserOrBot(obj: JsonObject): Boolean {
        val typeUpper = obj.str("type")?.uppercase().orEmpty()
        if (typeUpper in setOf("CONTACT", "USER", "BOT")) return true
        if (typeUpper in setOf("CHANNEL", "CHAT", "GROUP", "DIALOG", "SAVED")) return false
        val options = obj.arr("options")?.mapNotNull {
            runCatching { it.jsonPrimitive.contentOrNull }.getOrNull()?.uppercase()
        }?.toSet().orEmpty()
        if ("BOT" in options || "CONTACT" in options) return true
        return obj.str("firstName") != null ||
            obj.arr("names") != null ||
            obj.str("phone") != null ||
            obj.obj("botInfo") != null
    }
}

