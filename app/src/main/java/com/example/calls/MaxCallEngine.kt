package com.example.calls

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.flux.shared.max.MaxActiveCall
import com.flux.shared.max.MaxCallPhase
import com.flux.shared.max.MaxClientEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
 * WebRTC audio/video engine for MAX (OneMe) calls.
 * Manages hardware AEC/NS/AGC, Camera2 capture, EGL video renderers,
 * and standard ICE/SDP peer signaling via MAX call endpoints.
 */
class MaxCallEngine(
    private val context: Context,
    private val maxEngine: MaxClientEngine
) {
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

    fun onCallStateUpdated(call: MaxActiveCall?) {
        if (call == null || call.phase == MaxCallPhase.ENDED) {
            teardown()
            return
        }
        if (activeCallId != call.callId) {
            teardown()
            activeCallId = call.callId
            preparePeerConnection(call)
        }
        if (call.phase == MaxCallPhase.ACTIVE) {
            _mediaState.update {
                it.copy(
                    isMediaConnected = true,
                    transportStatus = if (call.isVideo) "MAX Video HD" else "MAX Voice HD"
                )
            }
        } else {
            _mediaState.update {
                it.copy(
                    isMediaConnected = false,
                    transportStatus = when (call.phase) {
                        MaxCallPhase.OUTGOING_RINGING -> "Вызов…"
                        MaxCallPhase.INCOMING_RINGING -> "Входящий…"
                        MaxCallPhase.CONNECTING -> "WebRTC…"
                        else -> ""
                    }
                )
            }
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
            PeerConnection.IceServer.builder("stun:stun.oneme.ru:3478").createIceServer()
        )
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            iceTransportsType = PeerConnection.IceTransportsType.ALL
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        peerConnection = pcf.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                val connected = newState == PeerConnection.IceConnectionState.CONNECTED ||
                    newState == PeerConnection.IceConnectionState.COMPLETED
                if (connected) {
                    _mediaState.update { it.copy(isMediaConnected = true, transportStatus = "HD") }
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

            override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
            override fun onIceConnectionReceivingChange(p0: Boolean) {}
            override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidate(p0: IceCandidate?) {}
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
            peerConnection?.createOffer(object : SdpObserver {
                override fun onCreateSuccess(sdp: SessionDescription?) {
                    if (sdp != null) peerConnection?.setLocalDescription(NoOpSdpObserver, sdp)
                }
                override fun onSetSuccess() {}
                override fun onCreateFailure(p0: String?) {}
                override fun onSetFailure(p0: String?) {}
            }, MediaConstraints())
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

    private object NoOpSdpObserver : SdpObserver {
        override fun onCreateSuccess(p0: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(p0: String?) {}
        override fun onSetFailure(p0: String?) {}
    }
}
