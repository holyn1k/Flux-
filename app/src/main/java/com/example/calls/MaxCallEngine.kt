package com.example.calls

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjection
import androidx.core.content.ContextCompat
import com.example.notifications.MaxBackgroundService
import com.flux.shared.max.MaxActiveCall
import com.flux.shared.max.MaxCallPhase
import com.flux.shared.max.MaxCallSignal
import com.flux.shared.max.MaxClientEngine
import com.flux.shared.max.MaxIceCandidateDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.CapturerObserver
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.ScreenCapturerAndroid
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.TextureBufferImpl
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.Executors

data class MaxMediaState(
    val isMediaConnected: Boolean = false,
    val hasLocalVideo: Boolean = false,
    val hasRemoteVideo: Boolean = false,
    val isScreenSharing: Boolean = false,
    val isNoiseSuppressionEnabled: Boolean = true,
    val isFrontCamera: Boolean = true,
    val transportStatus: String = ""
)

/**
 * Real WebRTC audio/video engine for MAX / Flux calls.
 * - Executes all native WebRTC factory/peer setup off the Main thread (zero UI freeze).
 * - Compacts SDP so Offer/Answer always fits inside MAX messaging limits.
 * - Batches ICE candidates into ICE_BATCH frames to prevent MAX rate-limit drops.
 * - Configures reachable STUN + OpenRelay TURN (UDP/TCP/TLS 443) for mobile 4G/5G NATs.
 * - Handles deferred mic permission grants and automatic ICE restart on failure.
 */
