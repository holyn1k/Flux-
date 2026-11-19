package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.GifItemUi
import com.example.data.MaxUiHelpers
import com.example.data.StickerItemUi
import com.example.data.StickerSetUi
import com.example.localization.FluxStrings
import com.example.ui.theme.LocalFluxVisualConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private data class AttachTile(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val tint: Color,
    val onClick: () -> Unit
)

/**
 * Clean categorized attachment sheet (unbundled from Stickers/Emoji/GIFs/QuickReplies).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatAttachmentModalSheet(
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onPickMedia: () -> Unit,
    onRecordVideoNote: () -> Unit,
    onPickDocument: () -> Unit,
    onPickAudio: () -> Unit,
    onPickLocation: () -> Unit,
    onPickContact: () -> Unit,
    onCreatePoll: () -> Unit
) {
    val tiles = listOf(
        AttachTile("photo", strings.sendPhoto, Icons.Rounded.Image, MaterialTheme.colorScheme.primary, onPickMedia),
        AttachTile("videonote", strings.sendVideoNote, Icons.Rounded.RadioButtonChecked, MaterialTheme.colorScheme.tertiary, onRecordVideoNote),
        AttachTile("file", strings.sendFile, Icons.Rounded.Description, MaterialTheme.colorScheme.secondary, onPickDocument),
        AttachTile("audio", strings.sendAudio, Icons.Rounded.MusicNote, MaterialTheme.colorScheme.primary, onPickAudio),
        AttachTile("location", strings.sendLocation, Icons.Rounded.LocationOn, MaterialTheme.colorScheme.secondary, onPickLocation),
        AttachTile("contact", strings.sendContact, Icons.Rounded.Contacts, MaterialTheme.colorScheme.tertiary, onPickContact),
        AttachTile("poll", strings.createPoll, Icons.Rounded.Poll, MaterialTheme.colorScheme.primary, onCreatePoll)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.heightIn(max = 320.dp)
            ) {
                items(tiles, key = { it.id }) { tile ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = tile.tint.copy(alpha = 0.11f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onDismiss()
                                tile.onClick()
                            }
                            .testTag("attach_tile_${tile.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 14.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = tile.icon,
                                contentDescription = tile.label,
                                tint = tile.tint,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = tile.label,
                                style = MaterialTheme.typography.labelMedium,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

private val popularEmojis = listOf(
    "😀", "😂", "🥹", "😍", "🥳", "😎", "🤩", "🤔",
    "👍", "👎", "❤️", "🔥", "🎉", "✨", "👏", "🙏",
    "💯", "🤝", "🫶", "😢", "😮", "🤯", "😴", "🚀",
    "🌟", "💬", "📌", "🎵", "📸", "☀️", "🌈", "🫶"
)

/**
 * Dedicated Emoji / Stickers / GIFs bottom sheet separated from Paperclip menu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmojiStickersGifSheet(
    strings: FluxStrings,
    onDismiss: () -> Unit,
    onInsertEmoji: (String) -> Unit,
    onFetchStickerSets: suspend () -> List<StickerSetUi>,
    onSelectSticker: (StickerItemUi) -> Unit,
    onFetchSavedGifs: suspend () -> List<GifItemUi>,
    onSearchGifs: suspend (String) -> List<GifItemUi>,
    onSelectGif: (GifItemUi) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var stickerSets by remember { mutableStateOf<List<StickerSetUi>>(emptyList()) }
    var stickersLoaded by remember { mutableStateOf(false) }
    var gifQuery by remember { mutableStateOf("") }
    var gifs by remember { mutableStateOf<List<GifItemUi>>(emptyList()) }
    var gifsLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(tab) {
        if (tab == 1 && !stickersLoaded) {
            stickerSets = onFetchStickerSets()
            stickersLoaded = true
        } else if (tab == 2 && !gifsLoaded) {
            gifs = onFetchSavedGifs()
            gifsLoaded = true
        }
    }

    LaunchedEffect(gifQuery, tab) {
        if (tab == 2) {
            gifs = if (gifQuery.isBlank()) onFetchSavedGifs() else onSearchGifs(gifQuery)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            SecondaryTabRow(selectedTabIndex = tab) {
                listOf(strings.emojiTab, strings.stickersTab, strings.gifTab).forEachIndexed { idx, label ->
                    Tab(
                        selected = tab == idx,
                        onClick = { tab = idx },
                        text = { Text(label) }
                    )
                }
            }

            when (tab) {
                0 -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(8),
                        contentPadding = PaddingValues(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                    ) {
                        items(popularEmojis) { emoji ->
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onInsertEmoji(emoji) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = emoji, fontSize = 24.sp)
                            }
                        }
                    }
                }
                1 -> {
                    if (!stickersLoaded) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(220.dp),
                            contentAlignment = Alignment.Center
                        ) { CircularProgressIndicator() }
                    } else if (stickerSets.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(strings.noChatsTitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.height(260.dp)
                        ) {
                            items(stickerSets, key = { it.id }) { set ->
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(set.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        set.stickers.take(6).forEach { st ->
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                modifier = Modifier
                                                    .size(54.dp)
                                                    .clickable { onSelectSticker(st) }
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(st.emoji.ifBlank { "✨" }, fontSize = 24.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = gifQuery,
                            onValueChange = { gifQuery = it },
                            placeholder = { Text(strings.searchContacts) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (gifs.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(strings.noChatsTitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(3),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(gifs, key = { it.resultId }) { gif ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .height(76.dp)
                                            .clickable { onSelectGif(gif) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("GIF", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Telegram-style morphing Voice ↔ Кружок (Video-Note) action button:
 * - Fast tap (<220ms): smoothly morphs between Mic & Videocam mode with haptic click
 * - Press-and-hold (>=220ms): starts recording immediately
 * - Slide left: cancels recording
 * - Slide up: locks recording in place for Voice or Кружок
 */
