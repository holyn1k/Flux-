package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.compose.runtime.Immutable
import com.example.localization.FluxStrings
import com.flux.shared.SharedFormatting
import com.flux.shared.gif.FluxGifItem
import com.flux.shared.max.MaxActiveCall
import com.flux.shared.max.MaxAttachment
import com.flux.shared.max.MaxAuthStage
import com.flux.shared.max.MaxCallPhase
import com.flux.shared.max.MaxCallRecord
import com.flux.shared.max.MaxChat
import com.flux.shared.max.MaxChatKind
import com.flux.shared.max.MaxChatMediaItem
import com.flux.shared.max.MaxChatMember
import com.flux.shared.max.MaxConnectionStatus
import com.flux.shared.max.MaxFolder
import com.flux.shared.max.MaxGroupCall
import com.flux.shared.max.MaxGroupCallParticipant
import com.flux.shared.max.MaxMessage
import com.flux.shared.max.MaxSession
import com.flux.shared.max.MaxStickerSet
import com.flux.shared.max.MaxAdminPermissions
import com.flux.shared.max.MaxJoinRequest
import com.flux.shared.max.MaxStory
import com.flux.shared.max.MaxStoryStats
import com.flux.shared.max.MaxStoryViewer
import com.flux.shared.max.MaxTextEntity
import com.flux.shared.max.MaxTextEntityKind
import com.flux.shared.max.MaxUser
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class AuthUiState {
    data object Loading : AuthUiState()
    data object WaitPhoneNumber : AuthUiState()
    data class WaitCode(
        val phoneNumber: String,
        val codeLength: Int = 6,
        val codeTypeHint: String = "SMS",
        val isSmsFallback: Boolean = false
    ) : AuthUiState()

    data class WaitQrConfirmation(
        val link: String
    ) : AuthUiState()

    data class WaitPassword(val hint: String = "") : AuthUiState()
    data object WaitRegistration : AuthUiState()
    data object Ready : AuthUiState()
    data object LoggingOut : AuthUiState()
}

enum class ConnectionUiState {
    CONNECTING,
    WAITING_FOR_NETWORK,
    UPDATING,
    READY
}

enum class ChatFilterTab {
    ALL, CHANNELS, UNREAD
}

enum class ChatKind {
    PRIVATE, GROUP, SUPERGROUP, CHANNEL, SAVED_MESSAGES
}

enum class UserStatusUi {
    ONLINE, OFFLINE, RECENTLY, LAST_WEEK, LAST_MONTH, UNKNOWN
}

enum class TextEntityKind {
    BOLD, ITALIC, STRIKETHROUGH, UNDERLINE, CODE, SPOILER, URL, MENTION, ANIMOJI
}

@Immutable
data class TextEntityUi(
    val offset: Int,
    val length: Int,
    val kind: TextEntityKind,
    val url: String = "",
    val entityId: Long = 0L
)

enum class InlineButtonTypeKind {
    CALLBACK, URL, WEB_APP
}

@Immutable
data class InlineButtonUi(
    val text: String,
    val kind: InlineButtonTypeKind = InlineButtonTypeKind.CALLBACK,
    val callbackData: ByteArray = ByteArray(0),
    val url: String = "",
    val botId: Long = 0L,
    val startParam: String = "",
    val intent: String = "DEFAULT",
    val callbackId: String = ""
) {
    override fun equals(other: Any?): Boolean =
        this === other || (other is InlineButtonUi && text == other.text && kind == other.kind && url == other.url && botId == other.botId && startParam == other.startParam && intent == other.intent && callbackId == other.callbackId)

    override fun hashCode(): Int =
        ((((text.hashCode() * 31 + url.hashCode()) * 31 + botId.hashCode()) * 31 + startParam.hashCode()) * 31 + intent.hashCode()) * 31 + callbackId.hashCode()
}

enum class StickerFormatKind {
    WEBP, TGS, WEBM
}

@Immutable
data class ChatItemUi(
    val id: Long,
    val title: String,
    val lastMessagePreview: String,
    val lastMessageTimestamp: Int,
    val unreadCount: Int,
    val isPinned: Boolean,
    val isMuted: Boolean,
    val kind: ChatKind,
    val peerUserId: Long?,
    val avatarLocalPath: String?,
    val isOnline: Boolean,
    val unreadMentionCount: Int = 0,
    val lastMessageIsOutgoing: Boolean = false,
    val lastMessageId: Long = 0L,
    val lastMessageIsRead: Boolean = false,
    val typingIndicatorText: String? = null,
    val isBot: Boolean = false,
    val isForum: Boolean = false,
    val memberCount: Int = 0,
    val isVerified: Boolean = false,
    val webAppUrl: String? = null,
    val draftText: String = "",
    val linkedChatId: Long? = null,
    val commentsEnabled: Boolean = false,
    val isAdmin: Boolean = false,
    val canWrite: Boolean = true,
    val isArchived: Boolean = false,
    val lastSeenSeconds: Int = 0,
    val noForwards: Boolean = false,
    val isSubscribed: Boolean = true,
    val lastMessageThumbUrl: String? = null,
    val canCall: Boolean = true
)

@Immutable
data class MessageSenderUi(
    val isUser: Boolean,
    val id: Long
)

@Immutable
data class ReactionBadgeUi(
    val emoji: String,
    val count: Int,
    val isChosen: Boolean
)

@Immutable
data class PollOptionUi(
    val id: Int,
    val text: String,
    val voterCount: Int,
    val votePercentage: Int,
    val isChosen: Boolean
)

@Immutable
sealed class MessageMediaUi {
    data object None : MessageMediaUi()

    data class Photo(
        val fileId: Int,
        val localPath: String?,
        val remoteUrl: String? = null,
        val width: Int,
        val height: Int,
        val hasSpoiler: Boolean = false
    ) : MessageMediaUi()

