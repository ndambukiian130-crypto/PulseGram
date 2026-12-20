package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class CallExportFormat(
    val label: String,
    val extension: String,
    val mimeType: String
) {
    CSV(
        label = "CSV",
        extension = "csv",
        mimeType = "text/csv"
    ),
    JSON(
        label = "JSON",
        extension = "json",
        mimeType = "application/json"
    )
}

private data class ExportedCallRecord(
    val callId: String,
    val direction: String,
    val outcome: String,
    val callType: String,
    val status: String,
    val peerName: String,
    val peerId: String,
    val callerName: String,
    val callerId: String,
    val calleeName: String,
    val calleeId: String,
    val timestampIso: String,
    val localDateTime: String,
    val timestampMs: Long
)

/**
 * Serializes PulseGram voice & video call history to CSV or JSON backups and writes them
 * either to a user-selected Storage Access Framework URI or a shareable FileProvider cache file.
 */
object CallHistoryExporter {

    private const val EXPORTS_DIR = "exports"

    fun suggestedFileName(format: CallExportFormat, nowMs: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(nowMs))
        return "pulsegram_calls_$stamp.${format.extension}"
    }

    fun serialize(
        calls: List<CallSession>,
        directory: List<PublicProfile>,
        currentUserId: String,
        format: CallExportFormat
    ): String {
        val records = buildRecords(calls, directory, currentUserId)
        return when (format) {
            CallExportFormat.CSV -> toCsv(records)
            CallExportFormat.JSON -> toJson(records)
        }
    }

    suspend fun writeToUri(
        context: Context,
        uri: Uri,
        content: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = content.toByteArray(Charsets.UTF_8)
            val stream = context.contentResolver.openOutputStream(uri, "wt")
                ?: error("Could not open selected destination for writing.")
            stream.use { output ->
                output.write(bytes)
                output.flush()
            }
            bytes.size
        }
    }

    suspend fun createShareIntent(
        context: Context,
        fileName: String,
        format: CallExportFormat,
        content: String
    ): Result<Intent> = withContext(Dispatchers.IO) {
        runCatching {
            val exportDir = File(context.cacheDir, EXPORTS_DIR).apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val file = File(exportDir, safeName)
            file.writeText(content, Charsets.UTF_8)
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = format.mimeType
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, "PulseGram Call History Backup (${format.label})")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            Intent.createChooser(sendIntent, "Share ${format.label} Call History Backup")
        }
    }

    suspend fun createEmailIntent(
        context: Context,
        fileName: String,
        format: CallExportFormat,
        recordCount: Int,
        content: String,
        recipientEmail: String = ""
    ): Result<Intent> = withContext(Dispatchers.IO) {
        runCatching {
            val exportDir = File(context.cacheDir, EXPORTS_DIR).apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val file = File(exportDir, safeName)
            file.writeText(content, Charsets.UTF_8)
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val subject = "PulseGram Call History Backup (${format.label} • $recordCount ${if (recordCount == 1) "call" else "calls"})"
            val body = "Attached is your PulseGram voice and video call history backup ($safeName) exported on ${
                SimpleDateFormat("MMM d, yyyy 'at' HH:mm", Locale.getDefault()).format(Date())
            }."
            val emailIntent = Intent(Intent.ACTION_SEND).apply {
                type = "message/rfc822"
                if (recipientEmail.isNotBlank()) {
                    putExtra(Intent.EXTRA_EMAIL, arrayOf(recipientEmail.trim()))
                }
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
                putExtra(Intent.EXTRA_STREAM, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val canHandleEmail = context.packageManager.queryIntentActivities(emailIntent, 0).isNotEmpty()
            val resolvedIntent = if (canHandleEmail) {
                emailIntent
            } else {
                // Graceful fallback to general share chooser if no dedicated mail client is installed
                Intent(Intent.ACTION_SEND).apply {
                    type = format.mimeType
                    if (recipientEmail.isNotBlank()) {
                        putExtra(Intent.EXTRA_EMAIL, arrayOf(recipientEmail.trim()))
                    }
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, body)
                    putExtra(Intent.EXTRA_STREAM, contentUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            Intent.createChooser(resolvedIntent, "Send ${format.label} Backup via Email")
        }
    }

    suspend fun uploadToExternalHttps(
        endpointUrl: String,
        authHeaderName: String,
        authToken: String,
        format: CallExportFormat,
        fileName: String,
        recordCount: Int,
        content: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = endpointUrl.trim()
            require(CallBackupPreferences.isValidHttpsUrl(cleanUrl)) {
                "External cloud endpoint must be a valid HTTPS URL (https://...)."
            }
            val isoFormatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val envelope = JSONObject().apply {
                put("app", "PulseGram")
                put("backupType", "call_history")
                put("format", format.extension)
                put("fileName", fileName)
                put("recordCount", recordCount)
                put("exportedAtIso", isoFormatter.format(Date()))
                put("payload", content)
            }.toString().toByteArray(Charsets.UTF_8)

            val connection = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 20_000
                doOutput = true
                instanceFollowRedirects = false
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json, text/plain, */*")
                val header = authHeaderName.trim().ifBlank { "Authorization" }
                val token = authToken.trim()
                if (token.isNotEmpty()) {
                    val value = if (header.equals("Authorization", ignoreCase = true) && !token.contains(' ')) {
                        "Bearer $token"
                    } else {
                        token
                    }
                    setRequestProperty(header, value)
                }
            }

            try {
                connection.outputStream.use { out ->
                    out.write(envelope)
                    out.flush()
                }
                val code = connection.responseCode
                if (code !in 200..299) {
                    error("External cloud returned HTTP $code.")
                }
                code
            } finally {
                connection.disconnect()
            }
        }
    }

    suspend fun testExternalEndpoint(
        endpointUrl: String,
        authHeaderName: String,
        authToken: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = endpointUrl.trim()
            require(CallBackupPreferences.isValidHttpsUrl(cleanUrl)) {
                "Please enter a valid HTTPS URL starting with https://."
            }
            val connection = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 10_000
                readTimeout = 10_000
                instanceFollowRedirects = false
                val header = authHeaderName.trim().ifBlank { "Authorization" }
                val token = authToken.trim()
                if (token.isNotEmpty()) {
                    val value = if (header.equals("Authorization", ignoreCase = true) && !token.contains(' ')) {
                        "Bearer $token"
                    } else {
                        token
                    }
                    setRequestProperty(header, value)
                }
            }
            try {
                val code = connection.responseCode
                if (code in 200..299 || code == 405) {
                    // 405 Method Not Allowed confirms a live POST-only webhook endpoint is reachable over TLS
                    code
                } else {
                    error("Endpoint responded with HTTP $code.")
                }
            } finally {
                connection.disconnect()
            }
        }
    }

    private fun buildRecords(
        calls: List<CallSession>,
        directory: List<PublicProfile>,
        currentUserId: String
    ): List<ExportedCallRecord> {
        val directoryById = directory.associateBy { it.userId }
        val isoFormatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val localFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

        return calls.map { call ->
            val isOutgoing = call.callerId == currentUserId
            val peerId = if (isOutgoing) call.calleeId else call.callerId
            val fallbackPeerName = if (isOutgoing) call.calleeName else call.callerName
            val peerName = directoryById[peerId]?.displayName?.ifBlank { fallbackPeerName }
                ?: fallbackPeerName.ifBlank { "Pulse User" }
            val callerName = directoryById[call.callerId]?.displayName?.ifBlank { call.callerName }
                ?: call.callerName.ifBlank { "Pulse User" }
            val calleeName = directoryById[call.calleeId]?.displayName?.ifBlank { call.calleeName }
                ?: call.calleeName.ifBlank { "Pulse User" }

            val normalizedStatus = call.status.lowercase(Locale.US).ifBlank { "ended" }
            val outcome = when {
                !isOutgoing && normalizedStatus in setOf("missed", "declined", "failed") -> normalizedStatus
                isOutgoing && normalizedStatus == "missed" -> "unanswered"
                isOutgoing && normalizedStatus in setOf("declined", "failed") -> normalizedStatus
                normalizedStatus == "ringing" -> "ringing"
                else -> "completed"
            }
            val timestampMs = call.createdAt?.toDate()?.time ?: call.updatedAt?.toDate()?.time ?: 0L
            val iso = if (timestampMs > 0L) isoFormatter.format(Date(timestampMs)) else ""
            val local = if (timestampMs > 0L) localFormatter.format(Date(timestampMs)) else ""

            ExportedCallRecord(
                callId = call.id,
                direction = if (isOutgoing) "outgoing" else "incoming",
                outcome = outcome,
                callType = if (call.callType == "video") "video" else "voice",
                status = normalizedStatus,
                peerName = peerName,
                peerId = peerId,
                callerName = callerName,
                callerId = call.callerId,
                calleeName = calleeName,
                calleeId = call.calleeId,
                timestampIso = iso,
                localDateTime = local,
                timestampMs = timestampMs
            )
        }
    }

    private fun toCsv(records: List<ExportedCallRecord>): String {
        val sb = StringBuilder()
        sb.appendLine(
            "call_id,direction,outcome,call_type,status,peer_name,peer_id,caller_name,caller_id,callee_name,callee_id,timestamp_iso,local_date_time,timestamp_ms"
        )
        records.forEach { r ->
            sb.append(csvCell(r.callId)).append(',')
                .append(csvCell(r.direction)).append(',')
                .append(csvCell(r.outcome)).append(',')
                .append(csvCell(r.callType)).append(',')
                .append(csvCell(r.status)).append(',')
                .append(csvCell(r.peerName, sanitizeFormula = true)).append(',')
                .append(csvCell(r.peerId, sanitizeFormula = true)).append(',')
                .append(csvCell(r.callerName, sanitizeFormula = true)).append(',')
                .append(csvCell(r.callerId, sanitizeFormula = true)).append(',')
                .append(csvCell(r.calleeName, sanitizeFormula = true)).append(',')
                .append(csvCell(r.calleeId, sanitizeFormula = true)).append(',')
                .append(csvCell(r.timestampIso)).append(',')
                .append(csvCell(r.localDateTime)).append(',')
                .append(r.timestampMs)
                .appendLine()
        }
        return sb.toString()
    }

    private fun csvCell(raw: String, sanitizeFormula: Boolean = false): String {
        val cleaned = raw.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
        val safe = if (sanitizeFormula && cleaned.isNotEmpty() && cleaned[0] in charArrayOf('=', '+', '-', '@', '\t')) {
            "'$cleaned"
        } else {
            cleaned
        }
        return if (safe.contains(',') || safe.contains('"') || safe.contains('\n')) {
            "\"${safe.replace("\"", "\"\"")}\""
        } else {
            safe
        }
    }

    private fun toJson(records: List<ExportedCallRecord>): String {
        val isoFormatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val callsArray = JSONArray()
        records.forEach { r ->
            callsArray.put(
                JSONObject().apply {
                    put("callId", r.callId)
                    put("direction", r.direction)
                    put("outcome", r.outcome)
                    put("callType", r.callType)
                    put("status", r.status)
                    put("peerName", r.peerName)
                    put("peerId", r.peerId)
                    put("callerName", r.callerName)
                    put("callerId", r.callerId)
                    put("calleeName", r.calleeName)
                    put("calleeId", r.calleeId)
                    put("timestampIso", r.timestampIso)
                    put("localDateTime", r.localDateTime)
                    put("timestampMs", r.timestampMs)
                }
            )
        }
        return JSONObject().apply {
            put("app", "PulseGram")
            put("backupType", "call_history")
            put("version", 1)
            put("exportedAtIso", isoFormatter.format(Date()))
            put("totalCalls", records.size)
            put("calls", callsArray)
        }.toString(2)
    }
}
