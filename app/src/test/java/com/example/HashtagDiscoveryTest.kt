package com.example

import com.example.data.FeedPost
import com.example.data.HashtagDiscovery
import com.example.data.StatusStory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HashtagDiscoveryTest {

    @Test
    fun extractHashtags_normalizesDeduplicatesAndIgnoresBareNumbers() {
        val tags = HashtagDiscovery.extractHashtags(
            "Golden hour #Sunset_Vibes #1 in #Photography! #sunset_vibes foo#ignored #Travel2026"
        )
        assertEquals(listOf("sunset_vibes", "photography", "travel2026"), tags)
    }

    @Test
    fun hashtagsForStory_collectsFromTextCaptionAndPollQuestion() {
        val story = StatusStory(
            id = "s1",
            authorId = "u1",
            textContent = "Weekend hike #Outdoors",
            caption = "Summit view #Photography",
            pollQuestion = "Best #Coffee spot nearby?"
        )
        assertEquals(listOf("outdoors", "photography", "coffee"), HashtagDiscovery.hashtagsForStory(story))
    }

    @Test
    fun computeTrendingTopics_ranksByEngagementAndFrequencyWithNoFakeData() {
        assertTrue(HashtagDiscovery.computeTrendingTopics().isEmpty())

        val posts = listOf(
            FeedPost(id = "p1", caption = "Morning mist #nature #daily", likesCount = 2L),
            FeedPost(id = "p2", caption = "City lights #photography", likesCount = 12L, commentsCount = 3L),
            FeedPost(id = "p3", caption = "Street walk #photography", likesCount = 4L)
        )
        val statuses = listOf(
            StatusStory(
                id = "s1",
                textContent = "Gallery night #photography",
                reactions = mapOf("u2" to "🔥", "u3" to "❤️"),
                viewerIds = listOf("u2", "u3", "u4")
            ),
            StatusStory(
                id = "s2",
                textContent = "Espresso run #coffee",
                reactions = mapOf("u2" to "❤️")
            )
        )

        val topics = HashtagDiscovery.computeTrendingTopics(posts = posts, statuses = statuses)
        assertEquals("photography", topics.first().tag)
        assertEquals(2, topics.first().postCount)
        assertEquals(1, topics.first().storyCount)
        assertEquals(3, topics.first().totalCount)
        assertTrue(topics.first().isHot)
        assertEquals(listOf("photography", "coffee", "daily", "nature"), topics.map { it.tag })
    }

    @Test
    fun matchesFilters_checksTagSelectionAndKeywordSearch() {
        val postTravel = FeedPost(
            id = "p_travel",
            authorName = "Maya Lin",
            authorHandle = "maya_l",
            location = "Kyoto",
            caption = "Bamboo grove at sunrise #Travel #Photography"
        )
        val postFood = FeedPost(
            id = "p_food",
            authorName = "Leo Park",
            authorHandle = "leo_p",
            location = "Seoul",
            caption = "Spicy ramen bowl #Foodie"
        )

        assertTrue(HashtagDiscovery.matchesPostFilter(postTravel, selectedTag = "#travel", searchQuery = ""))
        assertFalse(HashtagDiscovery.matchesPostFilter(postFood, selectedTag = "#travel", searchQuery = ""))
        assertTrue(HashtagDiscovery.matchesPostFilter(postTravel, selectedTag = null, searchQuery = "kyoto"))
        assertTrue(HashtagDiscovery.matchesPostFilter(postTravel, selectedTag = "travel", searchQuery = "#photo"))
        assertFalse(HashtagDiscovery.matchesPostFilter(postTravel, selectedTag = "travel", searchQuery = "ramen"))

        val story = StatusStory(
            id = "s1",
            authorName = "Maya Lin",
            authorHandle = "maya_l",
            textContent = "Catching the train #Travel",
            pollQuestion = "Window or aisle #Vibes?"
        )
        assertTrue(HashtagDiscovery.matchesStoryFilter(story, selectedTag = "vibes", searchQuery = ""))
        assertTrue(HashtagDiscovery.matchesStoryFilter(story, selectedTag = "travel", searchQuery = "@maya_l"))
        assertFalse(HashtagDiscovery.matchesStoryFilter(story, selectedTag = "foodie", searchQuery = ""))
    }

    @Test
    fun appendHashtagAndSuggestedTags_preventDuplicatesAndPrioritizeLiveTags() {
        val first = HashtagDiscovery.appendHashtagToText("Sunset walk", "Travel")
        assertEquals("Sunset walk #travel ", first)
        // Adding same tag again is a no-op
        assertEquals(first, HashtagDiscovery.appendHashtagToText(first, "#TRAVEL"))

        val posts = listOf(FeedPost(id = "p1", caption = "Ocean breeze #coastal", likesCount = 5L))
        val suggested = HashtagDiscovery.suggestedComposerTags(posts = posts, limit = 5)
        assertEquals("coastal", suggested.first())
        assertEquals(5, suggested.size)
        assertEquals(suggested.distinct(), suggested)
    }
}
