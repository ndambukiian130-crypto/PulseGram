package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight local store tracking which derived activity highlights
 * (synthesized from live likes, followers, and story reactions) a user
 * has already read or dismissed on this device.
 */
class ActivityHighlightPreferences(
    context: Context,
    private val userId: String
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val readKey = "read_ids_$userId"
    private val dismissedKey = "dismissed_ids_$userId"

    private val _readIds = MutableStateFlow(loadSet(readKey))
    val readIds: StateFlow<Set<String>> = _readIds.asStateFlow()

    private val _dismissedIds = MutableStateFlow(loadSet(dismissedKey))
    val dismissedIds: StateFlow<Set<String>> = _dismissedIds.asStateFlow()

    fun markRead(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val next = (_readIds.value + ids).takeLastSet(MAX_TRACKED_IDS)
        _readIds.value = next
        prefs.edit().putStringSet(readKey, next).apply()
    }

    fun dismiss(id: String) {
        if (id.isBlank()) return
        val next = (_dismissedIds.value + id).takeLastSet(MAX_TRACKED_IDS)
        _dismissedIds.value = next
        prefs.edit().putStringSet(dismissedKey, next).apply()
    }

    private fun loadSet(key: String): Set<String> =
        prefs.getStringSet(key, emptySet())?.toSet().orEmpty()

    private fun Set<String>.takeLastSet(maxSize: Int): Set<String> {
        if (size <= maxSize) return this
        return toList().takeLast(maxSize).toSet()
    }

    companion object {
        private const val PREFS_NAME = "pulsegram_activity_highlights"
        private const val MAX_TRACKED_IDS = 400
    }
}
