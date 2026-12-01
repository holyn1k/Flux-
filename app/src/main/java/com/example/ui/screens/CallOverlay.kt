package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.data.ActiveCallUi
import com.example.data.CallUiPhase
import com.example.data.MaxUiHelpers
import com.example.localization.FluxStrings
import com.example.ui.components.FluxAvatar
import com.example.ui.theme.LocalFluxColors
import kotlinx.coroutines.delay
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSink

@Composable
fun CallOverlay(
    call: ActiveCallUi,
    strings: FluxStrings,
    isMediaConnected: Boolean = false,
    hasRemoteVideo: Boolean = false,
    isScreenSharing: Boolean = false,
    isNoiseSuppressionEnabled: Boolean = true,
    transportStatus: String = "",
    eglContext: EglBase.Context? = null,
    onAttachVideoSinks: (local: VideoSink?, remote: VideoSink?) -> Unit = { _, _ -> },
    onToggleMicMuted: (Boolean) -> Unit = {},
    onToggleVideo: (Boolean) -> Unit = {},
    onSwitchCamera: () -> Unit = {},
    onStartScreenShare: (Intent) -> Unit = {},
    onStopScreenShare: () -> Unit = {},
    onToggleNoiseSuppression: (Boolean) -> Unit = {},
    onAccept: (Int) -> Unit,
    onHangup: (Int, Int, Boolean) -> Unit,
    onRateCall: (Int, Int, String) -> Unit,
    onDismissEnded: () -> Unit,
    onPermissionsGranted: () -> Unit = {}
) {
    val context = LocalContext.current
    val fluxColors = LocalFluxColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var minimized by remember(call.callId) { mutableStateOf(false) }
    var micMuted by remember(call.callId) { mutableStateOf(false) }
    var speakerOn by remember(call.callId) { mutableStateOf(call.isVideo) }
    var videoEnabled by remember(call.callId) { mutableStateOf(call.isVideo) }
    var elapsedSec by remember(call.callId) { mutableIntStateOf(0) }
    var permissionWarning by remember(call.callId) { mutableStateOf<String?>(null) }
    var showE2eDialog by remember(call.callId) { mutableStateOf(false) }

    com.example.ui.components.KeepScreenOnEffect(
        enabled = call.phase != CallUiPhase.ENDED &&
            (speakerOn || videoEnabled || call.isVideo || call.phase == CallUiPhase.INCOMING_RINGING)
    )

    val latestCall by rememberUpdatedState(call)
    val latestVideoEnabled by rememberUpdatedState(videoEnabled)

    val permsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!micOk) {
            permissionWarning = strings.micPermissionNeeded
        } else {
            permissionWarning = null
            onPermissionsGranted()
            if (latestCall.phase == CallUiPhase.INCOMING_RINGING) {
                onAccept(latestCall.callId)
            }
        }
        val camOk = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (camOk && latestVideoEnabled) {
            onPermissionsGranted()
            onToggleVideo(true)
        } else if (!camOk && latestVideoEnabled) {
            videoEnabled = false
            permissionWarning = strings.cameraPermissionNeeded
        }
    }

    val screenShareLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            onStartScreenShare(data)
        }
    }

    LaunchedEffect(call.callId, call.isVideo) {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (call.isVideo && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (needed.isNotEmpty() && call.phase != CallUiPhase.INCOMING_RINGING) {
            permsLauncher.launch(needed.toTypedArray())
        }
    }

    // Audio session & focus acquired only when actively calling/connected (not during incoming ringtone)
    val needsVoiceCommMode = call.phase == CallUiPhase.OUTGOING_RINGING ||
        call.phase == CallUiPhase.EXCHANGING_KEYS ||
        call.phase == CallUiPhase.ACTIVE

    DisposableEffect(call.callId, needsVoiceCommMode) {
        if (!needsVoiceCommMode) {
            return@DisposableEffect onDispose { }
        }
        val prevMode = audioManager.mode
        val prevMute = audioManager.isMicrophoneMute
        @Suppress("DEPRECATION")
        val prevSpeaker = audioManager.isSpeakerphoneOn

        val focusRequest = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .build()
                .also { runCatching { audioManager.requestAudioFocus(it) } }
        } else null

        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        }

        onDispose {
            runCatching {
                audioManager.isMicrophoneMute = prevMute
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    audioManager.clearCommunicationDevice()
                } else {
                    @Suppress("DEPRECATION")
                    audioManager.isSpeakerphoneOn = prevSpeaker
                }
                audioManager.mode = prevMode
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) {
                    audioManager.abandonAudioFocusRequest(focusRequest)
                }
            }
        }
    }

    // Dynamic speaker / mic route updates without tearing down MODE_IN_COMMUNICATION
    LaunchedEffect(call.callId, speakerOn) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val targetType = if (speakerOn) AudioDeviceInfo.TYPE_BUILTIN_SPEAKER else AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                val device = audioManager.availableCommunicationDevices.firstOrNull { it.type == targetType }
                if (device != null) {
                    audioManager.setCommunicationDevice(device)
                } else if (!speakerOn) {
                    audioManager.clearCommunicationDevice()
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = speakerOn
            }
        }
    }

    LaunchedEffect(call.callId, micMuted) {
        runCatching { audioManager.isMicrophoneMute = micMuted }
    }

    // Ringtone (incoming) & Ringback tone (outgoing) + gentle haptics
    LaunchedEffect(call.callId, call.phase) {
        when (call.phase) {
            CallUiPhase.OUTGOING_RINGING -> {
                val tone = runCatching { ToneGenerator(AudioManager.STREAM_VOICE_CALL, 55) }.getOrNull()
                try {
                    while (true) {
                        tone?.startTone(ToneGenerator.TONE_SUP_RINGTONE, 1100)
                        delay(3400)
                    }
                } finally {
                    runCatching { tone?.release() }
                }
            }
            CallUiPhase.INCOMING_RINGING -> {
                val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                val ringtone = runCatching { RingtoneManager.getRingtone(context, ringtoneUri) }.getOrNull()
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                try {
                    runCatching { ringtone?.play() }
                    while (true) {
                        runCatching {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                vibrator?.vibrate(VibrationEffect.createOneShot(450, VibrationEffect.DEFAULT_AMPLITUDE))
                            } else {
                                @Suppress("DEPRECATION")
                                vibrator?.vibrate(450)
                            }
                        }
                        delay(1800)
                    }
                } finally {
                    runCatching { ringtone?.stop() }
                    runCatching { vibrator?.cancel() }
                }
            }
            else -> Unit
        }
    }

    LaunchedEffect(call.phase, call.connectedAtMillis) {
        if (call.phase == CallUiPhase.ACTIVE && call.connectedAtMillis > 0L) {
            while (true) {
                elapsedSec = ((System.currentTimeMillis() - call.connectedAtMillis) / 1000L).toInt().coerceAtLeast(0)
                delay(1000)
            }
        }
    }

    val statusText = when (call.phase) {
        CallUiPhase.INCOMING_RINGING -> if (call.isVideo) "${strings.incomingCall} • ${strings.videoLabel}" else strings.incomingCall
        CallUiPhase.OUTGOING_RINGING -> strings.outgoingCall
        CallUiPhase.EXCHANGING_KEYS -> strings.exchangingKeys
        CallUiPhase.ACTIVE -> buildString {
            append(MaxUiHelpers.formatDuration(elapsedSec))
            if (transportStatus.isNotBlank()) append(" • $transportStatus")
            else if (isMediaConnected) append(" • HD")
        }
        CallUiPhase.HANGING_UP, CallUiPhase.ENDED -> strings.callEnded
        CallUiPhase.ERROR -> call.errorText ?: strings.callEnded
    }

    if (call.phase == CallUiPhase.ENDED && call.needRating) {
        var stars by remember { mutableIntStateOf(5) }
        var comment by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismissEnded,
            title = { Text(strings.rateCallTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..5).forEach { s ->
                            IconButton(onClick = { stars = s }) {
                                Icon(
                                    imageVector = if (s <= stars) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "$s stars",
                                    tint = Color(0xFFFFB300),
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        label = { Text("Комментарий (необязательно)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = { onRateCall(call.callId, stars, comment) }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = onDismissEnded) { Text(strings.close) }
            }
        )
        return
    }

    if (minimized) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Surface(
                color = Color(0xEC161B22),
                shape = RoundedCornerShape(26.dp),
                shadowElevation = 10.dp,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .clickable { minimized = false }
                    .testTag("minimized_call_bar")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (isMediaConnected) Color(0xFF2FE37A) else Color(0xFFFFB300))
                        )
                        Column {
                            Text(
                                text = call.peerName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${strings.returnToCall} • $statusText",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = {
                                micMuted = !micMuted
                                onToggleMicMuted(micMuted)
                            },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = if (micMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = strings.muteMic,
                                tint = if (micMuted) Color(0xFFFF8A80) else Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFE53935),
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable { onHangup(call.callId, elapsedSec, call.isVideo) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.CallEnd,
                                    contentDescription = strings.endCall,
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        return
    }

    val pulseTransition = rememberInfiniteTransition(label = "call_pulse")
    val outerWave by pulseTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.38f,
        animationSpec = infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "outer_wave"
    )
    val outerWaveAlpha by pulseTransition.animateFloat(
        initialValue = 0.42f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "outer_wave_alpha"
    )
    val innerPulse by pulseTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.09f,
        animationSpec = infiniteRepeatable(tween(1050, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "inner_pulse"
    )

    val remoteRenderer = remember(call.callId, eglContext) {
        if (eglContext != null) {
            runCatching {
                SurfaceViewRenderer(context).apply {
                    init(eglContext, null)
                    setEnableHardwareScaler(true)
                    setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                    setMirror(false)
                }
            }.getOrNull()
        } else null
    }
    val localRenderer = remember(call.callId, eglContext) {
        if (eglContext != null) {
            runCatching {
                SurfaceViewRenderer(context).apply {
                    init(eglContext, null)
                    setEnableHardwareScaler(true)
                    setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                    setZOrderMediaOverlay(true)
                    setMirror(false)
                }
            }.getOrNull()
        } else null
    }

    // Release SurfaceViewRenderers ONLY when the call ends — NEVER when videoEnabled toggles!
    DisposableEffect(remoteRenderer, localRenderer) {
        onDispose {
            onAttachVideoSinks(null, null)
            runCatching { localRenderer?.release() }
            runCatching { remoteRenderer?.release() }
        }
    }

    // Always attach remoteRenderer immediately (even in audio calls so peer camera shows instantly)
    // and attach localRenderer whenever local camera or screen sharing is enabled.
    LaunchedEffect(remoteRenderer, localRenderer, videoEnabled, isScreenSharing, call.isVideo) {
        runCatching { localRenderer?.setMirror(false) }
        onAttachVideoSinks(
            if (videoEnabled || isScreenSharing || call.isVideo) localRenderer else null,
            remoteRenderer
        )
    }

    // Render full-screen call in an isolated full-screen Dialog window so taps can NEVER leak through
    // to chat messages, GIFs, or controls underneath!
    Dialog(
        onDismissRequest = { minimized = true },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        BackHandler {
            minimized = true
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0B0F17))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent()
                        }
                    }
                }
                .testTag("call_overlay")
        ) {
        // Multi-layered Soft Cloud atmospheric mesh background
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF101927),
                        Color(0xFF162436),
                        Color(0xFF0E131D)
                    )
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(fluxColors.stripeMint.copy(alpha = 0.30f), Color.Transparent),
                    center = Offset(size.width * 0.22f, size.height * 0.24f),
                    radius = size.width * 0.85f
                ),
                radius = size.width * 0.85f,
                center = Offset(size.width * 0.22f, size.height * 0.24f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(fluxColors.stripeLavender.copy(alpha = 0.28f), Color.Transparent),
                    center = Offset(size.width * 0.82f, size.height * 0.65f),
                    radius = size.width * 0.90f
                ),
                radius = size.width * 0.90f,
                center = Offset(size.width * 0.82f, size.height * 0.65f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primaryColor.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.44f),
                    radius = size.width * 0.72f
                ),
                radius = size.width * 0.72f,
                center = Offset(size.width * 0.5f, size.height * 0.44f)
            )
        }

        if (hasRemoteVideo && remoteRenderer != null) {
            AndroidView(
                factory = { remoteRenderer },
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.45f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.55f)
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: Minimize on left, E2E Emoji capsule centered, Camera PiP or status on right
            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable { minimized = true }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = strings.minimizeCall,
                            tint = Color.White
                        )
                    }
                }

                if (call.emojis.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { showE2eDialog = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = Color(0xFF81E6A8),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = call.emojis.joinToString(" "),
                                fontSize = 18.sp
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White.copy(alpha = 0.10f),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = Color(0xFF81E6A8),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "E2E Encrypted",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = permissionWarning != null, enter = fadeIn(), exit = fadeOut()) {
                permissionWarning?.let { warn ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.padding(top = 12.dp)
                    ) {
                        Text(
                            text = warn,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (!hasRemoteVideo) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (call.phase != CallUiPhase.ACTIVE) {
                                Box(
                                    modifier = Modifier
                                        .size(152.dp)
                                        .scale(outerWave)
                                        .alpha(outerWaveAlpha)
                                        .clip(CircleShape)
                                        .background(primaryColor.copy(alpha = 0.35f))
                                )
                                Box(
                                    modifier = Modifier
                                        .size(144.dp)
                                        .scale(innerPulse)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.10f))
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(138.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.radialGradient(
                                                listOf(
                                                    Color(0xFF2FE37A).copy(alpha = if (isMediaConnected) 0.25f else 0.10f),
                                                    Color.Transparent
                                                )
                                            )
                                        )
                                )
                            }
                            FluxAvatar(
                                title = call.peerName,
                                localPath = call.peerAvatarPath,
                                size = 122.dp,
                                modifier = Modifier.shadow(16.dp, CircleShape)
                            )
                        }

                        Spacer(modifier = Modifier.height(26.dp))

                        Text(
                            text = call.peerName,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = 0.12f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhoneInTalk,
                                    contentDescription = null,
                                    tint = if (isMediaConnected) Color(0xFF7AF2A8) else Color.White.copy(alpha = 0.8f),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White.copy(alpha = 0.92f)
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = call.peerName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                }

                // Floating rounded local camera / screen share PiP
                if ((videoEnabled || isScreenSharing) && localRenderer != null) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        shadowElevation = 14.dp,
                        border = BorderStroke(
                            1.5.dp,
                            if (isScreenSharing) Color(0xFF4ADE80) else Color.White.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 14.dp)
                            .size(
                                width = if (hasRemoteVideo) 108.dp else 132.dp,
                                height = if (hasRemoteVideo) 156.dp else 188.dp
                            )
                            .clickable(enabled = !isScreenSharing, onClick = onSwitchCamera)
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AndroidView(
                                factory = { localRenderer },
                                modifier = Modifier.fillMaxSize()
                            )
                            if (isScreenSharing) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xCC16A34A),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(6.dp)
                                ) {
                                    Text(
                                        text = "Экран",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (call.phase != CallUiPhase.INCOMING_RINGING) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (isScreenSharing) Color(0xFF22C55E) else Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .clickable {
                                if (isScreenSharing) {
                                    onStopScreenShare()
                                } else {
                                    val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                                    if (mpm != null) {
                                        screenShareLauncher.launch(mpm.createScreenCaptureIntent())
                                    }
                                }
                            }
                            .testTag("call_screen_share_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isScreenSharing) Icons.Rounded.StopScreenShare else Icons.Rounded.ScreenShare,
                                contentDescription = "Демонстрация экрана",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isScreenSharing) "Стоп экран" else "Экран",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (isNoiseSuppressionEnabled) primaryColor.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .clickable { onToggleNoiseSuppression(!isNoiseSuppressionEnabled) }
                            .testTag("call_noise_suppression_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = "Шумоподавление",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isNoiseSuppressionEnabled) "Шумодав: Вкл" else "Шумодав: Выкл",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Glassmorphic floating control dock
            Surface(
                shape = RoundedCornerShape(34.dp),
                color = Color.White.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (call.phase == CallUiPhase.INCOMING_RINGING) {
                        CallCircleButton(
                            icon = Icons.Rounded.CallEnd,
                            label = strings.declineCall,
                            containerColor = Color(0xFFE53935),
                            contentColor = Color.White,
                            buttonSize = 64,
                            onClick = { onHangup(call.callId, 0, call.isVideo) }
                        )
                        CallCircleButton(
                            icon = Icons.Rounded.Call,
                            label = strings.acceptCall,
                            containerColor = Color(0xFF2CC46C),
                            contentColor = Color.White,
                            buttonSize = 64,
                            onClick = {
                                val reqs = mutableListOf<String>()
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                                    reqs.add(Manifest.permission.RECORD_AUDIO)
                                }
                                if (call.isVideo && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                                    reqs.add(Manifest.permission.CAMERA)
                                }
                                if (reqs.isEmpty()) onAccept(call.callId)
                                else permsLauncher.launch(reqs.toTypedArray())
                            }
                        )
                    } else {
                        CallCircleButton(
                            icon = if (micMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            label = strings.muteMic,
                            containerColor = if (micMuted) Color.White else Color.White.copy(alpha = 0.16f),
                            contentColor = if (micMuted) Color(0xFF141820) else Color.White,
                            onClick = {
                                micMuted = !micMuted
                                onToggleMicMuted(micMuted)
                            }
                        )
                        CallCircleButton(
                            icon = if (videoEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                            label = strings.videoLabel,
                            containerColor = if (videoEnabled) Color.White else Color.White.copy(alpha = 0.16f),
                            contentColor = if (videoEnabled) Color(0xFF141820) else Color.White,
                            onClick = {
                                val next = !videoEnabled
                                if (next && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                                    videoEnabled = true
                                    permsLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                                } else {
                                    videoEnabled = next
                                    onToggleVideo(next)
                                }
                            }
                        )
                        if (videoEnabled) {
                            CallCircleButton(
                                icon = Icons.Rounded.Cameraswitch,
                                label = "Камера",
                                containerColor = Color.White.copy(alpha = 0.16f),
                                contentColor = Color.White,
                                onClick = onSwitchCamera
                            )
                        }
                        CallCircleButton(
                            icon = Icons.AutoMirrored.Rounded.VolumeUp,
                            label = strings.speakerOn,
                            containerColor = if (speakerOn) Color.White else Color.White.copy(alpha = 0.16f),
                            contentColor = if (speakerOn) Color(0xFF141820) else Color.White,
                            onClick = { speakerOn = !speakerOn }
                        )
                        CallCircleButton(
                            icon = Icons.Rounded.CallEnd,
                            label = strings.endCall,
                            containerColor = Color(0xFFE53935),
                            contentColor = Color.White,
                            onClick = { onHangup(call.callId, elapsedSec, call.isVideo || videoEnabled) }
                        )
                    }
                }
            }
        }

        if (showE2eDialog && call.emojis.isNotEmpty()) {
            AlertDialog(
                onDismissRequest = { showE2eDialog = false },
                title = { Text("Сквозное шифрование", fontWeight = FontWeight.Bold) },
                text = {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = call.emojis.joinToString(" "),
                            fontSize = 32.sp,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Если эти 4 эмодзи совпадают на экране ${call.peerName}, ваш звонок защищён сквозным шифрованием на 100%.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = { showE2eDialog = false }) { Text(strings.close) }
                }
            )
        }
        }
    } // End Dialog
}

@Composable
private fun CallCircleButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    buttonSize: Int = 56,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = CircleShape,
            color = containerColor,
            modifier = Modifier
                .size(buttonSize.dp)
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .clickable(onClick = onClick)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = contentColor, modifier = Modifier.size(25.dp))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.84f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
