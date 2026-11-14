package com.example.data

sealed interface AuthUiState {
    data object Loading : AuthUiState
    data object MissingApiCredentials : AuthUiState
    data object WaitPhoneNumber : AuthUiState
    data class WaitCode(
        val phoneNumber: String,
        val deliveryType: String,
        val nextDeliveryType: String?,
        val isInAppTelegramCode: Boolean,
        val codeLength: Int,
        val timeoutSeconds: Int,
        val fragmentUrl: String? = null,
        val missedCallPrefix: String? = null,
        val attemptId: Long = System.currentTimeMillis()
    ) : AuthUiState
    data class WaitQrConfirmation(
        val link: String
    ) : AuthUiState
    data class WaitPassword(
        val passwordHint: String,
        val hasRecoveryEmail: Boolean,
        val recoveryEmailPattern: String
    ) : AuthUiState
    data object WaitRegistration : AuthUiState
    data object Ready : AuthUiState
}

enum class ConnectionUiState {
    CONNECTING,
    UPDATING,
    READY,
    WAITING_FOR_NETWORK
}

enum class ChatFilterTab {
    ALL,
    CHANNELS,
    UNREAD
}

enum class ChatKind {
    PRIVATE,
    BOT,
    GROUP,
    SUPERGROUP,
    CHANNEL,
    SAVED_MESSAGES
}

data class ChatItemUi(
    val id: Long,
    val title: String,
    val kind: ChatKind,
    val avatarLocalPath: String?,
    val lastMessagePreview: String,
    val lastMessageTimestamp: Int,
    val unreadCount: Int,
    val isMarkedAsUnread: Boolean,
    val isMuted: Boolean,
    val isPinned: Boolean,
    val isOutgoingLast: Boolean,
    val isLastReadByPeer: Boolean,
    val order: Long,
    val peerUserId: Long?,
    val isOnline: Boolean,
    val typingText: String? = null,
    val memberCount: Int = 0
)

data class StoryStatusUi(
    val chatId: Long,
    val title: String,
    val avatarLocalPath: String?,
    val hasUnreadStory: Boolean,
    val latestStoryId: Int?,
    val isOnlineStatus: Boolean
)

data class MessageReactionUi(
    val emoji: String,
    val count: Int,
    val isChosen: Boolean
)

data class MessageReplyPreview(
    val messageId: Long,
    val senderName: String,
    val snippet: String
)

sealed interface MessageMediaUi {
    data object None : MessageMediaUi
    data class Photo(val fileId: Int, val localPath: String?, val width: Int, val height: Int) : MessageMediaUi
    data class Video(val fileId: Int, val localPath: String?, val durationSec: Int) : MessageMediaUi
    data class VoiceNote(val fileId: Int, val localPath: String?, val durationSec: Int) : MessageMediaUi
    data class Document(val fileId: Int, val localPath: String?, val fileName: String, val sizeBytes: Long) : MessageMediaUi
    data class Sticker(val fileId: Int, val localPath: String?, val emoji: String) : MessageMediaUi
    data class Gift(
        val receivedGiftId: String,
        val title: String,
        val emoji: String,
        val starCount: Long,
        val sellStarCount: Long,
        val senderName: String,
        val caption: String,
        val isSaved: Boolean,
        val isUpgraded: Boolean,
        val giftNumber: Int,
        val backdropCenterColor: Int?,
        val backdropEdgeColor: Int?,
        val stickerFileId: Int,
        val stickerPath: String?
    ) : MessageMediaUi
    data class Poll(
        val pollId: Long,
        val question: String,
        val options: List<PollOptionUi>,
        val totalVoterCount: Int,
        val isAnonymous: Boolean,
        val allowMultipleAnswers: Boolean,
        val isClosed: Boolean
    ) : MessageMediaUi
}

data class PollOptionUi(
    val id: Int,
    val text: String,
    val voterCount: Int,
    val votePercentage: Int,
    val isChosen: Boolean
)

data class MessageItemUi(
    val id: Long,
    val chatId: Long,
    val senderName: String,
    val senderUserId: Long?,
    val senderAvatarPath: String?,
    val isOutgoing: Boolean,
    val text: String,
    val timestamp: Int,
    val isEdited: Boolean,
    val isRead: Boolean,
    val isSending: Boolean,
    val isFailed: Boolean,
    val isPinned: Boolean,
    val views: Int,
    val forwardedFrom: String?,
    val replyTo: MessageReplyPreview?,
    val media: MessageMediaUi,
    val reactions: List<MessageReactionUi>
)

