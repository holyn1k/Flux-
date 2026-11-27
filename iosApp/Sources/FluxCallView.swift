import SwiftUI
import Combine
import AVFoundation
import AudioToolbox
import CallKit
import WebKit
import FluxShared

// MARK: - Native iOS CallKit Integration (CXProvider + CXCallController)

final class FluxIosCallKitManager: NSObject, CXProviderDelegate {
    static let shared = FluxIosCallKitManager()

    private let provider: CXProvider
    private let callController = CXCallController()
    private var currentCallUUID: UUID?
    private var currentCallId: String?
    private var currentPhase: MaxCallPhase?
    private weak var boundClient: FluxMaxClient?

    private override init() {
        let config = CXProviderConfiguration()
        config.supportsVideo = true
        config.maximumCallsPerCallGroup = 1
        config.maximumCallGroups = 1
        config.includesCallsInRecents = true
        config.supportedHandleTypes = [.generic]
        self.provider = CXProvider(configuration: config)
        super.init()
        self.provider.setDelegate(self, queue: nil)
    }

    func sync(call: FluxActiveCall?, client: FluxMaxClient) {
        self.boundClient = client
        guard let call, call.phase != .ended else {
            if let uuid = currentCallUUID {
                provider.reportCall(with: uuid, endedAt: Date(), reason: .remoteEnded)
            }
            currentCallUUID = nil
            currentCallId = nil
            currentPhase = nil
            return
        }

        if currentCallId != call.id {
            if let oldUuid = currentCallUUID {
                provider.reportCall(with: oldUuid, endedAt: Date(), reason: .remoteEnded)
            }
            let uuid = UUID()
            currentCallUUID = uuid
            currentCallId = call.id
            currentPhase = call.phase

            let handle = CXHandle(type: .generic, value: call.peerName.isEmpty ? "MAX" : call.peerName)
            if call.phase == .incomingRinging && !call.isOutgoing {
                let update = CXCallUpdate()
                update.remoteHandle = handle
                update.localizedCallerName = call.peerName.isEmpty ? "Входящий звонок MAX" : call.peerName
                update.hasVideo = call.isVideo
                update.supportsHolding = false
                update.supportsGrouping = false
                update.supportsUngrouping = false
                update.supportsDTMF = false
                provider.reportNewIncomingCall(with: uuid, update: update) { _ in }
            } else if call.isOutgoing {
                let startAction = CXStartCallAction(call: uuid, handle: handle)
                startAction.isVideo = call.isVideo
                startAction.contactIdentifier = call.peerName
                callController.request(CXTransaction(action: startAction)) { _ in }
            }
            return
        }

        if currentPhase != call.phase, let uuid = currentCallUUID {
            currentPhase = call.phase
            if call.phase == .connecting && call.isOutgoing {
                provider.reportOutgoingCall(with: uuid, startedConnectingAt: Date())
            } else if call.phase == .active && call.isOutgoing {
                provider.reportOutgoingCall(with: uuid, connectedAt: call.connectedAt ?? Date())
            }
        }
    }

    func reportMuted(_ muted: Bool) {
        guard let uuid = currentCallUUID else { return }
        let action = CXSetMutedCallAction(call: uuid, muted: muted)
        callController.request(CXTransaction(action: action)) { _ in }
    }

    func providerDidReset(_ provider: CXProvider) {
        currentCallUUID = nil
        currentCallId = nil
        currentPhase = nil
        Task { @MainActor in
            FluxIosWebRtcSession.shared.teardown()
            await self.boundClient?.endCall()
        }
    }

    func provider(_ provider: CXProvider, perform action: CXStartCallAction) {
        action.fulfill()
    }

    func provider(_ provider: CXProvider, perform action: CXAnswerCallAction) {
        Task { @MainActor in
            await self.boundClient?.acceptCall()
        }
        action.fulfill()
    }

    func provider(_ provider: CXProvider, perform action: CXEndCallAction) {
        currentCallUUID = nil
        currentCallId = nil
        currentPhase = nil
        Task { @MainActor in
            FluxIosWebRtcSession.shared.teardown()
            await self.boundClient?.endCall()
        }
        action.fulfill()
    }

    func provider(_ provider: CXProvider, perform action: CXSetMutedCallAction) {
        let muted = action.isMuted
        Task { @MainActor in
            FluxIosWebRtcSession.shared.setMuted(muted, notifyCallKit: false)
        }
        action.fulfill()
    }
}

// MARK: - Persistent iOS WebRTC Call Engine (WKWebView-backed RTCPeerConnection)

@MainActor
final class FluxIosWebRtcSession: NSObject, ObservableObject, WKUIDelegate, WKScriptMessageHandler {
    static let shared = FluxIosWebRtcSession()

    @Published var remoteVideoActive: Bool = false
    @Published var localVideoActive: Bool = false
    @Published var isMuted: Bool = false
    @Published var isSpeaker: Bool = false
    @Published var isCameraEnabled: Bool = false
    @Published var isScreenSharing: Bool = false
    @Published var isNoiseSuppressionEnabled: Bool = true
    @Published var connectionHint: String = ""

    private(set) var webView: WKWebView?
    private var activeCallId: String?
    private var peerUserId: Int64 = 0
    private var isVideoCall: Bool = false
    private var isOutgoingCall: Bool = false
    private var isPageReady: Bool = false
    private var startedMedia: Bool = false
    private var pendingJsQueue: [String] = []
    private var signalCancellable: AnyCancellable?
    private weak var boundClient: FluxMaxClient?
    private var ringTimer: Timer?

    private override init() {
        super.init()
    }

    func sync(call: FluxActiveCall?, client: FluxMaxClient) {
        boundClient = client
        guard let call, call.phase != .ended else {
            teardown()
            return
        }

        if activeCallId != call.id {
            teardown()
            activeCallId = call.id
            peerUserId = call.peerUserId
            isVideoCall = call.isVideo
            isOutgoingCall = call.isOutgoing
            isCameraEnabled = call.isVideo
            isSpeaker = call.isVideo
            isMuted = false
            isScreenSharing = false
            isNoiseSuppressionEnabled = true
            remoteVideoActive = false
            localVideoActive = call.isVideo
            connectionHint = ""
            subscribeToSignals(client: client)
        }

        if call.phase == .incomingRinging {
            startRingtoneLoop()
        } else {
            stopRingtoneLoop()
        }

        // Start WebRTC media as soon as outgoing starts OR incoming is accepted (connecting/active)
        let shouldRunWebRtc = call.isOutgoing || call.phase == .connecting || call.phase == .active
        if shouldRunWebRtc && !startedMedia {
            startedMedia = true
            configureAudioSession(speaker: call.isVideo)
            ensureWebViewAndBoot(call: call, client: client)
        }
    }

