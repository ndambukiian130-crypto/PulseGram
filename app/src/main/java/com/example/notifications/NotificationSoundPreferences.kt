package com.example.notifications

import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import com.example.R
import java.io.File
import java.util.Locale

/**
 * Curated sound options available for every PulseGram notification channel.
 */
enum class BuiltInTone(
    val id: String,
    val label: String,
    val rawResId: Int? // null for system_default or silent
) {
    CRISP_PING("crisp_ping", "Crisp Ping", R.raw.msg_ping),
    WARM_POP("warm_pop", "Warm Pop", R.raw.social_pop),
    DUAL_TONE_RING("dual_tone_ring", "Dual-Tone Ring", R.raw.call_voice_ring),
    ASCENDING_CHIME("ascending_chime", "Ascending Chime", R.raw.call_video_ring),
    SYSTEM_DEFAULT("system_default", "Device Default", null),
    SILENT("silent", "Silent", null);

    companion object {
        fun fromId(id: String?): BuiltInTone? = entries.firstOrNull { it.id == id }
    }
}

data class ChannelSoundPreference(
    val channelId: String,
    val selectionType: String, // "builtin", "custom", "custom_file", "silent", "system_default"
    val toneId: String,
    val customUri: String,
    val displayLabel: String,
    val vibrationEnabled: Boolean,
    val previewVolume: Float = NotificationSoundPreferences.DEFAULT_VOLUME
) {
    val isUploadedFile: Boolean get() = selectionType == "custom_file"
}

/**
 * SharedPreferences-backed store so background FCM services and broadcast receivers can read
 * customized ringtone selections synchronously without blocking on DataStore coroutines.
 */
object NotificationSoundPreferences {
    private const val PREFS_NAME = "pulsegram_notification_sounds"
    private const val CUSTOM_RINGTONES_DIR = "custom_ringtones"
    private const val MAX_CUSTOM_AUDIO_BYTES = 15L * 1024L * 1024L // 15 MB cap
    private const val KEY_TYPE_PREFIX = "type_"
    private const val KEY_TONE_PREFIX = "tone_"
    private const val KEY_URI_PREFIX = "uri_"
    private const val KEY_LABEL_PREFIX = "label_"
    private const val KEY_VIBRATE_PREFIX = "vibrate_"
    private const val KEY_VOLUME_PREFIX = "volume_"
    const val DEFAULT_VOLUME = 0.85f

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun defaultToneForChannel(channelId: String): BuiltInTone = when (channelId.trim().lowercase()) {
        PulseNotificationHelper.CHANNEL_SOCIAL -> BuiltInTone.WARM_POP
        PulseNotificationHelper.CHANNEL_CALLS_VOICE -> BuiltInTone.DUAL_TONE_RING
        PulseNotificationHelper.CHANNEL_CALLS_VIDEO -> BuiltInTone.ASCENDING_CHIME
        else -> BuiltInTone.CRISP_PING
    }

    fun isCallChannel(channelId: String): Boolean {
        val id = channelId.trim().lowercase()
        return id == PulseNotificationHelper.CHANNEL_CALLS_VOICE ||
            id == PulseNotificationHelper.CHANNEL_CALLS_VIDEO
    }

    fun getPreference(context: Context, channelId: String): ChannelSoundPreference {
        val sp = prefs(context)
        val defaultTone = defaultToneForChannel(channelId)
        val type = sp.getString("$KEY_TYPE_PREFIX$channelId", null) ?: "builtin"
        val toneId = sp.getString("$KEY_TONE_PREFIX$channelId", null) ?: defaultTone.id
        val customUri = sp.getString("$KEY_URI_PREFIX$channelId", null).orEmpty()
        val label = sp.getString("$KEY_LABEL_PREFIX$channelId", null)
            ?: when (type) {
                "silent" -> BuiltInTone.SILENT.label
                "system_default" -> BuiltInTone.SYSTEM_DEFAULT.label
                "custom_file" -> "Uploaded Audio"
                "custom" -> "Custom Tone"
                else -> (BuiltInTone.fromId(toneId) ?: defaultTone).label
            }
        val vibrate = sp.getBoolean("$KEY_VIBRATE_PREFIX$channelId", true)
        val volume = sp.getFloat("$KEY_VOLUME_PREFIX$channelId", DEFAULT_VOLUME).coerceIn(0f, 1f)
        return ChannelSoundPreference(
            channelId = channelId,
            selectionType = type,
            toneId = toneId,
            customUri = customUri,
            displayLabel = label,
            vibrationEnabled = vibrate,
            previewVolume = volume
        )
    }

    fun setBuiltInTone(context: Context, channelId: String, tone: BuiltInTone): ChannelSoundPreference {
        deleteImportedFilesForChannel(context, channelId)
        val type = when (tone) {
            BuiltInTone.SILENT -> "silent"
            BuiltInTone.SYSTEM_DEFAULT -> "system_default"
            else -> "builtin"
        }
        prefs(context).edit()
            .putString("$KEY_TYPE_PREFIX$channelId", type)
            .putString("$KEY_TONE_PREFIX$channelId", tone.id)
            .remove("$KEY_URI_PREFIX$channelId")
            .putString("$KEY_LABEL_PREFIX$channelId", tone.label)
            .apply()
        return getPreference(context, channelId)
    }