class MaxCallEngine(
    private val context: Context,
    private val maxEngine: MaxClientEngine
) {
    private val callExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "flux-webrtc-engine").apply { isDaemon = true }
    }
    private val callDispatcher = callExecutor.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + callDispatcher)

    private val _mediaState = MutableStateFlow(MaxMediaState())
    val mediaState: StateFlow<MaxMediaState> = _mediaState.asStateFlow()

    val eglBase: EglBase? by lazy {
        runCatching { EglBase.create() }.getOrNull()
    }

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var audioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var videoTrack: VideoTrack? = null
    private var remoteVideoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    @Volatile
    private var isFrontCameraFacing: Boolean = true
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var screenCapturer: ScreenCapturerAndroid? = null
    private var screenTextureHelper: SurfaceTextureHelper? = null
    private var screenVideoSource: VideoSource? = null
    private var screenVideoTrack: VideoTrack? = null
    private var resumeCameraAfterScreenShare: Boolean = false
    private var localSink: VideoSink? = null
    private var remoteSink: VideoSink? = null

    private var activeCallId: String = ""
    private var activePeerUserId: Long = 0L
    private var activeIsVideo: Boolean = false
    private var activeIsOutgoing: Boolean = false
    private var micMutedState: Boolean = false
    private var noiseSuppressionState: Boolean = true
    private var remoteVideoExplicitlyOff: Boolean = false
    @Volatile
    private var lastRemoteFrameAtMs: Long = 0L
    private var remoteFrameWatchJob: Job? = null
    private var localDescriptionSet: Boolean = false
    private var remoteDescriptionSet: Boolean = false
    private var answeredIncomingOffer: Boolean = false
    private var iceRestartAttempted: Boolean = false
    private var pendingRemoteAnswerSdp: String? = null
    private val pendingRemoteIce = mutableListOf<IceCandidate>()
    private val outgoingIceBuffer = mutableListOf<MaxIceCandidateDto>()
    private var iceFlushJob: Job? = null

    private val remoteFrameProbeSink = VideoSink { frame ->
        if (frame.rotatedWidth > 0 && frame.rotatedHeight > 0) {
            lastRemoteFrameAtMs = System.currentTimeMillis()
            if (!remoteVideoExplicitlyOff && !_mediaState.value.hasRemoteVideo) {
                _mediaState.update { it.copy(hasRemoteVideo = true) }
            }
            runCatching { remoteSink?.onFrame(frame) }
        }
    }

    init {
        scope.launch {
            maxEngine.callSignals.collect { signal ->
                handleIncomingSignal(signal)
            }
        }
    }

    fun onCallStateUpdated(call: MaxActiveCall?) {
        scope.launch {
            handleCallStateUpdatedInternal(call)
        }
    }

    private fun handleCallStateUpdatedInternal(call: MaxActiveCall?) {
        if (call == null || call.phase == MaxCallPhase.ENDED) {
            val err = call?.errorMessage
            teardownInternal()
            if (!err.isNullOrBlank()) {
                _mediaState.value = MaxMediaState(isMediaConnected = false, transportStatus = err)
            }
            return
        }

        val isNewCall = activeCallId != call.callId
        if (isNewCall) {
            teardownInternal()
            activeCallId = call.callId
            activePeerUserId = call.peerUserId
            activeIsVideo = call.isVideo
            activeIsOutgoing = call.isOutgoing
            remoteVideoExplicitlyOff = !call.isVideo && !call.remoteVideoEnabled
            startRemoteFrameWatchdog()
        } else {
            activePeerUserId = call.peerUserId
            activeIsVideo = activeIsVideo || call.isVideo
            if (call.remoteVideoEnabled) {
                remoteVideoExplicitlyOff = false
            } else if (!call.isVideo || _mediaState.value.hasRemoteVideo) {
                // If peer explicitly turned video OFF via ws2 media-settings-changed, hide black surface immediately
                val stale = (System.currentTimeMillis() - lastRemoteFrameAtMs) > 1_200L
                if (stale) {
                    remoteVideoExplicitlyOff = true
                    _mediaState.update { it.copy(hasRemoteVideo = false) }
                }
            }
        }

        // For outgoing calls, wait until MAX ws2 delivers `connection` (ICE/TURN + peer callsUserId)
        // and `accepted-call` (phase == CONNECTING + responderDeviceIdx) before sending the WebRTC offer.
        if (call.isOutgoing && peerConnection == null &&
            call.endpointUrl.isNotBlank() &&
            (call.phase == MaxCallPhase.CONNECTING || call.phase == MaxCallPhase.ACTIVE)
        ) {
            preparePeerConnection(call)
        }

        if (!call.isOutgoing && call.phase == MaxCallPhase.CONNECTING && !answeredIncomingOffer) {
            if (peerConnection == null) {
                preparePeerConnection(call)
            }
            val offer = maxEngine.consumePendingOffer(call.callId)
            if (offer != null && offer.sdp.isNotBlank()) {
                answeredIncomingOffer = true
                applyRemoteOfferAndAnswer(call, offer)
            }
        }

        _mediaState.update { current ->
            when (call.phase) {
                MaxCallPhase.ACTIVE -> current.copy(
                    isMediaConnected = true,
                    transportStatus = if (call.isVideo) "MAX Video HD" else "MAX Voice HD"
                )
                MaxCallPhase.OUTGOING_RINGING -> current.copy(
                    isMediaConnected = false,
                    transportStatus = when {
                        !call.errorMessage.isNullOrBlank() -> call.errorMessage!!
                        current.transportStatus.startsWith("Ошибка") -> current.transportStatus
                        call.endpointUrl.isBlank() -> "Подключение к серверу MAX…"
                        else -> "Вызов…"
                    }
                )
                MaxCallPhase.INCOMING_RINGING -> current.copy(
                    isMediaConnected = false,
                    transportStatus = "Входящий…"
                )
                MaxCallPhase.CONNECTING -> current.copy(
                    isMediaConnected = false,
                    transportStatus = if (current.transportStatus.startsWith("Ошибка")) current.transportStatus else "Соединение (ICE)…"
                )
                MaxCallPhase.ENDED -> current.copy(isMediaConnected = false, transportStatus = call.errorMessage.orEmpty())
            }
        }
    }

    /**
     * Called right after RECORD_AUDIO / CAMERA runtime permissions are granted in CallOverlay.
     * Ensures the audio track is attached if the PeerConnection was created before permission grant.
     */
    fun onPermissionsGranted() {
        scope.launch {
            val pc = peerConnection ?: return@launch
            val curCall = maxEngine.activeCall.value ?: return@launch
            if (curCall.callId != activeCallId || curCall.phase == MaxCallPhase.ENDED) return@launch

            if (audioTrack == null &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            ) {
                attachLocalAudioTrack(pc)
                if (activeIsOutgoing && !remoteDescriptionSet) {
                    createAndSendOffer(pc, curCall, iceRestart = false)
                }
            }
            if (activeIsVideo && videoTrack == null &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            ) {
                startVideoCaptureInternal()
                if (videoTrack != null && localDescriptionSet) {
                    createAndSendOffer(pc, curCall.copy(isVideo = true), iceRestart = false)
                }
            }
        }
    }

    private fun handleIncomingSignal(signal: MaxCallSignal) {
        if (signal.callId.isBlank()) return
        if (activeCallId.isNotBlank() && signal.callId != activeCallId) return

        when (signal.kind.uppercase()) {
            "OFFER" -> {
                val curCall = maxEngine.activeCall.value
                val wantsVideo = (curCall?.isVideo == true) || signal.isVideo || activeIsVideo ||
                    signal.sdp.contains("m=video")
                if (curCall != null && curCall.callId == signal.callId && !curCall.isOutgoing &&
                    curCall.phase == MaxCallPhase.CONNECTING && !answeredIncomingOffer && signal.sdp.isNotBlank()
                ) {
                    if (peerConnection == null) {
                        preparePeerConnection(curCall)
                    }
                    answeredIncomingOffer = true
                    maxEngine.consumePendingOffer(signal.callId)
                    applyRemoteOfferAndAnswer(curCall.copy(isVideo = wantsVideo), signal)
                } else if (curCall != null && curCall.callId == signal.callId &&
                    (curCall.phase == MaxCallPhase.ACTIVE || curCall.phase == MaxCallPhase.CONNECTING) &&
                    signal.sdp.isNotBlank() && peerConnection != null
                ) {
                    // Handle remote renegotiation (e.g. peer turned camera ON mid-call) or ICE restart re-offer
                    applyRemoteOfferAndAnswer(curCall.copy(isVideo = wantsVideo), signal)
                }
            }
            "ANSWER" -> {
                if (signal.sdp.isBlank()) return
                val pc = peerConnection
                if (pc == null || !localDescriptionSet) {
                    pendingRemoteAnswerSdp = signal.sdp
                    return
                }
                applyRemoteAnswer(pc, signal.sdp)
            }
            "ICE" -> {
                if (signal.iceCandidate.isBlank()) return
                addOrQueueRemoteIce(
                    IceCandidate(
                        signal.iceSdpMid,
                        signal.iceSdpMLineIndex,
                        signal.iceCandidate
                    )
                )
            }
            "ICE_BATCH" -> {
                signal.iceBatch.forEach { ice ->
                    if (ice.candidate.isNotBlank()) {
                        addOrQueueRemoteIce(IceCandidate(ice.sdpMid, ice.sdpMLineIndex, ice.candidate))
                    }
                }
            }
            "HANGUP" -> {
                if (signal.callId == activeCallId) {
                    teardownInternal()
                }
            }
        }
    }

    private fun addOrQueueRemoteIce(candidate: IceCandidate) {
        val pc = peerConnection
        if (pc != null && remoteDescriptionSet) {
            runCatching { pc.addIceCandidate(candidate) }
        } else {
            pendingRemoteIce.add(candidate)
        }
    }

    private fun applyRemoteAnswer(pc: PeerConnection, answerSdp: String) {
        val remoteSdp = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(object : SdpObserver {
            override fun onCreateSuccess(p0: SessionDescription?) {}
            override fun onSetSuccess() {
                scope.launch {
                    remoteDescriptionSet = true
                    flushPendingIceCandidates(pc)
                    _mediaState.update {
                        if (!it.isMediaConnected) it.copy(transportStatus = "Соединение (ICE)…") else it
                    }
                }
            }
            override fun onCreateFailure(p0: String?) {}
            override fun onSetFailure(err: String?) {
                scope.launch {
                    _mediaState.update { it.copy(transportStatus = "Ошибка SDP: ${err.orEmpty().take(36)}") }
                }
            }
        }, remoteSdp)
    }

    private fun applyRemoteOfferAndAnswer(call: MaxActiveCall, offer: MaxCallSignal) {
        val pc = peerConnection ?: return
        val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, offer.sdp)
        pc.setRemoteDescription(object : SdpObserver {
            override fun onCreateSuccess(p0: SessionDescription?) {}
            override fun onSetSuccess() {
                scope.launch {
                    remoteDescriptionSet = true
                    flushPendingIceCandidates(pc)
                    val offerHasVideo = offer.sdp.contains("m=video")
                    val wantVideo = call.isVideo || activeIsVideo || offerHasVideo
                    val constraints = MediaConstraints().apply {
                        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (wantVideo) "true" else "false"))
                    }
                    pc.createAnswer(object : SdpObserver {
                        override fun onCreateSuccess(answerSdp: SessionDescription?) {
                            if (answerSdp == null) return
                            pc.setLocalDescription(object : SdpObserver {
                                override fun onCreateSuccess(p0: SessionDescription?) {}
                                override fun onSetSuccess() {
                                    scope.launch {
                                        localDescriptionSet = true
                                        val myId = maxEngine.currentUser.value?.id ?: 0L
                                        maxEngine.sendCallSignal(
                                            peerUserId = call.peerUserId,
                                            signal = MaxCallSignal(
                                                callId = call.callId,
                                                fromUserId = myId,
                                                kind = "ANSWER",
                                                isVideo = wantVideo,
                                                sdp = answerSdp.description
                                            )
                                        )
                                        _mediaState.update { it.copy(transportStatus = "Подключение аудио…") }
                                    }
                                }
                                override fun onCreateFailure(p0: String?) {}
                                override fun onSetFailure(err: String?) {
                                    scope.launch {
                                        _mediaState.update { it.copy(transportStatus = "Ошибка ответа: ${err.orEmpty().take(36)}") }
                                    }
                                }
                            }, answerSdp)
                        }
                        override fun onSetSuccess() {}
                        override fun onCreateFailure(err: String?) {
                            scope.launch {
                                _mediaState.update { it.copy(transportStatus = "Ошибка создания ответа") }
                            }
                        }
                        override fun onSetFailure(p0: String?) {}
                    }, constraints)
                }
            }
            override fun onCreateFailure(p0: String?) {}
            override fun onSetFailure(err: String?) {
                scope.launch {
                    _mediaState.update { it.copy(transportStatus = "Ошибка входящего SDP") }
                }
            }
        }, remoteOffer)
    }

    private fun flushPendingIceCandidates(pc: PeerConnection) {
        val copy = pendingRemoteIce.toList()
        pendingRemoteIce.clear()
        copy.forEach { candidate ->
            runCatching { pc.addIceCandidate(candidate) }
        }
    }

    private fun queueOutgoingIceCandidate(
        callId: String,
        peerUserId: Long,
        isVideo: Boolean,
        candidate: IceCandidate
    ) {
        outgoingIceBuffer.add(
            MaxIceCandidateDto(
                candidate = candidate.sdp,
                sdpMid = candidate.sdpMid.orEmpty(),
                sdpMLineIndex = candidate.sdpMLineIndex
            )
        )
        if (outgoingIceBuffer.size >= 10) {
            flushOutgoingIceBatch(callId, peerUserId, isVideo)
            return
        }
        if (iceFlushJob?.isActive != true) {
            iceFlushJob = scope.launch {
                delay(450L)
                flushOutgoingIceBatch(callId, peerUserId, isVideo)
            }
        }
    }

    private fun flushOutgoingIceBatch(callId: String, peerUserId: Long, isVideo: Boolean) {
        iceFlushJob?.cancel()
        iceFlushJob = null
        if (outgoingIceBuffer.isEmpty() || activeCallId != callId || peerUserId == 0L) return
        val batch = outgoingIceBuffer.toList()
        outgoingIceBuffer.clear()
        val myId = maxEngine.currentUser.value?.id ?: 0L
        maxEngine.sendCallSignal(
            peerUserId = peerUserId,
            signal = MaxCallSignal(
                callId = callId,
                fromUserId = myId,
                kind = "ICE_BATCH",
                isVideo = isVideo,
                iceBatch = batch
            )
        )
    }

    private fun ensureFactory(): PeerConnectionFactory? {
        if (factory != null) return factory
        return runCatching {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions()
            )
            val audioModule = JavaAudioDeviceModule.builder(context.applicationContext)
                .setUseHardwareAcousticEchoCanceler(true)
                .setUseHardwareNoiseSuppressor(true)
                .createAudioDeviceModule()
            val eglCtx = eglBase?.eglBaseContext
            PeerConnectionFactory.builder()
                .setAudioDeviceModule(audioModule)
                .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglCtx, true, true))
                .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglCtx))
                .createPeerConnectionFactory()
        }.getOrNull().also { factory = it }
    }

    private fun createAudioConstraints(noiseSuppression: Boolean): MediaConstraints {
        val flag = if (noiseSuppression) "true" else "false"
        return MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", flag))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", flag))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression2", flag))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", flag))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", flag))
        }
    }

    private fun attachLocalAudioTrack(pc: PeerConnection) {
        if (audioTrack != null) return
        val pcf = factory ?: return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        audioSource = pcf.createAudioSource(createAudioConstraints(noiseSuppressionState))
        audioTrack = pcf.createAudioTrack("ARDAMSa0", audioSource)
        audioTrack?.setEnabled(!micMutedState)
        pc.addTrack(audioTrack, listOf("ARDAMS"))
    }

    fun setNoiseSuppressionEnabled(enabled: Boolean) {
        scope.launch {
            noiseSuppressionState = enabled
            _mediaState.update { it.copy(isNoiseSuppressionEnabled = enabled) }
            val pc = peerConnection ?: return@launch
            val pcf = factory ?: return@launch
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                return@launch
            }
            runCatching {
                val oldTrack = audioTrack
                val oldSource = audioSource
                val newSource = pcf.createAudioSource(createAudioConstraints(enabled))
                val newTrack = pcf.createAudioTrack("ARDAMSa_${System.currentTimeMillis()}", newSource)
                newTrack.setEnabled(!micMutedState)
                val audioTransceiver = pc.transceivers.firstOrNull {
                    it.mediaType == org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO
                }
                if (audioTransceiver != null) {
                    audioTransceiver.sender.setTrack(newTrack, false)
                } else {
                    pc.addTrack(newTrack, listOf("ARDAMS"))
                }
                audioSource = newSource
                audioTrack = newTrack
                runCatching { oldTrack?.dispose() }
                runCatching { oldSource?.dispose() }
            }
        }
    }

    private fun buildIceServers(call: MaxActiveCall): List<PeerConnection.IceServer> {
        val dynamicServers = call.iceServers.mapNotNull { cfg ->
            if (cfg.urls.isEmpty()) return@mapNotNull null
            runCatching {
                val builder = PeerConnection.IceServer.builder(cfg.urls)
                if (cfg.username.isNotBlank()) builder.setUsername(cfg.username)
                if (cfg.credential.isNotBlank()) builder.setPassword(cfg.credential)
                builder.createIceServer()
            }.getOrNull()
        }
        val fallbackServers = listOf(
            // Reachable Russian & global STUN servers
            PeerConnection.IceServer.builder("stun:stun.oneme.ru:3478").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.sipnet.ru:3478").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer(),
            // Public TURN relay servers (UDP 80 + TCP 80 + TCP/TLS 443 for mobile symmetric NAT traversal)
            PeerConnection.IceServer.builder("turn:openrelay.metered.ca:80")
                .setUsername("openrelayproject")
                .setPassword("openrelayproject")
                .createIceServer(),
            PeerConnection.IceServer.builder("turn:openrelay.metered.ca:443")
                .setUsername("openrelayproject")
                .setPassword("openrelayproject")
                .createIceServer(),
            PeerConnection.IceServer.builder("turn:openrelay.metered.ca:443?transport=tcp")
                .setUsername("openrelayproject")
                .setPassword("openrelayproject")
                .createIceServer(),
            PeerConnection.IceServer.builder("turns:openrelay.metered.ca:443?transport=tcp")
                .setUsername("openrelayproject")
                .setPassword("openrelayproject")
                .createIceServer()
        )
        return dynamicServers + fallbackServers
    }

    private fun preparePeerConnection(call: MaxActiveCall) {
        val pcf = ensureFactory() ?: run {
            _mediaState.update { it.copy(transportStatus = "Ошибка WebRTC модуля") }
            return
        }
        val rtcConfig = PeerConnection.RTCConfiguration(buildIceServers(call)).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            iceTransportsType = PeerConnection.IceTransportsType.ALL
            tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            iceCandidatePoolSize = 2
        }

        val callIdSnapshot = call.callId
        val peerIdSnapshot = call.peerUserId
        val isVideoSnapshot = call.isVideo

        val pc = pcf.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                scope.launch {
                    if (activeCallId != callIdSnapshot) return@launch
                    when (newState) {
                        PeerConnection.IceConnectionState.CONNECTED,
                        PeerConnection.IceConnectionState.COMPLETED -> {
                            iceRestartAttempted = false
                            maxEngine.markCallActiveLocal()
                            _mediaState.update {
                                it.copy(
                                    isMediaConnected = true,
                                    transportStatus = if (activeIsVideo) "Flux Video HD" else "Flux Voice HD"
                                )
                            }
                        }
                        PeerConnection.IceConnectionState.CHECKING -> {
                            _mediaState.update { it.copy(transportStatus = "Подключение (ICE)…") }
                        }
                        PeerConnection.IceConnectionState.DISCONNECTED -> {
                            _mediaState.update {
                                it.copy(isMediaConnected = false, transportStatus = "Переподключение…")
                            }
                        }
                        PeerConnection.IceConnectionState.FAILED -> {
                            if (activeIsOutgoing && !iceRestartAttempted) {
                                iceRestartAttempted = true
                                _mediaState.update {
                                    it.copy(isMediaConnected = false, transportStatus = "Повтор ICE…")
                                }
                                val currentCall = maxEngine.activeCall.value
                                val curPc = peerConnection
                                if (currentCall != null && curPc != null) {
                                    createAndSendOffer(curPc, currentCall, iceRestart = true)
                                }
                            } else {
                                _mediaState.update {
                                    it.copy(isMediaConnected = false, transportStatus = "Ошибка сети (NAT/VPN)")
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is VideoTrack) {
                    scope.launch {
                        remoteVideoTrack = track
                        track.setEnabled(true)
                        remoteSink?.let { sink -> runCatching { track.addSink(sink) } }
                        _mediaState.update { it.copy(hasRemoteVideo = true) }
                    }
                }
            }

            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null || peerIdSnapshot == 0L) return
                scope.launch {
                    if (activeCallId != callIdSnapshot) return@launch
                    queueOutgoingIceCandidate(callIdSnapshot, peerIdSnapshot, isVideoSnapshot || activeIsVideo, candidate)
                }
            }

            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {
                if (state == PeerConnection.IceGatheringState.COMPLETE) {
                    scope.launch {
                        if (activeCallId == callIdSnapshot) {
                            flushOutgoingIceBatch(callIdSnapshot, peerIdSnapshot, isVideoSnapshot || activeIsVideo)
                        }
                    }
                }
            }

            override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
            override fun onIceConnectionReceivingChange(p0: Boolean) {}
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {
                val vTrack = stream?.videoTracks?.firstOrNull() ?: return
                scope.launch {
                    attachRemoteVideoTrackInternal(vTrack)
                }
            }
            override fun onRemoveStream(p0: MediaStream?) {}
            override fun onDataChannel(p0: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    scope.launch {
                        attachRemoteVideoTrackInternal(track)
                    }
                }
            }
        }) ?: return

        peerConnection = pc
        attachLocalAudioTrack(pc)

        if (call.isVideo) {
            startVideoCaptureInternal()
        }

        if (call.isOutgoing) {
            createAndSendOffer(pc, call, iceRestart = false)
        }
    }

    private fun attachRemoteVideoTrackInternal(track: VideoTrack) {
        if (remoteVideoTrack !== track) {
            runCatching { remoteVideoTrack?.removeSink(remoteFrameProbeSink) }
            remoteVideoTrack = track
        }
        track.setEnabled(true)
        remoteVideoExplicitlyOff = false
        runCatching { track.removeSink(remoteFrameProbeSink) }
        runCatching { track.addSink(remoteFrameProbeSink) }
        // Do NOT set hasRemoteVideo = true here: wait for actual non-empty frames via remoteFrameProbeSink
        // so audio-only calls or camera-off peers NEVER show a black video surface!
    }

    private fun startRemoteFrameWatchdog() {
        remoteFrameWatchJob?.cancel()
        remoteFrameWatchJob = scope.launch {
            while (activeCallId.isNotEmpty()) {
                delay(1_000L)
                if (_mediaState.value.hasRemoteVideo) {
                    val elapsed = System.currentTimeMillis() - lastRemoteFrameAtMs
                    val peerSignaledOff = maxEngine.activeCall.value?.remoteVideoEnabled == false
                    if (elapsed > 2_500L || (peerSignaledOff && elapsed > 1_000L)) {
                        _mediaState.update { it.copy(hasRemoteVideo = false) }
                    }
                }
            }
        }
    }

    private fun createAndSendOffer(pc: PeerConnection, call: MaxActiveCall, iceRestart: Boolean) {
        val wantVideo = call.isVideo || activeIsVideo || videoTrack != null
        val offerConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (wantVideo) "true" else "false"))
            if (iceRestart) {
                mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
            }
        }
        pc.createOffer(object : SdpObserver {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                if (sdp == null) return
                pc.setLocalDescription(object : SdpObserver {
                    override fun onCreateSuccess(p0: SessionDescription?) {}
                    override fun onSetSuccess() {
                        scope.launch {
                            localDescriptionSet = true
                            val me = maxEngine.currentUser.value
                            maxEngine.sendCallSignal(
                                peerUserId = call.peerUserId,
                                signal = MaxCallSignal(
                                    callId = call.callId,
                                    fromUserId = me?.id ?: 0L,
                                    kind = "OFFER",
                                    isVideo = wantVideo,
                                    sdp = sdp.description,
                                    callerName = me?.fullName.orEmpty()
                                )
                            )
                            val queuedAnswer = pendingRemoteAnswerSdp
                            if (queuedAnswer != null) {
                                pendingRemoteAnswerSdp = null
                                applyRemoteAnswer(pc, queuedAnswer)
                            }
                        }
                    }
                    override fun onCreateFailure(p0: String?) {}
                    override fun onSetFailure(err: String?) {
                        scope.launch {
                            _mediaState.update { it.copy(transportStatus = "Ошибка локального SDP") }
                        }
                    }
                }, sdp)
            }
            override fun onSetSuccess() {}
            override fun onCreateFailure(err: String?) {
                scope.launch {
                    _mediaState.update { it.copy(transportStatus = "Ошибка создания вызова") }
                }
            }
            override fun onSetFailure(p0: String?) {}
        }, offerConstraints)
    }

    /**
     * Strips verbose non-essential SDP lines (extmap/rtcp-fb bloat) if SDP exceeds 2600 chars
     * so the Offer/Answer always stays safely inside MAX message text limits while keeping
     * all DTLS fingerprints, ICE credentials, and Opus/VP8/H264 codecs intact.
     */
    private fun compactSdpForSignaling(rawSdp: String, isVideo: Boolean): String {
        val hasVideoMedia = isVideo || rawSdp.contains("m=video")
        if (rawSdp.length <= (if (hasVideoMedia) 4800 else 2800)) return rawSdp
        val lines = rawSdp.replace("\r\n", "\n").split("\n")
        val filtered = buildList {
            for (line in lines) {
                if (line.isBlank()) continue
                if (!hasVideoMedia && line.startsWith("a=extmap:")) continue
                if (line.startsWith("a=extmap-allow-mixed")) continue
                if (line.startsWith("a=rtcp-fb:") && !line.contains("nack") && !line.contains("transport-cc") && !line.contains("ccm fir")) continue
                add(line)
            }
        }
        return filtered.joinToString("\r\n") + "\r\n"
    }

    fun attachVideoSinks(local: VideoSink?, remote: VideoSink?) {
        scope.launch {
            val activeLocalTrack = screenVideoTrack ?: videoTrack
            localSink?.let { prev ->
                if (prev !== local) {
                    runCatching { videoTrack?.removeSink(prev) }
                    runCatching { screenVideoTrack?.removeSink(prev) }
                }
            }
            localSink = local
            remoteSink = remote
            local?.let { sink ->
                runCatching { activeLocalTrack?.removeSink(sink) }
                runCatching { activeLocalTrack?.addSink(sink) }
            }
            remoteVideoTrack?.let { rTrack ->
                runCatching { rTrack.removeSink(remoteFrameProbeSink) }
                runCatching { rTrack.addSink(remoteFrameProbeSink) }
            }
        }
    }

    fun setMicMuted(muted: Boolean) {
        scope.launch {
            micMutedState = muted
            runCatching { audioTrack?.setEnabled(!muted) }
            maxEngine.sendCallMediaSettings(
                isVideoEnabled = _mediaState.value.hasLocalVideo,
                isAudioEnabled = !muted
            )
        }
    }

    fun setVideoEnabled(enabled: Boolean) {
        scope.launch {
            if (enabled) {
                activeIsVideo = true
                val createdNewTrack = videoTrack == null
                if (createdNewTrack) {
                    startVideoCaptureInternal()
                } else {
                    runCatching { videoCapturer?.startCapture(640, 480, 24) }
                }
                val vTrack = videoTrack
                runCatching { vTrack?.setEnabled(true) }
                if (vTrack != null) {
                    bindVideoTrackToPeerConnection(vTrack)
                }
                localSink?.let { sink ->
                    runCatching { vTrack?.removeSink(sink) }
                    runCatching { vTrack?.addSink(sink) }
                }
                _mediaState.update { it.copy(hasLocalVideo = vTrack != null) }
                maxEngine.sendCallMediaSettings(isVideoEnabled = vTrack != null, isAudioEnabled = !micMutedState)
                // Always renegotiate SDP when enabling camera so remote peer receives our video m-line & SSRC
                val pc = peerConnection
                val curCall = maxEngine.activeCall.value
                if (vTrack != null && pc != null && curCall != null && localDescriptionSet) {
                    createAndSendOffer(pc, curCall.copy(isVideo = true), iceRestart = false)
                }
            } else {
                runCatching { videoTrack?.setEnabled(false) }
                runCatching {
                    peerConnection?.transceivers
                        ?.firstOrNull { it.mediaType == org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO }
                        ?.let { t ->
                            if (t.direction == RtpTransceiver.RtpTransceiverDirection.SEND_RECV) {
                                t.direction = RtpTransceiver.RtpTransceiverDirection.RECV_ONLY
                            } else if (t.direction == RtpTransceiver.RtpTransceiverDirection.SEND_ONLY) {
                                t.direction = RtpTransceiver.RtpTransceiverDirection.INACTIVE
                            }
                        }
                }
                _mediaState.update { it.copy(hasLocalVideo = false) }
                maxEngine.sendCallMediaSettings(isVideoEnabled = false, isAudioEnabled = !micMutedState)
            }
        }
    }

    fun switchCamera() {
        scope.launch {
            if (_mediaState.value.isScreenSharing) return@launch
            runCatching {
                videoCapturer?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
                    override fun onCameraSwitchDone(isFrontCamera: Boolean) {
                        isFrontCameraFacing = isFrontCamera
                        _mediaState.update { it.copy(isFrontCamera = isFrontCamera) }
                    }

                    override fun onCameraSwitchError(errorDescription: String?) {}
                })
            }
        }
    }

    fun startScreenShare(permissionResultData: Intent) {
        scope.launch {
            val pcf = factory ?: ensureFactory() ?: return@launch
            val eglCtx = eglBase?.eglBaseContext ?: return@launch
            MaxBackgroundService.setScreenSharingActive(context, true)
            delay(180L)
            stopScreenShareInternal(restoreCamera = false, notifySignal = false)

            resumeCameraAfterScreenShare = _mediaState.value.hasLocalVideo && videoTrack != null
            if (resumeCameraAfterScreenShare) {
                localSink?.let { sink -> runCatching { videoTrack?.removeSink(sink) } }
                runCatching { videoTrack?.setEnabled(false) }
                runCatching { videoCapturer?.stopCapture() }
            }

            val started = runCatching {
                val capturer = ScreenCapturerAndroid(
                    permissionResultData,
                    object : MediaProjection.Callback() {
                        override fun onStop() {
                            scope.launch {
                                stopScreenShareInternal(restoreCamera = resumeCameraAfterScreenShare, notifySignal = true)
                            }
                        }
                    }
                )
                val helper = SurfaceTextureHelper.create("MaxScreenCapture", eglCtx)
                val sSource = pcf.createVideoSource(true)
                capturer.initialize(helper, context.applicationContext, sSource.capturerObserver)
                capturer.startCapture(720, 1280, 15)

                val sTrack = pcf.createVideoTrack("ARDAMSscreen0", sSource)
                sTrack.setEnabled(true)
                localSink?.let { sink ->
                    runCatching { sTrack.removeSink(sink) }
                    runCatching { sTrack.addSink(sink) }
                }
                bindVideoTrackToPeerConnection(sTrack)

                screenCapturer = capturer
                screenTextureHelper = helper
                screenVideoSource = sSource
                screenVideoTrack = sTrack
                activeIsVideo = true
                true
            }.getOrDefault(false)

            if (!started) {
                MaxBackgroundService.setScreenSharingActive(context, false)
                _mediaState.update { it.copy(isScreenSharing = false, transportStatus = "Не удалось запустить показ экрана") }
                return@launch
            }

            _mediaState.update {
                it.copy(
                    isScreenSharing = true,
                    hasLocalVideo = true,
                    transportStatus = "Демонстрация экрана"
                )
            }
            maxEngine.sendCallMediaSettings(isVideoEnabled = true, isAudioEnabled = !micMutedState)
            val pc = peerConnection
            val curCall = maxEngine.activeCall.value
            if (pc != null && curCall != null && localDescriptionSet) {
                createAndSendOffer(pc, curCall.copy(isVideo = true), iceRestart = false)
            }
        }
    }

    fun stopScreenShare() {
        scope.launch {
            stopScreenShareInternal(restoreCamera = resumeCameraAfterScreenShare, notifySignal = true)
        }
    }

    private fun stopScreenShareInternal(restoreCamera: Boolean, notifySignal: Boolean) {
        val hadScreen = screenCapturer != null || screenVideoTrack != null || _mediaState.value.isScreenSharing
        localSink?.let { sink -> runCatching { screenVideoTrack?.removeSink(sink) } }
        runCatching { screenCapturer?.stopCapture() }
        runCatching { screenCapturer?.dispose() }
        screenCapturer = null
        runCatching { screenVideoTrack?.dispose() }
        screenVideoTrack = null
        runCatching { screenVideoSource?.dispose() }
        screenVideoSource = null
        runCatching { screenTextureHelper?.dispose() }
        screenTextureHelper = null
        MaxBackgroundService.setScreenSharingActive(context, false)

        if (!hadScreen) return

        if (restoreCamera && videoTrack != null) {
            runCatching { videoCapturer?.startCapture(640, 480, 24) }
            runCatching { videoTrack?.setEnabled(true) }
            videoTrack?.let { vTrack ->
                bindVideoTrackToPeerConnection(vTrack)
                localSink?.let { sink ->
                    runCatching { vTrack.removeSink(sink) }
                    runCatching { vTrack.addSink(sink) }
                }
            }
            _mediaState.update {
                it.copy(
                    isScreenSharing = false,
                    hasLocalVideo = true,
                    transportStatus = if (it.isMediaConnected) "MAX Video HD" else it.transportStatus
                )
            }
            if (notifySignal) {
                maxEngine.sendCallMediaSettings(isVideoEnabled = true, isAudioEnabled = !micMutedState)
            }
        } else {
            runCatching {
                peerConnection?.transceivers
                    ?.firstOrNull { it.mediaType == org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO }
                    ?.let { t ->
                        if (t.direction == RtpTransceiver.RtpTransceiverDirection.SEND_RECV) {
                            t.direction = RtpTransceiver.RtpTransceiverDirection.RECV_ONLY
                        } else if (t.direction == RtpTransceiver.RtpTransceiverDirection.SEND_ONLY) {
                            t.direction = RtpTransceiver.RtpTransceiverDirection.INACTIVE
                        }
                    }
            }
            _mediaState.update {
                it.copy(
                    isScreenSharing = false,
                    hasLocalVideo = false,
                    transportStatus = if (it.isMediaConnected) "MAX Voice HD" else it.transportStatus
                )
            }
            if (notifySignal) {
                maxEngine.sendCallMediaSettings(isVideoEnabled = false, isAudioEnabled = !micMutedState)
            }
        }
        resumeCameraAfterScreenShare = false
    }

    private fun bindVideoTrackToPeerConnection(vTrack: VideoTrack) {
        val pc = peerConnection ?: return
        val existingVideoTransceiver = runCatching {
            pc.transceivers.firstOrNull { it.mediaType == org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO }
        }.getOrNull()
        if (existingVideoTransceiver != null) {
            runCatching {
                if (existingVideoTransceiver.sender.track() !== vTrack) {
                    existingVideoTransceiver.sender.setTrack(vTrack, false)
                }
                existingVideoTransceiver.direction = RtpTransceiver.RtpTransceiverDirection.SEND_RECV
            }
        } else {
            runCatching { pc.addTrack(vTrack, listOf("ARDAMS")) }
        }
    }

    private fun startVideoCaptureInternal() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
        val pcf = factory ?: ensureFactory() ?: return
        val eglCtx = eglBase?.eglBaseContext ?: return
        runCatching {
            val enumerator = Camera2Enumerator(context)
            val camName = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
                ?: enumerator.deviceNames.firstOrNull()
                ?: return
            isFrontCameraFacing = enumerator.isFrontFacing(camName)
            val capturer = enumerator.createCapturer(camName, null) ?: return
            val helper = SurfaceTextureHelper.create("MaxCallCapture", eglCtx)
            val vSource = pcf.createVideoSource(capturer.isScreencast)
            // Mirror outgoing front-camera video horizontally so remote peers see the exact
            // same orientation as our mirrored preview. WebRTC applies transformMatrix in
            // unrotated buffer UV space BEFORE rotating by frame.rotation:
            //  - Portrait (rotation 90°/270°): buffer Y maps to final display X -> flip Y
            //  - Landscape (rotation 0°/180°): buffer X maps to final display X -> flip X
            val flipLandscape = android.graphics.Matrix().apply {
                preTranslate(0.5f, 0.5f)
                preScale(-1f, 1f)
                preTranslate(-0.5f, -0.5f)
            }
            val flipPortrait = android.graphics.Matrix().apply {
                preTranslate(0.5f, 0.5f)
                preScale(1f, -1f)
                preTranslate(-0.5f, -0.5f)
            }
            val targetObserver = vSource.capturerObserver
            val mirroringObserver = object : CapturerObserver {
                override fun onCapturerStarted(success: Boolean) {
                    targetObserver.onCapturerStarted(success)
                }

                override fun onCapturerStopped() {
                    targetObserver.onCapturerStopped()
                }

                override fun onFrameCaptured(frame: VideoFrame?) {
                    if (frame == null) return
                    val buf = frame.buffer
                    if (isFrontCameraFacing && buf is TextureBufferImpl) {
                        val rot = ((frame.rotation % 360) + 360) % 360
                        val flipMatrix = if (rot == 90 || rot == 270) flipPortrait else flipLandscape
                        val mirroredBuf = buf.applyTransformMatrix(flipMatrix, buf.width, buf.height)
                        val mirroredFrame = VideoFrame(mirroredBuf, frame.rotation, frame.timestampNs)
                        try {
                            targetObserver.onFrameCaptured(mirroredFrame)
                        } finally {
                            mirroredFrame.release()
                        }
                    } else {
                        targetObserver.onFrameCaptured(frame)
                    }
                }
            }
            capturer.initialize(helper, context.applicationContext, mirroringObserver)
            capturer.startCapture(640, 480, 24)

            val vTrack = pcf.createVideoTrack("ARDAMSv0", vSource)
            vTrack.setEnabled(true)
            localSink?.let { vTrack.addSink(it) }
            bindVideoTrackToPeerConnection(vTrack)

            videoCapturer = capturer
            surfaceTextureHelper = helper
            videoSource = vSource
            videoTrack = vTrack
            _mediaState.update { it.copy(hasLocalVideo = true, isFrontCamera = isFrontCameraFacing) }
        }
    }

    fun teardown() {
        scope.launch { teardownInternal() }
    }

    private fun teardownInternal() {
        remoteFrameWatchJob?.cancel()
        remoteFrameWatchJob = null
        lastRemoteFrameAtMs = 0L
        remoteVideoExplicitlyOff = false
        micMutedState = false
        iceFlushJob?.cancel()
        iceFlushJob = null
        outgoingIceBuffer.clear()
        pendingRemoteIce.clear()
        pendingRemoteAnswerSdp = null
        activeCallId = ""
        activePeerUserId = 0L
        activeIsVideo = false
        activeIsOutgoing = false
        localDescriptionSet = false
        remoteDescriptionSet = false
        answeredIncomingOffer = false
        iceRestartAttempted = false
        runCatching { screenCapturer?.stopCapture() }
        runCatching { screenCapturer?.dispose() }
        screenCapturer = null
        runCatching { screenVideoTrack?.dispose() }
        screenVideoTrack = null
        runCatching { screenVideoSource?.dispose() }
        screenVideoSource = null
        runCatching { screenTextureHelper?.dispose() }
        screenTextureHelper = null
        resumeCameraAfterScreenShare = false
        MaxBackgroundService.setScreenSharingActive(context, false)
        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null
        runCatching { videoTrack?.dispose() }
        videoTrack = null
        runCatching { videoSource?.dispose() }
        videoSource = null
        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null
        runCatching { audioTrack?.dispose() }
        audioTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null
        runCatching { remoteVideoTrack?.removeSink(remoteFrameProbeSink) }
        remoteVideoTrack = null
        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null
        noiseSuppressionState = true
        _mediaState.value = MaxMediaState()
    }

    fun release() {
        teardown()
        scope.cancel()
        callExecutor.shutdown()
    }
}
