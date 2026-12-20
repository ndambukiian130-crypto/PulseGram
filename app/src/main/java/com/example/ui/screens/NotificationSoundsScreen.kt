package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.notifications.BuiltInTone
import com.example.notifications.ChannelSoundPreference
import com.example.notifications.NotificationSoundPreferences
import com.example.notifications.PulseNotificationHelper
import com.example.ui.theme.PulseCoral
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.PulseViolet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ChannelSoundMeta(
    val id: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val accentColor: Color,
    val isCallChannel: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSoundsScreen(
    onNavigateBack: () -> Unit
) {
    BackHandler { onNavigateBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentlyPlayingChannelId by remember { mutableStateOf<String?>(null) }
    var activeMediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var activeRingtone by remember { mutableStateOf<Ringtone?>(null) }
    var autoStopJob by remember { mutableStateOf<Job?>(null) }
    var pendingPickerChannelId by remember { mutableStateOf<String?>(null) }
    var pendingUploadChannelId by remember { mutableStateOf<String?>(null) }
    var importingChannelId by remember { mutableStateOf<String?>(null) }
    var activeRecorderMeta by remember { mutableStateOf<ChannelSoundMeta?>(null) }
    var pendingRecordMeta by remember { mutableStateOf<ChannelSoundMeta?>(null) }

    val channelMetas = remember {
        listOf(
            ChannelSoundMeta(
                id = PulseNotificationHelper.CHANNEL_MESSAGES,
                title = "Chat Messages",
                description = "1-on-1 chats, groups, voice notes, photos & files",
                icon = Icons.Filled.Chat,
                accentColor = PulseEmerald,
                isCallChannel = false
            ),
            ChannelSoundMeta(
                id = PulseNotificationHelper.CHANNEL_SOCIAL,
                title = "Social & Activity",
                description = "Feed likes, comments & nested replies",
                icon = Icons.Filled.Favorite,
                accentColor = PulseCoral,
                isCallChannel = false
            ),
            ChannelSoundMeta(
                id = PulseNotificationHelper.CHANNEL_CALLS_VOICE,
                title = "Incoming Voice Calls",
                description = "Full-screen alert & continuous ringing tone",
                icon = Icons.Filled.Call,
                accentColor = Color(0xFF29B6F6),
                isCallChannel = true
            ),
            ChannelSoundMeta(
                id = PulseNotificationHelper.CHANNEL_CALLS_VIDEO,
                title = "Incoming Video Calls",
                description = "Distinct video-call ringtone & vibration",
                icon = Icons.Filled.Videocam,
                accentColor = PulseViolet,
                isCallChannel = true
            )
        )
    }

    val channelPrefs = remember {
        mutableStateMapOf<String, ChannelSoundPreference>().apply {
            channelMetas.forEach { meta ->
                put(meta.id, NotificationSoundPreferences.getPreference(context, meta.id))
            }
        }
    }

    val liveVolumes = remember {
        mutableStateMapOf<String, Float>().apply {
            channelMetas.forEach { meta ->
                put(meta.id, channelPrefs[meta.id]?.previewVolume ?: NotificationSoundPreferences.DEFAULT_VOLUME)
            }
        }
    }

    fun stopPreview() {
        autoStopJob?.cancel()
        autoStopJob = null
        try {
            activeMediaPlayer?.apply {
                if (isPlaying) stop()
                release()
            }
        } catch (_: Exception) {
            runCatching { activeMediaPlayer?.release() }
        }
        activeMediaPlayer = null
        try {
            activeRingtone?.stop()
        } catch (_: Exception) {
        }
        activeRingtone = null
        currentlyPlayingChannelId = null
    }

    fun applyLiveVolume(channelId: String, volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        if (currentlyPlayingChannelId != channelId) return
        runCatching { activeMediaPlayer?.setVolume(clamped, clamped) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { activeRingtone?.volume = clamped }
        }
    }

    DisposableEffect(Unit) {
        onDispose { stopPreview() }
    }

    fun playPreviewForChannel(
        channelId: String,
        overrideUri: Uri? = null,
        isSilentOverride: Boolean = false,
        overrideVolume: Float? = null,
        toggleIfSame: Boolean = true
    ) {
        val wasPlayingThis = toggleIfSame && currentlyPlayingChannelId == channelId && overrideUri == null
        stopPreview()
        if (wasPlayingThis || isSilentOverride) return

        val meta = channelMetas.firstOrNull { it.id == channelId } ?: return
        val pref = channelPrefs[channelId] ?: NotificationSoundPreferences.getPreference(context, channelId)
        val uri = overrideUri ?: NotificationSoundPreferences.resolveSoundUri(context, pref) ?: return
        val volume = (overrideVolume ?: liveVolumes[channelId] ?: pref.previewVolume).coerceIn(0f, 1f)
        if (volume <= 0f) return

        val attributes = AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .setUsage(
                if (meta.isCallChannel) AudioAttributes.USAGE_NOTIFICATION_RINGTONE
                else AudioAttributes.USAGE_NOTIFICATION
            )
            .build()

        // Prefer MediaPlayer so volume slider updates live in real time on all API levels
        val mediaPlayerStarted = runCatching {
            val appCtx = context.applicationContext
            val player = MediaPlayer()
            player.setAudioAttributes(attributes)
            if (uri.scheme == "android.resource") {
                val resId = uri.lastPathSegment?.toIntOrNull()
                if (resId != null) {
                    val afd = appCtx.resources.openRawResourceFd(resId)
                    if (afd.length == android.content.res.AssetFileDescriptor.UNKNOWN_LENGTH) {
                        player.setDataSource(afd.fileDescriptor)
                    } else {
                        player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    }
                    afd.close()
                } else {
                    player.setDataSource(appCtx, uri)
                }
            } else {
                player.setDataSource(appCtx, uri)
            }
            player.isLooping = meta.isCallChannel
            player.setVolume(volume, volume)
            player.setOnCompletionListener {
                if (currentlyPlayingChannelId == channelId && !meta.isCallChannel) {
                    stopPreview()
                }
            }
            player.prepare()
            player.start()
            activeMediaPlayer = player
            currentlyPlayingChannelId = channelId
        }.isSuccess

        if (!mediaPlayerStarted) {
            try {
                val ringtone = RingtoneManager.getRingtone(context.applicationContext, uri) ?: return
                ringtone.audioAttributes = attributes
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ringtone.isLooping = meta.isCallChannel
                    ringtone.volume = volume
                }
                ringtone.play()
                activeRingtone = ringtone
                currentlyPlayingChannelId = channelId
            } catch (_: Exception) {
                stopPreview()
                return
            }
        }

        val durationMs = if (meta.isCallChannel) 4500L else 2200L
        autoStopJob = scope.launch {
            delay(durationMs)
            if (currentlyPlayingChannelId == channelId) {
                stopPreview()
            }
        }
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val channelId = pendingPickerChannelId
        pendingPickerChannelId = null
        if (result.resultCode != Activity.RESULT_OK || channelId == null) return@rememberLauncherForActivityResult
        val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        }
        val updated = if (pickedUri == null) {
            NotificationSoundPreferences.setBuiltInTone(context, channelId, BuiltInTone.SILENT)
        } else {
            val title = runCatching {
                RingtoneManager.getRingtone(context, pickedUri)?.getTitle(context)
            }.getOrNull().orEmpty().ifBlank { "Custom Tone" }
            NotificationSoundPreferences.setCustomRingtone(context, channelId, pickedUri, title)
        }
        channelPrefs[channelId] = updated
        PulseNotificationHelper.ensureChannels(context)
        if (pickedUri != null) {
            playPreviewForChannel(channelId, overrideUri = pickedUri)
        } else {
            stopPreview()
        }
    }

    fun launchSystemRingtonePicker(meta: ChannelSoundMeta) {
        stopPreview()
        pendingPickerChannelId = meta.id
        val currentPref = channelPrefs[meta.id] ?: NotificationSoundPreferences.getPreference(context, meta.id)
        val existingUri = NotificationSoundPreferences.resolveSoundUri(context, currentPref)
        val type = if (meta.isCallChannel) RingtoneManager.TYPE_RINGTONE else RingtoneManager.TYPE_NOTIFICATION
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, type)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Choose ${meta.title} Tone")
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            if (existingUri != null) {
                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
            }
        }
        runCatching { ringtonePickerLauncher.launch(intent) }
    }

    val audioFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val channelId = pendingUploadChannelId
        pendingUploadChannelId = null
        if (uri == null || channelId == null) return@rememberLauncherForActivityResult
        importingChannelId = channelId
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                NotificationSoundPreferences.importCustomAudioFile(context, channelId, uri)
            }
            importingChannelId = null
            result
                .onSuccess { updated ->
                    channelPrefs[channelId] = updated
                    PulseNotificationHelper.ensureChannels(context)
                    Toast.makeText(
                        context,
                        "Imported \"${updated.displayLabel}\"",
                        Toast.LENGTH_SHORT
                    ).show()
                    val previewUri = NotificationSoundPreferences.resolveSoundUri(context, updated)
                    if (previewUri != null) {
                        playPreviewForChannel(
                            channelId = channelId,
                            overrideUri = previewUri,
                            toggleIfSame = false
                        )
                    }
                }
                .onFailure { err ->
                    Toast.makeText(
                        context,
                        err.message ?: "Could not import selected audio file.",
                        Toast.LENGTH_LONG
                    ).show()
                }
        }
    }

    fun launchAudioFileUploader(channelId: String) {
        stopPreview()
        pendingUploadChannelId = channelId
        runCatching {
            audioFilePickerLauncher.launch(arrayOf("audio/*"))
        }.onFailure {
            pendingUploadChannelId = null
            Toast.makeText(
                context,
                "No file picker found on this device.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val target = pendingRecordMeta
        pendingRecordMeta = null
        if (granted && target != null) {
            activeRecorderMeta = target
        } else if (!granted) {
            Toast.makeText(
                context,
                "Microphone permission is required to record custom alert clips.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun launchToneRecorder(meta: ChannelSoundMeta) {
        stopPreview()
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            activeRecorderMeta = meta
        } else {
            pendingRecordMeta = meta
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun openSystemChannelSettings(channelId: String) {
        stopPreview()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val opened = runCatching {
                val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
                }
                context.startActivity(intent)
            }.isSuccess
            if (opened) return
        }
        runCatching {
            val fallback = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
            context.startActivity(fallback)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Notification Sounds",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Customize tones for alerts & calls",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            stopPreview()
                            onNavigateBack()
                        },
                        modifier = Modifier.testTag("sounds_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            stopPreview()
                            NotificationSoundPreferences.resetAll(context)
                            PulseNotificationHelper.ensureChannels(context)
                            channelMetas.forEach { meta ->
                                val refreshed = NotificationSoundPreferences.getPreference(context, meta.id)
                                channelPrefs[meta.id] = refreshed
                                liveVolumes[meta.id] = refreshed.previewVolume
                            }
                        },
                        modifier = Modifier.testTag("reset_all_sounds_button")
                    ) {
                        Icon(
                            Icons.Filled.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Atmosphere Header Summary Banner
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    PulseViolet.copy(alpha = 0.14f),
                                    PulseEmerald.copy(alpha = 0.12f)
                                )
                            )
                        )
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.VolumeUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "4 Independent Sound Channels",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Pick a built-in PulseGram tone or any device ringtone, then tune the live preview volume slider for each channel.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Per-channel customization cards
            channelMetas.forEach { meta ->
                val pref = channelPrefs[meta.id] ?: NotificationSoundPreferences.getPreference(context, meta.id)
                val isPlaying = currentlyPlayingChannelId == meta.id
                val isSilent = pref.selectionType == "silent"
                val channelVolume = liveVolumes[meta.id] ?: pref.previewVolume

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (isPlaying) 1.5.dp else 1.dp,
                        color = if (isPlaying) meta.accentColor.copy(alpha = 0.75f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                    ),
                    tonalElevation = if (isPlaying) 4.dp else 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sound_card_${meta.id}")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        // Top Row: Badge Icon + Title + Active Tone Pill
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = meta.accentColor.copy(alpha = 0.16f),
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = meta.icon,
                                        contentDescription = null,
                                        tint = meta.accentColor,
                                        modifier = Modifier.size(23.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = meta.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = meta.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            if (isPlaying) {
                                AnimatedEqualizerBars(
                                    color = meta.accentColor,
                                    volumeScale = channelVolume.coerceIn(0.25f, 1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Active selection status chip
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            isSilent -> Icons.Filled.NotificationsOff
                                            pref.isUploadedFile -> Icons.Filled.AudioFile
                                            else -> Icons.Filled.LibraryMusic
                                        },
                                        contentDescription = null,
                                        tint = if (isSilent) MaterialTheme.colorScheme.onSurfaceVariant else meta.accentColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = pref.displayLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = when (pref.selectionType) {
                                            "custom_file" -> "Uploaded"
                                            "custom" -> "Device"
                                            "silent" -> "Muted"
                                            "system_default" -> "System"
                                            else -> "Built-in"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = meta.accentColor,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (pref.isUploadedFile) {
                                        IconButton(
                                            onClick = {
                                                stopPreview()
                                                channelPrefs[meta.id] = NotificationSoundPreferences.removeCustomAudioAndResetTone(
                                                    context,
                                                    meta.id
                                                )
                                                PulseNotificationHelper.ensureChannels(context)
                                                Toast.makeText(
                                                    context,
                                                    "Removed custom audio for ${meta.title}",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            },
                                            modifier = Modifier.testTag("remove_custom_audio_${meta.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "Remove custom audio file",
                                                tint = PulseCoral,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Built-in Tone Selector Carousel
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(BuiltInTone.entries, key = { "${meta.id}_${it.id}" }) { tone ->
                                val isSelected = when (tone) {
                                    BuiltInTone.SILENT -> pref.selectionType == "silent"
                                    BuiltInTone.SYSTEM_DEFAULT -> pref.selectionType == "system_default"
                                    else -> pref.selectionType == "builtin" && pref.toneId == tone.id
                                }
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        val updated = NotificationSoundPreferences.setBuiltInTone(context, meta.id, tone)
                                        channelPrefs[meta.id] = updated
                                        PulseNotificationHelper.ensureChannels(context)
                                        val previewUri = NotificationSoundPreferences.resolveSoundUri(context, updated)
                                        playPreviewForChannel(
                                            channelId = meta.id,
                                            overrideUri = previewUri,
                                            isSilentOverride = tone == BuiltInTone.SILENT
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tone.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1
                                        )
                                    },
                                    leadingIcon = if (isSelected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else null,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = meta.accentColor.copy(alpha = 0.2f),
                                        selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                                        selectedLeadingIconColor = meta.accentColor
                                    ),
                                    modifier = Modifier.testTag("tone_chip_${meta.id}_${tone.id}")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Action Buttons Row: Preview / Stop + Device Picker
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { playPreviewForChannel(meta.id) },
                                enabled = (!isSilent && channelVolume > 0f) || isPlaying,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("preview_sound_${meta.id}")
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isPlaying) "Stop" else "Preview", maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = { launchSystemRingtonePicker(meta) },
                                modifier = Modifier
                                    .weight(1.15f)
                                    .height(48.dp)
                                    .testTag("pick_ringtone_${meta.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LibraryMusic,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Device Tone", maxLines = 1)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        val isImportingThis = importingChannelId == meta.id
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { launchAudioFileUploader(meta.id) },
                                enabled = !isImportingThis,
                                border = BorderStroke(
                                    width = if (meta.isCallChannel) 1.25.dp else 1.dp,
                                    color = if (meta.isCallChannel) meta.accentColor.copy(alpha = 0.6f)
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("upload_audio_${meta.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.UploadFile,
                                    contentDescription = null,
                                    tint = meta.accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isImportingThis) "Importing..." else "Upload Audio",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = { launchToneRecorder(meta) },
                                border = BorderStroke(
                                    width = 1.25.dp,
                                    color = meta.accentColor.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("record_audio_${meta.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Mic,
                                    contentDescription = null,
                                    tint = meta.accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Record Clip",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Live Preview Volume Slider
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = when {
                                                isSilent || channelVolume <= 0.01f -> Icons.Filled.VolumeOff
                                                channelVolume < 0.55f -> Icons.Filled.VolumeDown
                                                else -> Icons.Filled.VolumeUp
                                            },
                                            contentDescription = "Preview volume",
                                            tint = if (isSilent || channelVolume <= 0.01f) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                meta.accentColor
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Preview Volume",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Text(
                                        text = if (isSilent) "Muted" else "${(channelVolume * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSilent) MaterialTheme.colorScheme.onSurfaceVariant else meta.accentColor
                                    )
                                }
                                Slider(
                                    value = if (isSilent) 0f else channelVolume,
                                    onValueChange = { next ->
                                        val clamped = next.coerceIn(0f, 1f)
                                        liveVolumes[meta.id] = clamped
                                        applyLiveVolume(meta.id, clamped)
                                    },
                                    onValueChangeFinished = {
                                        val finalVol = (liveVolumes[meta.id] ?: pref.previewVolume).coerceIn(0f, 1f)
                                        channelPrefs[meta.id] = NotificationSoundPreferences.setPreviewVolume(
                                            context,
                                            meta.id,
                                            finalVol
                                        )
                                        if (!isSilent && finalVol > 0.01f && currentlyPlayingChannelId != meta.id) {
                                            playPreviewForChannel(
                                                channelId = meta.id,
                                                overrideVolume = finalVol,
                                                toggleIfSame = false
                                            )
                                        } else if (finalVol <= 0.01f && currentlyPlayingChannelId == meta.id) {
                                            stopPreview()
                                        }
                                    },
                                    enabled = !isSilent,
                                    valueRange = 0f..1f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = meta.accentColor,
                                        activeTrackColor = meta.accentColor,
                                        inactiveTrackColor = meta.accentColor.copy(alpha = 0.22f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("volume_slider_${meta.id}")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                        // Vibration Toggle + Android Channel Settings Link
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Vibration,
                                    contentDescription = null,
                                    tint = if (pref.vibrationEnabled) meta.accentColor
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Vibrate",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Switch(
                                    checked = pref.vibrationEnabled,
                                    onCheckedChange = { enabled ->
                                        channelPrefs[meta.id] = NotificationSoundPreferences.setVibrationEnabled(
                                            context,
                                            meta.id,
                                            enabled
                                        )
                                        PulseNotificationHelper.ensureChannels(context)
                                    },
                                    modifier = Modifier.testTag("vibrate_switch_${meta.id}")
                                )
                            }

                            TextButton(
                                onClick = { openSystemChannelSettings(meta.id) },
                                modifier = Modifier.testTag("system_settings_${meta.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Settings,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("OS Channel", maxLines = 1)
                            }
                        }

                        AnimatedVisibility(visible = (pref.selectionType == "custom" || pref.isUploadedFile) && !meta.isCallChannel) {
                            Text(
                                text = "Note: On Android 8+, update OS Channel settings to change background sound for killed-app notifications.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        AnimatedVisibility(visible = pref.isUploadedFile && meta.isCallChannel) {
                            Text(
                                text = "Custom ringtone saved locally in PulseGram and will play for incoming ${if (meta.id == PulseNotificationHelper.CHANNEL_CALLS_VIDEO) "video" else "voice"} calls.",
                                style = MaterialTheme.typography.labelSmall,
                                color = meta.accentColor,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }

            // Global OS Notification Settings button
            OutlinedButton(
                onClick = {
                    stopPreview()
                    runCatching {
                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        }
                        context.startActivity(intent)
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("open_all_notification_settings_button")
            ) {
                Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Open Android Notification Settings", fontWeight = FontWeight.SemiBold)
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    activeRecorderMeta?.let { targetMeta ->
        VoiceToneRecorderSheet(
            channelId = targetMeta.id,
            channelTitle = targetMeta.title,
            accentColor = targetMeta.accentColor,
            isCallChannel = targetMeta.isCallChannel,
            previewVolume = liveVolumes[targetMeta.id]
                ?: channelPrefs[targetMeta.id]?.previewVolume
                ?: NotificationSoundPreferences.DEFAULT_VOLUME,
            onDismiss = { activeRecorderMeta = null },
            onSaveRecording = { tempFile, clipLabel ->
                activeRecorderMeta = null
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        NotificationSoundPreferences.saveRecordedAudioFile(
                            context = context,
                            channelId = targetMeta.id,
                            sourceFile = tempFile,
                            customLabel = clipLabel
                        )
                    }
                    result
                        .onSuccess { updated ->
                            channelPrefs[targetMeta.id] = updated
                            PulseNotificationHelper.ensureChannels(context)
                            Toast.makeText(
                                context,
                                "Saved \"${updated.displayLabel}\" for ${targetMeta.title}",
                                Toast.LENGTH_SHORT
                            ).show()
                            val previewUri = NotificationSoundPreferences.resolveSoundUri(context, updated)
                            if (previewUri != null) {
                                playPreviewForChannel(
                                    channelId = targetMeta.id,
                                    overrideUri = previewUri,
                                    toggleIfSame = false
                                )
                            }
                        }
                        .onFailure { err ->
                            Toast.makeText(
                                context,
                                err.message ?: "Could not save recorded voice clip.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                }
            }
        )
    }
}

@Composable
private fun AnimatedEqualizerBars(color: Color, volumeScale: Float = 1f) {
    val transition = rememberInfiniteTransition(label = "eq_bars")
    val bar1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(340, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(290, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar3"
    )
    val scale = volumeScale.coerceIn(0.25f, 1f)
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(22.dp)
    ) {
        listOf(bar1, bar2, bar3).forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height((20f * fraction * scale).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}
