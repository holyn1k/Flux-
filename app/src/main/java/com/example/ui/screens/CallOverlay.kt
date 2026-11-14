package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.data.ActiveCallUi
import com.example.data.CallUiPhase
import com.example.data.TdLibMappers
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
    eglContext: EglBase.Context? = null,
    onAttachVideoSinks: (local: VideoSink?, remote: VideoSink?) -> Unit = { _, _ -> },
    onToggleMicMuted: (Boolean) -> Unit = {},
    onToggleVideo: (Boolean) -> Unit = {},
    onSwitchCamera: () -> Unit = {},
    onAccept: (Int) -> Unit,
    onHangup: (Int, Int, Boolean) -> Unit,
    onRateCall: (Int, Int, String) -> Unit,
    onDismissEnded: () -> Unit
) {
    val context = LocalContext.current
    val fluxColors = LocalFluxColors.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var minimized by remember(call.callId) { mutableStateOf(false) }
    var micMuted by remember(call.callId) { mutableStateOf(false) }
    var speakerOn by remember(call.callId) { mutableStateOf(call.isVideo) }
    var videoEnabled by remember(call.callId) { mutableStateOf(call.isVideo) }
    var elapsedSec by remember(call.callId) { mutableIntStateOf(0) }

    val permsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micOk && call.phase == CallUiPhase.INCOMING_RINGING) {
            onAccept(call.callId)
        }
        val camOk = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (camOk && videoEnabled) {
            onToggleVideo(true)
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

    LaunchedEffect(call.phase, call.connectedAtMillis) {
        if (call.phase == CallUiPhase.ACTIVE && call.connectedAtMillis > 0L) {
            while (true) {
                elapsedSec = ((System.currentTimeMillis() - call.connectedAtMillis) / 1000L).toInt().coerceAtLeast(0)
                delay(1000)
            }
        }
    }

    DisposableEffect(call.callId, micMuted, speakerOn) {
        val prevMode = audioManager.mode
        val prevSpeaker = audioManager.isSpeakerphoneOn
        val prevMute = audioManager.isMicrophoneMute
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isMicrophoneMute = micMuted
            audioManager.isSpeakerphoneOn = speakerOn
        }
        onDispose {
            runCatching {
                audioManager.isMicrophoneMute = prevMute
                audioManager.isSpeakerphoneOn = prevSpeaker
                audioManager.mode = prevMode
            }
        }
    }

    val statusText = when (call.phase) {
        CallUiPhase.INCOMING_RINGING -> strings.incomingCall
        CallUiPhase.OUTGOING_RINGING -> strings.outgoingCall
        CallUiPhase.EXCHANGING_KEYS -> strings.exchangingKeys
        CallUiPhase.ACTIVE -> buildString {
            append(TdLibMappers.formatDuration(elapsedSec))
            if (isMediaConnected) append(" • WebRTC")
        }
        CallUiPhase.HANGING_UP, CallUiPhase.ENDED -> strings.callEnded
        CallUiPhase.ERROR -> call.errorText ?: strings.callEnded
    }

    if (call.phase == CallUiPhase.ENDED && call.needRating) {
        var stars by remember { mutableIntStateOf(5) }
        var comment by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismissEnded,
            title = { Text(strings.rateCallTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..5).forEach { s ->
                            IconButton(onClick = { stars = s }) {
                                Icon(
                                    imageVector = if (s <= stars) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "$s stars",
                                    tint = Color(0xFFFFB300),
                                    modifier = Modifier.size(32.dp)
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
        Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(18.dp),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clickable { minimized = false }
                .testTag("minimized_call_bar")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.Call, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                    Column {
                        Text(
                            text = call.peerName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${strings.returnToCall} • $statusText",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                    }
                }
                IconButton(
                    onClick = { onHangup(call.callId, elapsedSec, call.isVideo) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Rounded.CallEnd, contentDescription = strings.endCall, tint = Color.White)
                }
            }
        }
        return
    }

    val pulseTransition = rememberInfiniteTransition(label = "call_pulse")
    val ringScale by pulseTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "ring_scale"
    )

    BackHandler(enabled = !minimized) {
        minimized = true
    }

    val remoteRenderer = remember(call.callId, eglContext) {
        if (eglContext != null) {
            runCatching {
                SurfaceViewRenderer(context).apply {
                    init(eglContext, null)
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
                    setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                    setZOrderMediaOverlay(true)
                    setMirror(true)
                }
            }.getOrNull()
        } else null
    }

    DisposableEffect(remoteRenderer, localRenderer) {
        if (call.isVideo || videoEnabled) {
            onAttachVideoSinks(localRenderer, remoteRenderer)
        }
        onDispose {
            onAttachVideoSinks(null, null)
            runCatching { localRenderer?.release() }
            runCatching { remoteRenderer?.release() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        fluxColors.stripeMint,
                        MaterialTheme.colorScheme.surface,
                        fluxColors.stripeLavender
                    )
                )
            )
            .testTag("call_overlay")
    ) {
        if (hasRemoteVideo && remoteRenderer != null) {
            AndroidView(
                factory = { remoteRenderer },
                modifier = Modifier.fillMaxSize()
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp)
        ) {
            IconButton(
                onClick = { minimized = true },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = strings.minimizeCall)
            }

            if (call.emojis.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Text(
                        text = call.emojis.joinToString(" "),
                        fontSize = 20.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            if (!hasRemoteVideo) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (call.phase != CallUiPhase.ACTIVE) {
                            Box(
                                modifier = Modifier
                                    .size(144.dp)
                                    .scale(ringScale)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                            )
                        }
                        FluxAvatar(
                            title = call.peerName,
                            localPath = call.peerAvatarPath,
                            size = 116.dp
                        )
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    Text(
                        text = call.peerName,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = call.peerName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            if (videoEnabled && localRenderer != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 52.dp)
                        .size(width = 104.dp, height = 148.dp)
                ) {
                    AndroidView(
                        factory = { localRenderer },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (call.phase == CallUiPhase.INCOMING_RINGING) {
                    CallCircleButton(
                        icon = Icons.Rounded.CallEnd,
                        label = strings.declineCall,
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = Color.White,
                        onClick = { onHangup(call.callId, 0, call.isVideo) }
                    )
                    CallCircleButton(
                        icon = Icons.Rounded.Call,
                        label = strings.acceptCall,
                        containerColor = Color(0xFF2E7D32),
                        contentColor = Color.White,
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
                        containerColor = if (micMuted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (micMuted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        onClick = {
                            micMuted = !micMuted
                            onToggleMicMuted(micMuted)
                        }
                    )
                    CallCircleButton(
                        icon = if (videoEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                        label = strings.videoLabel,
                        containerColor = if (videoEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (videoEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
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
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            onClick = onSwitchCamera
                        )
                    }
                    CallCircleButton(
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        label = strings.speakerOn,
                        containerColor = if (speakerOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (speakerOn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        onClick = { speakerOn = !speakerOn }
                    )
                    CallCircleButton(
                        icon = Icons.Rounded.CallEnd,
                        label = strings.endCall,
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = Color.White,
                        onClick = { onHangup(call.callId, elapsedSec, call.isVideo || videoEnabled) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CallCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = CircleShape,
            color = containerColor,
            modifier = Modifier
                .size(56.dp)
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
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
