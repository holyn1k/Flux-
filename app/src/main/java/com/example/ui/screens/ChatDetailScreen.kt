package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.rememberAsyncImagePainter
import com.example.data.AvailableGiftUi
import com.example.data.ChatItemUi
import com.example.data.ChatKind
import com.example.data.MessageItemUi
import com.example.data.MessageMediaUi
import com.example.data.StickerSetUi
import com.example.data.TdLibMappers
import com.example.data.UserProfileUi
import com.example.localization.FluxStrings
import com.example.ui.components.FluxAvatar
import com.example.ui.components.FluxPastelBanner
import com.example.ui.components.GiftSparkleOverlay
import com.example.ui.components.TypingDotsIndicator
import com.example.ui.theme.LocalFluxColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    onBack: () -> Unit,
    onWatchChat: (Long) -> Unit,
    onCloseChatWatch: (Long) -> Unit,
    onLoadOlder: (Long, Long) -> Unit,
    onMarkVisible: (Long, List<Long>) -> Unit,
    onTyping: (Long) -> Unit,
    onSendText: (Long, String, Long?) -> Unit,
    onSendPhotoUri: (Long, android.net.Uri) -> Unit,
    onSendDocumentUri: (Long, android.net.Uri) -> Unit,
    onSendVoiceFile: (Long, String, Int) -> Unit,
    onSendSticker: (Long, String, Int, Int, String) -> Unit,
    onSendPoll: (Long, String, List<String>, Boolean, Boolean) -> Unit,
    onVotePoll: (Long, Long, IntArray) -> Unit,
    onFetchStickerSets: suspend () -> List<StickerSetUi>,
    onFetchAvailableGifts: suspend () -> List<AvailableGiftUi>,
    onFetchContacts: suspend () -> List<UserProfileUi>,
    onSendGift: suspend (Long, Long, String, Boolean) -> Result<Unit>,
    onEditMessage: (Long, Long, String) -> Unit,
    onDeleteMessage: (Long, Long, Boolean) -> Unit,
    onForwardMessage: (Long, Long, Long) -> Unit,
    onPinMessage: (Long, Long) -> Unit,
    onToggleReaction: (Long, Long, String, Boolean) -> Unit,
    onRequestFileDownload: (Int) -> Unit,
    onToggleMute: (Long, Boolean) -> Unit,
    onOpenProfile: (Long) -> Unit,
    onStartCall: (Long, Boolean) -> Unit,
    onSearchMessages: suspend (Long, String) -> List<MessageItemUi>
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val fluxColors = LocalFluxColors.current

    DisposableEffect(chatId) {
        onWatchChat(chatId)
        onDispose { onCloseChatWatch(chatId) }
    }

    var inputText by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<MessageItemUi?>(null) }
    var editingMessage by remember { mutableStateOf<MessageItemUi?>(null) }
    var forwardSourceMessage by remember { mutableStateOf<MessageItemUi?>(null) }
    var fullScreenPhotoPath by remember { mutableStateOf<String?>(null) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showTopMenu by remember { mutableStateOf(false) }
    var showQuickRepliesMenu by remember { mutableStateOf(false) }
    var showStickersSheet by remember { mutableStateOf(false) }
    var showPollDialog by remember { mutableStateOf(false) }
    var showGiftSheet by remember { mutableStateOf(false) }
    var showInChatSearch by remember { mutableStateOf(false) }
    var inChatQuery by remember { mutableStateOf("") }
    var inChatSearchResults by remember { mutableStateOf<List<MessageItemUi>>(emptyList()) }
    var pendingCallRequest by remember { mutableStateOf<Pair<Long, Boolean>?>(null) }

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
        } else if (granted) {
            startVoiceRecording()
        }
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

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onSendPhotoUri(chatId, uri)
    }

    val docPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onSendDocumentUri(chatId, uri)
    }

    val listState = rememberLazyListState()
    val reversedMessages = remember(messages) { messages.asReversed() }
    val pinnedMessage = remember(messages) { messages.lastOrNull { it.isPinned } }
    val showScrollToBottom by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 1 }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            onMarkVisible(chatId, messages.takeLast(10).map { it.id })
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            FluxPastelBanner {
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
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onOpenProfile(chatId) }
                            .padding(vertical = 2.dp, horizontal = 4.dp)
                            .testTag("chat_header_profile_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FluxAvatar(
                            title = chat?.title ?: "Chat",
                            localPath = chat?.avatarLocalPath,
                            size = 40.dp,
                            isOnline = chat?.isOnline == true,
                            isSavedMessages = chat?.kind == ChatKind.SAVED_MESSAGES
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (chat?.kind == ChatKind.SAVED_MESSAGES) strings.savedMessages
                                else chat?.title ?: "Telegram",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = when {
                                chat?.typingText != null -> chat.typingText
                                chat?.kind == ChatKind.CHANNEL -> "${chat.memberCount} ${strings.subscribers}"
                                chat?.kind == ChatKind.GROUP || chat?.kind == ChatKind.SUPERGROUP -> "${chat.memberCount} ${strings.members}"
                                chat?.isOnline == true -> strings.online
                                else -> strings.recently
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (chat?.typingText != null) {
                                    TypingDotsIndicator(color = MaterialTheme.colorScheme.primary)
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (chat?.typingText != null || chat?.isOnline == true)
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
                            if (chat?.kind == ChatKind.PRIVATE && chat.peerUserId != null) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Videocam, contentDescription = null) },
                                    text = { Text(strings.videoCallAction) },
                                    onClick = {
                                        showTopMenu = false
                                        startCallWithMicCheck(chat.peerUserId, true)
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.CardGiftcard, contentDescription = null) },
                                    text = { Text(strings.sendGift) },
                                    onClick = {
                                        showTopMenu = false
                                        showGiftSheet = true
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
                        }
                    }
                }
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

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
                            replyingTo = null
                            editingMessage = null
                            if (editingMessage != null) inputText = ""
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = strings.cancel)
                        }
                    }
                }

                if (isRecording) {
                    val recPulseTransition = rememberInfiniteTransition(label = "rec_pulse")
                    val dotScale by recPulseTransition.animateFloat(
                        initialValue = 0.8f,
                        targetValue = 1.35f,
                        animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
                        label = "rec_dot"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(11.dp)
                                    .scale(dotScale)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error)
                            )
                            Text(
                                text = TdLibMappers.formatDuration(recordSeconds),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { stopVoiceRecording(false) }) {
                                Text(strings.cancel)
                            }
                            IconButton(
                                onClick = { stopVoiceRecording(true) },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = "Send voice",
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box {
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
                            DropdownMenu(
                                expanded = showAttachMenu,
                                onDismissRequest = { showAttachMenu = false }
                            ) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null) },
                                    text = { Text(strings.sendPhoto) },
                                    onClick = {
                                        showAttachMenu = false
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Description, contentDescription = null) },
                                    text = { Text(strings.sendFile) },
                                    onClick = {
                                        showAttachMenu = false
                                        docPickerLauncher.launch(arrayOf("*/*"))
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.EmojiEmotions, contentDescription = null) },
                                    text = { Text(strings.sendSticker) },
                                    onClick = {
                                        showAttachMenu = false
                                        showStickersSheet = true
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Poll, contentDescription = null) },
                                    text = { Text(strings.createPoll) },
                                    onClick = {
                                        showAttachMenu = false
                                        showPollDialog = true
                                    }
                                )
                                if (chat?.kind == ChatKind.PRIVATE && chat.peerUserId != null) {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.CardGiftcard, contentDescription = null) },
                                        text = { Text(strings.sendGift) },
                                        onClick = {
                                            showAttachMenu = false
                                            showGiftSheet = true
                                        }
                                    )
                                }
                                if (quickReplies.isNotEmpty()) {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Rounded.FlashOn, contentDescription = null) },
                                        text = { Text(strings.fluxForBusiness) },
                                        onClick = {
                                            showAttachMenu = false
                                            showQuickRepliesMenu = true
                                        }
                                    )
                                }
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
                                            inputText = template
                                        }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = inputText,
                            onValueChange = {
                                inputText = it
                                if (it.isNotEmpty()) onTyping(chatId)
                            },
                            placeholder = { Text(strings.messagePlaceholder) },
                            maxLines = 5,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("message_input")
                        )

                        if (inputText.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    val msgToEdit = editingMessage
                                    if (msgToEdit != null) {
                                        onEditMessage(chatId, msgToEdit.id, inputText.trim())
                                        editingMessage = null
                                    } else {
                                        onSendText(chatId, inputText.trim(), replyingTo?.id)
                                        replyingTo = null
                                    }
                                    inputText = ""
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
                        } else {
                            IconButton(
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        startVoiceRecording()
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondaryContainer)
                                    .testTag("voice_record_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = strings.voiceLabel,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AnimatedVisibility(visible = showInChatSearch) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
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
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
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

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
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
                            isPlayingAudio = playingMessageId == msg.id,
                            showSenderName = !msg.isOutgoing && (chat?.kind == ChatKind.GROUP || chat?.kind == ChatKind.SUPERGROUP),
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(220),
                                fadeOutSpec = tween(160),
                                placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                            ),
                            onPhotoClick = { path -> fullScreenPhotoPath = path },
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
                        onReply = {
                            editingMessage = null
                            replyingTo = msg
                        },
                        onEdit = {
                            replyingTo = null
                            editingMessage = msg
                            inputText = msg.text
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
                enter = fadeIn() + scaleIn(spring(stiffness = Spring.StiffnessMedium)),
                exit = fadeOut() + scaleOut(),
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
    }

    fullScreenPhotoPath?.let { path ->
        Dialog(onDismissRequest = { fullScreenPhotoPath = null }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = rememberAsyncImagePainter(File(path)),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 520.dp)
                    )
                    IconButton(
                        onClick = { fullScreenPhotoPath = null },
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = strings.close, tint = Color.White)
                    }
                }
            }
        }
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

    if (showGiftSheet && chat?.peerUserId != null) {
        SendGiftBottomSheet(
            strings = strings,
            fixedRecipientUserId = chat.peerUserId,
            fixedRecipientName = chat.title,
            onDismiss = { showGiftSheet = false },
            onFetchAvailableGifts = onFetchAvailableGifts,
            onFetchContacts = onFetchContacts,
            onSendGift = { giftId, uid, msg, priv ->
                val res = onSendGift(giftId, uid, msg, priv)
                if (res.isSuccess) showGiftSheet = false
                res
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
    isPlayingAudio: Boolean,
    showSenderName: Boolean,
    modifier: Modifier = Modifier,
    onPhotoClick: (String) -> Unit,
    onDownloadFile: (Int) -> Unit,
    onVotePoll: (Int) -> Unit,
    onOpenDocument: (String) -> Unit,
    onPlayVoice: (String) -> Unit,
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
                Surface(
                    shape = RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (message.isOutgoing) 18.dp else 4.dp,
                        bottomEnd = if (message.isOutgoing) 4.dp else 18.dp
                    ),
                    color = bubbleBg,
                    border = if (!message.isOutgoing) BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)) else null,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .widthIn(max = 310.dp)
                        .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
                        .combinedClickable(
                            onClick = { showMenu = true },
                            onLongClick = { showMenu = true }
                        )
                ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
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
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                                if (reply.senderName.isNotBlank()) {
                                    Text(
                                        text = reply.senderName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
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

                    when (val media = message.media) {
                        is MessageMediaUi.Photo -> {
                            if (!media.localPath.isNullOrBlank() && File(media.localPath).exists()) {
                                Image(
                                    painter = rememberAsyncImagePainter(File(media.localPath)),
                                    contentDescription = strings.photoLabel,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 120.dp, max = 260.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onPhotoClick(media.localPath) }
                                )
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
                            if (!media.localPath.isNullOrBlank() && File(media.localPath).exists()) {
                                Image(
                                    painter = rememberAsyncImagePainter(File(media.localPath)),
                                    contentDescription = strings.stickerLabel,
                                    modifier = Modifier.size(120.dp)
                                )
                            } else {
                                Text(text = media.emoji.ifBlank { "🙂" }, fontSize = 44.sp)
                            }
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
                                                isPlayingAudio -> Icons.Rounded.Pause
                                                else -> Icons.Rounded.PlayArrow
                                            },
                                            contentDescription = strings.voiceLabel,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${strings.voiceLabel} • ${TdLibMappers.formatDuration(media.durationSec)}",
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
                                            text = TdLibMappers.formatFileSize(media.sizeBytes),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            if (message.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                        }

                        is MessageMediaUi.Video -> {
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
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (media.localPath != null) Icons.Rounded.PlayArrow else Icons.Rounded.Download,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text("${strings.videoLabel} (${TdLibMappers.formatDuration(media.durationSec)})")
                                }
                            }
                            if (message.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                        }

                        is MessageMediaUi.Gift -> {
                            val grad = if (media.backdropCenterColor != null && media.backdropEdgeColor != null) {
                                Brush.linearGradient(
                                    listOf(
                                        Color(media.backdropCenterColor or 0xFF000000.toInt()).copy(alpha = 0.35f),
                                        Color(media.backdropEdgeColor or 0xFF000000.toInt()).copy(alpha = 0.35f)
                                    )
                                )
                            } else {
                                Brush.linearGradient(
                                    listOf(
                                        fluxColors.stripeMint.copy(alpha = 0.45f),
                                        fluxColors.stripeLavender.copy(alpha = 0.45f)
                                    )
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(grad)
                                        .padding(12.dp)
                                ) {
                                    GiftSparkleOverlay(
                                        modifier = Modifier.matchParentSize(),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        if (!media.stickerPath.isNullOrBlank() && File(media.stickerPath).exists()) {
                                            Image(
                                                painter = rememberAsyncImagePainter(File(media.stickerPath)),
                                                contentDescription = media.title,
                                                modifier = Modifier.size(72.dp)
                                            )
                                        } else {
                                            Text(media.emoji, fontSize = 42.sp)
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = if (media.isUpgraded && media.giftNumber > 0) "${media.title} #${media.giftNumber}" else strings.giftLabel,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (media.starCount > 0L) {
                                            Text(
                                                text = "${media.starCount} ⭐",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        if (media.caption.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = media.caption,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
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
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = textSizeSp.sp),
                            color = bubbleText
                        )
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
                        if (message.views > 0) {
                            Text(
                                text = "👁 ${message.views}",
                                style = MaterialTheme.typography.labelSmall,
                                color = bubbleText.copy(alpha = 0.65f)
                            )
                        }
                        if (message.isEdited) {
                            Text(
                                text = strings.editedLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = bubbleText.copy(alpha = 0.65f)
                            )
                        }
                        Text(
                            text = TdLibMappers.formatTimestamp(message.timestamp),
                            style = MaterialTheme.typography.labelSmall,
                            color = bubbleText.copy(alpha = 0.7f)
                        )
                        if (message.isOutgoing) {
                            Icon(
                                imageVector = when {
                                    message.isFailed -> Icons.Rounded.ErrorOutline
                                    message.isSending -> Icons.Rounded.Schedule
                                    message.isRead -> Icons.Rounded.DoneAll
                                    else -> Icons.Rounded.Done
                                },
                                contentDescription = null,
                                tint = if (message.isFailed) MaterialTheme.colorScheme.error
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
