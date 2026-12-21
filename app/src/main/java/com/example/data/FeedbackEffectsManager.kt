package com.example.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Low-latency procedural sound effects and precision haptic feedback manager for
 * key social interactions: liking posts, sending messages, and posting 24-hour stories.
 *
 * Synthesizes crisp 16-bit 44.1 kHz PCM WAV clips once into cacheDir and mixes them
 * through hardware-backed SoundPool while respecting the device ringer mode and user toggles.
 */
class FeedbackEffectsManager(
    context: Context,
    scope: CoroutineScope
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    @Volatile
    var soundsEnabled: Boolean = true

    @Volatile
    var hapticsEnabled: Boolean = true

    @Volatile
    private var released = false

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    @Volatile private var likeSoundId: Int = 0
    @Volatile private var sendSoundId: Int = 0
    @Volatile private var storySoundId: Int = 0
    private val loadedIds = mutableSetOf<Int>()

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                synchronized(loadedIds) {
                    loadedIds.add(sampleId)
                }
            }
        }
        scope.launch(Dispatchers.IO) {
            prepareSounds()
        }
    }

    private fun prepareSounds() {
        if (released) return
        val cacheDir = File(appContext.cacheDir, "pulse_sfx").apply { mkdirs() }

        val likeFile = File(cacheDir, "like_pop_v1.wav")
        if (!likeFile.exists() || likeFile.length() == 0L) {
            writeWav(likeFile, synthesizeLikePop())
        }
        val sendFile = File(cacheDir, "message_whoosh_v1.wav")
        if (!sendFile.exists() || sendFile.length() == 0L) {
            writeWav(sendFile, synthesizeMessageSend())
        }
        val storyFile = File(cacheDir, "story_chime_v1.wav")
        if (!storyFile.exists() || storyFile.length() == 0L) {
            writeWav(storyFile, synthesizeStoryPosted())
        }

        if (released) return
        try {
            likeSoundId = soundPool.load(likeFile.absolutePath, 1)
            sendSoundId = soundPool.load(sendFile.absolutePath, 1)
            storySoundId = soundPool.load(storyFile.absolutePath, 1)
        } catch (_: Exception) {
            // Gracefully stay silent if audio engine is unavailable
        }
    }

    fun playLikePost() {
        playHapticPattern(
            timings = longArrayOf(0L, 12L, 34L, 18L),
            amplitudes = intArrayOf(0, 95, 0, 165),
            fallbackMs = 20L
        )
        playSound(likeSoundId, volume = 0.42f)
    }

    fun playUnlikeTick() {
        playHapticTick(durationMs = 10L, amplitude = 55)
    }

    fun playMessageSent() {
        playHapticTick(durationMs = 14L, amplitude = 85)
        playSound(sendSoundId, volume = 0.36f)
    }

    fun playStoryPosted() {
        playHapticPattern(
            timings = longArrayOf(0L, 16L, 48L, 26L),
            amplitudes = intArrayOf(0, 110, 0, 195),
            fallbackMs = 32L
        )
        playSound(storySoundId, volume = 0.46f)
    }

    fun playPreviewSound() {
        playSound(likeSoundId, volume = 0.42f)
    }

    fun playPreviewHaptic() {
        playHapticTick(durationMs = 16L, amplitude = 110)
    }

    private fun playSound(soundId: Int, volume: Float) {
        if (released || !soundsEnabled || soundId == 0) return
        val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        if (ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val isReady = synchronized(loadedIds) { soundId in loadedIds }
        if (!isReady) return
        try {
            soundPool.play(soundId, volume, volume, 1, 0, 1f)
        } catch (_: Exception) {
            // Ignore transient playback failures
        }
    }

    private fun playHapticTick(durationMs: Long, amplitude: Int) {
        if (released || !hapticsEnabled) return
        val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        if (ringerMode == AudioManager.RINGER_MODE_SILENT) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                if (amplitude <= 90) {
                    vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
                } else {
                    vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(durationMs)
            }
        } catch (_: Exception) {
            // Ignore devices that restrict direct vibration
        }
    }

    private fun playHapticPattern(
        timings: LongArray,
        amplitudes: IntArray,
        fallbackMs: Long
    ) {
        if (released || !hapticsEnabled) return
        val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        if (ringerMode == AudioManager.RINGER_MODE_SILENT) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (vib.hasAmplitudeControl()) {
                    vib.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
                } else {
                    vib.vibrate(VibrationEffect.createWaveform(timings, -1))
                }
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(fallbackMs)
            }
        } catch (_: Exception) {
            // Ignore devices that restrict direct vibration
        }
    }

    fun release() {
        released = true
        try {
            soundPool.release()
        } catch (_: Exception) {
            // Already released
        }
    }

    companion object {
        private const val SAMPLE_RATE = 44100

        /**
         * Warm buoyant bubble-pop chime (C5 -> G5 soft harmonic) for liking a post.
         */
        private fun synthesizeLikePop(): ShortArray {
            val totalMs = 155
            val count = SAMPLE_RATE * totalMs / 1000
            val out = ShortArray(count)
            var phase = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE.toDouble()
                val progress = i.toDouble() / count.toDouble()
                val freq = 480.0 + 360.0 * (1.0 - exp(-22.0 * t))
                phase += 2.0 * PI * freq / SAMPLE_RATE
                val attack = if (t < 0.008) t / 0.008 else 1.0
                val decay = exp(-18.0 * t) * (1.0 - progress * progress * 0.25)
                val secondNote = if (t >= 0.045) {
                    val nt = t - 0.045
                    val nAttack = if (nt < 0.006) nt / 0.006 else 1.0
                    sin(2.0 * PI * 783.99 * nt) * nAttack * exp(-22.0 * nt) * 0.45
                } else 0.0
                val sample = (sin(phase) * 0.72 + sin(phase * 2.0) * 0.12) * attack * decay + secondNote
                out[i] = (sample.coerceIn(-1.0, 1.0) * 24000.0).toInt().toShort()
            }
            return out
        }

        /**
         * Sleek, airy rising swoosh-pop for sending a chat message.
         */
        private fun synthesizeMessageSend(): ShortArray {
            val totalMs = 110
            val count = SAMPLE_RATE * totalMs / 1000
            val out = ShortArray(count)
            var phase = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE.toDouble()
                val progress = i.toDouble() / count.toDouble()
                val freq = 390.0 + 620.0 * (progress * progress)
                phase += 2.0 * PI * freq / SAMPLE_RATE
                val envelope = sin(PI * progress).let { it * it }
                val decay = exp(-12.0 * t)
                val sample = (sin(phase) * 0.8 + sin(phase * 1.5) * 0.14) * envelope * decay
                out[i] = (sample.coerceIn(-1.0, 1.0) * 21000.0).toInt().toShort()
            }
            return out
        }

        /**
         * Sparkling ascending 3-note triad chime (C5 -> E5 -> G5) for posting a 24-hour story.
         */
        private fun synthesizeStoryPosted(): ShortArray {
            val totalMs = 390
            val count = SAMPLE_RATE * totalMs / 1000
            val out = ShortArray(count)
            val notes = listOf(
                Triple(0.000, 523.25, 0.58), // C5
                Triple(0.075, 659.25, 0.60), // E5
                Triple(0.150, 783.99, 0.72)  // G5
            )
            for (i in 0 until count) {
                val t = i.toDouble() / SAMPLE_RATE.toDouble()
                var sum = 0.0
                for ((start, freq, amp) in notes) {
                    if (t >= start) {
                        val nt = t - start
                        val attack = if (nt < 0.01) nt / 0.01 else 1.0
                        val decay = exp(-11.0 * nt)
                        sum += (sin(2.0 * PI * freq * nt) + 0.18 * sin(2.0 * PI * freq * 2.0 * nt)) *
                            attack * decay * amp
                    }
                }
                val tailFade = if (i > count - 440) (count - i).toDouble() / 440.0 else 1.0
                out[i] = ((sum * 0.55 * tailFade).coerceIn(-1.0, 1.0) * 24000.0).toInt().toShort()
            }
            return out
        }

        private fun writeWav(target: File, samples: ShortArray) {
            val dataSize = samples.size * 2
            val byteBuffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
            byteBuffer.put("RIFF".toByteArray(Charsets.US_ASCII))
            byteBuffer.putInt(36 + dataSize)
            byteBuffer.put("WAVE".toByteArray(Charsets.US_ASCII))
            byteBuffer.put("fmt ".toByteArray(Charsets.US_ASCII))
            byteBuffer.putInt(16) // PCM chunk size
            byteBuffer.putShort(1.toShort()) // Audio format: PCM
            byteBuffer.putShort(1.toShort()) // Channels: mono
            byteBuffer.putInt(SAMPLE_RATE)
            byteBuffer.putInt(SAMPLE_RATE * 2) // Byte rate
            byteBuffer.putShort(2.toShort()) // Block align
            byteBuffer.putShort(16.toShort()) // Bits per sample
            byteBuffer.put("data".toByteArray(Charsets.US_ASCII))
            byteBuffer.putInt(dataSize)
            samples.forEach { byteBuffer.putShort(it) }

            val bytes = ByteArrayOutputStream(44 + dataSize).apply {
                write(byteBuffer.array())
            }.toByteArray()
            FileOutputStream(target).use { fos ->
                fos.write(bytes)
            }
        }
    }
}
