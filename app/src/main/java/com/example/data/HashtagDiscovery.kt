package com.example.data

data class TrendingTopic(
    val tag: String,
    val postCount: Int,
    val storyCount: Int,
    val score: Int,
    val isHot: Boolean
) {
    val totalCount: Int
        get() = postCount + storyCount
}

object HashtagDiscovery {
    private val HASHTAG_REGEX = Regex("(?<![A-Za-z0-9_])#([A-Za-z][A-Za-z0-9_]{0,27})")

    val STARTER_TAGS: List<String> = listOf(
        "photography",
        "travel",
        "vibes",
        "foodie",
        "daily",
        "sunset",
        "music",
        "fitness"
    )

    fun normalizeTag(raw: String): String =
        raw.trim().removePrefix("#").lowercase()

    fun extractHashtags(vararg texts: String): List<String> {
        val seen = linkedSetOf<String>()
        for (text in texts) {
            if (text.isBlank()) continue
            HASHTAG_REGEX.findAll(text).forEach { match ->
                val tag = match.groupValues[1].lowercase()
                if (tag.isNotBlank()) {
                    seen.add(tag)
                }
            }
        }
        return seen.toList()
    }

    fun hashtagsForPost(post: FeedPost): List<String> =
        extractHashtags(post.caption)

    fun hashtagsForStory(story: StatusStory): List<String> =
        extractHashtags(story.textContent, story.caption, story.pollQuestion)

    fun matchesPostFilter(
        post: FeedPost,
        selectedTag: String?,
        searchQuery: String
    ): Boolean {
        val postTags = hashtagsForPost(post)
        val normSelected = selectedTag?.let(::normalizeTag)?.takeIf { it.isNotEmpty() }
        if (normSelected != null && normSelected !in postTags) {
            return false
        }
        val cleanQuery = searchQuery.trim().lowercase()
        if (cleanQuery.isEmpty()) return true
        val tagQuery = cleanQuery.removePrefix("#")
        return postTags.any { it.contains(tagQuery) } ||
            post.caption.lowercase().contains(cleanQuery) ||
            post.location.lowercase().contains(cleanQuery) ||
            post.authorHandle.lowercase().contains(cleanQuery.removePrefix("@")) ||
            post.authorName.lowercase().contains(cleanQuery)
    }

    fun matchesStoryFilter(
        story: StatusStory,
        selectedTag: String?,
        searchQuery: String
    ): Boolean {
        val storyTags = hashtagsForStory(story)
        val normSelected = selectedTag?.let(::normalizeTag)?.takeIf { it.isNotEmpty() }
        if (normSelected != null && normSelected !in storyTags) {
            return false
        }
        val cleanQuery = searchQuery.trim().lowercase()
        if (cleanQuery.isEmpty()) return true
        val tagQuery = cleanQuery.removePrefix("#")
        return storyTags.any { it.contains(tagQuery) } ||
            story.textContent.lowercase().contains(cleanQuery) ||
            story.caption.lowercase().contains(cleanQuery) ||
            story.pollQuestion.lowercase().contains(cleanQuery) ||
            story.authorHandle.lowercase().contains(cleanQuery.removePrefix("@")) ||
            story.authorName.lowercase().contains(cleanQuery)
    }

    fun computeTrendingTopics(
        posts: List<FeedPost> = emptyList(),
        statuses: List<StatusStory> = emptyList(),
        limit: Int = 14
    ): List<TrendingTopic> {
        data class MutableAcc(
            var postCount: Int = 0,
            var storyCount: Int = 0,
            var score: Int = 0
        )

        val map = linkedMapOf<String, MutableAcc>()

        posts.forEach { post ->
            val tags = hashtagsForPost(post)
            if (tags.isEmpty()) return@forEach
            val engagement = 1 +
                post.likesCount.coerceAtLeast(0L).toInt().coerceAtMost(50) +
                (post.commentsCount.coerceAtLeast(0L).toInt().coerceAtMost(25) * 2)
            tags.forEach { tag ->
                val acc = map.getOrPut(tag) { MutableAcc() }
                acc.postCount += 1
                acc.score += engagement
            }
        }

        statuses.forEach { story ->
            val tags = hashtagsForStory(story)
            if (tags.isEmpty()) return@forEach
            val engagement = 1 +
                story.reactions.size.coerceAtMost(30) * 2 +
                story.viewerIds.size.coerceAtMost(30) +
                story.pollVotes.size.coerceAtMost(20)
            tags.forEach { tag ->
                val acc = map.getOrPut(tag) { MutableAcc() }
                acc.storyCount += 1
                acc.score += engagement
            }
        }

        val sorted = map.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, MutableAcc>> { it.value.score }
                    .thenByDescending { it.value.postCount + it.value.storyCount }
                    .thenBy { it.key }
            )
            .take(limit)

        return sorted.mapIndexed { index, (tag, acc) ->
            val total = acc.postCount + acc.storyCount
            TrendingTopic(
                tag = tag,
                postCount = acc.postCount,
                storyCount = acc.storyCount,
                score = acc.score,
                isHot = (index < 2 && (total >= 2 || acc.score >= 3)) || total >= 3
            )
        }
    }

    fun appendHashtagToText(currentText: String, rawTag: String): String {
        val clean = normalizeTag(rawTag)
        if (clean.isEmpty()) return currentText
        val existing = extractHashtags(currentText)
        if (clean in existing) return currentText
        val trimmedEnd = currentText.trimEnd()
        return if (trimmedEnd.isEmpty()) {
            "#$clean "
        } else {
            "$trimmedEnd #$clean "
        }
    }

    fun suggestedComposerTags(
        posts: List<FeedPost> = emptyList(),
        statuses: List<StatusStory> = emptyList(),
        limit: Int = 8
    ): List<String> {
        val liveTags = computeTrendingTopics(posts, statuses, limit = limit).map { it.tag }
        return (liveTags + STARTER_TAGS).distinct().take(limit)
    }
}