    fun setCustomRingtone(
        context: Context,
        channelId: String,
        uri: Uri,
        title: String
    ): ChannelSoundPreference {
        deleteImportedFilesForChannel(context, channelId)
        val cleanTitle = title.trim().ifBlank { "Custom Tone" }
        prefs(context).edit()
            .putString("$KEY_TYPE_PREFIX$channelId", "custom")
            .putString("$KEY_TONE_PREFIX$channelId", "custom")
            .putString("$KEY_URI_PREFIX$channelId", uri.toString())
            .putString("$KEY_LABEL_PREFIX$channelId", cleanTitle)
            .apply()
        return getPreference(context, channelId)
    }

    /**
     * Copies a user-selected audio document (ACTION_OPEN_DOCUMENT for audio files) into
     * app-private internal storage so ringtones remain playable across reboots without requesting
     * broad storage permissions. Validates size (<= 15 MB) and audio decodability.
     */
    fun importCustomAudioFile(
        context: Context,
        channelId: String,
        sourceUri: Uri
    ): Result<ChannelSoundPreference> = runCatching {
        val resolver = context.applicationContext.contentResolver
        val mimeType = resolver.getType(sourceUri)?.lowercase(Locale.US).orEmpty()
        var displayName = ""
        var reportedSize = -1L

        resolver.query(sourceUri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx).orEmpty()
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) reportedSize = cursor.getLong(sizeIdx)
                }
            }

        if (reportedSize > MAX_CUSTOM_AUDIO_BYTES) {
            error("Audio file is too large. Please choose a file under 15 MB.")
        }

        val cleanName = displayName.trim().ifBlank { "Custom Audio" }
        val extFromName = cleanName.substringAfterLast('.', "").lowercase(Locale.US)
            .takeIf { it in setOf("mp3", "wav", "m4a", "ogg", "aac", "flac", "opus", "amr", "3gp") }
        val extFromMime = when {
            mimeType.contains("mpeg") || mimeType.contains("mp3") -> "mp3"
            mimeType.contains("wav") -> "wav"
            mimeType.contains("mp4") || mimeType.contains("m4a") || mimeType.contains("aac") -> "m4a"
            mimeType.contains("ogg") || mimeType.contains("opus") -> "ogg"
            mimeType.contains("flac") -> "flac"
            else -> "audio"
        }
        val extension = extFromName ?: extFromMime
        val dir = File(context.applicationContext.filesDir, CUSTOM_RINGTONES_DIR).apply { mkdirs() }
        val tempFile = File(dir, "tmp_${channelId}_${System.currentTimeMillis()}.$extension")

        try {
            val input = resolver.openInputStream(sourceUri)
                ?: error("Could not read the selected audio file.")
            var totalBytes = 0L
            input.use { src ->
                tempFile.outputStream().use { dst ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = src.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > MAX_CUSTOM_AUDIO_BYTES) {
                            error("Audio file is too large. Please choose a file under 15 MB.")
                        }
                        dst.write(buffer, 0, read)
                    }
                    dst.flush()
                }
            }
            if (totalBytes == 0L) {
                error("Selected audio file is empty.")
            }

            // Quick sanity check that Android can decode this file as audio
            val hasAudioTrack = runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(tempFile.absolutePath)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) != "no"
                } finally {
                    retriever.release()
                }
            }.getOrDefault(false)
            if (!hasAudioTrack) {
                error("Selected file doesn't appear to be a playable audio clip.")
            }

            deleteImportedFilesForChannel(context, channelId)
            val finalFile = File(dir, "${channelId}_${System.currentTimeMillis()}.$extension")
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            val labelWithoutExt = cleanName.substringBeforeLast('.').ifBlank { cleanName }.take(42)
            prefs(context).edit()
                .putString("$KEY_TYPE_PREFIX$channelId", "custom_file")
                .putString("$KEY_TONE_PREFIX$channelId", "custom_file")
                .putString("$KEY_URI_PREFIX$channelId", Uri.fromFile(finalFile).toString())
                .putString("$KEY_LABEL_PREFIX$channelId", labelWithoutExt)
                .apply()
            getPreference(context, channelId)
        } catch (t: Throwable) {
            runCatching { tempFile.delete() }
            throw t
        }
    }

    /**
     * Persists a voice clip recorded inside the app microphone recorder as a custom channel tone.
     */
    fun saveRecordedAudioFile(
        context: Context,
        channelId: String,
        sourceFile: File,
        customLabel: String
    ): Result<ChannelSoundPreference> = runCatching {
        if (!sourceFile.exists() || sourceFile.length() == 0L) {
            error("Recorded clip is empty. Please try recording again.")
        }
        if (sourceFile.length() > MAX_CUSTOM_AUDIO_BYTES) {
            error("Recorded clip exceeds the 15 MB limit.")
        }
        val dir = File(context.applicationContext.filesDir, CUSTOM_RINGTONES_DIR).apply { mkdirs() }
        deleteImportedFilesForChannel(context, channelId)
        val ext = sourceFile.extension.lowercase(Locale.US).ifBlank { "m4a" }
        val finalFile = File(dir, "${channelId}_${System.currentTimeMillis()}.$ext")
        sourceFile.copyTo(finalFile, overwrite = true)
        runCatching { sourceFile.delete() }

        val cleanLabel = customLabel.trim().ifBlank {
            if (isCallChannel(channelId)) "Recorded Ringtone" else "Recorded Alert"
        }.take(42)

        prefs(context).edit()
            .putString("$KEY_TYPE_PREFIX$channelId", "custom_file")
            .putString("$KEY_TONE_PREFIX$channelId", "custom_file")
            .putString("$KEY_URI_PREFIX$channelId", Uri.fromFile(finalFile).toString())
            .putString("$KEY_LABEL_PREFIX$channelId", cleanLabel)
            .apply()
        getPreference(context, channelId)
    }

    fun removeCustomAudioAndResetTone(context: Context, channelId: String): ChannelSoundPreference {
        return setBuiltInTone(context, channelId, defaultToneForChannel(channelId))
    }

    private fun deleteImportedFilesForChannel(context: Context, channelId: String) {
        val dir = File(context.applicationContext.filesDir, CUSTOM_RINGTONES_DIR)
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            if (file.name.startsWith("${channelId}_")) {
                runCatching { file.delete() }
            }
        }
    }

    fun setVibrationEnabled(context: Context, channelId: String, enabled: Boolean): ChannelSoundPreference {
        prefs(context).edit()
            .putBoolean("$KEY_VIBRATE_PREFIX$channelId", enabled)
            .apply()
        return getPreference(context, channelId)
    }

    fun setPreviewVolume(context: Context, channelId: String, volume: Float): ChannelSoundPreference {
        val clamped = volume.coerceIn(0f, 1f)
        prefs(context).edit()
            .putFloat("$KEY_VOLUME_PREFIX$channelId", clamped)
            .apply()
        return getPreference(context, channelId)
    }

    fun resetChannel(context: Context, channelId: String): ChannelSoundPreference {
        deleteImportedFilesForChannel(context, channelId)
        val sp = prefs(context)
        sp.edit()
            .remove("$KEY_TYPE_PREFIX$channelId")
            .remove("$KEY_TONE_PREFIX$channelId")
            .remove("$KEY_URI_PREFIX$channelId")
            .remove("$KEY_LABEL_PREFIX$channelId")
            .remove("$KEY_VIBRATE_PREFIX$channelId")
            .remove("$KEY_VOLUME_PREFIX$channelId")
            .apply()
        return getPreference(context, channelId)
    }

    fun resetAll(context: Context) {
        val dir = File(context.applicationContext.filesDir, CUSTOM_RINGTONES_DIR)
        if (dir.exists()) {
            dir.listFiles()?.forEach { runCatching { it.delete() } }
        }
        prefs(context).edit().clear().apply()
    }

    /**
     * Resolves the playable [Uri] for a given channel preference.
     * Returns `null` when the user explicitly chose [BuiltInTone.SILENT].
     */
    fun resolveSoundUri(context: Context, pref: ChannelSoundPreference): Uri? {
        return when (pref.selectionType) {
            "silent" -> null
            "system_default" -> {
                val type = if (isCallChannel(pref.channelId)) {
                    RingtoneManager.TYPE_RINGTONE
                } else {
                    RingtoneManager.TYPE_NOTIFICATION
                }
                RingtoneManager.getDefaultUri(type)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            }
            "custom_file" -> {
                val parsed = runCatching { Uri.parse(pref.customUri) }.getOrNull()
                val filePath = parsed?.path
                if (parsed != null && !filePath.isNullOrBlank() && File(filePath).exists()) {
                    parsed
                } else {
                    builtInUri(context, defaultToneForChannel(pref.channelId))
                }
            }
            "custom" -> {
                val parsed = runCatching { Uri.parse(pref.customUri) }.getOrNull()
                if (parsed != null && pref.customUri.isNotBlank()) parsed
                else builtInUri(context, defaultToneForChannel(pref.channelId))
            }
            else -> {
                val tone = BuiltInTone.fromId(pref.toneId) ?: defaultToneForChannel(pref.channelId)
                builtInUri(context, tone)
            }
        }
    }

    fun builtInUri(context: Context, tone: BuiltInTone): Uri? {
        val raw = tone.rawResId ?: return when (tone) {
            BuiltInTone.SILENT -> null
            BuiltInTone.SYSTEM_DEFAULT -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            else -> null
        }
        return Uri.parse("android.resource://${context.packageName}/$raw")
    }
}
