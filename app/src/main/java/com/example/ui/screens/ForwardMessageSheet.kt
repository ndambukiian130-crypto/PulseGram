package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ChatMessage
import com.example.data.ChatThread
import com.example.data.PublicProfile
import com.example.ui.components.PulseAvatar
import com.example.ui.components.PulseMediaImage

private enum class ForwardFilter {
    ALL, DIRECT, GROUPS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForwardMessageSheet(
    message: ChatMessage,
    currentChatId: String,
    allChats: List<ChatThread>,
    directoryById: Map<String, PublicProfile>,
    currentUserId: String,
    onDismiss: () -> Unit,
    onConfirmForward: (List<ChatThread>, onComplete: () -> Unit) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(ForwardFilter.ALL) }
    var isSending by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<String>() }

    fun resolveTitle(chat: ChatThread): String {
        if (chat.groupChat) return chat.groupName.ifBlank { "Group Chat" }
        val peerId = chat.participantIds.firstOrNull { it != currentUserId } ?: currentUserId
        return directoryById[peerId]?.displayName?.ifBlank { null }
            ?: chat.participantNames[peerId]?.ifBlank { null }
            ?: "Pulse User"
    }

    fun resolveSubtitle(chat: ChatThread): String {
        if (chat.groupChat) {
            return "Group • ${chat.participantIds.size} members"
        }
        val peerId = chat.participantIds.firstOrNull { it != currentUserId } ?: currentUserId
        val handle = directoryById[peerId]?.username?.ifBlank { null }
            ?: chat.participantHandles[peerId]?.ifBlank { null }
            ?: ""
        return if (handle.isNotBlank()) "@$handle" else "Direct chat"
    }

    val destinations = remember(allChats, currentChatId, searchQuery, filter, directoryById) {
        val q = searchQuery.trim().removePrefix("@").lowercase()
        allChats
            .filter { it.id != currentChatId }
            .filter { chat ->
                when (filter) {
                    ForwardFilter.ALL -> true
                    ForwardFilter.DIRECT -> !chat.groupChat
                    ForwardFilter.GROUPS -> chat.groupChat
                }
            }
            .filter { chat ->
                if (q.isEmpty()) return@filter true
                val titleMatch = resolveTitle(chat).lowercase().contains(q)
                val memberMatch = chat.participantIds
                    .filter { it != currentUserId }
                    .any { pid ->
                        val profile = directoryById[pid]
                        val name = (profile?.displayName ?: chat.participantNames[pid]).orEmpty().lowercase()
                        val handle = (profile?.username ?: chat.participantHandles[pid]).orEmpty().lowercase()
                        name.contains(q) || handle.contains(q)
                    }
                titleMatch || memberMatch
            }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isSending) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Forward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Forward message",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = { if (!isSending) onDismiss() },
                    modifier = Modifier.testTag("forward_sheet_close_button")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Compact preview of the message being forwarded
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (message.imageBase64.isNotBlank()) {
                        PulseMediaImage(
                            imageBase64 = message.imageBase64,
                            contentDescription = "Forwarded photo preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    } else if (message.audioBase64.isNotBlank() || message.audioUrl.isNotBlank()) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    } else if (message.fileBase64.isNotBlank()) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.InsertDriveFile,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    val previewLabel = when {
                        message.text.isNotBlank() -> message.text
                        message.audioBase64.isNotBlank() || message.audioUrl.isNotBlank() ->
                            "Voice note (${message.audioDurationSec.coerceAtLeast(1L)}s)"
                        message.fileBase64.isNotBlank() -> when (message.messageType) {
                            "video" -> "Video: ${message.fileName.ifBlank { "video" }}"
                            "apk" -> "APK: ${message.fileName.ifBlank { "app.apk" }}"
                            else -> "File: ${message.fileName.ifBlank { "attachment" }}"
                        }
                        message.imageBase64.isNotBlank() -> "Photo"
                        else -> "Message"
                    }
                    Text(
                        text = previewLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search chats, groups, or @handles...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("forward_search_input")
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ForwardFilter.entries.forEach { entry ->
                    val label = when (entry) {
                        ForwardFilter.ALL -> "All"
                        ForwardFilter.DIRECT -> "Direct"
                        ForwardFilter.GROUPS -> "Groups"
                    }
                    FilterChip(
                        selected = filter == entry,
                        onClick = { filter = entry },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            if (destinations.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (allChats.count { it.id != currentChatId } == 0) {
                            "Start another chat or group to forward messages."
                        } else {
                            "No matching conversations."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(destinations, key = { it.id }) { targetChat ->
                        val isSelected = targetChat.id in selectedIds
                        val peerId = targetChat.participantIds.firstOrNull { it != currentUserId }
                        val peerAvatar = if (targetChat.groupChat) {
                            targetChat.groupAvatarBase64
                        } else {
                            peerId?.let { directoryById[it]?.avatarBase64 }.orEmpty()
                        }
                        val title = resolveTitle(targetChat)
                        val subtitle = resolveSubtitle(targetChat)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isSending) {
                                    if (isSelected) selectedIds.remove(targetChat.id)
                                    else selectedIds.add(targetChat.id)
                                }
                                .padding(horizontal = 4.dp, vertical = 10.dp)
                                .testTag("forward_target_${targetChat.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PulseAvatar(
                                name = title,
                                colorSeed = if (targetChat.groupChat) targetChat.id else (peerId ?: targetChat.id),
                                avatarBase64 = peerAvatar,
                                size = 44.dp,
                                isGroup = targetChat.groupChat
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { checked ->
                                    if (isSending) return@Checkbox
                                    if (checked) {
                                        if (targetChat.id !in selectedIds) selectedIds.add(targetChat.id)
                                    } else {
                                        selectedIds.remove(targetChat.id)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = {
                    val chosenChats = allChats.filter { it.id in selectedIds }
                    if (chosenChats.isEmpty() || isSending) return@Button
                    isSending = true
                    onConfirmForward(chosenChats) {
                        isSending = false
                        onDismiss()
                    }
                },
                enabled = selectedIds.isNotEmpty() && !isSending,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("confirm_forward_button")
            ) {
                if (isSending) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Forwarding...")
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Forward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when (selectedIds.size) {
                            0 -> "Select chats to forward"
                            1 -> "Forward message"
                            else -> "Forward to ${selectedIds.size} chats"
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