    data class Video(
        val fileId: Int,
        val localPath: String?,
        val remoteUrl: String? = null,
        val thumbnailPath: String? = null,
        val durationSec: Int,
        val width: Int,
        val height: Int,
        val hasSpoiler: Boolean = false,
        val remoteId: Long = 0L,
        val token: String = ""
    ) : MessageMediaUi()

    data class Animation(
        val fileId: Int,
        val localPath: String?,
        val remoteUrl: String? = null,
        val width: Int = 0,
        val height: Int = 0
    ) : MessageMediaUi()

    data class Audio(
        val fileId: Int,
        val localPath: String?,
        val remoteUrl: String? = null,
        val title: String,
        val performer: String,
        val durationSec: Int,
        val remoteId: Long = 0L,
        val token: String = ""
    ) : MessageMediaUi()

    data class VoiceNote(
        val fileId: Int,
        val localPath: String?,
        val remoteUrl: String? = null,
        val durationSec: Int,
        val waveform: ByteArray? = null,
        val remoteId: Long = 0L,
        val token: String = ""
    ) : MessageMediaUi() {
        override fun equals(other: Any?): Boolean =
            this === other || (
                other is VoiceNote &&
                    fileId == other.fileId &&
                    localPath == other.localPath &&
                    remoteUrl == other.remoteUrl &&
                    durationSec == other.durationSec &&
                    remoteId == other.remoteId
                )

        override fun hashCode(): Int =
            ((fileId * 31 + (localPath?.hashCode() ?: 0)) * 31 + (remoteUrl?.hashCode() ?: 0)) * 31 + durationSec
    }

    data class VideoNote(
        val fileId: Int,
        val localPath: String?,
        val remoteUrl: String? = null,
        val thumbnailPath: String? = null,
        val durationSec: Int,
        val remoteId: Long = 0L,
        val token: String = ""
    ) : MessageMediaUi()

    data class Document(
        val fileId: Int,
        val fileName: String,
        val sizeBytes: Long,
        val localPath: String?,
        val remoteUrl: String? = null,
        val remoteId: Long = 0L,
        val token: String = ""
    ) : MessageMediaUi()

    data class Sticker(
        val fileId: Int,
        val localPath: String?,
        val remoteUrl: String? = null,
        val emoji: String,
        val format: StickerFormatKind = StickerFormatKind.WEBP,
        val stickerId: Long = 0L,
        val setId: Long = 0L,
        val lottieUrl: String? = null,
        val isAnimated: Boolean = false
    ) : MessageMediaUi()

    data class Location(
        val latitude: Double,
        val longitude: Double,
        val isLive: Boolean = false,
        val livePeriodSec: Int = 0,
        val liveExpiresAtSec: Long = 0L,
        val address: String = ""
    ) : MessageMediaUi()

    data class Contact(
        val userId: Long,
        val firstName: String,
        val lastName: String,
        val phoneNumber: String
    ) : MessageMediaUi()

    data class Poll(
        val question: String,
        val options: List<PollOptionUi>,
        val totalVoterCount: Int,
        val isClosed: Boolean = false,
        val isAnonymous: Boolean = true
    ) : MessageMediaUi()

    data class Call(
        val isVideo: Boolean,
        val durationSec: Int,
        val isMissed: Boolean
    ) : MessageMediaUi()

    data class Unsupported(val label: String) : MessageMediaUi()
}

@Immutable
data class ReplyPreviewUi(
    val messageId: Long,
    val senderName: String,
    val snippet: String
)

@Immutable
data class MessageEditVersionUi(
    val text: String,
    val timestampMs: Long
)

@Immutable
data class MessageItemUi(
    val id: Long,
    val chatId: Long,
    val sender: MessageSenderUi,
    val senderName: String,
    val senderAvatarPath: String?,
    val isOutgoing: Boolean,
    val text: String,
    val timestamp: Int,
    val isEdited: Boolean,
    val isRead: Boolean,
    val media: MessageMediaUi = MessageMediaUi.None,
    val attachments: List<MessageMediaUi> = emptyList(),
    val replyTo: ReplyPreviewUi? = null,
    val forwardedFrom: String? = null,
    val forwardedFromUserId: Long? = null,
    val reactions: List<ReactionBadgeUi> = emptyList(),
    val isPinned: Boolean = false,
    val entities: List<TextEntityUi> = emptyList(),
    val inlineButtons: List<List<InlineButtonUi>> = emptyList(),
    val translatedText: String? = null,
    val commentCount: Int = 0,
    val sendingStateFailed: Boolean = false,
    val isSending: Boolean = false,
    val isDeletedByPeer: Boolean = false,
    val timestampMs: Long = timestamp.toLong() * 1000L,
    val editHistory: List<MessageEditVersionUi> = emptyList(),
    val isScheduled: Boolean = false,
    val scheduledAtSec: Long = 0L,
    val views: Int = 0,
    val isSystem: Boolean = false
)

@Immutable
data class BirthdateUi(
    val day: Int,
    val month: Int,
    val year: Int
)

@Immutable
data class UserProfileUi(
    val id: Long,
    val firstName: String,
    val lastName: String,
    val username: String,
    val phoneNumber: String,
    val bio: String = "",
    val avatarLocalPath: String? = null,
    val photoUrls: List<String> = emptyList(),
    val status: UserStatusUi = UserStatusUi.OFFLINE,
    val lastSeenSeconds: Int = 0,
    val isContact: Boolean = false,
    val isBlocked: Boolean = false,
    val isBot: Boolean = false,
    val isVerified: Boolean = false,
    val birthdate: BirthdateUi? = null,
    val profileLink: String = ""
) {
    val userId: Long get() = id
    val fullName: String
        get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
            .ifBlank { username.ifBlank { phoneNumber.ifBlank { "Пользователь" } } }
}

