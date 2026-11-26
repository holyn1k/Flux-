package com.flux.shared.max

import kotlinx.serialization.Serializable

enum class MaxConnectionStatus {
    CONNECTING,
    SYNCING,
    READY,
    RECONNECTING
}

sealed interface MaxAuthStage {
    data object Loading : MaxAuthStage
    data object WaitPhoneNumber : MaxAuthStage
    data class WaitSmsCode(
        val phone: String,
        val verifyToken: String,
        val codeLength: Int = 6,
        val timeoutSeconds: Int = 60,
        val attemptMillis: Long = 0L
    ) : MaxAuthStage
    data class WaitQrCode(
        val qrLink: String,
        val trackId: String,
        val pollingIntervalMs: Long = 3000L,
        val expiresAtMillis: Long = 0L
    ) : MaxAuthStage
    data class WaitTwoFactor(
        val hint: String = "",
        val trackId: String = ""
    ) : MaxAuthStage
    data class WaitRegistration(
        val token: String = ""
    ) : MaxAuthStage
    data object Ready : MaxAuthStage
}

@Serializable
enum class MaxChatKind {
    DIALOG,
    GROUP,
    CHANNEL,
    BOT,
    SAVED
}

@Serializable
data class MaxUser(
    val id: Long,
    val firstName: String,
    val lastName: String = "",
    val username: String = "",
    val phone: String = "",
    val bio: String = "",
    val avatarUrl: String? = null,
    val photoUrls: List<String> = emptyList(),
    val isOnline: Boolean = false,
    val lastSeenSeconds: Long = 0L,
    val isBot: Boolean = false,
    val isContact: Boolean = false,
    val isBlocked: Boolean = false,
    val isVerified: Boolean = false,
    val birthDay: Int = 0,
    val birthMonth: Int = 0,
    val birthYear: Int = 0,
    val webAppUrl: String? = null
) {
    val fullName: String
        get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ").ifBlank {
            username.ifBlank { "Пользователь #$id" }
        }

    val allPhotoUrls: List<String>
        get() = buildList {
            avatarUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
            photoUrls.forEach { u ->
                if (u.isNotBlank() && none { it == u }) add(u)
            }
        }
}

data class MaxMediaUploadItem(
    val kind: String, // "PHOTO" or "VIDEO"
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray,
    val localPath: String? = null,
    val durationSec: Int = 0
)

@Serializable
data class MaxChat(
    val id: Long,
    val title: String,
    val kind: MaxChatKind = MaxChatKind.DIALOG,
    val avatarUrl: String? = null,
    val lastMessagePreview: String = "",
    val lastMessageTimestampSec: Long = 0L,
    val unreadCount: Int = 0,
    val isPinned: Boolean = false,
    val isMuted: Boolean = false,
    val isArchived: Boolean = false,
    val isLastOutgoing: Boolean = false,
    val isLastRead: Boolean = false,
    val peerUserId: Long? = null,
    val isOnline: Boolean = false,
    val isVerified: Boolean = false,
    val typingText: String? = null,
    val memberCount: Int = 0,
    val description: String = "",
    val inviteLink: String = "",
    val folderIds: Set<String> = emptySet(),
    val orderScore: Long = 0L,
    val webAppUrl: String? = null,
    val pinnedMessageId: Long? = null,
    val draftText: String = "",
    val lastMessageTimestampMs: Long = 0L,
    val lastMessageId: Long = 0L,
    val linkedChatId: Long? = null,
    val commentsEnabled: Boolean = false,
    val ownerId: Long = 0L,
    val adminIds: Set<Long> = emptySet(),
    val isAdmin: Boolean = false,
    val canWrite: Boolean = true
) {
    val chatDescriptionText: String get() = description
}

@Serializable
enum class MaxTextEntityKind {
    BOLD,
    ITALIC,
    STRIKETHROUGH,
    UNDERLINE,
    CODE,
    SPOILER,
    URL
}

@Serializable
data class MaxTextEntity(
    val offset: Int,
    val length: Int,
    val kind: MaxTextEntityKind,
    val url: String = ""
)

