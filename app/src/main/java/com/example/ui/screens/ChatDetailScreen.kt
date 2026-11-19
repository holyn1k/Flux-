package com.example.ui.screens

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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.rememberAsyncImagePainter
import com.example.data.ChatItemUi
import com.example.data.ChatKind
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
import com.example.ui.PlayingAudioUi
import com.example.ui.components.AudioTrackBubble
import com.example.ui.components.ContactBubble
import com.example.ui.components.FluxAvatar
import com.example.ui.components.FluxPastelBanner
import com.example.ui.components.FluxVerifiedBadge
import com.example.ui.components.FluxWallpaperBackground
import com.example.ui.components.GifPickerBottomSheet
import com.example.ui.components.GlobalAudioMiniPlayerBar
import com.example.ui.components.InlineKeyboardMarkupView
import com.example.ui.components.InlineLoopingVideoBox
import com.example.ui.components.LocationBubble
import com.example.ui.components.MiniAppWebViewDialog
import com.example.ui.components.RichFormattedMessageText
import com.example.ui.components.StickerBubbleView
import com.example.ui.components.TypingDotsIndicator
import com.example.ui.components.VideoNoteBubble
import com.example.ui.theme.LocalFluxColors
import com.example.ui.theme.LocalFluxVisualConfig
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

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
    onMarkVisible: (Long, List<Long>) -> Unit,
    onTyping: (Long) -> Unit,
    onSendText: (Long, String, Long?) -> Unit,
    onSendFormatted: (Long, String, List<TextEntityUi>, Long?, Boolean, Int?, Boolean, Int?, Long?) -> Unit = { cid, txt, _, rep, _, _, _, _, _ -> onSendText(cid, txt, rep) },
    onSendPhotoUri: (Long, android.net.Uri) -> Unit,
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
    onTranslateMessage: (Long, Long) -> Unit = { _, _ -> },
    onOpenUserChat: suspend (Long) -> Unit = {},
    onPlayAudioTrack: (String, String, String) -> Unit = { _, _, _ -> },
    onTogglePlayPauseAudio: () -> Unit = {},
    onStopAudioPlayer: () -> Unit = {},
    onSendDocumentUri: (Long, android.net.Uri) -> Unit,
    onSendVoiceFile: (Long, String, Int) -> Unit,
    onSendSticker: (Long, String, Int, Int, String) -> Unit,
    onSendPoll: (Long, String, List<String>, Boolean, Boolean) -> Unit,
    onVotePoll: (Long, Long, IntArray) -> Unit,
    onFetchStickerSets: suspend () -> List<StickerSetUi>,
    onFetchContacts: suspend () -> List<UserProfileUi>,
    onEditMessage: (Long, Long, String) -> Unit,
    onDeleteMessage: (Long, Long, Boolean) -> Unit,
    onForwardMessage: (Long, Long, Long) -> Unit,
    onPinMessage: (Long, Long) -> Unit,
    onToggleReaction: (Long, Long, String, Boolean) -> Unit,
    onRequestFileDownload: (Int) -> Unit,
    onToggleMute: (Long, Boolean) -> Unit,
    onOpenProfile: (Long) -> Unit,
    onOpenSharedMedia: (Long) -> Unit = {},
    onClearChatHistory: (Long, Boolean) -> Unit = { _, _ -> },
    onStartCall: (Long, Boolean) -> Unit,
    onSearchMessages: suspend (Long, String) -> List<MessageItemUi>,
    onOpenInAppLink: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val fluxColors = LocalFluxColors.current
    val visual = LocalFluxVisualConfig.current
    val animMs = visual.animationDurationMillis.coerceAtLeast(1)

    DisposableEffect(chatId) {
        onWatchChat(chatId)
        onDispose { onCloseChatWatch(chatId) }
    }

    var inputField by remember { mutableStateOf(TextFieldValue("")) }
    val pendingEntities = remember { mutableStateListOf<TextEntityUi>() }
    var replyingTo by remember { mutableStateOf<MessageItemUi?>(null) }
    var editingMessage by remember { mutableStateOf<MessageItemUi?>(null) }
    var forwardSourceMessage by remember { mutableStateOf<MessageItemUi?>(null) }
    var activeMediaEditor by remember { mutableStateOf<InAppMediaInput?>(null) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showTopMenu by remember { mutableStateOf(false) }
    var showQuickRepliesMenu by remember { mutableStateOf(false) }
    var showEmojiSheet by remember { mutableStateOf(false) }
    var showStickersSheet by remember { mutableStateOf(false) }
    var showGifSheet by remember { mutableStateOf(false) }
    var showPollDialog by remember { mutableStateOf(false) }
    var showVideoNoteRecorder by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var showContactPicker by remember { mutableStateOf(false) }
    var showAutoDeleteDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var isVideoNoteMode by remember { mutableStateOf(false) }
    var isRecordingLocked by remember { mutableStateOf(false) }
    var videoStopSignal by remember { mutableIntStateOf(0) }
    var videoCancelSignal by remember { mutableIntStateOf(0) }
    var activeCommentsPost by remember { mutableStateOf<MessageItemUi?>(null) }
    var miniAppState by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showInChatSearch by remember { mutableStateOf(false) }
    var inChatQuery by remember { mutableStateOf("") }
    var inChatSearchResults by remember { mutableStateOf<List<MessageItemUi>>(emptyList()) }
    var pendingCallRequest by remember { mutableStateOf<Pair<Long, Boolean>?>(null) }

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
    var recordSeconds by remember { mutableIntStateOf(0) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordedFilePath by remember { mutableStateOf<String?>(null) }

    // Voice playback state
    var playingMessageId by remember { mutableStateOf<Long?>(null) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            try { recorder?.release() } catch (_: Exception) {}
            try { mediaPlayer?.release() } catch (_: Exception) {}
        }
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordSeconds = 0
            while (isRecording) {
                delay(1000)
                recordSeconds++
            }
        }
    }

    val startVoiceRecording = {
        try {
            val outFile = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(64000)
                setAudioSamplingRate(44100)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            recordedFilePath = outFile.absolutePath
            isRecording = true
        } catch (_: Exception) {
            isRecording = false
        }
    }

    val stopVoiceRecording: (Boolean) -> Unit = { send ->
        try {
            recorder?.stop()
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        val path = recordedFilePath
        val dur = recordSeconds
        isRecording = false
        if (send && path != null && File(path).exists()) {
            onSendVoiceFile(chatId, path, dur)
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

    @SuppressLint("MissingPermission")
    fun fetchAndSendCurrentLocation() {
        val fused = LocationServices.getFusedLocationProviderClient(context)
        fused.lastLocation.addOnSuccessListener { loc ->
            if (loc != null) {
                onSendLocation(chatId, loc.latitude, loc.longitude, loc.accuracy.toDouble(), selectedTopicId)
            } else {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                val fallback = lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                    ?: lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                if (fallback != null) {
                    onSendLocation(chatId, fallback.latitude, fallback.longitude, fallback.accuracy.toDouble(), selectedTopicId)
                }
            }
        }
    }

    val locationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val ok = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (ok) fetchAndSendCurrentLocation()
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

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val mime = context.contentResolver.getType(uri).orEmpty()
                val isVideo = mime.startsWith("video/")
                val file = withContext(Dispatchers.IO) {
                    MaxUiHelpers.copyUriToTempFile(context, uri, if (isVideo) "vid" else "img")
                }
                if (file != null) {
                    activeMediaEditor = if (isVideo) {
                        InAppMediaInput.VideoSingle(file.absolutePath, startInEditor = true)
                    } else {
                        InAppMediaInput.PhotoGallery(listOf(file.absolutePath), 0, startInEditor = true)
                    }
                }
            }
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

    val effectiveMessages = if (selectedTopicId != null) topicMessages else messages
    val listState = rememberLazyListState()
    val reversedMessages = remember(effectiveMessages) { effectiveMessages.asReversed() }
    val allChatPhotoPaths = remember(effectiveMessages) {
        effectiveMessages.mapNotNull { m ->
            (m.media as? MessageMediaUi.Photo)?.localPath?.takeIf { File(it).exists() }
        }
    }
    val pinnedMessage = remember(effectiveMessages) { effectiveMessages.lastOrNull { it.isPinned } }
    val showScrollToBottom by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 1 }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            onMarkVisible(chatId, messages.takeLast(10).map { it.id })
        }
    }

    var topOverlayHeightPx by remember { mutableIntStateOf(0) }
    val topOverlayHeightDp = with(LocalDensity.current) { topOverlayHeightPx.toDp() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                HorizontalDivider(
                    thickness = 0.75.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)
                )

                // Reply or Edit preview strip
                val activeBanner = editingMessage ?: replyingTo
                if (activeBanner != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (editingMessage != null) strings.edit else "${strings.reply}: ${activeBanner.senderName}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = activeBanner.text.ifBlank { strings.photoLabel },
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = {
                            val wasEditing = editingMessage != null
                            replyingTo = null
                            editingMessage = null
                            if (wasEditing) {
                                inputField = TextFieldValue("")
                                pendingEntities.clear()
                            }
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = strings.cancel)
                        }
                    }
                }

                AnimatedVisibility(
                    visible = inputField.text.isNotEmpty() && editingMessage == null,
                    enter = fadeIn(tween(animMs, easing = FastOutSlowInEasing)) + expandVertically(tween(animMs, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween((animMs * 0.65f).toInt().coerceAtLeast(1))) + shrinkVertically(tween((animMs * 0.65f).toInt().coerceAtLeast(1)))
                ) {
                    ChatFormattingToolbar(
                        entitiesCount = pendingEntities.size,
                        onApplyFormat = { kind ->
                            val txt = inputField.text
                            if (txt.isNotEmpty()) {
                                val sel = inputField.selection
                                val start = if (sel.length > 0) sel.min else 0
                                val len = if (sel.length > 0) sel.length else txt.length
                                pendingEntities.add(TextEntityUi(start, len, kind))
                            }
                        },
                        onClearFormats = { pendingEntities.clear() },
                        onOpenScheduleDialog = { showScheduleDialog = true },
                        strings = strings
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                        IconButton(
                            onClick = { showAttachMenu = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("attach_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AttachFile,
                                contentDescription = strings.sendFile,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = { showEmojiSheet = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("emoji_stickers_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEmotions,
                                contentDescription = strings.emojiTab,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                                        tint = MaterialTheme.colorScheme.primary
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

                        OutlinedTextField(
                            value = inputField,
                            onValueChange = { next ->
                                inputField = next
                                if (next.text.isEmpty()) pendingEntities.clear()
                                else onTyping(chatId)
                            },
                            placeholder = { Text(strings.messagePlaceholder) },
                            maxLines = 5,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("message_input")
                        )
                    }

                    if (inputField.text.isNotBlank() && !isRecording) {
                        IconButton(
                            onClick = {
                                val msgToEdit = editingMessage
                                if (msgToEdit != null) {
                                    onEditMessage(chatId, msgToEdit.id, inputField.text.trim())
                                    editingMessage = null
                                } else if (pendingEntities.isNotEmpty() || selectedTopicId != null) {
                                    onSendFormatted(
                                        chatId,
                                        inputField.text.trim(),
                                        pendingEntities.toList(),
                                        replyingTo?.id,
                                        false,
                                        null,
                                        false,
                                        selectedTopicId,
                                        null
                                    )
                                    replyingTo = null
                                } else {
                                    onSendText(chatId, inputField.text.trim(), replyingTo?.id)
                                    replyingTo = null
                                }
                                inputField = TextFieldValue("")
                                pendingEntities.clear()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .testTag("send_message_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    } else if (!isRecordingLocked) {
                        MorphingRecordActionButton(
                            isVideoNoteMode = isVideoNoteMode,
                            isRecording = isRecording,
                            isRecordingLocked = isRecordingLocked,
                            voiceContentDescription = strings.voiceLabel,
                            videoNoteContentDescription = strings.sendVideoNote,
                            onToggleMode = {
                                if (!isRecording) {
                                    isVideoNoteMode = !isVideoNoteMode
                                }
                            },
                            onStartHoldRecord = {
                                if (isVideoNoteMode) {
                                    isRecordingLocked = false
                                    videoStopSignal = 0
                                    videoCancelSignal = 0
                                    isRecording = true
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
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            FluxWallpaperBackground()
            Box(modifier = Modifier.fillMaxSize()) {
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
                        .testTag("messages_list")
                ) {
                    items(reversedMessages, key = { it.id }) { msg ->
                        MessageBubbleRow(
                            message = msg,
                            textSizeSp = textSizeSp,
                            strings = strings,
                            isPlayingVoice = playingMessageId == msg.id,
                            playingAudioPath = if (playingAudio?.isPlaying == true) playingAudio.path else null,
                            showSenderName = !msg.isOutgoing && (chat?.kind == ChatKind.GROUP || chat?.kind == ChatKind.SUPERGROUP),
                            isBotChat = chat?.isBot == true,
                            onOpenInAppLink = onOpenInAppLink,
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(animMs, easing = FastOutSlowInEasing),
                                fadeOutSpec = tween((animMs * 0.7f).toInt().coerceAtLeast(1), easing = FastOutSlowInEasing),
                                placementSpec = spring(
                                    dampingRatio = visual.springDamping,
                                    stiffness = visual.springStiffness
                                )
                            ),
                            onPhotoClick = { path ->
                                val idx = allChatPhotoPaths.indexOf(path).coerceAtLeast(0)
                                val paths = allChatPhotoPaths.ifEmpty { listOf(path) }
                                activeMediaEditor = InAppMediaInput.PhotoGallery(paths, idx, startInEditor = false)
                            },
                            onVideoClick = { path ->
                                activeMediaEditor = InAppMediaInput.VideoSingle(path, startInEditor = false)
                            },
                            onDownloadFile = onRequestFileDownload,
                            onVotePoll = { optId ->
                                onVotePoll(chatId, msg.id, intArrayOf(optId))
                            },
                        onOpenDocument = { path ->
                            try {
                                val file = File(path)
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                val ext = file.extension.lowercase()
                                val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, mime)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, file.name))
                            } catch (_: Exception) {
                            }
                        },
                        onPlayVoice = { path ->
                            if (playingMessageId == msg.id) {
                                mediaPlayer?.stop()
                                mediaPlayer?.release()
                                mediaPlayer = null
                                playingMessageId = null
                            } else {
                                mediaPlayer?.release()
                                val mp = MediaPlayer().apply {
                                    setDataSource(path)
                                    prepare()
                                    setOnCompletionListener {
                                        playingMessageId = null
                                    }
                                    start()
                                }
                                mediaPlayer = mp
                                playingMessageId = msg.id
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
                        onWebAppClick = { btn ->
                            if (chat?.isBot == true) {
                                scope.launch {
                                    val resolvedUrl = onOpenMiniApp(chatId, chat.peerUserId ?: 0L, btn.url) ?: btn.url
                                    if (resolvedUrl.isNotBlank()) {
                                        miniAppState = btn.text to resolvedUrl
                                    }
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
                        },
                        onCopy = {
                            if (msg.text.isNotBlank()) {
                                clipboard.setText(AnnotatedString(msg.text))
                            }
                        },
                        onForward = { forwardSourceMessage = msg },
                        onPin = { onPinMessage(chatId, msg.id) },
                        onDelete = { forAll -> onDeleteMessage(chatId, msg.id, forAll) },
                        onToggleReaction = { emoji, chosen -> onToggleReaction(chatId, msg.id, emoji, chosen) }
                    )
                }

                if (reversedMessages.isNotEmpty()) {
                    item {
                        LaunchedEffect(reversedMessages.last().id) {
                            onLoadOlder(chatId, reversedMessages.last().id)
                        }
                    }
                }
            }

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

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .zIndex(2f)
                .onSizeChanged { topOverlayHeightPx = it.height }
        ) {
            FluxPastelBanner(alphaScale = 0.40f) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chat_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenProfile(chatId) }
                            .padding(vertical = 3.dp, horizontal = 4.dp)
                            .testTag("chat_header_profile_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FluxAvatar(
                            title = chat?.title ?: "Chat",
                            localPath = chat?.avatarLocalPath,
                            size = 42.dp,
                            isOnline = chat?.isOnline == true,
                            isSavedMessages = chat?.kind == ChatKind.SAVED_MESSAGES
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = if (chat?.kind == ChatKind.SAVED_MESSAGES) strings.savedMessages
                                    else chat?.title ?: "flux",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (chat?.isVerified == true) {
                                    FluxVerifiedBadge(
                                        size = 16.dp,
                                        contentDescription = strings.verifiedBadgeLabel
                                    )
                                }
                            }
                            val typingTxt = chat?.typingIndicatorText
                            val subtitle = when {
                                typingTxt != null -> typingTxt
                                chat?.kind == ChatKind.CHANNEL -> "${chat.memberCount} ${strings.subscribers}"
                                chat?.kind == ChatKind.GROUP || chat?.kind == ChatKind.SUPERGROUP -> "${chat.memberCount} ${strings.members}"
                                chat?.isOnline == true -> strings.online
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
                                    color = if (typingTxt != null || chat?.isOnline == true)
                                        MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                                )
                            }
                        }
                    }

                    if (chat?.kind == ChatKind.PRIVATE && chat.peerUserId != null) {
                        IconButton(
                            onClick = { startCallWithMicCheck(chat.peerUserId, false) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("chat_call_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = strings.callAction,
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = { startCallWithMicCheck(chat.peerUserId, true) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("chat_video_call_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Videocam,
                                contentDescription = strings.videoCallAction,
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    } else if (chat?.kind == ChatKind.GROUP || chat?.kind == ChatKind.SUPERGROUP || chat?.kind == ChatKind.CHANNEL) {
                        IconButton(
                            onClick = { onStartOrJoinVoiceChat(chatId, chat.title) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("chat_voice_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = strings.voiceChatLabel,
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Box {
                        IconButton(onClick = { showTopMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Menu")
                        }
                        DropdownMenu(expanded = showTopMenu, onDismissRequest = { showTopMenu = false }) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                text = { Text(strings.searchInChat) },
                                onClick = {
                                    showTopMenu = false
                                    showInChatSearch = !showInChatSearch
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.PhotoLibrary, contentDescription = null) },
                                text = { Text(strings.sharedMediaTitle) },
                                onClick = {
                                    showTopMenu = false
                                    onOpenSharedMedia(chatId)
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Timer, contentDescription = null) },
                                text = { Text(strings.autoDeleteTimer) },
                                onClick = {
                                    showTopMenu = false
                                    showAutoDeleteDialog = true
                                }
                            )
                            if (chat?.kind == ChatKind.PRIVATE && chat.peerUserId != null) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Videocam, contentDescription = null) },
                                    text = { Text(strings.videoCallAction) },
                                    onClick = {
                                        showTopMenu = false
                                        startCallWithMicCheck(chat.peerUserId, true)
                                    }
                                )
                            }
                            if (chat != null) {
                                DropdownMenuItem(
                                    text = { Text(if (chat.isMuted) strings.unmute else strings.mute) },
                                    onClick = {
                                        showTopMenu = false
                                        onToggleMute(chatId, !chat.isMuted)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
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

            if (activeGroupCall != null) {
                GroupCallFloatingBanner(
                    groupCall = activeGroupCall,
                    strings = strings,
                    onOpenSheet = onOpenGroupCallSheet,
                    onToggleMute = { onToggleGroupCallMute(activeGroupCall.callId, !activeGroupCall.isMyMuted) },
                    onLeave = { onLeaveGroupCall(activeGroupCall.callId) }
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
                                            val targetIdx = reversedMessages.indexOfFirst { it.id == found.id }
                                            if (targetIdx >= 0) {
                                                scope.launch { listState.animateScrollToItem(targetIdx) }
                                            }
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
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = pinnedMessage.text.ifBlank { strings.photoLabel },
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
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
                            isRecording = false
                            isRecordingLocked = false
                        },
                        onFinished = { path, dur ->
                            isRecording = false
                            isRecordingLocked = false
                            onSendVideoNoteFile(chatId, path, dur, selectedTopicId)
                        },
                        onRequestPermissionDismiss = {
                            isRecording = false
                            isRecordingLocked = false
                        }
                    )
                }
            }
        }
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
            onSendComment = { threadCid, tid, txt ->
                onSendFormatted(threadCid, txt, emptyList(), null, false, null, false, null, tid)
            }
        )
    }

    miniAppState?.let { (title, url) ->
        MiniAppWebViewDialog(
            title = title,
            url = url,
            strings = strings,
            onDismiss = { miniAppState = null }
        )
    }

    forwardSourceMessage?.let { srcMsg ->
        AlertDialog(
            onDismissRequest = { forwardSourceMessage = null },
            title = { Text(strings.forward) },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(allChats, key = { it.id }) { target ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onForwardMessage(target.id, chatId, srcMsg.id)
                                    forwardSourceMessage = null
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FluxAvatar(title = target.title, localPath = target.avatarLocalPath, size = 38.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(target.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { forwardSourceMessage = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showStickersSheet) {
        StickersPickerSheet(
            strings = strings,
            onDismiss = { showStickersSheet = false },
            onFetchStickerSets = onFetchStickerSets,
            onSelectSticker = { st ->
                showStickersSheet = false
                val path = st.localPath
                if (!path.isNullOrBlank()) {
                    onSendSticker(chatId, path, st.width, st.height, st.emoji)
                }
            }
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
            onRecordVideoNote = { showVideoNoteRecorder = true },
            onPickDocument = { docPickerLauncher.launch(arrayOf("*/*")) },
            onPickAudio = { audioPickerLauncher.launch(arrayOf("audio/*")) },
            onPickLocation = {
                val fineOk = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                val coarseOk = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                if (fineOk || coarseOk) {
                    fetchAndSendCurrentLocation()
                } else {
                    locationPermLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }
            },
            onPickContact = { showContactPicker = true },
            onCreatePoll = { showPollDialog = true }
        )
    }

    if (showEmojiSheet) {
        EmojiStickersGifSheet(
            strings = strings,
            onDismiss = { showEmojiSheet = false },
            onInsertEmoji = { emoji ->
                val cur = inputField.text
                inputField = TextFieldValue(cur + emoji)
            },
            onFetchStickerSets = onFetchStickerSets,
            onSelectSticker = { st ->
                showEmojiSheet = false
                val path = st.localPath.orEmpty()
                onSendSticker(chatId, path, st.width, st.height, st.emoji)
            },
            onFetchSavedGifs = onFetchSavedGifs,
            onSearchGifs = { q -> onSearchGifs(chatId, q) },
            onSelectGif = { gif ->
                showEmojiSheet = false
                onSendGif(chatId, gif)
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

}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubbleRow(
    message: MessageItemUi,
    textSizeSp: Float,
    strings: FluxStrings,
    isPlayingVoice: Boolean,
    playingAudioPath: String?,
    showSenderName: Boolean,
    isBotChat: Boolean = false,
    onOpenInAppLink: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    onPhotoClick: (String) -> Unit,
    onVideoClick: (String) -> Unit,
    onDownloadFile: (Int) -> Unit,
    onVotePoll: (Int) -> Unit,
    onOpenDocument: (String) -> Unit,
    onPlayVoice: (String) -> Unit,
    onPlayAudioTrack: (String, String, String) -> Unit,
    onOpenUserChat: (Long) -> Unit,
    onCallbackClick: (ByteArray) -> Unit,
    onWebAppClick: (com.example.data.InlineButtonUi) -> Unit,
    onOpenComments: () -> Unit,
    onTranslate: () -> Unit,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onForward: () -> Unit,
    onPin: () -> Unit,
    onDelete: (Boolean) -> Unit,
    onToggleReaction: (String, Boolean) -> Unit
) {
    val fluxColors = LocalFluxColors.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val maxSwipePx = with(density) { 64.dp.toPx() }
    val swipeOffset = remember { Animatable(0f) }
    var triggeredHaptic by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var mediaSpoilerRevealed by remember(message.id) { mutableStateOf(false) }

    val bubbleBg = if (message.isOutgoing) fluxColors.outgoingBubble else fluxColors.incomingBubble
    val bubbleText = if (message.isOutgoing) fluxColors.outgoingBubbleText else fluxColors.incomingBubbleText

    Box(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(message.id) {
                detectHorizontalDragGestures(
                    onDragStart = { triggeredHaptic = false },
                    onDragEnd = {
                        if (swipeOffset.value <= -maxSwipePx * 0.72f) {
                            onReply()
                        }
                        scope.launch {
                            swipeOffset.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium))
                        }
                    },
                    onDragCancel = {
                        scope.launch { swipeOffset.animateTo(0f) }
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        val next = (swipeOffset.value + dragAmount).coerceIn(-maxSwipePx, 0f)
                        if (next <= -maxSwipePx * 0.72f && !triggeredHaptic) {
                            triggeredHaptic = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        scope.launch { swipeOffset.snapTo(next) }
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(swipeOffset.value.roundToInt(), 0) },
            horizontalArrangement = if (message.isOutgoing) Arrangement.End else Arrangement.Start
        ) {
            Box {
                val cornerDp = LocalFluxVisualConfig.current.bubbleCornerDp.coerceIn(10f, 26f)
                val tailDp = (cornerDp * 0.3f).coerceAtLeast(4f)
                val bubbleShape = RoundedCornerShape(
                    topStart = cornerDp.dp,
                    topEnd = cornerDp.dp,
                    bottomStart = if (message.isOutgoing) cornerDp.dp else tailDp.dp,
                    bottomEnd = if (message.isOutgoing) tailDp.dp else cornerDp.dp
                )
                val visual = LocalFluxVisualConfig.current
                Surface(
                    shape = bubbleShape,
                    color = bubbleBg,
                    border = if (!message.isOutgoing) BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)) else null,
                    modifier = Modifier
                        .widthIn(max = 314.dp)
                        .animateContentSize(
                            spring(
                                dampingRatio = visual.springDamping,
                                stiffness = visual.springStiffness
                            )
                        )
                        .combinedClickable(
                            onClick = { showMenu = true },
                            onLongClick = { showMenu = true }
                        )
                ) {
                Column(modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)) {
                    if (showSenderName) {
                        Text(
                            text = message.senderName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                    }

                    if (!message.forwardedFrom.isNullOrBlank()) {
                        Text(
                            text = "${strings.forwardedFrom} ${message.forwardedFrom}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                    }

                    message.replyTo?.let { reply ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 5.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(28.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    if (reply.senderName.isNotBlank()) {
                                        Text(
                                            text = reply.senderName,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = reply.snippet,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    when (val media = message.media) {
                        is MessageMediaUi.Photo -> {
                            val localOk = !media.localPath.isNullOrBlank() && File(media.localPath).exists()
                            val photoModel: Any? = when {
                                localOk -> File(media.localPath!!)
                                !media.remoteUrl.isNullOrBlank() -> media.remoteUrl
                                else -> null
                            }
                            if (photoModel != null) {
                                val hideSpoiler = media.hasSpoiler && !mediaSpoilerRevealed
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 120.dp, max = 260.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            if (hideSpoiler) mediaSpoilerRevealed = true
                                            else if (media.localPath != null) onPhotoClick(media.localPath)
                                        }
                                ) {
                                    Image(
                                        painter = rememberAsyncImagePainter(model = photoModel),
                                        contentDescription = strings.photoLabel,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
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
                                        .clickable { onDownloadFile(media.fileId) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(Icons.Rounded.Download, contentDescription = null)
                                            Text(strings.photoLabel)
                                        }
                                    }
                                }
                            }
                            if (message.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                        }

                        is MessageMediaUi.Sticker -> {
                            StickerBubbleView(
                                sticker = media,
                                onDownloadFile = onDownloadFile
                            )
                        }

                        is MessageMediaUi.VideoNote -> {
                            VideoNoteBubble(
                                videoNote = media,
                                strings = strings,
                                onDownloadFile = onDownloadFile
                            )
                        }

                        is MessageMediaUi.Animation -> {
                            if (!media.localPath.isNullOrBlank() && File(media.localPath).exists()) {
                                InlineLoopingVideoBox(
                                    path = media.localPath,
                                    muted = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(120.dp)
                                        .clickable { onDownloadFile(media.fileId) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(Icons.Rounded.Download, contentDescription = null)
                                            Text(strings.gifLabel)
                                        }
                                    }
                                }
                            }
                            if (message.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                        }

                        is MessageMediaUi.Audio -> {
                            AudioTrackBubble(
                                audio = media,
                                isPlaying = playingAudioPath != null && playingAudioPath == media.localPath,
                                strings = strings,
                                onPlayClick = { p -> onPlayAudioTrack(p, media.title, media.performer) },
                                onDownloadFile = onDownloadFile
                            )
                        }

                        is MessageMediaUi.Location -> {
                            LocationBubble(location = media, strings = strings)
                        }

                        is MessageMediaUi.Contact -> {
                            ContactBubble(
                                contact = media,
                                strings = strings,
                                onOpenUserChat = onOpenUserChat
                            )
                        }

                        is MessageMediaUi.VoiceNote -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .clickable {
                                        if (media.localPath != null && File(media.localPath).exists()) {
                                            onPlayVoice(media.localPath)
                                        } else {
                                            onDownloadFile(media.fileId)
                                        }
                                    }
                                    .padding(vertical = 4.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = when {
                                                media.localPath == null -> Icons.Rounded.Download
                                                isPlayingVoice -> Icons.Rounded.Pause
                                                else -> Icons.Rounded.PlayArrow
                                            },
                                            contentDescription = strings.voiceLabel,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${strings.voiceLabel} • ${MaxUiHelpers.formatDuration(media.durationSec)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = bubbleText
                                )
                            }
                        }

                        is MessageMediaUi.Document -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (media.localPath != null && File(media.localPath).exists()) {
                                            onOpenDocument(media.localPath)
                                        } else {
                                            onDownloadFile(media.fileId)
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (media.localPath != null) Icons.Rounded.Description else Icons.Rounded.Download,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column {
                                        Text(
                                            text = media.fileName.ifBlank { strings.documentLabel },
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = MaxUiHelpers.formatFileSize(media.sizeBytes),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            if (message.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                        }

                        is MessageMediaUi.Video -> {
                            val hasLocal = !media.localPath.isNullOrBlank() && File(media.localPath).exists()
                            val hideSpoiler = media.hasSpoiler && !mediaSpoilerRevealed
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF1A1D24))
                                    .clickable {
                                        if (hasLocal) {
                                            if (hideSpoiler) mediaSpoilerRevealed = true
                                            else onVideoClick(media.localPath!!)
                                        } else {
                                            onDownloadFile(media.fileId)
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                val thumb = media.thumbnailPath
                                if (!thumb.isNullOrBlank() && File(thumb).exists() && !hideSpoiler) {
                                    Image(
                                        painter = rememberAsyncImagePainter(File(thumb)),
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
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.56f),
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (hasLocal) Icons.Rounded.PlayArrow else Icons.Rounded.Download,
                                                contentDescription = strings.videoLabel,
                                                tint = Color.White,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    }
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

                    if (message.text.isNotBlank()) {
                        RichFormattedMessageText(
                            text = message.text,
                            entities = message.entities,
                            baseStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = textSizeSp.sp),
                            color = bubbleText,
                            linkColor = MaterialTheme.colorScheme.primary,
                            strings = strings,
                            onOpenInAppLink = onOpenInAppLink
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
                                Text(
                                    text = message.translatedText,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = textSizeSp.sp),
                                    color = bubbleText
                                )
                            }
                        }
                    }

                    if (isBotChat && message.inlineButtons.isNotEmpty()) {
                        InlineKeyboardMarkupView(
                            rows = message.inlineButtons,
                            onCallbackClick = onCallbackClick,
                            onUrlClick = onOpenInAppLink,
                            onWebAppClick = onWebAppClick
                        )
                    }

                    if (message.commentCount > 0) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.58f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenComments)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Comment,
                                    contentDescription = strings.commentsLabel,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${strings.commentsLabel} (${message.commentCount})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    if (message.reactions.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            message.reactions.forEach { reaction ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (reaction.isChosen) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                    else MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                    modifier = Modifier.clickable { onToggleReaction(reaction.emoji, reaction.isChosen) }
                                ) {
                                    Text(
                                        text = "${reaction.emoji} ${reaction.count}",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (message.isEdited) {
                            Text(
                                text = strings.editedLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = bubbleText.copy(alpha = 0.65f)
                            )
                        }
                        Text(
                            text = MaxUiHelpers.formatTimestamp(message.timestamp),
                            style = MaterialTheme.typography.labelSmall,
                            color = bubbleText.copy(alpha = 0.7f)
                        )
                        if (message.isOutgoing) {
                            Icon(
                                imageVector = when {
                                    message.sendingStateFailed -> Icons.Rounded.ErrorOutline
                                    message.isSending -> Icons.Rounded.Schedule
                                    message.isRead -> Icons.Rounded.DoneAll
                                    else -> Icons.Rounded.Done
                                },
                                contentDescription = null,
                                tint = if (message.sendingStateFailed) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("👍", "❤️", "🔥", "😂", "😮", "😢").forEach { emoji ->
                        val chosen = message.reactions.any { it.emoji == emoji && it.isChosen }
                        Text(
                            text = emoji,
                            fontSize = 20.sp,
                            modifier = Modifier
                                .clickable {
                                    showMenu = false
                                    onToggleReaction(emoji, chosen)
                                }
                                .padding(4.dp)
                        )
                    }
                }
                HorizontalDivider()
                DropdownMenuItem(text = { Text(strings.reply) }, onClick = { showMenu = false; onReply() })
                if (message.text.isNotBlank()) {
                    DropdownMenuItem(text = { Text(strings.copy) }, onClick = { showMenu = false; onCopy() })
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Translate, contentDescription = null) },
                        text = { Text(strings.translateMessage) },
                        onClick = { showMenu = false; onTranslate() }
                    )
                }
                if (message.isOutgoing && message.text.isNotBlank()) {
                    DropdownMenuItem(text = { Text(strings.edit) }, onClick = { showMenu = false; onEdit() })
                }
                DropdownMenuItem(text = { Text(strings.forward) }, onClick = { showMenu = false; onForward() })
                DropdownMenuItem(text = { Text(strings.pin) }, onClick = { showMenu = false; onPin() })
                DropdownMenuItem(
                    text = { Text(strings.deleteForAll, color = MaterialTheme.colorScheme.error) },
                    onClick = { showMenu = false; onDelete(true) }
                )
                DropdownMenuItem(
                    text = { Text(strings.delete, color = MaterialTheme.colorScheme.error) },
                    onClick = { showMenu = false; onDelete(false) }
                )
            }
        }
        }
    }
}
