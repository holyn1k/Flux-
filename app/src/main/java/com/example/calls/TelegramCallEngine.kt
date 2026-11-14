package com.example.calls

import android.content.Context
import com.example.data.CallServerUi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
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
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoSink
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Real WebRTC media transport + Telegram MTProto v2 E2E signaling crypto for TDLib VoIP calls.
 */
class TelegramCallEngine(private val context: Context) {

    private var factoryInitialized = false
    private var eglBase: EglBase? = null
    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var remoteVideoTrack: VideoTrack? = null
    private var videoCapturer: VideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var localSink: VideoSink? = null
    private var remoteSink: VideoSink? = null

    private var currentCallId: Int = 0
    private var currentIsOutgoing: Boolean = false
    private var currentEncryptionKey: ByteArray = ByteArray(0)
    private var sendSignalingCallback: ((Int, ByteArray) -> Unit)? = null
    private var useFrontCamera: Boolean = true
    private var pendingIceCandidates = mutableListOf<IceCandidate>()
    private var hasRemoteDescription = false

    private val _isMediaConnected = MutableStateFlow(false)
    val isMediaConnected: StateFlow<Boolean> = _isMediaConnected.asStateFlow()

    private val _hasRemoteVideo = MutableStateFlow(false)
    val hasRemoteVideo: StateFlow<Boolean> = _hasRemoteVideo.asStateFlow()

    val eglContext: EglBase.Context?
        get() = eglBase?.eglBaseContext

