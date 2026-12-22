package com.example.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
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
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.AudioDeviceModule
import org.webrtc.audio.JavaAudioDeviceModule

enum class WebRtcIcePhase {
    IDLE,
    GATHERING,
    CONNECTING,
    CONNECTED,
    NAT_BLOCKED_FAILED,
    CLOSED
}

/**
 * 1-on-1 P2P WebRTC voice & video engine using public Google STUN + OpenRelay TURN fallback
 * (plus optional user-configured TURN relay).
 *
 * Uses [JavaAudioDeviceModule] with `USAGE_VOICE_COMMUNICATION`, Android audio focus, and API 31+
 * `setCommunicationDevice` routing so two-way audio plays reliably across physical devices & emulators.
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
    private var audioDeviceModule: AudioDeviceModule? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var remoteAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var remoteVideoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private var localRenderer: SurfaceViewRenderer? = null
    private var remoteRenderer: SurfaceViewRenderer? = null

    private var localCandidateCallback: ((IceCandidate) -> Unit)? = null
    private var connectionFailedCallback: ((String) -> Unit)? = null

    private val iceLock = Any()
    @Volatile
    private var sessionGeneration: Long = 0L
    @Volatile
    private var remoteDescriptionSet = false
    private val pendingRemoteIce = mutableListOf<IceCandidate>()
    @Volatile
    private var iceRestartAttempted = false

    private var audioFocusRequest: AudioFocusRequest? = null
    @Suppress("DEPRECATION")
    private val legacyAudioFocusListener = AudioManager.OnAudioFocusChangeListener { }

    private fun ensureFactory(): PeerConnectionFactory {
        factory?.let { return it }
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(appContext)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
        )
        val voiceAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val adm = JavaAudioDeviceModule.builder(appContext)
            .setAudioAttributes(voiceAttrs)
            .setUseHardwareAcousticEchoCanceler(JavaAudioDeviceModule.isBuiltInAcousticEchoCancelerSupported())
            .setUseHardwareNoiseSuppressor(JavaAudioDeviceModule.isBuiltInNoiseSuppressorSupported())
            .setAudioRecordErrorCallback(object : JavaAudioDeviceModule.AudioRecordErrorCallback {
                override fun onWebRtcAudioRecordInitError(errorMessage: String?) {
                    Log.w(TAG, "AudioRecord init error: $errorMessage")
                    _diagnosticNote.value = "Microphone init warning: ${errorMessage ?: "permission or hardware busy"}"
                }

                override fun onWebRtcAudioRecordStartError(
                    errorCode: JavaAudioDeviceModule.AudioRecordStartErrorCode?,
                    errorMessage: String?
                ) {
                    Log.w(TAG, "AudioRecord start error [$errorCode]: $errorMessage")
                    _diagnosticNote.value = "Microphone start error: ${errorMessage ?: errorCode?.name.orEmpty()}"
                }

                override fun onWebRtcAudioRecordError(errorMessage: String?) {
                    Log.w(TAG, "AudioRecord error: $errorMessage")
                }
            })
            .setAudioTrackErrorCallback(object : JavaAudioDeviceModule.AudioTrackErrorCallback {
                override fun onWebRtcAudioTrackInitError(errorMessage: String?) {
                    Log.w(TAG, "AudioTrack init error: $errorMessage")
                }

                override fun onWebRtcAudioTrackStartError(
                    errorCode: JavaAudioDeviceModule.AudioTrackStartErrorCode?,
                    errorMessage: String?
                ) {
                    Log.w(TAG, "AudioTrack start error [$errorCode]: $errorMessage")
                }

                override fun onWebRtcAudioTrackError(errorMessage: String?) {
                    Log.w(TAG, "AudioTrack error: $errorMessage")
                }
            })
            .createAudioDeviceModule()
        audioDeviceModule = adm

        val created = PeerConnectionFactory.builder()
            .setAudioDeviceModule(adm)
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
        val generation: Long
        synchronized(iceLock) {
            generation = ++sessionGeneration
            remoteDescriptionSet = false
            pendingRemoteIce.clear()
        }
        iceRestartAttempted = false
        localCandidateCallback = onLocalIceCandidate
        connectionFailedCallback = onConnectionFailed
        _icePhase.value = WebRtcIcePhase.GATHERING
        _diagnosticNote.value = if (relayConfig.isConfigured) {
            "Using STUN + custom TURN relay server"
        } else {
            "Using Google STUN + OpenRelay TURN fallback"
        }
        _isMuted.value = false
        _isCameraOff.value = false
        _isFrontCamera.value = true

        requestVoiceAudioFocus()
        setSpeakerphone(isVideo)

        val pcFactory = ensureFactory()
        val iceServers = buildIceServers(relayConfig)
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_ONCE
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED
            iceCandidatePoolSize = 4
        }

        val pc = pcFactory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                if (sessionGeneration != generation) return
                localCandidateCallback?.invoke(candidate)
            }

            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState) {
                if (sessionGeneration != generation) return
                Log.d(TAG, "ICE state -> $newState")
                handleIceStateChange(newState, generation, relayConfig)
            }

            override fun onStandardizedIceConnectionChange(newState: PeerConnection.IceConnectionState) {
                if (sessionGeneration != generation) return
                Log.d(TAG, "Standardized ICE state -> $newState")
                if (newState == PeerConnection.IceConnectionState.CONNECTED ||
                    newState == PeerConnection.IceConnectionState.COMPLETED
                ) {
                    handleIceConnected(generation)
                }
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
                if (sessionGeneration != generation) return
                Log.d(TAG, "PeerConnection state -> $newState")
                when (newState) {
                    PeerConnection.PeerConnectionState.CONNECTING -> {
                        if (_icePhase.value != WebRtcIcePhase.CONNECTED) {
                            _icePhase.value = WebRtcIcePhase.CONNECTING
                            _diagnosticNote.value = "Negotiating encrypted peer route..."
                        }
                    }
                    PeerConnection.PeerConnectionState.CONNECTED -> {
                        handleIceConnected(generation)
                    }
                    PeerConnection.PeerConnectionState.FAILED -> {
                        handleIceFailed(generation, relayConfig)
                    }
                    PeerConnection.PeerConnectionState.DISCONNECTED -> {
                        if (_icePhase.value == WebRtcIcePhase.CONNECTED) {
                            _icePhase.value = WebRtcIcePhase.CONNECTING
                            _diagnosticNote.value = "Reconnecting peer media..."
                        }
                    }
                    PeerConnection.PeerConnectionState.CLOSED -> {
                        _icePhase.value = WebRtcIcePhase.CLOSED
                    }
                    else -> Unit
                }
            }

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                if (sessionGeneration != generation) return
                handleRemoteTrack(receiver?.track())
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                if (sessionGeneration != generation) return
                handleRemoteTrack(transceiver?.receiver?.track())
            }

            override fun onIceCandidateError(event: org.webrtc.IceCandidateErrorEvent?) {
                if (event != null) {
                    Log.d(TAG, "ICE candidate warning (${event.errorCode}): ${event.errorText} [${event.url}]")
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

        try {
            val audioConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
            }
            val aSource = pcFactory.createAudioSource(audioConstraints)
            audioSource = aSource
            val aTrack = pcFactory.createAudioTrack("pulse_audio", aSource).apply {
                setEnabled(true)
                setVolume(1.0)
            }
            localAudioTrack = aTrack
            pc.addTrack(aTrack, listOf("pulse_stream"))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize local audio track", e)
            _diagnosticNote.value = "Microphone capture unavailable: ${e.localizedMessage ?: "check permission"}"
        }

        if (isVideo) {
            setupLocalVideo(pcFactory, pc)
        }
    }

    internal fun buildIceServers(relayConfig: CallRelayConfig): List<PeerConnection.IceServer> = buildList {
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
        add(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer())
        add(PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer())
        add(PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer())
        add(PeerConnection.IceServer.builder("stun:stun3.l.google.com:19302").createIceServer())
        add(PeerConnection.IceServer.builder("stun:stun4.l.google.com:19302").createIceServer())
        add(PeerConnection.IceServer.builder("stun:stun.relay.metered.ca:80").createIceServer())
        if (!relayConfig.isConfigured) {
            // Free public OpenRelay TURN fallback for symmetric carrier NATs and Android emulators
            val openRelayUrls = listOf(
                "turn:openrelay.metered.ca:80",
                "turn:openrelay.metered.ca:443",
                "turn:openrelay.metered.ca:443?transport=tcp",
                "turns:openrelay.metered.ca:443?transport=tcp"
            )
            openRelayUrls.forEach { url ->
                add(
                    PeerConnection.IceServer.builder(url)
                        .setUsername("openrelayproject")
                        .setPassword("openrelayproject")
                        .createIceServer()
                )
            }
        }
    }

    private fun handleRemoteTrack(track: org.webrtc.MediaStreamTrack?) {
        when (track) {
            is AudioTrack -> {
                remoteAudioTrack = track
                track.setEnabled(true)
                track.setVolume(1.0)
                audioDeviceModule?.setSpeakerMute(false)
            }
            is VideoTrack -> {
                track.setEnabled(true)
                remoteVideoTrack = track
                remoteRenderer?.let { track.addSink(it) }
                _hasRemoteVideo.value = true
            }
        }
    }

    private fun handleIceStateChange(
        newState: PeerConnection.IceConnectionState,
        generation: Long,
        relayConfig: CallRelayConfig
    ) {
        when (newState) {
            PeerConnection.IceConnectionState.CHECKING -> {
                if (_icePhase.value != WebRtcIcePhase.CONNECTED) {
                    _icePhase.value = WebRtcIcePhase.CONNECTING
                    _diagnosticNote.value = if (relayConfig.isConfigured) {
                        "Negotiating peer route via STUN/TURN..."
                    } else {
                        "Negotiating P2P route via STUN/OpenRelay..."
                    }
                }
            }
            PeerConnection.IceConnectionState.CONNECTED,
            PeerConnection.IceConnectionState.COMPLETED -> {
                handleIceConnected(generation)
            }
            PeerConnection.IceConnectionState.FAILED -> {
                handleIceFailed(generation, relayConfig)
            }
            PeerConnection.IceConnectionState.DISCONNECTED -> {
                if (_icePhase.value == WebRtcIcePhase.CONNECTED) {
                    _icePhase.value = WebRtcIcePhase.CONNECTING
                    _diagnosticNote.value = "Reconnecting peer media..."
                }
            }
            PeerConnection.IceConnectionState.CLOSED -> {
                if (sessionGeneration == generation) {
                    _icePhase.value = WebRtcIcePhase.CLOSED
                }
            }
            else -> Unit
        }
    }

    private fun handleIceConnected(generation: Long) {
        if (sessionGeneration != generation) return
        iceRestartAttempted = false
        _icePhase.value = WebRtcIcePhase.CONNECTED
        _diagnosticNote.value = "Encrypted WebRTC media connected"
        remoteAudioTrack?.apply {
            setEnabled(true)
            setVolume(1.0)
        }
        localAudioTrack?.setEnabled(!_isMuted.value)
        // Re-apply audio mode/routing cleanly right when media connects
        setSpeakerphone(_isSpeakerOn.value)
    }

    private fun handleIceFailed(generation: Long, relayConfig: CallRelayConfig) {
        if (sessionGeneration != generation) return
        if (!iceRestartAttempted) {
            iceRestartAttempted = true
            _icePhase.value = WebRtcIcePhase.CONNECTING
            _diagnosticNote.value = "Retrying connection (ICE restart)..."
            try {
                peerConnection?.restartIce()
            } catch (e: Exception) {
                Log.w(TAG, "ICE restart unavailable", e)
                failIce(generation, relayConfig)
            }
        } else {
            failIce(generation, relayConfig)
        }
    }

    private fun failIce(generation: Long, relayConfig: CallRelayConfig) {
        val reason = if (relayConfig.isConfigured) {
            "Call connection failed even with custom TURN relay. Verify relay URL and credentials."
        } else {
            "Network firewall or symmetric NAT blocked media relay. Try switching networks or adding a custom TURN server in Profile."
        }
        _icePhase.value = WebRtcIcePhase.NAT_BLOCKED_FAILED
        _diagnosticNote.value = reason
        if (sessionGeneration == generation) {
            connectionFailedCallback?.invoke(reason)
        }
    }

    fun triggerIceRestartIfConnecting(): Boolean {
        val pc = peerConnection ?: return false
        if (_icePhase.value == WebRtcIcePhase.CONNECTED || _icePhase.value == WebRtcIcePhase.CLOSED) {
            return false
        }
        return try {
            iceRestartAttempted = true
            _diagnosticNote.value = "Retrying peer route (ICE restart)..."
            pc.restartIce()
            true
        } catch (e: Exception) {
            Log.w(TAG, "triggerIceRestartIfConnecting failed", e)
            false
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
        val generation = sessionGeneration
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", (localVideoTrack != null).toString()))
        }
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription) {
                if (sessionGeneration != generation) return
                pc.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        if (sessionGeneration != generation) return
                        onOfferReady(desc.description)
                    }

                    override fun onSetFailure(msg: String?) {
                        if (sessionGeneration != generation) return
                        onError(msg ?: "Failed to set local SDP offer")
                    }
                }, desc)
            }

            override fun onCreateFailure(msg: String?) {
                if (sessionGeneration != generation) return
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
        val generation = sessionGeneration
        val offer = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                if (sessionGeneration != generation) return
                val queued = synchronized(iceLock) {
                    if (sessionGeneration != generation) return
                    remoteDescriptionSet = true
                    val copy = pendingRemoteIce.toList()
                    pendingRemoteIce.clear()
                    copy
                }
                queued.forEach { pc.addIceCandidate(it) }

                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", isVideo.toString()))
                }
                pc.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(answerDesc: SessionDescription) {
                        if (sessionGeneration != generation) return
                        pc.setLocalDescription(object : SimpleSdpObserver() {
                            override fun onSetSuccess() {
                                if (sessionGeneration != generation) return
                                onAnswerReady(answerDesc.description)
                            }

                            override fun onSetFailure(msg: String?) {
                                if (sessionGeneration != generation) return
                                onError(msg ?: "Failed to set local SDP answer")
                            }
                        }, answerDesc)
                    }

                    override fun onCreateFailure(msg: String?) {
                        if (sessionGeneration != generation) return
                        onError(msg ?: "Failed to create SDP answer")
                    }
                }, constraints)
            }

            override fun onSetFailure(msg: String?) {
                if (sessionGeneration != generation) return
                onError(msg ?: "Failed to apply remote offer")
            }
        }, offer)
    }

    fun applyRemoteAnswer(
        answerSdp: String,
        onError: ((String) -> Unit)? = null
    ): Boolean {
        if (answerSdp.isBlank()) return false
        val pc = peerConnection ?: return false
        synchronized(iceLock) {
            if (remoteDescriptionSet) return true
        }
        val generation = sessionGeneration
        val answer = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                if (sessionGeneration != generation) return
                val queued = synchronized(iceLock) {
                    if (sessionGeneration != generation) return
                    remoteDescriptionSet = true
                    val copy = pendingRemoteIce.toList()
                    pendingRemoteIce.clear()
                    copy
                }
                queued.forEach { pc.addIceCandidate(it) }
            }

            override fun onSetFailure(msg: String?) {
                Log.e(TAG, "Failed to apply remote SDP answer: $msg")
                if (sessionGeneration == generation) {
                    onError?.invoke(msg ?: "Failed to apply remote SDP answer")
                }
            }
        }, answer)
        return true
    }

    fun addRemoteIceCandidate(candidate: IceCandidate) {
        val (pc, ready) = synchronized(iceLock) {
            val activePc = peerConnection
            if (activePc != null && remoteDescriptionSet) {
                activePc to true
            } else {
                pendingRemoteIce.add(candidate)
                null to false
            }
        }
        if (ready && pc != null) {
            pc.addIceCandidate(candidate)
        }
    }

    fun toggleMute() {
        val next = !_isMuted.value
        _isMuted.value = next
        localAudioTrack?.setEnabled(!next)
        audioDeviceModule?.setMicrophoneMute(next)
    }

    fun toggleSpeakerphone() {
        setSpeakerphone(!_isSpeakerOn.value)
    }

    private fun requestVoiceAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val focusReq = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener(legacyAudioFocusListener)
                    .build()
                audioFocusRequest = focusReq
                am.requestAudioFocus(focusReq)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    legacyAudioFocusListener,
                    AudioManager.STREAM_VOICE_CALL,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not acquire voice audio focus", e)
        }
    }

    private fun abandonVoiceAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(legacyAudioFocusListener)
            }
        } catch (_: Exception) {
        }
    }

    private fun setSpeakerphone(enabled: Boolean) {
        _isSpeakerOn.value = enabled
        audioManager?.let { am ->
            try {
                am.mode = AudioManager.MODE_IN_COMMUNICATION
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val devices = am.availableCommunicationDevices
                    val preferredDevice = if (enabled) {
                        devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    } else {
                        devices.firstOrNull {
                            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                                it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                        } ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                            ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    }
                    if (preferredDevice != null) {
                        am.setCommunicationDevice(preferredDevice)
                    } else {
                        @Suppress("DEPRECATION")
                        am.isSpeakerphoneOn = enabled
                    }
                } else {
                    @Suppress("DEPRECATION")
                    am.isSpeakerphoneOn = enabled
                }
            } catch (e: Exception) {
                Log.w(TAG, "setSpeakerphone fallback", e)
                @Suppress("DEPRECATION")
                runCatching { am.isSpeakerphoneOn = enabled }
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
        synchronized(iceLock) {
            sessionGeneration++
            remoteDescriptionSet = false
            pendingRemoteIce.clear()
        }
        iceRestartAttempted = false
        localCandidateCallback = null
        connectionFailedCallback = null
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
        remoteAudioTrack = null
        videoSource = null
        localAudioTrack = null
        audioSource = null

        try {
            peerConnection?.close()
            peerConnection?.dispose()
        } catch (_: Exception) {
        }
        peerConnection = null

        abandonVoiceAudioFocus()
        audioManager?.let { am ->
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    am.clearCommunicationDevice()
                }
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
            audioDeviceModule?.release()
        } catch (_: Exception) {
        }
        audioDeviceModule = null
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
