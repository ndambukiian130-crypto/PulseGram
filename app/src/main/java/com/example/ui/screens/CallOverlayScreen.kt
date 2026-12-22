package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.CallSession
import com.example.data.WebRtcCallManager
import com.example.data.WebRtcIcePhase
import com.example.ui.components.PulseAvatar
import com.example.ui.theme.PulseCoral
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.PulseViolet
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun CallOverlayScreen(
    call: CallSession,
    currentUserId: String,
    webRtcCallManager: WebRtcCallManager,
    icePhase: WebRtcIcePhase,
    diagnosticNote: String,
    isMuted: Boolean,
    isSpeakerOn: Boolean,
    hasRemoteVideo: Boolean,
    isCameraOff: Boolean = false,
    isFrontCamera: Boolean = true,
    onAccept: () -> Unit,
    onDeclineOrEnd: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit = {},
    onSwitchCamera: () -> Unit
) {
    BackHandler { onDeclineOrEnd() }

    val isCaller = call.callerId == currentUserId
    val isIncomingRinging = !isCaller && call.status == "ringing"
    val isVideo = call.callType == "video"
    val isDeclined = call.status == "declined"
    val isEnded = call.status == "ended"
    val isMissed = call.status == "missed"
    val isTerminal = isDeclined || isEnded || isMissed
    val isFailed = !isTerminal && (icePhase == WebRtcIcePhase.NAT_BLOCKED_FAILED || call.status == "failed")
    val isConnected = !isTerminal && !isFailed && (icePhase == WebRtcIcePhase.CONNECTED || call.status == "connected")

    val peerName = if (isCaller) call.calleeName else call.callerName
    val peerAvatar = if (isCaller) call.calleeAvatarBase64 else call.callerAvatarBase64
    val peerId = if (isCaller) call.calleeId else call.callerId

    val overlayContext = LocalContext.current
    var callDurationSec by remember(call.id) { mutableIntStateOf(0) }
    var controlsVisible by remember(call.id) { mutableStateOf(true) }
    var showDiagnostics by remember(call.id) { mutableStateOf(false) }

    val answerPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val audioGranted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(overlayContext, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (audioGranted) {
            onAccept()
        }
    }

    fun triggerAnswerWithPermissions() {
        val audioOk = ContextCompat.checkSelfPermission(
            overlayContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val camOk = !isVideo || ContextCompat.checkSelfPermission(
            overlayContext,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (audioOk && camOk) {
            onAccept()
        } else {
            val needed = if (isVideo) {
                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
            } else {
                arrayOf(Manifest.permission.RECORD_AUDIO)
            }
            answerPermissionsLauncher.launch(needed)
        }
    }

    LaunchedEffect(isConnected, call.id) {
        if (isConnected) {
            while (true) {
                delay(1000L)
                callDurationSec++
            }
        }
    }

    val formattedDuration = remember(callDurationSec) {
        val mins = callDurationSec / 60
        val secs = callDurationSec % 60
        String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
    }

    val statusText = when {
        isDeclined -> "Call declined"
        isEnded -> "Call ended"
        isMissed -> "No answer"
        isFailed -> "Connection Failed (Network / NAT)"
        isConnected -> "Connected • $formattedDuration"
        isIncomingRinging -> if (isVideo) "Incoming Video Call" else "Incoming Voice Call"
        call.status == "ringing" -> "Ringing..."
        icePhase == WebRtcIcePhase.CONNECTING || call.status == "connecting" -> "Connecting via WebRTC..."
        else -> "Establishing peer link..."
    }

    val accentColor = when {
        isDeclined || isMissed || isFailed -> PulseCoral
        isEnded -> Color.White.copy(alpha = 0.7f)
        isConnected -> PulseEmerald
        isVideo -> PulseViolet
        else -> Color(0xFF29B6F6)
    }

    val pulseTransition = rememberInfiniteTransition(label = "call_pulse")
    val ringScale1 by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_scale_1"
    )
    val ringAlpha1 by pulseTransition.animateFloat(
        initialValue = 0.5f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_alpha_1"
    )
    val ringScale2 by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, delayMillis = 550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_scale_2"
    )
    val ringAlpha2 by pulseTransition.animateFloat(
        initialValue = 0.48f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, delayMillis = 550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_alpha_2"
    )
    val ringScale3 by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, delayMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_scale_3"
    )
    val ringAlpha3 by pulseTransition.animateFloat(
        initialValue = 0.44f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, delayMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_alpha_3"
    )
    val ringScale4 by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, delayMillis = 1650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_scale_4"
    )
    val ringAlpha4 by pulseTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, delayMillis = 1650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_alpha_4"
    )
    val avatarBreathScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "avatar_breath"
    )
    val auraAlpha by pulseTransition.animateFloat(
        initialValue = 0.16f,
        targetValue = 0.34f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aura_alpha"
    )
    val answerHaloScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.38f,
        animationSpec = infiniteRepeatable(
            animation = tween(1150, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "answer_halo_scale"
    )
    val answerHaloAlpha by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1150, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "answer_halo_alpha"
    )

    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF070E14),
                        Color(0xFF101D28),
                        Color(0xFF091118)
                    )
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (isVideo && hasRemoteVideo && !isIncomingRinging) {
                    controlsVisible = !controlsVisible
                }
            }
    ) {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val pipWidthPx = with(density) { 112.dp.toPx() }
        val pipHeightPx = with(density) { 158.dp.toPx() }
        val pipMarginPx = with(density) { 16.dp.toPx() }

        var pipOffsetX by remember { mutableStateOf((maxWidthPx - pipWidthPx - pipMarginPx).coerceAtLeast(0f)) }
        var pipOffsetY by remember { mutableStateOf(with(density) { 78.dp.toPx() }) }

        // Ambient radial aura behind avatar when remote video is not occupying screen
        if (!isVideo || !hasRemoteVideo || isIncomingRinging) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(400.dp)
                    .scale(if (isIncomingRinging || !isConnected && !isFailed) avatarBreathScale else 1f)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = if (isIncomingRinging) auraAlpha else 0.2f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }

        // WebRTC Remote & Local Video Surfaces
        if (isVideo && !isIncomingRinging) {
            val context = LocalContext.current
            val remoteRenderer = remember {
                SurfaceViewRenderer(context).apply {
                    init(webRtcCallManager.eglBase.eglBaseContext, null)
                    setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                    setEnableHardwareScaler(true)
                }
            }
            val localRenderer = remember {
                SurfaceViewRenderer(context).apply {
                    init(webRtcCallManager.eglBase.eglBaseContext, null)
                    setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                    setMirror(isFrontCamera)
                    setZOrderMediaOverlay(true)
                    setEnableHardwareScaler(true)
                }
            }
            LaunchedEffect(isFrontCamera) {
                localRenderer.setMirror(isFrontCamera)
            }
            DisposableEffect(Unit) {
                webRtcCallManager.attachRemoteRenderer(remoteRenderer)
                webRtcCallManager.attachLocalRenderer(localRenderer)
                onDispose {
                    runCatching { remoteRenderer.release() }
                    runCatching { localRenderer.release() }
                }
            }

            if (hasRemoteVideo) {
                AndroidView(
                    factory = { remoteRenderer },
                    modifier = Modifier.fillMaxSize()
                )
                // Top and bottom subtle scrims for crisp text & control legibility over video
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))
                            )
                        )
                )
            }

            // Draggable Local Selfie PiP Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF141E26),
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.35f)),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = pipOffsetX.coerceIn(pipMarginPx, (maxWidthPx - pipWidthPx - pipMarginPx).coerceAtLeast(pipMarginPx)).roundToInt(),
                            y = pipOffsetY.coerceIn(pipMarginPx, (maxHeightPx - pipHeightPx - with(density) { 130.dp.toPx() }).coerceAtLeast(pipMarginPx)).roundToInt()
                        )
                    }
                    .size(width = 112.dp, height = 158.dp)
                    .pointerInput(maxWidthPx, maxHeightPx) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            pipOffsetX += dragAmount.x
                            pipOffsetY += dragAmount.y
                        }
                    }
                    .clip(RoundedCornerShape(18.dp))
                    .testTag("local_video_pip")
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (!isCameraOff) {
                        AndroidView(
                            factory = { localRenderer },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VideocamOff,
                                contentDescription = "Camera paused",
                                tint = Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Camera off",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }
        }

        // Foreground Call UI Layer
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Header Pill + Peer Info
            AnimatedVisibility(
                visible = controlsVisible || !isVideo || !hasRemoteVideo || isIncomingRinging,
                enter = fadeIn() + slideInVertically { -it / 3 },
                exit = fadeOut() + slideOutVertically { -it / 3 }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Status Bar Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(accentColor)
                                )
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = "Encrypted",
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (isVideo) "WebRTC Video" else "WebRTC Voice",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        if (diagnosticNote.isNotBlank()) {
                            IconButton(
                                onClick = { showDiagnostics = !showDiagnostics },
                                modifier = Modifier.testTag("call_diagnostics_toggle")
                            ) {
                                Icon(
                                    imageVector = if (isFailed) Icons.Filled.Warning else Icons.Filled.Info,
                                    contentDescription = "Call connection details",
                                    tint = if (isFailed) PulseCoral else Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }

                    val resolvedDiagnosticText = when {
                        diagnosticNote.isNotBlank() -> diagnosticNote
                        isFailed -> "WebRTC media negotiation timed out. Check network connectivity or set a custom TURN relay in Profile → Call Relay."
                        else -> ""
                    }
                    AnimatedVisibility(visible = showDiagnostics || isFailed) {
                        if (resolvedDiagnosticText.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isFailed) PulseCoral.copy(alpha = 0.22f)
                                else Color.Black.copy(alpha = 0.5f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isFailed) PulseCoral.copy(alpha = 0.6f)
                                    else Color.White.copy(alpha = 0.18f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (isFailed) {
                                        Icon(
                                            imageVector = Icons.Filled.Warning,
                                            contentDescription = null,
                                            tint = PulseCoral,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Text(
                                        text = resolvedDiagnosticText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.92f),
                                        textAlign = TextAlign.Start
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(if (isVideo && hasRemoteVideo && !isIncomingRinging) 12.dp else 44.dp))

                    if (!isVideo || !hasRemoteVideo || isIncomingRinging) {
                        // Immersive multi-wave concentric ripple rings + breathing avatar halo
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(236.dp)
                        ) {
                            if ((isIncomingRinging || (!isConnected && !isFailed)) && !isTerminal) {
                                listOf(
                                    ringScale1 to ringAlpha1,
                                    ringScale2 to ringAlpha2,
                                    ringScale3 to ringAlpha3,
                                    ringScale4 to ringAlpha4
                                ).forEach { (scaleVal, alphaVal) ->
                                    Box(
                                        modifier = Modifier
                                            .size(124.dp)
                                            .scale(scaleVal)
                                            .clip(CircleShape)
                                            .background(accentColor.copy(alpha = alphaVal * 0.45f))
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.Transparent,
                                        border = BorderStroke(
                                            width = 1.5.dp,
                                            color = accentColor.copy(alpha = alphaVal)
                                        ),
                                        modifier = Modifier
                                            .size(124.dp)
                                            .scale(scaleVal)
                                    ) {}
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                border = BorderStroke(
                                    width = if (isIncomingRinging) 3.dp else 2.5.dp,
                                    color = accentColor.copy(alpha = if (isIncomingRinging) 0.9f else 0.65f)
                                ),
                                color = Color.Transparent,
                                modifier = Modifier
                                    .size(132.dp)
                                    .scale(if (isIncomingRinging) avatarBreathScale else 1f)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    PulseAvatar(
                                        name = peerName.ifBlank { "Pulse User" },
                                        colorSeed = peerId,
                                        avatarBase64 = peerAvatar,
                                        size = 118.dp
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                    }

                    Text(
                        text = peerName.ifBlank { "Pulse User" },
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleSmall,
                        color = when {
                            isDeclined || isMissed || isFailed -> PulseCoral
                            isConnected -> PulseEmerald
                            else -> Color.White.copy(alpha = 0.85f)
                        },
                        fontWeight = if (isConnected || isTerminal) FontWeight.SemiBold else FontWeight.Normal,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Bottom Action Bar
            if (isIncomingRinging) {
                IncomingCallSlideDock(
                    isVideo = isVideo,
                    answerHaloScale = answerHaloScale,
                    answerHaloAlpha = answerHaloAlpha,
                    avatarBreathScale = avatarBreathScale,
                    onSlideToAnswer = ::triggerAnswerWithPermissions,
                    onSlideUpToDecline = onDeclineOrEnd
                )
            } else {
                AnimatedVisibility(
                    visible = controlsVisible || !isVideo || !hasRemoteVideo,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 }
                ) {
                    Surface(
                        shape = RoundedCornerShape(30.dp),
                        color = Color(0xFF0E171F).copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        shadowElevation = 10.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.Top
                        ) {
                            CallControlButton(
                                icon = if (isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                label = if (isMuted) "Muted" else "Mute",
                                isActive = isMuted,
                                contentDescription = if (isMuted) "Unmute microphone" else "Mute microphone",
                                testTag = "call_mute_button",
                                onClick = onToggleMute
                            )

                            CallControlButton(
                                icon = if (isSpeakerOn) Icons.Filled.VolumeUp else Icons.Filled.Hearing,
                                label = if (isSpeakerOn) "Speaker" else "Earpiece",
                                isActive = isSpeakerOn,
                                contentDescription = if (isSpeakerOn) "Switch to earpiece" else "Switch to speakerphone",
                                testTag = "call_speaker_button",
                                onClick = onToggleSpeaker
                            )

                            if (isVideo) {
                                CallControlButton(
                                    icon = if (isCameraOff) Icons.Filled.VideocamOff else Icons.Filled.Videocam,
                                    label = if (isCameraOff) "Cam Off" else "Camera",
                                    isActive = isCameraOff,
                                    contentDescription = if (isCameraOff) "Turn camera on" else "Turn camera off",
                                    testTag = "call_camera_toggle_button",
                                    onClick = onToggleCamera
                                )

                                CallControlButton(
                                    icon = Icons.Filled.Cameraswitch,
                                    label = "Flip",
                                    isActive = false,
                                    contentDescription = "Switch front or rear camera",
                                    testTag = "call_flip_camera_button",
                                    onClick = onSwitchCamera
                                )
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.width(62.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = PulseCoral,
                                    shadowElevation = 4.dp,
                                    modifier = Modifier.size(54.dp)
                                ) {
                                    IconButton(
                                        onClick = onDeclineOrEnd,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .testTag("call_end_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CallEnd,
                                            contentDescription = "End call",
                                            tint = Color.White,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (isFailed || isTerminal) "Close" else "End",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PulseCoral,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CallControlButton(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(62.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = if (isActive) Color.White else Color.White.copy(alpha = 0.14f),
            border = BorderStroke(
                width = 1.dp,
                color = if (isActive) Color.White else Color.White.copy(alpha = 0.18f)
            ),
            modifier = Modifier.size(54.dp)
        ) {
            IconButton(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(testTag)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (isActive) Color(0xFF0E171F) else Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isActive) Color.White else Color.White.copy(alpha = 0.78f),
            maxLines = 1
        )
    }
}

@Composable
private fun IncomingCallSlideDock(
    isVideo: Boolean,
    answerHaloScale: Float,
    answerHaloAlpha: Float,
    avatarBreathScale: Float,
    onSlideToAnswer: () -> Unit,
    onSlideUpToDecline: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val chevronTransition = rememberInfiniteTransition(label = "incoming_slide_chevrons")
    val shimmerPhase by chevronTransition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(1350, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "chevron_shimmer"
    )

    val slideToAnswerLabel = stringResource(R.string.call_slide_to_answer)
    val slideUpToDeclineLabel = stringResource(R.string.call_slide_up_to_decline)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Vertical Slide-Up-to-Decline capsule
        val declineTrackHeight = 114.dp
        val declineThumbSize = 56.dp
        val declinePadding = 6.dp
        val maxUpTravelPx = with(density) { (declineTrackHeight - declineThumbSize - declinePadding * 2).toPx() }
        val declineOffsetY = remember { Animatable(0f) }
        var declineTriggered by remember { mutableStateOf(false) }
        var declineThresholdHapticSent by remember { mutableStateOf(false) }

        val declineProgress = (-declineOffsetY.value / maxUpTravelPx.coerceAtLeast(1f)).coerceIn(0f, 1f)

        Surface(
            shape = RoundedCornerShape(36.dp),
            color = Color(0xFF1F1218).copy(alpha = 0.84f),
            border = BorderStroke(
                width = 1.2.dp,
                color = PulseCoral.copy(alpha = 0.42f + 0.45f * declineProgress)
            ),
            shadowElevation = 8.dp,
            modifier = Modifier
                .width(176.dp)
                .height(declineTrackHeight)
                .testTag("call_decline_slider")
                .semantics(mergeDescendants = true) {
                    contentDescription = slideUpToDeclineLabel
                    customActions = listOf(
                        CustomAccessibilityAction(slideUpToDeclineLabel) {
                            onSlideUpToDecline()
                            true
                        }
                    )
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(declinePadding)
            ) {
                // Upward swipe gradient & animated arrows
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(30.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    PulseCoral.copy(alpha = 0.24f * declineProgress),
                                    Color.Transparent
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 6.dp)
                        .alpha((1f - declineProgress * 1.4f).coerceIn(0.15f, 1f)),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = slideUpToDeclineLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = PulseCoral.copy(alpha = 0.95f),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (idx in 0..2) {
                            val dist = kotlin.math.abs(shimmerPhase - (2 - idx))
                            val arrowAlpha = (1f - dist * 0.45f).coerceIn(0.25f, 1f)
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowUp,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = arrowAlpha),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Draggable Coral Decline Puck at bottom
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset { IntOffset(0, declineOffsetY.value.roundToInt()) }
                        .size(declineThumbSize)
                        .clip(CircleShape)
                        .background(PulseCoral)
                        .pointerInput(maxUpTravelPx) {
                            detectTapGestures(
                                onTap = {
                                    if (declineTriggered) return@detectTapGestures
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    scope.launch {
                                        declineOffsetY.animateTo(-18f, tween(110))
                                        declineOffsetY.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 450f))
                                    }
                                }
                            )
                        }
                        .pointerInput(maxUpTravelPx) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    declineThresholdHapticSent = false
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    if (declineTriggered) return@detectVerticalDragGestures
                                    change.consume()
                                    val next = (declineOffsetY.value + dragAmount).coerceIn(-maxUpTravelPx, 0f)
                                    scope.launch { declineOffsetY.snapTo(next) }
                                    val p = (-next / maxUpTravelPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                    if (p >= 0.72f && !declineThresholdHapticSent) {
                                        declineThresholdHapticSent = true
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                },
                                onDragEnd = {
                                    if (declineTriggered) return@detectVerticalDragGestures
                                    val p = (-declineOffsetY.value / maxUpTravelPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                    if (p >= 0.72f) {
                                        declineTriggered = true
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        scope.launch {
                                            declineOffsetY.animateTo(-maxUpTravelPx, tween(110))
                                            onSlideUpToDecline()
                                        }
                                    } else {
                                        scope.launch {
                                            declineOffsetY.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 420f))
                                        }
                                    }
                                },
                                onDragCancel = {
                                    if (!declineTriggered) {
                                        scope.launch {
                                            declineOffsetY.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 420f))
                                        }
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.CallEnd,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        // 2. Horizontal Slide-to-Answer bar
        val answerTrackHeight = 72.dp
        val answerThumbSize = 60.dp
        val answerPadding = 6.dp
        val answerOffsetX = remember { Animatable(0f) }
        var answerTriggered by remember { mutableStateOf(false) }
        var answerThresholdHapticSent by remember { mutableStateOf(false) }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .height(answerTrackHeight)
                .testTag("call_accept_slider")
                .semantics(mergeDescendants = true) {
                    contentDescription = slideToAnswerLabel
                    customActions = listOf(
                        CustomAccessibilityAction(slideToAnswerLabel) {
                            onSlideToAnswer()
                            true
                        }
                    )
                }
        ) {
            val maxRightTravelPx = with(density) { (maxWidth - answerThumbSize - answerPadding * 2).toPx() }.coerceAtLeast(1f)
            val answerProgress = (answerOffsetX.value / maxRightTravelPx).coerceIn(0f, 1f)

            Surface(
                shape = RoundedCornerShape(36.dp),
                color = Color(0xFF0B1F1B).copy(alpha = 0.88f),
                border = BorderStroke(
                    width = 1.2.dp,
                    color = PulseEmerald.copy(alpha = 0.45f + 0.45f * answerProgress)
                ),
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(answerPadding)
                ) {
                    // Progressive emerald fill behind puck
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(30.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        PulseEmerald.copy(alpha = 0.14f + 0.35f * answerProgress),
                                        Color.Transparent
                                    )
                                )
                            )
                    )

                    // Center label + animated chevrons guiding right
                    Row(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(start = 42.dp)
                            .alpha((1f - answerProgress * 1.5f).coerceIn(0.1f, 1f)),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = slideToAnswerLabel,
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            for (idx in 0..2) {
                                val dist = kotlin.math.abs(shimmerPhase - idx)
                                val arrowAlpha = (1f - dist * 0.45f).coerceIn(0.25f, 1f)
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = null,
                                    tint = PulseEmerald.copy(alpha = arrowAlpha),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Draggable Emerald Answer Puck on left
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset { IntOffset(answerOffsetX.value.roundToInt(), 0) }
                            .size(answerThumbSize)
                            .pointerInput(maxRightTravelPx) {
                                detectTapGestures(
                                    onTap = {
                                        if (answerTriggered) return@detectTapGestures
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        scope.launch {
                                            answerOffsetX.animateTo(22f, tween(110))
                                            answerOffsetX.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 450f))
                                        }
                                    }
                                )
                            }
                            .pointerInput(maxRightTravelPx) {
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        answerThresholdHapticSent = false
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        if (answerTriggered) return@detectHorizontalDragGestures
                                        change.consume()
                                        val next = (answerOffsetX.value + dragAmount).coerceIn(0f, maxRightTravelPx)
                                        scope.launch { answerOffsetX.snapTo(next) }
                                        val p = (next / maxRightTravelPx).coerceIn(0f, 1f)
                                        if (p >= 0.74f && !answerThresholdHapticSent) {
                                            answerThresholdHapticSent = true
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                    },
                                    onDragEnd = {
                                        if (answerTriggered) return@detectHorizontalDragGestures
                                        val p = (answerOffsetX.value / maxRightTravelPx).coerceIn(0f, 1f)
                                        if (p >= 0.74f) {
                                            answerTriggered = true
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            scope.launch {
                                                answerOffsetX.animateTo(maxRightTravelPx, tween(110))
                                                onSlideToAnswer()
                                            }
                                        } else {
                                            scope.launch {
                                                answerOffsetX.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 420f))
                                            }
                                        }
                                    },
                                    onDragCancel = {
                                        if (!answerTriggered) {
                                            scope.launch {
                                                answerOffsetX.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 420f))
                                            }
                                        }
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(answerThumbSize)
                                .scale(if (answerProgress == 0f) answerHaloScale else 1f)
                                .clip(CircleShape)
                                .background(PulseEmerald.copy(alpha = if (answerProgress == 0f) answerHaloAlpha else 0f))
                        )
                        Box(
                            modifier = Modifier
                                .size(answerThumbSize)
                                .scale(if (answerProgress == 0f) avatarBreathScale else 1f)
                                .clip(CircleShape)
                                .background(PulseEmerald),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isVideo) Icons.Filled.Videocam else Icons.Filled.Call,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