data class UserFullProfileUi(
    val userId: Long,
    val firstName: String,
    val lastName: String,
    val username: String,
    val phoneNumber: String,
    val bio: String,
    val avatarLocalPath: String?,
    val photoUrls: List<String> = emptyList(),
    val status: UserStatusUi,
    val lastSeenSeconds: Int = 0,
    val isContact: Boolean = false,
    val isBlocked: Boolean = false,
    val isBot: Boolean = false,
    val isVerified: Boolean = false,
    val birthdate: BirthdateUi? = null,
    val directChatId: Long = 0L
) {
    val fullName: String
        get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
            .ifBlank { username.ifBlank { phoneNumber.ifBlank { "Пользователь" } } }
}

data class ChatMemberUi(
    val userId: Long,
    val displayName: String,
    val avatarPath: String?,
    val roleLabel: String,
    val isOnline: Boolean,
    val permissionsBitmask: Int = 0,
    val customTitle: String = "",
    val isBanned: Boolean = false,
    val roleCode: String = "MEMBER",
    val isOwner: Boolean = false,
    val isAdmin: Boolean = false,
    val isBot: Boolean = false
)

@Immutable
data class AdminPermissionsUi(
    val canPostMessages: Boolean = true,
    val canDeleteMessages: Boolean = true,
    val canBanUsers: Boolean = true,
    val canPinMessages: Boolean = true,
    val canInviteUsers: Boolean = true,
    val canAddAdmins: Boolean = false,
    val canChangeInfo: Boolean = true,
    val customTitle: String = ""
) {
    fun toMax(): MaxAdminPermissions = MaxAdminPermissions(
        canPostMessages = canPostMessages,
        canDeleteMessages = canDeleteMessages,
        canBanUsers = canBanUsers,
        canPinMessages = canPinMessages,
        canInviteUsers = canInviteUsers,
        canAddAdmins = canAddAdmins,
        canChangeInfo = canChangeInfo,
        customTitle = customTitle
    )

    companion object {
        fun fromBitmask(mask: Int, customTitle: String = ""): AdminPermissionsUi {
            val m = MaxAdminPermissions.fromBitmask(mask, customTitle)
            return AdminPermissionsUi(
                canPostMessages = m.canPostMessages,
                canDeleteMessages = m.canDeleteMessages,
                canBanUsers = m.canBanUsers,
                canPinMessages = m.canPinMessages,
                canInviteUsers = m.canInviteUsers,
                canAddAdmins = m.canAddAdmins,
                canChangeInfo = m.canChangeInfo,
                customTitle = m.customTitle
            )
        }
    }
}

@Immutable
data class JoinRequestUi(
    val userId: Long,
    val displayName: String,
    val username: String,
    val avatarPath: String?,
    val requestedAtSec: Long,
    val note: String = ""
)

@Immutable
data class StoryViewerUi(
    val userId: Long,
    val displayName: String,
    val avatarPath: String?,
    val viewedAtSec: Long,
    val reactionEmoji: String = ""
)

@Immutable
data class StoryStatsUi(
    val storyId: Long,
    val viewsCount: Int,
    val reactionsCount: Int,
    val viewers: List<StoryViewerUi> = emptyList()
)

data class ChatFullProfileUi(
    val chatId: Long,
    val title: String,
    val kind: ChatKind,
    val peerUserId: Long?,
    val username: String = "",
    val description: String = "",
    val inviteLink: String = "",
    val memberCount: Int = 0,
    val isMuted: Boolean = false,
    val members: List<ChatMemberUi> = emptyList(),
    val avatarLocalPath: String? = null,
    val photoUrls: List<String> = emptyList(),
    val canEditInfo: Boolean = false,
    val isVerified: Boolean = false,
    val noForwards: Boolean = false,
    val isSubscribed: Boolean = true
)

data class SharedMediaItemUi(
    val messageId: Long,
    val type: String,
    val title: String,
    val subtitle: String,
    val timestamp: Int,
    val fileId: Int,
    val localPath: String?,
    val remoteUrl: String? = null
)

@Immutable
data class ChatFolderUi(
    val id: Int,
    val title: String,
    val chatIds: List<Long> = emptyList(),
    val includeContacts: Boolean = true,
    val includeNonContacts: Boolean = true,
    val includeGroups: Boolean = true,
    val includeChannels: Boolean = true,
    val includeBots: Boolean = true
)

@Immutable
sealed class StoryContentUi {
    data class Photo(val fileId: Int, val localPath: String?, val remoteUrl: String? = null) : StoryContentUi()
    data class Video(val fileId: Int, val localPath: String?, val remoteUrl: String? = null, val durationSec: Int) : StoryContentUi()
}

@Immutable
data class StoryStatusUi(
    val storyId: Long,
    val senderChatId: Long,
    val authorId: Long = 0L,
    val senderName: String,
    val senderAvatarPath: String?,
    val caption: String,
    val date: Int,
    val isViewed: Boolean,
    val isPublishedToServer: Boolean = false,
    val viewsCount: Int = 0,
    val reactionsCount: Int = 0,
    val myReaction: String = "",
    val content: StoryContentUi
)

data class SessionItemUi(
    val id: Long,
    val deviceModel: String,
    val platform: String,
    val applicationName: String,
    val country: String,
    val ipAddress: String,
    val isCurrent: Boolean,
    val lastActiveDate: Int
)

data class ScopeNotificationUi(
    val muted: Boolean,
    val showPreview: Boolean
)

enum class PrivacyOption {
    EVERYBODY, CONTACTS, NOBODY
}

data class BlockedUserUi(
    val userId: Long,
    val fullName: String,
    val username: String,
    val avatarPath: String?
)

data class StickerItemUi(
    val fileId: Int,
    val localPath: String?,
    val thumbPath: String?,
    val emoji: String,
    val width: Int = 512,
    val height: Int = 512,
    val format: StickerFormatKind = StickerFormatKind.WEBP,
    val stickerId: Long = 0L,
    val remoteUrl: String? = null,
    val lottieUrl: String? = null,
    val isAnimated: Boolean = false,
    val iconUrl: String? = null,
    val lottiePlayUrl: String? = null
)

