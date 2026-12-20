package com.example.data

enum class SearchContentFilter(val label: String) {
    ALL("All"),
    MEDIA("Media"),
    LINKS("Links"),
    DOCUMENTS("Documents"),
    STARRED("Starred")
}

data class ChatSearchThreadMatch(
    val chat: ChatThread,
    val title: String,
    val handle: String,
    val matchedSnippet: String? = null
)

data class MessageSearchHit(
    val chat: ChatThread,
    val chatTitle: String,
    val chatAvatarBase64: String,
    val chatColorSeed: String,
    val message: ChatMessage,
    val senderDisplayName: String,
    val senderHandle: String,
    val snippet: String,
    val attachmentLabel: String? = null,
    val isStarred: Boolean = false,
    val containsLink: Boolean = false,
    val sortTimestampMs: Long = 0L
)

data class ChatGlobalSearchResults(
    val conversations: List<ChatSearchThreadMatch> = emptyList(),
    val messages: List<MessageSearchHit> = emptyList()
)

object ChatGlobalSearch {

    private val URL_REGEX = Regex(
        pattern = """(?:https?://|www\.)[^\s<>()]+|\b[a-zA-Z0-9-]+(?:\.[a-zA-Z0-9-]+)+\.(?:com|org|net|io|dev|app|ai|edu|gov|co|me|info)(?:/[^\s<>()]*)?""",
        option = RegexOption.IGNORE_CASE
    )

    fun containsUrl(text: String): Boolean =
        text.isNotBlank() && URL_REGEX.containsMatchIn(text)

    fun extractFirstUrl(text: String): String? =
        if (text.isBlank()) null else URL_REGEX.find(text)?.value

    fun isMediaMessage(msg: ChatMessage): Boolean =
        !msg.deleted && (
            msg.imageBase64.isNotBlank() ||
                msg.audioBase64.isNotBlank() ||
                msg.audioUrl.isNotBlank() ||
                msg.messageType == "video"
            )

    fun isDocumentMessage(msg: ChatMessage): Boolean =
        !msg.deleted && msg.fileBase64.isNotBlank() && msg.messageType != "video"

    fun isStarredByUser(msg: ChatMessage, currentUserId: String): Boolean =
        !msg.deleted && currentUserId.isNotBlank() && currentUserId in msg.starredBy

    fun matchesContentFilter(
        msg: ChatMessage,
        filter: SearchContentFilter,
        currentUserId: String
    ): Boolean = when (filter) {
        SearchContentFilter.ALL -> !msg.deleted
        SearchContentFilter.MEDIA -> isMediaMessage(msg)
        SearchContentFilter.LINKS -> !msg.deleted && containsUrl(msg.text)
        SearchContentFilter.DOCUMENTS -> isDocumentMessage(msg)
        SearchContentFilter.STARRED -> isStarredByUser(msg, currentUserId)
    }

