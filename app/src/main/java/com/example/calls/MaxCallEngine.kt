package com.example.calls

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.flux.shared.max.MaxActiveCall
import com.flux.shared.max.MaxCallPhase
import com.flux.shared.max.MaxCallSignal
import com.flux.shared.max.MaxClientEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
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
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSink
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule

data class MaxMediaState(
    val isMediaConnected: Boolean = false,
    val hasLocalVideo: Boolean = false,
    val hasRemoteVideo: Boolean = false,
    val transportStatus: String = ""
)

/**
 * Real WebRTC audio/video engine for MAX / Flux calls.
 * Manages hardware AEC/NS/AGC, Camera2 capture, EGL video renderers,
 * and full end-to-end SDP Offer/Answer + ICE candidate signaling over MAX.
 */
class MaxCallEngine(
    private val context: Context,
    private val maxEngine: MaxClientEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var localSink: VideoSink? = null
    private var remoteSink: VideoSink? = null
    private var activeCallId: String = ""
    private var activePeerUserId: Long = 0L
    private var activeIsVideo: Boolean = false
    private var remoteDescriptionSet: Boolean = false
    private var answeredIncomingOffer: Boolean = false
    private val pendingRemoteIce = mutableListOf<IceCandidate>()

    init {
        scope.launch {
            maxEngine.callSignals.collect { signal ->
                handleIncomingSignal(signal)
            }
        }
    }

    fun onCallStateUpdated(call: MaxActiveCall?) {
        if (call == null || call.phase == MaxCallPhase.ENDED) {
            teardown()
            return
        }
        val isNewCall = activeCallId != call.callId
        if (isNewCall) {
            teardown()
            activeCallId = call.callId
            activePeerUserId = call.peerUserId
            activeIsVideo = call.isVideo
            preparePeerConnection(call)
        } else {
            activePeerUserId = call.peerUserId
            activeIsVideo = call.isVideo
        }

        // When user accepts an incoming call, process the queued SDP Offer and send Answer
        if (!call.isOutgoing && call.phase == MaxCallPhase.CONNECTING && !answeredIncomingOffer) {
            val offer = maxEngine.consumePendingOffer(call.callId)
            if (offer != null && offer.sdp.isNotBlank()) {
                answeredIncomingOffer = true
                applyRemoteOfferAndAnswer(call, offer)
            }
        }

        if (call.phase == MaxCallPhase.ACTIVE) {
            _mediaState.update {
                it.copy(
                    isMediaConnected = true,
                    transportStatus = if (call.isVideo) "Flux Video HD" else "Flux Voice HD"
                )
            }
        } else {
            _mediaState.update {
                it.copy(
                    isMediaConnected = false,
                    transportStatus = when (call.phase) {
                        MaxCallPhase.OUTGOING_RINGING -> "Вызов…"
                        MaxCallPhase.INCOMING_RINGING -> "Входящий…"
                        MaxCallPhase.CONNECTING -> "Соединение WebRTC…"
                        else -> ""
                    }
                )
            }
        }
    }

    private fun handleIncomingSignal(signal: MaxCallSignal) {
        if (signal.callId.isBlank()) return
        if (activeCallId.isNotBlank() && signal.callId != activeCallId) return

        when (signal.kind.uppercase()) {
            "OFFER" -> {
                val curCall = maxEngine.activeCall.value
                if (curCall != null && curCall.callId == signal.callId && !curCall.isOutgoing &&
                    curCall.phase == MaxCallPhase.CONNECTING && !answeredIncomingOffer && signal.sdp.isNotBlank()
                ) {
                    answeredIncomingOffer = true
                    maxEngine.consumePendingOffer(signal.callId)
                    applyRemoteOfferAndAnswer(curCall, signal)
                }
            }
            "ANSWER" -> {
                val pc = peerConnection ?: return
                if (signal.sdp.isBlank()) return
                val remoteSdp = SessionDescription(SessionDescription.Type.ANSWER, signal.sdp)
                pc.setRemoteDescription(object : SdpObserver {
                    override fun onCreateSuccess(p0: SessionDescription?) {}
                    override fun onSetSuccess() {
                        remoteDescriptionSet = true
                        flushPendingIceCandidates(pc)
                    }
                    override fun onCreateFailure(p0: String?) {}
                    override fun onSetFailure(p0: String?) {}
                }, remoteSdp)
            }
            "ICE" -> {
                if (signal.iceCandidate.isBlank()) return
                val candidate = IceCandidate(
                    signal.iceSdpMid,
                    signal.iceSdpMLineIndex,
                    signal.iceCandidate
                )
                val pc = peerConnection
                if (pc != null && remoteDescriptionSet) {
                    runCatching { pc.addIceCandidate(candidate) }
                } else {
                    synchronized(pendingRemoteIce) {
                        pendingRemoteIce.add(candidate)
                    }
                }
            }
            "HANGUP" -> {
                if (signal.callId == activeCallId) {
                    teardown()
                }
            }
        }
    }

    private fun applyRemoteOfferAndAnswer(call: MaxActiveCall, offer: MaxCallSignal) {
        val pc = peerConnection ?: return
        val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, offer.sdp)
        pc.setRemoteDescription(object : SdpObserver {
            override fun onCreateSuccess(p0: SessionDescription?) {}
            override fun onSetSuccess() {
                remoteDescriptionSet = true
                flushPendingIceCandidates(pc)
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (call.isVideo) "true" else "false"))
                }
                pc.createAnswer(object : SdpObserver {
                    override fun onCreateSuccess(answerSdp: SessionDescription?) {
                        if (answerSdp == null) return
                        pc.setLocalDescription(object : SdpObserver {
                            override fun onCreateSuccess(p0: SessionDescription?) {}
                            override fun onSetSuccess() {
                                val myId = maxEngine.currentUser.value?.id ?: 0L
                                maxEngine.sendCallSignal(
                                    peerUserId = call.peerUserId,
                                    signal = MaxCallSignal(
                                        callId = call.callId,
                                        fromUserId = myId,
                                        kind = "ANSWER",
                                        isVideo = call.isVideo,
                                        sdp = answerSdp.description
                                    )
                                )
                                maxEngine.markCallActiveLocal()
                            }
                            override fun onCreateFailure(p0: String?) {}
                            override fun onSetFailure(p0: String?) {}
                        }, answerSdp)
                    }
                    override fun onSetSuccess() {}
                    override fun onCreateFailure(p0: String?) {}
                    override fun onSetFailure(p0: String?) {}
                }, constraints)
            }
            override fun onCreateFailure(p0: String?) {}
            override fun onSetFailure(p0: String?) {}
        }, remoteOffer)
    }

    private fun flushPendingIceCandidates(pc: PeerConnection) {
        val copy = synchronized(pendingRemoteIce) {
            val list = pendingRemoteIce.toList()
            pendingRemoteIce.clear()
            list
        }
        copy.forEach { candidate ->
            runCatching { pc.addIceCandidate(candidate) }
        }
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

    private fun preparePeerConnection(call: MaxActiveCall) {
        val pcf = ensureFactory() ?: return
        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.oneme.ru:3478").createIceServer()
        )
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            iceTransportsType = PeerConnection.IceTransportsType.ALL
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        val callIdSnapshot = call.callId
        val peerIdSnapshot = call.peerUserId
        val isVideoSnapshot = call.isVideo

        peerConnection = pcf.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                val connected = newState == PeerConnection.IceConnectionState.CONNECTED ||
                    newState == PeerConnection.IceConnectionState.COMPLETED
                if (connected) {
                    maxEngine.markCallActiveLocal()
                    _mediaState.update {
                        it.copy(
                            isMediaConnected = true,
                            transportStatus = if (activeIsVideo) "Flux Video HD" else "Flux Voice HD"
                        )
                    }
                }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is VideoTrack) {
                    remoteVideoTrack = track
                    remoteSink?.let { sink -> runCatching { track.addSink(sink) } }
                    _mediaState.update { it.copy(hasRemoteVideo = true) }
                }
            }

            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null || peerIdSnapshot == 0L || activeCallId != callIdSnapshot) return
                val myId = maxEngine.currentUser.value?.id ?: 0L
                maxEngine.sendCallSignal(
                    peerUserId = peerIdSnapshot,
                    signal = MaxCallSignal(
                        callId = callIdSnapshot,
                        fromUserId = myId,
                        kind = "ICE",
                        isVideo = isVideoSnapshot,
                        iceCandidate = candidate.sdp,
                        iceSdpMid = candidate.sdpMid.orEmpty(),
                        iceSdpMLineIndex = candidate.sdpMLineIndex
                    )
                )
            }

            override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
            override fun onIceConnectionReceivingChange(p0: Boolean) {}
            override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
            override fun onAddStream(p0: MediaStream?) {}
            override fun onRemoveStream(p0: MediaStream?) {}
            override fun onDataChannel(p0: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(p0: RtpReceiver?, p1: Array<out MediaStream>?) {}
        })

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            val audioConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            }
            audioSource = pcf.createAudioSource(audioConstraints)
            audioTrack = pcf.createAudioTrack("ARDAMSa0", audioSource)
            audioTrack?.setEnabled(true)
            peerConnection?.addTrack(audioTrack, listOf("ARDAMS"))
        }

        if (call.isVideo) {
            startVideoCapture()
        }

        if (call.isOutgoing) {
            val offerConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (call.isVideo) "true" else "false"))
            }
            peerConnection?.createOffer(object : SdpObserver {
                override fun onCreateSuccess(sdp: SessionDescription?) {
                    if (sdp == null) return
                    peerConnection?.setLocalDescription(object : SdpObserver {
                        override fun onCreateSuccess(p0: SessionDescription?) {}
                        override fun onSetSuccess() {
                            val me = maxEngine.currentUser.value
                            maxEngine.sendCallSignal(
                                peerUserId = call.peerUserId,
                                signal = MaxCallSignal(
                                    callId = call.callId,
                                    fromUserId = me?.id ?: 0L,
                                    kind = "OFFER",
                                    isVideo = call.isVideo,
                                    sdp = sdp.description,
                                    callerName = me?.fullName.orEmpty()
                                )
                            )
                        }
                        override fun onCreateFailure(p0: String?) {}
                        override fun onSetFailure(p0: String?) {}
                    }, sdp)
                }
                override fun onSetSuccess() {}
                override fun onCreateFailure(p0: String?) {}
                override fun onSetFailure(p0: String?) {}
            }, offerConstraints)
        }
    }

    fun attachVideoSinks(local: VideoSink?, remote: VideoSink?) {
        localSink?.let { prev -> runCatching { videoTrack?.removeSink(prev) } }
        remoteSink?.let { prev -> runCatching { remoteVideoTrack?.removeSink(prev) } }
        localSink = local
        remoteSink = remote
        local?.let { sink -> runCatching { videoTrack?.addSink(sink) } }
        remote?.let { sink -> runCatching { remoteVideoTrack?.addSink(sink) } }
    }

    fun setMicMuted(muted: Boolean) {
        runCatching { audioTrack?.setEnabled(!muted) }
    }

    fun setVideoEnabled(enabled: Boolean) {
        if (enabled) {
            if (videoTrack == null) startVideoCapture()
            runCatching { videoTrack?.setEnabled(true) }
            _mediaState.update { it.copy(hasLocalVideo = videoTrack != null) }
        } else {
            runCatching { videoTrack?.setEnabled(false) }
            _mediaState.update { it.copy(hasLocalVideo = false) }
        }
    }

    fun switchCamera() {
        runCatching { videoCapturer?.switchCamera(null) }
    }

    private fun startVideoCapture() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
        val pcf = factory ?: ensureFactory() ?: return
        val eglCtx = eglBase?.eglBaseContext ?: return
        runCatching {
            val enumerator = Camera2Enumerator(context)
            val camName = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
                ?: enumerator.deviceNames.firstOrNull()
                ?: return
            val capturer = enumerator.createCapturer(camName, null) ?: return
            val helper = SurfaceTextureHelper.create("MaxCallCapture", eglCtx)
            val vSource = pcf.createVideoSource(capturer.isScreencast)
            capturer.initialize(helper, context.applicationContext, vSource.capturerObserver)
            capturer.startCapture(720, 1280, 30)

            val vTrack = pcf.createVideoTrack("ARDAMSv0", vSource)
            vTrack.setEnabled(true)
            localSink?.let { vTrack.addSink(it) }
            peerConnection?.addTrack(vTrack, listOf("ARDAMS"))

            videoCapturer = capturer
            surfaceTextureHelper = helper
            videoSource = vSource
            videoTrack = vTrack
            _mediaState.update { it.copy(hasLocalVideo = true) }
        }
    }

    fun teardown() {
        activeCallId = ""
        activePeerUserId = 0L
        remoteDescriptionSet = false
        answeredIncomingOffer = false
        synchronized(pendingRemoteIce) { pendingRemoteIce.clear() }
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
        remoteVideoTrack = null
        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null
        _mediaState.value = MaxMediaState()
    }

    fun release() {
        teardown()
        scope.cancel()
    }
}