@Serializable
data class MaxReaction(
    val emoji: String,
    val count: Int,
    val isChosen: Boolean = false
)

@Serializable
data class MaxInlineButton(
    val text: String,
    val type: String = "CALLBACK",
    val payload: String = "",
    val url: String = ""
)

@Serializable
sealed interface MaxAttachment {
    @Serializable
    data class Photo(
        val url: String? = null,
        val localPath: String? = null,
        val photoToken: String = "",
        val width: Int = 0,
        val height: Int = 0,
        val hasSpoiler: Boolean = false
    ) : MaxAttachment

    @Serializable
    data class Video(
        val videoId: Long = 0L,
        val url: String? = null,
        val localPath: String? = null,
        val thumbUrl: String? = null,
        val durationSec: Int = 0,
        val width: Int = 0,
        val height: Int = 0,
        val isVideoNote: Boolean = false,
        val hasSpoiler: Boolean = false,
        val token: String = ""
    ) : MaxAttachment

    @Serializable
    data class Audio(
        val audioId: Long = 0L,
        val url: String? = null,
        val localPath: String? = null,
        val durationSec: Int = 0,
        val isVoice: Boolean = true,
        val title: String = "",
        val performer: String = "",
        val token: String = ""
    ) : MaxAttachment

    @Serializable
    data class File(
        val fileId: Long = 0L,
        val url: String? = null,
        val localPath: String? = null,
        val fileName: String = "file",
        val sizeBytes: Long = 0L,
        val token: String = ""
    ) : MaxAttachment

    @Serializable
    data class Sticker(
        val stickerId: Long = 0L,
        val url: String? = null,
        val emoji: String = "",
        val setId: Long = 0L
    ) : MaxAttachment

    @Serializable
    data class Location(
        val latitude: Double,
        val longitude: Double
    ) : MaxAttachment

    @Serializable
    data class Contact(
        val name: String,
        val phone: String,
        val userId: Long = 0L
    ) : MaxAttachment

    @Serializable
    data class Call(
        val callId: String = "",
        val isVideo: Boolean = false,
        val durationSec: Int = 0
    ) : MaxAttachment

    @Serializable
    data class Poll(
        val pollId: Long = 0L,
        val question: String,
        val options: List<MaxPollOption> = emptyList(),
        val totalVoters: Int = 0,
        val isAnonymous: Boolean = true,
        val allowMultiple: Boolean = false,
        val isClosed: Boolean = false
    ) : MaxAttachment
}

@Serializable
data class MaxPollOption(
    val id: Int,
    val text: String,
    val votes: Int = 0,
    val percent: Int = 0,
    val isChosen: Boolean = false
)

@Serializable
data class MaxSticker(
    val id: Long,
    val emoji: String = "",
    val url: String? = null,
    val width: Int = 512,
    val height: Int = 512
)

@Serializable
data class MaxStickerSet(
    val id: Long,
    val title: String,
    val stickers: List<MaxSticker> = emptyList()
)

@Serializable
data class MaxReplyPreview(
    val messageId: Long,
    val senderName: String,
    val snippet: String
)

@Serializable
data class MaxMessageEditVersion(
    val text: String,
    val timestampMs: Long
)

@Serializable
data class MaxStoredEditHistory(
    val chatId: Long,
    val messageId: Long,
    val versions: List<MaxMessageEditVersion> = emptyList()
)

@Serializable
data class MaxMessage(
    val id: Long,
    val chatId: Long,
    val senderId: Long,
    val senderName: String,
    val senderAvatarUrl: String? = null,
    val isOutgoing: Boolean,
    val text: String,
    val timestampSec: Long,
    val isEdited: Boolean = false,
    val isRead: Boolean = false,
    val isSending: Boolean = false,
    val isFailed: Boolean = false,
    val isPinned: Boolean = false,
    val isDeletedByPeer: Boolean = false,
    val views: Int = 0,
    val forwardedFrom: String? = null,
    val forwardedFromUserId: Long? = null,
    val replyTo: MaxReplyPreview? = null,
    val attachments: List<MaxAttachment> = emptyList(),
    val reactions: List<MaxReaction> = emptyList(),
    val entities: List<MaxTextEntity> = emptyList(),
    val inlineButtons: List<List<MaxInlineButton>> = emptyList(),
    val replyCount: Int = 0,
    val commentChatId: Long? = null,
    val commentThreadId: Long? = null,
    val isScheduled: Boolean = false,
    val scheduledAtSec: Long = 0L,
    val timestampMs: Long = timestampSec * 1000L,
    val editHistory: List<MaxMessageEditVersion> = emptyList()
)

