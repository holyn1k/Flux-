package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.webkit.MimeTypeMap
import com.example.ui.components.LocalFluxInAppNotifier
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.collectAsState
import com.example.ui.theme.ChatDesignStyle
import com.flux.shared.badges.FluxBadgesService
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.text.style.TextAlign
import coil.compose.AsyncImage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import coil.size.Size
import com.example.data.ChatItemUi
import com.example.data.ChatKind
import com.example.data.ChatMemberUi
import com.example.data.ForumTopicUi
import com.example.data.GifItemUi
import com.example.data.GroupCallUi
import com.example.data.MaxUiHelpers
import com.example.data.MessageItemUi
import com.example.data.MessageMediaUi
import com.example.data.StickerSetUi
import com.example.data.TextEntityKind
import com.example.data.TextEntityUi
import com.example.data.UserProfileUi
import com.example.localization.FluxStrings
import com.example.ui.FileDownloadStateUi
import com.example.ui.PlayingAudioUi
import com.example.ui.components.AudioTrackBubble
import com.example.ui.components.ContactBubble
import com.example.ui.components.DocumentMessageBubble
import com.example.ui.components.FluxAvatar
import com.example.ui.components.FluxBadge
import com.example.ui.components.FluxGifBubble
import com.example.ui.components.FluxIcons
import com.example.ui.components.FluxPastelBanner
import com.example.ui.components.FluxVerifiedBadge
import com.example.ui.components.FluxWallpaperBackground
import com.example.ui.components.GifPickerBottomSheet
import com.example.ui.components.GlobalAudioMiniPlayerBar
import com.example.ui.components.InlineKeyboardMarkupView
import com.example.ui.components.FluxFullscreenVideoPlayerDialog
import com.example.ui.components.InlineLoopingVideoBox
import com.example.ui.components.LocationBubble
import com.example.ui.components.MiniAppWebViewDialog
import com.example.ui.components.RichFormattedMessageText
import com.example.ui.components.buildFormattedMessageAnnotatedString
import com.example.ui.components.StickerBubbleView
import com.example.ui.components.FluxTelegramDownloadBadge
import com.example.ui.components.TypingDotsIndicator
import com.example.ui.components.VideoNoteBubble
import com.example.ui.components.VoiceMessageBubble
import com.example.ui.theme.LocalFluxColors
import com.example.ui.theme.LocalFluxVisualConfig
import com.flux.shared.gif.FluxGifProtocol
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * Strictly bounds photo/video/GIF containers within [minHeight]..[maxHeight] while filling
 * available bubble width, preventing tall portrait media from overflowing onto captions,
 * reactions, or adjacent messages.
 */
