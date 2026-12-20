package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallMissedOutgoing
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.AddIcCall
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.CallBackupConfig
import com.example.data.CallBackupPreferences
import com.example.data.CallExportFormat
import com.example.data.CallHistoryBackup
import com.example.data.CallHistoryExporter
import com.example.data.CallSession
import com.example.data.CloudBackupProvider
import com.example.data.PublicProfile
import com.example.ui.components.GhostToggleChip
import com.example.ui.components.PulseAvatar
import com.example.ui.components.formatRelativeTimestamp
import com.example.ui.components.formatTimeHHMM
import com.example.ui.theme.PulseCoral
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.PulseViolet
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

private enum class CallHistoryFilter(val label: String) {
    ALL("All"),
    MISSED("Missed"),
    INCOMING("Incoming"),
    OUTGOING("Outgoing")
}

private enum class CallDirectionCategory {
    MISSED,
    INCOMING,
    OUTGOING
}

private fun classifyCall(call: CallSession, currentUserId: String): CallDirectionCategory {
    val isOutgoing = call.callerId == currentUserId
    return when {
        isOutgoing -> CallDirectionCategory.OUTGOING
        call.status in setOf("missed", "declined", "failed") -> CallDirectionCategory.MISSED
        else -> CallDirectionCategory.INCOMING
    }
}