    @Synchronized
    private fun ensureFactory() {
        if (!factoryInitialized) {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions()
            )
            factoryInitialized = true
        }
        if (eglBase == null) {
            eglBase = EglBase.create()
        }
        if (factory == null) {
            val adm = JavaAudioDeviceModule.builder(context.applicationContext)
                .setUseHardwareAcousticEchoCanceler(true)
                .setUseHardwareNoiseSuppressor(true)
                .createAudioDeviceModule()
            val ctx = eglBase!!.eglBaseContext
            factory = PeerConnectionFactory.builder()
                .setAudioDeviceModule(adm)
                .setVideoEncoderFactory(DefaultVideoEncoderFactory(ctx, true, true))
                .setVideoDecoderFactory(DefaultVideoDecoderFactory(ctx))
                .createPeerConnectionFactory()
        }
    }

    fun startSession(
        callId: Int,
        isOutgoing: Boolean,
        isVideo: Boolean,
        allowP2p: Boolean,
        servers: List<CallServerUi>,
        encryptionKey: ByteArray,
        onSendSignaling: (Int, ByteArray) -> Unit
    ) {
        if (currentCallId == callId && peerConnection != null) return
        stopSession()

        runCatching {
            ensureFactory()
            currentCallId = callId
            currentIsOutgoing = isOutgoing
            currentEncryptionKey = encryptionKey
            sendSignalingCallback = onSendSignaling
            hasRemoteDescription = false
            pendingIceCandidates.clear()

            val iceServers = buildList {
                servers.filter { it.isWebrtc }.forEach { srv ->
                    val hosts = listOfNotNull(
                        srv.ipAddress.takeIf { it.isNotBlank() },
                        srv.ipv6Address.takeIf { it.isNotBlank() }?.let { "[$it]" }
                    )
                    hosts.forEach { host ->
                        if (srv.supportsStun) {
                            add(PeerConnection.IceServer.builder("stun:$host:${srv.port}").createIceServer())
                        }
                        if (srv.supportsTurn) {
                            add(
                                PeerConnection.IceServer.builder("turn:$host:${srv.port}")
                                    .setUsername(srv.username)
                                    .setPassword(srv.password)
                                    .createIceServer()
                            )
                        }
                    }
                }
                if (isEmpty()) {
                    add(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer())
                }
            }

            val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                iceTransportsType = if (allowP2p) {
                    PeerConnection.IceTransportsType.ALL
                } else {
                    PeerConnection.IceTransportsType.RELAY
                }
            }

            val pcFactory = factory ?: return
            val pc = pcFactory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
                override fun onSignalingChange(state: PeerConnection.SignalingState?) {}

                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                    _isMediaConnected.value =
                        state == PeerConnection.IceConnectionState.CONNECTED ||
                        state == PeerConnection.IceConnectionState.COMPLETED
                }

                override fun onIceConnectionReceivingChange(receiving: Boolean) {}
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}

                override fun onIceCandidate(candidate: IceCandidate?) {
                    if (candidate == null) return
                    val json = JSONObject().apply {
                        put("@type", "Candidate")
                        put("sdpMid", candidate.sdpMid ?: "0")
                        put("sdpMLineIndex", candidate.sdpMLineIndex)
                        put("sdp", candidate.sdp)
                    }
                    emitEncryptedSignaling(json)
                }

                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
                override fun onAddStream(stream: MediaStream?) {}
                override fun onRemoveStream(stream: MediaStream?) {}
                override fun onDataChannel(dc: DataChannel?) {}
                override fun onRenegotiationNeeded() {}

                override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                    val track = receiver?.track()
                    if (track is VideoTrack) {
                        remoteVideoTrack = track
                        remoteSink?.let { track.addSink(it) }
                        _hasRemoteVideo.value = true
                    }
                }
            }) ?: return

            peerConnection = pc

            // Local Audio Track
            val audioConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            }
            audioSource = pcFactory.createAudioSource(audioConstraints)
            localAudioTrack = pcFactory.createAudioTrack("flux_audio_0", audioSource).apply {
                setEnabled(true)
            }
            pc.addTrack(localAudioTrack, listOf("flux_stream"))

            // Local Video Track if video call requested
            if (isVideo) {
                startLocalVideoTrack(pcFactory, pc)
            }

            if (isOutgoing) {
                val offerConstraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideo) "true" else "false"))
                }
                pc.createOffer(object : SdpObserverAdapter() {
                    override fun onCreateSuccess(sdp: SessionDescription?) {
                        if (sdp == null) return
                        pc.setLocalDescription(SdpObserverAdapter(), sdp)
                        val json = JSONObject().apply {
                            put("@type", "RtcDescription")
                            put("type", "offer")
                            put("sdp", sdp.description)
                        }
                        emitEncryptedSignaling(json)
                    }
                }, offerConstraints)
            }
        }
    }

    private fun startLocalVideoTrack(pcFactory: PeerConnectionFactory, pc: PeerConnection) {
        val enumerator = Camera2Enumerator(context.applicationContext)
        val deviceName = enumerator.deviceNames.firstOrNull { name ->
            if (useFrontCamera) enumerator.isFrontFacing(name) else enumerator.isBackFacing(name)
        } ?: enumerator.deviceNames.firstOrNull() ?: return

        val capturer = enumerator.createCapturer(deviceName, null) ?: return
        videoCapturer = capturer
        val helper = SurfaceTextureHelper.create("FluxCaptureThread", eglBase!!.eglBaseContext)
        surfaceTextureHelper = helper
        val vSource = pcFactory.createVideoSource(capturer.isScreencast)
        videoSource = vSource
        capturer.initialize(helper, context.applicationContext, vSource.capturerObserver)
        capturer.startCapture(640, 480, 30)

        val vTrack = pcFactory.createVideoTrack("flux_video_0", vSource).apply {
            setEnabled(true)
        }
        localVideoTrack = vTrack
        localSink?.let { vTrack.addSink(it) }
        pc.addTrack(vTrack, listOf("flux_stream"))
    }

    fun switchCamera() {
        val cam = videoCapturer as? org.webrtc.CameraVideoCapturer ?: return
        useFrontCamera = !useFrontCamera
        cam.switchCamera(null)
    }

    fun setLocalAudioEnabled(enabled: Boolean) {
        localAudioTrack?.setEnabled(enabled)
    }

    fun setLocalVideoEnabled(enabled: Boolean) {
        if (enabled && localVideoTrack == null && peerConnection != null && factory != null) {
            runCatching { startLocalVideoTrack(factory!!, peerConnection!!) }
        } else {
            localVideoTrack?.setEnabled(enabled)
        }
    }

    fun attachVideoSinks(local: VideoSink?, remote: VideoSink?) {
        localSink?.let { old -> localVideoTrack?.removeSink(old) }
        remoteSink?.let { old -> remoteVideoTrack?.removeSink(old) }
        localSink = local
        remoteSink = remote
        local?.let { localVideoTrack?.addSink(it) }
        remote?.let { remoteVideoTrack?.addSink(it) }
    }

    fun onSignalingDataReceived(callId: Int, rawData: ByteArray) {
        if (callId != currentCallId) return
        val pc = peerConnection ?: return

        val jsonText = decryptSignalingPayload(rawData) ?: return
        val obj = runCatching { JSONObject(jsonText) }.getOrNull() ?: return
        val type = obj.optString("@type")

        when {
            type == "RtcDescription" || obj.has("sdp") && obj.has("type") -> {
                val sdpTypeStr = obj.optString("type").lowercase()
                val sdpText = obj.optString("sdp")
                val sdpType = when (sdpTypeStr) {
                    "offer" -> SessionDescription.Type.OFFER
                    "answer" -> SessionDescription.Type.ANSWER
                    "pranswer" -> SessionDescription.Type.PRANSWER
                    else -> return
                }
                val sdp = SessionDescription(sdpType, sdpText)
                pc.setRemoteDescription(object : SdpObserverAdapter() {
                    override fun onSetSuccess() {
                        hasRemoteDescription = true
                        pendingIceCandidates.forEach { pc.addIceCandidate(it) }
                        pendingIceCandidates.clear()
                        if (sdpType == SessionDescription.Type.OFFER) {
                            pc.createAnswer(object : SdpObserverAdapter() {
                                override fun onCreateSuccess(ans: SessionDescription?) {
                                    if (ans == null) return
                                    pc.setLocalDescription(SdpObserverAdapter(), ans)
                                    val ansJson = JSONObject().apply {
                                        put("@type", "RtcDescription")
                                        put("type", "answer")
                                        put("sdp", ans.description)
                                    }
                                    emitEncryptedSignaling(ansJson)
                                }
                            }, MediaConstraints())
                        }
                    }
                }, sdp)
            }
            type == "Candidate" || obj.has("candidate") || obj.has("sdpMid") -> {
                val mid = obj.optString("sdpMid", "0")
                val mLine = obj.optInt("sdpMLineIndex", 0)
                val sdp = obj.optString("sdp").ifBlank { obj.optString("candidate") }
                if (sdp.isNotBlank()) {
                    val ice = IceCandidate(mid, mLine, sdp)
                    if (hasRemoteDescription) pc.addIceCandidate(ice)
                    else pendingIceCandidates.add(ice)
                }
            }
            obj.has("candidates") -> {
                val arr: JSONArray = obj.optJSONArray("candidates") ?: return
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val mid = item.optString("sdpMid", "0")
                    val mLine = item.optInt("sdpMLineIndex", 0)
                    val sdp = item.optString("sdpString").ifBlank { item.optString("sdp") }
                    if (sdp.isNotBlank()) {
                        val ice = IceCandidate(mid, mLine, sdp)
                        if (hasRemoteDescription) pc.addIceCandidate(ice)
                        else pendingIceCandidates.add(ice)
                    }
                }
            }
        }
    }

    private fun emitEncryptedSignaling(json: JSONObject) {
        val cb = sendSignalingCallback ?: return
        val plain = json.toString().toByteArray(StandardCharsets.UTF_8)
        val payload = encryptSignalingPayload(plain)
        cb(currentCallId, payload)
    }

    private fun encryptSignalingPayload(plain: ByteArray): ByteArray {
        if (currentEncryptionKey.size < 256) return plain
        return runCatching {
            val x = if (currentIsOutgoing) 0 else 8
            val seqAndPayload = ByteBuffer.allocate(4 + plain.size)
                .putInt((System.nanoTime() and 0x7FFFFFFFL).toInt())
                .put(plain)
                .array()
            val padLen = (16 - (seqAndPayload.size % 16)) % 16
            val padded = if (padLen == 0) seqAndPayload else seqAndPayload + ByteArray(padLen)

            val shaLarge = MessageDigest.getInstance("SHA-256").apply {
                update(currentEncryptionKey, 88 + x, 32)
                update(padded)
            }.digest()
            val msgKey = shaLarge.copyOfRange(8, 24)
            val (aesKey, aesIv) = deriveAesCtrKeyIv(currentEncryptionKey, msgKey, x)
            val cipher = Cipher.getInstance("AES/CTR/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKey, "AES"), javax.crypto.spec.IvParameterSpec(aesIv))
            val encrypted = cipher.doFinal(padded)
            msgKey + encrypted
        }.getOrElse { plain }
    }

    private fun decryptSignalingPayload(data: ByteArray): String? {
        if (data.isEmpty()) return null
        val asPlain = String(data, StandardCharsets.UTF_8).trim()
        if (asPlain.startsWith("{")) return asPlain
        if (currentEncryptionKey.size < 256 || data.size <= 16) return null
        return runCatching {
            val x = if (currentIsOutgoing) 8 else 0
            val msgKey = data.copyOfRange(0, 16)
            val encrypted = data.copyOfRange(16, data.size)
            val (aesKey, aesIv) = deriveAesCtrKeyIv(currentEncryptionKey, msgKey, x)
            val cipher = Cipher.getInstance("AES/CTR/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"), javax.crypto.spec.IvParameterSpec(aesIv))
            val decrypted = cipher.doFinal(encrypted)
            val text = if (decrypted.size > 4) {
                String(decrypted, 4, decrypted.size - 4, StandardCharsets.UTF_8)
            } else {
                String(decrypted, StandardCharsets.UTF_8)
            }
            val startIdx = text.indexOf('{')
            val endIdx = text.lastIndexOf('}')
            if (startIdx >= 0 && endIdx >= startIdx) text.substring(startIdx, endIdx + 1) else null
        }.getOrNull()
    }

    private fun deriveAesCtrKeyIv(authKey: ByteArray, msgKey: ByteArray, x: Int): Pair<ByteArray, ByteArray> {
        val sha256a = MessageDigest.getInstance("SHA-256").apply {
            update(msgKey)
            update(authKey, x, 36)
        }.digest()
        val sha256b = MessageDigest.getInstance("SHA-256").apply {
            update(authKey, 40 + x, 36)
            update(msgKey)
        }.digest()
        val aesKey = sha256a.copyOfRange(0, 8) + sha256b.copyOfRange(8, 24) + sha256a.copyOfRange(24, 32)
        val aesIv = sha256b.copyOfRange(0, 16)
        return aesKey to aesIv
    }

    @Synchronized
    fun stopSession() {
        currentCallId = 0
        hasRemoteDescription = false
        pendingIceCandidates.clear()
        _isMediaConnected.value = false
        _hasRemoteVideo.value = false

        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null

        runCatching {
            localSink?.let { localVideoTrack?.removeSink(it) }
            remoteSink?.let { remoteVideoTrack?.removeSink(it) }
        }
        localSink = null
        remoteSink = null

        runCatching { localVideoTrack?.dispose() }
        localVideoTrack = null
        remoteVideoTrack = null
        runCatching { videoSource?.dispose() }
        videoSource = null
        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null

        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null

        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null
    }

    private open class SdpObserverAdapter : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }
}
