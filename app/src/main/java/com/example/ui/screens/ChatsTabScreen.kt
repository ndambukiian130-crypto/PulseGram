package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ChatMessage
import com.example.data.ChatTag
import com.example.data.ChatThemeConfig
import com.example.data.ChatThread
import com.example.data.ImagePreset
import com.example.data.ImageUtils
import com.example.data.PublicProfile
import com.example.data.StatusStory
import com.example.ui.components.GhostToggleChip
import com.example.ui.components.MessageStatusCheckmarks
import com.example.ui.components.PulseAvatar
import com.example.ui.components.StatusStrip
import com.example.ui.components.StoryRingState
import com.example.ui.components.formatTimeHHMM
import kotlinx.coroutines.launch

private data class FilteredChatResult(
    val chat: ChatThread,
    val matchedSnippet: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsTabScreen(
    myProfile: PublicProfile?,
    chats: List<ChatThread>,
    directory: List<PublicProfile>,
    statuses: List<StatusStory>,
    currentUserId: String,
    ghostModeEnabled: Boolean,
    pinnedChatIds: List<String> = emptyList(),
    customTags: List<ChatTag> = emptyList(),
    chatTagIds: Map<String, List<String>> = emptyMap(),
    chatThemes: Map<String, ChatThemeConfig> = emptyMap(),
    isDarkTheme: Boolean = true,
    cachedMessagesByChat: Map<String, List<ChatMessage>> = emptyMap(),
    isSearchingMessages: Boolean = false,
    onSearchQueryChanged: (String) -> Unit = {},
    onTogglePinChat: (ChatThread) -> Unit = {},
    onCreateTag: (label: String, colorIndex: Int, assignToChatId: String?) -> Unit = { _, _, _ -> },
    onDeleteTag: (tagId: String) -> Unit = {},
    onToggleTagOnChat: (chatId: String, tagId: String) -> Unit = { _, _ -> },
    onUpdateChatTheme: (chatId: String, config: ChatThemeConfig?) -> Unit = { _, _ -> },
    onToast: (String) -> Unit = {},
    onToggleGhostMode: (Boolean) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit = {},
    onOpenChat: (ChatThread) -> Unit,
    onStartDirectChat: (PublicProfile) -> Unit,
    onCreateGroupChat: (groupName: String, members: List<PublicProfile>, groupAvatarBase64: String?, onDone: () -> Unit) -> Unit,
    onAddStatusClick: () -> Unit,
    onOpenAuthorStatuses: (String) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var searchQuery by remember { mutableStateOf("") }
    var unreadOnly by remember { mutableStateOf(false) }
    var selectedTagId by remember { mutableStateOf<String?>(null) }
    var showNewChatSheet by remember { mutableStateOf(false) }
    var groupCreationMode by remember { mutableStateOf(false) }
    var chatActionTarget by remember { mutableStateOf<ChatThread?>(null) }
    var showTagsSheetForChat by remember { mutableStateOf<ChatThread?>(null) }
    var showManageTagsSheet by remember { mutableStateOf(false) }
    var showThemeSheetForChat by remember { mutableStateOf<ChatThread?>(null) }

    val directoryById = remember(directory) { directory.associateBy { it.userId } }
    val tagsById = remember(customTags) { customTags.associateBy { it.id } }
    val activeSelectedTagId = selectedTagId?.takeIf { it in tagsById }
    val activePinnedIds = remember(pinnedChatIds, chats) {
        val present = chats.map { it.id }.toSet()
        pinnedChatIds.filter { it in present }.distinct().take(3)
    }

    fun resolveChatTitle(chat: ChatThread): String {
        if (chat.groupChat) return chat.groupName.ifBlank { "Group Chat" }
        val peerId = chat.participantIds.firstOrNull { it != currentUserId } ?: currentUserId
        return directoryById[peerId]?.displayName?.ifBlank { null }
            ?: chat.participantNames[peerId]?.ifBlank { null }
            ?: "Pulse User"
    }

    fun resolveChatHandle(chat: ChatThread): String {
        if (chat.groupChat) return ""
        val peerId = chat.participantIds.firstOrNull { it != currentUserId } ?: currentUserId
        return directoryById[peerId]?.username?.ifBlank { null }
            ?: chat.participantHandles[peerId]?.ifBlank { null }
            ?: ""
    }

    fun findMatchingMemberName(chat: ChatThread, normalizedQuery: String): String? {
        if (normalizedQuery.isEmpty()) return null
        val handleQuery = normalizedQuery.removePrefix("@")
        return chat.participantIds
            .filter { it != currentUserId }
            .firstNotNullOfOrNull { pid ->
                val profile = directoryById[pid]
                val name = profile?.displayName?.ifBlank { null } ?: chat.participantNames[pid].orEmpty()
                val handle = profile?.username?.ifBlank { null } ?: chat.participantHandles[pid].orEmpty()
                when {
                    name.lowercase().contains(normalizedQuery) -> name
                    handleQuery.isNotEmpty() && handle.lowercase().contains(handleQuery) ->
                        if (name.isNotBlank()) "$name (@$handle)" else "@$handle"
                    else -> null
                }
            }
    }

    val normalizedQuery = remember(searchQuery) { searchQuery.trim().lowercase() }

    val filteredChatResults = remember(
        chats,
        normalizedQuery,
        unreadOnly,
        activeSelectedTagId,
        chatTagIds,
        directoryById,
        cachedMessagesByChat,
        activePinnedIds
    ) {
        chats.mapNotNull { chat ->
            val unreadCount = chat.unreadBy[currentUserId] ?: 0L
            if (unreadOnly && unreadCount <= 0L) return@mapNotNull null
            if (activeSelectedTagId != null && activeSelectedTagId !in chatTagIds[chat.id].orEmpty()) {
                return@mapNotNull null
            }

            if (normalizedQuery.isEmpty()) {
                return@mapNotNull FilteredChatResult(chat = chat)
            }

            val title = resolveChatTitle(chat)
            val handle = resolveChatHandle(chat)
            val handleQuery = normalizedQuery.removePrefix("@")

            val matchesTitle = title.lowercase().contains(normalizedQuery)
            val matchesDirectHandle = handleQuery.isNotEmpty() && handle.lowercase().contains(handleQuery)
            val matchesLastMessage = chat.lastMessage.lowercase().contains(normalizedQuery)
            val matchedMember = findMatchingMemberName(chat, normalizedQuery)

            val matchedHistoryMsg = cachedMessagesByChat[chat.id]
                ?.firstOrNull { msg ->
                    !msg.deleted &&
                        msg.text.isNotBlank() &&
                        msg.text.lowercase().contains(normalizedQuery)
                }

            when {
                matchesLastMessage -> FilteredChatResult(chat = chat)
                matchedHistoryMsg != null -> {
                    val senderPrefix = if (matchedHistoryMsg.senderId == currentUserId) {
                        "You: "
                    } else if (chat.groupChat) {
                        val sender = directoryById[matchedHistoryMsg.senderId]?.displayName
                            ?: chat.participantNames[matchedHistoryMsg.senderId]
                            ?: matchedHistoryMsg.senderName
                        "${sender.substringBefore(" ")}: "
                    } else {
                        ""
                    }
                    val snippet = buildMatchSnippet(matchedHistoryMsg.text, normalizedQuery)
                    FilteredChatResult(chat = chat, matchedSnippet = "$senderPrefix$snippet")
                }
                matchesTitle || matchesDirectHandle -> FilteredChatResult(chat = chat)
                matchedMember != null -> FilteredChatResult(
                    chat = chat,
                    matchedSnippet = "Participant: $matchedMember"
                )
                else -> null
            }
        }.sortedWith(
            compareBy<FilteredChatResult> { result ->
                val idx = activePinnedIds.indexOf(result.chat.id)
                if (idx >= 0) idx else Int.MAX_VALUE
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    groupCreationMode = false
                    showNewChatSheet = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("new_chat_fab")
            ) {
                Icon(Icons.Filled.AddComment, contentDescription = "New chat or group")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 88.dp)
        ) {
            item(key = "header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "PulseGram",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            val unreadTotal = chats.sumOf { it.unreadBy[currentUserId] ?: 0L }
                            Text(
                                text = when {
                                    ghostModeEnabled -> "Ghost Mode active • Receipts hidden"
                                    unreadTotal > 0 -> "$unreadTotal unread messages"
                                    else -> "Real-time chats & groups"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (ghostModeEnabled) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { onToggleDarkTheme(!isDarkTheme) },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("global_theme_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (isDarkTheme) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                                    contentDescription = if (isDarkTheme) "Switch to light mode" else "Switch to dark mode",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            GhostToggleChip(
                                ghostModeEnabled = ghostModeEnabled,
                                onToggle = onToggleGhostMode
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { next ->
                            searchQuery = next
                            onSearchQueryChanged(next)
                        },
                        placeholder = { Text("Search messages, names, or @handles...") },
                        leadingIcon = {
                            Icon(Icons.Filled.Search, contentDescription = "Search chats")
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        searchQuery = ""
                                        onSearchQueryChanged("")
                                    },
                                    modifier = Modifier.testTag("clear_chat_search_button")
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                onSearchQueryChanged(searchQuery)
                                focusManager.clearFocus()
                            }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_search_input")
                    )

                    if (isSearchingMessages) {
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item(key = "filter_all") {
                            FilterChip(
                                selected = !unreadOnly && activeSelectedTagId == null,
                                onClick = {
                                    unreadOnly = false
                                    selectedTagId = null
                                },
                                label = { Text("All") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                        item(key = "filter_unread") {
                            FilterChip(
                                selected = unreadOnly,
                                onClick = { unreadOnly = !unreadOnly },
                                label = { Text("Unread") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                        items(customTags, key = { "filter_tag_${it.id}" }) { tag ->
                            val tagColor = chatTagColor(tag.colorIndex)
                            val selected = activeSelectedTagId == tag.id
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedTagId = if (selected) null else tag.id
                                },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(tagColor)
                                    )
                                },
                                label = { Text(tag.label, maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = tagColor.copy(alpha = 0.2f),
                                    selectedLabelColor = tagColor
                                ),
                                modifier = Modifier.testTag("filter_tag_${tag.id}")
                            )
                        }
                        item(key = "manage_labels_chip") {
                            FilterChip(
                                selected = false,
                                onClick = { showManageTagsSheet = true },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Label,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text("Labels") },
                                modifier = Modifier.testTag("manage_labels_chip")
                            )
                        }
                    }

                    if (normalizedQuery.isNotEmpty() || activePinnedIds.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (normalizedQuery.isNotEmpty()) {
                                Text(
                                    text = "${filteredChatResults.size} result${if (filteredChatResults.size == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else if (activePinnedIds.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Filled.PushPin,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${activePinnedIds.size}/3 pinned",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            if (normalizedQuery.isEmpty()) {
                item(key = "status_strip") {
                    StatusStrip(
                        myName = myProfile?.displayName ?: "You",
                        myAvatarBase64 = myProfile?.avatarBase64 ?: "",
                        statuses = statuses,
                        directoryById = directoryById,
                        currentUserId = currentUserId,
                        onAddStatusClick = onAddStatusClick,
                        onOpenAuthorStatuses = onOpenAuthorStatuses
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                }
            }

            if (filteredChatResults.isEmpty()) {
                item(key = "empty_chats") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = if (normalizedQuery.isNotEmpty()) Icons.Filled.Search else Icons.AutoMirrored.Filled.Chat,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = when {
                                normalizedQuery.isNotEmpty() -> "No matches found"
                                unreadOnly -> "All caught up!"
                                else -> "No conversations yet"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = when {
                                normalizedQuery.isNotEmpty() ->
                                    "No conversations, participants, or messages match \"${searchQuery.trim()}\"."
                                else ->
                                    "Tap the + button to start a live chat or create a group with registered friends."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (normalizedQuery.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(16.dp))
                            OutlinedButton(
                                onClick = {
                                    searchQuery = ""
                                    onSearchQueryChanged("")
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("empty_clear_chat_search_button")
                            ) {
                                Text("Clear search")
                            }
                        } else if (directory.isEmpty()) {
                            Spacer(modifier = Modifier.height(16.dp))
                            OutlinedButton(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "Join me on PulseGram! Sign in with Google and find me at @${myProfile?.username ?: "pulse_user"}."
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Invite Friends to PulseGram"))
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("chats_invite_friends_button")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Share Invite Link")
                            }
                        }
                    }
                }
            } else {
                items(filteredChatResults, key = { it.chat.id }) { result ->
                    val chat = result.chat
                    val peerId = chat.participantIds.firstOrNull { it != currentUserId }
                    val peerProfile = if (!chat.groupChat && peerId != null) directoryById[peerId] else null
                    val peerHasUnseenStory = !chat.groupChat && peerId != null &&
                        statuses.any { it.authorId == peerId && currentUserId !in it.viewerIds }
                    val peerHasAnyStory = !chat.groupChat && peerId != null &&
                        statuses.any { it.authorId == peerId }

                    val assignedTags = chatTagIds[chat.id].orEmpty().mapNotNull { tagsById[it] }
                    ChatThreadRow(
                        chat = chat,
                        title = resolveChatTitle(chat),
                        avatarBase64 = if (chat.groupChat) chat.groupAvatarBase64 else (peerProfile?.avatarBase64 ?: ""),
                        colorSeed = if (chat.groupChat) chat.id else (peerId ?: chat.id),
                        peerOnline = !ghostModeEnabled && !chat.groupChat && peerProfile != null && !peerProfile.ghostMode && peerProfile.online,
                        currentUserId = currentUserId,
                        ghostModeEnabled = ghostModeEnabled,
                        directoryById = directoryById,
                        isPinned = chat.id in activePinnedIds,
                        tags = assignedTags,
                        searchQuery = normalizedQuery,
                        matchedSnippet = result.matchedSnippet,
                        ringState = when {
                            peerHasUnseenStory -> StoryRingState.UNSEEN
                            peerHasAnyStory -> StoryRingState.VIEWED
                            else -> StoryRingState.NONE
                        },
                        onClick = { onOpenChat(chat) },
                        onLongClick = { chatActionTarget = chat }
                    )
                }
            }
        }
    }

    chatActionTarget?.let { targetChat ->
        val isPinned = targetChat.id in activePinnedIds
        val atPinLimit = !isPinned && activePinnedIds.size >= 3
        ModalBottomSheet(
            onDismissRequest = { chatActionTarget = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = resolveChatTitle(targetChat),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                ListItem(
                    headlineContent = { Text("Open conversation") },
                    leadingContent = {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null)
                    },
                    modifier = Modifier.clickable {
                        chatActionTarget = null
                        onOpenChat(targetChat)
                    }
                )
                ListItem(
                    headlineContent = {
                        Text(
                            text = if (isPinned) "Unpin conversation" else "Pin to top",
                            color = if (atPinLimit) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    supportingContent = {
                        Text(
                            text = when {
                                isPinned -> "Remove from pinned section (${activePinnedIds.size}/3 used)"
                                atPinLimit -> "Maximum of 3 pinned chats reached. Unpin one first."
                                else -> "Keep at the top of your Chats list (${activePinnedIds.size}/3 used)"
                            }
                        )
                    },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = null,
                            tint = if (isPinned) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    modifier = Modifier
                        .clickable {
                            chatActionTarget = null
                            onTogglePinChat(targetChat)
                        }
                        .testTag("toggle_pin_chat_action")
                )
                ListItem(
                    headlineContent = { Text("Labels & tags") },
                    supportingContent = {
                        val labels = chatTagIds[targetChat.id].orEmpty().mapNotNull { tagsById[it]?.label }
                        Text(
                            text = if (labels.isEmpty()) "Categorize as Work, Family, Close Friends..."
                            else labels.joinToString(", ")
                        )
                    },
                    leadingContent = {
                        Icon(Icons.Filled.Label, contentDescription = null)
                    },
                    modifier = Modifier
                        .clickable {
                            chatActionTarget = null
                            showTagsSheetForChat = targetChat
                        }
                        .testTag("manage_chat_tags_action")
                )
                ListItem(
                    headlineContent = { Text("Theme & wallpaper") },
                    supportingContent = { Text("Customize chat colors and background") },
                    leadingContent = {
                        Icon(Icons.Filled.Palette, contentDescription = null)
                    },
                    modifier = Modifier
                        .clickable {
                            chatActionTarget = null
                            showThemeSheetForChat = targetChat
                        }
                        .testTag("manage_chat_theme_action")
                )
            }
        }
    }

    if (showManageTagsSheet || showTagsSheetForChat != null) {
        val targetChat = showTagsSheetForChat
        ChatTagsSheet(
            targetChatId = targetChat?.id,
            targetChatTitle = targetChat?.let { resolveChatTitle(it) },
            customTags = customTags,
            assignedTagIds = targetChat?.let { chatTagIds[it.id].orEmpty() }.orEmpty(),
            onDismiss = {
                showManageTagsSheet = false
                showTagsSheetForChat = null
            },
            onCreateTag = onCreateTag,
            onDeleteTag = onDeleteTag,
            onToggleTagOnChat = onToggleTagOnChat
        )
    }

    showThemeSheetForChat?.let { targetChat ->
        ChatThemeSheet(
            chatId = targetChat.id,
            chatTitle = resolveChatTitle(targetChat),
            currentConfig = chatThemes[targetChat.id] ?: com.example.data.ChatThemeConfig(),
            isDark = isDarkTheme,
            onDismiss = { showThemeSheetForChat = null },
            onApplyTheme = { cfg, _ ->
                onUpdateChatTheme(targetChat.id, cfg)
            },
            onToast = onToast
        )
    }

    if (showNewChatSheet) {
        ModalBottomSheet(
            onDismissRequest = { showNewChatSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            if (!groupCreationMode) {
                var userQuery by remember { mutableStateOf("") }
                val queryHash = remember(userQuery) {
                    val trimmed = userQuery.trim()
                    if (trimmed.contains("@") && trimmed.contains(".")) ImageUtils.sha256Hex(trimmed) else ""
                }
                val filteredDirectory = remember(directory, userQuery, queryHash) {
                    val q = userQuery.trim().removePrefix("@").lowercase()
                    directory.filter {
                        q.isEmpty() ||
                            it.displayName.lowercase().contains(q) ||
                            it.username.lowercase().contains(q) ||
                            (queryHash.isNotEmpty() && it.emailHash == queryHash)
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "New Conversation",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        onClick = { groupCreationMode = true },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_group_option")
                    ) {
                        ListItem(
                            headlineContent = {
                                Text(
                                    text = "New Group",
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            },
                            supportingContent = {
                                Text("Add multiple friends into a real-time group chat")
                            },
                            leadingContent = {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Filled.GroupAdd,
                                            contentDescription = "New Group",
                                            tint = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = userQuery,
                        onValueChange = { userQuery = it },
                        placeholder = { Text("Search name, @username, or email...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    if (filteredDirectory.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (directory.isEmpty()) "No other users registered yet" else "No matching users",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Invite friends to join PulseGram with their Google account.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.height(300.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(filteredDirectory, key = { it.userId }) { user ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            showNewChatSheet = false
                                            onStartDirectChat(user)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    PulseAvatar(
                                        name = user.displayName,
                                        colorSeed = user.userId,
                                        avatarBase64 = user.avatarBase64,
                                        size = 46.dp,
                                        online = !ghostModeEnabled && !user.ghostMode && user.online
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = user.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "@${user.username} • ${user.about}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            } else {
                NewGroupBuilderSheetContent(
                    directory = directory,
                    onBack = { groupCreationMode = false },
                    onCreateGroup = { groupName, members, groupAvatarB64 ->
                        onCreateGroupChat(groupName, members, groupAvatarB64) {
                            showNewChatSheet = false
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun NewGroupBuilderSheetContent(
    directory: List<PublicProfile>,
    onBack: () -> Unit,
    onCreateGroup: (groupName: String, members: List<PublicProfile>, groupAvatarBase64: String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var groupName by remember { mutableStateOf("") }
    var groupAvatarBase64 by remember { mutableStateOf<String?>(null) }
    var search by remember { mutableStateOf("") }
    val selectedIds = remember { mutableStateListOf<String>() }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                groupAvatarBase64 = ImageUtils.compressUriToBase64(context, uri, ImagePreset.GROUP_AVATAR)
            }
        }
    }

    val filtered = remember(directory, search) {
        val q = search.trim().removePrefix("@").lowercase()
        directory.filter {
            q.isEmpty() || it.displayName.lowercase().contains(q) || it.username.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to New Conversation")
            }
            Text(
                text = "New Group (${selectedIds.size} selected)",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.clickable {
                    avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                contentAlignment = Alignment.BottomEnd
            ) {
                PulseAvatar(
                    name = groupName.ifBlank { "Group" },
                    colorSeed = "group",
                    avatarBase64 = groupAvatarBase64 ?: "",
                    size = 56.dp,
                    isGroup = groupAvatarBase64 == null
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CameraAlt,
                        contentDescription = "Set group icon",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(4.dp)
                    )
                }
            }
            OutlinedTextField(
                value = groupName,
                onValueChange = { groupName = it },
                label = { Text("Group Name") },
                placeholder = { Text("Weekend Squad, Project Team...") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("new_group_name_input")
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Filter members...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))

        if (filtered.isEmpty()) {
            Text(
                text = "No registered users available to add yet. Share an invite link to add friends!",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.height(230.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(filtered, key = { it.userId }) { member ->
                    val isChecked = member.userId in selectedIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                if (isChecked) selectedIds.remove(member.userId)
                                else selectedIds.add(member.userId)
                            }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isChecked,
                            onCheckedChange = { checked ->
                                if (checked && !isChecked) selectedIds.add(member.userId)
                                else if (!checked) selectedIds.remove(member.userId)
                            }
                        )
                        PulseAvatar(
                            name = member.displayName,
                            colorSeed = member.userId,
                            avatarBase64 = member.avatarBase64,
                            size = 40.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = member.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "@${member.username}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = {
                val chosenMembers = directory.filter { it.userId in selectedIds }
                onCreateGroup(groupName, chosenMembers, groupAvatarBase64)
            },
            enabled = groupName.isNotBlank() && selectedIds.isNotEmpty(),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("create_group_submit_button")
        ) {
            Text("Create Group", fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatThreadRow(
    chat: ChatThread,
    title: String,
    avatarBase64: String,
    colorSeed: String,
    peerOnline: Boolean,
    currentUserId: String,
    ghostModeEnabled: Boolean,
    directoryById: Map<String, PublicProfile>,
    isPinned: Boolean = false,
    tags: List<ChatTag> = emptyList(),
    searchQuery: String = "",
    matchedSnippet: String? = null,
    ringState: StoryRingState,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val highlightColor = MaterialTheme.colorScheme.primary
    val unreadCount = chat.unreadBy[currentUserId] ?: 0L
    val activeTypers = if (ghostModeEnabled) {
        emptyList()
    } else {
        chat.typingUids.filter { uid ->
            uid != currentUserId && directoryById[uid]?.ghostMode != true
        }
    }
    val typingLabel = when {
        activeTypers.isEmpty() -> null
        !chat.groupChat -> "typing..."
        activeTypers.size == 1 -> {
            val typerId = activeTypers.first()
            val name = directoryById[typerId]?.displayName ?: chat.participantNames[typerId] ?: "Someone"
            "${name.substringBefore(" ")} is typing..."
        }
        else -> "${activeTypers.size} people typing..."
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isPinned) MaterialTheme.colorScheme.primary.copy(alpha = 0.05f)
                else Color.Transparent
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("chat_row_${chat.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PulseAvatar(
            name = title,
            colorSeed = colorSeed,
            avatarBase64 = avatarBase64,
            size = 54.dp,
            online = peerOnline,
            isGroup = chat.groupChat,
            ringState = ringState
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = highlightKeyword(title, searchQuery, highlightColor),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isPinned) {
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = "Pinned conversation",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(13.dp)
                                .testTag("pinned_badge_${chat.id}")
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        text = formatTimeHHMM(chat.lastMessageAt ?: chat.updatedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (unreadCount > 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (typingLabel != null && matchedSnippet == null) {
                    Text(
                        text = typingLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                } else if (matchedSnippet != null) {
                    Text(
                        text = highlightKeyword(matchedSnippet, searchQuery, highlightColor),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    if (chat.lastMessageSenderId == currentUserId && chat.lastMessage.isNotBlank()) {
                        MessageStatusCheckmarks(
                            status = chat.lastMessageStatus,
                            forceSentOnly = ghostModeEnabled
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    val previewText = when {
                        chat.lastMessage.isBlank() && chat.groupChat -> "Group • ${chat.participantIds.size} members"
                        chat.lastMessage.isBlank() -> "Tap to send a message"
                        chat.groupChat && chat.lastMessageSenderId.isNotBlank() && chat.lastMessageSenderId != currentUserId -> {
                            val sender = directoryById[chat.lastMessageSenderId]?.displayName
                                ?: chat.participantNames[chat.lastMessageSenderId]
                                ?: "Member"
                            "${sender.substringBefore(" ")}: ${chat.lastMessage}"
                        }
                        else -> chat.lastMessage
                    }
                    Text(
                        text = highlightKeyword(previewText, searchQuery, highlightColor),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (unreadCount > 0) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = unreadCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            if (tags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tags.take(2).forEach { tag ->
                        ChatTagPill(tag = tag)
                    }
                    if (tags.size > 2) {
                        Text(
                            text = "+${tags.size - 2}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private fun buildMatchSnippet(fullText: String, normalizedQuery: String): String {
    val clean = fullText.replace('\n', ' ').trim()
    val idx = clean.lowercase().indexOf(normalizedQuery)
    if (idx < 0 || clean.length <= 72) return clean
    val start = (idx - 22).coerceAtLeast(0)
    val end = (idx + normalizedQuery.length + 38).coerceAtMost(clean.length)
    val prefix = if (start > 0) "…" else ""
    val suffix = if (end < clean.length) "…" else ""
    return "$prefix${clean.substring(start, end).trim()}$suffix"
}

private fun highlightKeyword(
    text: String,
    normalizedQuery: String,
    highlightColor: Color
): AnnotatedString {
    if (normalizedQuery.isEmpty()) return AnnotatedString(text)
    val lower = text.lowercase()
    return buildAnnotatedString {
        append(text)
        var startIndex = 0
        while (startIndex < lower.length) {
            val matchIndex = lower.indexOf(normalizedQuery, startIndex)
            if (matchIndex < 0) break
            addStyle(
                style = SpanStyle(
                    color = highlightColor,
                    fontWeight = FontWeight.SemiBold
                ),
                start = matchIndex,
                end = matchIndex + normalizedQuery.length
            )
            startIndex = matchIndex + normalizedQuery.length
        }
    }
}