@Serializable
data class MaxFolder(
    val id: String,
    val title: String,
    val includeGroups: Boolean = true,
    val includeChannels: Boolean = true,
    val includeContacts: Boolean = true,
    val includeBots: Boolean = true
)

@Serializable
data class MaxStory(
    val id: Long,
    val chatId: Long,
    val authorId: Long = 0L,
    val authorName: String,
    val authorAvatarUrl: String? = null,
    val mediaUrl: String? = null,
    val localPath: String? = null,
    val isVideo: Boolean = false,
    val caption: String = "",
    val createdAtSec: Long = 0L,
    val isViewed: Boolean = false,
    val isPublishedToServer: Boolean = false,
    val ownerType: Int = 0
)

@Serializable
data class MaxSession(
    val id: Long,
    val clientName: String,
    val info: String,
    val location: String = "",
    val ip: String = "",
    val lastActiveSec: Long = 0L,
    val isCurrent: Boolean = false
)

@Serializable
data class MaxResolvedLink(
    val kind: String,
    val chatId: Long? = null,
    val userId: Long? = null,
    val url: String = "",
    val title: String = ""
)

@Serializable
data class MaxIceCandidateDto(
    val candidate: String,
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0
)

@Serializable
data class MaxCallSignal(
    val callId: String,
    val fromUserId: Long = 0L,
    val kind: String, // "OFFER", "ANSWER", "ICE", "ICE_BATCH", "HANGUP", "RINGING"
    val isVideo: Boolean = false,
    val sdp: String = "",
    val iceCandidate: String = "",
    val iceSdpMid: String = "",
    val iceSdpMLineIndex: Int = 0,
    val callerName: String = "",
    val iceBatch: List<MaxIceCandidateDto> = emptyList()
)

enum class MaxCallPhase {
    OUTGOING_RINGING,
    INCOMING_RINGING,
    CONNECTING,
    ACTIVE,
    ENDED
}

@Serializable
data class MaxIceServerConfig(
    val urls: List<String>,
    val username: String = "",
    val credential: String = ""
)

data class MaxActiveCall(
    val callId: String,
    val peerUserId: Long,
    val peerName: String,
    val peerAvatarUrl: String? = null,
    val isOutgoing: Boolean,
    val isVideo: Boolean,
    val phase: MaxCallPhase,
    val callToken: String = "",
    val joinLink: String = "",
    val endpointUrl: String = "",
    val connectedAtMillis: Long = 0L,
    val iceServers: List<MaxIceServerConfig> = emptyList(),
    val errorMessage: String? = null,
    val remoteVideoEnabled: Boolean = false
)

@Serializable
data class MaxCallRecord(
    val id: String,
    val peerUserId: Long,
    val peerName: String,
    val peerAvatarUrl: String? = null,
    val isOutgoing: Boolean,
    val isVideo: Boolean,
    val durationSec: Int = 0,
    val timestampSec: Long = 0L,
    val isMissed: Boolean = false
)

@Serializable
data class MaxChatMember(
    val user: MaxUser,
    val role: String = "MEMBER",
    val isAdmin: Boolean = false
)

@Serializable
data class MaxChatMediaItem(
    val messageId: Long,
    val chatId: Long,
    val senderName: String,
    val timestampSec: Long,
    val text: String,
    val attachment: MaxAttachment
)

@Serializable
data class MaxCachedSnapshot(
    val me: MaxUser? = null,
    val chats: List<MaxChat> = emptyList(),
    val folders: List<MaxFolder> = emptyList()
)

@Serializable
data class MaxMessageReadStatus(
    val readBy: List<MaxUser> = emptyList(),
    val unreadBy: List<MaxUser> = emptyList()
)