data class StickerSetUi(
    val id: Long,
    val title: String,
    val stickers: List<StickerItemUi>,
    val isAnimated: Boolean = false,
    val isInstalled: Boolean = true
)

data class GifItemUi(
    val queryId: Long,
    val resultId: String,
    val fileId: Int,
    val localPath: String?,
    val thumbPath: String?,
    val remoteUrl: String? = null,
    val title: String = ""
)

fun FluxGifItem.toUi(): GifItemUi = GifItemUi(
    queryId = 0L,
    resultId = id,
    fileId = gifUrl.hashCode(),
    localPath = null,
    thumbPath = previewUrl,
    remoteUrl = gifUrl,
    title = title
)

fun TextEntityUi.toMax(): MaxTextEntity = MaxTextEntity(
    offset = offset,
    length = length,
    kind = when (kind) {
        TextEntityKind.BOLD -> MaxTextEntityKind.BOLD
        TextEntityKind.ITALIC -> MaxTextEntityKind.ITALIC
        TextEntityKind.STRIKETHROUGH -> MaxTextEntityKind.STRIKETHROUGH
        TextEntityKind.UNDERLINE -> MaxTextEntityKind.UNDERLINE
        TextEntityKind.CODE -> MaxTextEntityKind.CODE
        TextEntityKind.SPOILER -> MaxTextEntityKind.SPOILER
        TextEntityKind.URL -> MaxTextEntityKind.URL
        TextEntityKind.MENTION -> MaxTextEntityKind.MENTION
        TextEntityKind.ANIMOJI -> MaxTextEntityKind.ANIMOJI
    },
    url = url,
    entityId = entityId
)

fun MaxTextEntity.toUi(): TextEntityUi = TextEntityUi(
    offset = offset,
    length = length,
    kind = when (kind) {
        MaxTextEntityKind.BOLD -> TextEntityKind.BOLD
        MaxTextEntityKind.ITALIC -> TextEntityKind.ITALIC
        MaxTextEntityKind.STRIKETHROUGH -> TextEntityKind.STRIKETHROUGH
        MaxTextEntityKind.UNDERLINE -> TextEntityKind.UNDERLINE
        MaxTextEntityKind.CODE -> TextEntityKind.CODE
        MaxTextEntityKind.SPOILER -> TextEntityKind.SPOILER
        MaxTextEntityKind.URL -> TextEntityKind.URL
        MaxTextEntityKind.MENTION -> TextEntityKind.MENTION
        MaxTextEntityKind.ANIMOJI -> TextEntityKind.ANIMOJI
    },
    url = url,
    entityId = entityId
)

data class ForumTopicUi(
    val topicId: Int,
    val name: String,
    val iconColor: Int = 0,
    val unreadCount: Int = 0
)

data class GroupCallParticipantUi(
    val userId: Long,
    val displayName: String,
    val avatarUrl: String? = null,
    val isMuted: Boolean = false,
    val isSpeaking: Boolean = false,
    val isVideoEnabled: Boolean = false,
    val isScreenSharing: Boolean = false,
    val isHost: Boolean = false
)

data class GroupCallUi(
    val callId: Int,
    val serverCallId: String = "",
    val chatId: Long = 0L,
    val title: String,
    val joinLink: String = "",
    val isVideo: Boolean = true,
    val participantCount: Int = 1,
    val isMyMuted: Boolean = false,
    val isCameraEnabled: Boolean = false,
    val isScreenSharing: Boolean = false,
    val isNoiseSuppressionEnabled: Boolean = true,
    val canEndCall: Boolean = true,
    val statusText: String = "",
    val participants: List<GroupCallParticipantUi> = emptyList()
)

enum class CallUiPhase {
    INCOMING_RINGING,
    OUTGOING_RINGING,
    EXCHANGING_KEYS,
    ACTIVE,
    HANGING_UP,
    ENDED,
    ERROR
}

@Immutable
data class ActiveCallUi(
    val callId: Int,
    val serverCallId: String,
    val peerUserId: Long,
    val peerName: String,
    val peerAvatarPath: String?,
    val isVideo: Boolean,
    val isOutgoing: Boolean,
    val phase: CallUiPhase,
    val connectedAtMillis: Long = 0L,
    val emojis: List<String> = emptyList(),
    val needRating: Boolean = false,
    val errorText: String? = null,
    val callToken: String? = null,
    val endpointUrl: String? = null
)

@Immutable
data class CallRecordUi(
    val id: String,
    val peerUserId: Long,
    val peerName: String,
    val peerAvatarPath: String?,
    val isOutgoing: Boolean,
    val isVideo: Boolean,
    val durationSec: Int,
    val timestampSec: Long,
    val isMissed: Boolean
)

object MaxUiHelpers {
    fun formatTimestamp(epochSeconds: Int): String {
        if (epochSeconds <= 0) return ""
        val date = Date(epochSeconds * 1000L)
        val now = Date()
        val sameDay = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
        return if (sameDay.format(date) == sameDay.format(now)) {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
        } else {
            SimpleDateFormat("dd.MM", Locale.getDefault()).format(date)
        }
    }