private fun Modifier.boundedMediaAspectRatio(
    aspectRatio: Float,
    minHeight: Dp,
    maxHeight: Dp
): Modifier = this.layout { measurable, constraints ->
    val safeRatio = if (aspectRatio.isFinite() && aspectRatio > 0f) {
        aspectRatio.coerceIn(0.55f, 1.95f)
    } else {
        1.33f
    }
    val maxW = if (constraints.hasBoundedWidth && constraints.maxWidth > 0) {
        constraints.maxWidth
    } else {
        600
    }
    val minH = minHeight.roundToPx().coerceAtLeast(1)
    val maxH = maxHeight.roundToPx().coerceAtLeast(minH)
        .let { if (constraints.hasBoundedHeight) minOf(it, constraints.maxHeight) else it }
    val idealH = (maxW / safeRatio).roundToInt()
    val targetH = idealH.coerceIn(minH, maxH)
    val targetW = maxW.coerceIn(constraints.minWidth, maxW)
    val placeable = measurable.measure(Constraints.fixed(targetW, targetH))
    layout(targetW, targetH) {
        placeable.placeRelative(0, 0)
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    chatId: Long,
    chat: ChatItemUi?,
    allChats: List<ChatItemUi>,
    messages: List<MessageItemUi>,
    quickReplies: List<String>,
    textSizeSp: Float,
    strings: FluxStrings,
    activeGroupCall: GroupCallUi? = null,
    playingAudio: PlayingAudioUi? = null,
    onBack: () -> Unit,
    onWatchChat: (Long) -> Unit,
    onCloseChatWatch: (Long) -> Unit,
    onLoadOlder: (Long, Long) -> Unit,
    onLoadMessagesAround: suspend (Long, Long, Long) -> Boolean = { _, _, _ -> false },
    onMarkVisible: (Long, List<Long>) -> Unit,
    onTyping: (Long) -> Unit,
    onTypingAction: (Long, String) -> Unit = { cid, _ -> onTyping(cid) },
    onSendText: (Long, String, Long?) -> Unit,
    onSendFormatted: (Long, String, List<TextEntityUi>, Long?, Boolean, Int?, Boolean, Int?, Long?) -> Unit = { cid, txt, _, rep, _, _, _, _, _ -> onSendText(cid, txt, rep) },
    onSendPhotoUri: (Long, android.net.Uri) -> Unit,
    onSendMediaAlbumUris: (Long, List<android.net.Uri>, String, Long?) -> Unit = { _, _, _, _ -> },
    onSendEditedPhotoFile: (Long, String, String, Boolean, Int?) -> Unit = { _, _, _, _, _ -> },
    onSendEditedVideoFile: (Long, String, String, Boolean, Int, Int?) -> Unit = { _, _, _, _, _, _ -> },
    onSendVideoNoteFile: (Long, String, Int, Int?) -> Unit = { _, _, _, _ -> },
    onSendAudioUri: (Long, android.net.Uri, Int?) -> Unit = { _, _, _ -> },
    onSendLocation: (Long, Double, Double, Double, Int?) -> Unit = { _, _, _, _, _ -> },
    onSendContact: (Long, UserProfileUi, Int?) -> Unit = { _, _, _ -> },
    onPostPhotoStory: (String, String) -> Unit = { _, _ -> },
    onPostVideoStory: (String, Double, String) -> Unit = { _, _, _ -> },
    onFetchSavedGifs: suspend () -> List<GifItemUi> = { emptyList() },
    onSearchGifs: suspend (Long, String) -> List<GifItemUi> = { _, _ -> emptyList() },
    onSendGif: (Long, GifItemUi) -> Unit = { _, _ -> },
    onFetchForumTopics: suspend (Long) -> List<ForumTopicUi> = { emptyList() },
    onCreateForumTopic: suspend (Long, String) -> Result<ForumTopicUi> = { _, _ -> Result.failure(Exception()) },
    onFetchTopicMessages: suspend (Long, Int) -> List<MessageItemUi> = { _, _ -> emptyList() },
    onFetchThreadComments: suspend (Long, Long) -> Pair<Long, List<MessageItemUi>>? = { _, _ -> null },
    onSetAutoDeleteTime: (Long, Int) -> Unit = { _, _ -> },
    onStartOrJoinVoiceChat: (Long, String) -> Unit = { _, _ -> },
    onOpenGroupCallSheet: () -> Unit = {},
    onToggleGroupCallMute: (Int, Boolean) -> Unit = { _, _ -> },
    onLeaveGroupCall: (Int) -> Unit = {},
    onTriggerCallback: (Long, Long, ByteArray) -> Unit = { _, _, _ -> },
    onOpenMiniApp: suspend (Long, Long, String) -> String? = { _, _, _ -> null },
    onOpenMiniAppWithStartParam: (suspend (Long, Long, String, String) -> String?)? = null,
    onBuildMiniAppBridgeConfig: (Long, Long, String, Boolean, String, String, String, String) -> String = { _, _, _, _, _, _, _, _ -> "{}" },
    onTranslateMessage: (Long, Long) -> Unit = { _, _ -> },
    onOpenUserChat: suspend (Long) -> Unit = {},
    onPlayAudioTrack: (String, String, String) -> Unit = { _, _, _ -> },
    onTogglePlayPauseAudio: () -> Unit = {},
    onStopAudioPlayer: () -> Unit = {},
    onSendDocumentUri: (Long, android.net.Uri) -> Unit,
    onSendVoiceFile: (Long, String, Int) -> Unit,
    onSendSticker: (Long, String, Int, Int, String, Long, String?) -> Unit,
    onSendPoll: (Long, String, List<String>, Boolean, Boolean) -> Unit,
    onVotePoll: (Long, Long, IntArray) -> Unit,
    onFetchStickerSets: suspend () -> List<StickerSetUi>,
    onFetchContacts: suspend () -> List<UserProfileUi>,
    onEditMessage: (Long, Long, String) -> Unit,
    onEditFormattedMessage: (Long, Long, String, List<TextEntityUi>) -> Unit = { c, m, t, _ -> onEditMessage(c, m, t) },
    onDeleteMessage: (Long, Long, Boolean) -> Unit,
    onForwardMessage: (Long, Long, Long) -> Unit,
    onPinMessage: (Long, Long) -> Unit,
    onUnpinAllMessages: (Long) -> Unit = {},
    onToggleReaction: (Long, Long, String, Boolean) -> Unit,
    onRequestFileDownload: (Int) -> Unit,
    onToggleMute: (Long, Boolean) -> Unit,
    onOpenProfile: (Long) -> Unit,
    onOpenSharedMedia: (Long) -> Unit = {},
    onClearChatHistory: (Long, Boolean) -> Unit = { _, _ -> },
    onStartCall: (Long, Boolean) -> Unit,
    onSearchMessages: suspend (Long, String) -> List<MessageItemUi>,
    onResolveMediaUrl: suspend (Long, Long, MessageMediaUi) -> String? = { _, _, _ -> null },
    fileDownloads: Map<Long, FileDownloadStateUi> = emptyMap(),
    onDownloadOrOpenDocument: (Long, Long, MessageMediaUi.Document, (String) -> Unit) -> Unit = { _, _, _, _ -> },
    onEnsureVoiceLocalFile: suspend (Long, String) -> String? = { _, src -> src },
    onOpenInAppLink: (String) -> Unit = {},
    voiceTranscriptions: Map<Long, String> = emptyMap(),
    transcribingMessageIds: Set<Long> = emptySet(),
    onRequestVoiceTranscription: (Long, Long, Long) -> Unit = { _, _, _ -> },
    initialDraft: String = "",
    onSaveDraft: (Long, String) -> Unit = { _, _ -> },
    onFetchChatMembers: suspend (Long) -> List<com.example.data.ChatMemberUi> = { emptyList() },
    onFetchMessageReadStatus: suspend (Long, Long, Long) -> com.flux.shared.max.MaxMessageReadStatus = { _, _, _ -> com.flux.shared.max.MaxMessageReadStatus() },
    onFetchMessageReactions: suspend (Long, Long) -> List<com.flux.shared.max.MaxMessageReactionUser> = { _, _ -> emptyList() },
    onOpenUserProfile: suspend (Long) -> Unit = {},
    initialJumpMessageId: Long = 0L,
    isSupportOnlyBannedMode: Boolean = false,
    isCurrentUserOwner: Boolean = false,
    onForwardMessages: (Long, Long, List<Long>, Boolean) -> Unit = { to, from, ids, _ -> ids.forEach { onForwardMessage(to, from, it) } },
    onCancelPollVote: (Long, Long) -> Unit = { _, _ -> },
    onDeleteMessageForFlux: (Long, MessageItemUi) -> Unit = { _, _ -> },
    onRefreshStickerSets: suspend () -> List<StickerSetUi> = onFetchStickerSets,
    onFetchStickerSetForPreview: suspend (Long, Long) -> StickerSetUi? = { _, _ -> null },
    onIsStickerSetSaved: (Long) -> Boolean = { false },
    onSaveStickerSet: suspend (StickerSetUi) -> Boolean = { false },
    onRemoveStickerSet: suspend (Long) -> Boolean = { false },
    onSendThreadComment: suspend (Long, Long, Long, String) -> Boolean = { _, _, _, _ -> false },
    onExportMessageFileToUri: suspend (Long, MessageItemUi, android.net.Uri) -> Boolean = { _, _, _ -> false },
    onSaveMessageToDownloads: suspend (Long, MessageItemUi) -> Boolean = { _, _ -> false },
    onSaveUrlMedia: suspend (String, Boolean) -> Boolean = { _, _ -> false },
    uploadProgressByMsgId: Map<Long, Float> = emptyMap(),
    scheduledMessages: List<MessageItemUi> = emptyList(),
    activeLiveLocation: com.flux.shared.max.MaxLiveLocationSession? = null,
    botCommands: List<com.flux.shared.max.MaxBotCommand> = emptyList(),
    animojiSets: List<StickerSetUi> = emptyList(),
    onFetchTrendingStickerSets: suspend () -> List<StickerSetUi> = { emptyList() },
    onSearchStickerSets: suspend (String) -> List<StickerSetUi> = { emptyList() },
    onRefreshScheduledMessages: (Long) -> Unit = {},
    onEditScheduledMessage: (Long, Long, String, Long) -> Unit = { _, _, _, _ -> },
    onCancelScheduledMessage: (Long, Long) -> Unit = { _, _ -> },
    onSendScheduledMessageNow: (Long, Long) -> Unit = { _, _ -> },
    onFetchBotCommands: (Long) -> Unit = {},
    onSendLiveLocation: (Long, Double, Double, Int, Double, String) -> Unit = { _, _, _, _, _, _ -> },
    onStopLiveLocation: (Long) -> Unit = {},
    onTriggerCallbackWithIntent: ((Long, Long, ByteArray, String) -> Unit)? = null,
    onDownloadMediaForMessage: ((Long, Long, MessageMediaUi, (String) -> Unit) -> Unit)? = null,
    onCancelMediaDownload: ((Long) -> Unit)? = null,
    onSubscribeChannel: ((Long) -> Unit)? = null,
    onUnsubscribeChannel: ((Long) -> Unit)? = null,
    onRetryFailedMessage: (Long, Long) -> Unit = { _, _ -> },
    onCancelFailedMessage: (Long, Long) -> Unit = { _, _ -> },
    extraPinnedMessages: List<MessageItemUi> = emptyList()
) {
    val context = LocalContext.current
    val inAppNotifier = LocalFluxInAppNotifier.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val fluxColors = LocalFluxColors.current
    val visual = LocalFluxVisualConfig.current
    val animMs = visual.animationDurationMillis.coerceAtLeast(1)
    val badgesSnap by FluxBadgesService.snapshot.collectAsState()
    val isPeerBannedInFlux = remember(chat?.peerUserId, badgesSnap.users) {
        chat?.peerUserId?.let { badgesSnap.users[it.toString()]?.banned == true } == true
    }

    var inputField by remember(chatId) {
        mutableStateOf(TextFieldValue(initialDraft, selection = TextRange(initialDraft.length)))
    }
    var groupMembers by remember(chatId) { mutableStateOf<List<com.example.data.ChatMemberUi>>(emptyList()) }

    DisposableEffect(chatId) {
        onWatchChat(chatId)
        onDispose {
            onSaveDraft(chatId, inputField.text)
            onCloseChatWatch(chatId)
        }
    }

    LaunchedEffect(chatId, chat?.kind) {
        if (chat?.kind == ChatKind.GROUP || chat?.kind == ChatKind.SUPERGROUP || chat?.kind == ChatKind.CHANNEL) {
            groupMembers = runCatching { onFetchChatMembers(chatId) }.getOrDefault(emptyList())
        }
        onRefreshScheduledMessages(chatId)
        onFetchBotCommands(chatId)
    }

    var showStickerCatalogSheet by remember { mutableStateOf(false) }
    var showScheduledQueueSheet by remember { mutableStateOf(false) }
    var showBotCommandsSheet by remember { mutableStateOf(false) }
    var showInteractiveLocationPicker by remember { mutableStateOf(false) }
    var locationPickerInitialCoords by remember { mutableStateOf(55.751244 to 37.618423) }
    var viewingLocationOnMap by remember { mutableStateOf<MessageMediaUi.Location?>(null) }

    LaunchedEffect(chatId, inputField.text) {
        kotlinx.coroutines.delay(900L)
        onSaveDraft(chatId, inputField.text)
    }
    val pendingEntities = remember { mutableStateListOf<TextEntityUi>() }
    var entitiesVersion by remember { mutableIntStateOf(0) }
    var lastNonEmptySelection by remember { mutableStateOf<TextRange?>(null) }
    var replyingTo by remember { mutableStateOf<MessageItemUi?>(null) }
    val isCopyProtected = chat?.noForwards == true
    var editingMessage by remember { mutableStateOf<MessageItemUi?>(null) }
    var forwardSourceMessages by remember { mutableStateOf<List<MessageItemUi>>(emptyList()) }
    var forwardHideAuthor by remember { mutableStateOf(false) }
    var selectedMessageIds by remember(chatId) { mutableStateOf<Set<Long>>(emptySet()) }
    var editHistoryDialogMessage by remember(chatId) { mutableStateOf<MessageItemUi?>(null) }
    var activeMediaEditor by remember { mutableStateOf<InAppMediaInput?>(null) }
    var previewPhotoViewerState by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }
    var previewRemoteVideoUrl by remember { mutableStateOf<String?>(null) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showTopMenu by remember { mutableStateOf(false) }
    var showQuickRepliesMenu by remember { mutableStateOf(false) }
    var showEmojiSheet by remember { mutableStateOf(false) }
    var showStickersSheet by remember { mutableStateOf(false) }
    var showGifSheet by remember { mutableStateOf(false) }
    var showPollDialog by remember { mutableStateOf(false) }
    var showPinnedMessagesSheet by remember(chatId) { mutableStateOf(false) }
    var backDispatched by remember(chatId) { mutableStateOf(false) }
    val triggerBackOnce: () -> Unit = {
        if (!backDispatched) {
            backDispatched = true
            onBack()
        }
    }
    var showVideoNoteRecorder by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var showInsertLinkDialog by remember { mutableStateOf(false) }
    var showContactPicker by remember { mutableStateOf(false) }
    var showAutoDeleteDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var isVideoNoteMode by remember { mutableStateOf(false) }
    var isRecordingLocked by remember { mutableStateOf(false) }
    var videoStopSignal by remember { mutableIntStateOf(0) }
    var videoCancelSignal by remember { mutableIntStateOf(0) }
    var activeCommentsPost by remember { mutableStateOf<MessageItemUi?>(null) }
    val hasLocalOverlayOpen = showPinnedMessagesSheet ||
        selectedMessageIds.isNotEmpty() ||
        forwardSourceMessages.isNotEmpty() ||
        showAttachMenu ||
        showEmojiSheet ||
        showStickersSheet ||
        showGifSheet ||
        showPollDialog ||
        showTopMenu ||
        activeCommentsPost != null
    BackHandler(enabled = !isSupportOnlyBannedMode && hasLocalOverlayOpen) {
        when {
            activeCommentsPost != null -> activeCommentsPost = null
            showPinnedMessagesSheet -> showPinnedMessagesSheet = false
            selectedMessageIds.isNotEmpty() -> selectedMessageIds = emptySet()
            forwardSourceMessages.isNotEmpty() -> forwardSourceMessages = emptyList()
            showAttachMenu -> showAttachMenu = false
            showEmojiSheet -> showEmojiSheet = false
            showStickersSheet -> showStickersSheet = false
            showGifSheet -> showGifSheet = false
            showPollDialog -> showPollDialog = false
            showTopMenu -> showTopMenu = false
        }
    }
    var previewStickerForPack by remember { mutableStateOf<MessageMediaUi.Sticker?>(null) }
    var pendingSaveFileMessage by remember { mutableStateOf<MessageItemUi?>(null) }
    val saveFileAsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { destUri ->
        val targetMsg = pendingSaveFileMessage
        pendingSaveFileMessage = null
        if (destUri != null && targetMsg != null) {
            scope.launch {
                onExportMessageFileToUri(chatId, targetMsg, destUri)
            }
        }
    }
    fun isExportableFileMessage(msg: MessageItemUi): Boolean = when (msg.media) {
        is MessageMediaUi.Document,
        is MessageMediaUi.Photo,
        is MessageMediaUi.Video,
        is MessageMediaUi.VideoNote,
        is MessageMediaUi.VoiceNote,
        is MessageMediaUi.Audio -> true
        else -> false
    }
    fun suggestedFileNameForMessage(msg: MessageItemUi): String {
        val raw = when (val m = msg.media) {
            is MessageMediaUi.Document -> m.fileName.ifBlank { "file_${msg.id}.bin" }
            is MessageMediaUi.Photo -> "photo_${msg.id}.jpg"
            is MessageMediaUi.Video -> "video_${msg.id}.mp4"
            is MessageMediaUi.VideoNote -> "videonote_${msg.id}.mp4"
            is MessageMediaUi.VoiceNote -> "voice_${msg.id}.m4a"
            is MessageMediaUi.Audio -> "${m.title.ifBlank { "audio_${msg.id}" }}.mp3"
            else -> "file_${msg.id}.bin"
        }
        return raw.replace(Regex("""[/\\:*?"<>|\r\n]"""), "_").trim().ifBlank { "file_${msg.id}.bin" }
    }
    var miniAppState by remember { mutableStateOf<Triple<String, String, Long>?>(null) }
    var showInChatSearch by remember { mutableStateOf(false) }
    var inChatQuery by remember { mutableStateOf("") }
    var inChatSearchResults by remember { mutableStateOf<List<MessageItemUi>>(emptyList()) }
    var pendingCallRequest by remember { mutableStateOf<Pair<Long, Boolean>?>(null) }
    var highlightedMessageId by remember(chatId) { mutableStateOf<Long?>(null) }
    var pendingJumpMessageId by remember(chatId) { mutableStateOf<Long?>(null) }
    var readStatusTargetMessage by remember(chatId) { mutableStateOf<MessageItemUi?>(null) }
    var readStatusResult by remember(chatId) { mutableStateOf<com.flux.shared.max.MaxMessageReadStatus?>(null) }
    var readStatusReactions by remember(chatId) { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var readStatusLoading by remember(chatId) { mutableStateOf(false) }
    var reactionsTargetMessage by remember(chatId) { mutableStateOf<MessageItemUi?>(null) }
    var reactionsFilterEmoji by remember(chatId) { mutableStateOf<String?>(null) }
    var reactionsResult by remember(chatId) { mutableStateOf<List<com.flux.shared.max.MaxMessageReactionUser>>(emptyList()) }
    var reactionsLoading by remember(chatId) { mutableStateOf(false) }
    fun openReactionsSheet(msg: MessageItemUi, initialEmoji: String? = null) {
        reactionsTargetMessage = msg
        reactionsFilterEmoji = initialEmoji
        reactionsResult = emptyList()
        reactionsLoading = true
        scope.launch {
            val loaded = runCatching {
                onFetchMessageReactions(chatId, msg.id)
            }.getOrDefault(emptyList())
            if (reactionsTargetMessage?.id == msg.id) {
                reactionsResult = loaded
                reactionsLoading = false
            }
        }
    }
    var lastSeenNewestMsgId by remember(chatId) { mutableStateOf<Long?>(null) }
    val composerFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(replyingTo?.id, editingMessage?.id) {
        if (replyingTo != null || editingMessage != null) {
            runCatching { composerFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    // Forum topics support
    var forumTopics by remember(chatId) { mutableStateOf<List<ForumTopicUi>>(emptyList()) }
    var selectedTopicId by remember(chatId) { mutableStateOf<Int?>(null) }
    var topicMessages by remember(chatId) { mutableStateOf<List<MessageItemUi>>(emptyList()) }
    var showCreateTopicDialog by remember { mutableStateOf(false) }

    LaunchedEffect(chatId, chat?.isForum) {
        if (chat?.isForum == true) {
            forumTopics = onFetchForumTopics(chatId)
        }
    }

    LaunchedEffect(chatId, selectedTopicId) {
        val tid = selectedTopicId
        topicMessages = if (tid != null) onFetchTopicMessages(chatId, tid) else emptyList()
    }

    // Voice recording state
    var isRecording by remember { mutableStateOf(false) }
    com.example.ui.components.KeepScreenOnEffect(enabled = isRecording)
    var recordSeconds by remember { mutableIntStateOf(0) }
    var recordStartedAtMs by remember { mutableStateOf(0L) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordedFilePath by remember { mutableStateOf<String?>(null) }

    // Voice playback state (supports pause, resume, seeking/scrubbing, and speed for ALL voice messages)
    var playingMessageId by remember { mutableStateOf<Long?>(null) }
    var voiceIsPlaying by remember { mutableStateOf(false) }
    var voiceIsBuffering by remember { mutableStateOf(false) }
    var voicePositionMs by remember { mutableIntStateOf(0) }
    var voiceDurationMs by remember { mutableIntStateOf(0) }
    var voiceSpeed by remember { mutableFloatStateOf(1.0f) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    LaunchedEffect(playingMessageId, voiceIsPlaying) {
        while (playingMessageId != null && voiceIsPlaying) {
            val mp = mediaPlayer
            if (mp != null) {
                runCatching {
                    if (mp.isPlaying) {
                        voicePositionMs = mp.currentPosition
                        val dur = mp.duration
                        if (dur > 0) voiceDurationMs = dur
                    }
                }
            }
            delay(100L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try { recorder?.release() } catch (_: Exception) {}
            try { mediaPlayer?.release() } catch (_: Exception) {}
        }
    }

    LaunchedEffect(isRecording, isVideoNoteMode) {
        if (isRecording) {
            recordSeconds = 0
            val action = if (isVideoNoteMode) "VIDEO_MSG" else "AUDIO"
            onTypingAction(chatId, action)
            while (isRecording) {
                delay(1000)
                recordSeconds++
                if (recordSeconds % 4 == 0) {
                    onTypingAction(chatId, action)
                }
            }
        }
    }

    val startVoiceRecording = {
        runCatching { recorder?.release() }
        recorder = null
        val outDir = File(context.cacheDir, "flux_voice").apply { mkdirs() }
        val outFile = File(outDir, "voice_${System.currentTimeMillis()}.m4a")
        val profiles = listOf(
            Triple(MediaRecorder.AudioSource.MIC, 44100, 64000),
            Triple(MediaRecorder.AudioSource.MIC, 16000, 32000),
            Triple(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000, 32000)
        )
        var startedRecorder: MediaRecorder? = null
        var lastError: Throwable? = null
        for ((audioSource, sampleRate, bitRate) in profiles) {
            var candidate: MediaRecorder? = null
            try {
                if (outFile.exists()) runCatching { outFile.delete() }
                candidate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    MediaRecorder(context)
                } else {
                    @Suppress("DEPRECATION")
                    MediaRecorder()
                }
                candidate.apply {
                    setAudioSource(audioSource)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setAudioChannels(1)
                    setAudioEncodingBitRate(bitRate)
                    setAudioSamplingRate(sampleRate)
                    setOutputFile(outFile.absolutePath)
                    prepare()
                    start()
                }
                startedRecorder = candidate
                break
            } catch (t: Throwable) {
                lastError = t
                runCatching { candidate?.release() }
            }
        }
        if (startedRecorder != null) {
            recorder = startedRecorder
            recordedFilePath = outFile.absolutePath
            recordStartedAtMs = System.currentTimeMillis()
            isRecording = true
        } else {
            recorder = null
            recordedFilePath = null
            isRecording = false
            inAppNotifier.show(
                "Не удалось начать запись голосового${lastError?.message?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: ""}"
            )
        }
    }

    val stopVoiceRecording: (Boolean) -> Unit = { send ->
        val elapsedMs = System.currentTimeMillis() - recordStartedAtMs
        val currentRecorder = recorder
        recorder = null
        val path = recordedFilePath
        recordedFilePath = null
        val dur = maxOf(recordSeconds, ((elapsedMs + 499L) / 1000L).toInt()).coerceAtLeast(1)
        isRecording = false
        var stoppedCleanly = false
        if (currentRecorder != null) {
            try {
                if (elapsedMs >= 250L) {
                    currentRecorder.stop()
                    stoppedCleanly = true
                }
            } catch (_: Exception) {
                stoppedCleanly = false
            } finally {
                runCatching { currentRecorder.release() }
            }
        }
        val file = path?.let { File(it) }
        if (send && stoppedCleanly && elapsedMs >= 300L && file != null && file.exists() && file.length() > 128L) {
            onSendVoiceFile(chatId, file.absolutePath, dur)
        } else {
            if (send && elapsedMs < 300L) {
                inAppNotifier.show("Удерживайте кнопку дольше для записи")
            }
            if (file != null && file.exists()) {
                runCatching { file.delete() }
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pendingCall = pendingCallRequest
        if (pendingCall != null) {
            pendingCallRequest = null
            if (granted) onStartCall(pendingCall.first, pendingCall.second)
        } else if (granted && !isVideoNoteMode) {
            isRecordingLocked = false
            startVoiceRecording()
        }
    }

    val videoNotePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val camOk = perms[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val audOk = perms[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (camOk && audOk && isVideoNoteMode) {
            isRecordingLocked = false
            isRecording = true
        } else if (!camOk || !audOk) {
            inAppNotifier.show("Разрешите доступ к камере и микрофону для записи кружков")
        }
    }

    @SuppressLint("MissingPermission")
    fun openInteractiveLocationPickerWithGps() {
        val fineOk = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarseOk = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fineOk || coarseOk) {
            val fused = LocationServices.getFusedLocationProviderClient(context)
            fused.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) {
                    locationPickerInitialCoords = loc.latitude to loc.longitude
                } else {
                    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                    val fallback = lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                        ?: lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    if (fallback != null) {
                        locationPickerInitialCoords = fallback.latitude to fallback.longitude
                    }
                }
                showInteractiveLocationPicker = true
            }.addOnFailureListener {
                showInteractiveLocationPicker = true
            }
        } else {
            showInteractiveLocationPicker = true
        }
    }

    val locationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        openInteractiveLocationPickerWithGps()
    }

    val startCallWithMicCheck: (Long, Boolean) -> Unit = { uid, isVideo ->
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            onStartCall(uid, isVideo)
        } else {
            pendingCallRequest = uid to isVideo
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    var pendingAlbumUris by remember { mutableStateOf<List<android.net.Uri>>(emptyList()) }
    var pendingAlbumCaption by remember { mutableStateOf("") }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        if (uris.size == 1) {
            val uri = uris.first()
            scope.launch {
                val mime = context.contentResolver.getType(uri).orEmpty()
                val isVideo = mime.startsWith("video/")
                FluxRecentGalleryStore.recordUri(context, uri, isVideo)
                val file = withContext(Dispatchers.IO) {
                    MaxUiHelpers.copyUriToTempFile(context, uri, if (isVideo) "vid" else "img")
                }
                if (file != null) {
                    FluxRecentGalleryStore.recordFile(context, file, isVideo)
                    activeMediaEditor = if (isVideo) {
                        InAppMediaInput.VideoSingle(file.absolutePath, startInEditor = true)
                    } else {
                        InAppMediaInput.PhotoGallery(listOf(file.absolutePath), 0, startInEditor = true)
                    }
                }
            }
        } else if (uris.size > 1) {
            uris.forEach { u ->
                val isVid = context.contentResolver.getType(u).orEmpty().startsWith("video/")
                FluxRecentGalleryStore.recordUri(context, u, isVid)
            }
            pendingAlbumUris = uris
            pendingAlbumCaption = ""
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onSendAudioUri(chatId, uri, selectedTopicId)
    }

    val docPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onSendDocumentUri(chatId, uri)
    }

    val rawEffectiveMessages = if (selectedTopicId != null) topicMessages else messages
    val effectiveMessages = remember(rawEffectiveMessages, badgesSnap.deleted) {
        if (badgesSnap.deleted.isEmpty()) rawEffectiveMessages
        else rawEffectiveMessages.filterNot { it.id.toString() in badgesSnap.deleted }
    }
    val listState = rememberLazyListState()
    val reversedMessages = remember(effectiveMessages) {
        effectiveMessages.distinctBy { it.id }.asReversed()
    }
    val pinnedMessages = remember(effectiveMessages, extraPinnedMessages) {
        val byId = LinkedHashMap<Long, MessageItemUi>()
        extraPinnedMessages.forEach { pm -> byId[pm.id] = pm.copy(isPinned = true) }
        effectiveMessages.filter { it.isPinned }.forEach { pm -> byId[pm.id] = pm }
        byId.values.sortedBy { it.timestampMs.takeIf { ts -> ts > 0L } ?: (it.timestamp * 1000L) }
    }
    var activePinnedIndex by remember(chatId, pinnedMessages.size) {
        mutableStateOf((pinnedMessages.size - 1).coerceAtLeast(0))
    }
    val pinnedMessage = pinnedMessages.getOrNull(activePinnedIndex.coerceIn(0, (pinnedMessages.size - 1).coerceAtLeast(0)))
        ?: pinnedMessages.lastOrNull()
    val showScrollToBottom by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 1 }
    }

    fun jumpToMessage(targetId: Long) {
        if (targetId == 0L) return
        val idx = reversedMessages.indexOfFirst { it.id == targetId }
        if (idx >= 0) {
            pendingJumpMessageId = null
            scope.launch {
                listState.animateScrollToItem(idx)
                highlightedMessageId = targetId
                delay(1700L)
                if (highlightedMessageId == targetId) highlightedMessageId = null
            }
        } else {
            pendingJumpMessageId = targetId
            val targetTsMs = pinnedMessages.firstOrNull { it.id == targetId }?.let {
                it.timestampMs.takeIf { ts -> ts > 0L } ?: (it.timestamp * 1000L)
            } ?: 0L
            scope.launch {
                val loadedAround = runCatching { onLoadMessagesAround(chatId, targetId, targetTsMs) }.getOrDefault(false)
                if (!loadedAround) {
                    val oldestId = reversedMessages.lastOrNull()?.id
                    if (oldestId != null) {
                        onLoadOlder(chatId, oldestId)
                    }
                }
            }
        }
    }

    LaunchedEffect(chatId, initialJumpMessageId) {
        if (initialJumpMessageId != 0L) {
            delay(250L)
            jumpToMessage(initialJumpMessageId)
        }
    }

    LaunchedEffect(reversedMessages.size, pendingJumpMessageId) {
        val targetId = pendingJumpMessageId ?: return@LaunchedEffect
        val idx = reversedMessages.indexOfFirst { it.id == targetId }
        if (idx >= 0) {
            pendingJumpMessageId = null
            listState.animateScrollToItem(idx)
            highlightedMessageId = targetId
            delay(1700L)
            if (highlightedMessageId == targetId) highlightedMessageId = null
        }
    }

    var initialUnreadSnapshot by remember(chatId) { mutableIntStateOf(chat?.unreadCount ?: 0) }
    var hasAppliedInitialUnreadScroll by remember(chatId) { mutableStateOf(false) }
    LaunchedEffect(chatId, chat?.unreadCount) {
        val currentUnread = chat?.unreadCount ?: 0
        if (!hasAppliedInitialUnreadScroll && initialUnreadSnapshot == 0 && currentUnread > 0) {
            initialUnreadSnapshot = currentUnread
        }
    }
    val firstUnreadMessageId = remember(effectiveMessages, initialUnreadSnapshot) {
        if (initialUnreadSnapshot <= 0 || effectiveMessages.isEmpty()) {
            null
        } else {
            val count = initialUnreadSnapshot.coerceAtMost(effectiveMessages.size)
            val unreadTail = effectiveMessages.takeLast(count)
            unreadTail.firstOrNull { !it.isOutgoing }?.id ?: unreadTail.firstOrNull()?.id
        }
    }

    LaunchedEffect(chatId, reversedMessages.size, firstUnreadMessageId, initialJumpMessageId) {
        if (!hasAppliedInitialUnreadScroll && initialJumpMessageId == 0L && reversedMessages.isNotEmpty()) {
            val unreadId = firstUnreadMessageId
            if (unreadId != null) {
                val idx = reversedMessages.indexOfFirst { it.id == unreadId }
                if (idx >= 0) {
                    hasAppliedInitialUnreadScroll = true
                    listState.scrollToItem(idx)
                }
            } else {
                hasAppliedInitialUnreadScroll = true
            }
        }
    }

    LaunchedEffect(reversedMessages.firstOrNull()?.id, reversedMessages.size) {
        val newest = reversedMessages.firstOrNull() ?: return@LaunchedEffect
        val prevId = lastSeenNewestMsgId
        if (prevId == null) {
            lastSeenNewestMsgId = newest.id
        } else if (newest.id != prevId) {
            lastSeenNewestMsgId = newest.id
            if (newest.isOutgoing || listState.firstVisibleItemIndex <= 3) {
                listState.animateScrollToItem(0)
            }
        }
    }

    val isAtBottom by remember {
        derivedStateOf { listState.firstVisibleItemIndex <= 1 }
    }
    LaunchedEffect(chatId, isAtBottom, hasAppliedInitialUnreadScroll, messages.lastOrNull()?.id, messages.size) {
        if (messages.isNotEmpty() && isAtBottom && (hasAppliedInitialUnreadScroll || initialUnreadSnapshot == 0)) {
            onMarkVisible(chatId, messages.takeLast(10).map { it.id })
        }
    }

    var topOverlayHeightPx by remember { mutableIntStateOf(0) }
    val topOverlayHeightDp = with(LocalDensity.current) { topOverlayHeightPx.toDp() }

    // Swipe left-to-right to exit chat (only outside Android system gesture back zone to prevent double-back pops)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val swipeBackDensity = LocalDensity.current
        val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
        val systemGestureLeftPx = WindowInsets.systemGestures.getLeft(swipeBackDensity, layoutDirection).toFloat()
        val swipeBackThresholdPx = remember(swipeBackDensity) { with(swipeBackDensity) { 84.dp.toPx() } }
        val swipeBackEdgePx = remember(swipeBackDensity) { with(swipeBackDensity) { 48.dp.toPx() } }
        val swipeBackMaxPx = remember(constraints.maxWidth, swipeBackDensity) {
            constraints.maxWidth.toFloat().coerceAtLeast(with(swipeBackDensity) { 360.dp.toPx() })
        }
        val exitSwipeOffset = remember(chatId) { Animatable(0f) }
        var exitSwipeHapticFired by remember(chatId) { mutableStateOf(false) }
        val swipeBackHaptic = LocalHapticFeedback.current
        val canSwipeBack = !isSupportOnlyBannedMode &&
            selectedMessageIds.isEmpty() &&
            !isRecording &&
            !showPinnedMessagesSheet &&
            !backDispatched &&
            systemGestureLeftPx <= 0f
        LaunchedEffect(chatId) {
            exitSwipeOffset.snapTo(0f)
        }

        val handleSwipeBackDrag: (Float) -> Unit = { delta ->
            if (canSwipeBack) {
                val next = (exitSwipeOffset.value + delta).coerceIn(0f, swipeBackMaxPx)
                if (next >= swipeBackThresholdPx && !exitSwipeHapticFired) {
                    exitSwipeHapticFired = true
                    swipeBackHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                scope.launch { exitSwipeOffset.snapTo(next) }
            }
        }
        val handleSwipeBackEnd: () -> Unit = {
            val shouldExit = exitSwipeOffset.value >= swipeBackThresholdPx && canSwipeBack
            exitSwipeHapticFired = false
            if (shouldExit) {
                scope.launch {
                    if (!visual.isUltraLite) {
                        exitSwipeOffset.animateTo(
                            targetValue = swipeBackMaxPx,
                            animationSpec = tween(140, easing = FastOutSlowInEasing)
                        )
                    } else {
                        exitSwipeOffset.snapTo(swipeBackMaxPx)
                    }
                    // Keep offset off-screen while NavHost pops this route so the chat never flashes back
                    // onto the screen and slides out a second time.
                    triggerBackOnce()
                }
            } else {
                scope.launch {
                    if (visual.isUltraLite) {
                        exitSwipeOffset.snapTo(0f)
                    } else {
                        exitSwipeOffset.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium))
                    }
                }
            }
        }
        val handleSwipeBackCancel: () -> Unit = {
            exitSwipeHapticFired = false
            if (!backDispatched) {
                scope.launch { exitSwipeOffset.snapTo(0f) }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(chatId, canSwipeBack, swipeBackEdgePx) {
                    if (!canSwipeBack) return@pointerInput
                    var draggingFromEdge = false
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            draggingFromEdge = startOffset.x <= swipeBackEdgePx
                        },
                        onDragEnd = {
                            if (draggingFromEdge) handleSwipeBackEnd()
                            draggingFromEdge = false
                        },
                        onDragCancel = {
                            if (draggingFromEdge) handleSwipeBackCancel()
                            draggingFromEdge = false
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            if (draggingFromEdge) {
                                handleSwipeBackDrag(dragAmount)
                            }
                        }
                    )
                }
        ) {
            // Zero-recomposition GPU scrim while swiping back from left edge
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = (exitSwipeOffset.value / swipeBackMaxPx).coerceIn(0f, 1f)
                        alpha = if (p > 0.001f) 0.24f * (1f - p) else 0f
                    }
                    .background(Color.Black)
            )
            Scaffold(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = exitSwipeOffset.value },
                containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            val isSelectionBarActive = selectedMessageIds.isNotEmpty()
            val isReadOnlyChannel = chat?.kind == ChatKind.CHANNEL && (!chat.canWrite || !chat.isSubscribed) && !isSupportOnlyBannedMode
            val useTransparentBottomContainer = isSelectionBarActive || isReadOnlyChannel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (useTransparentBottomContainer) Color.Transparent
                        else MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                    )
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                if (!useTransparentBottomContainer && !visual.isNewDesign) {
                    HorizontalDivider(
                        thickness = 0.75.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)
                    )
                }

                if (isSelectionBarActive) {
                    val chosenMsgs = effectiveMessages.filter { it.id in selectedMessageIds }
                    val singleSelected = if (chosenMsgs.size == 1) chosenMsgs.first() else null
                    val hasCopyableText = !isCopyProtected && chosenMsgs.any { it.text.isNotBlank() }
                    val hasDeletableOutgoing = chosenMsgs.any { it.isOutgoing }
                    val glassPillBg = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f)
                    val glassPillBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (singleSelected != null && !isReadOnlyChannel) {
                            Surface(
                                shape = CircleShape,
                                color = glassPillBg,
                                border = BorderStroke(0.8.dp, glassPillBorder),
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        replyingTo = singleSelected
                                        selectedMessageIds = emptySet()
                                    }
                                    .testTag("selection_bottom_reply_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(FluxIcons.Reply, contentDescription = strings.reply, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.reply, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        if (hasCopyableText) {
                            Surface(
                                shape = CircleShape,
                                color = glassPillBg,
                                border = BorderStroke(0.8.dp, glassPillBorder),
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        val joined = chosenMsgs.filter { it.text.isNotBlank() }.joinToString("\n") { it.text }
                                        if (joined.isNotBlank()) clipboard.setText(AnnotatedString(joined))
                                        selectedMessageIds = emptySet()
                                    }
                                    .testTag("selection_bottom_copy_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(FluxIcons.Copy, contentDescription = strings.copy, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Копировать", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        if (!isCopyProtected && chosenMsgs.isNotEmpty()) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
                                shadowElevation = 5.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        forwardHideAuthor = false
                                        forwardSourceMessages = chosenMsgs
                                    }
                                    .testTag("selection_bottom_forward_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(FluxIcons.Forward, contentDescription = strings.forward, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.forward, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        if (hasDeletableOutgoing) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f),
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f)),
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        chosenMsgs.filter { it.isOutgoing }.forEach { m -> onDeleteMessage(chatId, m.id, true) }
                                        selectedMessageIds = emptySet()
                                    }
                                    .testTag("selection_bottom_delete_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = strings.deleteForAll, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                } else if (isReadOnlyChannel && chat != null) {
                    val channelGlassBg = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f)
                    val channelGlassBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f)
                    if (!chat.isSubscribed) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
                                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.18f)),
                                shadowElevation = 6.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(CircleShape)
                                    .clickable { onSubscribeChannel?.invoke(chatId) }
                                    .testTag("channel_subscribe_bar_button")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 12.dp)) {
                                    Text(
                                        text = "Подписаться",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                    } else {
                        val muted = chat.isMuted
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = channelGlassBg,
                                border = BorderStroke(0.8.dp, channelGlassBorder),
                                shadowElevation = 5.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(CircleShape)
                                    .clickable { onToggleMute(chatId, !muted) }
                                    .testTag("channel_toggle_mute_bar")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (muted) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (muted) "Включить звук" else "Уведомления",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (onUnsubscribeChannel != null && !chat.canWrite) {
                                Surface(
                                    shape = CircleShape,
                                    color = channelGlassBg,
                                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.30f)),
                                    shadowElevation = 5.dp,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(CircleShape)
                                        .clickable { onUnsubscribeChannel(chatId) }
                                        .testTag("channel_unsubscribe_bar_button")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                    ) {
                                        Text(
                                            text = "Выйти",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                // Active reply/edit banner is rendered inside the unified dark-glass composer capsule below
                val activeBanner = editingMessage ?: replyingTo

                val effectiveSel = when {
                    inputField.selection.length > 0 -> inputField.selection
                    lastNonEmptySelection != null -> lastNonEmptySelection!!
                    else -> null
                }
                val hasActiveSelection = inputField.selection.length > 0
                val selectionStart = effectiveSel?.min?.coerceIn(0, inputField.text.length) ?: 0
                val selectionEnd = effectiveSel?.max?.coerceIn(selectionStart, inputField.text.length) ?: inputField.text.length
                val activeFormatKinds = remember(entitiesVersion, selectionStart, selectionEnd, inputField.text.length) {
                    pendingEntities.filter { e ->
                        val eEnd = e.offset + e.length
                        selectionEnd > selectionStart && e.offset <= selectionStart && eEnd >= selectionEnd
                    }.map { it.kind }.toSet()
                }

                AnimatedVisibility(
                    visible = inputField.text.isNotEmpty(),
                    enter = fadeIn(tween(animMs, easing = FastOutSlowInEasing)) + expandVertically(tween(animMs, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween((animMs * 0.65f).toInt().coerceAtLeast(1))) + shrinkVertically(tween((animMs * 0.65f).toInt().coerceAtLeast(1)))
                ) {
                    ChatFormattingToolbar(
                        entitiesCount = pendingEntities.size,
                        activeKinds = activeFormatKinds,
                        hasSelection = hasActiveSelection,
                        showSchedule = editingMessage == null,
                        onApplyFormat = { kind ->
                            val txt = inputField.text
                            if (txt.isNotEmpty()) {
                                val sel = when {
                                    inputField.selection.length > 0 -> inputField.selection
                                    lastNonEmptySelection != null -> lastNonEmptySelection!!
                                    else -> TextRange(0, txt.length)
                                }
                                val start = sel.min.coerceIn(0, txt.length)
                                val end = sel.max.coerceIn(start, txt.length)
                                val len = (end - start).coerceAtLeast(0)
                                if (len > 0) {
                                    val alreadyCovered = pendingEntities.any { e ->
                                        e.kind == kind && e.offset <= start && (e.offset + e.length) >= end
                                    }
                                    val preservedPieces = mutableListOf<TextEntityUi>()
                                    val iter = pendingEntities.iterator()
                                    while (iter.hasNext()) {
                                        val e = iter.next()
                                        val eEnd = e.offset + e.length
                                        if (e.kind == kind && e.offset < end && eEnd > start) {
                                            iter.remove()
                                            if (alreadyCovered) {
                                                // Split outside the toggled selection so rest stays formatted
                                                if (e.offset < start) {
                                                    preservedPieces.add(e.copy(offset = e.offset, length = start - e.offset))
                                                }
                                                if (eEnd > end) {
                                                    preservedPieces.add(e.copy(offset = end, length = eEnd - end))
                                                }
                                            }
                                        }
                                    }
                                    pendingEntities.addAll(preservedPieces)
                                    if (!alreadyCovered) {
                                        pendingEntities.add(TextEntityUi(start, len, kind))
                                    }
                                    entitiesVersion++
                                    // Keep the selected range highlighted so user can stack Bold + Italic easily
                                    if (sel.length > 0) {
                                        val keepRange = TextRange(start, end)
                                        lastNonEmptySelection = keepRange
                                        if (inputField.selection != keepRange) {
                                            inputField = inputField.copy(selection = keepRange)
                                        }
                                    }
                                }
                            }
                        },
                        onInsertLink = { showInsertLinkDialog = true },
                        onClearFormats = {
                            pendingEntities.clear()
                            entitiesVersion++
                        },
                        onOpenScheduleDialog = { showScheduleDialog = true },
                        strings = strings
                    )
                }

                // Full-width Telegram-style @mention member picker above composer (works in groups even if CHAT_MEMBERS is partial)
                val activeMentionQuery = remember(inputField.text, inputField.selection) {
                    val cursor = inputField.selection.end.coerceIn(0, inputField.text.length)
                    val before = inputField.text.substring(0, cursor)
                    val atIdx = before.lastIndexOf('@')
                    if (atIdx >= 0 && (atIdx == 0 || before[atIdx - 1].isWhitespace())) {
                        val token = before.substring(atIdx + 1)
                        if (!token.contains(' ') && !token.contains('\n')) token else null
                    } else null
                }
                val isGroupLikeChat = chat?.kind == ChatKind.GROUP || chat?.kind == ChatKind.SUPERGROUP || chat?.kind == ChatKind.CHANNEL
                LaunchedEffect(activeMentionQuery != null, groupMembers.isEmpty(), chatId) {
                    if (activeMentionQuery != null && isGroupLikeChat && groupMembers.isEmpty()) {
                        val fetched = runCatching { onFetchChatMembers(chatId) }.getOrDefault(emptyList())
                        if (fetched.isNotEmpty()) groupMembers = fetched
                    }
                }
                val mentionCandidates: List<ChatMemberUi> = remember(groupMembers, effectiveMessages, isGroupLikeChat) {
                    if (!isGroupLikeChat) emptyList()
                    else {
                        val byId = LinkedHashMap<Long, ChatMemberUi>()
                        groupMembers.forEach { m ->
                            if (m.displayName.isNotBlank()) {
                                byId[m.userId] = m
                            }
                        }
                        effectiveMessages.asReversed().forEach { msg ->
                            val sid = msg.sender.id
                            if (!msg.isOutgoing && sid > 0L && !byId.containsKey(sid) && msg.senderName.isNotBlank()) {
                                byId[sid] = ChatMemberUi(
                                    userId = sid,
                                    displayName = msg.senderName,
                                    avatarPath = msg.senderAvatarPath,
                                    roleLabel = "",
                                    isOnline = false
                                )
                            }
                        }
                        byId.values.toList()
                    }
                }
                val filteredMentionMembers = remember(activeMentionQuery, mentionCandidates) {
                    if (activeMentionQuery == null || mentionCandidates.isEmpty()) emptyList()
                    else mentionCandidates.filter { m ->
                        activeMentionQuery.isEmpty() ||
                            m.displayName.contains(activeMentionQuery, ignoreCase = true) ||
                            m.displayName.replace(" ", "_").contains(activeMentionQuery, ignoreCase = true)
                    }.take(12)
                }
                if (filteredMentionMembers.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("group_mentions_picker")
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 210.dp)
                                .padding(vertical = 4.dp)
                        ) {
                            items(filteredMentionMembers, key = { it.userId }) { member ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val cursor = inputField.selection.end.coerceIn(0, inputField.text.length)
                                            val before = inputField.text.substring(0, cursor)
                                            val after = inputField.text.substring(cursor)
                                            val atIdx = before.lastIndexOf('@')
                                            if (atIdx >= 0) {
                                                val cleanDisplay = member.displayName.trim().ifBlank { "user${member.userId}" }
                                                val mentionToken = "@$cleanDisplay"
                                                val insert = "$mentionToken "
                                                val updated = before.substring(0, atIdx) + insert + after
                                                val replacedLen = cursor - atIdx
                                                val delta = insert.length - replacedLen
                                                val shifted = pendingEntities.mapNotNull { e ->
                                                    val eStart = e.offset
                                                    val eEnd = e.offset + e.length
                                                    when {
                                                        eEnd <= atIdx -> e
                                                        eStart >= cursor -> e.copy(offset = (eStart + delta).coerceAtLeast(0))
                                                        else -> null
                                                    }
                                                }
                                                pendingEntities.clear()
                                                pendingEntities.addAll(shifted)
                                                pendingEntities.add(
                                                    TextEntityUi(
                                                        offset = atIdx,
                                                        length = mentionToken.length,
                                                        kind = TextEntityKind.MENTION,
                                                        url = "https://max.ru/u/${member.userId}",
                                                        entityId = member.userId
                                                    )
                                                )
                                                entitiesVersion++
                                                val newCursor = atIdx + insert.length
                                                inputField = TextFieldValue(updated, selection = TextRange(newCursor))
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    FluxAvatar(
                                        title = member.displayName,
                                        localPath = member.avatarPath,
                                        size = 34.dp,
                                        isOnline = member.isOnline
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = member.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = member.roleLabel.ifBlank { "@${member.displayName.trim().replace(Regex("\\s+"), "_")}" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (member.roleLabel.isNotBlank()) {
                                        Text(
                                            text = member.roleLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isRecording) {
                        Box(modifier = Modifier.weight(1f)) {
                            RecordingBottomStrip(
                                seconds = recordSeconds,
                                isLocked = isRecordingLocked,
                                isVideoMode = isVideoNoteMode,
                                strings = strings,
                                onCancel = {
                                    if (isVideoNoteMode) {
                                        videoCancelSignal++
                                        isRecording = false
                                        isRecordingLocked = false
                                    } else {
                                        isRecordingLocked = false
                                        stopVoiceRecording(false)
                                    }
                                },
                                onSend = {
                                    if (isVideoNoteMode) {
                                        videoStopSignal++
                                    } else {
                                        isRecordingLocked = false
                                        stopVoiceRecording(true)
                                    }
                                }
                            )
                        }
                    } else {
                        val composerEntitiesSnapshot = remember(entitiesVersion) { pendingEntities.toList() }
                        val composerCodeBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                        val composerSpoilerBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        val composerLinkColor = MaterialTheme.colorScheme.primary
                        val composerTransformation = remember(entitiesVersion, composerEntitiesSnapshot, composerCodeBg, composerSpoilerBg, composerLinkColor) {
                            VisualTransformation { raw ->
                                if (composerEntitiesSnapshot.isEmpty()) {
                                    TransformedText(raw, OffsetMapping.Identity)
                                } else {
                                    val styled = buildFormattedMessageAnnotatedString(
                                        rawText = raw.text,
                                        rawEntities = composerEntitiesSnapshot,
                                        baseColor = Color.Unspecified,
                                        linkColor = composerLinkColor,
                                        codeBgColor = composerCodeBg,
                                        spoilerBgColor = composerSpoilerBg,
                                        spoilerRevealed = false,
                                        hideSpoilerText = false,
                                        includeAutoLinks = false,
                                        allowMarkdownFallback = false
                                    )
                                    TransformedText(styled, OffsetMapping.Identity)
                                }
                            }
                        }

                        // Unified composer capsule (flat surfaceContainerHighest pill in New design)
                        Surface(
                            shape = RoundedCornerShape(if (visual.isNewDesign) 24.dp else 26.dp),
                            color = if (visual.isNewDesign) {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)
                            },
                            border = if (visual.isNewDesign) null else BorderStroke(
                                0.75.dp,
                                if (activeBanner != null) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
                                }
                            ),
                            shadowElevation = if (visual.isNewDesign) 0.dp else 3.dp,
                            modifier = Modifier
                                .weight(1f)
                                .animateContentSize(tween(animMs, easing = FastOutSlowInEasing))
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                if (activeBanner != null) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 2.dp, top = 6.dp, bottom = 4.dp)
                                            .testTag("composer_reply_edit_banner"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (editingMessage != null) FluxIcons.Edit else FluxIcons.Reply,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                        ) {
                                            com.example.ui.components.AppleEmojiText(
                                                text = if (editingMessage != null) {
                                                    strings.edit
                                                } else {
                                                    "В ответ ${activeBanner.senderName.ifBlank { strings.reply }}"
                                                },
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            com.example.ui.components.AppleEmojiText(
                                                text = activeBanner.text.ifBlank { messageMediaPreviewLabel(activeBanner, strings) },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                val wasEditing = editingMessage != null
                                                replyingTo = null
                                                editingMessage = null
                                                if (wasEditing) {
                                                    inputField = TextFieldValue("")
                                                    pendingEntities.clear()
                                                }
                                            },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("composer_reply_edit_close")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = strings.cancel,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .padding(horizontal = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { showEmojiSheet = true },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("emoji_stickers_button")
                                    ) {
                                        Icon(
                                            imageVector = FluxIcons.StickerFace,
                                            contentDescription = strings.emojiTab,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    if (!chat?.webAppUrl.isNullOrBlank()) {
                                        IconButton(
                                            onClick = {
                                                scope.launch {
                                                    val botUid = chat?.peerUserId ?: 0L
                                                    val resolvedUrl = onOpenMiniApp(
                                                        chatId,
                                                        botUid,
                                                        chat?.webAppUrl.orEmpty()
                                                    )
                                                    if (!resolvedUrl.isNullOrBlank()) {
                                                        miniAppState = Triple(chat?.title ?: strings.openMiniApp, resolvedUrl, botUid)
                                                    }
                                                }
                                            },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("bot_composer_miniapp_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Widgets,
                                                contentDescription = strings.openMiniApp,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    if (scheduledMessages.isNotEmpty()) {
                                        IconButton(
                                            onClick = { showScheduledQueueSheet = true },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("scheduled_messages_queue_button")
                                        ) {
                                            Box(contentAlignment = Alignment.TopEnd) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Schedule,
                                                    contentDescription = "Отложенные сообщения",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Surface(
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.primary
                                                ) {
                                                    Text(
                                                        text = "${scheduledMessages.size}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontSize = 9.sp,
                                                        color = MaterialTheme.colorScheme.onPrimary,
                                                        modifier = Modifier.padding(horizontal = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (quickReplies.isNotEmpty()) {
                                        Box {
                                            IconButton(
                                                onClick = { showQuickRepliesMenu = true },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("quick_replies_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.FlashOn,
                                                    contentDescription = strings.quickRepliesLabel,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = showQuickRepliesMenu,
                                                onDismissRequest = { showQuickRepliesMenu = false }
                                            ) {
                                                quickReplies.forEach { template ->
                                                    DropdownMenuItem(
                                                        text = { Text(template, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                        onClick = {
                                                            showQuickRepliesMenu = false
                                                            inputField = TextFieldValue(template)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 2.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (inputField.text.isEmpty()) {
                                            Text(
                                                text = strings.messagePlaceholder,
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        BasicTextField(
                                            value = inputField,
                                            onValueChange = { next ->
                                                val prevText = inputField.text
                                                inputField = next
                                                if (next.selection.length > 0) {
                                                    lastNonEmptySelection = next.selection
                                                } else if (next.text != prevText) {
                                                    lastNonEmptySelection = null
                                                }
                                                if (next.text.isEmpty()) {
                                                    pendingEntities.clear()
                                                    lastNonEmptySelection = null
                                                    entitiesVersion++
                                                } else {
                                                    if (next.text != prevText && pendingEntities.isNotEmpty()) {
                                                        val oldLen = prevText.length
                                                        val newLen = next.text.length
                                                        var prefix = 0
                                                        while (prefix < oldLen && prefix < newLen && prevText[prefix] == next.text[prefix]) {
                                                            prefix++
                                                        }
                                                        var suffix = 0
                                                        while (suffix < (oldLen - prefix) && suffix < (newLen - prefix) &&
                                                            prevText[oldLen - 1 - suffix] == next.text[newLen - 1 - suffix]
                                                        ) {
                                                            suffix++
                                                        }
                                                        val editStart = prefix
                                                        val oldEditEnd = oldLen - suffix
                                                        val newEditEnd = newLen - suffix
                                                        val delta = newEditEnd - oldEditEnd

                                                        val updated = pendingEntities.mapNotNull { e ->
                                                            val eStart = e.offset
                                                            val eEnd = e.offset + e.length
                                                            val newStart: Int
                                                            val newEnd: Int
                                                            when {
                                                                eStart == 0 && eEnd == oldLen && delta > 0 -> {
                                                                    newStart = 0
                                                                    newEnd = newLen
                                                                }
                                                                eEnd <= editStart -> {
                                                                    newStart = eStart
                                                                    newEnd = eEnd
                                                                }
                                                                eStart >= oldEditEnd -> {
                                                                    newStart = (eStart + delta).coerceIn(0, newLen)
                                                                    newEnd = (eEnd + delta).coerceIn(newStart, newLen)
                                                                }
                                                                else -> {
                                                                    newStart = if (eStart < editStart) eStart else newEditEnd.coerceIn(0, newLen)
                                                                    newEnd = if (eEnd > oldEditEnd) (eEnd + delta).coerceIn(newStart, newLen) else editStart.coerceIn(newStart, newLen)
                                                                }
                                                            }
                                                            val len = newEnd - newStart
                                                            if (len <= 0) {
                                                                null
                                                            } else if (e.kind == TextEntityKind.MENTION && (newStart >= newLen || next.text[newStart] != '@')) {
                                                                null
                                                            } else {
                                                                e.copy(offset = newStart, length = len)
                                                            }
                                                        }
                                                        pendingEntities.clear()
                                                        pendingEntities.addAll(updated)
                                                        entitiesVersion++
                                                    }
                                                    onTyping(chatId)
                                                }
                                            },
                                            visualTransformation = composerTransformation,
                                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                                color = MaterialTheme.colorScheme.onSurface
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            keyboardOptions = KeyboardOptions(
                                                capitalization = KeyboardCapitalization.Sentences,
                                                autoCorrectEnabled = true,
                                                keyboardType = KeyboardType.Text
                                            ),
                                            maxLines = 5,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .focusRequester(composerFocusRequester)
                                                .testTag("message_input")
                                        )
                                    }

                                    IconButton(
                                        onClick = { showAttachMenu = true },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("attach_button")
                                    ) {
                                        Icon(
                                            imageVector = FluxIcons.Paperclip,
                                            contentDescription = strings.sendFile,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (inputField.text.isNotBlank() && !isRecording) {
                        val animojiIdx = com.example.ui.components.LocalFluxAnimojiIndex.current
                        val sendAction: () -> Unit = {
                            val msgToEdit = editingMessage
                            val rawText = inputField.text
                            val trimmedText = rawText.trim()
                            val leadingTrim = rawText.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
                            val baseEntities = pendingEntities.mapNotNull { e ->
                                val newOffset = (e.offset - leadingTrim).coerceAtLeast(0)
                                val maxLen = (trimmedText.length - newOffset).coerceAtLeast(0)
                                val newLen = e.length.coerceAtMost(maxLen)
                                if (newLen > 0) e.copy(offset = newOffset, length = newLen) else null
                            }.toMutableList()
                            // Auto-attach real MAX server ANIMOJI entities for standalone emoji-only messages when server has them
                            if (baseEntities.none { it.kind == TextEntityKind.ANIMOJI } && animojiIdx.all.isNotEmpty()) {
                                val emojiRuns = com.example.ui.components.findAppleEmojiRuns(trimmedText)
                                if (emojiRuns.isNotEmpty() && emojiRuns.size <= 4) {
                                    val onlyEmoji = buildString {
                                        var c = 0
                                        emojiRuns.forEach { r ->
                                            if (r.start > c) append(trimmedText.substring(c, r.start))
                                            c = r.end
                                        }
                                        if (c < trimmedText.length) append(trimmedText.substring(c))
                                    }.isBlank()
                                    if (onlyEmoji) {
                                        emojiRuns.forEach { r ->
                                            val srv = animojiIdx.lookup(r.emoji)
                                            if (srv != null && srv.stickerId > 0L) {
                                                baseEntities.add(
                                                    TextEntityUi(
                                                        offset = r.start,
                                                        length = r.end - r.start,
                                                        kind = TextEntityKind.ANIMOJI,
                                                        url = srv.lottieUrl.orEmpty(),
                                                        entityId = srv.stickerId
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            val trimmedEntities = baseEntities.toList()
                            if (msgToEdit != null) {
                                if (trimmedEntities.isNotEmpty() || msgToEdit.entities.isNotEmpty()) {
                                    onEditFormattedMessage(chatId, msgToEdit.id, trimmedText, trimmedEntities)
                                } else {
                                    onEditMessage(chatId, msgToEdit.id, trimmedText)
                                }
                                editingMessage = null
                            } else {
                                if (trimmedEntities.isNotEmpty() || selectedTopicId != null) {
                                    onSendFormatted(
                                        chatId,
                                        trimmedText,
                                        trimmedEntities,
                                        replyingTo?.id,
                                        false,
                                        null,
                                        false,
                                        selectedTopicId,
                                        null
                                    )
                                } else {
                                    onSendText(chatId, trimmedText, replyingTo?.id)
                                }
                                replyingTo = null
                            }
                            inputField = TextFieldValue("")
                            onSaveDraft(chatId, "")
                            pendingEntities.clear()
                            lastNonEmptySelection = null
                            entitiesVersion++
                            scope.launch { listState.animateScrollToItem(0) }
                        }
                        val sendShape = remember(visual.isNewDesign) {
                            if (visual.isNewDesign) com.example.ui.components.FluxScallopCookieShape() else CircleShape
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(sendShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .combinedClickable(
                                    onClick = sendAction,
                                    onLongClick = { showScheduleDialog = true }
                                )
                                .testTag("send_message_button")
                        ) {
                            if (visual.isNewDesign && !visual.isUltraLite) {
                                com.example.ui.components.FluxComposerMorphIcon(
                                    mode = com.example.ui.components.FluxComposerActionMode.SEND,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    size = 22.dp
                                )
                            } else {
                                Icon(
                                    imageVector = FluxIcons.Send,
                                    contentDescription = "Send",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    } else if (!isRecordingLocked) {
                        MorphingRecordActionButton(
                            isVideoNoteMode = isVideoNoteMode,
                            isRecording = isRecording,
                            isRecordingLocked = isRecordingLocked,
                            voiceContentDescription = strings.voiceLabel,
                            videoNoteContentDescription = "Кружок",
                            onToggleMode = {
                                if (!isRecording) {
                                    isVideoNoteMode = !isVideoNoteMode
                                }
                            },
                            onStartHoldRecord = {
                                if (isVideoNoteMode) {
                                    val camGranted = ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                    val micGranted = ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (camGranted && micGranted) {
                                        videoStopSignal = 0
                                        videoCancelSignal = 0
                                        isRecordingLocked = false
                                        isRecording = true
                                    } else {
                                        videoNotePermLauncher.launch(
                                            arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                                        )
                                    }
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        isRecordingLocked = false
                                        startVoiceRecording()
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            },
                            onLockRecording = {
                                if (isRecording) {
                                    isRecordingLocked = true
                                }
                            },
                            onCancelHoldRecord = {
                                if (isVideoNoteMode) {
                                    videoCancelSignal++
                                    isRecording = false
                                    isRecordingLocked = false
                                } else {
                                    isRecordingLocked = false
                                    stopVoiceRecording(false)
                                }
                            },
                            onStopAndSendHoldRecord = {
                                if (isVideoNoteMode) {
                                    videoStopSignal++
                                } else {
                                    isRecordingLocked = false
                                    stopVoiceRecording(true)
                                }
                            }
                        )
                    }
                }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            FluxWallpaperBackground()
            val dragSelectHaptic = LocalHapticFeedback.current
            val dragSelectEdgePx = with(LocalDensity.current) { 74.dp.toPx() }
            var dragAutoScrollVelocity by remember(chatId) { mutableFloatStateOf(0f) }
            val currentSelectionActive by rememberUpdatedState(selectedMessageIds.isNotEmpty())
            val currentReversedMessages by rememberUpdatedState(reversedMessages)

            LaunchedEffect(dragAutoScrollVelocity, currentSelectionActive) {
                if (!currentSelectionActive || dragAutoScrollVelocity == 0f) return@LaunchedEffect
                while (currentSelectionActive && dragAutoScrollVelocity != 0f) {
                    listState.scrollBy(dragAutoScrollVelocity)
                    val info = listState.layoutInfo
                    val edgeY = if (dragAutoScrollVelocity > 0f) dragSelectEdgePx else (info.viewportEndOffset - dragSelectEdgePx)
                    val hit = info.visibleItemsInfo.firstOrNull { item ->
                        edgeY >= item.offset && edgeY <= (item.offset + item.size)
                    }
                    val hitId = (hit?.key as? Long)
                    if (hitId != null && hitId !in selectedMessageIds) {
                        selectedMessageIds = selectedMessageIds + hitId
                    }
                    kotlinx.coroutines.delay(16L)
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                com.example.ui.components.FluxPauseAnimationsWhile(paused = listState.isScrollInProgress) {
                LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = topOverlayHeightDp + 10.dp,
                        bottom = 12.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(chatId, currentSelectionActive) {
                            if (!currentSelectionActive) return@pointerInput
                            var lastTouchedId: Long? = null
                            var selectingMode = true
                            detectDragGesturesAfterLongPress(
                                onDragStart = { startOffset ->
                                    val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                        startOffset.y >= item.offset && startOffset.y <= (item.offset + item.size)
                                    }
                                    val hitId = hit?.key as? Long
                                    lastTouchedId = hitId
                                    if (hitId != null) {
                                        selectingMode = hitId !in selectedMessageIds
                                        selectedMessageIds = if (selectingMode) {
                                            selectedMessageIds + hitId
                                        } else {
                                            selectedMessageIds - hitId
                                        }
                                        dragSelectHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                                onDragEnd = {
                                    dragAutoScrollVelocity = 0f
                                    lastTouchedId = null
                                },
                                onDragCancel = {
                                    dragAutoScrollVelocity = 0f
                                    lastTouchedId = null
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val y = change.position.y
                                    val vpHeight = size.height.toFloat().coerceAtLeast(1f)
                                    dragAutoScrollVelocity = when {
                                        y < dragSelectEdgePx -> {
                                            val strength = ((dragSelectEdgePx - y) / dragSelectEdgePx).coerceIn(0.15f, 1f)
                                            26f * strength // reverseLayout=true: positive scroll moves up toward older msgs
                                        }
                                        y > vpHeight - dragSelectEdgePx -> {
                                            val strength = ((y - (vpHeight - dragSelectEdgePx)) / dragSelectEdgePx).coerceIn(0.15f, 1f)
                                            -26f * strength
                                        }
                                        else -> 0f
                                    }
                                    val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                        y >= item.offset && y <= (item.offset + item.size)
                                    }
                                    val hitId = hit?.key as? Long
                                    if (hitId != null && hitId != lastTouchedId) {
                                        lastTouchedId = hitId
                                        val next = if (selectingMode) {
                                            selectedMessageIds + hitId
                                        } else {
                                            selectedMessageIds - hitId
                                        }
                                        if (next != selectedMessageIds) {
                                            selectedMessageIds = next
                                            dragSelectHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                            )
                        }
                        .testTag("messages_list")
                ) {
                    items(
                        count = reversedMessages.size,
                        key = { reversedMessages[it].id },
                        contentType = { reversedMessages[it].media::class.simpleName ?: "text" }
                    ) { index ->
                        val msg = reversedMessages[index]
                        val olderMsg = reversedMessages.getOrNull(index + 1)
                        val showDateHeader = msg.timestamp > 0 && (
                            olderMsg == null ||
                                olderMsg.timestamp <= 0 ||
                                chatDayKey(msg.timestamp) != chatDayKey(olderMsg.timestamp)
                            )
                        val isVoiceActive = playingMessageId == msg.id
                        val isRealSystemMsg = msg.isSystem || isLegacySystemControlMessage(msg)
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (showDateHeader) {
                                ChatDateSeparatorPill(timestampSec = msg.timestamp)
                            }
                            if (firstUnreadMessageId != null && msg.id == firstUnreadMessageId) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f),
                                        tonalElevation = 1.dp,
                                        modifier = Modifier.testTag("unread_messages_divider")
                                    ) {
                                        Text(
                                            text = "Непрочитанные сообщения",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                            if (isRealSystemMsg) {
                                ChatSystemMessagePill(
                                    text = msg.text.ifBlank { "Системное сообщение" },
                                    onClick = {
                                        val jumpId = msg.replyTo?.messageId?.takeIf { it > 0L }
                                            ?: if (msg.text.contains("закрепил", ignoreCase = true)) pinnedMessage?.id else null
                                        if (jumpId != null) jumpToMessage(jumpId)
                                    }
                                )
                            } else {
                            MessageBubbleRow(
                            message = msg,
                            textSizeSp = textSizeSp,
                            strings = strings,
                            isVoiceActive = isVoiceActive,
                            isPlayingVoice = isVoiceActive && voiceIsPlaying,
                            isBufferingVoice = isVoiceActive && voiceIsBuffering,
                            voicePositionMs = if (isVoiceActive) voicePositionMs else 0,
                            voiceDurationMs = if (isVoiceActive) voiceDurationMs else 0,
                            voiceSpeed = voiceSpeed,
                            documentDownloadState = fileDownloads[msg.id],
                            playingAudioPath = if (playingAudio?.isPlaying == true) playingAudio.path else null,
                            showSenderName = !msg.isOutgoing && (chat?.kind == ChatKind.GROUP || chat?.kind == ChatKind.SUPERGROUP),
                            showSenderAvatar = !msg.isOutgoing && (chat?.kind == ChatKind.GROUP || chat?.kind == ChatKind.SUPERGROUP),
                            isHighlighted = highlightedMessageId == msg.id,
                            isBotChat = chat?.isBot == true,
                            isChannelChat = chat?.kind == ChatKind.CHANNEL,
                            isSelectionMode = selectedMessageIds.isNotEmpty(),
                            isSelected = msg.id in selectedMessageIds,
                            isCurrentUserOwner = isCurrentUserOwner,
                            isCopyProtected = isCopyProtected,
                            onStartMediaDownload = if (onDownloadMediaForMessage != null) {
                                { media, onReady -> onDownloadMediaForMessage(chatId, msg.id, media, onReady) }
                            } else null,
                            onCancelMediaDownload = if (onCancelMediaDownload != null) {
                                { onCancelMediaDownload(msg.id) }
                            } else null,
                            onToggleSelect = {
                                selectedMessageIds = if (msg.id in selectedMessageIds) {
                                    selectedMessageIds - msg.id
                                } else {
                                    selectedMessageIds + msg.id
                                }
                            },
                            onStartSelection = {
                                selectedMessageIds = selectedMessageIds + msg.id
                            },
                            onCancelPollVote = { onCancelPollVote(chatId, msg.id) },
                            onDeleteForFlux = { onDeleteMessageForFlux(chatId, msg) },
                            onOpenInAppLink = onOpenInAppLink,
                            onJumpToMessage = { targetId -> jumpToMessage(targetId) },
                            onOpenSenderProfile = { uid ->
                                if (uid != 0L && !isSupportOnlyBannedMode) {
                                    scope.launch { onOpenUserProfile(uid) }
                                }
                            },
                            onShowReadStatus = {
                                readStatusTargetMessage = msg
                                readStatusResult = null
                                readStatusReactions = emptyMap()
                                readStatusLoading = true
                                scope.launch {
                                    var loadedStatus: com.flux.shared.max.MaxMessageReadStatus? = null
                                    var loadedReactions: List<com.flux.shared.max.MaxMessageReactionUser> = emptyList()
                                    coroutineScope {
                                        val statusJob = async {
                                            runCatching {
                                                onFetchMessageReadStatus(chatId, msg.timestampMs, msg.sender.id)
                                            }.getOrNull()
                                        }
                                        val reactionsJob = if (msg.reactions.isNotEmpty()) {
                                            async<List<com.flux.shared.max.MaxMessageReactionUser>> {
                                                runCatching {
                                                    onFetchMessageReactions(chatId, msg.id)
                                                }.getOrDefault(emptyList())
                                            }
                                        } else null
                                        loadedStatus = statusJob.await()
                                        loadedReactions = reactionsJob?.await().orEmpty()
                                    }
                                    if (readStatusTargetMessage?.id == msg.id) {
                                        val reactionByUser = LinkedHashMap<Long, String>()
                                        loadedReactions.forEach { rx ->
                                            if (rx.userId > 0L && rx.emoji.isNotBlank() && !reactionByUser.containsKey(rx.userId)) {
                                                reactionByUser[rx.userId] = rx.emoji
                                            }
                                        }
                                        val baseStatus = loadedStatus ?: com.flux.shared.max.MaxMessageReadStatus()
                                        val readIds = baseStatus.readBy.map { it.id }.toHashSet()
                                        val extraReactingReaders = loadedReactions
                                            .filter { it.userId > 0L && it.userId !in readIds }
                                            .distinctBy { it.userId }
                                            .map { rx ->
                                                com.flux.shared.max.MaxUser(
                                                    id = rx.userId,
                                                    firstName = rx.displayName.ifBlank { "Пользователь MAX" },
                                                    avatarUrl = rx.avatarUrl
                                                )
                                            }
                                        val mergedReadBy = baseStatus.readBy + extraReactingReaders
                                        val mergedReadIds = mergedReadBy.map { it.id }.toHashSet()
                                        val mergedUnreadBy = baseStatus.unreadBy.filter { it.id !in mergedReadIds }
                                        readStatusResult = baseStatus.copy(
                                            readBy = mergedReadBy,
                                            unreadBy = mergedUnreadBy
                                        )
                                        readStatusReactions = reactionByUser
                                        readStatusLoading = false
                                    }
                                }
                            },
                            onShowReactions = { emoji -> openReactionsSheet(msg, emoji) },
                            onShowEditHistory = { editHistoryDialogMessage = msg },
                            showChannelCommentsButton = chat?.kind == ChatKind.CHANNEL &&
                                (chat.commentsEnabled || chat.linkedChatId != null || msg.commentCount > 0),
                            onStickerClick = { st -> previewStickerForPack = st },
                            onSaveToDownloads = if (isExportableFileMessage(msg)) {
                                {
                                    scope.launch { onSaveMessageToDownloads(chatId, msg) }
                                }
                            } else null,
                            onSaveFileAs = if (isExportableFileMessage(msg)) {
                                {
                                    pendingSaveFileMessage = msg
                                    saveFileAsLauncher.launch(suggestedFileNameForMessage(msg))
                                }
                            } else null,
                            onSwipeBackDrag = handleSwipeBackDrag,
                            onSwipeBackEnd = handleSwipeBackEnd,
                            onSwipeBackCancel = handleSwipeBackCancel,
                            uploadProgress = uploadProgressByMsgId[msg.id],
                            onOpenLocationMap = { loc -> viewingLocationOnMap = loc },
                            modifier = if (!visual.lowPerformanceMode && !visual.isUltraLite && visual.animationDurationMillis > 0) {
                                Modifier.animateItem(
                                    fadeInSpec = tween(animMs, easing = FastOutSlowInEasing),
                                    fadeOutSpec = tween((animMs * 0.7f).toInt().coerceAtLeast(1), easing = FastOutSlowInEasing),
                                    placementSpec = spring(
                                        dampingRatio = visual.springDamping,
                                        stiffness = visual.springStiffness
                                    )
                                )
                            } else {
                                Modifier
                            },
                            onPhotoClick = { path ->
                                // Only group photos that belong to THIS specific message (album), never unrelated photos from the whole chat
                                val msgPhotos = (if (msg.attachments.isNotEmpty()) msg.attachments else listOf(msg.media))
                                    .mapNotNull { att ->
                                        (att as? MessageMediaUi.Photo)?.let { p ->
                                            p.localPath?.takeIf { File(it).exists() } ?: p.remoteUrl?.takeIf { it.isNotBlank() }
                                        }
                                    }
                                    .distinct()
                                val sources = if (path in msgPhotos) msgPhotos else listOf(path)
                                val idx = sources.indexOf(path).coerceAtLeast(0)
                                previewPhotoViewerState = sources to idx
                            },
                            onVideoClick = { path ->
                                if (path.startsWith("http", ignoreCase = true)) {
                                    previewRemoteVideoUrl = path
                                } else {
                                    activeMediaEditor = InAppMediaInput.VideoSingle(path, startInEditor = false)
                                }
                            },
                            onDownloadFile = onRequestFileDownload,
                            onResolveMediaUrl = { media -> onResolveMediaUrl(chatId, msg.id, media) },
                            voiceTranscription = voiceTranscriptions[msg.id],
                            isTranscribingVoice = msg.id in transcribingMessageIds,
                            onRequestVoiceTranscription = { mediaId ->
                                onRequestVoiceTranscription(chatId, msg.id, mediaId)
                            },
                            onVotePoll = { optId ->
                                onVotePoll(chatId, msg.id, intArrayOf(optId))
                            },
                            onDocumentClick = { docMedia ->
                                onDownloadOrOpenDocument(chatId, msg.id, docMedia) { localPath ->
                                    try {
                                        if (localPath.startsWith("http", ignoreCase = true)) {
                                            val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(localPath))
                                            context.startActivity(intent)
                                        } else {
                                            val file = File(localPath)
                                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                            val ext = file.extension.lowercase()
                                            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
                                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                                setDataAndType(uri, mime)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(intent, file.name))
                                        }
                                    } catch (_: Exception) {
                                    }
                                }
                            },
                            onPlayVoice = { path ->
                                val curMp = mediaPlayer
                                if (playingMessageId == msg.id && curMp != null) {
                                    // True PAUSE / RESUME without resetting position!
                                    runCatching {
                                        if (curMp.isPlaying) {
                                            curMp.pause()
                                            voicePositionMs = curMp.currentPosition
                                            voiceIsPlaying = false
                                        } else {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                                runCatching {
                                                    curMp.playbackParams = curMp.playbackParams.setSpeed(voiceSpeed)
                                                }
                                            }
                                            curMp.start()
                                            voiceIsPlaying = true
                                        }
                                    }
                                } else {
                                    runCatching { mediaPlayer?.stop() }
                                    runCatching { mediaPlayer?.release() }
                                    mediaPlayer = null
                                    playingMessageId = msg.id
                                    voiceIsPlaying = false
                                    voiceIsBuffering = true
                                    voicePositionMs = 0
                                    val fallbackDur = ((msg.media as? MessageMediaUi.VoiceNote)?.durationSec ?: 0) * 1000
                                    voiceDurationMs = fallbackDur
                                    val targetMsgId = msg.id
                                    scope.launch {
                                        val localOrDirect = runCatching {
                                            onEnsureVoiceLocalFile(targetMsgId, path)
                                        }.getOrNull() ?: path
                                        if (playingMessageId != targetMsgId) return@launch
                                        val isRemote = localOrDirect.startsWith("http", ignoreCase = true)
                                        val created = runCatching {
                                            MediaPlayer().apply {
                                                setDataSource(localOrDirect)
                                                setOnCompletionListener {
                                                    if (playingMessageId == targetMsgId) {
                                                        voiceIsPlaying = false
                                                        voicePositionMs = 0
                                                        runCatching { seekTo(0) }
                                                    }
                                                }
                                                setOnErrorListener { _, _, _ ->
                                                    if (playingMessageId == targetMsgId) {
                                                        voiceIsPlaying = false
                                                        voiceIsBuffering = false
                                                        playingMessageId = null
                                                    }
                                                    true
                                                }
                                                if (isRemote) {
                                                    setOnPreparedListener { mp ->
                                                        if (playingMessageId != targetMsgId) {
                                                            runCatching { mp.release() }
                                                            return@setOnPreparedListener
                                                        }
                                                        if (mp.duration > 0) voiceDurationMs = mp.duration
                                                        voiceIsBuffering = false
                                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && voiceSpeed != 1.0f) {
                                                            runCatching { mp.playbackParams = mp.playbackParams.setSpeed(voiceSpeed) }
                                                        }
                                                        mp.start()
                                                        voiceIsPlaying = true
                                                    }
                                                    prepareAsync()
                                                } else {
                                                    prepare()
                                                    if (duration > 0) voiceDurationMs = duration
                                                    voiceIsBuffering = false
                                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && voiceSpeed != 1.0f) {
                                                        runCatching { playbackParams = playbackParams.setSpeed(voiceSpeed) }
                                                    }
                                                    start()
                                                    voiceIsPlaying = true
                                                }
                                            }
                                        }.getOrNull()
                                        if (created != null && playingMessageId == targetMsgId) {
                                            mediaPlayer = created
                                        } else {
                                            runCatching { created?.release() }
                                            if (playingMessageId == targetMsgId) {
                                                voiceIsBuffering = false
                                                voiceIsPlaying = false
                                                playingMessageId = null
                                            }
                                        }
                                    }
                                }
                            },
                            onSeekVoiceFraction = { frac ->
                                val mp = mediaPlayer
                                if (playingMessageId == msg.id && mp != null) {
                                    runCatching {
                                        val dur = mp.duration.takeIf { it > 0 } ?: voiceDurationMs
                                        if (dur > 0) {
                                            val targetMs = (dur * frac.coerceIn(0f, 1f)).toInt().coerceIn(0, dur)
                                            mp.seekTo(targetMs)
                                            voicePositionMs = targetMs
                                        }
                                    }
                                }
                            },
                            onCycleVoiceSpeed = {
                                voiceSpeed = when {
                                    voiceSpeed < 1.4f -> 1.5f
                                    voiceSpeed < 1.9f -> 2.0f
                                    else -> 1.0f
                                }
                                val mp = mediaPlayer
                                if (mp != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                    runCatching {
                                        val wasPlaying = mp.isPlaying
                                        mp.playbackParams = mp.playbackParams.setSpeed(voiceSpeed)
                                        if (!wasPlaying && mp.isPlaying) {
                                            mp.pause()
                                        }
                                    }
                                }
                            },
                            onPlayAudioTrack = { path, title, performer ->
                                onPlayAudioTrack(path, title, performer)
                            },
                        onOpenUserChat = { uid ->
                            scope.launch { onOpenUserChat(uid) }
                        },
                        onCallbackClick = { data ->
                            onTriggerCallback(chatId, msg.id, data)
                        },
                        onCallbackButtonClick = { btn ->
                            if (onTriggerCallbackWithIntent != null) {
                                onTriggerCallbackWithIntent(chatId, msg.id, btn.callbackData, btn.intent)
                            } else {
                                onTriggerCallback(chatId, msg.id, btn.callbackData)
                            }
                        },
                        onWebAppClick = { btn ->
                            scope.launch {
                                val targetBotId = btn.botId.takeIf { it > 0L } ?: (chat?.peerUserId ?: 0L)
                                val effectiveStartParam = btn.startParam.ifBlank {
                                    if (btn.url.isNotBlank()) {
                                        (
                                            btn.url.substringAfter("?", "").substringBefore("#").split("&") +
                                                btn.url.substringAfter("#", "").split("&")
                                            )
                                            .firstOrNull { p ->
                                                p.startsWith("startapp=", ignoreCase = true) ||
                                                    p.startsWith("start_param=", ignoreCase = true) ||
                                                    p.startsWith("start=", ignoreCase = true)
                                            }
                                            ?.substringAfter("=")
                                            .orEmpty()
                                    } else {
                                        ""
                                    }
                                }
                                val effectiveUrl = if (
                                    effectiveStartParam.isNotBlank() &&
                                    btn.url.isNotBlank() &&
                                    !btn.url.contains("startapp", ignoreCase = true) &&
                                    !btn.url.contains("start_param", ignoreCase = true)
                                ) {
                                    val sep = if ('?' in btn.url) '&' else '?'
                                    "${btn.url}${sep}startapp=$effectiveStartParam"
                                } else {
                                    btn.url
                                }
                                val resolvedUrl = (
                                    onOpenMiniAppWithStartParam?.invoke(chatId, targetBotId, effectiveUrl, effectiveStartParam)
                                        ?: onOpenMiniApp(chatId, targetBotId, effectiveUrl)
                                    ).orEmpty()
                                val finalUrl = resolvedUrl.ifBlank {
                                    effectiveUrl.takeUnless { it.contains("max.ru/", ignoreCase = true) }.orEmpty()
                                }
                                if (finalUrl.isNotBlank()) {
                                    miniAppState = Triple(
                                        btn.text.ifBlank { chat?.title ?: strings.openMiniApp },
                                        finalUrl,
                                        targetBotId
                                    )
                                } else if (btn.url.isNotBlank()) {
                                    onOpenInAppLink(btn.url)
                                }
                            }
                        },
                        onOpenComments = { activeCommentsPost = msg },
                        onTranslate = { onTranslateMessage(chatId, msg.id) },
                        onReply = {
                            editingMessage = null
                            replyingTo = msg
                        },
                        onEdit = {
                            replyingTo = null
                            editingMessage = msg
                            inputField = TextFieldValue(msg.text)
                            pendingEntities.clear()
                            pendingEntities.addAll(msg.entities)
                            lastNonEmptySelection = null
                            entitiesVersion++
                        },
                        onCopy = {
                            if (!isCopyProtected && msg.text.isNotBlank()) {
                                clipboard.setText(AnnotatedString(msg.text))
                            }
                        },
                        onForward = {
                            if (!isCopyProtected) {
                                forwardHideAuthor = false
                                forwardSourceMessages = listOf(msg)
                            }
                        },
                        onPin = { onPinMessage(chatId, msg.id) },
                        onDelete = { forAll -> onDeleteMessage(chatId, msg.id, forAll) },
                        onToggleReaction = { emoji, chosen -> onToggleReaction(chatId, msg.id, emoji, chosen) },
                        onRetryFailed = { onRetryFailedMessage(chatId, msg.id) },
                        onCancelFailed = { onCancelFailedMessage(chatId, msg.id) }
                    )
                            }
                    }
                }

                val oldestMsgId = reversedMessages.lastOrNull()?.id
                if (reversedMessages.size >= 15 && oldestMsgId != null) {
                    item(key = "load_older_sentinel") {
                        LaunchedEffect(oldestMsgId) {
                            onLoadOlder(chatId, oldestMsgId)
                        }
                    }
                }
            }
            }

            if (visual.isNewDesign) {
                com.example.ui.components.FluxPageDownButton(
                    visible = showScrollToBottom,
                    unreadCount = chat?.unreadCount ?: 0,
                    onClick = { scope.launch { listState.animateScrollToItem(0) } },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(14.dp)
                )
            } else {
                androidx.compose.animation.AnimatedVisibility(
                    visible = showScrollToBottom,
                    enter = fadeIn(tween(animMs, easing = FastOutSlowInEasing)) + scaleIn(
                        spring(dampingRatio = visual.springDamping, stiffness = visual.springStiffness)
                    ),
                    exit = fadeOut(tween((animMs * 0.65f).toInt().coerceAtLeast(1))) + scaleOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(14.dp)
                ) {
                    FloatingActionButton(
                        onClick = { scope.launch { listState.animateScrollToItem(0) } },
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary,
                        elevation = FloatingActionButtonDefaults.elevation(4.dp),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Down")
                    }
                }
            }
        }

        val isSelectionHeaderActive = selectedMessageIds.isNotEmpty()
        val headerScrimColor = MaterialTheme.colorScheme.background
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0.0f to headerScrimColor.copy(alpha = 0.98f),
                        0.68f to headerScrimColor.copy(alpha = 0.88f),
                        0.88f to headerScrimColor.copy(alpha = 0.42f),
                        1.0f to Color.Transparent
                    )
                )
                .zIndex(2f)
                .onSizeChanged { topOverlayHeightPx = it.height }
        ) {
            if (isSelectionHeaderActive) {
                val selCount = selectedMessageIds.size
                val selWord = when {
                    selCount % 100 in 11..14 -> "сообщений"
                    selCount % 10 == 1 -> "сообщение"
                    selCount % 10 in 2..4 -> "сообщения"
                    else -> "сообщений"
                }
                val selBarShape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)
                val selBarBg = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                    alpha = if (visual.isNewDesign) 0.98f else 0.99f
                )
                Surface(
                    shape = selBarShape,
                    color = selBarBg,
                    shadowElevation = 8.dp,
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = { selectedMessageIds = emptySet() },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("selection_clear_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = strings.cancel,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 2.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Text(
                                    text = selCount.toString(),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Выбрано",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$selCount $selWord",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (!isCopyProtected) {
                            IconButton(
                                onClick = {
                                    val chosen = effectiveMessages.filter { it.id in selectedMessageIds }
                                    if (chosen.isNotEmpty()) {
                                        forwardHideAuthor = false
                                        forwardSourceMessages = chosen
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("selection_forward_button")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.Forward,
                                        contentDescription = strings.forward,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    val joined = effectiveMessages
                                        .filter { it.id in selectedMessageIds && it.text.isNotBlank() }
                                        .joinToString("\n") { it.text }
                                    if (joined.isNotBlank()) {
                                        clipboard.setText(AnnotatedString(joined))
                                    }
                                    selectedMessageIds = emptySet()
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("selection_copy_button")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.ContentCopy,
                                        contentDescription = strings.copy,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            val exportableSelected = effectiveMessages.firstOrNull {
                                it.id in selectedMessageIds && isExportableFileMessage(it)
                            }
                            if (exportableSelected != null) {
                                IconButton(
                                    onClick = {
                                        selectedMessageIds = emptySet()
                                        scope.launch { onSaveMessageToDownloads(chatId, exportableSelected) }
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("selection_save_file_button")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Download,
                                            contentDescription = "Сохранить в Загрузки",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }
                        val selectedOutgoingIds = effectiveMessages
                            .filter { it.id in selectedMessageIds && it.isOutgoing }
                            .map { it.id }
                        if (selectedOutgoingIds.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    selectedOutgoingIds.forEach { mid -> onDeleteMessage(chatId, mid, true) }
                                    selectedMessageIds = emptySet()
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("selection_delete_all_button")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = strings.deleteForAll,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                        if (isCurrentUserOwner) {
                            IconButton(
                                onClick = {
                                    effectiveMessages
                                        .filter { it.id in selectedMessageIds }
                                        .forEach { msg -> onDeleteMessageForFlux(chatId, msg) }
                                    selectedMessageIds = emptySet()
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("selection_delete_flux_button")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteForever,
                                        contentDescription = "Удалить для Флакса",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                val pillSurfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.84f)
                val pillBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.34f),
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.10f),
                                    Color.Transparent
                                )
                            )
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Standalone floating glass Back circle
                        Surface(
                            shape = CircleShape,
                            color = pillSurfaceColor,
                            border = BorderStroke(0.75.dp, pillBorderColor),
                            shadowElevation = 4.dp
                        ) {
                            IconButton(
                                onClick = triggerBackOnce,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("chat_back_button")
                            ) {
                                Icon(
                                    imageVector = FluxIcons.Back,
                                    contentDescription = "Back",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }

                        // Floating liquid-glass Avatar + Name + Status capsule
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = pillSurfaceColor,
                            border = BorderStroke(0.75.dp, pillBorderColor),
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(28.dp))
                                .clickable(enabled = !isSupportOnlyBannedMode) { onOpenProfile(chatId) }
                                .testTag("chat_header_profile_button")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FluxAvatar(
                                    title = chat?.title.orEmpty(),
                                    localPath = chat?.avatarLocalPath,
                                    size = 38.dp,
                                    isOnline = chat?.isOnline == true && chat.isBot != true,
                                    isSavedMessages = chat?.kind == ChatKind.SAVED_MESSAGES
                                )

                                Spacer(modifier = Modifier.width(10.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        com.example.ui.components.AppleEmojiText(
                                            text = if (isSupportOnlyBannedMode) "Администратор Flux"
                                            else if (chat?.kind == ChatKind.SAVED_MESSAGES) strings.savedMessages
                                            else chat?.title?.takeIf { it.isNotBlank() } ?: "Загрузка…",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (chat?.isBot == true) {
                                            Icon(
                                                imageVector = Icons.Rounded.SmartToy,
                                                contentDescription = "Бот",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        if (chat?.isVerified == true) {
                                            FluxVerifiedBadge(
                                                size = 15.dp,
                                                contentDescription = strings.verifiedBadgeLabel
                                            )
                                        }
                                        if (isCopyProtected) {
                                            Icon(
                                                imageVector = FluxIcons.Lock,
                                                contentDescription = "Запрещено копирование",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                        FluxBadge(
                                            userId = chat?.peerUserId,
                                            fallbackId = chat?.id ?: chatId,
                                            displayName = chat?.title.orEmpty(),
                                            size = 16.dp
                                        )
                                    }
                                    val typingTxt = chat?.typingIndicatorText
                                    val lastSeenSec = chat?.lastSeenSeconds ?: 0
                                    val subtitle = when {
                                        isSupportOnlyBannedMode -> "Поддержка разблокировки"
                                        typingTxt != null -> typingTxt
                                        chat?.isBot == true -> "Бот"
                                        chat?.kind == ChatKind.CHANNEL -> buildString {
                                            append("${chat.memberCount} ${strings.subscribers}")
                                            if (chat.isSubscribed) append(" • Подписаны")
                                        }
                                        chat?.kind == ChatKind.GROUP || chat?.kind == ChatKind.SUPERGROUP -> "${chat.memberCount} ${strings.members}"
                                        chat?.isOnline == true -> strings.online
                                        lastSeenSec > 0 -> MaxUiHelpers.formatLastSeen(
                                            lastSeenSeconds = lastSeenSec,
                                            status = com.example.data.UserStatusUi.OFFLINE,
                                            strings = strings
                                        )
                                        else -> strings.recently
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (typingTxt != null) {
                                            TypingDotsIndicator(color = MaterialTheme.colorScheme.primary)
                                        }
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = if (typingTxt != null || (chat?.isOnline == true && chat.isBot != true))
                                                MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (isPeerBannedInFlux && !isSupportOnlyBannedMode) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
                                            ) {
                                                Text(
                                                    text = "Бан",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Right floating glass Actions capsule (Call / MiniApp / VoiceChat + MoreVert)
                        if (!isSupportOnlyBannedMode) {
                            Surface(
                                shape = RoundedCornerShape(28.dp),
                                color = pillSurfaceColor,
                                border = BorderStroke(0.75.dp, pillBorderColor),
                                shadowElevation = 4.dp
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (!chat?.webAppUrl.isNullOrBlank()) {
                                        IconButton(
                                            onClick = {
                                                scope.launch {
                                                    val botUid = chat?.peerUserId ?: 0L
                                                    val resolvedUrl = onOpenMiniApp(
                                                        chatId,
                                                        botUid,
                                                        chat?.webAppUrl.orEmpty()
                                                    )
                                                    if (!resolvedUrl.isNullOrBlank()) {
                                                        miniAppState = Triple(chat?.title ?: strings.openMiniApp, resolvedUrl, botUid)
                                                    }
                                                }
                                            },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("chat_miniapp_header_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Widgets,
                                                contentDescription = strings.openMiniApp,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    } else if (chat?.kind == ChatKind.PRIVATE && !chat.isBot && chat.canCall && chat.peerUserId != null) {
                                        IconButton(
                                            onClick = { startCallWithMicCheck(chat.peerUserId, false) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("chat_call_button")
                                        ) {
                                            Icon(
                                                imageVector = FluxIcons.Phone,
                                                contentDescription = strings.callAction,
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    } else if ((chat?.kind == ChatKind.GROUP || chat?.kind == ChatKind.SUPERGROUP) && chat.isSubscribed && chat.canCall) {
                                        IconButton(
                                            onClick = { onStartOrJoinVoiceChat(chatId, chat.title) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("chat_voice_chat_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.GraphicEq,
                                                contentDescription = strings.voiceChatLabel,
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    Box {
                                        IconButton(
                                            onClick = { showTopMenu = true },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("chat_more_menu_button")
                                        ) {
                                            Icon(
                                                imageVector = FluxIcons.MoreVert,
                                                contentDescription = "Menu",
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = showTopMenu,
                                            onDismissRequest = { showTopMenu = false },
                                            shape = RoundedCornerShape(20.dp),
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f)
                                        ) {
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(FluxIcons.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
                                                text = { Text(strings.searchInChat) },
                                                onClick = {
                                                    showTopMenu = false
                                                    showInChatSearch = !showInChatSearch
                                                }
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(FluxIcons.Gallery, contentDescription = null, modifier = Modifier.size(20.dp)) },
                                                text = { Text(strings.sharedMediaTitle) },
                                                onClick = {
                                                    showTopMenu = false
                                                    onOpenSharedMedia(chatId)
                                                }
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(FluxIcons.AutoDelete, contentDescription = null, modifier = Modifier.size(20.dp)) },
                                                text = { Text(strings.autoDeleteTimer) },
                                                onClick = {
                                                    showTopMenu = false
                                                    showAutoDeleteDialog = true
                                                }
                                            )
                                            if (chat?.kind == ChatKind.PRIVATE && chat.peerUserId != null) {
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(FluxIcons.VideoCall, contentDescription = null, modifier = Modifier.size(20.dp)) },
                                                    text = { Text(strings.videoCallAction) },
                                                    onClick = {
                                                        showTopMenu = false
                                                        startCallWithMicCheck(chat.peerUserId, true)
                                                    }
                                                )
                                            }
                                            if (chat != null) {
                                                DropdownMenuItem(
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = if (chat.isMuted) FluxIcons.Bell else FluxIcons.BellOff,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    },
                                                    text = { Text(if (chat.isMuted) strings.unmute else strings.mute) },
                                                    onClick = {
                                                        showTopMenu = false
                                                        onToggleMute(chatId, !chat.isMuted)
                                                    }
                                                )
                                                if (chat.kind == ChatKind.CHANNEL) {
                                                    if (chat.isSubscribed && onUnsubscribeChannel != null) {
                                                        DropdownMenuItem(
                                                            leadingIcon = { Icon(FluxIcons.Channel, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp)) },
                                                            text = { Text("Отписаться от канала", color = MaterialTheme.colorScheme.error) },
                                                            onClick = {
                                                                showTopMenu = false
                                                                onUnsubscribeChannel(chatId)
                                                            }
                                                        )
                                                    } else if (!chat.isSubscribed && onSubscribeChannel != null) {
                                                        DropdownMenuItem(
                                                            leadingIcon = { Icon(FluxIcons.Channel, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)) },
                                                            text = { Text("Подписаться на канал", color = MaterialTheme.colorScheme.primary) },
                                                            onClick = {
                                                                showTopMenu = false
                                                                onSubscribeChannel(chatId)
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(20.dp)) },
                                                text = {
                                                    val label = if (scheduledMessages.isNotEmpty()) {
                                                        "Отложенные (${scheduledMessages.size})"
                                                    } else {
                                                        "Отложенные сообщения"
                                                    }
                                                    Text(label)
                                                },
                                                onClick = {
                                                    showTopMenu = false
                                                    showScheduledQueueSheet = true
                                                }
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(FluxIcons.StickerFace, contentDescription = null, modifier = Modifier.size(20.dp)) },
                                                text = { Text("Каталог стикеров") },
                                                onClick = {
                                                    showTopMenu = false
                                                    showStickerCatalogSheet = true
                                                }
                                            )
                                            HorizontalDivider(
                                                modifier = Modifier.padding(vertical = 4.dp),
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(FluxIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp)) },
                                                text = { Text(strings.clearHistory, color = MaterialTheme.colorScheme.error) },
                                                onClick = {
                                                    showTopMenu = false
                                                    showClearHistoryDialog = true
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (activeGroupCall != null) {
                GroupCallFloatingBanner(
                    groupCall = activeGroupCall,
                    strings = strings,
                    onOpenSheet = onOpenGroupCallSheet,
                    onToggleMute = { onToggleGroupCallMute(activeGroupCall.callId, !activeGroupCall.isMyMuted) },
                    onLeave = { onLeaveGroupCall(activeGroupCall.callId) }
                )
            }
            if (activeLiveLocation != null) {
                ActiveLiveLocationBanner(
                    session = activeLiveLocation,
                    onStop = { onStopLiveLocation(chatId) }
                )
            }
            if (playingAudio != null) {
                GlobalAudioMiniPlayerBar(
                    playingAudio = playingAudio,
                    onTogglePlayPause = onTogglePlayPauseAudio,
                    onClose = onStopAudioPlayer
                )
            }
            if (chat?.isForum == true) {
                ForumTopicsBar(
                    topics = forumTopics,
                    selectedTopicId = selectedTopicId,
                    strings = strings,
                    onSelectTopic = { selectedTopicId = it },
                    onCreateTopicClick = { showCreateTopicDialog = true }
                )
            }

            AnimatedVisibility(
                visible = showInChatSearch,
                enter = fadeIn(tween(animMs, easing = FastOutSlowInEasing)) + expandVertically(tween(animMs, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween((animMs * 0.65f).toInt().coerceAtLeast(1))) + shrinkVertically(tween((animMs * 0.65f).toInt().coerceAtLeast(1)))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = inChatQuery,
                            onValueChange = { q ->
                                inChatQuery = q
                                scope.launch {
                                    inChatSearchResults = if (q.isBlank()) emptyList()
                                    else onSearchMessages(chatId, q)
                                }
                            },
                            placeholder = { Text(strings.searchInChat) },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            showInChatSearch = false
                            inChatQuery = ""
                            inChatSearchResults = emptyList()
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = strings.close)
                        }
                    }
                    if (inChatSearchResults.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            inChatSearchResults.take(4).forEach { found ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            jumpToMessage(found.id)
                                            showInChatSearch = false
                                        }
                                ) {
                                    Text(
                                        text = "${found.senderName}: ${found.text}",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (pinnedMessage != null) {
                val pinnedThumb = remember(pinnedMessage.id, pinnedMessage.media, pinnedMessage.attachments) {
                    val mediaList = if (pinnedMessage.attachments.isNotEmpty()) pinnedMessage.attachments else listOf(pinnedMessage.media)
                    mediaList.firstNotNullOfOrNull { att ->
                        when (att) {
                            is MessageMediaUi.Photo -> att.localPath?.takeIf { File(it).exists() } ?: att.remoteUrl
                            is MessageMediaUi.Video -> att.thumbnailPath ?: att.localPath ?: att.remoteUrl
                            is MessageMediaUi.Sticker -> att.remoteUrl ?: att.localPath
                            else -> null
                        }
                    }
                }
                val pinnedTotal = pinnedMessages.size.coerceAtLeast(1)
                val currentPinIdx = activePinnedIndex.coerceIn(0, pinnedTotal - 1)
                val pinnedPreviewText = pinnedMessage.text.ifBlank { messageMediaPreviewLabel(pinnedMessage, strings) }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                    border = BorderStroke(
                        0.65.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)
                    ),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .combinedClickable(
                            onClick = {
                                jumpToMessage(pinnedMessage.id)
                                if (pinnedTotal > 1) {
                                    activePinnedIndex = if (currentPinIdx > 0) currentPinIdx - 1 else pinnedTotal - 1
                                }
                            },
                            onLongClick = {
                                showPinnedMessagesSheet = true
                            }
                        )
                        .testTag("pinned_message_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Telegram segmented vertical accent bar on the left
                        val segments = pinnedTotal.coerceAtMost(5)
                        val activeSeg = if (pinnedTotal <= 1) 0 else (currentPinIdx % segments)
                        Column(
                            modifier = Modifier.height(34.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            for (seg in 0 until segments) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .background(
                                            if (seg == activeSeg) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                        )
                                )
                            }
                        }
                        if (!pinnedThumb.isNullOrBlank()) {
                            AsyncImage(
                                model = pinnedThumb,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = if (pinnedTotal > 1) {
                                    "Закреплённое сообщение #${currentPinIdx + 1}"
                                } else {
                                    "Закреплённое сообщение"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            com.example.ui.components.AppleEmojiText(
                                text = pinnedPreviewText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = {
                                if (pinnedTotal > 1) {
                                    showPinnedMessagesSheet = true
                                } else {
                                    onPinMessage(chatId, pinnedMessage.id)
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag(if (pinnedTotal > 1) "pinned_messages_list_btn" else "pinned_message_unpin_btn")
                        ) {
                            Icon(
                                imageVector = if (pinnedTotal > 1) {
                                    Icons.AutoMirrored.Rounded.FormatListBulleted
                                } else {
                                    Icons.Rounded.Close
                                },
                                contentDescription = if (pinnedTotal > 1) "Все закреплённые сообщения" else strings.unpin,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
            if (isRecording && isVideoNoteMode) {
                Box(modifier = Modifier.fillMaxSize().zIndex(4f)) {
                    InlineVideoNoteRecorderOverlay(
                        strings = strings,
                        isLocked = isRecordingLocked,
                        stopSignal = videoStopSignal,
                        cancelSignal = videoCancelSignal,
                        onCancel = {
                            videoStopSignal = 0
                            videoCancelSignal = 0
                            isRecording = false
                            isRecordingLocked = false
                        },
                        onFinished = { path, dur ->
                            videoStopSignal = 0
                            videoCancelSignal = 0
                            isRecording = false
                            isRecordingLocked = false
                            onSendVideoNoteFile(chatId, path, dur, selectedTopicId)
                            scope.launch { listState.animateScrollToItem(0) }
                        },
                        onRequestPermissionDismiss = {
                            videoStopSignal = 0
                            videoCancelSignal = 0
                            isRecording = false
                            isRecordingLocked = false
                        }
                    )
                }
            }
        }
    }
            if (showPinnedMessagesSheet && pinnedMessages.isNotEmpty()) {
                FluxPinnedMessagesOverlay(
                    pinnedMessages = pinnedMessages,
                    strings = strings,
                    onBack = { showPinnedMessagesSheet = false },
                    onJumpToMessage = { msgId ->
                        showPinnedMessagesSheet = false
                        jumpToMessage(msgId)
                    },
                    onUnpinSingle = { msgId ->
                        onPinMessage(chatId, msgId)
                        if (pinnedMessages.size <= 1) {
                            showPinnedMessagesSheet = false
                        }
                    },
                    onUnpinAll = {
                        onUnpinAllMessages(chatId)
                        showPinnedMessagesSheet = false
                    }
                )
            }
        }
    }

    if (pendingAlbumUris.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingAlbumUris = emptyList() },
            title = {
                Text(
                    text = "Отправить медиа (${pendingAlbumUris.size})",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        pendingAlbumUris.forEachIndexed { idx, uri ->
                            val isVid = context.contentResolver.getType(uri).orEmpty().startsWith("video/")
                            Box(
                                modifier = Modifier
                                    .size(92.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Image(
                                    painter = rememberAsyncImagePainter(model = uri),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (isVid) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(4.dp)
                                            .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    ) {
                                        Text("Видео", color = Color.White, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.65f))
                                        .clickable {
                                            pendingAlbumUris = pendingAlbumUris.toMutableList().also { it.removeAt(idx) }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Удалить",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = pendingAlbumCaption,
                        onValueChange = { pendingAlbumCaption = it },
                        placeholder = { Text("Подпись к медиа...") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val toSend = pendingAlbumUris
                        val cap = pendingAlbumCaption.trim()
                        val repId = replyingTo?.id
                        pendingAlbumUris = emptyList()
                        pendingAlbumCaption = ""
                        replyingTo = null
                        onSendMediaAlbumUris(chatId, toSend, cap, repId)
                    },
                    modifier = Modifier.testTag("send_multi_media_button")
                ) {
                    Text("Отправить (${pendingAlbumUris.size})")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingAlbumUris = emptyList() }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    activeMediaEditor?.let { mediaInput ->
        InAppMediaViewerAndEditor(
            input = mediaInput,
            strings = strings,
            onDismiss = { activeMediaEditor = null },
            onSendPhoto = { path, caption, hasSpoiler ->
                activeMediaEditor = null
                onSendEditedPhotoFile(chatId, path, caption, hasSpoiler, selectedTopicId)
            },
            onSendVideo = { path, caption, hasSpoiler, durSec, asVideoNote ->
                activeMediaEditor = null
                if (asVideoNote) {
                    onSendVideoNoteFile(chatId, path, durSec, selectedTopicId)
                } else {
                    onSendEditedVideoFile(chatId, path, caption, hasSpoiler, durSec, selectedTopicId)
                }
            },
            onPostPhotoStory = { path, caption ->
                activeMediaEditor = null
                onPostPhotoStory(path, caption)
            },
            onPostVideoStory = { path, durSec, caption ->
                activeMediaEditor = null
                onPostVideoStory(path, durSec, caption)
            }
        )
    }

    if (showVideoNoteRecorder) {
        VideoNoteRecorderDialog(
            strings = strings,
            onDismiss = { showVideoNoteRecorder = false },
            onRecorded = { path, dur ->
                showVideoNoteRecorder = false
                onSendVideoNoteFile(chatId, path, dur, selectedTopicId)
            }
        )
    }

    if (showGifSheet) {
        GifPickerBottomSheet(
            strings = strings,
            onDismiss = { showGifSheet = false },
            onFetchSavedGifs = onFetchSavedGifs,
            onSearchGifs = { q -> onSearchGifs(chatId, q) },
            onSelectGif = { gif ->
                showGifSheet = false
                onSendGif(chatId, gif)
            }
        )
    }

    if (showScheduleDialog) {
        ScheduleMessageDialog(
            strings = strings,
            onDismiss = { showScheduleDialog = false },
            onSendWithOptions = { silent, schedSec, whenOnline ->
                showScheduleDialog = false
                val txt = inputField.text.trim()
                if (txt.isNotBlank()) {
                    onSendFormatted(
                        chatId,
                        txt,
                        pendingEntities.toList(),
                        replyingTo?.id,
                        silent,
                        schedSec,
                        whenOnline,
                        selectedTopicId,
                        null
                    )
                    replyingTo = null
                    inputField = TextFieldValue("")
                    pendingEntities.clear()
                }
            }
        )
    }

    if (showInsertLinkDialog) {
        val currentSel = when {
            inputField.selection.length > 0 -> inputField.selection
            lastNonEmptySelection != null && lastNonEmptySelection!!.max <= inputField.text.length -> lastNonEmptySelection!!
            else -> null
        }
        val prefilledLabel = remember(showInsertLinkDialog) {
            if (currentSel != null && currentSel.length > 0) {
                inputField.text.substring(
                    currentSel.min.coerceIn(0, inputField.text.length),
                    currentSel.max.coerceIn(0, inputField.text.length)
                )
            } else ""
        }
        var linkLabel by remember(showInsertLinkDialog) { mutableStateOf(prefilledLabel) }
        var linkUrl by remember(showInsertLinkDialog) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showInsertLinkDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    text = "Вставить ссылку",
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = linkLabel,
                        onValueChange = { linkLabel = it },
                        label = { Text("Текст ссылки") },
                        placeholder = { Text("Например: Сайт или Бот") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("insert_link_text_input")
                    )
                    OutlinedTextField(
                        value = linkUrl,
                        onValueChange = { linkUrl = it },
                        label = { Text("URL") },
                        placeholder = { Text("https://max.ru/...") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("insert_link_url_input")
                    )
                }
            },
            confirmButton = {
                val cleanedUrl = linkUrl.trim()
                val canConfirm = cleanedUrl.isNotEmpty()
                Button(
                    enabled = canConfirm,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.testTag("insert_link_confirm_btn"),
                    onClick = {
                        val normalizedUrl = if (cleanedUrl.contains("://")) cleanedUrl else "https://$cleanedUrl"
                        val displayLabel = linkLabel.trim().ifEmpty { cleanedUrl }
                        val txt = inputField.text
                        if (currentSel != null && currentSel.length > 0 && displayLabel == prefilledLabel) {
                            val start = currentSel.min.coerceIn(0, txt.length)
                            val end = currentSel.max.coerceIn(start, txt.length)
                            val len = (end - start).coerceAtLeast(0)
                            if (len > 0) {
                                pendingEntities.removeAll { it.kind == TextEntityKind.URL && it.offset < end && (it.offset + it.length) > start }
                                pendingEntities.add(TextEntityUi(start, len, TextEntityKind.URL, normalizedUrl))
                                entitiesVersion++
                            }
                        } else {
                            val replaceStart = (currentSel?.min ?: inputField.selection.min).coerceIn(0, txt.length)
                            val replaceEnd = (currentSel?.max ?: inputField.selection.max).coerceIn(replaceStart, txt.length)
                            val delta = displayLabel.length - (replaceEnd - replaceStart)
                            val newText = txt.substring(0, replaceStart) + displayLabel + txt.substring(replaceEnd)
                            val shifted = pendingEntities.mapNotNull { e ->
                                val eEnd = e.offset + e.length
                                when {
                                    eEnd <= replaceStart -> e
                                    e.offset >= replaceEnd -> e.copy(offset = (e.offset + delta).coerceAtLeast(0))
                                    else -> null
                                }
                            }
                            pendingEntities.clear()
                            pendingEntities.addAll(shifted)
                            pendingEntities.add(TextEntityUi(replaceStart, displayLabel.length, TextEntityKind.URL, normalizedUrl))
                            inputField = TextFieldValue(
                                text = newText,
                                selection = TextRange(replaceStart + displayLabel.length)
                            )
                            lastNonEmptySelection = null
                            entitiesVersion++
                        }
                        showInsertLinkDialog = false
                    }
                ) {
                    Text("Вставить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showInsertLinkDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }


    if (showContactPicker) {
        ContactPickerDialog(
            strings = strings,
            onDismiss = { showContactPicker = false },
            onFetchContacts = onFetchContacts,
            onSelectContact = { user ->
                showContactPicker = false
                onSendContact(chatId, user, selectedTopicId)
            }
        )
    }

    if (showCreateTopicDialog) {
        CreateForumTopicDialog(
            strings = strings,
            onDismiss = { showCreateTopicDialog = false },
            onCreate = { name ->
                scope.launch {
                    onCreateForumTopic(chatId, name).onSuccess {
                        forumTopics = onFetchForumTopics(chatId)
                    }
                    showCreateTopicDialog = false
                }
            }
        )
    }

    activeCommentsPost?.let { post ->
        ThreadCommentsSheet(
            chatId = chatId,
            postMessage = post,
            strings = strings,
            onDismiss = { activeCommentsPost = null },
            onFetchComments = onFetchThreadComments,
            onSendComment = { threadCid, postId, txt ->
                onSendThreadComment(chatId, postId, threadCid, txt)
            }
        )
    }

    previewStickerForPack?.let { tappedSticker ->
        StickerSetPreviewSheet(
            sticker = tappedSticker,
            onDismiss = { previewStickerForPack = null },
            onFetchStickerSet = onFetchStickerSetForPreview,
            onIsSetSaved = onIsStickerSetSaved,
            onSaveSet = onSaveStickerSet,
            onRemoveSet = onRemoveStickerSet,
            onSendSticker = { st ->
                onSendSticker(chatId, st.localPath.orEmpty(), st.width, st.height, st.emoji, st.stickerId, st.remoteUrl)
            }
        )
    }

    miniAppState?.let { (title, url, miniAppBotId) ->
        val cs = MaterialTheme.colorScheme
        val isDarkScheme = (cs.background.red + cs.background.green + cs.background.blue) < 1.5f
        fun colorToHex(c: Color): String {
            val r = (c.red * 255f).toInt().coerceIn(0, 255)
            val g = (c.green * 255f).toInt().coerceIn(0, 255)
            val b = (c.blue * 255f).toInt().coerceIn(0, 255)
            return "#%02X%02X%02X".format(r, g, b)
        }
        val effectiveBotId = miniAppBotId.takeIf { it > 0L } ?: (chat?.peerUserId ?: 0L)
        val bridgeConfig = remember(url, chatId, effectiveBotId, isDarkScheme) {
            onBuildMiniAppBridgeConfig(
                effectiveBotId,
                chatId,
                url,
                isDarkScheme,
                colorToHex(cs.primary),
                colorToHex(cs.background),
                colorToHex(cs.surfaceVariant),
                colorToHex(cs.onBackground)
            )
        }
        MiniAppWebViewDialog(
            title = title,
            url = url,
            strings = strings,
            bridgeConfigJson = bridgeConfig,
            onSendDataToBot = { payload -> onSendText(chatId, payload, null) },
            onOpenInAppLink = onOpenInAppLink,
            onDismiss = { miniAppState = null }
        )
    }

    if (forwardSourceMessages.isNotEmpty()) {
        var forwardSearchQuery by remember(forwardSourceMessages) { mutableStateOf("") }
        val sortedForwardChats = remember(allChats, forwardSearchQuery) {
            val q = forwardSearchQuery.trim()
            val saved = allChats.filter { it.kind == ChatKind.SAVED_MESSAGES }
            val others = allChats.filter { it.kind != ChatKind.SAVED_MESSAGES }
            val combined = saved + others
            if (q.isEmpty()) combined
            else combined.filter { it.title.contains(q, ignoreCase = true) }
        }
        ModalBottomSheet(
            onDismissRequest = { forwardSourceMessages = emptyList() },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
            contentWindowInsets = { WindowInsets(0) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (forwardSourceMessages.size > 1) "${strings.forward} (${forwardSourceMessages.size})"
                        else strings.forward,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = { forwardSourceMessages = emptyList() }) {
                        Text(strings.cancel)
                    }
                }

                OutlinedTextField(
                    value = forwardSearchQuery,
                    onValueChange = { forwardSearchQuery = it },
                    placeholder = { Text("Поиск чата...") },
                    leadingIcon = { Icon(FluxIcons.Search, contentDescription = null, modifier = Modifier.size(19.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("forward_search_input")
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp, max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(sortedForwardChats, key = { it.id }) { target ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    val ids = forwardSourceMessages.map { it.id }
                                    onForwardMessages(target.id, chatId, ids, forwardHideAuthor)
                                    forwardSourceMessages = emptyList()
                                    selectedMessageIds = emptySet()
                                }
                                .padding(horizontal = 8.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FluxAvatar(
                                title = target.title,
                                localPath = target.avatarLocalPath,
                                size = 44.dp,
                                isSavedMessages = target.kind == ChatKind.SAVED_MESSAGES
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (target.kind == ChatKind.SAVED_MESSAGES) strings.savedMessages else target.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (target.lastMessagePreview.isNotBlank()) {
                                    Text(
                                        text = target.lastMessagePreview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(
                                imageVector = FluxIcons.Send,
                                contentDescription = strings.forward,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Floating bottom Telegram author toggle pill
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (!forwardHideAuthor) MaterialTheme.colorScheme.primary else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .clickable { forwardHideAuthor = false }
                                .testTag("forward_with_author_chip")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                                Text(
                                    text = "С автором",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (!forwardHideAuthor) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (forwardHideAuthor) MaterialTheme.colorScheme.primary else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .clickable { forwardHideAuthor = true }
                                .testTag("forward_without_author_chip")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                                Text(
                                    text = "Без автора",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (forwardHideAuthor) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showStickersSheet) {
        StickersPickerSheet(
            strings = strings,
            onDismiss = { showStickersSheet = false },
            onFetchStickerSets = onFetchStickerSets,
            onRefreshStickerSets = onRefreshStickerSets,
            onSelectSticker = { st ->
                showStickersSheet = false
                onSendSticker(chatId, st.localPath.orEmpty(), st.width, st.height, st.emoji, st.stickerId, st.remoteUrl)
            },
            onOpenStickerCatalog = { showStickerCatalogSheet = true }
        )
    }

    if (showAttachMenu) {
        ChatAttachmentModalSheet(
            strings = strings,
            onDismiss = { showAttachMenu = false },
            onPickMedia = {
                mediaPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                )
            },
            onPickDocument = { docPickerLauncher.launch(arrayOf("*/*")) },
            onPickAudio = { audioPickerLauncher.launch(arrayOf("audio/*")) },
            onPickLocation = {
                val fineOk = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                val coarseOk = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                if (fineOk || coarseOk) {
                    openInteractiveLocationPickerWithGps()
                } else {
                    locationPermLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }
            },
            onPickContact = { showContactPicker = true },
            onCreatePoll = { showPollDialog = true },
            onSendLocalFiles = { files, captionText ->
                files.forEachIndexed { idx, file ->
                    onSendEditedPhotoFile(
                        chatId,
                        file.absolutePath,
                        if (idx == 0) captionText else "",
                        false,
                        selectedTopicId
                    )
                }
            },
            onSendGalleryItems = { items, captionText ->
                scope.launch {
                    val resolved = items.mapNotNull { item ->
                        val file = item.file ?: item.contentUri?.let { uri ->
                            withContext(Dispatchers.IO) {
                                MaxUiHelpers.copyUriToTempFile(context, uri, if (item.isVideo) "vid" else "img")
                            }
                        }
                        if (file != null) item to file.absolutePath else null
                    }
                    if (resolved.isEmpty()) return@launch
                    val first = resolved.first()
                    if (resolved.size == 1 && first.first.isVideo) {
                        activeMediaEditor = InAppMediaInput.VideoSingle(
                            path = first.second,
                            startInEditor = true
                        )
                    } else if (resolved.all { !it.first.isVideo }) {
                        activeMediaEditor = InAppMediaInput.PhotoGallery(
                            paths = resolved.map { it.second },
                            initialIndex = 0,
                            startInEditor = true
                        )
                    } else {
                        // Mixed photo+video multi-selection fallback
                        val uriItems = items.mapNotNull { it.contentUri }
                        if (uriItems.size > 1) {
                            onSendMediaAlbumUris(chatId, uriItems, captionText, replyingTo?.id)
                            replyingTo = null
                        } else {
                            activeMediaEditor = InAppMediaInput.PhotoGallery(
                                paths = resolved.map { it.second },
                                initialIndex = 0,
                                startInEditor = true
                            )
                        }
                    }
                }
            },
            onCreatePollDirect = { question, options, isAnon, allowMulti ->
                onSendPoll(chatId, question, options, isAnon, allowMulti)
            },
            onFetchContactsDirect = onFetchContacts,
            onSelectContactDirect = { user ->
                onSendContact(chatId, user, selectedTopicId)
            }
        )
    }

    if (showEmojiSheet) {
        EmojiStickersGifSheet(
            strings = strings,
            animojiSets = animojiSets,
            onDismiss = { showEmojiSheet = false },
            onInsertEmoji = { emoji ->
                val cur = inputField.text
                inputField = TextFieldValue(cur + emoji, TextRange(cur.length + emoji.length))
            },
            onInsertAnimoji = { item ->
                val cur = inputField.text
                val insertAt = cur.length
                val glyph = item.emoji.ifBlank { "✨" }
                inputField = TextFieldValue(cur + glyph, TextRange(insertAt + glyph.length))
                if (item.stickerId > 0L || !item.lottieUrl.isNullOrBlank()) {
                    pendingEntities.add(
                        TextEntityUi(
                            offset = insertAt,
                            length = glyph.length,
                            kind = TextEntityKind.ANIMOJI,
                            url = item.lottieUrl.orEmpty(),
                            entityId = item.stickerId
                        )
                    )
                    entitiesVersion++
                }
            },
            onFetchStickerSets = onFetchStickerSets,
            onRefreshStickerSets = onRefreshStickerSets,
            onSelectSticker = { st ->
                showEmojiSheet = false
                onSendSticker(chatId, st.localPath.orEmpty(), st.width, st.height, st.emoji, st.stickerId, st.remoteUrl)
            },
            onFetchSavedGifs = onFetchSavedGifs,
            onSearchGifs = { q -> onSearchGifs(chatId, q) },
            onSelectGif = { gif ->
                showEmojiSheet = false
                onSendGif(chatId, gif)
            },
            onOpenStickerCatalog = { showStickerCatalogSheet = true }
        )
    }

    if (showStickerCatalogSheet) {
        StickerCatalogModalSheet(
            onDismiss = { showStickerCatalogSheet = false },
            onFetchTrending = onFetchTrendingStickerSets,
            onSearchSets = onSearchStickerSets,
            onInstallSet = onSaveStickerSet,
            onRemoveSet = onRemoveStickerSet,
            onSelectSticker = { st ->
                showStickerCatalogSheet = false
                onSendSticker(chatId, st.localPath.orEmpty(), st.width, st.height, st.emoji, st.stickerId, st.remoteUrl ?: st.lottieUrl)
            }
        )
    }

    if (showScheduledQueueSheet) {
        ScheduledMessagesQueueSheet(
            scheduledMessages = scheduledMessages,
            onDismiss = { showScheduledQueueSheet = false },
            onRefresh = { onRefreshScheduledMessages(chatId) },
            onSendNow = { msgId -> onSendScheduledMessageNow(chatId, msgId) },
            onEditScheduled = { msgId, newText, newTimeMs ->
                onEditScheduledMessage(chatId, msgId, newText, newTimeMs)
            },
            onCancelScheduled = { msgId -> onCancelScheduledMessage(chatId, msgId) }
        )
    }

    if (showBotCommandsSheet) {
        BotCommandsMenuSheet(
            botTitle = chat?.title.orEmpty().ifBlank { "Команды бота" },
            commands = botCommands,
            onDismiss = { showBotCommandsSheet = false },
            onExecuteCommand = { cmd ->
                showBotCommandsSheet = false
                onSendText(chatId, cmd.command, null)
            }
        )
    }

    if (showInteractiveLocationPicker) {
        InteractiveLocationPickerDialog(
            initialLat = locationPickerInitialCoords.first,
            initialLon = locationPickerInitialCoords.second,
            onDismiss = { showInteractiveLocationPicker = false },
            onSendStatic = { lat, lon, acc, _ ->
                showInteractiveLocationPicker = false
                onSendLocation(chatId, lat, lon, acc, selectedTopicId)
            },
            onSendLive = { lat, lon, minutes, acc, addr ->
                showInteractiveLocationPicker = false
                onSendLiveLocation(chatId, lat, lon, minutes, acc, addr)
            }
        )
    }

    viewingLocationOnMap?.let { loc ->
        InteractiveLocationViewerDialog(
            location = loc,
            onDismiss = { viewingLocationOnMap = null }
        )
    }

    previewPhotoViewerState?.let { (gallerySources, initialIdx) ->
        com.example.ui.components.FluxZoomablePhotoViewerDialog(
            photoSources = gallerySources,
            initialIndex = initialIdx.coerceIn(0, (gallerySources.size - 1).coerceAtLeast(0)),
            title = chat?.title.orEmpty(),
            closeContentDescription = strings.close,
            onDismiss = { previewPhotoViewerState = null },
            onSavePhoto = if (isCopyProtected) null else { src ->
                onSaveUrlMedia(src, false)
            }
        )
    }

    previewRemoteVideoUrl?.let { videoUrl ->
        FluxFullscreenVideoPlayerDialog(
            videoSource = videoUrl,
            strings = strings,
            onDismiss = { previewRemoteVideoUrl = null },
            onSaveVideo = if (isCopyProtected) null else {
                { scope.launch { onSaveUrlMedia(videoUrl, true) } }
            }
        )
    }

    if (showAutoDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showAutoDeleteDialog = false },
            title = { Text(strings.autoDeleteTimer) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "Выкл." to 0,
                        "24 часа" to 86400,
                        "7 дней" to 604800,
                        "30 дней" to 2592000
                    ).forEach { (label, sec) ->
                        OutlinedButton(
                            onClick = {
                                onSetAutoDeleteTime(chatId, sec)
                                showAutoDeleteDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAutoDeleteDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            title = { Text(strings.clearHistory) },
            text = { Text(strings.clearHistoryConfirm) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearHistoryDialog = false
                        onClearChatHistory(chatId, false)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(strings.delete)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    editHistoryDialogMessage?.let { targetMsg ->
        val versions = targetMsg.editHistory
        AlertDialog(
            onDismissRequest = { editHistoryDialogMessage = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = "История изменений",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "current_version") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Текущая версия",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = MaxUiHelpers.formatTimestamp(targetMsg.timestamp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = targetMsg.text.ifBlank { "(без текста)" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (versions.isEmpty()) {
                        item(key = "no_saved_versions") {
                            Text(
                                text = "Предыдущие версии не сохранены. Включите «Режим изменений» в настройках приватности, чтобы Flux сохранял прошлые варианты отредактированных сообщений.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        val reversedVersions = versions.withIndex().reversed().toList()
                        items(reversedVersions, key = { "ver_${it.index}" }) { indexed ->
                            val v = indexed.value
                            val label = if (indexed.index == 0) "Исходная версия" else "Версия #${indexed.index + 1}"
                            val timeSec = (if (v.timestampMs > 9_999_999_999L) v.timestampMs / 1000L else v.timestampMs).toInt()
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (timeSec > 0) {
                                            Text(
                                                text = MaxUiHelpers.formatTimestamp(timeSec),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        text = v.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { editHistoryDialogMessage = null },
                    modifier = Modifier.testTag("edit_history_close_button")
                ) {
                    Text(strings.close)
                }
            }
        )
    }

    if (showPollDialog) {
        CreatePollDialog(
            strings = strings,
            onDismiss = { showPollDialog = false },
            onCreatePoll = { q, opts, anon, multi ->
                showPollDialog = false
                onSendPoll(chatId, q, opts, anon, multi)
            }
        )
    }

    val readStatusMsg = readStatusTargetMessage
    if (readStatusMsg != null) {
        ModalBottomSheet(
            onDismissRequest = { readStatusTargetMessage = null }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Кто прочитал сообщение",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (readStatusLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    val status = readStatusResult ?: com.flux.shared.max.MaxMessageReadStatus()
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DoneAll,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Прочитали (${status.readBy.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        if (status.readBy.isEmpty()) {
                            item {
                                Text(
                                    text = "Пока никто не прочитал",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 6.dp, bottom = 4.dp)
                                )
                            }
                        } else {
                            items(status.readBy, key = { "read_${it.id}" }) { user ->
                                val userReaction = readStatusReactions[user.id]
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            readStatusTargetMessage = null
                                            scope.launch { onOpenUserProfile(user.id) }
                                        }
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    FluxAvatar(
                                        title = user.fullName,
                                        localPath = user.avatarUrl,
                                        size = 38.dp,
                                        isOnline = user.isOnline && !user.isBot
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = user.fullName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (user.isOnline && !user.isBot) {
                                            Text(
                                                text = strings.online,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    if (!userReaction.isNullOrBlank()) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                        ) {
                                            Text(
                                                text = userReaction,
                                                fontSize = 15.sp,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.DoneAll,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        item {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Не прочитали (${status.unreadBy.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (status.unreadBy.isEmpty()) {
                            item {
                                Text(
                                    text = "Все участники прочитали сообщение",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 6.dp, bottom = 12.dp)
                                )
                            }
                        } else {
                            items(status.unreadBy, key = { "unread_${it.id}" }) { user ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            readStatusTargetMessage = null
                                            scope.launch { onOpenUserProfile(user.id) }
                                        }
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    FluxAvatar(
                                        title = user.fullName,
                                        localPath = user.avatarUrl,
                                        size = 38.dp,
                                        isOnline = user.isOnline && !user.isBot
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = user.fullName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (user.isOnline && !user.isBot) {
                                            Text(
                                                text = strings.online,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    reactionsTargetMessage?.let { targetMsg ->
        ModalBottomSheet(
            onDismissRequest = { reactionsTargetMessage = null }
        ) {
            val allReactions = reactionsResult
            val emojiOrder = remember(targetMsg.reactions, allReactions) {
                val counts = LinkedHashMap<String, Int>()
                targetMsg.reactions.forEach { r -> counts[r.emoji] = r.count }
                allReactions.groupBy { it.emoji }.forEach { (e, list) ->
                    if (e.isNotBlank()) counts[e] = maxOf(counts[e] ?: 0, list.size)
                }
                counts.entries.toList()
            }
            val totalReactionsCount = remember(emojiOrder, allReactions) {
                val sumChips = emojiOrder.sumOf { it.value }
                maxOf(sumChips, allReactions.size)
            }
            val filteredUsers = remember(allReactions, reactionsFilterEmoji) {
                val f = reactionsFilterEmoji
                if (f.isNullOrBlank()) allReactions else allReactions.filter { it.emoji == f }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EmojiEmotions,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Кто поставил реакции",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (emojiOrder.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item(key = "react_filter_all") {
                            FilterChip(
                                selected = reactionsFilterEmoji == null,
                                onClick = { reactionsFilterEmoji = null },
                                label = { Text("Все ($totalReactionsCount)") },
                                modifier = Modifier.testTag("reactions_filter_all")
                            )
                        }
                        items(emojiOrder, key = { "react_filter_${it.key}" }) { (emoji, cnt) ->
                            FilterChip(
                                selected = reactionsFilterEmoji == emoji,
                                onClick = {
                                    reactionsFilterEmoji = if (reactionsFilterEmoji == emoji) null else emoji
                                },
                                label = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        com.example.ui.components.AppleEmojiIcon(emoji = emoji, size = 16.dp)
                                        Text(cnt.toString())
                                    }
                                }
                            )
                        }
                    }
                }

                if (reactionsLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (filteredUsers.isEmpty()) {
                    Text(
                        text = if (allReactions.isEmpty()) {
                            "Список поставивших реакции недоступен для этого сообщения"
                        } else {
                            "Никто не поставил эту реакцию"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 18.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(
                            items = filteredUsers,
                            key = { "react_user_${it.userId}_${it.emoji}" }
                        ) { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        reactionsTargetMessage = null
                                        if (entry.userId > 0L && !isSupportOnlyBannedMode) {
                                            scope.launch { onOpenUserProfile(entry.userId) }
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FluxAvatar(
                                    title = entry.displayName,
                                    localPath = entry.avatarUrl,
                                    size = 38.dp
                                )
                                com.example.ui.components.AppleEmojiText(
                                    text = entry.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                com.example.ui.components.AppleEmojiIcon(
                                    emoji = entry.emoji,
                                    size = 22.dp
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubbleRow(
    message: MessageItemUi,
    textSizeSp: Float,
    strings: FluxStrings,
    isVoiceActive: Boolean,
    isPlayingVoice: Boolean,
    isBufferingVoice: Boolean,
    voicePositionMs: Int,
    voiceDurationMs: Int,
    voiceSpeed: Float,
    documentDownloadState: FileDownloadStateUi?,
    playingAudioPath: String?,
    showSenderName: Boolean,
    showSenderAvatar: Boolean = showSenderName,
    isHighlighted: Boolean = false,
    isBotChat: Boolean = false,
    isChannelChat: Boolean = false,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    isCurrentUserOwner: Boolean = false,
    isCopyProtected: Boolean = false,
    onStartMediaDownload: ((MessageMediaUi, (String) -> Unit) -> Unit)? = null,
    onCancelMediaDownload: (() -> Unit)? = null,
    onToggleSelect: () -> Unit = {},
    onStartSelection: () -> Unit = {},
    onCancelPollVote: () -> Unit = {},
    onDeleteForFlux: () -> Unit = {},
    onOpenInAppLink: (String) -> Unit = {},
    onJumpToMessage: (Long) -> Unit = {},
    onOpenSenderProfile: (Long) -> Unit = {},
    onShowReadStatus: () -> Unit = {},
    onShowReactions: (String?) -> Unit = {},
    onShowEditHistory: () -> Unit = {},
    showChannelCommentsButton: Boolean = false,
    onStickerClick: (MessageMediaUi.Sticker) -> Unit = {},
    onSaveToDownloads: (() -> Unit)? = null,
    onSaveFileAs: (() -> Unit)? = null,
    onSwipeBackDrag: (Float) -> Unit = {},
    onSwipeBackEnd: () -> Unit = {},
    onSwipeBackCancel: () -> Unit = {},
    uploadProgress: Float? = null,
    onOpenLocationMap: (MessageMediaUi.Location) -> Unit = {},
    modifier: Modifier = Modifier,
    onPhotoClick: (String) -> Unit,
    onVideoClick: (String) -> Unit,
    onDownloadFile: (Int) -> Unit,
    onResolveMediaUrl: suspend (MessageMediaUi) -> String? = { null },
    voiceTranscription: String? = null,
    isTranscribingVoice: Boolean = false,
    onRequestVoiceTranscription: (Long) -> Unit = {},
    onVotePoll: (Int) -> Unit,
    onDocumentClick: (MessageMediaUi.Document) -> Unit,
    onPlayVoice: (String) -> Unit,
    onSeekVoiceFraction: (Float) -> Unit,
    onCycleVoiceSpeed: () -> Unit,
    onPlayAudioTrack: (String, String, String) -> Unit,
    onOpenUserChat: (Long) -> Unit,
    onCallbackClick: (ByteArray) -> Unit,
    onCallbackButtonClick: ((com.example.data.InlineButtonUi) -> Unit)? = null,
    onWebAppClick: (com.example.data.InlineButtonUi) -> Unit,
    onOpenComments: () -> Unit,
    onTranslate: () -> Unit,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onForward: () -> Unit,
    onPin: () -> Unit,
    onDelete: (Boolean) -> Unit,
    onToggleReaction: (String, Boolean) -> Unit,
    onRetryFailed: () -> Unit = {},
    onCancelFailed: () -> Unit = {}
) {
    val fluxColors = LocalFluxColors.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val maxSwipePx = with(density) { 64.dp.toPx() }
    val swipeOffset = remember { Animatable(0f) }
    var triggeredHaptic by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showFailedErrorMenu by remember(message.id) { mutableStateOf(false) }
    var mediaSpoilerRevealed by remember(message.id) { mutableStateOf(false) }
    var showDoubleTapHeart by remember(message.id) { mutableStateOf(false) }
    LaunchedEffect(showDoubleTapHeart) {
        if (showDoubleTapHeart) {
            delay(650L)
            showDoubleTapHeart = false
        }
    }
    val triggerQuickReaction: () -> Unit = {
        val quickEmoji = "❤️"
        val alreadyChosen = message.reactions.any { it.emoji == quickEmoji && it.isChosen }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onToggleReaction(quickEmoji, alreadyChosen)
        if (!alreadyChosen) {
            showDoubleTapHeart = true
        }
    }

    val visual = LocalFluxVisualConfig.current
    val baseBubbleBg = if (message.isOutgoing) fluxColors.outgoingBubble else fluxColors.incomingBubble
    val bubbleBg = baseBubbleBg
    val bubbleText = if (message.isOutgoing) fluxColors.outgoingBubbleText else fluxColors.incomingBubbleText
    val highlightBg by animateColorAsState(
        targetValue = when {
            isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)
            isHighlighted -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
            else -> Color.Transparent
        },
        animationSpec = tween(160),
        label = "msg_row_select_bg"
    )

    // Track exact own-bubble horizontal bounds so swipe left-to-right works everywhere EXCEPT on own message bubbles
    var rowLeftInRoot by remember(message.id) { mutableStateOf(0f) }
    var ownBubbleLeftInRoot by remember(message.id) { mutableStateOf(Float.MAX_VALUE) }
    var ownBubbleRightInRoot by remember(message.id) { mutableStateOf(0f) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                rowLeftInRoot = coords.positionInRoot().x
            }
            .clip(RoundedCornerShape(14.dp))
            .background(highlightBg)
            .pointerInput(message.id, message.isOutgoing) {
                // 0 = undecided, -1 = reply (right-to-left), 1 = chat exit (left-to-right)
                var dragMode = 0
                var startedOnOwnBubble = false
                detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                        triggeredHaptic = false
                        dragMode = 0
                        val touchRootX = rowLeftInRoot + startOffset.x
                        startedOnOwnBubble = message.isOutgoing && (
                            if (ownBubbleRightInRoot > ownBubbleLeftInRoot) {
                                touchRootX in (ownBubbleLeftInRoot - 12f)..(ownBubbleRightInRoot + 12f)
                            } else {
                                true
                            }
                        )
                    },
                    onDragEnd = {
                        when (dragMode) {
                            1 -> onSwipeBackEnd()
                            -1 -> {
                                if (swipeOffset.value <= -maxSwipePx * 0.72f) {
                                    onReply()
                                }
                                scope.launch {
                                    if (visual.isUltraLite) {
                                        swipeOffset.snapTo(0f)
                                    } else {
                                        swipeOffset.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium))
                                    }
                                }
                            }
                        }
                        dragMode = 0
                    },
                    onDragCancel = {
                        when (dragMode) {
                            1 -> onSwipeBackCancel()
                            -1 -> scope.launch { swipeOffset.animateTo(0f) }
                        }
                        dragMode = 0
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        if (dragMode == 0) {
                            if (dragAmount < -1.5f) {
                                dragMode = -1
                            } else if (dragAmount > 1.5f) {
                                // Left-to-right swipe: allow chat exit EVERYWHERE except on own outgoing message bubble
                                dragMode = if (startedOnOwnBubble) 2 else 1
                            }
                        }
                        when (dragMode) {
                            1 -> onSwipeBackDrag(dragAmount)
                            -1 -> {
                                val next = (swipeOffset.value + dragAmount).coerceIn(-maxSwipePx, 0f)
                                if (next <= -maxSwipePx * 0.72f && !triggeredHaptic) {
                                    triggeredHaptic = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                scope.launch { swipeOffset.snapTo(next) }
                            }
                            else -> Unit
                        }
                    }
                )
            }
    ) {
        val replyProgress = (-swipeOffset.value / maxSwipePx).coerceIn(0f, 1f)
        if (replyProgress > 0.05f) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 8.dp)
                    .size(32.dp)
                    .scale(0.6f + 0.4f * replyProgress)
                    .alpha(replyProgress)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Reply,
                        contentDescription = strings.reply,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 2.dp, top = 4.dp, bottom = 4.dp)
                    .width(3.5.dp)
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }

        val visualAlbumItemsForBubble = remember(message.attachments) {
            message.attachments.filter { it is MessageMediaUi.Photo || it is MessageMediaUi.Video }
        }
        val isDirectMediaBubble = message.media is MessageMediaUi.VideoNote ||
            message.media is MessageMediaUi.Photo ||
            message.media is MessageMediaUi.Video ||
            message.media is MessageMediaUi.Animation ||
            visualAlbumItemsForBubble.size > 1

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 52.dp)
                .graphicsLayer { translationX = swipeOffset.value }
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (isSelectionMode) onToggleSelect() else showMenu = true },
                    onDoubleClick = { if (isSelectionMode) onToggleSelect() else triggerQuickReaction() },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (isSelectionMode) onToggleSelect() else onStartSelection()
                    }
                )
                .padding(vertical = 2.dp, horizontal = 4.dp),
            horizontalArrangement = if (message.isOutgoing) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Bottom
        ) {
            if (isSelectionMode) {
                val checkScale by animateFloatAsState(
                    targetValue = if (isSelected) 1f else 0.92f,
                    animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
                    label = "msg_check_scale"
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .padding(start = 6.dp, end = 8.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable { onToggleSelect() }
                        .testTag("message_select_checkbox_${message.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                        border = if (isSelected) null else BorderStroke(
                            1.8.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.78f)
                        ),
                        shadowElevation = if (isSelected) 2.dp else 0.dp,
                        modifier = Modifier
                            .size(23.dp)
                            .scale(checkScale)
                    ) {
                        if (isSelected) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Выбрано",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
            if (!message.isOutgoing && showSenderAvatar) {
                Box(
                    modifier = Modifier
                        .padding(end = 6.dp, bottom = 2.dp)
                        .clip(CircleShape)
                        .clickable { if (isSelectionMode) onToggleSelect() else onOpenSenderProfile(message.sender.id) }
                        .testTag("message_sender_avatar_${message.id}")
                ) {
                    FluxAvatar(
                        title = message.senderName.ifBlank { "?" },
                        localPath = message.senderAvatarPath,
                        size = 34.dp
                    )
                }
            }
            if (message.isOutgoing && message.sendingStateFailed) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .padding(end = 2.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .combinedClickable(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRetryFailed()
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showFailedErrorMenu = true
                            }
                        )
                        .testTag("message_failed_error_badge_${message.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.error,
                        shadowElevation = 2.dp,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PriorityHigh,
                                contentDescription = "Ошибка отправки — нажмите для повтора или удерживайте для отмены",
                                tint = MaterialTheme.colorScheme.onError,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = showFailedErrorMenu,
                        onDismissRequest = { showFailedErrorMenu = false }
                    ) {
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            text = { Text("Повторить отправку") },
                            onClick = {
                                showFailedErrorMenu = false
                                onRetryFailed()
                            },
                            modifier = Modifier.testTag("failed_menu_retry_${message.id}")
                        )
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            text = {
                                Text(
                                    text = "Отменить отправку",
                                    color = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                showFailedErrorMenu = false
                                onCancelFailed()
                            },
                            modifier = Modifier.testTag("failed_menu_cancel_${message.id}")
                        )
                    }
                }
            }
            Box(
                modifier = Modifier.onGloballyPositioned { coords ->
                    if (message.isOutgoing) {
                        val pos = coords.positionInRoot()
                        ownBubbleLeftInRoot = pos.x
                        ownBubbleRightInRoot = pos.x + coords.size.width
                    }
                }
            ) {
                val jumboAnimojiEntities = remember(
                    message.text,
                    message.media,
                    message.attachments.size,
                    message.entities,
                    message.isDeletedByPeer,
                    message.replyTo,
                    message.forwardedFrom
                ) {
                    val animojis = message.entities.filter { it.kind == TextEntityKind.ANIMOJI }
                    if (animojis.isNotEmpty() && animojis.size <= 4 &&
                        message.media is MessageMediaUi.None &&
                        message.attachments.isEmpty() &&
                        !message.isDeletedByPeer &&
                        message.replyTo == null &&
                        message.forwardedFrom.isNullOrBlank() &&
                        message.inlineButtons.isEmpty() &&
                        message.commentCount == 0
                    ) {
                        val stripped = buildString {
                            var cursor = 0
                            animojis.sortedBy { it.offset }.forEach { e ->
                                val s = e.offset.coerceIn(0, message.text.length)
                                val end = (e.offset + e.length).coerceIn(s, message.text.length)
                                if (s > cursor) append(message.text.substring(cursor, s))
                                cursor = maxOf(cursor, end)
                            }
                            if (cursor < message.text.length) append(message.text.substring(cursor))
                        }
                        if (stripped.isBlank()) animojis.sortedBy { it.offset } else null
                    } else null
                }
                val jumboEmojis = remember(
                    message.text,
                    message.media,
                    message.attachments.size,
                    message.entities.size,
                    message.isDeletedByPeer,
                    message.replyTo,
                    message.forwardedFrom
                ) {
                    if (message.media is MessageMediaUi.None &&
                        message.attachments.isEmpty() &&
                        message.entities.isEmpty() &&
                        !message.isDeletedByPeer &&
                        message.replyTo == null &&
                        message.forwardedFrom.isNullOrBlank() &&
                        message.inlineButtons.isEmpty() &&
                        message.commentCount == 0
                    ) {
                        extractJumboEmojisOrNull(message.text)
                    } else {
                        null
                    }
                }
                val isFramelessMedia = (message.media is MessageMediaUi.Sticker || message.media is MessageMediaUi.VideoNote) &&
                    message.text.isBlank() &&
                    message.replyTo == null &&
                    message.forwardedFrom.isNullOrBlank() &&
                    !message.isDeletedByPeer &&
                    message.inlineButtons.isEmpty() &&
                    message.commentCount == 0
                val isJumboFrameless = !jumboAnimojiEntities.isNullOrEmpty() || !jumboEmojis.isNullOrEmpty()
                val cornerDp = when (visual.chatDesignStyle) {
                    ChatDesignStyle.NEW -> visual.bubbleCornerDp.coerceIn(16f, 22f)
                    ChatDesignStyle.OLD -> visual.bubbleCornerDp.coerceIn(14f, 20f)
                }
                val tailDp = if (visual.chatDesignStyle == ChatDesignStyle.NEW) 6f else 5f
                val hasInlineButtons = message.inlineButtons.isNotEmpty()
                val bubbleShape = RoundedCornerShape(
                    topStart = cornerDp.dp,
                    topEnd = cornerDp.dp,
                    bottomStart = when {
                        hasInlineButtons -> 10.dp
                        message.isOutgoing -> cornerDp.dp
                        else -> tailDp.dp
                    },
                    bottomEnd = when {
                        hasInlineButtons -> 10.dp
                        message.isOutgoing -> tailDp.dp
                        else -> cornerDp.dp
                    }
                )
                Column(
                    horizontalAlignment = if (message.isOutgoing) Alignment.End else Alignment.Start
                ) {
                Surface(
                    shape = bubbleShape,
                    color = if (isFramelessMedia || isJumboFrameless) Color.Transparent else bubbleBg,
                    shadowElevation = if (visual.chatDesignStyle == ChatDesignStyle.OLD && !isFramelessMedia && !isJumboFrameless) 0.8.dp else 0.dp,
                    border = when {
                        isFramelessMedia || isJumboFrameless -> null
                        isSelected -> BorderStroke(1.6.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
                        message.sendingStateFailed -> BorderStroke(1.2.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.70f))
                        message.isDeletedByPeer && !visual.isNewDesign -> BorderStroke(1.2.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f))
                        visual.chatDesignStyle == ChatDesignStyle.OLD && !message.isOutgoing -> BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                        else -> null
                    },
                    modifier = Modifier
                        .widthIn(min = 84.dp, max = 314.dp)
                        .defaultMinSize(minHeight = 46.dp)
                        .then(
                            if (visual.isNewDesign && message.isDeletedByPeer) {
                                Modifier.graphicsLayer { alpha = 0.72f }
                            } else {
                                Modifier
                            }
                        )
                        .combinedClickable(
                            onClick = {
                                if (isSelectionMode) {
                                    onToggleSelect()
                                } else if (!isDirectMediaBubble) {
                                    showMenu = true
                                }
                            },
                            onDoubleClick = { if (isSelectionMode) onToggleSelect() else triggerQuickReaction() },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (isSelectionMode) onToggleSelect() else onStartSelection()
                            }
                        )
                ) {
                Column(
                    modifier = Modifier.padding(
                        horizontal = when {
                            isFramelessMedia || isJumboFrameless -> 4.dp
                            visual.chatDesignStyle == ChatDesignStyle.NEW -> 14.dp
                            else -> 12.dp
                        },
                        vertical = when {
                            isFramelessMedia || isJumboFrameless -> 4.dp
                            visual.chatDesignStyle == ChatDesignStyle.NEW -> 9.dp
                            else -> 7.dp
                        }
                    )
                ) {
                    if (message.isDeletedByPeer && !visual.isNewDesign) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.padding(bottom = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Удалено",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Удалено",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    if (showSenderName && message.senderName.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onOpenSenderProfile(message.sender.id) }
                        ) {
                            Text(
                                text = message.senderName,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            FluxBadge(
                                userId = message.sender.id.takeIf { it != 0L },
                                displayName = message.senderName,
                                size = 15.dp
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                    }

                    if (!message.forwardedFrom.isNullOrBlank()) {
                        val fwdUid = message.forwardedFromUserId?.takeIf { it > 0L }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .then(
                                    if (fwdUid != null) {
                                        Modifier
                                            .clickable { onOpenSenderProfile(fwdUid) }
                                            .testTag("forwarded_author_${message.id}")
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(vertical = 1.dp)
                        ) {
                            Text(
                                text = "${strings.forwardedFrom} ${message.forwardedFrom}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (fwdUid != null) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (fwdUid != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                    }

                    message.replyTo?.let { reply ->
                        Surface(
                            shape = RoundedCornerShape(11.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 5.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .clickable { onJumpToMessage(reply.messageId) }
                                .testTag("message_reply_quote_${message.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .height(IntrinsicSize.Min)
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .defaultMinSize(minHeight = 28.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    if (reply.senderName.isNotBlank()) {
                                        com.example.ui.components.AppleEmojiText(
                                            text = reply.senderName,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    com.example.ui.components.AppleEmojiText(
                                        text = reply.snippet,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    val fluxGifUrl = remember(message.text) {
                        FluxGifProtocol.extractGifUrl(message.text)
                    }

                    val visualAlbumItems = remember(message.attachments) {
                        message.attachments.filter { it is MessageMediaUi.Photo || it is MessageMediaUi.Video }
                    }
                    if (fluxGifUrl == null && visualAlbumItems.size > 1) {
                        val photoContext = LocalContext.current
                        val hasOddLead = visualAlbumItems.size % 2 == 1
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                        ) {
                            var cursor = 0
                            if (hasOddLead) {
                                val lead = visualAlbumItems[0]
                                AlbumMediaTile(
                                    media = lead,
                                    photoContext = photoContext,
                                    strings = strings,
                                    isSelectionMode = isSelectionMode,
                                    onToggleSelect = onToggleSelect,
                                    onPhotoClick = onPhotoClick,
                                    onVideoClick = onVideoClick,
                                    onDownloadFile = onDownloadFile,
                                    onResolveMediaUrl = onResolveMediaUrl,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(176.dp)
                                )
                                cursor = 1
                            }
                            while (cursor < visualAlbumItems.size) {
                                val leftItem = visualAlbumItems[cursor]
                                val rightItem = visualAlbumItems.getOrNull(cursor + 1)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    AlbumMediaTile(
                                        media = leftItem,
                                        photoContext = photoContext,
                                        strings = strings,
                                        isSelectionMode = isSelectionMode,
                                        onToggleSelect = onToggleSelect,
                                        onPhotoClick = onPhotoClick,
                                        onVideoClick = onVideoClick,
                                        onDownloadFile = onDownloadFile,
                                        onResolveMediaUrl = onResolveMediaUrl,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(132.dp)
                                    )
                                    if (rightItem != null) {
                                        AlbumMediaTile(
                                            media = rightItem,
                                            photoContext = photoContext,
                                            strings = strings,
                                            isSelectionMode = isSelectionMode,
                                            onToggleSelect = onToggleSelect,
                                            onPhotoClick = onPhotoClick,
                                            onVideoClick = onVideoClick,
                                            onDownloadFile = onDownloadFile,
                                            onResolveMediaUrl = onResolveMediaUrl,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(132.dp)
                                        )
                                    }
                                }
                                cursor += 2
                            }
                        }
                        if (message.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                    } else if (fluxGifUrl == null) when (val media = message.media) {
                        is MessageMediaUi.Photo -> {
                            val photoContext = LocalContext.current
                            val photoModel: Any? = remember(media.localPath, media.remoteUrl) {
                                when {
                                    !media.localPath.isNullOrBlank() && File(media.localPath).exists() -> File(media.localPath)
                                    !media.remoteUrl.isNullOrBlank() -> media.remoteUrl
                                    else -> null
                                }
                            }
                            if (photoModel != null) {
                                val hideSpoiler = media.hasSpoiler && !mediaSpoilerRevealed
                                val photoMemKey = remember(photoModel) {
                                    com.example.ui.components.fluxCanonicalImageCacheKey(photoModel, "chat720")
                                }
                                val photoDiskKey = remember(photoModel) {
                                    com.example.ui.components.fluxCanonicalImageCacheKey(photoModel)
                                }
                                val photoRequest = remember(photoModel, photoMemKey) {
                                    ImageRequest.Builder(photoContext)
                                        .data(photoModel)
                                        .size(Size(1080, 1080))
                                        .memoryCacheKey(photoMemKey)
                                        .diskCacheKey(photoDiskKey)
                                        .placeholderMemoryCacheKey(coil.memory.MemoryCache.Key(photoMemKey))
                                        .crossfade(false)
                                        .build()
                                }
                                val photoPainter = rememberAsyncImagePainter(model = photoRequest)
                                val intrinsic = photoPainter.intrinsicSize
                                val computedAspect = remember(intrinsic, media.width, media.height) {
                                    val candidate = when {
                                        intrinsic.isSpecified &&
                                            intrinsic.width.isFinite() && intrinsic.height.isFinite() &&
                                            intrinsic.width > 1f && intrinsic.height > 1f ->
                                            intrinsic.width / intrinsic.height
                                        media.width > 0 && media.height > 0 ->
                                            media.width.toFloat() / media.height.toFloat()
                                        else -> 1.33f
                                    }
                                    if (candidate.isFinite() && candidate > 0f) {
                                        candidate.coerceIn(0.55f, 1.95f)
                                    } else {
                                        1.33f
                                    }
                                }
                                val isPhotoLoading = photoPainter.state is coil.compose.AsyncImagePainter.State.Loading
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .boundedMediaAspectRatio(
                                            aspectRatio = computedAspect,
                                            minHeight = 100.dp,
                                            maxHeight = 340.dp
                                        )
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                        .clickable {
                                            if (isSelectionMode) {
                                                onToggleSelect()
                                            } else if (hideSpoiler) {
                                                mediaSpoilerRevealed = true
                                            } else if (documentDownloadState?.isDownloading == true) {
                                                onCancelMediaDownload?.invoke()
                                            } else {
                                                val target = documentDownloadState?.localPath?.takeIf { File(it).exists() }
                                                    ?: (photoModel as? File)?.absolutePath
                                                    ?: media.remoteUrl
                                                if (!target.isNullOrBlank()) onPhotoClick(target)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        painter = photoPainter,
                                        contentDescription = strings.photoLabel,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (!hideSpoiler && (isPhotoLoading || documentDownloadState?.isDownloading == true)) {
                                        FluxTelegramDownloadBadge(
                                            downloadState = documentDownloadState,
                                            isBusy = isPhotoLoading,
                                            isReady = false,
                                            badgeSize = 48.dp,
                                            showStatusPill = documentDownloadState?.isDownloading == true
                                        )
                                    }
                                    if (hideSpoiler) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color(0xEE22252E)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(Icons.Rounded.HideImage, contentDescription = null, tint = Color.White)
                                                Text(strings.tapToRevealSpoiler, color = Color.White, style = MaterialTheme.typography.labelLarge)
                                            }
                                        }
                                    }
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(140.dp)
                                        .clickable {
                                            if (documentDownloadState?.isDownloading == true) {
                                                onCancelMediaDownload?.invoke()
                                            } else if (onStartMediaDownload != null) {
                                                onStartMediaDownload(media) { localPath -> onPhotoClick(localPath) }
                                            } else {
                                                onDownloadFile(media.fileId)
                                            }
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        FluxTelegramDownloadBadge(
                                            downloadState = documentDownloadState,
                                            isReady = false,
                                            badgeSize = 50.dp,
                                            showStatusPill = true
                                        )
                                    }
                                }
                            }
                            if (message.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                        }

                        is MessageMediaUi.Sticker -> {
                            StickerBubbleView(
                                sticker = media,
                                onDownloadFile = onDownloadFile,
                                onClick = {
                                    if (isSelectionMode) onToggleSelect() else onStickerClick(media)
                                }
                            )
                        }

                        is MessageMediaUi.VideoNote -> {
                            VideoNoteBubble(
                                videoNote = media,
                                strings = strings,
                                onDownloadFile = onDownloadFile,
                                onResolveUrl = { onResolveMediaUrl(media) },
                                messageId = message.id,
                                transcription = voiceTranscription,
                                isTranscribing = isTranscribingVoice,
                                onRequestTranscription = if (media.remoteId > 0L) {
                                    { onRequestVoiceTranscription(media.remoteId) }
                                } else null,
                                isSelectionMode = isSelectionMode,
                                onToggleSelect = onToggleSelect,
                                downloadState = documentDownloadState,
                                onStartDownload = if (onStartMediaDownload != null) {
                                    { onReady -> onStartMediaDownload(media, onReady) }
                                } else null,
                                onCancelDownload = onCancelMediaDownload
                            )
                        }

                        is MessageMediaUi.Animation -> {
                            val animSource = remember(media.localPath, media.remoteUrl, documentDownloadState?.localPath) {
                                documentDownloadState?.localPath?.takeIf { it.isNotBlank() && File(it).exists() }
                                    ?: media.localPath?.takeIf { it.isNotBlank() && File(it).exists() }
                                    ?: media.remoteUrl?.takeIf { it.isNotBlank() }
                            }
                            val animAspect = if (media.width > 0 && media.height > 0) {
                                (media.width.toFloat() / media.height.toFloat()).coerceIn(0.6f, 1.95f)
                            } else {
                                1.35f
                            }
                            if (animSource != null) {
                                InlineLoopingVideoBox(
                                    path = animSource,
                                    muted = true,
                                    fillCrop = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .boundedMediaAspectRatio(
                                            aspectRatio = animAspect,
                                            minHeight = 110.dp,
                                            maxHeight = 320.dp
                                        )
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(120.dp)
                                        .clickable {
                                            if (documentDownloadState?.isDownloading == true) {
                                                onCancelMediaDownload?.invoke()
                                            } else if (onStartMediaDownload != null) {
                                                onStartMediaDownload(media) { _ -> }
                                            } else {
                                                onDownloadFile(media.fileId)
                                            }
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        FluxTelegramDownloadBadge(
                                            downloadState = documentDownloadState,
                                            isReady = false,
                                            badgeSize = 48.dp,
                                            showStatusPill = true
                                        )
                                    }
                                }
                            }
                            if (message.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                        }

                        is MessageMediaUi.Audio -> {
                            val audioSource = remember(media.localPath, media.remoteUrl, documentDownloadState?.localPath) {
                                documentDownloadState?.localPath?.takeIf { it.isNotBlank() && File(it).exists() }
                                    ?: media.localPath?.takeIf { File(it).exists() }
                                    ?: media.remoteUrl
                            }
                            AudioTrackBubble(
                                audio = media,
                                isPlaying = playingAudioPath != null && audioSource != null && playingAudioPath == audioSource,
                                strings = strings,
                                onPlayClick = { p -> onPlayAudioTrack(p, media.title, media.performer) },
                                onDownloadFile = onDownloadFile,
                                onResolveUrl = { onResolveMediaUrl(media) },
                                downloadState = documentDownloadState,
                                onStartDownload = if (onStartMediaDownload != null) {
                                    { onReady -> onStartMediaDownload(media, onReady) }
                                } else null,
                                onCancelDownload = onCancelMediaDownload
                            )
                        }

                        is MessageMediaUi.Location -> {
                            LocationBubble(
                                location = media,
                                strings = strings,
                                onOpenInteractiveMap = { onOpenLocationMap(media) }
                            )
                        }

                        is MessageMediaUi.Contact -> {
                            ContactBubble(
                                contact = media,
                                strings = strings,
                                onOpenUserChat = onOpenUserChat
                            )
                        }

                        is MessageMediaUi.VoiceNote -> {
                            VoiceMessageBubble(
                                messageId = message.id,
                                media = media,
                                isActive = isVoiceActive,
                                isPlaying = isPlayingVoice,
                                isBuffering = isBufferingVoice,
                                positionMs = voicePositionMs,
                                durationMs = voiceDurationMs,
                                playbackSpeed = voiceSpeed,
                                bubbleTextColor = bubbleText,
                                strings = strings,
                                onTogglePlayPause = onPlayVoice,
                                onSeekFraction = onSeekVoiceFraction,
                                onCycleSpeed = onCycleVoiceSpeed,
                                onResolveUrl = { onResolveMediaUrl(media) },
                                onDownloadFallback = onDownloadFile,
                                transcription = voiceTranscription,
                                isTranscribing = isTranscribingVoice,
                                onRequestTranscription = if (media.remoteId > 0L) {
                                    { onRequestVoiceTranscription(media.remoteId) }
                                } else null,
                                downloadState = documentDownloadState,
                                onStartDownload = if (onStartMediaDownload != null) {
                                    { onReady -> onStartMediaDownload(media, onReady) }
                                } else null,
                                onCancelDownload = onCancelMediaDownload
                            )
                        }

                        is MessageMediaUi.Document -> {
                            DocumentMessageBubble(
                                media = media,
                                downloadState = documentDownloadState,
                                bubbleTextColor = bubbleText,
                                strings = strings,
                                onClick = {
                                    if (documentDownloadState?.isDownloading == true) {
                                        onCancelMediaDownload?.invoke()
                                    } else {
                                        onDocumentClick(media)
                                    }
                                },
                                isUploading = message.isSending || uploadProgress != null,
                                uploadProgress = uploadProgress
                            )
                            if (message.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                        }

                        is MessageMediaUi.Video -> {
                            val videoContext = LocalContext.current
                            var resolvedVideoUrl by remember(message.id, media.remoteId) { mutableStateOf<String?>(null) }
                            var resolvingVideo by remember(message.id, media.remoteId) { mutableStateOf(false) }
                            val localVideoPath = remember(media.localPath, documentDownloadState?.localPath) {
                                documentDownloadState?.localPath?.takeIf { it.isNotBlank() && File(it).exists() }
                                    ?: media.localPath?.takeIf { it.isNotBlank() && File(it).exists() }
                            }
                            val videoSource = localVideoPath
                                ?: media.remoteUrl?.takeIf { it.isNotBlank() }
                                ?: resolvedVideoUrl
                            val isDownloadingVideo = documentDownloadState?.isDownloading == true
                            val hideSpoiler = media.hasSpoiler && !mediaSpoilerRevealed
                            val isShortAutoPlay = media.durationSec in 1..5 && !hideSpoiler

                            // Auto-resolve short videos (<= 5s) so they auto-play muted inline like GIFs
                            LaunchedEffect(message.id, media.remoteId, isShortAutoPlay, videoSource) {
                                if (isShortAutoPlay && videoSource == null && !resolvingVideo) {
                                    resolvingVideo = true
                                    val fetched = runCatching { onResolveMediaUrl(media) }.getOrNull()
                                    resolvingVideo = false
                                    if (!fetched.isNullOrBlank()) {
                                        resolvedVideoUrl = fetched
                                    }
                                }
                            }

                            val thumbModel: Any? = remember(media.thumbnailPath) {
                                val thumb = media.thumbnailPath?.takeIf { it.isNotBlank() }
                                when {
                                    thumb == null -> null
                                    thumb.startsWith("http", ignoreCase = true) -> thumb
                                    File(thumb).exists() -> File(thumb)
                                    else -> null
                                }
                            }
                            val thumbRequest = remember(thumbModel) {
                                thumbModel?.let { tm ->
                                    val thumbMemKey = com.example.ui.components.fluxCanonicalImageCacheKey(tm, "vthumb720")
                                    val thumbDiskKey = com.example.ui.components.fluxCanonicalImageCacheKey(tm)
                                    ImageRequest.Builder(videoContext)
                                        .data(tm)
                                        .size(Size(960, 960))
                                        .memoryCacheKey(thumbMemKey)
                                        .diskCacheKey(thumbDiskKey)
                                        .placeholderMemoryCacheKey(coil.memory.MemoryCache.Key(thumbMemKey))
                                        .crossfade(false)
                                        .build()
                                }
                            }
                            val thumbPainter = if (thumbRequest != null) rememberAsyncImagePainter(model = thumbRequest) else null
                            val thumbIntrinsic = thumbPainter?.intrinsicSize
                            val videoAspect = remember(thumbIntrinsic, media.width, media.height) {
                                val candidate = when {
                                    media.width > 0 && media.height > 0 ->
                                        media.width.toFloat() / media.height.toFloat()
                                    thumbIntrinsic != null && thumbIntrinsic.isSpecified &&
                                        thumbIntrinsic.width.isFinite() && thumbIntrinsic.height.isFinite() &&
                                        thumbIntrinsic.width > 1f && thumbIntrinsic.height > 1f ->
                                        thumbIntrinsic.width / thumbIntrinsic.height
                                    else -> 16f / 9f
                                }
                                if (candidate.isFinite() && candidate > 0f) {
                                    candidate.coerceIn(0.55f, 1.95f)
                                } else {
                                    16f / 9f
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .boundedMediaAspectRatio(
                                        aspectRatio = videoAspect,
                                        minHeight = 120.dp,
                                        maxHeight = 340.dp
                                    )
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF1A1D24))
                                    .clickable {
                                        if (isSelectionMode) {
                                            onToggleSelect()
                                        } else if (hideSpoiler) {
                                            mediaSpoilerRevealed = true
                                        } else if (isDownloadingVideo) {
                                            onCancelMediaDownload?.invoke()
                                        } else if (localVideoPath != null) {
                                            onVideoClick(localVideoPath)
                                        } else if (onStartMediaDownload != null) {
                                            onStartMediaDownload(media) { localFile ->
                                                resolvedVideoUrl = localFile
                                                onVideoClick(localFile)
                                            }
                                        } else if (videoSource != null) {
                                            onVideoClick(videoSource)
                                        } else if (!resolvingVideo) {
                                            resolvingVideo = true
                                            scope.launch {
                                                val fetched = runCatching { onResolveMediaUrl(media) }.getOrNull()
                                                resolvingVideo = false
                                                if (!fetched.isNullOrBlank()) {
                                                    resolvedVideoUrl = fetched
                                                    onVideoClick(fetched)
                                                } else {
                                                    onDownloadFile(media.fileId)
                                                }
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isShortAutoPlay && videoSource != null) {
                                    InlineLoopingVideoBox(
                                        path = videoSource,
                                        muted = true,
                                        fillCrop = true,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color.Black.copy(alpha = 0.56f),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(8.dp)
                                    ) {
                                        Text(
                                            text = "🔇 ${MaxUiHelpers.formatDuration(media.durationSec)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                        )
                                    }
                                } else {
                                    if (thumbPainter != null && !hideSpoiler) {
                                        Image(
                                            painter = thumbPainter,
                                            contentDescription = strings.videoLabel,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    if (hideSpoiler) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color(0xEE22252E)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Icon(Icons.Rounded.HideImage, contentDescription = null, tint = Color.White)
                                                Text(strings.tapToRevealSpoiler, color = Color.White, style = MaterialTheme.typography.labelLarge)
                                            }
                                        }
                                    } else {
                                        FluxTelegramDownloadBadge(
                                            downloadState = documentDownloadState,
                                            isBusy = resolvingVideo,
                                            isReady = localVideoPath != null || (onStartMediaDownload == null && videoSource != null),
                                            isPlaying = false,
                                            badgeSize = 54.dp,
                                            showStatusPill = true
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color.Black.copy(alpha = 0.6f),
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(8.dp)
                                        ) {
                                            Text(
                                                text = "${strings.videoLabel} • ${MaxUiHelpers.formatDuration(media.durationSec)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (message.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                        }

                        is MessageMediaUi.Call -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = if (media.isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                                    contentDescription = null,
                                    tint = if (media.isMissed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (media.isMissed) "Пропущенный звонок"
                                    else "${if (media.isVideo) "Видеозвонок" else "Звонок"} • ${MaxUiHelpers.formatDuration(media.durationSec)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = bubbleText
                                )
                            }
                        }

                        is MessageMediaUi.Unsupported -> {
                            Text(
                                text = media.label.ifBlank { "Медиавложение" },
                                style = MaterialTheme.typography.bodySmall,
                                color = bubbleText.copy(alpha = 0.72f)
                            )
                        }

                        is MessageMediaUi.Poll -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "📊 ${media.question}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = bubbleText
                                )
                                media.options.forEach { opt ->
                                    val animatedPct by animateFloatAsState(
                                        targetValue = (opt.votePercentage / 100f).coerceIn(0f, 1f),
                                        animationSpec = tween(420),
                                        label = "poll_opt_${opt.id}"
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (opt.isChosen) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                        else MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = !media.isClosed) { onVotePoll(opt.id) }
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    if (opt.isChosen) {
                                                        Icon(
                                                            Icons.Rounded.CheckCircle,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                    Text(opt.text, style = MaterialTheme.typography.bodySmall, color = bubbleText)
                                                }
                                                Text(
                                                    text = "${opt.votePercentage}%",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            LinearProgressIndicator(
                                                progress = { animatedPct },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(4.dp)
                                                    .clip(CircleShape)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "${media.totalVoterCount} ${strings.votesLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = bubbleText.copy(alpha = 0.65f)
                                )
                            }
                        }

                        MessageMediaUi.None -> Unit
                    }

                    if (message.media !is MessageMediaUi.Document &&
                        message.media !is MessageMediaUi.None &&
                        (message.isSending || uploadProgress != null)
                    ) {
                        Spacer(modifier = Modifier.height(6.dp))
                        val pct = ((uploadProgress ?: 0f).coerceIn(0f, 1f) * 100f).toInt()
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (uploadProgress != null) "Отправка $pct%" else "Отправка…",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (message.isOutgoing) bubbleText.copy(alpha = 0.88f) else MaterialTheme.colorScheme.primary
                                )
                            }
                            if (uploadProgress != null) {
                                LinearProgressIndicator(
                                    progress = { uploadProgress.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape),
                                    color = if (message.isOutgoing) bubbleText else MaterialTheme.colorScheme.primary,
                                    trackColor = bubbleText.copy(alpha = 0.2f)
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape),
                                    color = if (message.isOutgoing) bubbleText else MaterialTheme.colorScheme.primary,
                                    trackColor = bubbleText.copy(alpha = 0.2f)
                                )
                            }
                        }
                    }

                    if (fluxGifUrl != null) {
                        FluxGifBubble(
                            gifUrl = fluxGifUrl,
                            onClick = { if (isSelectionMode) onToggleSelect() else onPhotoClick(fluxGifUrl) }
                        )
                    } else if (!jumboAnimojiEntities.isNullOrEmpty()) {
                        val glyphSize = when (jumboAnimojiEntities.size) {
                            1 -> 96.dp
                            2 -> 76.dp
                            3 -> 64.dp
                            else -> 56.dp
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 2.dp)
                        ) {
                            jumboAnimojiEntities.forEach { entity ->
                                val s = entity.offset.coerceIn(0, message.text.length)
                                val end = (entity.offset + entity.length).coerceIn(s, message.text.length)
                                val glyph = message.text.substring(s, end).ifBlank { "✨" }
                                com.example.ui.components.FluxAnimojiGlyph(
                                    emoji = glyph,
                                    size = glyphSize,
                                    mode = com.example.ui.components.FluxAnimojiMode.Loop,
                                    explicitLottieUrl = entity.url.takeIf { it.isNotBlank() },
                                    entityId = entity.entityId
                                )
                            }
                        }
                    } else if (!jumboEmojis.isNullOrEmpty()) {
                        val glyphSize = when (jumboEmojis.size) {
                            1 -> 92.dp
                            2 -> 74.dp
                            3 -> 62.dp
                            else -> 54.dp
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 2.dp)
                        ) {
                            jumboEmojis.forEach { em ->
                                com.example.ui.components.FluxAnimojiGlyph(
                                    emoji = em,
                                    size = glyphSize,
                                    mode = com.example.ui.components.FluxAnimojiMode.Loop
                                )
                            }
                        }
                    } else if (message.text.isNotBlank()) {
                        RichFormattedMessageText(
                            text = message.text,
                            entities = message.entities,
                            baseStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = textSizeSp.sp),
                            color = bubbleText,
                            linkColor = if (visual.isNewDesign && message.isOutgoing) bubbleText else MaterialTheme.colorScheme.primary,
                            strings = strings,
                            onOpenInAppLink = onOpenInAppLink,
                            onNonLinkTap = { if (isSelectionMode) onToggleSelect() else showMenu = true },
                            onDoubleTap = { if (isSelectionMode) onToggleSelect() else triggerQuickReaction() },
                            onLongPress = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (isSelectionMode) onToggleSelect() else onStartSelection()
                            }
                        )
                    }

                    if (!message.translatedText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                                Text(
                                    text = strings.translatedLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                com.example.ui.components.AppleEmojiText(
                                    text = message.translatedText,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = textSizeSp.sp),
                                    color = bubbleText
                                )
                            }
                        }
                    }

                    if (message.commentCount > 0 || showChannelCommentsButton) {
                        Spacer(modifier = Modifier.height(6.dp))
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = bubbleText.copy(alpha = 0.14f)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
                                .clickable(onClick = onOpenComments)
                                .padding(top = 8.dp, bottom = 2.dp)
                                .testTag("channel_post_comments_button_${message.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Comment,
                                contentDescription = strings.commentsLabel,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (message.commentCount > 0) {
                                    "${strings.commentsLabel} · ${message.commentCount}"
                                } else {
                                    "Написать комментарий"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (message.reactions.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            message.reactions.forEach { reaction ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (reaction.isChosen) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                    else MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                    modifier = Modifier.combinedClickable(
                                        onClick = { onToggleReaction(reaction.emoji, reaction.isChosen) },
                                        onLongClick = { onShowReactions(reaction.emoji) }
                                    )
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    ) {
                                        com.example.ui.components.FluxAnimojiGlyph(
                                            emoji = reaction.emoji,
                                            size = 16.dp,
                                            mode = if (reaction.isChosen) com.example.ui.components.FluxAnimojiMode.PlayOnce else com.example.ui.components.FluxAnimojiMode.Still
                                        )
                                        Text(
                                            text = reaction.count.toString(),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .clickable { onShowReactions(null) }
                                    .testTag("message_reactions_who_${message.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Visibility,
                                        contentDescription = "Кто поставил реакции",
                                        tint = bubbleText.copy(alpha = 0.72f),
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "Кто",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = bubbleText.copy(alpha = 0.78f)
                                    )
                                }
                            }
                        }
                    }

                    if (isFramelessMedia || isJumboFrameless) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.50f),
                            modifier = Modifier
                                .align(Alignment.End)
                                .padding(top = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (visual.isNewDesign && message.isDeletedByPeer) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Удалено",
                                        tint = Color.White.copy(alpha = 0.86f),
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                if (isChannelChat && message.views > 0) {
                                    Icon(
                                        imageVector = Icons.Rounded.Visibility,
                                        contentDescription = "Просмотры",
                                        tint = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = formatChannelViewsCount(message.views),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.88f)
                                    )
                                }
                                Text(
                                    text = MaxUiHelpers.formatMessageTime(message.timestamp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.92f)
                                )
                                if (message.isOutgoing) {
                                    when {
                                        message.sendingStateFailed -> Icon(
                                            imageVector = Icons.Rounded.ErrorOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        message.isSending && visual.isNewDesign -> com.example.ui.components.FluxSendingClock(
                                            tint = Color.White,
                                            size = 13.dp
                                        )
                                        visual.isNewDesign -> com.example.ui.components.FluxStatusTicks(
                                            isRead = message.isRead,
                                            tint = Color.White,
                                            size = 13.dp
                                        )
                                        else -> Icon(
                                            imageVector = when {
                                                message.isSending -> Icons.Rounded.Schedule
                                                message.isRead -> Icons.Rounded.DoneAll
                                                else -> Icons.Rounded.Done
                                            },
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.height(2.dp))

                        Row(
                            modifier = Modifier.align(Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (visual.isNewDesign && message.isDeletedByPeer) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Удалено",
                                    tint = bubbleText.copy(alpha = 0.65f),
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            if (isChannelChat && message.views > 0) {
                                Icon(
                                    imageVector = Icons.Rounded.Visibility,
                                    contentDescription = "Просмотры",
                                    tint = bubbleText.copy(alpha = 0.65f),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = formatChannelViewsCount(message.views),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = bubbleText.copy(alpha = 0.68f)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                            }
                            if (message.isEdited) {
                                Text(
                                    text = strings.editedLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = bubbleText.copy(alpha = 0.65f)
                                )
                            }
                            Text(
                                text = MaxUiHelpers.formatMessageTime(message.timestamp),
                                style = MaterialTheme.typography.labelSmall,
                                color = bubbleText.copy(alpha = 0.75f)
                            )
                            if (message.isOutgoing) {
                                val tickTint = if (visual.isNewDesign) {
                                    bubbleText.copy(alpha = 0.90f)
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                                when {
                                    message.sendingStateFailed -> Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    message.isSending && visual.isNewDesign -> com.example.ui.components.FluxSendingClock(
                                        tint = tickTint,
                                        size = 13.dp
                                    )
                                    visual.isNewDesign -> com.example.ui.components.FluxStatusTicks(
                                        isRead = message.isRead,
                                        tint = tickTint,
                                        size = 14.dp
                                    )
                                    else -> Icon(
                                        imageVector = when {
                                            message.isSending -> Icons.Rounded.Schedule
                                            message.isRead -> FluxIcons.DoubleCheck
                                            else -> FluxIcons.SingleCheck
                                        },
                                        contentDescription = null,
                                        tint = tickTint,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
                if (message.inlineButtons.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    InlineKeyboardMarkupView(
                        rows = message.inlineButtons,
                        onCallbackClick = onCallbackClick,
                        onUrlClick = onOpenInAppLink,
                        onWebAppClick = onWebAppClick,
                        onCallbackButtonClick = onCallbackButtonClick,
                        modifier = Modifier.widthIn(min = 180.dp, max = 314.dp)
                    )
                }
                }

            androidx.compose.animation.AnimatedVisibility(
                visible = showDoubleTapHeart,
                enter = scaleIn(spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium)) + fadeIn(tween(120)),
                exit = scaleOut(tween(240)) + fadeOut(tween(240)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(text = "❤️", fontSize = 30.sp)
            }

            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                shape = RoundedCornerShape(20.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                modifier = Modifier
                    .widthIn(min = 212.dp, max = 260.dp)
                    .heightIn(max = 640.dp)
            ) {
                var reactionsExpanded by remember(showMenu) { mutableStateOf(false) }
                val reactionCtx = LocalContext.current
                @Composable
                fun CompactMenuAction(
                    icon: ImageVector,
                    label: String,
                    tint: Color = MaterialTheme.colorScheme.onSurface,
                    iconTint: Color = tint,
                    bold: Boolean = false,
                    enabled: Boolean = true,
                    onClick: () -> Unit
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = enabled, onClick = onClick)
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                // Compact floating Apple-emoji reaction strip constrained to menu width
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.78f),
                    border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.26f)),
                    modifier = Modifier
                        .width(244.dp)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val srvIndex = com.example.ui.components.LocalFluxAnimojiIndex.current
                                val quickReactionList = remember(srvIndex) {
                                    srvIndex.quick.map { it.emoji }.ifEmpty {
                                        listOf("👍", "❤️", "🔥", "🤣", "😭", "😍")
                                    }
                                }
                                quickReactionList.forEach { emoji ->
                                    val chosen = message.reactions.any { it.emoji == emoji && it.isChosen }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (chosen) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                                                else Color.Transparent
                                            )
                                            .clickable {
                                                com.example.ui.components.FluxRecentEmojiStore.record(reactionCtx, emoji)
                                                showMenu = false
                                                onToggleReaction(emoji, chosen)
                                            }
                                    ) {
                                        com.example.ui.components.FluxAnimojiGlyph(
                                            emoji = emoji,
                                            size = 24.dp,
                                            mode = com.example.ui.components.FluxAnimojiMode.Loop
                                        )
                                    }
                                }
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f))
                                    .clickable { reactionsExpanded = !reactionsExpanded }
                                    .testTag("expand_reactions_button")
                            ) {
                                Icon(
                                    imageVector = FluxIcons.ChevronDown,
                                    contentDescription = "Все реакции",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .graphicsLayer { rotationZ = if (reactionsExpanded) 180f else 0f }
                                )
                            }
                        }
                        if (reactionsExpanded) {
                            val srvIndexAll = com.example.ui.components.LocalFluxAnimojiIndex.current
                            val reactionEmojis = remember(srvIndexAll) {
                                val fromSrv = srvIndexAll.all.map { it.emoji }.distinct()
                                if (fromSrv.isNotEmpty()) fromSrv
                                else com.example.ui.components.searchAnimatedEmojis("").take(48).map { it.emoji }
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 176.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                reactionEmojis.chunked(6).forEach { rowEmojis ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        rowEmojis.forEach { emoji ->
                                            val chosen = message.reactions.any { it.emoji == emoji && it.isChosen }
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (chosen) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                                                        else Color.Transparent
                                                    )
                                                    .clickable {
                                                        com.example.ui.components.FluxRecentEmojiStore.record(reactionCtx, emoji)
                                                        showMenu = false
                                                        onToggleReaction(emoji, chosen)
                                                    }
                                            ) {
                                                com.example.ui.components.FluxAnimojiGlyph(
                                                    emoji = emoji,
                                                    size = 24.dp,
                                                    mode = com.example.ui.components.FluxAnimojiMode.Loop
                                                )
                                            }
                                        }
                                        repeat(6 - rowEmojis.size) {
                                            Spacer(modifier = Modifier.size(32.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 2.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)
                )
                if (message.isOutgoing && message.sendingStateFailed) {
                    CompactMenuAction(
                        icon = Icons.Rounded.Refresh,
                        label = "Повторить отправку",
                        iconTint = MaterialTheme.colorScheme.primary,
                        onClick = { showMenu = false; onRetryFailed() }
                    )
                    CompactMenuAction(
                        icon = FluxIcons.Close,
                        label = "Отменить отправку",
                        tint = MaterialTheme.colorScheme.error,
                        onClick = { showMenu = false; onCancelFailed() }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 2.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)
                    )
                }
                CompactMenuAction(
                    icon = FluxIcons.Reply,
                    label = strings.reply,
                    onClick = { showMenu = false; onReply() }
                )
                CompactMenuAction(
                    icon = Icons.Rounded.CheckCircleOutline,
                    label = "Выделить",
                    onClick = { showMenu = false; onStartSelection() }
                )
                if (message.media is MessageMediaUi.Poll && message.media.options.any { it.isChosen }) {
                    CompactMenuAction(
                        icon = Icons.Rounded.Undo,
                        label = "Отменить голос",
                        onClick = { showMenu = false; onCancelPollVote() }
                    )
                }
                CompactMenuAction(
                    icon = Icons.Rounded.Visibility,
                    label = "Кто прочитал",
                    onClick = { showMenu = false; onShowReadStatus() }
                )
                if (message.isEdited || message.editHistory.isNotEmpty()) {
                    CompactMenuAction(
                        icon = Icons.Rounded.History,
                        label = "История изменений",
                        onClick = { showMenu = false; onShowEditHistory() }
                    )
                }
                if (message.text.isNotBlank() && !isCopyProtected) {
                    CompactMenuAction(
                        icon = FluxIcons.Copy,
                        label = strings.copy,
                        onClick = { showMenu = false; onCopy() }
                    )
                }
                if (message.isOutgoing && message.text.isNotBlank()) {
                    CompactMenuAction(
                        icon = FluxIcons.Edit,
                        label = strings.edit,
                        onClick = { showMenu = false; onEdit() }
                    )
                }
                if (onSaveToDownloads != null && !isCopyProtected) {
                    CompactMenuAction(
                        icon = FluxIcons.SaveGallery,
                        label = when (message.media) {
                            is MessageMediaUi.Photo,
                            is MessageMediaUi.Video,
                            is MessageMediaUi.VideoNote -> "Сохранить в Галерею"
                            else -> "Сохранить в Загрузки"
                        },
                        onClick = { showMenu = false; onSaveToDownloads() }
                    )
                }
                if (onSaveFileAs != null && !isCopyProtected) {
                    CompactMenuAction(
                        icon = FluxIcons.FileDoc,
                        label = "Сохранить как…",
                        onClick = { showMenu = false; onSaveFileAs() }
                    )
                }
                if (!isCopyProtected) {
                    CompactMenuAction(
                        icon = FluxIcons.Forward,
                        label = strings.forward,
                        onClick = { showMenu = false; onForward() }
                    )
                } else {
                    CompactMenuAction(
                        icon = FluxIcons.Lock,
                        label = "Копирование запрещено",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        enabled = false,
                        onClick = {}
                    )
                }
                CompactMenuAction(
                    icon = FluxIcons.Pin,
                    label = if (message.isPinned) strings.unpin else strings.pin,
                    onClick = { showMenu = false; onPin() }
                )
                if (message.isOutgoing || isCurrentUserOwner) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 2.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)
                    )
                }
                if (message.isOutgoing) {
                    CompactMenuAction(
                        icon = FluxIcons.Delete,
                        label = strings.deleteForAll,
                        tint = MaterialTheme.colorScheme.error,
                        onClick = { showMenu = false; onDelete(true) }
                    )
                }
                if (isCurrentUserOwner) {
                    CompactMenuAction(
                        icon = FluxIcons.Delete,
                        label = "Удалить для Флакса",
                        tint = MaterialTheme.colorScheme.error,
                        bold = true,
                        onClick = { showMenu = false; onDeleteForFlux() }
                    )
                }
            }
        }
        }
    }
}

private fun messageMediaPreviewLabel(message: MessageItemUi, strings: FluxStrings): String {
    return when (val m = message.media) {
        is MessageMediaUi.Photo -> strings.photoLabel
        is MessageMediaUi.Video -> strings.videoLabel
        is MessageMediaUi.VideoNote -> "Кружок"
        is MessageMediaUi.VoiceNote -> strings.voiceLabel
        is MessageMediaUi.Audio -> m.title.ifBlank { "Аудиосообщение" }
        is MessageMediaUi.Document -> m.fileName.ifBlank { "Файл" }
        is MessageMediaUi.Sticker -> if (m.emoji.isNotBlank()) "${m.emoji} Стикер" else "Стикер"
        is MessageMediaUi.Animation -> "GIF"
        is MessageMediaUi.Location -> if (m.isLive) "Живая геопозиция" else "Геолокация"
        is MessageMediaUi.Contact -> m.firstName.ifBlank { "Контакт" }
        is MessageMediaUi.Call -> if (m.isVideo) "Видеозвонок" else "Звонок"
        is MessageMediaUi.Poll -> m.question.ifBlank { "Опрос" }
        is MessageMediaUi.Unsupported -> "Медиа"
        MessageMediaUi.None -> "Сообщение"
    }
}

private fun chatDayKey(epochSec: Int): Int {
    val cal = java.util.Calendar.getInstance().apply {
        timeInMillis = epochSec.toLong() * 1000L
    }
    return cal.get(java.util.Calendar.YEAR) * 1000 + cal.get(java.util.Calendar.DAY_OF_YEAR)
}

private fun formatChatDateDivider(epochSec: Int): String {
    val msgCal = java.util.Calendar.getInstance().apply {
        timeInMillis = epochSec.toLong() * 1000L
    }
    val nowCal = java.util.Calendar.getInstance()
    val msgYear = msgCal.get(java.util.Calendar.YEAR)
    val msgDay = msgCal.get(java.util.Calendar.DAY_OF_YEAR)
    val nowYear = nowCal.get(java.util.Calendar.YEAR)
    val nowDay = nowCal.get(java.util.Calendar.DAY_OF_YEAR)
    if (msgYear == nowYear && msgDay == nowDay) return "Сегодня"
    val yestCal = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_YEAR, -1) }
    if (msgYear == yestCal.get(java.util.Calendar.YEAR) && msgDay == yestCal.get(java.util.Calendar.DAY_OF_YEAR)) {
        return "Вчера"
    }
    val monthsRu = arrayOf(
        "января", "февраля", "марта", "апреля", "мая", "июня",
        "июля", "августа", "сентября", "октября", "ноября", "декабря"
    )
    val dayOfMonth = msgCal.get(java.util.Calendar.DAY_OF_MONTH)
    val monthName = monthsRu[msgCal.get(java.util.Calendar.MONTH).coerceIn(0, 11)]
    return if (msgYear == nowYear) "$dayOfMonth $monthName" else "$dayOfMonth $monthName $msgYear"
}

@Composable
private fun ChatDateSeparatorPill(timestampSec: Int) {
    val label = remember(timestampSec) { formatChatDateDivider(timestampSec) }
    val visual = LocalFluxVisualConfig.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = when {
                visual.isNewDesign -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f)
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)
            },
            shadowElevation = 0.dp
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

private fun formatChannelViewsCount(count: Int): String = when {
    count >= 1_000_000 -> {
        val v = count / 1_000_000.0
        val rounded = (v * 10.0).toInt() / 10.0
        if (rounded % 1.0 == 0.0) "${rounded.toInt()}M" else "${rounded}M"
    }
    count >= 1_000 -> {
        val v = count / 1_000.0
        val rounded = (v * 10.0).toInt() / 10.0
        if (rounded % 1.0 == 0.0) "${rounded.toInt()}K" else "${rounded}K"
    }
    else -> count.toString()
}

private fun extractJumboEmojisOrNull(raw: String): List<String>? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed.length > 36) return null
    val result = mutableListOf<String>()
    var i = 0
    while (i < trimmed.length) {
        val cp = trimmed.codePointAt(i)
        if (Character.isWhitespace(cp)) {
            i += Character.charCount(cp)
            continue
        }
        val isEmojiStart = (cp in 0x1F300..0x1FAFF) ||
            (cp in 0x2600..0x27BF) ||
            (cp in 0x2300..0x23FF) ||
            cp == 0x2764 || cp == 0x2665 || cp == 0x2B50
        if (!isEmojiStart) return null
        val start = i
        i += Character.charCount(cp)
        while (i < trimmed.length) {
            val next = trimmed.codePointAt(i)
            when {
                next == 0xFE0F || next == 0xFE0E || next in 0x1F3FB..0x1F3FF -> {
                    i += Character.charCount(next)
                }
                next == 0x200D -> {
                    i += Character.charCount(next)
                    if (i < trimmed.length) {
                        val joined = trimmed.codePointAt(i)
                        i += Character.charCount(joined)
                    }
                }
                else -> break
            }
        }
        result.add(trimmed.substring(start, i))
        if (result.size > 3) return null
    }
    return result.takeIf { it.isNotEmpty() }
}

private fun isLegacySystemControlMessage(msg: MessageItemUi): Boolean {
    if (msg.media !is MessageMediaUi.None || msg.attachments.isNotEmpty() || msg.inlineButtons.isNotEmpty()) return false
    val t = msg.text.trim()
    if (t.isEmpty() || t.length > 140) return false
    return t == "Закрепил(а) сообщение" ||
        t == "Открепил(а) сообщение" ||
        t == "Покинул(а) чат" ||
        t == "Присоединился(лась) по ссылке" ||
        t == "Обновил(а) фото чата" ||
        t == "Системное сообщение" ||
        t == "Событие чата" ||
        t.startsWith("Создал(а) чат") ||
        t.startsWith("Добавил(а) участника") ||
        t.startsWith("Удалил(а) участника") ||
        t.startsWith("Изменил(а) название")
}

@Composable
private fun ChatSystemMessagePill(
    text: String,
    onClick: () -> Unit = {}
) {
    val visual = LocalFluxVisualConfig.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = when {
                visual.isNewDesign -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f)
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)
            },
            shadowElevation = 0.dp,
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .testTag("chat_system_message_pill")
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun AlbumMediaTile(
    media: MessageMediaUi,
    photoContext: android.content.Context,
    strings: FluxStrings,
    isSelectionMode: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onPhotoClick: (String) -> Unit,
    onVideoClick: (String) -> Unit,
    onDownloadFile: (Int) -> Unit,
    onResolveMediaUrl: suspend (MessageMediaUi) -> String?,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    when (media) {
        is MessageMediaUi.Photo -> {
            val model: Any? = remember(media.localPath, media.remoteUrl) {
                when {
                    !media.localPath.isNullOrBlank() && File(media.localPath).exists() -> File(media.localPath)
                    !media.remoteUrl.isNullOrBlank() -> media.remoteUrl
                    else -> null
                }
            }
            if (model != null) {
                val tileMemKey = remember(model) {
                    com.example.ui.components.fluxCanonicalImageCacheKey(model, "chat720")
                }
                val tileDiskKey = remember(model) {
                    com.example.ui.components.fluxCanonicalImageCacheKey(model)
                }
                val request = remember(model, tileMemKey) {
                    ImageRequest.Builder(photoContext)
                        .data(model)
                        .size(Size(540, 540))
                        .memoryCacheKey(tileMemKey)
                        .diskCacheKey(tileDiskKey)
                        .placeholderMemoryCacheKey(coil.memory.MemoryCache.Key(tileMemKey))
                        .crossfade(false)
                        .build()
                }
                Box(
                    modifier = modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable {
                            if (isSelectionMode) {
                                onToggleSelect()
                            } else {
                                val target = (model as? File)?.absolutePath ?: media.remoteUrl
                                if (!target.isNullOrBlank()) onPhotoClick(target)
                            }
                        }
                ) {
                    Image(
                        painter = rememberAsyncImagePainter(model = request),
                        contentDescription = strings.photoLabel,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                Box(
                    modifier = modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable {
                            if (isSelectionMode) onToggleSelect() else onDownloadFile(media.fileId)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = strings.photoLabel)
                }
            }
        }
        is MessageMediaUi.Video -> {
            val thumbModel: Any? = remember(media.localPath) {
                media.localPath?.takeIf { File(it).exists() }?.let { File(it) }
            }
            Box(
                modifier = modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF141822))
                    .clickable {
                        if (isSelectionMode) {
                            onToggleSelect()
                        } else {
                            val existing = media.localPath?.takeIf { File(it).exists() }
                                ?: media.remoteUrl?.takeIf { it.isNotBlank() }
                            if (!existing.isNullOrBlank()) {
                                onVideoClick(existing)
                            } else {
                                scope.launch {
                                    val resolved = onResolveMediaUrl(media)
                                    if (!resolved.isNullOrBlank()) onVideoClick(resolved)
                                    else onDownloadFile(media.fileId)
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (thumbModel != null) {
                    Image(
                        painter = rememberAsyncImagePainter(model = thumbModel),
                        contentDescription = strings.videoLabel,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.58f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = strings.videoLabel,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                if (media.durationSec > 0) {
                    val mm = media.durationSec / 60
                    val ss = media.durationSec % 60
                    Text(
                        text = "$mm:${ss.toString().padStart(2, '0')}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                            .background(Color.Black.copy(alpha = 0.62f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
        }
        else -> Unit
    }
}

private fun formatPinnedMessagesTitle(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    val suffix = when {
        mod100 in 11..14 -> "закреплённых сообщений"
        mod10 == 1 -> "закреплённое сообщение"
        mod10 in 2..4 -> "закреплённых сообщения"
        else -> "закреплённых сообщений"
    }
    return "$count $suffix"
}

@Composable
private fun FluxPinnedMessagesOverlay(
    pinnedMessages: List<MessageItemUi>,
    strings: FluxStrings,
    onBack: () -> Unit,
    onJumpToMessage: (Long) -> Unit,
    onUnpinSingle: (Long) -> Unit,
    onUnpinAll: () -> Unit
) {
    val fluxColors = LocalFluxColors.current
    var showUnpinAllConfirm by remember { mutableStateOf(false) }
    val dateFormat = remember { java.text.SimpleDateFormat("d MMMM", java.util.Locale("ru")) }
    val timeFormat = remember { java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()) }
    val orderedPins = remember(pinnedMessages) {
        pinnedMessages.sortedBy { it.timestampMs.takeIf { ms -> ms > 0L } ?: (it.timestamp.toLong() * 1000L) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(6f)
            .background(MaterialTheme.colorScheme.background)
            .testTag("pinned_messages_overlay")
    ) {
        FluxWallpaperBackground()

        Column(modifier = Modifier.fillMaxSize()) {
            // Top frosted header bar matching Telegram's "N закреплённых сообщений"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)),
                    shadowElevation = 4.dp
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pinned_overlay_back_btn")
                    ) {
                        Icon(
                            imageVector = FluxIcons.Back,
                            contentDescription = "Назад",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = formatPinnedMessagesTitle(orderedPins.size),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                orderedPins.forEachIndexed { idx, msg ->
                    val msgMs = msg.timestampMs.takeIf { it > 0L } ?: (msg.timestamp.toLong() * 1000L)
                    val currentDateLabel = if (msgMs > 0L) dateFormat.format(java.util.Date(msgMs)) else ""
                    val prevMs = if (idx > 0) {
                        orderedPins[idx - 1].timestampMs.takeIf { it > 0L }
                            ?: (orderedPins[idx - 1].timestamp.toLong() * 1000L)
                    } else 0L
                    val prevDateLabel = if (prevMs > 0L) dateFormat.format(java.util.Date(prevMs)) else ""
                    if (currentDateLabel.isNotBlank() && currentDateLabel != prevDateLabel) {
                        item(key = "pin_date_${msg.id}_$currentDateLabel") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f)
                                ) {
                                    Text(
                                        text = currentDateLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    item(key = "pin_msg_${msg.id}") {
                        val thumb = remember(msg.id, msg.media, msg.attachments) {
                            val mediaList = if (msg.attachments.isNotEmpty()) msg.attachments else listOf(msg.media)
                            mediaList.firstNotNullOfOrNull { att ->
                                when (att) {
                                    is MessageMediaUi.Photo -> att.localPath?.takeIf { File(it).exists() } ?: att.remoteUrl
                                    is MessageMediaUi.Video -> att.thumbnailPath ?: att.localPath ?: att.remoteUrl
                                    is MessageMediaUi.Sticker -> att.remoteUrl ?: att.localPath
                                    else -> null
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (msg.isOutgoing) Arrangement.End else Arrangement.Start
                        ) {
                            Surface(
                                shape = RoundedCornerShape(
                                    topStart = 18.dp,
                                    topEnd = 18.dp,
                                    bottomStart = if (msg.isOutgoing) 18.dp else 6.dp,
                                    bottomEnd = if (msg.isOutgoing) 6.dp else 18.dp
                                ),
                                color = if (msg.isOutgoing) fluxColors.outgoingBubble else fluxColors.incomingBubble,
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .widthIn(min = 140.dp, max = 316.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onJumpToMessage(msg.id) }
                                    .testTag("pinned_overlay_item_${msg.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        if (!msg.isOutgoing && msg.senderName.isNotBlank()) {
                                            com.example.ui.components.AppleEmojiText(
                                                text = msg.senderName,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        } else {
                                            Text(
                                                text = "#${idx + 1}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(
                                            onClick = { onUnpinSingle(msg.id) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("pinned_overlay_unpin_${msg.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = strings.unpin,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    if (!thumb.isNullOrBlank()) {
                                        AsyncImage(
                                            model = thumb,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 110.dp, max = 210.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                        )
                                    }

                                    val bodyText = msg.text.ifBlank { messageMediaPreviewLabel(msg, strings) }
                                    com.example.ui.components.AppleEmojiText(
                                        text = bodyText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (msgMs > 0L) timeFormat.format(java.util.Date(msgMs)) else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                                        )
                                        if (msg.isOutgoing) {
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Icon(
                                                imageVector = if (msg.isRead) Icons.Rounded.DoneAll else Icons.Rounded.Done,
                                                contentDescription = null,
                                                tint = if (msg.isRead) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom floating "Открепить все сообщения" button matching Telegram
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .clickable { showUnpinAllConfirm = true }
                        .testTag("unpin_all_messages_button")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Открепить все сообщения",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }

    if (showUnpinAllConfirm) {
        AlertDialog(
            onDismissRequest = { showUnpinAllConfirm = false },
            title = { Text("Открепить все сообщения?") },
            text = { Text("Все закреплённые сообщения (${orderedPins.size}) будут откреплены в этом чате.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUnpinAllConfirm = false
                        onUnpinAll()
                    }
                ) {
                    Text("Открепить все", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnpinAllConfirm = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

