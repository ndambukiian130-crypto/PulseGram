package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Patterns
import java.util.Locale

enum class CloudBackupProvider(
    val id: String,
    val title: String,
    val subtitle: String
) {
    PRIVATE_CLOUD(
        id = "private_cloud",
        title = "PulseGram Private Cloud",
        subtitle = "Owner-only Firestore snapshots (up to 340 KB)"
    ),
    EXTERNAL_HTTPS(
        id = "external_https",
        title = "External Cloud Endpoint (HTTPS)",
        subtitle = "Cloudflare R2 / S3 presigned worker / custom webhook"
    ),
    SYSTEM_CLOUD(
        id = "system_cloud",
        title = "Device Cloud Drive (SAF)",
        subtitle = "Save straight to Google Drive, OneDrive, or Dropbox"
    );

    companion object {
        fun fromId(id: String?): CloudBackupProvider =
            entries.firstOrNull { it.id == id } ?: PRIVATE_CLOUD
    }
}

data class CallBackupConfig(
    val provider: CloudBackupProvider = CloudBackupProvider.PRIVATE_CLOUD,
    val defaultFormat: CallExportFormat = CallExportFormat.CSV,
    val defaultEmail: String = "",
    val externalEndpointUrl: String = "",
    val authHeaderName: String = "Authorization",
    val authToken: String = "",
    val missedOnly: Boolean = false,
    val includePeerIds: Boolean = true,
    val lastBackupAtMs: Long = 0L,
    val lastBackupSummary: String = ""
) {
    fun hasValidExternalEndpoint(): Boolean = CallBackupPreferences.isValidHttpsUrl(externalEndpointUrl)
}

/**
 * Persists user-configurable call history cloud backup integration settings locally.
 * No credentials or API keys are ever hardcoded.
 */
object CallBackupPreferences {
    private const val PREFS_NAME = "pulsegram_call_backup_settings"
    private const val KEY_PROVIDER = "provider"
    private const val KEY_FORMAT = "default_format"
    private const val KEY_DEFAULT_EMAIL = "default_email"
    private const val KEY_ENDPOINT_URL = "external_endpoint_url"
    private const val KEY_AUTH_HEADER = "auth_header_name"
    private const val KEY_AUTH_TOKEN = "auth_token"
    private const val KEY_MISSED_ONLY = "missed_only"
    private const val KEY_INCLUDE_PEER_IDS = "include_peer_ids"
    private const val KEY_LAST_BACKUP_MS = "last_backup_at_ms"
    private const val KEY_LAST_BACKUP_SUMMARY = "last_backup_summary"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isValidHttpsUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host.orEmpty()
        return host.isNotBlank() && host.contains('.') && Patterns.WEB_URL.matcher(trimmed).matches()
    }

    fun isValidEmail(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.isEmpty() || Patterns.EMAIL_ADDRESS.matcher(trimmed).matches()
    }

    fun load(context: Context, fallbackEmail: String = ""): CallBackupConfig {
        val sp = prefs(context)
        val provider = CloudBackupProvider.fromId(sp.getString(KEY_PROVIDER, null))
        val formatStr = sp.getString(KEY_FORMAT, CallExportFormat.CSV.extension).orEmpty()
        val format = if (formatStr.equals(CallExportFormat.JSON.extension, ignoreCase = true)) {
            CallExportFormat.JSON
        } else {
            CallExportFormat.CSV
        }
        val storedEmail = sp.getString(KEY_DEFAULT_EMAIL, null)
        val effectiveEmail = if (storedEmail == null) fallbackEmail.trim() else storedEmail.trim()

        return CallBackupConfig(
            provider = provider,
            defaultFormat = format,
            defaultEmail = effectiveEmail,
            externalEndpointUrl = sp.getString(KEY_ENDPOINT_URL, "").orEmpty(),
            authHeaderName = sp.getString(KEY_AUTH_HEADER, "Authorization").orEmpty().ifBlank { "Authorization" },
            authToken = sp.getString(KEY_AUTH_TOKEN, "").orEmpty(),
            missedOnly = sp.getBoolean(KEY_MISSED_ONLY, false),
            includePeerIds = sp.getBoolean(KEY_INCLUDE_PEER_IDS, true),
            lastBackupAtMs = sp.getLong(KEY_LAST_BACKUP_MS, 0L),
            lastBackupSummary = sp.getString(KEY_LAST_BACKUP_SUMMARY, "").orEmpty()
        )
    }

    fun save(context: Context, config: CallBackupConfig) {
        prefs(context).edit()
            .putString(KEY_PROVIDER, config.provider.id)
            .putString(KEY_FORMAT, config.defaultFormat.extension.lowercase(Locale.US))
            .putString(KEY_DEFAULT_EMAIL, config.defaultEmail.trim())
            .putString(KEY_ENDPOINT_URL, config.externalEndpointUrl.trim())
            .putString(KEY_AUTH_HEADER, config.authHeaderName.trim().ifBlank { "Authorization" })
            .putString(KEY_AUTH_TOKEN, config.authToken.trim())
            .putBoolean(KEY_MISSED_ONLY, config.missedOnly)
            .putBoolean(KEY_INCLUDE_PEER_IDS, config.includePeerIds)
            .apply()
    }

    fun recordBackupResult(context: Context, summary: String, timestampMs: Long = System.currentTimeMillis()) {
        prefs(context).edit()
            .putLong(KEY_LAST_BACKUP_MS, timestampMs)
            .putString(KEY_LAST_BACKUP_SUMMARY, summary.take(160))
            .apply()
    }

    fun clearExternalCredentials(context: Context) {
        prefs(context).edit()
            .remove(KEY_ENDPOINT_URL)
            .remove(KEY_AUTH_TOKEN)
            .putString(KEY_AUTH_HEADER, "Authorization")
            .apply()
    }
}