    /** Always displays message send time as HH:mm (even for messages from previous days). */
    fun formatMessageTime(epochSeconds: Int): String {
        if (epochSeconds <= 0) return ""
        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochSeconds * 1000L))
    }

    fun formatDuration(seconds: Int): String = SharedFormatting.formatDuration(seconds)

    fun formatFileSize(bytes: Long): String = SharedFormatting.formatFileSize(bytes)

    fun formatLastSeen(lastSeenSeconds: Int, status: UserStatusUi, strings: FluxStrings): String {
        if (status == UserStatusUi.ONLINE) return strings.online
        if (lastSeenSeconds > 0) {
            val nowSec = System.currentTimeMillis() / 1000L
            val diffSec = (nowSec - lastSeenSeconds.toLong()).coerceAtLeast(0L)
            return when {
                diffSec < 60L -> "был(а) только что"
                diffSec < 3600L -> "был(а) ${diffSec / 60L} мин. назад"
                else -> {
                    val calNow = java.util.Calendar.getInstance()
                    val calSeen = java.util.Calendar.getInstance().apply {
                        timeInMillis = lastSeenSeconds.toLong() * 1000L
                    }
                    val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault()).format(calSeen.time)
                    val sameYear = calNow.get(java.util.Calendar.YEAR) == calSeen.get(java.util.Calendar.YEAR)
                    val dayNow = calNow.get(java.util.Calendar.DAY_OF_YEAR)
                    val daySeen = calSeen.get(java.util.Calendar.DAY_OF_YEAR)
                    when {
                        sameYear && dayNow == daySeen -> "был(а) сегодня в $timeFmt"
                        sameYear && dayNow - daySeen == 1 -> "был(а) вчера в $timeFmt"
                        sameYear -> "был(а) ${SimpleDateFormat("dd.MM", Locale.getDefault()).format(calSeen.time)} в $timeFmt"
                        else -> "был(а) ${SimpleDateFormat("dd.MM.yy", Locale.getDefault()).format(calSeen.time)}"
                    }
                }
            }
        }
        return when (status) {
            UserStatusUi.ONLINE -> strings.online
            UserStatusUi.RECENTLY, UserStatusUi.LAST_WEEK, UserStatusUi.LAST_MONTH -> strings.recently
            UserStatusUi.OFFLINE, UserStatusUi.UNKNOWN -> strings.recently
        }
    }

    fun resolveDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                cursor.getString(idx)?.trim()?.takeIf { it.isNotBlank() }
            } else null
        } ?: uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.substringAfterLast(':')
            ?.trim()
            ?.takeIf { it.isNotBlank() }
    }.getOrNull()

    fun copyUriKeepingOriginalName(context: Context, uri: Uri, fallbackPrefix: String = "file"): Pair<File, String>? = runCatching {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri)
        val rawName = resolveDisplayName(context, uri)
            ?.replace('/', '_')
            ?.replace('\\', '_')
            ?.trim()
        val originalName = if (!rawName.isNullOrBlank()) {
            rawName
        } else {
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)?.let { ".$it" } ?: ""
            "${fallbackPrefix}_${System.currentTimeMillis()}$ext"
        }
        val safeDiskName = originalName
            .replace(Regex("""[<>:"/\\|?*\u0000-\u001F]"""), "_")
            .ifBlank { "${fallbackPrefix}_${System.currentTimeMillis()}" }
        val outDir = File(context.cacheDir, "flux_uploads").apply { mkdirs() }
        val target = File(outDir, "${System.currentTimeMillis()}_$safeDiskName")
        resolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output ->
                input.copyTo(output)
            }
        }
        if (target.exists() && target.length() > 0L) target to originalName else null
    }.getOrNull()

    fun copyUriToTempFile(context: Context, uri: Uri, prefix: String): File? = runCatching {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri)
        val originalName = resolveDisplayName(context, uri)
        val extFromName = originalName
            ?.substringAfterLast('.', "")
            ?.takeIf { it.isNotBlank() && it.length <= 12 && it.all { ch -> ch.isLetterOrDigit() } }
            ?.let { ".$it" }
        val ext = extFromName
            ?: MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)?.let { ".$it" }
            ?: ".bin"
        val outDir = File(context.cacheDir, "flux_uploads").apply { mkdirs() }
        val target = File(outDir, "${prefix}_${System.currentTimeMillis()}$ext")
        resolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output ->
                input.copyTo(output)
            }
        }
        if (target.exists() && target.length() > 0L) target else null
    }.getOrNull()
}

fun MaxAuthStage.toUi(): AuthUiState = when (this) {
    MaxAuthStage.Loading -> AuthUiState.Loading
    MaxAuthStage.WaitPhoneNumber -> AuthUiState.WaitPhoneNumber
    is MaxAuthStage.WaitSmsCode -> AuthUiState.WaitCode(
        phoneNumber = phone,
        codeLength = codeLength,
        codeTypeHint = "SMS",
        isSmsFallback = false
    )
    is MaxAuthStage.WaitQrCode -> AuthUiState.WaitQrConfirmation(link = qrLink)
    is MaxAuthStage.WaitTwoFactor -> AuthUiState.WaitPassword(hint = hint)
    is MaxAuthStage.WaitRegistration -> AuthUiState.WaitRegistration
    MaxAuthStage.Ready -> AuthUiState.Ready
}

fun MaxConnectionStatus.toUi(): ConnectionUiState = when (this) {
    MaxConnectionStatus.CONNECTING -> ConnectionUiState.CONNECTING
    MaxConnectionStatus.RECONNECTING -> ConnectionUiState.WAITING_FOR_NETWORK
    MaxConnectionStatus.SYNCING -> ConnectionUiState.UPDATING
    MaxConnectionStatus.READY -> ConnectionUiState.READY
}