    func teardown() {
        stopRingtoneLoop()
        signalCancellable?.cancel()
        signalCancellable = nil
        if let wv = webView {
            wv.evaluateJavaScript("window.__fluxHangup && window.__fluxHangup();", completionHandler: nil)
            wv.configuration.userContentController.removeScriptMessageHandler(forName: "fluxCallBridge")
            wv.removeFromSuperview()
            wv.stopLoading()
        }
        webView = nil
        activeCallId = nil
        startedMedia = false
        isPageReady = false
        pendingJsQueue.removeAll()
        remoteVideoActive = false
        localVideoActive = false
        isScreenSharing = false
        connectionHint = ""
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }

    func setMuted(_ muted: Bool, notifyCallKit: Bool = true) {
        isMuted = muted
        runJs("window.__fluxSetMuted && window.__fluxSetMuted(\(isMuted ? "true" : "false"));")
        if notifyCallKit {
            FluxIosCallKitManager.shared.reportMuted(muted)
        }
    }

    func toggleMute() {
        setMuted(!isMuted, notifyCallKit: true)
    }

    func toggleSpeaker() {
        isSpeaker.toggle()
        configureAudioSession(speaker: isSpeaker)
    }

    func toggleCamera() {
        isCameraEnabled.toggle()
        localVideoActive = isCameraEnabled
        if isCameraEnabled && isScreenSharing {
            isScreenSharing = false
        }
        runJs("window.__fluxSetVideoEnabled && window.__fluxSetVideoEnabled(\(isCameraEnabled ? "true" : "false"));")
    }

    func toggleNoiseSuppression() {
        isNoiseSuppressionEnabled.toggle()
        runJs("window.__fluxSetNoiseSuppression && window.__fluxSetNoiseSuppression(\(isNoiseSuppressionEnabled ? "true" : "false"));")
    }

    func toggleScreenShare() {
        let next = !isScreenSharing
        runJs("window.__fluxSetScreenShare && window.__fluxSetScreenShare(\(next ? "true" : "false"));")
    }

    func switchCamera() {
        runJs("window.__fluxSwitchCamera && window.__fluxSwitchCamera();")
    }

    private func startRingtoneLoop() {
        guard ringTimer == nil else { return }
        AudioServicesPlaySystemSound(1005)
        ringTimer = Timer.scheduledTimer(withTimeInterval: 2.6, repeats: true) { _ in
            AudioServicesPlaySystemSound(1005)
        }
    }

    private func stopRingtoneLoop() {
        ringTimer?.invalidate()
        ringTimer = nil
    }

    private func configureAudioSession(speaker: Bool) {
        let session = AVAudioSession.sharedInstance()
        do {
            var options: AVAudioSession.CategoryOptions = [.allowBluetooth, .allowBluetoothA2DP]
            if speaker {
                options.insert(.defaultToSpeaker)
            }
            try session.setCategory(.playAndRecord, mode: .voiceChat, options: options)
            try session.setActive(true)
            try session.overrideOutputAudioPort(speaker ? .speaker : .none)
        } catch {
            // Best-effort audio session configuration
        }
    }

    private func subscribeToSignals(client: FluxMaxClient) {
        signalCancellable?.cancel()
        signalCancellable = client.callSignalSubject
            .receive(on: DispatchQueue.main)
            .sink { [weak self] signal in
                self?.handleIncomingSignal(signal)
            }
    }

    private func handleIncomingSignal(_ signal: MaxCallSignal) {
        guard let currentCallId = activeCallId,
              signal.callId.isEmpty || signal.callId == currentCallId else { return }
        switch signal.kind.uppercased() {
        case "OFFER":
            if !signal.sdp.isEmpty {
                let b64 = Data(signal.sdp.utf8).base64EncodedString()
                runJs("window.__fluxOnRemoteOffer && window.__fluxOnRemoteOffer('\(b64)');")
            }
        case "ANSWER":
            if !signal.sdp.isEmpty {
                let b64 = Data(signal.sdp.utf8).base64EncodedString()
                runJs("window.__fluxOnRemoteAnswer && window.__fluxOnRemoteAnswer('\(b64)');")
            }
        case "ICE":
            if !signal.iceCandidate.isEmpty {
                let payload: [String: Any] = [
                    "candidate": signal.iceCandidate,
                    "sdpMid": signal.iceSdpMid,
                    "sdpMLineIndex": Int(signal.iceSdpMLineIndex)
                ]
                if let data = try? JSONSerialization.data(withJSONObject: payload),
                   let b64 = String(data: data, encoding: .utf8).map({ Data($0.utf8).base64EncodedString() }) {
                    runJs("window.__fluxOnRemoteIce && window.__fluxOnRemoteIce('\(b64)');")
                }
            }
        case "ICE_BATCH":
            for item in signal.iceBatch where !item.candidate.isEmpty {
                let payload: [String: Any] = [
                    "candidate": item.candidate,
                    "sdpMid": item.sdpMid,
                    "sdpMLineIndex": Int(item.sdpMLineIndex)
                ]
                if let data = try? JSONSerialization.data(withJSONObject: payload),
                   let b64 = String(data: data, encoding: .utf8).map({ Data($0.utf8).base64EncodedString() }) {
                    runJs("window.__fluxOnRemoteIce && window.__fluxOnRemoteIce('\(b64)');")
                }
            }
        default:
            break
        }
    }

