package com.example.ui.screens

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.PulseCoral
import com.example.ui.theme.PulseEmerald
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceToneRecorderSheet(
    channelId: String,
    channelTitle: String,
    accentColor: Color,
    isCallChannel: Boolean,
    previewVolume: Float,
    onDismiss: () -> Unit,
    onSaveRecording: (tempFile: File, label: String) -> Unit
) {
    val context = LocalContext.current
    val maxDurationMs = if (isCallChannel) 15_000 else 8_000
    val maxDurationSec = maxDurationMs / 1000

    var isRecording by remember { mutableStateOf(false) }
    var isPreviewPlaying by remember { mutableStateOf(false) }
    var hasRecording by remember { mutableStateOf(false) }
    var elapsedMs by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var clipLabel by remember(channelId) {
        mutableStateOf(
            if (isCallChannel) "My ${channelTitle.removePrefix("Incoming ")} Clip"
            else "My ${channelTitle.substringBefore(" ")} Alert"
        )
    }

    val tempFile = remember(channelId) {
        File(context.cacheDir, "tone_rec_${channelId}_${System.currentTimeMillis()}.m4a")
    }
    var activeRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var activePlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var savedSubmitted by remember { mutableStateOf(false) }

    val waveformBars = remember {
        mutableStateListOf<Float>().apply {
            repeat(24) { add(0.14f) }
        }
    }

    fun releasePlayer() {
        runCatching {
            activePlayer?.apply {
                if (isPlaying) stop()
                release()
            }
        }
        activePlayer = null
        isPreviewPlaying = false
    }

    fun stopRecordingCleanly(keepFile: Boolean) {
        val rec = activeRecorder
        activeRecorder = null
        isRecording = false
        if (rec != null) {
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
        if (keepFile && tempFile.exists() && tempFile.length() > 0L) {
            hasRecording = true
            errorMessage = null
        } else if (!keepFile) {
            hasRecording = false
            runCatching { tempFile.delete() }
        }
    }

    fun startRecording() {
        releasePlayer()
        errorMessage = null
        hasRecording = false
        elapsedMs = 0
        for (i in waveformBars.indices) waveformBars[i] = 0.14f
        runCatching { tempFile.delete() }

        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        val started = runCatching {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioEncodingBitRate(96_000)
            recorder.setAudioSamplingRate(44_100)
            recorder.setMaxDuration(maxDurationMs)
            recorder.setOutputFile(tempFile.absolutePath)
            recorder.prepare()
            recorder.start()
        }
        if (started.isSuccess) {
            activeRecorder = recorder
            isRecording = true
        } else {
            runCatching { recorder.release() }
            errorMessage = "Could not start microphone recorder. Check if another app is using the mic."
        }
    }

    fun togglePreview() {
        if (isPreviewPlaying) {
            releasePlayer()
            return
        }
        if (!tempFile.exists() || tempFile.length() == 0L) return
        val started = runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .setUsage(
                            if (isCallChannel) AudioAttributes.USAGE_NOTIFICATION_RINGTONE
                            else AudioAttributes.USAGE_NOTIFICATION
                        )
                        .build()
                )
                setDataSource(tempFile.absolutePath)
                setVolume(previewVolume.coerceIn(0.1f, 1f), previewVolume.coerceIn(0.1f, 1f))
                setOnCompletionListener { releasePlayer() }
                prepare()
                start()
            }
            activePlayer = player
            isPreviewPlaying = true
        }
        if (started.isFailure) {
            releasePlayer()
            errorMessage = "Unable to preview recorded clip."
        }
    }

    LaunchedEffect(isRecording) {
        if (!isRecording) return@LaunchedEffect
        val startMs = System.currentTimeMillis()
        while (isRecording) {
            val nowElapsed = (System.currentTimeMillis() - startMs).toInt().coerceAtMost(maxDurationMs)
            elapsedMs = nowElapsed
            val amp = runCatching { activeRecorder?.maxAmplitude ?: 0 }.getOrDefault(0)
            val normalized = (amp / 16000f).coerceIn(0.12f, 1f)
            waveformBars.removeAt(0)
            waveformBars.add(normalized)
            if (nowElapsed >= maxDurationMs) {
                stopRecordingCleanly(keepFile = true)
                break
            }
            delay(75L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopRecordingCleanly(keepFile = savedSubmitted)
            releasePlayer()
            if (!savedSubmitted) {
                runCatching { tempFile.delete() }
            }
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "mic_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(tween(720, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse_scale"
    )

    val formattedElapsed = String.format(Locale.US, "0:%02d", elapsedMs / 1000)
    val formattedMax = String.format(Locale.US, "0:%02d", maxDurationSec)

    ModalBottomSheet(
        onDismissRequest = {
            stopRecordingCleanly(keepFile = false)
            releasePlayer()
            onDismiss()
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Record Custom Tone",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "$channelTitle • Up to ${maxDurationSec}s voice clip",
                style = MaterialTheme.typography.bodySmall,
                color = accentColor,
                fontWeight = FontWeight.Medium
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Live Waveform Strip
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (isRecording) PulseCoral.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        waveformBars.forEach { level ->
                            Box(
                                modifier = Modifier
                                    .width(5.dp)
                                    .height((42f * level).dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(
                                        when {
                                            isRecording -> PulseCoral
                                            isPreviewPlaying -> accentColor
                                            hasRecording -> accentColor.copy(alpha = 0.7f)
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                        }
                                    )
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "$formattedElapsed / $formattedMax",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isRecording) PulseCoral else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Pulsing Primary Record / Stop Button
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(94.dp)) {
                if (isRecording) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(PulseCoral.copy(alpha = 0.24f))
                    )
                }
                Button(
                    onClick = {
                        if (isRecording) {
                            stopRecordingCleanly(keepFile = true)
                        } else {
                            startRecording()
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRecording) PulseCoral else accentColor,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .size(70.dp)
                        .testTag("recorder_toggle_button")
                ) {
                    Icon(
                        imageVector = if (isRecording) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = if (isRecording) "Stop recording" else "Start recording",
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Text(
                text = when {
                    isRecording -> "Recording... tap to stop"
                    hasRecording -> "Clip ready — preview, rename, or save"
                    else -> "Tap the mic to record your custom sound"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            errorMessage?.let { msg ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = PulseCoral,
                    textAlign = TextAlign.Center
                )
            }

            if (hasRecording && !isRecording) {
                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = clipLabel,
                    onValueChange = { clipLabel = it.take(40) },
                    label = { Text("Tone Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recorder_clip_name_input")
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { togglePreview() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("recorder_preview_button")
                    ) {
                        Icon(
                            imageVector = if (isPreviewPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isPreviewPlaying) "Stop" else "Preview")
                    }

                    OutlinedButton(
                        onClick = { startRecording() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("recorder_rerecord_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Re-record")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = {
                        releasePlayer()
                        savedSubmitted = true
                        onSaveRecording(tempFile, clipLabel)
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PulseEmerald,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("recorder_save_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save & Use Tone", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
