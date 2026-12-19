package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.CallSession
import com.example.data.WebRtcCallManager
import com.example.data.WebRtcIcePhase
import com.example.ui.components.PulseAvatar
import com.example.ui.theme.PulseCoral
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.PulseViolet
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer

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
    onAccept: () -> Unit,
    onDeclineOrEnd: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onSwitchCamera: () -> Unit
) {
    BackHandler { onDeclineOrEnd() }

    val isCaller = call.callerId == currentUserId
    val isIncomingRinging = !isCaller && call.status == "ringing"
    val isVideo = call.callType == "video"
    val peerName = if (isCaller) call.calleeName else call.callerName
    val peerAvatar = if (isCaller) call.calleeAvatarBase64 else call.callerAvatarBase64
    val peerId = if (isCaller) call.calleeId else call.callerId

    val statusText = when {
        icePhase == WebRtcIcePhase.NAT_BLOCKED_FAILED || call.status == "failed" ->
            "P2P Connection Blocked (Symmetric NAT / TURN Needed)"
        icePhase == WebRtcIcePhase.CONNECTED -> "Connected • P2P Encrypted"
        isIncomingRinging -> if (isVideo) "Incoming Video Call..." else "Incoming Voice Call..."
        call.status == "ringing" -> "Calling..."
        icePhase == WebRtcIcePhase.CONNECTING || call.status == "connecting" -> "Connecting via STUN..."
        else -> "Setting up call..."
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0B141A), Color(0xFF13222C), Color(0xFF0B141A))
                )
            )
    ) {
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
                    setMirror(true)
                    setZOrderMediaOverlay(true)
                    setEnableHardwareScaler(true)
                }
            }
            DisposableEffect(Unit) {
                webRtcCallManager.attachRemoteRenderer(remoteRenderer)
                webRtcCallManager.attachLocalRenderer(localRenderer)
                onDispose {
                    try {
                        remoteRenderer.release()
                        localRenderer.release()
                    } catch (_: Exception) {
                    }
                }
            }

            if (hasRemoteVideo) {
                AndroidView(
                    factory = { remoteRenderer },
                    modifier = Modifier.fillMaxSize()
                )
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.35f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(16.dp)
                    .size(width = 104.dp, height = 148.dp)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                AndroidView(
                    factory = { localRenderer },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 28.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = PulseViolet.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, PulseViolet.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = if (isVideo) "WebRTC Video Call" else "WebRTC Voice Call",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                if (!isVideo || !hasRemoteVideo || isIncomingRinging) {
                    PulseAvatar(
                        name = peerName.ifBlank { "Pulse User" },
                        colorSeed = peerId,
                        avatarBase64 = peerAvatar,
                        size = 112.dp
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                }

                Text(
                    text = peerName.ifBlank { "Pulse User" },
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (icePhase == WebRtcIcePhase.NAT_BLOCKED_FAILED) PulseCoral
                    else if (icePhase == WebRtcIcePhase.CONNECTED) PulseEmerald
                    else Color.White.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center
                )

                if (diagnosticNote.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (icePhase == WebRtcIcePhase.NAT_BLOCKED_FAILED) {
                            PulseCoral.copy(alpha = 0.2f)
                        } else {
                            Color.White.copy(alpha = 0.08f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (icePhase == WebRtcIcePhase.NAT_BLOCKED_FAILED) PulseCoral.copy(alpha = 0.6f)
                            else Color.White.copy(alpha = 0.16f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (icePhase == WebRtcIcePhase.NAT_BLOCKED_FAILED) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = "Connection warning",
                                    tint = PulseCoral,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = diagnosticNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.9f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            if (isIncomingRinging) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 18.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            shape = CircleShape,
                            color = PulseCoral,
                            modifier = Modifier.size(68.dp)
                        ) {
                            IconButton(
                                onClick = onDeclineOrEnd,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("call_decline_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CallEnd,
                                    contentDescription = "Decline call",
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Decline", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            shape = CircleShape,
                            color = PulseEmerald,
                            modifier = Modifier.size(68.dp)
                        ) {
                            IconButton(
                                onClick = onAccept,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("call_accept_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Call,
                                    contentDescription = "Accept call",
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Accept", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = Color.Black.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isMuted) Color.White else Color.White.copy(alpha = 0.16f),
                            modifier = Modifier.size(52.dp)
                        ) {
                            IconButton(onClick = onToggleMute, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    imageVector = if (isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                    contentDescription = if (isMuted) "Unmute" else "Mute",
                                    tint = if (isMuted) Color.Black else Color.White
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = if (isSpeakerOn) Color.White else Color.White.copy(alpha = 0.16f),
                            modifier = Modifier.size(52.dp)
                        ) {
                            IconButton(onClick = onToggleSpeaker, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    imageVector = Icons.Filled.VolumeUp,
                                    contentDescription = "Toggle speaker",
                                    tint = if (isSpeakerOn) Color.Black else Color.White
                                )
                            }
                        }

                        if (isVideo) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier.size(52.dp)
                            ) {
                                IconButton(onClick = onSwitchCamera, modifier = Modifier.fillMaxSize()) {
                                    Icon(
                                        imageVector = Icons.Filled.Cameraswitch,
                                        contentDescription = "Switch camera",
                                        tint = Color.White
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = PulseCoral,
                            modifier = Modifier.size(56.dp)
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
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