    private func ensureWebViewAndBoot(call: FluxActiveCall, client: FluxMaxClient) {
        let config = WKWebViewConfiguration()
        config.allowsInlineMediaPlayback = true
        config.mediaTypesRequiringUserActionForPlayback = []
        let controller = WKUserContentController()
        controller.add(self, name: "fluxCallBridge")
        config.userContentController = controller

        let wv = WKWebView(frame: CGRect(x: 0, y: 0, width: 320, height: 568), configuration: config)
        wv.isOpaque = false
        wv.backgroundColor = .clear
        wv.scrollView.backgroundColor = .clear
        wv.scrollView.isScrollEnabled = false
        wv.uiDelegate = self
        self.webView = wv
        self.isPageReady = false

        var iceList: [[String: Any]] = call.iceServers.compactMap { s in
            guard !s.urls.isEmpty else { return nil }
            var d: [String: Any] = ["urls": s.urls]
            if !s.username.isEmpty { d["username"] = s.username }
            if !s.credential.isEmpty { d["credential"] = s.credential }
            return d
        }
        iceList.append(["urls": ["stun:stun.l.google.com:19302", "stun:stun1.l.google.com:19302"]])

        let bootPayload: [String: Any] = [
            "isOutgoing": call.isOutgoing,
            "isVideo": call.isVideo,
            "iceServers": iceList
        ]
        let bootData = (try? JSONSerialization.data(withJSONObject: bootPayload)) ?? Data("{}".utf8)
        let bootB64 = bootData.base64EncodedString()

        let html = """
        <!doctype html>
        <html>
        <head>
        <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
        <style>
          html,body{margin:0;padding:0;width:100%;height:100%;background:transparent;overflow:hidden;}
          #remoteVideo{position:fixed;inset:0;width:100%;height:100%;object-fit:cover;background:transparent;opacity:0;transition:opacity 0.25s ease;}
          #remoteVideo.visible{opacity:1;}
          #localVideo{position:fixed;top:76px;right:16px;width:108px;height:152px;border-radius:16px;object-fit:cover;transform:none;background:#101420;box-shadow:0 8px 24px rgba(0,0,0,0.45);border:1.5px solid rgba(255,255,255,0.28);opacity:0;transition:opacity 0.25s ease;z-index:5;}
          #localVideo.visible{opacity:1;}
          #remoteAudio{display:none;}
        </style>
        </head>
        <body>
          <video id="remoteVideo" autoplay playsinline></video>
          <video id="localVideo" autoplay muted playsinline></video>
          <audio id="remoteAudio" autoplay playsinline></audio>
          <script>
          (function() {
            const bridge = window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.fluxCallBridge;
            const post = (type, data) => { try { bridge && bridge.postMessage({ type, data: data || {} }); } catch(e) {} };
            const b64Decode = (s) => {
              const bin = atob(s);
              const bytes = new Uint8Array(bin.length);
              for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
              return new TextDecoder().decode(bytes);
            };
            const boot = JSON.parse(b64Decode('\(bootB64)'));
            let pc = null;
            let localStream = null;
            let rawCameraVideoTrack = null;
            let mirrorCleanup = null;
            let facingMode = 'user';
            let pendingIce = [];
            let remoteDescSet = false;
            const rv = document.getElementById('remoteVideo');
            const lv = document.getElementById('localVideo');
            const ra = document.getElementById('remoteAudio');

            function stopMirrorPipeline() {
              if (mirrorCleanup) {
                try { mirrorCleanup(); } catch(e) {}
                mirrorCleanup = null;
              }
              if (rawCameraVideoTrack) {
                try { rawCameraVideoTrack.stop(); } catch(e) {}
                rawCameraVideoTrack = null;
              }
            }

            async function normalizeOutgoingVideoTrack(rawTrack, isFront) {
              stopMirrorPipeline();
              rawCameraVideoTrack = rawTrack;
              if (!isFront) {
                return rawTrack;
              }
              try {
                const helperVideo = document.createElement('video');
                helperVideo.muted = true;
                helperVideo.playsInline = true;
                helperVideo.autoplay = true;
                helperVideo.srcObject = new MediaStream([rawTrack]);
                await helperVideo.play().catch(() => {});
                const settings = rawTrack.getSettings ? rawTrack.getSettings() : {};
                const w = settings.width || helperVideo.videoWidth || 640;
                const h = settings.height || helperVideo.videoHeight || 480;
                const canvas = document.createElement('canvas');
                canvas.width = w;
                canvas.height = h;
                const ctx = canvas.getContext('2d');
                if (!ctx || !canvas.captureStream) {
                  return rawTrack;
                }
                let active = true;
                let timerId = null;
                const drawFrame = () => {
                  if (!active || rawTrack.readyState !== 'live') return;
                  if (helperVideo.videoWidth > 0 && helperVideo.videoHeight > 0 &&
                      (canvas.width !== helperVideo.videoWidth || canvas.height !== helperVideo.videoHeight)) {
                    canvas.width = helperVideo.videoWidth;
                    canvas.height = helperVideo.videoHeight;
                  }
                  ctx.save();
                  ctx.translate(canvas.width, 0);
                  ctx.scale(-1, 1);
                  ctx.drawImage(helperVideo, 0, 0, canvas.width, canvas.height);
                  ctx.restore();
                  timerId = setTimeout(drawFrame, 40);
                };
                drawFrame();
                const outStream = canvas.captureStream(24);
                const outTrack = outStream.getVideoTracks()[0];
                if (!outTrack) {
                  active = false;
                  if (timerId) clearTimeout(timerId);
                  return rawTrack;
                }
                mirrorCleanup = () => {
                  active = false;
                  if (timerId) clearTimeout(timerId);
                  try { helperVideo.pause(); helperVideo.srcObject = null; } catch(e) {}
                  try { outTrack.stop(); } catch(e) {}
                };
                return outTrack;
              } catch (e) {
                return rawTrack;
              }
            }

            async function ensureLocalStream(videoOn) {
              if (localStream) return localStream;
              let rawStream = null;
              try {
                rawStream = await navigator.mediaDevices.getUserMedia({
                  audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true },
                  video: videoOn ? { facingMode: facingMode, width: { ideal: 640 }, height: { ideal: 480 } } : false
                });
              } catch (e) {
                if (videoOn) {
                  try {
                    rawStream = await navigator.mediaDevices.getUserMedia({ audio: true, video: false });
                  } catch (e2) {
                    post('error', { message: String(e2) });
                    return null;
                  }
                } else {
                  post('error', { message: String(e) });
                  return null;
                }
              }
              localStream = new MediaStream();
              rawStream.getAudioTracks().forEach(t => localStream.addTrack(t));
              const rawV = rawStream.getVideoTracks()[0];
              if (rawV && videoOn) {
                const outV = await normalizeOutgoingVideoTrack(rawV, facingMode === 'user');
                localStream.addTrack(outV);
                lv.srcObject = localStream;
                lv.style.transform = 'none';
                lv.classList.add('visible');
                post('localVideo', { active: true });
              }
              return localStream;
            }

            async function ensurePc() {
              if (pc) return pc;
              pc = new RTCPeerConnection({ iceServers: boot.iceServers || [] });
              const stream = await ensureLocalStream(!!boot.isVideo);
              if (stream) {
                stream.getTracks().forEach(t => pc.addTrack(t, stream));
              }
              pc.onicecandidate = (ev) => {
                if (ev.candidate && ev.candidate.candidate) {
                  post('ice', {
                    candidate: ev.candidate.candidate,
                    sdpMid: ev.candidate.sdpMid || '',
                    sdpMLineIndex: ev.candidate.sdpMLineIndex || 0
                  });
                }
              };
              pc.oniceconnectionstatechange = () => {
                const st = pc.iceConnectionState;
                post('state', { state: st });
                if (st === 'connected' || st === 'completed') {
                  post('connected', {});
                }
              };
              pc.onconnectionstatechange = () => {
                const st = pc.connectionState;
                post('state', { state: st });
                if (st === 'connected') {
                  post('connected', {});
                }
              };
              pc.ontrack = (ev) => {
                const stream = (ev.streams && ev.streams[0]) || new MediaStream([ev.track]);
                if (ev.track.kind === 'video') {
                  rv.srcObject = stream;
                  const updateVis = () => {
                    const hasLive = ev.track.readyState === 'live' && !ev.track.muted;
                    rv.classList.toggle('visible', hasLive);
                    post('remoteVideo', { active: hasLive });
                  };
                  ev.track.onunmute = updateVis;
                  ev.track.onmute = updateVis;
                  ev.track.onended = () => { rv.classList.remove('visible'); post('remoteVideo', { active: false }); };
                  rv.play().catch(() => {});
                  updateVis();
                } else {
                  ra.srcObject = stream;
                  ra.play().catch(() => {});
                }
                post('connected', {});
              };
              return pc;
            }

            async function flushIce() {
              if (!pc || !remoteDescSet) return;
              while (pendingIce.length > 0) {
                const c = pendingIce.shift();
                try { await pc.addIceCandidate(new RTCIceCandidate(c)); } catch(e) {}
              }
            }

            window.__fluxStartOutgoing = async () => {
              const p = await ensurePc();
              const offer = await p.createOffer({ offerToReceiveAudio: true, offerToReceiveVideo: !!boot.isVideo });
              await p.setLocalDescription(offer);
              post('offer', { sdp: offer.sdp || '' });
            };

            window.__fluxOnRemoteOffer = async (b64Sdp) => {
              const sdp = b64Decode(b64Sdp);
              const p = await ensurePc();
              await p.setRemoteDescription(new RTCSessionDescription({ type: 'offer', sdp }));
              remoteDescSet = true;
              await flushIce();
              const answer = await p.createAnswer();
              await p.setLocalDescription(answer);
              post('answer', { sdp: answer.sdp || '' });
            };

            window.__fluxOnRemoteAnswer = async (b64Sdp) => {
              if (!pc) return;
              const sdp = b64Decode(b64Sdp);
              await pc.setRemoteDescription(new RTCSessionDescription({ type: 'answer', sdp }));
              remoteDescSet = true;
              await flushIce();
            };

            window.__fluxOnRemoteIce = async (b64Json) => {
              const obj = JSON.parse(b64Decode(b64Json));
              if (!pc || !remoteDescSet) {
                pendingIce.push(obj);
              } else {
                try { await pc.addIceCandidate(new RTCIceCandidate(obj)); } catch(e) {}
              }
            };

            window.__fluxSetMuted = (muted) => {
              if (!localStream) return;
              localStream.getAudioTracks().forEach(t => { t.enabled = !muted; });
            };

            window.__fluxSetVideoEnabled = async (enabled) => {
              if (!localStream) return;
              const vTracks = localStream.getVideoTracks();
              if (vTracks.length > 0) {
                vTracks.forEach(t => { t.enabled = !!enabled; });
                if (rawCameraVideoTrack) rawCameraVideoTrack.enabled = !!enabled;
                lv.classList.toggle('visible', !!enabled);
              } else if (enabled && pc) {
                try {
                  const camStream = await navigator.mediaDevices.getUserMedia({ video: { facingMode } });
                  const rawTrack = camStream.getVideoTracks()[0];
                  if (rawTrack) {
                    const track = await normalizeOutgoingVideoTrack(rawTrack, facingMode === 'user');
                    localStream.addTrack(track);
                    pc.addTrack(track, localStream);
                    lv.srcObject = localStream;
                    lv.style.transform = 'none';
                    lv.classList.add('visible');
                  }
                } catch(e) {}
              }
            };

            window.__fluxSwitchCamera = async () => {
              if (!pc || !localStream) return;
              facingMode = (facingMode === 'user') ? 'environment' : 'user';
              try {
                const camStream = await navigator.mediaDevices.getUserMedia({ video: { facingMode } });
                const rawTrack = camStream.getVideoTracks()[0];
                if (!rawTrack) return;
                const oldTracks = localStream.getVideoTracks();
                const newTrack = await normalizeOutgoingVideoTrack(rawTrack, facingMode === 'user');
                const sender = pc.getSenders().find(s => s.track && s.track.kind === 'video');
                if (sender) {
                  await sender.replaceTrack(newTrack);
                }
                oldTracks.forEach(t => { if (t !== newTrack) { try { t.stop(); } catch(e) {} localStream.removeTrack(t); } });
                localStream.addTrack(newTrack);
                lv.srcObject = localStream;
                lv.style.transform = 'none';
              } catch(e) {}
            };

            window.__fluxSetNoiseSuppression = async (enabled) => {
              if (!localStream) return;
              const tracks = localStream.getAudioTracks();
              for (const t of tracks) {
                try {
                  if (t.applyConstraints) {
                    await t.applyConstraints({
                      noiseSuppression: !!enabled,
                      echoCancellation: !!enabled,
                      autoGainControl: !!enabled
                    });
                  }
                } catch(e) {}
              }
              post('noiseSuppression', { enabled: !!enabled });
            };

            let screenStream = null;
            window.__fluxSetScreenShare = async (enabled) => {
              if (!pc) return;
              if (!enabled) {
                try { if (screenStream) screenStream.getTracks().forEach(t => t.stop()); } catch(e) {}
                screenStream = null;
                lv.style.transform = 'none';
                if (localStream) {
                  const camTrack = localStream.getVideoTracks()[0];
                  const sender = pc.getSenders().find(s => s.track && s.track.kind === 'video');
                  if (sender && camTrack) {
                    try { await sender.replaceTrack(camTrack); } catch(e) {}
                    lv.srcObject = localStream;
                  }
                }
                post('screenShare', { active: false });
                return;
              }
              if (!navigator.mediaDevices || !navigator.mediaDevices.getDisplayMedia) {
                post('screenShare', { active: false, message: 'Демонстрация экрана ограничена WebKit на этом iOS' });
                return;
              }
              try {
                screenStream = await navigator.mediaDevices.getDisplayMedia({ video: true, audio: false });
                const track = screenStream.getVideoTracks()[0];
                if (!track) {
                  post('screenShare', { active: false });
                  return;
                }
                const sender = pc.getSenders().find(s => s.track && s.track.kind === 'video');
                if (sender) {
                  await sender.replaceTrack(track);
                } else {
                  pc.addTrack(track, screenStream);
                }
                lv.srcObject = screenStream;
                lv.style.transform = 'none';
                lv.classList.add('visible');
                track.onended = () => { window.__fluxSetScreenShare(false); };
                post('screenShare', { active: true });
              } catch(e) {
                post('screenShare', { active: false, message: 'Не удалось запустить демонстрацию экрана' });
              }
            };

            window.__fluxHangup = () => {
              stopMirrorPipeline();
              try { if (screenStream) screenStream.getTracks().forEach(t => t.stop()); } catch(e) {}
              try { if (localStream) localStream.getTracks().forEach(t => t.stop()); } catch(e) {}
              try { if (pc) pc.close(); } catch(e) {}
              pc = null;
              localStream = null;
              screenStream = null;
            };

            post('ready', {});
          })();
          </script>
        </body>
        </html>
        """

        wv.loadHTMLString(html, baseURL: URL(string: "https://calls.max.ru/"))

        if call.isOutgoing {
            runJs("window.__fluxStartOutgoing && window.__fluxStartOutgoing();")
        } else if let pending = client.consumePendingOffer(callId: call.id) {
            handleIncomingSignal(pending)
        }
    }