    fun filter(
        query: String,
        chats: List<ChatThread>,
        currentUserId: String,
        myProfile: PublicProfile?,
        directoryById: Map<String, PublicProfile>,
        cachedMessagesByChat: Map<String, List<ChatMessage>>,
        unreadOnly: Boolean = false,
        selectedTagId: String? = null,
        chatTagIds: Map<String, List<String>> = emptyMap(),
        tagsById: Map<String, ChatTag> = emptyMap(),
        pinnedChatIds: List<String> = emptyList(),
        contentFilter: SearchContentFilter = SearchContentFilter.ALL,
        nowMs: Long = System.currentTimeMillis()
    ): ChatGlobalSearchResults {
        val trimmed = query.trim()
        val normalizedQuery = trimmed.lowercase()
        val handleQuery = normalizedQuery.removePrefix("@")
        val isHandleLookup = trimmed.startsWith("@")

        val eligibleChats = chats.filter { chat ->
            val unreadCount = chat.unreadBy[currentUserId] ?: 0L
            if (unreadOnly && unreadCount <= 0L) return@filter false
            if (selectedTagId != null && selectedTagId !in chatTagIds[chat.id].orEmpty()) {
                return@filter false
            }
            true
        }

        if (normalizedQuery.isEmpty() && contentFilter == SearchContentFilter.ALL) {
            val allThreads = eligibleChats.map { chat ->
                ChatSearchThreadMatch(
                    chat = chat,
                    title = resolveChatTitle(chat, currentUserId, directoryById),
                    handle = resolveDirectPeerHandle(chat, currentUserId, directoryById)
                )
            }.sortedWith(
                compareBy { match ->
                    val idx = pinnedChatIds.indexOf(match.chat.id)
                    if (idx >= 0) idx else Int.MAX_VALUE
                }
            )
            return ChatGlobalSearchResults(conversations = allThreads, messages = emptyList())
        }

        val matchingMessages = mutableListOf<MessageSearchHit>()
        val conversationMatches = mutableListOf<ChatSearchThreadMatch>()

        eligibleChats.forEach { chat ->
            val title = resolveChatTitle(chat, currentUserId, directoryById)
            val peerId = chat.participantIds.firstOrNull { it != currentUserId }
            val directHandle = resolveDirectPeerHandle(chat, currentUserId, directoryById)
            val peerAvatar = if (chat.groupChat) {
                chat.groupAvatarBase64
            } else {
                peerId?.let { directoryById[it]?.avatarBase64 }.orEmpty()
            }
            val colorSeed = if (chat.groupChat) chat.id else (peerId ?: chat.id)

            // 1. Collect matching individual messages from decrypted cache for this conversation
            val cachedMsgs = cachedMessagesByChat[chat.id].orEmpty()
            var firstMessageSnippet: String? = null

            cachedMsgs.forEach { msg ->
                if (msg.deleted || PulseE2eeCrypto.isMessageExpired(msg, nowMs)) return@forEach
                if (!matchesContentFilter(msg, contentFilter, currentUserId)) return@forEach

                val senderName = resolveSenderName(msg, chat, currentUserId, myProfile, directoryById)
                val senderHandle = resolveSenderHandle(msg, chat, currentUserId, myProfile, directoryById)

                val queryMatches = if (normalizedQuery.isEmpty()) {
                    true
                } else {
                    val textMatch = !isHandleLookup && msg.text.lowercase().contains(normalizedQuery)
                    val fileMatch = !isHandleLookup && msg.fileName.lowercase().contains(normalizedQuery)
                    val replyMatch = !isHandleLookup && msg.replyPreview.lowercase().contains(normalizedQuery)
                    val senderHandleMatch = handleQuery.isNotEmpty() && senderHandle.lowercase().contains(handleQuery)
                    val senderNameMatch = !isHandleLookup && senderName.lowercase().contains(normalizedQuery)
                    val literalAtMatch = isHandleLookup && msg.text.lowercase().contains(normalizedQuery)
                    textMatch || fileMatch || replyMatch || senderHandleMatch || senderNameMatch || literalAtMatch
                }

                if (queryMatches) {
                    val hasUrl = containsUrl(msg.text)
                    val attachmentLabel = buildAttachmentLabel(msg)
                        ?: if (contentFilter == SearchContentFilter.LINKS || hasUrl) "Link" else null
                    val baseDisplayText = when {
                        msg.text.isNotBlank() -> msg.text
                        msg.fileName.isNotBlank() -> msg.fileName
                        attachmentLabel != null -> attachmentLabel
                        msg.replyPreview.isNotBlank() -> "Reply: ${msg.replyPreview}"
                        else -> "Message"
                    }
                    val snippetQuery = if (normalizedQuery.isNotEmpty() && msg.text.lowercase().contains(normalizedQuery)) {
                        normalizedQuery
                    } else {
                        ""
                    }
                    val snippet = buildMatchSnippet(baseDisplayText, snippetQuery)
                    if (firstMessageSnippet == null) {
                        val prefix = if (msg.senderId == currentUserId) {
                            "You: "
                        } else if (senderHandle.isNotBlank() && isHandleLookup) {
                            "@$senderHandle: "
                        } else {
                            "${senderName.substringBefore(" ")}: "
                        }
                        firstMessageSnippet = "$prefix$snippet"
                    }
                    matchingMessages += MessageSearchHit(
                        chat = chat,
                        chatTitle = title,
                        chatAvatarBase64 = peerAvatar,
                        chatColorSeed = colorSeed,
                        message = msg,
                        senderDisplayName = senderName,
                        senderHandle = senderHandle,
                        snippet = snippet,
                        attachmentLabel = attachmentLabel,
                        isStarred = isStarredByUser(msg, currentUserId),
                        containsLink = hasUrl,
                        sortTimestampMs = msg.createdAt?.toDate()?.time ?: 0L
                    )
                }
            }

            // 2. Match conversation-level fields (when no content filter narrows results, include thread title/handle/tags/lastMessage;
            // when a content filter is active, only include conversations that hold matching filtered messages).
            if (contentFilter == SearchContentFilter.ALL) {
                val matchesTitle = !isHandleLookup && title.lowercase().contains(normalizedQuery)
                val matchesDirectHandle = handleQuery.isNotEmpty() && directHandle.lowercase().contains(handleQuery)
                val matchesLastMessage = chat.lastMessage.isNotBlank() && (
                    (!isHandleLookup && chat.lastMessage.lowercase().contains(normalizedQuery)) ||
                        (isHandleLookup && chat.lastMessage.lowercase().contains(normalizedQuery))
                    )
                val matchedMemberLabel = findMatchingMemberLabel(chat, currentUserId, directoryById, normalizedQuery, handleQuery, isHandleLookup)
                val matchesTag = !isHandleLookup && chatTagIds[chat.id].orEmpty().any { tagId ->
                    tagsById[tagId]?.label?.lowercase()?.contains(normalizedQuery) == true
                }

                val snippetForChat = when {
                    matchesLastMessage -> buildMatchSnippet(chat.lastMessage, normalizedQuery)
                    firstMessageSnippet != null -> firstMessageSnippet
                    matchesTitle || matchesDirectHandle -> null
                    matchedMemberLabel != null -> "Member: $matchedMemberLabel"
                    matchesTag -> {
                        val matchedTagName = chatTagIds[chat.id].orEmpty()
                            .mapNotNull { tagsById[it]?.label }
                            .firstOrNull { it.lowercase().contains(normalizedQuery) }
                        matchedTagName?.let { "Label: $it" }
                    }
                    else -> null
                }

                if (matchesTitle || matchesDirectHandle || matchesLastMessage || matchedMemberLabel != null || matchesTag || firstMessageSnippet != null) {
                    conversationMatches += ChatSearchThreadMatch(
                        chat = chat,
                        title = title,
                        handle = directHandle,
                        matchedSnippet = snippetForChat
                    )
                }
            } else if (firstMessageSnippet != null) {
                conversationMatches += ChatSearchThreadMatch(
                    chat = chat,
                    title = title,
                    handle = directHandle,
                    matchedSnippet = firstMessageSnippet
                )
            }
        }

        val sortedConversations = conversationMatches.sortedWith(
            compareBy { match ->
                val idx = pinnedChatIds.indexOf(match.chat.id)
                if (idx >= 0) idx else Int.MAX_VALUE
            }
        )
        val sortedMessages = matchingMessages
            .distinctBy { "${it.chat.id}|${it.message.id}" }
            .sortedByDescending { it.sortTimestampMs }

        return ChatGlobalSearchResults(
            conversations = sortedConversations,
            messages = sortedMessages
        )
    }

