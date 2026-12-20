package com.example.data

import android.content.Context
import android.media.AudioManager
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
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
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

enum class WebRtcIcePhase {
    IDLE,
    GATHERING,
    CONNECTING,
    CONNECTED,
    NAT_BLOCKED_FAILED,
    CLOSED
}

/**
 * 1-on-1 P2P WebRTC voice & video engine using public Google STUN ICE servers ($0 Spark compatible).
 *
 * When both devices sit behind restrictive carrier symmetric NATs without a paid TURN relay server,
 * [WebRtcIcePhase.NAT_BLOCKED_FAILED] is surfaced clearly so the user knows why P2P failed.
 */
class WebRtcCallManager(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    val eglBase: EglBase = EglBase.create()

    private val _icePhase = MutableStateFlow(WebRtcIcePhase.IDLE)
    val icePhase: StateFlow<WebRtcIcePhase> = _icePhase.asStateFlow()

    private val _diagnosticNote = MutableStateFlow("")
    val diagnosticNote: StateFlow<String> = _diagnosticNote.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(false)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    private val _hasRemoteVideo = MutableStateFlow(false)
    val hasRemoteVideo: StateFlow<Boolean> = _hasRemoteVideo.asStateFlow()

    private val _isCameraOff = MutableStateFlow(false)
    val isCameraOff: StateFlow<Boolean> = _isCameraOff.asStateFlow()

    private val _isFrontCamera = MutableStateFlow(true)
    val isFrontCamera: StateFlow<Boolean> = _isFrontCamera.asStateFlow()

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var remoteVideoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private var localRenderer: SurfaceViewRenderer? = null
    private var remoteRenderer: SurfaceViewRenderer? = null

    private var localCandidateCallback: ((IceCandidate) -> Unit)? = null
    private var connectionFailedCallback: ((String) -> Unit)? = null
    private var sessionGeneration: Long = 0L
    private var remoteDescriptionSet = false
    private val pendingRemoteIce = mutableListOf<IceCandidate>()
    private var iceRestartAttempted = false

    private fun ensureFactory(): PeerConnectionFactory {
        factory?.let { return it }
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(appContext)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
        )
        val created = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .createPeerConnectionFactory()
        factory = created
        return created
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer) {
        if (localRenderer !== renderer) {
            localRenderer = renderer
            localVideoTrack?.addSink(renderer)
        }
    }

    fun attachRemoteRenderer(renderer: SurfaceViewRenderer) {
        if (remoteRenderer !== renderer) {
            remoteRenderer = renderer
            remoteVideoTrack?.addSink(renderer)
        }
    }

    fun startSession(
        isVideo: Boolean,
        relayConfig: CallRelayConfig = CallRelayConfig(),
        onLocalIceCandidate: (IceCandidate) -> Unit,
        onConnectionFailed: (String) -> Unit
    ) {
        closeSession()
        val generation = ++sessionGeneration
        iceRestartAttempted = false
        localCandidateCallback = onLocalIceCandidate
        connectionFailedCallback = onConnectionFailed
        _icePhase.value = WebRtcIcePhase.GATHERING
        _diagnosticNote.value = if (relayConfig.isConfigured) {
            "Using STUN + custom TURN relay server"
        } else {
            "Using public STUN ICE servers (stun.l.google.com:19302)"
        }
        _isMuted.value = false
        _isCameraOff.value = false
        _isFrontCamera.value = true
        setSpeakerphone(isVideo)

        val pcFactory = ensureFactory()
        val iceServers = buildList {
            add(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer())
            add(PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer())
            add(PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer())
            if (relayConfig.isConfigured) {
                val turnBuilder = PeerConnection.IceServer.builder(relayConfig.turnUrl.trim())
                if (relayConfig.turnUsername.isNotBlank()) {
                    turnBuilder.setUsername(relayConfig.turnUsername.trim())
                }
                if (relayConfig.turnCredential.isNotBlank()) {
                    turnBuilder.setPassword(relayConfig.turnCredential.trim())
                }
                add(turnBuilder.createIceServer())
            }
        }
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        val pc = pcFactory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                localCandidateCallback?.invoke(candidate)
            }

            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState) {
                Log.d(TAG, "ICE state -> $newState")
                when (newState) {
                    PeerConnection.IceConnectionState.CHECKING -> {
                        _icePhase.value = WebRtcIcePhase.CONNECTING
                        _diagnosticNote.value = if (relayConfig.isConfigured) {
                            "Negotiating peer route via STUN/TURN..."
                        } else {
                            "Negotiating P2P route via STUN..."
                        }
                    }
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        iceRestartAttempted = false
                        _icePhase.value = WebRtcIcePhase.CONNECTED
                        _diagnosticNote.value = "Encrypted P2P media connected"
                    }
                    PeerConnection.IceConnectionState.FAILED -> {
                        if (!iceRestartAttempted) {
                            iceRestartAttempted = true
                            _icePhase.value = WebRtcIcePhase.CONNECTING
                            _diagnosticNote.value = "Retrying connection (ICE restart)..."
                            try {
                                peerConnection?.restartIce()
                            } catch (e: Exception) {
                                Log.w(TAG, "ICE restart unavailable", e)
                                val reason = "Carrier NAT or firewall blocked P2P connection (add a TURN relay in Settings)."
                                _icePhase.value = WebRtcIcePhase.NAT_BLOCKED_FAILED
                                _diagnosticNote.value = reason
                                if (sessionGeneration == generation) {
                                    connectionFailedCallback?.invoke(reason)
                                }
                            }
                        } else {
                            val reason = if (relayConfig.isConfigured) {
                                "Call connection failed even with TURN relay. Verify relay URL and credentials."
                            } else {
                                "Carrier symmetric NAT or firewall blocked P2P connection. Add a free-tier TURN relay in Settings."
                            }
                            _icePhase.value = WebRtcIcePhase.NAT_BLOCKED_FAILED
                            _diagnosticNote.value = reason
                            if (sessionGeneration == generation) {
                                connectionFailedCallback?.invoke(reason)
                            }
                        }
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        _icePhase.value = WebRtcIcePhase.CONNECTING
                        _diagnosticNote.value = "Reconnecting peer media..."
                    }
                    PeerConnection.IceConnectionState.CLOSED -> {
                        _icePhase.value = WebRtcIcePhase.CLOSED
                    }
                    else -> Unit
                }
            }

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    remoteVideoTrack = track
                    remoteRenderer?.let { track.addSink(it) }
                    _hasRemoteVideo.value = true
                }
            }

            override fun onSignalingChange(p0: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionReceivingChange(p0: Boolean) = Unit
            override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) = Unit
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) = Unit
            override fun onAddStream(p0: MediaStream?) = Unit
            override fun onRemoveStream(p0: MediaStream?) = Unit
            override fun onDataChannel(p0: org.webrtc.DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit
        })

        if (pc == null) {
            val err = "Could not initialize WebRTC PeerConnection."
            _icePhase.value = WebRtcIcePhase.NAT_BLOCKED_FAILED
            _diagnosticNote.value = err
            if (sessionGeneration == generation) {
                connectionFailedCallback?.invoke(err)
            }
            return
        }
        peerConnection = pc

        val aSource = pcFactory.createAudioSource(MediaConstraints())
        audioSource = aSource
        val aTrack = pcFactory.createAudioTrack("pulse_audio", aSource).apply { setEnabled(true) }
        localAudioTrack = aTrack
        pc.addTrack(aTrack, listOf("pulse_stream"))

        if (isVideo) {
            setupLocalVideo(pcFactory, pc)
        }
    }

    private fun setupLocalVideo(pcFactory: PeerConnectionFactory, pc: PeerConnection) {
        try {
            val enumerator = Camera2Enumerator(appContext)
            val deviceNames = enumerator.deviceNames
            val frontCamera = deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
                ?: deviceNames.firstOrNull()
                ?: return

            val capturer = enumerator.createCapturer(frontCamera, null) ?: return
            val helper = SurfaceTextureHelper.create("PulseCaptureThread", eglBase.eglBaseContext)
            val vSource = pcFactory.createVideoSource(capturer.isScreencast)
            capturer.initialize(helper, appContext, vSource.capturerObserver)
            capturer.startCapture(480, 640, 24)

            val vTrack = pcFactory.createVideoTrack("pulse_video", vSource).apply { setEnabled(true) }
            videoCapturer = capturer
            surfaceTextureHelper = helper
            videoSource = vSource
            localVideoTrack = vTrack
            localRenderer?.let { vTrack.addSink(it) }
            pc.addTrack(vTrack, listOf("pulse_stream"))
        } catch (e: Exception) {
            Log.w(TAG, "Camera initialization fallback to audio-only", e)
        }
    }

    fun createOffer(onOfferReady: (String) -> Unit, onError: (String) -> Unit) {
        val pc = peerConnection ?: return onError("PeerConnection not initialized")
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", (localVideoTrack != null).toString()))
        }
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription) {
                pc.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        onOfferReady(desc.description)
                    }

                    override fun onSetFailure(msg: String?) {
                        onError(msg ?: "Failed to set local SDP offer")
                    }
                }, desc)
            }

            override fun onCreateFailure(msg: String?) {
                onError(msg ?: "Failed to create SDP offer")
            }
        }, constraints)
    }

    fun applyRemoteOfferAndCreateAnswer(
        offerSdp: String,
        isVideo: Boolean,
        onAnswerReady: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val pc = peerConnection ?: return onError("PeerConnection not initialized")
        val offer = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                remoteDescriptionSet = true
                flushPendingIce()
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", isVideo.toString()))
                }
                pc.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(answerDesc: SessionDescription) {
                        pc.setLocalDescription(object : SimpleSdpObserver() {
                            override fun onSetSuccess() {
                                onAnswerReady(answerDesc.description)
                            }

                            override fun onSetFailure(msg: String?) {
                                onError(msg ?: "Failed to set local SDP answer")
                            }
                        }, answerDesc)
                    }

                    override fun onCreateFailure(msg: String?) {
                        onError(msg ?: "Failed to create SDP answer")
                    }
                }, constraints)
            }

            override fun onSetFailure(msg: String?) {
                onError(msg ?: "Failed to apply remote offer")
            }
        }, offer)
    }

    fun applyRemoteAnswer(answerSdp: String) {
        if (remoteDescriptionSet || answerSdp.isBlank()) return
        val pc = peerConnection ?: return
        val answer = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                remoteDescriptionSet = true
                flushPendingIce()
            }
        }, answer)
    }

    fun addRemoteIceCandidate(candidate: IceCandidate) {
        val pc = peerConnection
        if (pc != null && remoteDescriptionSet) {
            pc.addIceCandidate(candidate)
        } else {
            pendingRemoteIce.add(candidate)
        }
    }

    private fun flushPendingIce() {
        val pc = peerConnection ?: return
        pendingRemoteIce.forEach { pc.addIceCandidate(it) }
        pendingRemoteIce.clear()
    }

    fun toggleMute() {
        val next = !_isMuted.value
        _isMuted.value = next
        localAudioTrack?.setEnabled(!next)
    }

    fun toggleSpeakerphone() {
        setSpeakerphone(!_isSpeakerOn.value)
    }

    private fun setSpeakerphone(enabled: Boolean) {
        _isSpeakerOn.value = enabled
        audioManager?.let { am ->
            try {
                am.mode = AudioManager.MODE_IN_COMMUNICATION
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = enabled
            } catch (_: Exception) {
            }
        }
    }

    fun toggleCameraEnabled() {
        val nextOff = !_isCameraOff.value
        _isCameraOff.value = nextOff
        localVideoTrack?.setEnabled(!nextOff)
    }

    fun switchCamera() {
        videoCapturer?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFrontFacing: Boolean) {
                _isFrontCamera.value = isFrontFacing
            }

            override fun onCameraSwitchError(errorDescription: String?) {
                Log.w(TAG, "Camera switch error: $errorDescription")
            }
        })
    }

    fun closeSession() {
        sessionGeneration++
        localCandidateCallback = null
        connectionFailedCallback = null
        remoteDescriptionSet = false
        pendingRemoteIce.clear()
        _hasRemoteVideo.value = false
        _isCameraOff.value = false
        _isFrontCamera.value = true
        _icePhase.value = WebRtcIcePhase.IDLE
        _diagnosticNote.value = ""

        try {
            localRenderer?.let { localVideoTrack?.removeSink(it) }
            remoteRenderer?.let { remoteVideoTrack?.removeSink(it) }
        } catch (_: Exception) {
        }
        localRenderer = null
        remoteRenderer = null

        try {
            videoCapturer?.stopCapture()
        } catch (_: Exception) {
        }
        try {
            videoCapturer?.dispose()
        } catch (_: Exception) {
        }
        videoCapturer = null

        try {
            surfaceTextureHelper?.dispose()
        } catch (_: Exception) {
        }
        surfaceTextureHelper = null

        try {
            localVideoTrack?.dispose()
            videoSource?.dispose()
            localAudioTrack?.dispose()
            audioSource?.dispose()
        } catch (_: Exception) {
        }
        localVideoTrack = null
        remoteVideoTrack = null
        videoSource = null
        localAudioTrack = null
        audioSource = null

        try {
            peerConnection?.close()
            peerConnection?.dispose()
        } catch (_: Exception) {
        }
        peerConnection = null

        audioManager?.let { am ->
            try {
                am.mode = AudioManager.MODE_NORMAL
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = false
            } catch (_: Exception) {
            }
        }
    }

    fun release() {
        closeSession()
        try {
            factory?.dispose()
        } catch (_: Exception) {
        }
        factory = null
        try {
            eglBase.release()
        } catch (_: Exception) {
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(msg: String?) = Unit
        override fun onSetFailure(msg: String?) = Unit
    }

    private companion object {
        const val TAG = "PulseWebRTC"
    }
}