    private func runJs(_ js: String) {
        if isPageReady, let wv = webView {
            wv.evaluateJavaScript(js, completionHandler: nil)
        } else {
            pendingJsQueue.append(js)
        }
    }

    // MARK: WKUIDelegate (iOS 15+ auto-grant WebRTC mic/cam inside our in-app WKWebView)

    @available(iOS 15.0, *)
    func webView(
        _ webView: WKWebView,
        requestMediaCapturePermissionFor origin: WKSecurityOrigin,
        initiatedByFrame frame: WKFrameInfo,
        type: WKMediaCaptureType,
        decisionHandler: @escaping (WKPermissionDecision) -> Void
    ) {
        decisionHandler(.grant)
    }

    // MARK: WKScriptMessageHandler

    func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
        guard let dict = message.body as? [String: Any],
              let type = dict["type"] as? String else { return }
        let data = dict["data"] as? [String: Any] ?? [:]

        guard let callId = self.activeCallId, let client = self.boundClient else { return }
        switch type {
            case "ready":
                self.isPageReady = true
                let queued = self.pendingJsQueue
                self.pendingJsQueue.removeAll()
                for js in queued {
                    self.webView?.evaluateJavaScript(js, completionHandler: nil)
                }
            case "offer":
                if let sdp = data["sdp"] as? String, !sdp.isEmpty {
                    client.sendCallSignal(
                        peerUserId: self.peerUserId,
                        callId: callId,
                        kind: "OFFER",
                        isVideo: self.isVideoCall,
                        sdp: sdp
                    )
                }
            case "answer":
                if let sdp = data["sdp"] as? String, !sdp.isEmpty {
                    client.sendCallSignal(
                        peerUserId: self.peerUserId,
                        callId: callId,
                        kind: "ANSWER",
                        isVideo: self.isVideoCall,
                        sdp: sdp
                    )
                }
            case "ice":
                if let cand = data["candidate"] as? String, !cand.isEmpty {
                    let mid = data["sdpMid"] as? String ?? ""
                    let idx = data["sdpMLineIndex"] as? Int ?? 0
                    client.sendCallSignal(
                        peerUserId: self.peerUserId,
                        callId: callId,
                        kind: "ICE",
                        isVideo: self.isVideoCall,
                        iceCandidate: cand,
                        iceSdpMid: mid,
                        iceSdpMLineIndex: idx
                    )
                }
            case "connected":
                self.connectionHint = ""
                client.markCallActiveLocal()
            case "remoteVideo":
                self.remoteVideoActive = (data["active"] as? Bool) ?? false
            case "localVideo":
                self.localVideoActive = (data["active"] as? Bool) ?? false
            case "noiseSuppression":
                if let enabled = data["enabled"] as? Bool {
                    self.isNoiseSuppressionEnabled = enabled
                }
            case "screenShare":
                self.isScreenSharing = (data["active"] as? Bool) ?? false
                if let msg = data["message"] as? String, !msg.isEmpty {
                    self.connectionHint = msg
                } else if self.isScreenSharing {
                    self.connectionHint = "Демонстрация экрана активна"
                } else {
                    self.connectionHint = ""
                }
            case "state":
                if let st = data["state"] as? String {
                    if st == "failed" || st == "disconnected" {
                        self.connectionHint = "Переподключение…"
                    } else if st == "connected" || st == "completed" {
                        self.connectionHint = ""
                    }
                }
            case "error":
                if let msg = data["message"] as? String, !msg.isEmpty {
                    self.connectionHint = "Нет доступа к микрофону/камере"
                }
            default:
                break
            }
    }
}