data class BirthdateUi(
    val day: Int,
    val month: Int,
    val year: Int
)

data class UserProfileUi(
    val id: Long,
    val firstName: String,
    val lastName: String,
    val phoneNumber: String,
    val username: String,
    val bio: String,
    val avatarLocalPath: String?,
    val birthdate: BirthdateUi? = null
)

data class UserFullProfileUi(
    val userId: Long,
    val firstName: String,
    val lastName: String,
    val fullName: String,
    val username: String,
    val phoneNumber: String,
    val bio: String,
    val statusText: String,
    val isOnline: Boolean,
    val isContact: Boolean,
    val isMutualContact: Boolean,
    val isBlocked: Boolean,
    val isBot: Boolean,
    val isPremium: Boolean,
    val isVerified: Boolean,
    val birthdate: BirthdateUi?,
    val commonGroupCount: Int,
    val giftCount: Int,
    val canBeCalled: Boolean,
    val supportsVideoCalls: Boolean,
    val avatarLocalPath: String?
)

data class ChatFullProfileUi(
    val chatId: Long,
    val title: String,
    val kind: ChatKind,
    val description: String,
    val username: String,
    val inviteLink: String,
    val memberCount: Int,
    val adminCount: Int,
    val giftCount: Int,
    val isMuted: Boolean,
    val avatarLocalPath: String?,
    val peerUserId: Long?
)

data class ChatMemberUi(
    val userId: Long,
    val name: String,
    val username: String,
    val roleLabel: String,
    val isOnline: Boolean,
    val avatarPath: String?
)

enum class CallUiPhase {
    OUTGOING_RINGING,
    INCOMING_RINGING,
    EXCHANGING_KEYS,
    ACTIVE,
    HANGING_UP,
    ENDED,
    ERROR
}

data class ActiveCallUi(
    val callId: Int,
    val userId: Long,
    val peerName: String,
    val peerAvatarPath: String?,
    val isOutgoing: Boolean,
    val isVideo: Boolean,
    val phase: CallUiPhase,
    val emojis: List<String> = emptyList(),
    val connectedAtMillis: Long = 0L,
    val needRating: Boolean = false,
    val errorText: String? = null
)

data class SessionItemUi(
    val id: Long,
    val isCurrent: Boolean,
    val appName: String,
    val appVersion: String,
    val deviceModel: String,
    val platform: String,
    val location: String,
    val ipAddress: String,
    val lastActiveDate: Int
)

data class ScopeNotificationUi(
    val isMuted: Boolean,
    val showPreview: Boolean
)

enum class PrivacyOption {
    EVERYBODY,
    CONTACTS,
    NOBODY
}

data class BlockedUserUi(
    val userId: Long,
    val name: String,
    val username: String,
    val avatarPath: String?
)

data class ChatFolderUi(
    val id: Int,
    val title: String
)

data class StoryContentUi(
    val storyId: Int,
    val chatId: Long,
    val posterTitle: String,
    val posterAvatarPath: String?,
    val date: Int,
    val caption: String,
    val photoPath: String?,
    val isVideo: Boolean
)

data class StarBalanceUi(
    val starCount: Long,
    val nanostarCount: Int
)

data class AvailableGiftUi(
    val id: Long,
    val title: String,
    val emoji: String,
    val starCount: Long,
    val sellStarCount: Long,
    val upgradeStarCount: Long,
    val isLimited: Boolean,
    val remainingCount: Int,
    val totalCount: Int,
    val isBirthday: Boolean,
    val isPremium: Boolean,
    val stickerFileId: Int,
    val stickerPath: String?
)

data class ReceivedGiftUi(
    val receivedGiftId: String,
    val title: String,
    val emoji: String,
    val senderName: String,
    val messageText: String,
    val date: Int,
    val isSaved: Boolean,
    val isPrivate: Boolean,
    val isUpgraded: Boolean,
    val giftNumber: Int,
    val totalUpgraded: Int,
    val modelName: String,
    val backdropCenterColor: Int?,
    val backdropEdgeColor: Int?,
    val sellStarCount: Long,
    val canBeUpgraded: Boolean,
    val stickerFileId: Int,
    val stickerPath: String?
)

data class StickerItemUi(
    val fileId: Int,
    val localPath: String?,
    val thumbFileId: Int,
    val thumbPath: String?,
    val emoji: String,
    val width: Int,
    val height: Int
)

data class StickerSetUi(
    val id: Long,
    val title: String,
    val stickers: List<StickerItemUi>
)