fun MaxChat.toUi(): ChatItemUi = ChatItemUi(
    id = id,
    title = title,
    lastMessagePreview = lastMessagePreview,
    lastMessageTimestamp = lastMessageTimestampSec.toInt(),
    unreadCount = unreadCount,
    isPinned = isPinned,
    isMuted = isMuted,
    kind = when (kind) {
        MaxChatKind.DIALOG, MaxChatKind.BOT -> ChatKind.PRIVATE
        MaxChatKind.GROUP -> ChatKind.GROUP
        MaxChatKind.CHANNEL -> ChatKind.CHANNEL
        MaxChatKind.SAVED -> ChatKind.SAVED_MESSAGES
    },
    peerUserId = peerUserId,
    avatarLocalPath = avatarUrl,
    isOnline = if (kind == MaxChatKind.BOT) false else isOnline,
    lastMessageIsOutgoing = isLastOutgoing,
    lastMessageId = lastMessageId,
    lastMessageIsRead = isLastRead,
    typingIndicatorText = typingText,
    isBot = (kind == MaxChatKind.BOT),
    memberCount = memberCount,
    isVerified = isVerified,
    webAppUrl = webAppUrl,
    draftText = draftText,
    linkedChatId = linkedChatId,
    commentsEnabled = commentsEnabled,
    isAdmin = isAdmin,
    canWrite = canWrite,
    isArchived = isArchived,
    lastSeenSeconds = if (kind == MaxChatKind.BOT) 0 else lastSeenSeconds.toInt(),
    noForwards = noForwards,
    isSubscribed = isSubscribed,
    lastMessageThumbUrl = lastMessageThumbUrl,
    canCall = canCall
)

fun MaxAttachment.toUi(): MessageMediaUi = when (this) {
    is MaxAttachment.Photo -> MessageMediaUi.Photo(
        fileId = photoToken.hashCode(),
        localPath = localPath,
        remoteUrl = url,
        width = width,
        height = height,
        hasSpoiler = hasSpoiler
    )
    is MaxAttachment.Video -> if (isVideoNote) {
        MessageMediaUi.VideoNote(
            fileId = videoId.toInt(),
            localPath = localPath,
            remoteUrl = url,
            thumbnailPath = thumbUrl,
            durationSec = durationSec,
            remoteId = videoId,
            token = token
        )
    } else {
        MessageMediaUi.Video(
            fileId = videoId.toInt(),
            localPath = localPath,
            remoteUrl = url,
            thumbnailPath = thumbUrl,
            durationSec = durationSec,
            width = width,
            height = height,
            hasSpoiler = hasSpoiler,
            remoteId = videoId,
            token = token
        )
    }
    is MaxAttachment.Audio -> if (isVoice) {
        MessageMediaUi.VoiceNote(
            fileId = audioId.toInt(),
            localPath = localPath,
            remoteUrl = url,
            durationSec = durationSec,
            waveform = null,
            remoteId = audioId,
            token = token
        )
    } else {
        MessageMediaUi.Audio(
            fileId = audioId.toInt(),
            localPath = localPath,
            remoteUrl = url,
            title = title,
            performer = performer,
            durationSec = durationSec,
            remoteId = audioId,
            token = token
        )
    }
    is MaxAttachment.File -> MessageMediaUi.Document(
        fileId = fileId.toInt(),
        fileName = fileName,
        sizeBytes = sizeBytes,
        localPath = localPath,
        remoteUrl = url,
        remoteId = fileId,
        token = token
    )
    is MaxAttachment.Sticker -> MessageMediaUi.Sticker(
        fileId = stickerId.toInt(),
        localPath = null,
        remoteUrl = url,
        emoji = emoji,
        format = if (isAnimated || !lottieUrl.isNullOrBlank()) StickerFormatKind.TGS else StickerFormatKind.WEBP,
        stickerId = stickerId,
        setId = setId,
        lottieUrl = lottieUrl,
        isAnimated = isAnimated || !lottieUrl.isNullOrBlank()
    )
    is MaxAttachment.Location -> MessageMediaUi.Location(
        latitude = latitude,
        longitude = longitude,
        isLive = isLive,
        livePeriodSec = livePeriodSec,
        liveExpiresAtSec = liveExpiresAtSec,
        address = address
    )
    is MaxAttachment.Contact -> MessageMediaUi.Contact(
        userId = userId,
        firstName = name,
        lastName = "",
        phoneNumber = phone
    )
    is MaxAttachment.Call -> MessageMediaUi.Call(
        isVideo = isVideo,
        durationSec = durationSec,
        isMissed = durationSec <= 0
    )
    is MaxAttachment.Poll -> MessageMediaUi.Poll(
        question = question,
        options = options.map { opt ->
            PollOptionUi(
                id = opt.id,
                text = opt.text,
                voterCount = opt.votes,
                votePercentage = opt.percent,
                isChosen = opt.isChosen
            )
        },
        totalVoterCount = totalVoters,
        isClosed = isClosed,
        isAnonymous = isAnonymous
    )
}

fun MaxMessage.toUi(): MessageItemUi = MessageItemUi(
    id = id,
    chatId = chatId,
    sender = MessageSenderUi(isUser = true, id = senderId),
    senderName = senderName,
    senderAvatarPath = senderAvatarUrl,
    isOutgoing = isOutgoing,
    text = text,
    timestamp = timestampSec.toInt(),
    isEdited = isEdited,
    isRead = isRead,
    media = attachments.firstOrNull()?.toUi() ?: MessageMediaUi.None,
    attachments = attachments.map { it.toUi() }.filter { it !is MessageMediaUi.None },
    replyTo = replyTo?.let {
        ReplyPreviewUi(
            messageId = it.messageId,
            senderName = it.senderName,
            snippet = it.snippet
        )
    },
    forwardedFrom = forwardedFrom,
    forwardedFromUserId = forwardedFromUserId,
    reactions = reactions.map {
        ReactionBadgeUi(emoji = it.emoji, count = it.count, isChosen = it.isChosen)
    },
    isPinned = isPinned,
    entities = entities.map { it.toUi() },
    inlineButtons = inlineButtons.map { row ->
        row.map { btn ->
            val btnType = btn.type.uppercase()
            val isMaxStartApp = btn.url.contains("max.ru/", ignoreCase = true) &&
                (btn.url.contains("startapp", ignoreCase = true) || btn.url.contains("/app", ignoreCase = true))
            val mappedKind = when {
                btnType == "WEB_APP" || btnType == "OPEN_APP" || btnType == "APP" || btnType == "MINI_APP" || btnType == "QUICK_APP" || isMaxStartApp ->
                    InlineButtonTypeKind.WEB_APP
                btnType == "CALLBACK" -> InlineButtonTypeKind.CALLBACK
                btn.botId > 0L && btn.payload.isBlank() -> InlineButtonTypeKind.WEB_APP
                btn.url.isNotBlank() && (btnType == "LINK" || btnType == "URL" || btnType.isBlank()) ->
                    InlineButtonTypeKind.URL
                else -> InlineButtonTypeKind.CALLBACK
            }
            InlineButtonUi(
                text = btn.text,
                kind = mappedKind,
                callbackData = btn.payload.toByteArray(),
                url = btn.url,
                botId = btn.botId,
                startParam = btn.startParam,
                intent = btn.intent,
                callbackId = btn.callbackId
            )
        }
    },
    commentCount = replyCount,
    sendingStateFailed = isFailed,
    isSending = isSending,
    isDeletedByPeer = isDeletedByPeer,
    timestampMs = timestampMs,
    editHistory = editHistory.map { MessageEditVersionUi(text = it.text, timestampMs = it.timestampMs) },
    isScheduled = isScheduled,
    scheduledAtSec = scheduledAtSec,
    views = views,
    isSystem = isSystem
)