private struct FluxIosWebRtcContainerView: UIViewRepresentable {
    @ObservedObject var session: FluxIosWebRtcSession

    func makeUIView(context: Context) -> UIView {
        let container = UIView()
        container.backgroundColor = .clear
        attachWebView(to: container)
        return container
    }

    func updateUIView(_ uiView: UIView, context: Context) {
        attachWebView(to: uiView)
    }

    private func attachWebView(to container: UIView) {
        guard let wv = session.webView else { return }
        if wv.superview !== container {
            wv.removeFromSuperview()
            wv.translatesAutoresizingMaskIntoConstraints = false
            container.addSubview(wv)
            NSLayoutConstraint.activate([
                wv.leadingAnchor.constraint(equalTo: container.leadingAnchor),
                wv.trailingAnchor.constraint(equalTo: container.trailingAnchor),
                wv.topAnchor.constraint(equalTo: container.topAnchor),
                wv.bottomAnchor.constraint(equalTo: container.bottomAnchor)
            ])
        }
    }
}

// MARK: - Minimized Call Pill (stays over app when user minimizes active call)

struct FluxCallMinimizedPill: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    let call: FluxActiveCall
    let strings: FluxStrings
    let onExpand: () -> Void

    @State private var elapsedSeconds = 0
    private let timer = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    private var statusText: String {
        switch call.phase {
        case .outgoingRinging: return strings.outgoingCall
        case .incomingRinging: return strings.incomingCall
        case .connecting: return strings.exchangingKeys
        case .active: return SharedFormatting.shared.formatDuration(seconds: Int32(elapsedSeconds))
        case .ended: return strings.callEnded
        default: return strings.outgoingCall
        }
    }

    var body: some View {
        VStack {
            HStack(spacing: 12) {
                Circle()
                    .fill(Color.green)
                    .frame(width: 9, height: 9)
                VStack(alignment: .leading, spacing: 1) {
                    Text(call.peerName)
                        .font(.subheadline.bold())
                        .foregroundStyle(.white)
                        .lineLimit(1)
                    Text("\(strings.returnToCall) • \(statusText)")
                        .font(.caption2)
                        .foregroundStyle(.white.opacity(0.85))
                }
                Spacer()
                Button {
                    FluxIosWebRtcSession.shared.teardown()
                    Task { await maxClient.endCall() }
                } label: {
                    Image(systemName: "phone.down.fill")
                        .font(.subheadline.bold())
                        .foregroundStyle(.white)
                        .frame(width: 34, height: 34)
                        .background(Color.red, in: Circle())
                }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .background(
                Capsule()
                    .fill(Color(red: 0.10, green: 0.13, blue: 0.20))
                    .overlay(Capsule().strokeBorder(Color.white.opacity(0.18), lineWidth: 1))
            )
            .shadow(color: Color.black.opacity(0.35), radius: 12, x: 0, y: 6)
            .padding(.horizontal, 20)
            .padding(.top, 8)
            .onTapGesture(perform: onExpand)
            Spacer()
        }
        .onReceive(timer) { _ in
            if call.phase == .active, let start = call.connectedAt {
                elapsedSeconds = max(0, Int(Date().timeIntervalSince(start)))
            }
        }
    }
}

