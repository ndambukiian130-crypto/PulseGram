package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "pulsegram_prefs")

class ThemePreferences(private val context: Context) {
    private val darkThemeKey = booleanPreferencesKey("dark_theme_enabled")
    private val biometricLockKey = booleanPreferencesKey("biometric_lock_enabled")
    private val ghostModeKey = booleanPreferencesKey("ghost_mode_enabled")
    private val interactionSoundsKey = booleanPreferencesKey("interaction_sounds_enabled")
    private val hapticFeedbackKey = booleanPreferencesKey("haptic_feedback_enabled")
    private val turnUrlKey = stringPreferencesKey("webrtc_turn_url")
    private val turnUsernameKey = stringPreferencesKey("webrtc_turn_username")
    private val turnCredentialKey = stringPreferencesKey("webrtc_turn_credential")

    val darkThemeFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[darkThemeKey] ?: true
    }

    val biometricLockFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[biometricLockKey] ?: false
    }

    val ghostModeFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[ghostModeKey] ?: false
    }

    val interactionSoundsFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[interactionSoundsKey] ?: true
    }

    val hapticFeedbackFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[hapticFeedbackKey] ?: true
    }

    val callRelayConfigFlow: Flow<CallRelayConfig> = context.dataStore.data.map { prefs ->
        CallRelayConfig(
            turnUrl = prefs[turnUrlKey] ?: "",
            turnUsername = prefs[turnUsernameKey] ?: "",
            turnCredential = prefs[turnCredentialKey] ?: ""
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[darkThemeKey] = enabled
        }
    }

    suspend fun setBiometricLock(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[biometricLockKey] = enabled
        }
    }

    suspend fun setGhostMode(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[ghostModeKey] = enabled
        }
    }

    suspend fun setInteractionSounds(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[interactionSoundsKey] = enabled
        }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[hapticFeedbackKey] = enabled
        }
    }

    suspend fun setCallRelayConfig(config: CallRelayConfig) {
        context.dataStore.edit { prefs ->
            prefs[turnUrlKey] = config.turnUrl.trim()
            prefs[turnUsernameKey] = config.turnUsername.trim()
            prefs[turnCredentialKey] = config.turnCredential.trim()
        }
    }
}