private fun dateBucketLabel(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Recent"
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = timestampMs }
    val sameDay = now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    if (sameDay) return "Today"
    now.add(Calendar.DAY_OF_YEAR, -1)
    val yesterday = now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    if (yesterday) return "Yesterday"
    return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(timestampMs))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallsTabScreen(
    calls: List<CallSession>,
    directory: List<PublicProfile>,
    cloudBackups: List<CallHistoryBackup> = emptyList(),
    currentUserId: String,
    userEmail: String = "",
    ghostModeEnabled: Boolean,
    onToggleGhostMode: (Boolean) -> Unit,
    onStartCall: (peer: PublicProfile, isVideo: Boolean) -> Unit,
    onOpenUserProfile: (PublicProfile) -> Unit,
    onDeleteCallRecord: (String) -> Unit,
    onUploadCloudBackup: (format: String, scope: String, fileName: String, recordCount: Int, payload: String, onDone: (Boolean) -> Unit) -> Unit = { _, _, _, _, _, done -> done(false) },
    onDeleteCloudBackup: (String) -> Unit = {},
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeFilter by remember { mutableStateOf(CallHistoryFilter.ALL) }
    var showNewCallSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showBackupSettingsScreen by remember { mutableStateOf(false) }
    var backupConfig by remember(userEmail) {
        mutableStateOf(CallBackupPreferences.load(context, fallbackEmail = userEmail))
    }
    var isExporting by remember { mutableStateOf(false) }
    var pendingExportPayload by remember { mutableStateOf<Triple<CallExportFormat, String, Int>?>(null) }
    var pendingDeleteCall by remember { mutableStateOf<CallSession?>(null) }
    var pendingCallRequest by remember { mutableStateOf<Pair<PublicProfile, Boolean>?>(null) }

    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(CallExportFormat.CSV.mimeType)
    ) { uri ->
        val pending = pendingExportPayload
        pendingExportPayload = null
        if (uri == null || pending == null) return@rememberLauncherForActivityResult
        val (format, content, count) = pending
        isExporting = true
        scope.launch {
            CallHistoryExporter.writeToUri(context, uri, content)
                .onSuccess {
                    showExportSheet = false
                    onToast("Saved $count ${if (count == 1) "call" else "calls"} to ${format.label} backup.")
                }
                .onFailure { err ->
                    onToast(err.message ?: "Failed to save ${format.label} backup.")
                }
            isExporting = false
        }
    }

    val saveJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(CallExportFormat.JSON.mimeType)
    ) { uri ->
        val pending = pendingExportPayload
        pendingExportPayload = null
        if (uri == null || pending == null) return@rememberLauncherForActivityResult
        val (format, content, count) = pending
        isExporting = true
        scope.launch {
            CallHistoryExporter.writeToUri(context, uri, content)
                .onSuccess {
                    showExportSheet = false
                    onToast("Saved $count ${if (count == 1) "call" else "calls"} to ${format.label} backup.")
                }
                .onFailure { err ->
                    onToast(err.message ?: "Failed to save ${format.label} backup.")
                }
            isExporting = false
        }
    }

    val callPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val req = pendingCallRequest
        pendingCallRequest = null
        if (req == null) return@rememberLauncherForActivityResult
        val (peer, isVideo) = req
        val audioOk = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val cameraOk = !isVideo ||
            results[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (audioOk && cameraOk) {
            onStartCall(peer, isVideo)
        } else {
            onToast("Microphone${if (isVideo) " and camera" else ""} permission is required to place this call.")
        }
    }

    fun launchCallWithPermission(peer: PublicProfile, isVideo: Boolean) {
        val perms = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (isVideo && ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (perms.isEmpty()) {
            onStartCall(peer, isVideo)
        } else {
            pendingCallRequest = peer to isVideo
            callPermissionsLauncher.launch(perms.toTypedArray())
        }
    }

    val directoryById = remember(directory) {
        directory.associateBy { it.userId }
    }

    val missedCount = remember(calls, currentUserId) {
        calls.count { classifyCall(it, currentUserId) == CallDirectionCategory.MISSED }
    }
    val incomingCount = remember(calls, currentUserId) {
        calls.count { classifyCall(it, currentUserId) == CallDirectionCategory.INCOMING }
    }
    val outgoingCount = remember(calls, currentUserId) {
        calls.count { classifyCall(it, currentUserId) == CallDirectionCategory.OUTGOING }
    }

    val filteredCalls = remember(calls, activeFilter, currentUserId) {
        when (activeFilter) {
            CallHistoryFilter.ALL -> calls
            CallHistoryFilter.MISSED -> calls.filter { classifyCall(it, currentUserId) == CallDirectionCategory.MISSED }
            CallHistoryFilter.INCOMING -> calls.filter { classifyCall(it, currentUserId) == CallDirectionCategory.INCOMING }
            CallHistoryFilter.OUTGOING -> calls.filter { classifyCall(it, currentUserId) == CallDirectionCategory.OUTGOING }
        }
    }

    val groupedCalls = remember(filteredCalls) {
        filteredCalls.groupBy { call ->
            dateBucketLabel(call.createdAt?.toDate()?.time ?: call.updatedAt?.toDate()?.time ?: 0L)
        }
    }

    fun executeEmailBackup(
        cfg: CallBackupConfig,
        format: CallExportFormat,
        targetCalls: List<CallSession>,
        closeExportSheet: Boolean
    ) {
        if (targetCalls.isEmpty()) {
            onToast("No call records available to email.")
            return
        }
        isExporting = true
        val content = CallHistoryExporter.serialize(
            calls = targetCalls,
            directory = directory,
            currentUserId = currentUserId,
            format = format
        )
        val fileName = CallHistoryExporter.suggestedFileName(format)
        scope.launch {
            CallHistoryExporter.createEmailIntent(
                context = context,
                fileName = fileName,
                format = format,
                recordCount = targetCalls.size,
                content = content,
                recipientEmail = cfg.defaultEmail
            ).onSuccess { emailIntent ->
                if (closeExportSheet) showExportSheet = false
                runCatching { context.startActivity(emailIntent) }
                    .onFailure { onToast("No email app found to send backup.") }
            }.onFailure { err ->
                onToast(err.message ?: "Failed to prepare email attachment.")
            }
            isExporting = false
        }
    }

    fun executeCloudBackup(
        cfg: CallBackupConfig,
        format: CallExportFormat,
        targetCalls: List<CallSession>,
        filteredOnly: Boolean
    ) {
        if (targetCalls.isEmpty()) {
            onToast("No call records available to backup.")
            return
        }
        val content = CallHistoryExporter.serialize(
            calls = targetCalls,
            directory = directory,
            currentUserId = currentUserId,
            format = format
        )
        val fileName = CallHistoryExporter.suggestedFileName(format)
        val scopeLabel = if (filteredOnly) "filtered" else "all"
        when (cfg.provider) {
            CloudBackupProvider.PRIVATE_CLOUD -> {
                isExporting = true
                onUploadCloudBackup(
                    format.extension,
                    scopeLabel,
                    fileName,
                    targetCalls.size,
                    content
                ) { ok ->
                    if (ok) {
                        val summary = "Uploaded ${targetCalls.size} ${if (targetCalls.size == 1) "call" else "calls"} (${format.label}) to Private Cloud"
                        CallBackupPreferences.recordBackupResult(context, summary)
                        backupConfig = CallBackupPreferences.load(context, fallbackEmail = userEmail)
                    }
                    isExporting = false
                }
            }
            CloudBackupProvider.EXTERNAL_HTTPS -> {
                if (!cfg.hasValidExternalEndpoint()) {
                    onToast("Configure a valid HTTPS endpoint in Cloud Backup Settings first.")
                    showExportSheet = false
                    showBackupSettingsScreen = true
                    return
                }
                isExporting = true
                scope.launch {
                    CallHistoryExporter.uploadToExternalHttps(
                        endpointUrl = cfg.externalEndpointUrl,
                        authHeaderName = cfg.authHeaderName,
                        authToken = cfg.authToken,
                        format = format,
                        fileName = fileName,
                        recordCount = targetCalls.size,
                        content = content
                    ).onSuccess { code ->
                        val summary = "Uploaded ${targetCalls.size} calls (${format.label}) to External Cloud (HTTP $code)"
                        CallBackupPreferences.recordBackupResult(context, summary)
                        backupConfig = CallBackupPreferences.load(context, fallbackEmail = userEmail)
                        onToast("Backed up ${targetCalls.size} calls to external cloud storage.")
                    }.onFailure { err ->
                        onToast(err.message ?: "External cloud backup failed.")
                    }
                    isExporting = false
                }
            }
            CloudBackupProvider.SYSTEM_CLOUD -> {
                pendingExportPayload = Triple(format, content, targetCalls.size)
                when (format) {
                    CallExportFormat.CSV -> saveCsvLauncher.launch(fileName)
                    CallExportFormat.JSON -> saveJsonLauncher.launch(fileName)
                }
            }
        }
    }

    if (showBackupSettingsScreen) {
        CloudBackupSettingsScreen(
            initialConfig = backupConfig,
            totalCallsCount = calls.size,
            onNavigateBack = { showBackupSettingsScreen = false },
            onConfigSaved = { updated -> backupConfig = updated },
            onRunBackupNow = { cfg ->
                val targetCalls = if (cfg.missedOnly) {
                    calls.filter { classifyCall(it, currentUserId) == CallDirectionCategory.MISSED }
                } else calls
                executeCloudBackup(cfg, cfg.defaultFormat, targetCalls, cfg.missedOnly)
            },
            onEmailBackupNow = { cfg ->
                val targetCalls = if (cfg.missedOnly) {
                    calls.filter { classifyCall(it, currentUserId) == CallDirectionCategory.MISSED }
                } else calls
                executeEmailBackup(cfg, cfg.defaultFormat, targetCalls, closeExportSheet = false)
            },
            onToast = onToast
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showNewCallSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("new_call_fab")
            ) {
                Icon(Icons.Filled.AddIcCall, contentDescription = "Start a new call")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 92.dp)
        ) {
            item(key = "calls_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "PulseCalls",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = buildString {
                                append("${calls.size} ${if (calls.size == 1) "call" else "calls"}")
                                if (missedCount > 0) {
                                    append(" • $missedCount missed")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (missedCount > 0) PulseCoral else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = { showBackupSettingsScreen = true },
                            modifier = Modifier.testTag("backup_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "Cloud backup settings",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { showExportSheet = true },
                            enabled = calls.isNotEmpty(),
                            modifier = Modifier.testTag("export_calls_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FileDownload,
                                contentDescription = "Backup and email call history",
                                tint = if (calls.isNotEmpty()) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                            )
                        }
                        GhostToggleChip(
                            ghostModeEnabled = ghostModeEnabled,
                            onToggle = onToggleGhostMode
                        )
                    }
                }
            }

            item(key = "calls_filters") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(CallHistoryFilter.entries, key = { it.name }) { filter ->
                        val selected = activeFilter == filter
                        val count = when (filter) {
                            CallHistoryFilter.ALL -> calls.size
                            CallHistoryFilter.MISSED -> missedCount
                            CallHistoryFilter.INCOMING -> incomingCount
                            CallHistoryFilter.OUTGOING -> outgoingCount
                        }
                        val chipColor = when (filter) {
                            CallHistoryFilter.MISSED -> PulseCoral
                            CallHistoryFilter.INCOMING -> PulseEmerald
                            CallHistoryFilter.OUTGOING -> PulseViolet
                            CallHistoryFilter.ALL -> MaterialTheme.colorScheme.primary
                        }
                        val chipIcon = when (filter) {
                            CallHistoryFilter.ALL -> Icons.Filled.History
                            CallHistoryFilter.MISSED -> Icons.AutoMirrored.Filled.CallMissed
                            CallHistoryFilter.INCOMING -> Icons.AutoMirrored.Filled.CallReceived
                            CallHistoryFilter.OUTGOING -> Icons.AutoMirrored.Filled.CallMade
                        }
                        val labelText = if (count > 0) "${filter.label} ($count)" else filter.label
                        FilterChip(
                            selected = selected,
                            onClick = { activeFilter = filter },
                            leadingIcon = {
                                Icon(
                                    imageVector = chipIcon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(labelText, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = chipColor.copy(alpha = 0.2f),
                                selectedLabelColor = chipColor,
                                selectedLeadingIconColor = chipColor
                            ),
                            modifier = Modifier.testTag("calls_filter_${filter.name.lowercase()}")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            }

            if (filteredCalls.isEmpty()) {
                item(key = "calls_empty_state") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp, vertical = 56.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.size(72.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = when (activeFilter) {
                                CallHistoryFilter.ALL -> "No recent calls"
                                CallHistoryFilter.MISSED -> "No missed calls"
                                CallHistoryFilter.INCOMING -> "No incoming calls"
                                CallHistoryFilter.OUTGOING -> "No outgoing calls"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (activeFilter == CallHistoryFilter.MISSED) {
                                "You're all caught up! Any missed voice or video calls will show here."
                            } else {
                                "Tap the call button below to start an encrypted WebRTC voice or video call."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Button(
                            onClick = { showNewCallSheet = true },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.AddIcCall, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Start a Call")
                        }
                        if (activeFilter != CallHistoryFilter.ALL && calls.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            TextButton(
                                onClick = { activeFilter = CallHistoryFilter.ALL },
                                modifier = Modifier.testTag("calls_reset_filter_button")
                            ) {
                                Text("Show All Calls (${calls.size})")
                            }
                        }
                    }
                }
            } else {
                groupedCalls.forEach { (dateLabel, groupItems) ->
                    item(key = "header_$dateLabel") {
                        Text(
                            text = dateLabel.uppercase(Locale.getDefault()),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
                        )
                    }

                    items(groupItems, key = { it.id }) { call ->
                        val isOutgoing = call.callerId == currentUserId
                        val peerId = if (isOutgoing) call.calleeId else call.callerId
                        val fallbackName = if (isOutgoing) call.calleeName else call.callerName
                        val fallbackAvatar = if (isOutgoing) call.calleeAvatarBase64 else call.callerAvatarBase64
                        val peerProfile = directoryById[peerId] ?: PublicProfile(
                            userId = peerId,
                            displayName = fallbackName.ifBlank { "Pulse User" },
                            username = fallbackName.lowercase(Locale.getDefault()).replace(" ", "_").take(20),
                            avatarBase64 = fallbackAvatar
                        )
                        val category = classifyCall(call, currentUserId)
                        val isMissed = category == CallDirectionCategory.MISSED
                        val isVideo = call.callType == "video"
                        val timestamp = call.createdAt ?: call.updatedAt

                        val directionIcon = when {
                            isOutgoing && call.status in setOf("missed", "declined", "failed") ->
                                Icons.AutoMirrored.Filled.CallMissedOutgoing
                            isOutgoing -> Icons.AutoMirrored.Filled.CallMade
                            isMissed -> Icons.AutoMirrored.Filled.CallMissed
                            else -> Icons.AutoMirrored.Filled.CallReceived
                        }
                        val statusTint: Color = when {
                            isMissed -> PulseCoral
                            isOutgoing && call.status in setOf("missed", "declined", "failed") -> Color(0xFFFFB74D)
                            isVideo -> PulseViolet
                            else -> PulseEmerald
                        }
                        val statusText = when {
                            isMissed && call.status == "declined" -> "Declined"
                            isMissed && call.status == "failed" -> "Failed"
                            isMissed -> "Missed"
                            isOutgoing && call.status == "declined" -> "Outgoing • Declined"
                            isOutgoing && call.status == "missed" -> "Outgoing • Unanswered"
                            isOutgoing && call.status == "failed" -> "Outgoing • Failed"
                            isOutgoing && call.status == "ringing" -> "Outgoing • Ringing"
                            isOutgoing -> "Outgoing"
                            call.status == "ringing" -> "Incoming • Ringing"
                            else -> "Incoming"
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isMissed) PulseCoral.copy(alpha = 0.28f)
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onOpenUserProfile(peerProfile) }
                                .testTag("call_history_item_${call.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PulseAvatar(
                                    name = peerProfile.displayName,
                                    colorSeed = peerProfile.userId,
                                    avatarBase64 = peerProfile.avatarBase64,
                                    size = 46.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = peerProfile.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isMissed) PulseCoral else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = directionIcon,
                                            contentDescription = statusText,
                                            tint = statusTint,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = "$statusText • ${if (isVideo) "Video" else "Voice"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isMissed) PulseCoral else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${formatRelativeTimestamp(timestamp)} • ${formatTimeHHMM(timestamp)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                                    )
                                }

                                IconButton(
                                    onClick = { launchCallWithPermission(peerProfile, isVideo = isVideo) },
                                    modifier = Modifier.testTag("call_back_${call.id}")
                                ) {
                                    Icon(
                                        imageVector = if (isVideo) Icons.Filled.Videocam else Icons.Filled.Call,
                                        contentDescription = if (isVideo) "Video call ${peerProfile.displayName}"
                                        else "Voice call ${peerProfile.displayName}",
                                        tint = if (isVideo) PulseViolet else PulseEmerald
                                    )
                                }
                                IconButton(
                                    onClick = { pendingDeleteCall = call },
                                    modifier = Modifier.testTag("delete_call_${call.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Delete call record",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewCallSheet) {
        val callableUsers = remember(directory, currentUserId) {
            directory.filter { it.userId != currentUserId }
        }
        ModalBottomSheet(
            onDismissRequest = { showNewCallSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Start a New Call",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                if (callableUsers.isEmpty()) {
                    Text(
                        text = "No contacts found yet. Invite friends or explore profiles to start calling.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 28.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                    ) {
                        items(callableUsers, key = { it.userId }) { user ->
                            ListItem(
                                headlineContent = { Text(user.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = { Text("@${user.username}", maxLines = 1) },
                                leadingContent = {
                                    PulseAvatar(
                                        name = user.displayName,
                                        colorSeed = user.userId,
                                        avatarBase64 = user.avatarBase64,
                                        size = 42.dp
                                    )
                                },
                                trailingContent = {
                                    Row {
                                        IconButton(onClick = {
                                            showNewCallSheet = false
                                            launchCallWithPermission(user, isVideo = false)
                                        }) {
                                            Icon(Icons.Filled.Call, contentDescription = "Voice call ${user.displayName}", tint = PulseEmerald)
                                        }
                                        IconButton(onClick = {
                                            showNewCallSheet = false
                                            launchCallWithPermission(user, isVideo = true)
                                        }) {
                                            Icon(Icons.Filled.Videocam, contentDescription = "Video call ${user.displayName}", tint = PulseViolet)
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showExportSheet) {
        val providerLabel = when (backupConfig.provider) {
            CloudBackupProvider.PRIVATE_CLOUD -> "Private Cloud"
            CloudBackupProvider.EXTERNAL_HTTPS -> "External HTTPS Cloud"
            CloudBackupProvider.SYSTEM_CLOUD -> "Cloud Drive"
        }
        CallHistoryExportSheet(
            totalCount = calls.size,
            filteredCount = filteredCalls.size,
            activeFilterLabel = activeFilter.label,
            isFiltered = activeFilter != CallHistoryFilter.ALL,
            isBusy = isExporting,
            cloudBackups = cloudBackups,
            activeProviderLabel = providerLabel,
            defaultEmail = backupConfig.defaultEmail,
            initialFormat = backupConfig.defaultFormat,
            onDismiss = {
                if (!isExporting) showExportSheet = false
            },
            onOpenSettings = {
                showExportSheet = false
                showBackupSettingsScreen = true
            },
            onSaveToDevice = { format, filteredOnly ->
                val targetCalls = if (filteredOnly) filteredCalls else calls
                if (targetCalls.isEmpty()) {
                    onToast("No call records available to export.")
                    return@CallHistoryExportSheet
                }
                val content = CallHistoryExporter.serialize(
                    calls = targetCalls,
                    directory = directory,
                    currentUserId = currentUserId,
                    format = format
                )
                val fileName = CallHistoryExporter.suggestedFileName(format)
                pendingExportPayload = Triple(format, content, targetCalls.size)
                when (format) {
                    CallExportFormat.CSV -> saveCsvLauncher.launch(fileName)
                    CallExportFormat.JSON -> saveJsonLauncher.launch(fileName)
                }
            },
            onUploadToCloud = { format, filteredOnly ->
                val targetCalls = if (filteredOnly) filteredCalls else calls
                executeCloudBackup(backupConfig, format, targetCalls, filteredOnly)
            },
            onEmailBackup = { format, filteredOnly ->
                val targetCalls = if (filteredOnly) filteredCalls else calls
                executeEmailBackup(backupConfig, format, targetCalls, closeExportSheet = true)
            },
            onShareBackup = { format, filteredOnly ->
                val targetCalls = if (filteredOnly) filteredCalls else calls
                if (targetCalls.isEmpty()) {
                    onToast("No call records available to export.")
                    return@CallHistoryExportSheet
                }
                isExporting = true
                val content = CallHistoryExporter.serialize(
                    calls = targetCalls,
                    directory = directory,
                    currentUserId = currentUserId,
                    format = format
                )
                val fileName = CallHistoryExporter.suggestedFileName(format)
                scope.launch {
                    CallHistoryExporter.createShareIntent(context, fileName, format, content)
                        .onSuccess { shareIntent ->
                            showExportSheet = false
                            runCatching { context.startActivity(shareIntent) }
                                .onFailure { onToast("No app found to share ${format.label} file.") }
                        }
                        .onFailure { err ->
                            onToast(err.message ?: "Failed to prepare ${format.label} backup.")
                        }
                    isExporting = false
                }
            },
            onEmailSavedCloudBackup = { backup ->
                val fmt = if (backup.format.equals("json", ignoreCase = true)) CallExportFormat.JSON else CallExportFormat.CSV
                val fName = backup.fileName.ifBlank { CallHistoryExporter.suggestedFileName(fmt) }
                isExporting = true
                scope.launch {
                    CallHistoryExporter.createEmailIntent(
                        context = context,
                        fileName = fName,
                        format = fmt,
                        recordCount = backup.recordCount.toInt(),
                        content = backup.payload,
                        recipientEmail = backupConfig.defaultEmail
                    ).onSuccess { emailIntent ->
                        runCatching { context.startActivity(emailIntent) }
                            .onFailure { onToast("No email app found to send backup.") }
                    }.onFailure { err ->
                        onToast(err.message ?: "Failed to attach cloud backup.")
                    }
                    isExporting = false
                }
            },
            onDeleteCloudBackup = onDeleteCloudBackup
        )
    }

    pendingDeleteCall?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteCall = null },
            title = { Text("Remove Call Record?") },
            text = { Text("This call entry will be deleted from your shared call history.") },
            confirmButton = {
                Button(onClick = {
                    onDeleteCallRecord(target.id)
                    pendingDeleteCall = null
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteCall = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