// MARK: - 100% Opaque Fullscreen Call Screen

struct FluxCallOverlayView: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    @ObservedObject private var rtc = FluxIosWebRtcSession.shared
    let call: FluxActiveCall
    let strings: FluxStrings
    let palette: FluxPalette
    @Binding var isMinimized: Bool

    @State private var elapsedSeconds = 0
    @State private var pulse = false

    private let timer = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    var body: some View {
        ZStack {
            // 100% OPAQUE base so chat messages/photos behind can NEVER bleed through
            Color(red: 0.05, green: 0.07, blue: 0.12)
                .ignoresSafeArea()

            LinearGradient(
                colors: [
                    Color(red: 0.07, green: 0.10, blue: 0.18),
                    palette.primary.opacity(0.36),
                    Color(red: 0.05, green: 0.07, blue: 0.12)
                ],
                startPoint: .topLeading,
                endPoint: .bottomTrailing
            )
            .ignoresSafeArea()

            RadialGradient(
                colors: [palette.secondary.opacity(0.28), .clear],
                center: .center,
                startRadius: 20,
                endRadius: 340
            )
            .ignoresSafeArea()

            // Live WebRTC Video + Audio container (transparent when audio-only or remote camera off)
            if rtc.webView != nil {
                FluxIosWebRtcContainerView(session: rtc)
                    .ignoresSafeArea()
                    .allowsHitTesting(false)
            }

            VStack(spacing: 0) {
                HStack {
                    Button {
                        withAnimation(.spring()) { isMinimized = true }
                    } label: {
                        Image(systemName: "chevron.down")
                            .font(.headline)
                            .foregroundStyle(.white)
                            .frame(width: 44, height: 44)
                            .background(Color.black.opacity(0.38), in: Circle())
                    }
                    Spacer()
                    Text(call.isVideo ? "MAX Video" : "MAX Call")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.white.opacity(0.92))
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(Color.black.opacity(0.38), in: Capsule())
                    if call.isVideo && rtc.isCameraEnabled && call.phase != .incomingRinging {
                        Spacer().frame(width: 8)
                        Button {
                            rtc.switchCamera()
                        } label: {
                            Image(systemName: "arrow.triangle.2.circlepath.camera.fill")
                                .font(.subheadline)
                                .foregroundStyle(.white)
                                .frame(width: 38, height: 38)
                                .background(Color.black.opacity(0.38), in: Circle())
                        }
                    }
                }
                .padding(.horizontal, 20)
                .padding(.top, 14)

                Spacer()

                // Show peer avatar & name when audio-only OR remote camera is off
                if !call.isVideo || !rtc.remoteVideoActive {
                    ZStack {
                        if call.phase != .active {
                            Circle()
                                .stroke(palette.primary.opacity(0.42), lineWidth: 2)
                                .frame(width: 170, height: 170)
                                .scaleEffect(pulse ? 1.25 : 0.94)
                                .opacity(pulse ? 0.15 : 0.65)
                            Circle()
                                .fill(palette.primary.opacity(0.22))
                                .frame(width: 146, height: 146)
                                .scaleEffect(pulse ? 1.12 : 0.98)
                        }

                        let peerAvatar = call.peerAvatarUrl ?? maxClient.chats.first(where: { $0.peerUserId == call.peerUserId })?.avatarUrl
                        FluxAvatarView(
                            urlString: peerAvatar,
                            initials: String(call.peerName.prefix(1)),
                            size: 120,
                            palette: palette,
                            isOnline: call.phase == .active
                        )
                        .shadow(color: palette.primary.opacity(0.45), radius: 22, x: 0, y: 10)
                    }
                    .onAppear {
                        withAnimation(.easeInOut(duration: 1.35).repeatForever(autoreverses: true)) {
                            pulse = true
                        }
                    }

                    Spacer().frame(height: 24)

                    Text(call.peerName)
                        .font(.system(size: 28, weight: .bold, design: .rounded))
                        .foregroundStyle(.white)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 24)

                    Spacer().frame(height: 8)
                }

                Text(rtc.connectionHint.isEmpty ? statusText : rtc.connectionHint)
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(.white.opacity(0.92))
                    .padding(.horizontal, 14)
                    .padding(.vertical, 6)
                    .background(Color.black.opacity(0.40), in: Capsule())

                Spacer()

                if call.phase != .incomingRinging {
                    HStack(spacing: 10) {
                        Button {
                            rtc.toggleNoiseSuppression()
                        } label: {
                            Label(
                                rtc.isNoiseSuppressionEnabled ? "Шумоподавление: вкл" : "Шумоподавление: выкл",
                                systemImage: rtc.isNoiseSuppressionEnabled ? "waveform.badge.mic" : "waveform"
                            )
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(rtc.isNoiseSuppressionEnabled ? Color.white : Color.white.opacity(0.75))
                            .padding(.horizontal, 12)
                            .padding(.vertical, 8)
                            .background(
                                rtc.isNoiseSuppressionEnabled ? palette.primary.opacity(0.65) : Color.black.opacity(0.42),
                                in: Capsule()
                            )
                        }
                        .buttonStyle(.plain)

                        if call.isVideo {
                            Button {
                                rtc.toggleScreenShare()
                            } label: {
                                Label(
                                    rtc.isScreenSharing ? "Стоп экран" : "Экран",
                                    systemImage: rtc.isScreenSharing ? "rectangle.inset.filled.on.rectangle" : "rectangle.on.rectangle"
                                )
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(.white)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 8)
                                .background(
                                    rtc.isScreenSharing ? Color.green.opacity(0.75) : Color.black.opacity(0.42),
                                    in: Capsule()
                                )
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.bottom, 12)
                }

                HStack(spacing: call.isVideo ? 16 : 24) {
                    if call.phase == .incomingRinging {
                        callControlButton(
                            icon: "phone.down.fill",
                            label: strings.declineCall,
                            bg: .red
                        ) {
                            rtc.teardown()
                            Task { await maxClient.endCall() }
                        }
                        callControlButton(
                            icon: call.isVideo ? "video.fill" : "phone.fill",
                            label: strings.acceptCall,
                            bg: Color(red: 0.18, green: 0.72, blue: 0.36)
                        ) {
                            Task { await maxClient.acceptCall() }
                        }
                    } else {
                        callControlButton(
                            icon: rtc.isMuted ? "mic.slash.fill" : "mic.fill",
                            label: strings.muteMic,
                            bg: rtc.isMuted ? .white : Color.white.opacity(0.20),
                            fg: rtc.isMuted ? .black : .white
                        ) {
                            rtc.toggleMute()
                        }
                        if call.isVideo {
                            callControlButton(
                                icon: rtc.isCameraEnabled ? "video.fill" : "video.slash.fill",
                                label: "Камера",
                                bg: rtc.isCameraEnabled ? .white : Color.white.opacity(0.20),
                                fg: rtc.isCameraEnabled ? .black : .white
                            ) {
                                rtc.toggleCamera()
                            }
                        }
                        callControlButton(
                            icon: rtc.isSpeaker ? "speaker.wave.3.fill" : "speaker.wave.2.fill",
                            label: strings.speakerOn,
                            bg: rtc.isSpeaker ? .white : Color.white.opacity(0.20),
                            fg: rtc.isSpeaker ? .black : .white
                        ) {
                            rtc.toggleSpeaker()
                        }
                        callControlButton(
                            icon: "phone.down.fill",
                            label: strings.endCall,
                            bg: .red
                        ) {
                            rtc.teardown()
                            Task { await maxClient.endCall() }
                        }
                    }
                }
                .padding(.horizontal, 20)
                .padding(.vertical, 16)
                .background(Color.black.opacity(0.44), in: RoundedRectangle(cornerRadius: 32, style: .continuous))
                .padding(.horizontal, 18)
                .padding(.bottom, 30)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .onReceive(timer) { _ in
            if call.phase == .active, let start = call.connectedAt {
                elapsedSeconds = max(0, Int(Date().timeIntervalSince(start)))
            }
        }
    }

    private var statusText: String {
        switch call.phase {
        case .outgoingRinging: return strings.outgoingCall
        case .incomingRinging: return strings.incomingCall
        case .connecting: return strings.exchangingKeys
        case .active: return SharedFormatting.shared.formatDuration(seconds: Int32(elapsedSeconds))
        case .ended: return strings.callEnded
        default: return strings.outgoingCall
        }
    }

    private func callControlButton(
        icon: String,
        label: String,
        bg: Color,
        fg: Color = .white,
        action: @escaping () -> Void
    ) -> some View {
        VStack(spacing: 6) {
            Button(action: action) {
                Image(systemName: icon)
                    .font(.title3.weight(.semibold))
                    .foregroundStyle(fg)
                    .frame(width: 58, height: 58)
                    .background(bg, in: Circle())
            }
            Text(label)
                .font(.caption2)
                .foregroundStyle(.white.opacity(0.90))
                .lineLimit(1)
        }
    }
}