    fun resolveChatTitle(
        chat: ChatThread,
        currentUserId: String,
        directoryById: Map<String, PublicProfile>
    ): String {
        if (chat.groupChat) return chat.groupName.ifBlank { "Group Chat" }
        val peerId = chat.participantIds.firstOrNull { it != currentUserId } ?: currentUserId
        return directoryById[peerId]?.displayName?.ifBlank { null }
            ?: chat.participantNames[peerId]?.ifBlank { null }
            ?: "Pulse User"
    }

    fun resolveDirectPeerHandle(
        chat: ChatThread,
        currentUserId: String,
        directoryById: Map<String, PublicProfile>
    ): String {
        if (chat.groupChat) return ""
        val peerId = chat.participantIds.firstOrNull { it != currentUserId } ?: currentUserId
        return directoryById[peerId]?.username?.ifBlank { null }
            ?: chat.participantHandles[peerId]?.ifBlank { null }
            ?: ""
    }

    fun resolveSenderName(
        msg: ChatMessage,
        chat: ChatThread,
        currentUserId: String,
        myProfile: PublicProfile?,
        directoryById: Map<String, PublicProfile>
    ): String {
        if (msg.senderId == currentUserId) {
            return myProfile?.displayName?.ifBlank { null } ?: "You"
        }
        return directoryById[msg.senderId]?.displayName?.ifBlank { null }
            ?: chat.participantNames[msg.senderId]?.ifBlank { null }
            ?: msg.senderName.ifBlank { "Pulse User" }
    }