fun MaxStickerSet.toUi(): StickerSetUi = StickerSetUi(
    id = id,
    title = title,
    stickers = stickers.map { st ->
        val animated = st.isAnimated || !st.lottieUrl.isNullOrBlank()
        StickerItemUi(
            fileId = st.id.toInt(),
            localPath = null,
            thumbPath = st.url,
            emoji = st.emoji,
            width = st.width,
            height = st.height,
            format = if (animated) StickerFormatKind.TGS else StickerFormatKind.WEBP,
            stickerId = st.id,
            remoteUrl = st.url,
            lottieUrl = st.lottieUrl,
            isAnimated = animated,
            iconUrl = st.iconUrl,
            lottiePlayUrl = st.lottiePlayUrl
        )
    },
    isAnimated = isAnimated || stickers.any { it.isAnimated || !it.lottieUrl.isNullOrBlank() },
    isInstalled = isInstalled
)

fun MaxUser.toUi(): UserProfileUi = UserProfileUi(
    id = id,
    firstName = firstName,
    lastName = lastName,
    username = username,
    phoneNumber = phone,
    bio = bio,
    avatarLocalPath = avatarUrl,
    photoUrls = allPhotoUrls,
    status = when {
        isBot -> UserStatusUi.OFFLINE
        isOnline -> UserStatusUi.ONLINE
        lastSeenSeconds > 0L -> UserStatusUi.OFFLINE
        else -> UserStatusUi.RECENTLY
    },
    lastSeenSeconds = if (isBot) 0 else lastSeenSeconds.toInt(),
    isContact = isContact,
    isBlocked = isBlocked,
    isBot = isBot,
    isVerified = isVerified,
    birthdate = if (birthDay > 0 && birthMonth > 0) BirthdateUi(birthDay, birthMonth, birthYear) else null,
    profileLink = profileLink
)

fun MaxUser.toFullProfileUi(): UserFullProfileUi = UserFullProfileUi(
    userId = id,
    firstName = firstName,
    lastName = lastName,
    username = username,
    phoneNumber = phone,
    bio = bio,
    avatarLocalPath = avatarUrl,
    photoUrls = allPhotoUrls,
    status = when {
        isBot -> UserStatusUi.OFFLINE
        isOnline -> UserStatusUi.ONLINE
        lastSeenSeconds > 0L -> UserStatusUi.OFFLINE
        else -> UserStatusUi.RECENTLY
    },
    lastSeenSeconds = if (isBot) 0 else lastSeenSeconds.toInt(),
    isContact = isContact,
    isBlocked = isBlocked,
    isBot = isBot,
    isVerified = isVerified,
    birthdate = if (birthDay > 0 && birthMonth > 0) BirthdateUi(birthDay, birthMonth, birthYear) else null
)

fun MaxFolder.toUi(): ChatFolderUi = ChatFolderUi(
    id = id.toIntOrNull() ?: id.hashCode(),
    title = title,
    includeGroups = includeGroups,
    includeChannels = includeChannels,
    includeContacts = includeContacts,
    includeBots = includeBots
)

fun MaxStory.toUi(): StoryStatusUi = StoryStatusUi(
    storyId = id,
    senderChatId = chatId,
    authorId = authorId,
    senderName = authorName,
    senderAvatarPath = authorAvatarUrl,
    caption = caption,
    date = createdAtSec.toInt(),
    isViewed = isViewed,
    isPublishedToServer = isPublishedToServer,
    viewsCount = viewsCount,
    reactionsCount = reactionsCount,
    myReaction = myReaction,
    content = if (isVideo) {
        StoryContentUi.Video(0, localPath, mediaUrl, 10)
    } else {
        StoryContentUi.Photo(0, localPath, mediaUrl)
    }
)

fun MaxSession.toUi(): SessionItemUi = SessionItemUi(
    id = id,
    deviceModel = clientName,
    platform = info,
    applicationName = "",
    country = location,
    ipAddress = ip,
    isCurrent = isCurrent,
    lastActiveDate = lastActiveSec.toInt()
)

fun MaxActiveCall.toUi(): ActiveCallUi = ActiveCallUi(
    callId = callId.hashCode(),
    serverCallId = callId,
    peerUserId = peerUserId,
    peerName = peerName,
    peerAvatarPath = peerAvatarUrl,
    isVideo = isVideo,
    isOutgoing = isOutgoing,
    phase = when {
        phase == MaxCallPhase.ENDED && !errorMessage.isNullOrBlank() -> CallUiPhase.ERROR
        phase == MaxCallPhase.INCOMING_RINGING -> CallUiPhase.INCOMING_RINGING
        phase == MaxCallPhase.OUTGOING_RINGING -> CallUiPhase.OUTGOING_RINGING
        phase == MaxCallPhase.CONNECTING -> CallUiPhase.EXCHANGING_KEYS
        phase == MaxCallPhase.ACTIVE -> CallUiPhase.ACTIVE
        else -> CallUiPhase.ENDED
    },
    connectedAtMillis = connectedAtMillis,
    emojis = emptyList(),
    needRating = false,
    errorText = errorMessage,
    callToken = callToken,
    endpointUrl = endpointUrl
)

