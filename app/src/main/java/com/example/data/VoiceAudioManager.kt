package com.example.data

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class VoiceRecordingState(
    val isRecording: Boolean = false,
    val elapsedSec: Int = 0,
    val maxDurationSec: Int = MediaBudget.VOICE_MAX_DURATION_SEC,
    val recordedBytes: Long = 0L,
    val maxBytes: Long = MediaBudget.VOICE_RECORDER_MAX_FILE_BYTES,
    val amplitudes: List<Float> = emptyList()
)

val VOICE_PLAYBACK_SPEEDS: List<Float> = listOf(1.0f, 1.5f, 2.0f)
val VOICE_FILTERS: List<String> = listOf("Normal", "Robot", "Chipmunk", "Monster")

fun getPitchForFilter(filter: String): Float = when (filter) {
    "Robot" -> 0.75f
    "Chipmunk" -> 1.65f
    "Monster" -> 0.55f
    else -> 1.0f
}

data class VoicePlaybackState(
    val activeMessageId: String? = null,
    val isPlaying: Boolean = false,
    val progressFraction: Float = 0f,
    val currentSec: Int = 0,
    val totalSec: Int = 0,
    val speed: Float = 1.0f,
    val voiceFilter: String = "Normal"
)

class VoiceAudioManager(
    context: Context,
    private val scope: CoroutineScope
) {
    private val appContext = context.applicationContext

    private val _recordingState = MutableStateFlow(VoiceRecordingState())
    val recordingState: StateFlow<VoiceRecordingState> = _recordingState.asStateFlow()

    private val _playbackState = MutableStateFlow(VoicePlaybackState())
    val playbackState: StateFlow<VoicePlaybackState> = _playbackState.asStateFlow()

    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var recordingStartMs: Long = 0L
    private var recordingTickerJob: Job? = null

    private var mediaPlayer: MediaPlayer? = null
    private var playbackFile: File? = null
    private var playbackTickerJob: Job? = null
    private var preferredSpeed: Float = 1.0f
    private var preferredPitch: Float = 1.0f
    private var preferredFilterName: String = "Normal"

    fun startRecording(
        onMaxDurationReached: (File, Long) -> Unit,
        onError: (String) -> Unit
    ) {
        stopPlayback()
        cancelRecording()

        try {
            val outFile = File(appContext.cacheDir, "pulse_voice_${System.currentTimeMillis()}.m4a")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            // Wideband speech AAC-LC (22 kbps @ 16 kHz mono): ~2.75 KB/s -> full 60s ≈ 168 KB raw (~224 KB Base64),
            // staying crystal-clear while safely under the 350 KB Firestore document limit.
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioChannels(1)
            mr.setAudioSamplingRate(MediaBudget.VOICE_SAMPLE_RATE_HZ)
            mr.setAudioEncodingBitRate(MediaBudget.VOICE_BITRATE_BPS)
            mr.setMaxDuration(MediaBudget.VOICE_MAX_DURATION_SEC * 1000)
            mr.setMaxFileSize(MediaBudget.VOICE_RECORDER_MAX_FILE_BYTES)
            mr.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED ||
                    what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED
                ) {
                    scope.launch(Dispatchers.Main) {
                        val stopped = stopRecordingInternal()
                        if (stopped != null) {
                            onMaxDurationReached(stopped.first, stopped.second)
                        }
                    }
                }
            }
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()

            recorder = mr
            recordingFile = outFile
            recordingStartMs = System.currentTimeMillis()
            _recordingState.value = VoiceRecordingState(
                isRecording = true,
                elapsedSec = 0,
                recordedBytes = 0L,
                amplitudes = emptyList()
            )

            recordingTickerJob = scope.launch(Dispatchers.Main) {
                val ampBuffer = ArrayDeque<Float>(MAX_WAVEFORM_SAMPLES)
                while (isActive && _recordingState.value.isRecording) {
                    val elapsed = ((System.currentTimeMillis() - recordingStartMs) / 1000L).toInt()
                    val currentBytes = try {
                        outFile.length()
                    } catch (_: Exception) {
                        0L
                    }
                    val rawAmp = try {
                        mr.maxAmplitude
                    } catch (_: Exception) {
                        0
                    }
                    val normalizedAmp = kotlin.math.sqrt((rawAmp / 18000f).coerceIn(0f, 1f))
                        .coerceIn(0.10f, 1f)
                    if (ampBuffer.size >= MAX_WAVEFORM_SAMPLES) {
                        ampBuffer.removeFirst()
                    }
                    ampBuffer.addLast(normalizedAmp)
                    _recordingState.value = VoiceRecordingState(
                        isRecording = true,
                        elapsedSec = elapsed.coerceAtMost(MediaBudget.VOICE_MAX_DURATION_SEC),
                        recordedBytes = currentBytes,
                        amplitudes = ampBuffer.toList()
                    )
                    // Proactively auto-stop with MP4 moov-atom margin so high-bitrate OEM encoders never overshoot
                    if (elapsed >= MediaBudget.VOICE_MAX_DURATION_SEC ||
                        currentBytes >= MediaBudget.VOICE_TICKER_STOP_BYTES
                    ) {
                        val stopped = stopRecordingInternal()
                        if (stopped != null) {
                            onMaxDurationReached(stopped.first, stopped.second)
                        }
                        break
                    }
                    delay(100L)
                }
            }
        } catch (e: Exception) {
            cancelRecording()
            onError(e.localizedMessage ?: "Unable to start microphone recording")
        }
    }

    fun stopAndFinalizeRecording(): Pair<File, Long>? = stopRecordingInternal()

    private fun stopRecordingInternal(): Pair<File, Long>? {
        recordingTickerJob?.cancel()
        recordingTickerJob = null
        val mr = recorder
        val file = recordingFile
        val elapsedSec = ((System.currentTimeMillis() - recordingStartMs) / 1000L).coerceAtLeast(1L)
        recorder = null
        recordingFile = null
        _recordingState.value = VoiceRecordingState(isRecording = false, elapsedSec = 0, recordedBytes = 0L)

        if (mr != null) {
            try {
                mr.stop()
            } catch (_: Exception) {
            }
            try {
                mr.release()
            } catch (_: Exception) {
            }
        }
        return if (file != null && file.exists() && file.length() > 0L) {
            file to elapsedSec
        } else {
            PulseE2eeCrypto.scrubTempAudioFile(file)
            null
        }
    }

    fun cancelRecording() {
        recordingTickerJob?.cancel()
        recordingTickerJob = null
        recorder?.let { mr ->
            try {
                mr.stop()
            } catch (_: Exception) {
            }
            try {
                mr.release()
            } catch (_: Exception) {
            }
        }
        recorder = null
        PulseE2eeCrypto.scrubTempAudioFile(recordingFile)
        recordingFile = null
        _recordingState.value = VoiceRecordingState(isRecording = false, elapsedSec = 0, recordedBytes = 0L)
    }

    fun togglePlayback(
        messageId: String,
        audioBase64: String,
        audioUrl: String,
        fallbackDurationSec: Long,
        chatId: String = "",
        onError: (String) -> Unit
    ) {
        val current = _playbackState.value
        if (current.activeMessageId == messageId && mediaPlayer != null) {
            if (current.isPlaying) {
                try {
                    mediaPlayer?.pause()
                } catch (_: Exception) {
                }
                _playbackState.value = current.copy(isPlaying = false)
            } else {
                try {
                    mediaPlayer?.let { mp ->
                        mp.start()
                        applyParamsToPlayer(mp, preferredSpeed, preferredPitch)
                    }
                    _playbackState.value = current.copy(isPlaying = true, speed = preferredSpeed, voiceFilter = preferredFilterName)
                    startPlaybackTicker(messageId, fallbackDurationSec.toInt())
                } catch (_: Exception) {
                    stopPlayback()
                }
            }
            return
        }

        stopPlayback()
        scope.launch(Dispatchers.IO) {
            try {
                val player = MediaPlayer()
                if (audioBase64.isNotBlank()) {
                    val bytes = if (PulseE2eeCrypto.isEncryptedPayload(audioBase64)) {
                        PulseE2eeCrypto.decryptAudioBytes(chatId, audioBase64)
                    } else {
                        Base64.decode(audioBase64, Base64.DEFAULT)
                    }
                    if (bytes.isEmpty()) {
                        player.release()
                        onError("Could not decrypt voice note")
                        return@launch
                    }
                    val tempFile = File(appContext.cacheDir, "play_${messageId.take(16)}.m4a")
                    tempFile.writeBytes(bytes)
                    playbackFile = tempFile
                    player.setDataSource(tempFile.absolutePath)
                } else if (audioUrl.isNotBlank()) {
                    player.setDataSource(audioUrl)
                } else {
                    player.release()
                    onError("Voice note audio data missing")
                    return@launch
                }

                player.prepare()
                val totalMs = player.duration.coerceAtLeast(1000)
                val totalSec = (totalMs / 1000).coerceAtLeast(fallbackDurationSec.toInt().coerceAtLeast(1))

                player.setOnCompletionListener {
                    stopPlayback()
                }

                mediaPlayer = player
                player.start()
                applyParamsToPlayer(player, preferredSpeed, preferredPitch)
                _playbackState.value = VoicePlaybackState(
                    activeMessageId = messageId,
                    isPlaying = true,
                    progressFraction = 0f,
                    currentSec = 0,
                    totalSec = totalSec,
                    speed = preferredSpeed,
                    voiceFilter = preferredFilterName
                )
                startPlaybackTicker(messageId, totalSec)
            } catch (e: Exception) {
                stopPlayback()
                onError(e.localizedMessage ?: "Could not play voice note")
            }
        }
    }

    fun seekPlayback(messageId: String, fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val current = _playbackState.value
        val mp = mediaPlayer ?: return
        if (current.activeMessageId != messageId) return
        try {
            val durMs = mp.duration.coerceAtLeast(1)
            val targetMs = (clamped * durMs).toInt().coerceIn(0, durMs)
            mp.seekTo(targetMs)
            val totalSec = (durMs / 1000).coerceAtLeast(current.totalSec.coerceAtLeast(1))
            _playbackState.value = current.copy(
                progressFraction = clamped,
                currentSec = (targetMs / 1000).coerceIn(0, totalSec),
                totalSec = totalSec
            )
        } catch (_: Exception) {
        }
    }

    fun cyclePlaybackSpeed(): Float {
        val currentIdx = VOICE_PLAYBACK_SPEEDS.indexOfFirst { it == preferredSpeed }
        val nextSpeed = VOICE_PLAYBACK_SPEEDS[(currentIdx + 1) % VOICE_PLAYBACK_SPEEDS.size]
        setPlaybackSpeed(nextSpeed)
        return nextSpeed
    }

    fun setPlaybackSpeed(speed: Float) {
        val safeSpeed = if (speed in VOICE_PLAYBACK_SPEEDS) speed else 1.0f
        preferredSpeed = safeSpeed
        val mp = mediaPlayer
        if (mp != null) {
            try {
                if (mp.isPlaying) {
                    applyParamsToPlayer(mp, safeSpeed, preferredPitch)
                }
            } catch (_: Exception) {
            }
        }
        _playbackState.value = _playbackState.value.copy(speed = safeSpeed)
    }

    fun cycleVoiceFilter(): String {
        val currentIdx = VOICE_FILTERS.indexOfFirst { it == preferredFilterName }
        val nextFilter = VOICE_FILTERS[(currentIdx + 1) % VOICE_FILTERS.size]
        setVoiceFilter(nextFilter)
        return nextFilter
    }

    fun setVoiceFilter(filterName: String) {
        val safeFilter = if (filterName in VOICE_FILTERS) filterName else "Normal"
        preferredFilterName = safeFilter
        preferredPitch = getPitchForFilter(safeFilter)
        val mp = mediaPlayer
        if (mp != null) {
            try {
                if (mp.isPlaying) {
                    applyParamsToPlayer(mp, preferredSpeed, preferredPitch)
                }
            } catch (_: Exception) {
            }
        }
        _playbackState.value = _playbackState.value.copy(voiceFilter = safeFilter)
    }

    private fun applyParamsToPlayer(player: MediaPlayer, speed: Float, pitch: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                player.playbackParams = player.playbackParams.setSpeed(speed).setPitch(pitch)
            } catch (_: Exception) {
            }
        }
    }

    private fun startPlaybackTicker(messageId: String, totalSec: Int) {
        playbackTickerJob?.cancel()
        playbackTickerJob = scope.launch(Dispatchers.Main) {
            while (isActive) {
                val mp = mediaPlayer ?: break
                val state = _playbackState.value
                if (state.activeMessageId != messageId || !state.isPlaying) break
                val posMs = try {
                    mp.currentPosition
                } catch (_: Exception) {
                    0
                }
                val durMs = try {
                    mp.duration.coerceAtLeast(1)
                } catch (_: Exception) {
                    totalSec * 1000
                }
                _playbackState.value = state.copy(
                    progressFraction = (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f),
                    currentSec = (posMs / 1000).coerceIn(0, totalSec),
                    totalSec = (durMs / 1000).coerceAtLeast(totalSec)
                )
                delay(120L)
            }
        }
    }

    fun stopPlayback() {
        playbackTickerJob?.cancel()
        playbackTickerJob = null
        mediaPlayer?.let { mp ->
            try {
                if (mp.isPlaying) mp.stop()
            } catch (_: Exception) {
            }
            try {
                mp.release()
            } catch (_: Exception) {
            }
        }
        mediaPlayer = null
        PulseE2eeCrypto.scrubTempAudioFile(playbackFile)
        playbackFile = null
        _playbackState.value = VoicePlaybackState(speed = preferredSpeed, voiceFilter = preferredFilterName)
    }

    fun release() {
        cancelRecording()
        stopPlayback()
    }

    companion object {
        private const val MAX_WAVEFORM_SAMPLES = 28
    }
}