    fun resolveSenderHandle(
        msg: ChatMessage,
        chat: ChatThread,
        currentUserId: String,
        myProfile: PublicProfile?,
        directoryById: Map<String, PublicProfile>
    ): String {
        if (msg.senderId == currentUserId) {
            return myProfile?.username?.ifBlank { null }
                ?: chat.participantHandles[currentUserId]?.ifBlank { null }
                ?: ""
        }
        return directoryById[msg.senderId]?.username?.ifBlank { null }
            ?: chat.participantHandles[msg.senderId]?.ifBlank { null }
            ?: ""
    }

    private fun findMatchingMemberLabel(
        chat: ChatThread,
        currentUserId: String,
        directoryById: Map<String, PublicProfile>,
        normalizedQuery: String,
        handleQuery: String,
        isHandleLookup: Boolean
    ): String? {
        if (normalizedQuery.isEmpty()) return null
        return chat.participantIds
            .filter { it != currentUserId }
            .firstNotNullOfOrNull { pid ->
                val profile = directoryById[pid]
                val name = profile?.displayName?.ifBlank { null } ?: chat.participantNames[pid].orEmpty()
                val handle = profile?.username?.ifBlank { null } ?: chat.participantHandles[pid].orEmpty()
                when {
                    handleQuery.isNotEmpty() && handle.lowercase().contains(handleQuery) ->
                        if (name.isNotBlank()) "$name (@$handle)" else "@$handle"
                    !isHandleLookup && name.lowercase().contains(normalizedQuery) ->
                        if (handle.isNotBlank()) "$name (@$handle)" else name
                    else -> null
                }
            }
    }

    private fun buildAttachmentLabel(msg: ChatMessage): String? = when {
        msg.imageBase64.isNotBlank() -> "Photo"
        msg.audioBase64.isNotBlank() || msg.audioUrl.isNotBlank() ->
            "Voice (${msg.audioDurationSec.coerceAtLeast(1L)}s)"
        msg.fileBase64.isNotBlank() -> when (msg.messageType) {
            "video" -> msg.fileName.ifBlank { "Video" }
            "apk" -> msg.fileName.ifBlank { "App package" }
            else -> msg.fileName.ifBlank { "Attachment" }
        }
        else -> null
    }

    fun buildMatchSnippet(fullText: String, normalizedQuery: String): String {
        val clean = fullText.replace('\n', ' ').trim()
        if (clean.isEmpty()) return ""
        if (normalizedQuery.isEmpty()) {
            return if (clean.length <= 72) clean else "${clean.take(70).trim()}…"
        }
        val idx = clean.lowercase().indexOf(normalizedQuery)
        if (idx < 0 || clean.length <= 72) return clean
        val start = (idx - 22).coerceAtLeast(0)
        val end = (idx + normalizedQuery.length + 38).coerceAtMost(clean.length)
        val prefix = if (start > 0) "…" else ""
        val suffix = if (end < clean.length) "…" else ""
        return "$prefix${clean.substring(start, end).trim()}$suffix"
    }
}