fun MaxCallRecord.toUi(): CallRecordUi = CallRecordUi(
    id = id,
    peerUserId = peerUserId,
    peerName = peerName,
    peerAvatarPath = peerAvatarUrl,
    isOutgoing = isOutgoing,
    isVideo = isVideo,
    durationSec = durationSec,
    timestampSec = timestampSec,
    isMissed = isMissed
)

fun MaxGroupCallParticipant.toUi(): GroupCallParticipantUi = GroupCallParticipantUi(
    userId = userId,
    displayName = displayName,
    avatarUrl = avatarUrl,
    isMuted = isMuted,
    isSpeaking = isSpeaking,
    isVideoEnabled = isVideoEnabled,
    isScreenSharing = isScreenSharing,
    isHost = isHost
)

fun MaxGroupCall.toUi(): GroupCallUi = GroupCallUi(
    callId = callId.hashCode(),
    serverCallId = callId,
    chatId = chatId,
    title = title,
    joinLink = joinLink,
    isVideo = isVideo,
    participantCount = participants.size.coerceAtLeast(1),
    isMyMuted = isMuted,
    isCameraEnabled = isCameraEnabled,
    isScreenSharing = isScreenSharing,
    isNoiseSuppressionEnabled = isNoiseSuppressionEnabled,
    canEndCall = isHost,
    statusText = statusText,
    participants = participants.map { it.toUi() }
)

fun MaxChatMember.toUi(): ChatMemberUi {
    val normalizedRole = role.uppercase()
    val owner = normalizedRole == "OWNER" || normalizedRole == "CREATOR"
    val admin = owner || isAdmin || normalizedRole == "ADMIN"
    val bot = user.isBot || normalizedRole == "BOT"
    val cleanLabel = when {
        owner -> "Владелец"
        admin -> customTitle.ifBlank { "Администратор" }
        bot -> "Бот"
        else -> ""
    }
    return ChatMemberUi(
        userId = user.id,
        displayName = user.fullName,
        avatarPath = user.avatarUrl,
        roleLabel = cleanLabel,
        isOnline = if (bot) false else user.isOnline,
        permissionsBitmask = permissionsBitmask,
        customTitle = customTitle,
        isBanned = isBanned,
        roleCode = when {
            owner -> "OWNER"
            admin -> "ADMIN"
            bot -> "BOT"
            else -> "MEMBER"
        },
        isOwner = owner,
        isAdmin = admin,
        isBot = bot
    )
}

fun MaxStoryViewer.toUi(): StoryViewerUi = StoryViewerUi(
    userId = userId,
    displayName = displayName,
    avatarPath = avatarUrl,
    viewedAtSec = viewedAtSec,
    reactionEmoji = reactionEmoji
)

fun MaxStoryStats.toUi(): StoryStatsUi = StoryStatsUi(
    storyId = storyId,
    viewsCount = viewsCount,
    reactionsCount = reactionsCount,
    viewers = viewers.map { it.toUi() }
)

fun MaxJoinRequest.toUi(): JoinRequestUi = JoinRequestUi(
    userId = user.id,
    displayName = user.fullName,
    username = user.username,
    avatarPath = user.avatarUrl,
    requestedAtSec = requestedAtSec,
    note = note
)

fun MaxChatMediaItem.toUi(): SharedMediaItemUi = when (val att = attachment) {
    is MaxAttachment.Photo -> SharedMediaItemUi(
        messageId = messageId,
        type = "PHOTO",
        title = text.ifBlank { "Фото" },
        subtitle = senderName,
        timestamp = timestampSec.toInt(),
        fileId = att.photoToken.hashCode(),
        localPath = att.localPath,
        remoteUrl = att.url
    )
    is MaxAttachment.Video -> SharedMediaItemUi(
        messageId = messageId,
        type = "VIDEO",
        title = text.ifBlank { "Видео" },
        subtitle = "$senderName • ${MaxUiHelpers.formatDuration(att.durationSec)}",
        timestamp = timestampSec.toInt(),
        fileId = att.videoId.toInt(),
        localPath = att.localPath,
        remoteUrl = att.url
    )
    is MaxAttachment.File -> SharedMediaItemUi(
        messageId = messageId,
        type = "FILE",
        title = att.fileName.ifBlank { "Файл" },
        subtitle = MaxUiHelpers.formatFileSize(att.sizeBytes),
        timestamp = timestampSec.toInt(),
        fileId = att.fileId.toInt(),
        localPath = att.localPath,
        remoteUrl = att.url
    )
    is MaxAttachment.Audio -> SharedMediaItemUi(
        messageId = messageId,
        type = "AUDIO",
        title = att.title.ifBlank { if (att.isVoice) "Голосовое сообщение" else "Аудио" },
        subtitle = listOf(att.performer, MaxUiHelpers.formatDuration(att.durationSec)).filter { it.isNotBlank() }.joinToString(" • "),
        timestamp = timestampSec.toInt(),
        fileId = att.audioId.toInt(),
        localPath = att.localPath,
        remoteUrl = att.url
    )
    else -> SharedMediaItemUi(
        messageId = messageId,
        type = "LINK",
        title = text.ifBlank { senderName },
        subtitle = senderName,
        timestamp = timestampSec.toInt(),
        fileId = messageId.toInt(),
        localPath = null,
        remoteUrl = (att as? MaxAttachment.Call)?.callId?.takeIf { it.startsWith("http", ignoreCase = true) }
    )
}