@Composable
fun MorphingRecordActionButton(
    isVideoNoteMode: Boolean,
    isRecording: Boolean,
    isRecordingLocked: Boolean,
    voiceContentDescription: String,
    videoNoteContentDescription: String,
    onToggleMode: () -> Unit,
    onStartHoldRecord: () -> Unit,
    onLockRecording: () -> Unit,
    onCancelHoldRecord: () -> Unit,
    onStopAndSendHoldRecord: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val cancelThresholdPx = with(density) { 88.dp.toPx() }
    val lockThresholdPx = with(density) { 60.dp.toPx() }

    val curOnToggle by rememberUpdatedState(onToggleMode)
    val curOnStartHold by rememberUpdatedState(onStartHoldRecord)
    val curOnLock by rememberUpdatedState(onLockRecording)
    val curOnCancel by rememberUpdatedState(onCancelHoldRecord)
    val curOnStopAndSend by rememberUpdatedState(onStopAndSendHoldRecord)
    val curIsLocked by rememberUpdatedState(isRecordingLocked)

    val visual = LocalFluxVisualConfig.current
    val animMs = visual.animationDurationMillis.coerceAtLeast(1)
    val recScale by animateFloatAsState(
        targetValue = if (isRecording && !isRecordingLocked) 1.24f else 1f,
        animationSpec = spring(
            dampingRatio = visual.springDamping,
            stiffness = visual.springStiffness
        ),
        label = "rec_scale"
    )

    Box(
        modifier = Modifier
            .size(48.dp)
            .scale(recScale)
            .clip(CircleShape)
            .background(
                if (isRecording) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.secondaryContainer
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var startedHold = false
                    var cancelled = false
                    var lockedNow = false
                    var dragX = 0f
                    var dragY = 0f

                    val holdJob = scope.launch {
                        delay(220L)
                        startedHold = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        curOnStartHold()
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                        if (change == null || !change.pressed) {
                            break
                        }
                        val delta = change.position - change.previousPosition
                        dragX += delta.x
                        dragY += delta.y

                        if (startedHold && !cancelled && !lockedNow) {
                            if (dragX < -cancelThresholdPx) {
                                cancelled = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                curOnCancel()
                                break
                            } else if (dragY < -lockThresholdPx) {
                                lockedNow = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                curOnLock()
                            }
                        }
                    }

                    holdJob.cancel()
                    if (!startedHold) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        curOnToggle()
                    } else if (!cancelled && !lockedNow && !curIsLocked) {
                        curOnStopAndSend()
                    }
                }
            }
            .testTag(if (isVideoNoteMode) "videonote_hold_button" else "voice_record_button"),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = isVideoNoteMode,
            transitionSpec = {
                (scaleIn(
                    spring(
                        dampingRatio = visual.springDamping,
                        stiffness = visual.springStiffness
                    )
                ) + fadeIn(tween((animMs * 0.75f).toInt().coerceAtLeast(1), easing = FastOutSlowInEasing)))
                    .togetherWith(
                        scaleOut(tween((animMs * 0.55f).toInt().coerceAtLeast(1), easing = FastOutSlowInEasing)) +
                            fadeOut(tween((animMs * 0.55f).toInt().coerceAtLeast(1), easing = FastOutSlowInEasing))
                    )
            },
            label = "morph_voice_videonote"
        ) { videoMode ->
            Icon(
                imageVector = if (videoMode) Icons.Rounded.RadioButtonChecked else Icons.Rounded.Mic,
                contentDescription = if (videoMode) videoNoteContentDescription else voiceContentDescription,
                tint = if (isRecording) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
fun RecordingBottomStrip(
    seconds: Int,
    isLocked: Boolean,
    isVideoMode: Boolean,
    strings: FluxStrings,
    onCancel: () -> Unit,
    onSend: () -> Unit
) {
    val recPulse = rememberInfiniteTransition(label = "rec_pulse")
    val dotScale by recPulse.animateFloat(
        initialValue = 0.82f,
        targetValue = 1.32f,
        animationSpec = infiniteRepeatable(tween(780, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "rec_dot"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .scale(dotScale)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error)
            )
            Text(
                text = MaxUiHelpers.formatDuration(seconds),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error
            )
            if (isLocked) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(13.dp))
                        Text(strings.recordingLockedLabel, style = MaterialTheme.typography.labelSmall)
                    }
                }
            } else {
                Text(
                    text = "${strings.slideToCancelHint}  •  ${strings.slideUpToLockHint}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (isLocked) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("recording_cancel_button")
                ) {
                    Text(strings.cancel, color = MaterialTheme.colorScheme.error)
                }
                IconButton(
                    onClick = onSend,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .testTag("recording_send_button")
                ) {
                    Icon(
                        imageVector = if (isVideoMode) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.Send,
                        contentDescription = strings.continueAction,
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }
}

/**
 * Inline circular CameraX Кружок overlay displayed in-place while holding or locking Video-Note mode.
 */
@SuppressLint("MissingPermission")
@Composable
fun InlineVideoNoteRecorderOverlay(
    strings: FluxStrings,
    isLocked: Boolean,
    stopSignal: Int,
    cancelSignal: Int,
    onCancel: () -> Unit,
    onFinished: (path: String, durationSec: Int) -> Unit,
    onRequestPermissionDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val hasPermissions = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { map ->
        val ok = map[Manifest.permission.CAMERA] == true && map[Manifest.permission.RECORD_AUDIO] == true
        if (!ok) onRequestPermissionDismiss()
    }

    LaunchedEffect(hasPermissions) {
        if (!hasPermissions) {
            permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_FRONT) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var dropResult by remember { mutableStateOf(false) }

    val previewView = remember { PreviewView(context) }

    LaunchedEffect(hasPermissions, lensFacing) {
        if (!hasPermissions) return@LaunchedEffect
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val provider = future.get()
            val preview = Preview.Builder().build().apply {
                surfaceProvider = previewView.surfaceProvider
            }
            val recorder = Recorder.Builder()
                .setQualitySelector(QualitySelector.from(Quality.SD))
                .build()
            val vc = VideoCapture.withOutput(recorder)
            val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
            runCatching {
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, preview, vc)
                if (activeRecording == null) {
                    val outFile = File(context.cacheDir, "vnote_inline_${System.currentTimeMillis()}.mp4")
                    val outputOptions = FileOutputOptions.Builder(outFile).build()
                    val rec = vc.output
                        .prepareRecording(context, outputOptions)
                        .withAudioEnabled()
                        .start(ContextCompat.getMainExecutor(context)) { event ->
                            if (event is VideoRecordEvent.Finalize) {
                                activeRecording = null
                                if (!dropResult && !event.hasError() && outFile.exists() && outFile.length() > 0L) {
                                    onFinished(outFile.absolutePath, elapsedSec.coerceAtLeast(1))
                                } else {
                                    runCatching { outFile.delete() }
                                }
                            }
                        }
                    activeRecording = rec
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    LaunchedEffect(Unit) {
        while (elapsedSec < 60) {
            delay(1000)
            elapsedSec++
        }
        activeRecording?.stop()
    }

    LaunchedEffect(stopSignal) {
        if (stopSignal > 0) {
            dropResult = false
            activeRecording?.stop()
        }
    }

    LaunchedEffect(cancelSignal) {
        if (cancelSignal > 0) {
            dropResult = true
            activeRecording?.stop()
            onCancel()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            dropResult = true
            runCatching { activeRecording?.stop() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.52f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        if (!hasPermissions) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(strings.cameraPermissionNeeded, textAlign = TextAlign.Center)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onCancel) { Text(strings.cancel) }
                        Button(onClick = {
                            permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                        }) { Text(strings.continueAction) }
                    }
                }
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier.size(248.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier
                            .size(230.dp)
                            .clip(CircleShape)
                    )
                    val ringColor = MaterialTheme.colorScheme.primary
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawArc(
                            color = Color.White.copy(alpha = 0.25f),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = (elapsedSec / 60f).coerceIn(0f, 1f) * 360f,
                            useCenter = false,
                            style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                if (isLocked) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    dropResult = true
                                    activeRecording?.stop()
                                    onCancel()
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = strings.cancel, tint = MaterialTheme.colorScheme.error)
                            }
                            Text(
                                text = MaxUiHelpers.formatDuration(elapsedSec),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = {
                                    lensFacing = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                                        CameraSelector.LENS_FACING_BACK
                                    } else {
                                        CameraSelector.LENS_FACING_FRONT
                                    }
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Cameraswitch, contentDescription = "Switch camera")
                            }
                            IconButton(
                                onClick = {
                                    dropResult = false
                                    activeRecording?.stop()
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = strings.sendVideoNote,
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
