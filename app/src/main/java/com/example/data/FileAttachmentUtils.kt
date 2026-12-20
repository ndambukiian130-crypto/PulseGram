package com.example.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

data class PreparedFileAttachment(
    val fileBase64: String,
    val fileName: String,
    val mimeType: String,
    val fileSize: Long,
    val messageType: String // "video", "document", "apk", "file"
)

sealed class AttachmentReadResult {
    data class Ready(val attachment: PreparedFileAttachment) : AttachmentReadResult()
    data class TooLarge(val fileName: String, val sizeBytes: Long, val maxBytes: Int) : AttachmentReadResult()
    data class Error(val message: String) : AttachmentReadResult()
}

object FileAttachmentUtils {

    fun classifyMessageType(fileName: String, mimeType: String): String {
        val lowerName = fileName.lowercase(Locale.ROOT)
        val lowerMime = mimeType.lowercase(Locale.ROOT)
        return when {
            lowerName.endsWith(".apk") ||
                lowerMime == "application/vnd.android.package-archive" -> "apk"
            lowerMime.startsWith("video/") ||
                lowerName.endsWith(".mp4") ||
                lowerName.endsWith(".mov") ||
                lowerName.endsWith(".webm") ||
                lowerName.endsWith(".mkv") -> "video"
            lowerMime == "application/pdf" ||
                lowerMime.startsWith("text/") ||
                lowerMime.contains("word") ||
                lowerMime.contains("spreadsheet") ||
                lowerMime.contains("presentation") ||
                lowerName.endsWith(".pdf") ||
                lowerName.endsWith(".doc") ||
                lowerName.endsWith(".docx") ||
                lowerName.endsWith(".txt") ||
                lowerName.endsWith(".csv") ||
                lowerName.endsWith(".xls") ||
                lowerName.endsWith(".xlsx") ||
                lowerName.endsWith(".ppt") ||
                lowerName.endsWith(".pptx") -> "document"
            else -> "file"
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }

    suspend fun readAndValidateAttachment(
        context: Context,
        uri: Uri,
        maxRawBytes: Int = MediaBudget.MAX_FILE_RAW_BYTES
    ): AttachmentReadResult = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            var displayName = "attachment"
            var reportedSize = -1L

            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            displayName = cursor.getString(nameIdx)?.trim().orEmpty().ifBlank { "attachment" }
                        }
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            reportedSize = cursor.getLong(sizeIdx)
                        }
                    }
                }

            val safeName = displayName.take(160)
            val resolvedMime = resolver.getType(uri)?.takeIf { it.isNotBlank() }
                ?: run {
                    val ext = safeName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    if (ext == "apk") "application/vnd.android.package-archive"
                    else MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
                }

            if (reportedSize > maxRawBytes) {
                return@withContext AttachmentReadResult.TooLarge(safeName, reportedSize, maxRawBytes)
            }

            val buffer = ByteArrayOutputStream()
            var total = 0L
            val chunk = ByteArray(8192)
            resolver.openInputStream(uri)?.use { input ->
                while (true) {
                    val read = input.read(chunk)
                    if (read == -1) break
                    total += read
                    if (total > maxRawBytes) {
                        return@withContext AttachmentReadResult.TooLarge(safeName, total, maxRawBytes)
                    }
                    buffer.write(chunk, 0, read)
                }
            } ?: return@withContext AttachmentReadResult.Error("Unable to read selected file.")

            val bytes = buffer.toByteArray()
            if (bytes.isEmpty()) {
                return@withContext AttachmentReadResult.Error("Selected file is empty.")
            }

            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            if (encoded.length > MediaBudget.MAX_FILE_BASE64_CHARS) {
                return@withContext AttachmentReadResult.TooLarge(safeName, bytes.size.toLong(), maxRawBytes)
            }

            AttachmentReadResult.Ready(
                PreparedFileAttachment(
                    fileBase64 = encoded,
                    fileName = safeName,
                    mimeType = resolvedMime.take(100),
                    fileSize = bytes.size.toLong(),
                    messageType = classifyMessageType(safeName, resolvedMime)
                )
            )
        } catch (e: Exception) {
            AttachmentReadResult.Error(e.localizedMessage ?: "Failed to read attachment.")
        }
    }

    fun openOrShareFileMessage(context: Context, message: ChatMessage): Result<Unit> {
        return try {
            val encoded = message.fileBase64.trim()
            if (encoded.isEmpty()) {
                return Result.failure(IllegalStateException("Attachment data is unavailable."))
            }
            val bytes = Base64.decode(encoded, Base64.DEFAULT)
            val safeName = message.fileName
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "pulsegram_attachment" }
                .take(120)

            val sharedDir = File(context.cacheDir, "shared_files").apply { mkdirs() }
            val targetFile = File(sharedDir, "${message.id.take(12)}_$safeName")
            targetFile.writeBytes(bytes)

            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, targetFile)
            val mimeType = message.fileMimeType.ifBlank { "application/octet-stream" }

            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(viewIntent)
            } catch (_: ActivityNotFoundException) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, contentUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(shareIntent, "Open or share ${message.fileName.ifBlank { "file" }}")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun shareExternalUri(context: Context, uri: Uri, label: String) {
        try {
            val mime = context.contentResolver.getType(uri) ?: "*/*"
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share $label externally"))
        } catch (_: Exception) {
        }
    }
}