// MARK: - Group Video Conference & Join Link Room

struct FluxGroupCallRoomView: View {
    @EnvironmentObject private var maxClient: FluxMaxClient
    let call: FluxGroupCallItem
    let palette: FluxPalette

    @State private var copiedBanner = false

    var body: some View {
        NavigationStack {
            ZStack {
                Color(.systemGroupedBackground).ignoresSafeArea()

                ScrollView {
                    VStack(spacing: 16) {
                        // Status header card
                        VStack(spacing: 8) {
                            HStack(spacing: 8) {
                                Circle()
                                    .fill(Color.green)
                                    .frame(width: 9, height: 9)
                                Text(call.statusText.isEmpty ? "Подключено" : call.statusText)
                                    .font(.caption.bold())
                                    .foregroundStyle(palette.primary)
                                Spacer()
                                Button {
                                    maxClient.refreshGroupCallMembers()
                                } label: {
                                    Image(systemName: "arrow.clockwise")
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(palette.primary)
                                }
                            }
                            Text(call.title.isEmpty ? "Видеоконференция MAX" : call.title)
                                .font(.title3.bold())
                                .frame(maxWidth: .infinity, alignment: .leading)
                        }
                        .padding(16)
                        .fluxCard(cornerRadius: 20)

                        // Copyable / Shareable Join Link Card
                        if !call.joinLink.isEmpty {
                            VStack(alignment: .leading, spacing: 10) {
                                Label("Ссылка на конференцию", systemImage: "link")
                                    .font(.caption.bold())
                                    .foregroundStyle(palette.primary)

                                Text(call.joinLink)
                                    .font(.footnote.monospaced())
                                    .foregroundStyle(.primary)
                                    .textSelection(.enabled)
                                    .lineLimit(2)

                                HStack(spacing: 10) {
                                    Button {
                                        UIPasteboard.general.string = call.joinLink
                                        copiedBanner = true
                                        DispatchQueue.main.asyncAfter(deadline: .now() + 2) {
                                            copiedBanner = false
                                        }
                                    } label: {
                                        Label(copiedBanner ? "Скопировано" : "Копировать", systemImage: copiedBanner ? "checkmark" : "doc.on.doc")
                                            .font(.caption.bold())
                                            .frame(maxWidth: .infinity)
                                            .padding(.vertical, 9)
                                            .background(palette.primary.opacity(0.14), in: RoundedRectangle(cornerRadius: 12))
                                            .foregroundStyle(palette.primary)
                                    }
                                    .buttonStyle(.plain)

                                    if let shareUrl = URL(string: call.joinLink) {
                                        ShareLink(item: shareUrl) {
                                            Label("Поделиться", systemImage: "square.and.arrow.up")
                                                .font(.caption.bold())
                                                .frame(maxWidth: .infinity)
                                                .padding(.vertical, 9)
                                                .background(palette.primary, in: RoundedRectangle(cornerRadius: 12))
                                                .foregroundStyle(.white)
                                        }
                                    }
                                }
                            }
                            .padding(16)
                            .fluxCard(cornerRadius: 20)
                        }

                        // Participants
                        VStack(alignment: .leading, spacing: 10) {
                            Text("Участники (\(max(1, call.participants.count)))")
                                .font(.subheadline.bold())
                                .foregroundStyle(.secondary)

                            if call.participants.isEmpty {
                                HStack(spacing: 10) {
                                    FluxAvatarView(
                                        urlString: maxClient.me.avatarUrl,
                                        initials: String(maxClient.me.fullName.prefix(1)).uppercased(),
                                        size: 40,
                                        palette: palette,
                                        isOnline: true
                                    )
                                    Text(maxClient.me.fullName.isEmpty ? "Вы" : maxClient.me.fullName)
                                        .font(.subheadline.weight(.semibold))
                                    Spacer()
                                    if call.isHost {
                                        Text("Организатор")
                                            .font(.caption2.bold())
                                            .padding(.horizontal, 8)
                                            .padding(.vertical, 3)
                                            .background(palette.primary.opacity(0.15), in: Capsule())
                                            .foregroundStyle(palette.primary)
                                    }
                                }
                            } else {
                                ForEach(call.participants) { p in
                                    HStack(spacing: 12) {
                                        FluxAvatarView(
                                            urlString: p.avatarUrl,
                                            initials: String(p.displayName.prefix(1)).uppercased(),
                                            size: 40,
                                            palette: palette,
                                            isOnline: p.isSpeaking
                                        )
                                        VStack(alignment: .leading, spacing: 2) {
                                            HStack(spacing: 6) {
                                                Text(p.displayName.isEmpty ? "Участник" : p.displayName)
                                                    .font(.subheadline.weight(.semibold))
                                                if p.isHost {
                                                    Text("Хост")
                                                        .font(.system(size: 10, weight: .bold))
                                                        .padding(.horizontal, 6)
                                                        .padding(.vertical, 2)
                                                        .background(palette.primary.opacity(0.16), in: Capsule())
                                                        .foregroundStyle(palette.primary)
                                                }
                                            }
                                            Text(p.isScreenSharing ? "Показывает экран" : (p.isSpeaking ? "Говорит…" : "В комнате"))
                                                .font(.caption2)
                                                .foregroundStyle(p.isScreenSharing || p.isSpeaking ? palette.primary : .secondary)
                                        }
                                        Spacer()
                                        HStack(spacing: 8) {
                                            if p.isScreenSharing {
                                                Image(systemName: "rectangle.inset.filled.on.rectangle")
                                                    .foregroundStyle(.green)
                                            }
                                            if p.isVideoEnabled {
                                                Image(systemName: "video.fill")
                                                    .foregroundStyle(palette.primary)
                                            }
                                            Image(systemName: p.isMuted ? "mic.slash.fill" : "mic.fill")
                                                .foregroundStyle(p.isMuted ? .red : .green)
                                        }
                                        .font(.caption)
                                    }
                                    .padding(.vertical, 4)
                                }
                            }
                        }
                        .padding(16)
                        .fluxCard(cornerRadius: 20)

                        // Controls Grid
                        LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                            groupToggleTile(
                                title: call.isMuted ? "Микрофон выкл" : "Микрофон вкл",
                                icon: call.isMuted ? "mic.slash.fill" : "mic.fill",
                                active: !call.isMuted
                            ) {
                                maxClient.updateGroupCallControls(isMuted: !call.isMuted)
                            }
                            groupToggleTile(
                                title: call.isCameraEnabled ? "Камера вкл" : "Камера выкл",
                                icon: call.isCameraEnabled ? "video.fill" : "video.slash.fill",
                                active: call.isCameraEnabled
                            ) {
                                maxClient.updateGroupCallControls(isCameraEnabled: !call.isCameraEnabled)
                            }
                            groupToggleTile(
                                title: call.isScreenSharing ? "Экран: вкл" : "Демонстр. экрана",
                                icon: "rectangle.on.rectangle",
                                active: call.isScreenSharing
                            ) {
                                maxClient.updateGroupCallControls(isScreenSharing: !call.isScreenSharing)
                            }
                            groupToggleTile(
                                title: call.isNoiseSuppressionEnabled ? "Шумоподавл.: вкл" : "Шумоподавл.: выкл",
                                icon: "waveform.badge.mic",
                                active: call.isNoiseSuppressionEnabled
                            ) {
                                maxClient.updateGroupCallControls(isNoiseSuppressionEnabled: !call.isNoiseSuppressionEnabled)
                            }
                        }

                        // Leave / End
                        HStack(spacing: 12) {
                            Button {
                                maxClient.leaveGroupVideoCall(endForAll: false)
                            } label: {
                                Label("Выйти", systemImage: "phone.down.fill")
                                    .font(.subheadline.bold())
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 14)
                                    .background(Color.red.opacity(0.15), in: RoundedRectangle(cornerRadius: 16))
                                    .foregroundStyle(.red)
                            }
                            .buttonStyle(.plain)

                            if call.isHost {
                                Button {
                                    maxClient.leaveGroupVideoCall(endForAll: true)
                                } label: {
                                    Label("Завершить всем", systemImage: "xmark.circle.fill")
                                        .font(.subheadline.bold())
                                        .frame(maxWidth: .infinity)
                                        .padding(.vertical, 14)
                                        .background(Color.red, in: RoundedRectangle(cornerRadius: 16))
                                        .foregroundStyle(.white)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                    .padding(16)
                }
            }
            .navigationTitle("Групповой звонок")
            .navigationBarTitleDisplayMode(.inline)
        }
    }

    private func groupToggleTile(title: String, icon: String, active: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 8) {
                Image(systemName: icon)
                    .font(.subheadline.bold())
                    .foregroundStyle(active ? .white : palette.primary)
                Text(title)
                    .font(.caption.weight(.semibold))
                    .foregroundStyle(active ? .white : .primary)
                    .lineLimit(1)
                Spacer()
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 12)
            .background(
                active ? AnyShapeStyle(palette.primary) : AnyShapeStyle(Color(.secondarySystemBackground)),
                in: RoundedRectangle(cornerRadius: 14, style: .continuous)
            )
        }
        .buttonStyle(.plain)
    }
}
