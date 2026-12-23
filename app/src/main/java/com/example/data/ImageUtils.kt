package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.roundToInt

object ImageUtils {
    private val bitmapCache = object : LruCache<String, ImageBitmap>(64) {}

    fun sha256Hex(input: String): String {
        val normalized = input.trim().lowercase()
        if (normalized.isEmpty()) return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun normalizeHandle(raw: String): String =
        raw.trim()
            .removePrefix("@")
            .lowercase()
            .replace(Regex("[^a-z0-9_]+"), "_")
            .trim('_')
            .take(28)

    private fun webpFormat(): Bitmap.CompressFormat =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }

    /**
     * Compresses an image [uri] using the exact clarity and Base64 budget defined by [preset].
     * Guarantees the returned Base64 string is strictly <= [preset.maxBase64Chars].
     */
    suspend fun compressUriToBase64(
        context: Context,
        uri: Uri,
        preset: ImagePreset
    ): String? = compressInternal(
        context = context,
        uri = uri,
        maxDimension = preset.maxDimension,
        initialQuality = preset.initialQuality,
        minQuality = preset.minQuality,
        minDimension = preset.minDimension,
        maxBase64Chars = preset.maxBase64Chars
    )

    /**
     * Backwards-compatible overload that enforces Base64-aware adaptive WebP compression.
     */
    suspend fun compressUriToBase64(
        context: Context,
        uri: Uri,
        maxDimension: Int = ImagePreset.CHAT_PHOTO.maxDimension,
        quality: Int = ImagePreset.CHAT_PHOTO.initialQuality,
        maxBytes: Int = when {
            maxDimension <= 420 -> MediaBudget.MAX_AVATAR_RAW_BYTES
            else -> MediaBudget.MAX_CHAT_IMAGE_RAW_BYTES
        }
    ): String? {
        val maxBase64 = MediaBudget.base64LengthFor(maxBytes)
            .coerceAtMost(MediaBudget.MAX_CHAT_IMAGE_BASE64_CHARS)
        return compressInternal(
            context = context,
            uri = uri,
            maxDimension = maxDimension.coerceAtLeast(128),
            initialQuality = quality.coerceIn(45, 92),
            minQuality = 36,
            minDimension = if (maxDimension <= 420) 128 else 320,
            maxBase64Chars = maxBase64
        )
    }

    private suspend fun compressInternal(
        context: Context,
        uri: Uri,
        maxDimension: Int,
        initialQuality: Int,
        minQuality: Int,
        minDimension: Int,
        maxBase64Chars: Int
    ): String? = withContext(Dispatchers.IO) {
        val maxRawBytes = MediaBudget.maxRawBytesForBase64(maxBase64Chars)
        if (maxRawBytes <= 0) return@withContext null

        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val srcWidth = bounds.outWidth
            val srcHeight = bounds.outHeight
            if (srcWidth <= 0 || srcHeight <= 0) return@withContext null

            val exifOrientation = readExifOrientation(context, uri)

            // Subsample cleanly during decode so huge camera images never spike heap memory
            var sampleSize = 1
            while (max(srcWidth / sampleSize, srcHeight / sampleSize) > maxDimension * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext null

            val oriented = applyExifOrientation(decoded, exifOrientation)
            if (oriented !== decoded) decoded.recycle()

            val baseScale = maxDimension.toFloat() / max(oriented.width, oriented.height).toFloat()
            var workingBitmap = if (baseScale < 1f) {
                scaleBitmap(oriented, baseScale).also {
                    if (it !== oriented) oriented.recycle()
                }
            } else {
                oriented
            }

            val encoded = encodeBitmapWithinBudget(
                bitmap = workingBitmap,
                initialQuality = initialQuality,
                minQuality = minQuality,
                minDimension = minDimension,
                maxBase64Chars = maxBase64Chars
            )
            encoded
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Bakes a 4x5 Android color matrix (such as a [PhotoFilter] preset) directly into
     * a Base64-encoded image while strictly enforcing the [preset] byte budget.
     */
    suspend fun applyColorMatrixToBase64(
        sourceBase64: String,
        matrixValues: FloatArray,
        preset: ImagePreset = ImagePreset.POST_PHOTO
    ): String? = applyColorMatrixAndVignetteToBase64(
        sourceBase64 = sourceBase64,
        matrixValues = matrixValues,
        vignetteStrength = 0f,
        preset = preset
    )

    /**
     * Bakes a combined 4x5 color matrix and optional radial dark vignette directly into
     * a Base64-encoded image while strictly enforcing the [preset] byte budget.
     */
    suspend fun applyColorMatrixAndVignetteToBase64(
        sourceBase64: String,
        matrixValues: FloatArray,
        vignetteStrength: Float = 0f,
        preset: ImagePreset = ImagePreset.POST_PHOTO
    ): String? = withContext(Dispatchers.IO) {
        if (sourceBase64.isBlank()) return@withContext null
        try {
            val rawBytes = Base64.decode(sourceBase64, Base64.DEFAULT)
            val src = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return@withContext null
            val config = Bitmap.Config.ARGB_8888
            val filtered = Bitmap.createBitmap(src.width, src.height, config)
            val canvas = Canvas(filtered)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(ColorMatrix(matrixValues))
            }
            canvas.drawBitmap(src, 0f, 0f, paint)
            src.recycle()

            val clampedVignette = vignetteStrength.coerceIn(0f, 1f)
            if (clampedVignette >= 0.005f) {
                val cx = filtered.width * 0.5f
                val cy = filtered.height * 0.5f
                val radius = max(filtered.width, filtered.height) * 0.72f
                val outerAlpha = (clampedVignette * 0.78f * 255f).roundToInt().coerceIn(0, 220)
                val edgeColor = android.graphics.Color.argb(outerAlpha, 0, 0, 0)
                val midAlpha = (outerAlpha * 0.35f).roundToInt()
                val midColor = android.graphics.Color.argb(midAlpha, 0, 0, 0)
                val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = android.graphics.RadialGradient(
                        cx,
                        cy,
                        radius,
                        intArrayOf(android.graphics.Color.TRANSPARENT, midColor, edgeColor),
                        floatArrayOf(0.35f, 0.72f, 1f),
                        android.graphics.Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, filtered.width.toFloat(), filtered.height.toFloat(), vignettePaint)
            }

            encodeBitmapWithinBudget(
                bitmap = filtered,
                initialQuality = preset.initialQuality,
                minQuality = preset.minQuality,
                minDimension = preset.minDimension,
                maxBase64Chars = preset.maxBase64Chars
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun encodeBitmapWithinBudget(
        bitmap: Bitmap,
        initialQuality: Int,
        minQuality: Int,
        minDimension: Int,
        maxBase64Chars: Int
    ): String? {
        val maxRawBytes = MediaBudget.maxRawBytesForBase64(maxBase64Chars)
        if (maxRawBytes <= 0) {
            bitmap.recycle()
            return null
        }
        var workingBitmap = bitmap
        val webp = webpFormat()
        val output = ByteArrayOutputStream()
        var chosenBytes: ByteArray? = null

        var keepScaling = true
        while (keepScaling) {
            val bestAtScale = findHighestQualityUnderLimit(
                bitmap = workingBitmap,
                format = webp,
                lowQ = minQuality,
                highQ = initialQuality,
                maxRawBytes = maxRawBytes,
                output = output
            )
            if (bestAtScale != null) {
                chosenBytes = bestAtScale
                break
            }

            val currentMaxSide = max(workingBitmap.width, workingBitmap.height)
            if (currentMaxSide <= minDimension) {
                keepScaling = false
            } else {
                val nextTarget = (currentMaxSide * 0.85f).roundToInt().coerceAtLeast(minDimension)
                val factor = nextTarget.toFloat() / currentMaxSide.toFloat()
                val resized = scaleBitmap(workingBitmap, factor)
                if (resized !== workingBitmap) workingBitmap.recycle()
                workingBitmap = resized
            }
        }

        if (chosenBytes == null) {
            val emergencyQualities = intArrayOf(34, 26, 18, 12)
            outer@ while (true) {
                for (q in emergencyQualities) {
                    val candidate = encodeSmallerFormat(workingBitmap, webp, q, output)
                    if (candidate.size <= maxRawBytes) {
                        chosenBytes = candidate
                        break@outer
                    }
                }
                val currentMaxSide = max(workingBitmap.width, workingBitmap.height)
                if (currentMaxSide <= 48) {
                    chosenBytes = encodeSmallerFormat(workingBitmap, webp, 10, output)
                    break
                }
                val nextBitmap = scaleBitmap(workingBitmap, 0.80f)
                if (nextBitmap === workingBitmap) {
                    chosenBytes = encodeSmallerFormat(workingBitmap, webp, 10, output)
                    break
                }
                workingBitmap.recycle()
                workingBitmap = nextBitmap
            }
        }

        workingBitmap.recycle()
        val encoded = Base64.encodeToString(chosenBytes, Base64.NO_WRAP)
        return if (encoded.length > maxBase64Chars) null else encoded
    }

    private fun readExifOrientation(context: Context, uri: Uri): Int = try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } ?: ExifInterface.ORIENTATION_NORMAL
    } catch (_: Exception) {
        ExifInterface.ORIENTATION_NORMAL
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (_: Exception) {
            bitmap
        }
    }

    private fun scaleBitmap(source: Bitmap, factor: Float): Bitmap {
        val targetW = (source.width * factor).roundToInt().coerceAtLeast(1)
        val targetH = (source.height * factor).roundToInt().coerceAtLeast(1)
        if (targetW == source.width && targetH == source.height) return source
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    /**
     * Binary-searches `[lowQ, highQ]` for the highest visual quality whose encoded bytes
     * fit strictly within [maxRawBytes]. Returns `null` if even [lowQ] exceeds the budget.
     */
    private fun findHighestQualityUnderLimit(
        bitmap: Bitmap,
        format: Bitmap.CompressFormat,
        lowQ: Int,
        highQ: Int,
        maxRawBytes: Int,
        output: ByteArrayOutputStream
    ): ByteArray? {
        val highBytes = encodeWithFallback(bitmap, format, highQ, output)
        if (highBytes.size <= maxRawBytes) return highBytes

        val lowBytes = encodeSmallerFormat(bitmap, format, lowQ, output)
        if (lowBytes.size > maxRawBytes) return null

        var bestBytes = lowBytes
        var lo = lowQ + 1
        var hi = highQ - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val midBytes = encodeWithFallback(bitmap, format, mid, output)
            if (midBytes.size <= maxRawBytes) {
                bestBytes = midBytes
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return bestBytes
    }

    private fun encodeWithFallback(
        bitmap: Bitmap,
        format: Bitmap.CompressFormat,
        quality: Int,
        output: ByteArrayOutputStream
    ): ByteArray {
        output.reset()
        val ok = bitmap.compress(format, quality, output)
        if (!ok || output.size() == 0) {
            output.reset()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)
        }
        return output.toByteArray()
    }

    private fun encodeSmallerFormat(
        bitmap: Bitmap,
        preferredFormat: Bitmap.CompressFormat,
        quality: Int,
        output: ByteArrayOutputStream
    ): ByteArray {
        val webpBytes = encodeWithFallback(bitmap, preferredFormat, quality, output)
        if (preferredFormat == Bitmap.CompressFormat.JPEG) return webpBytes
        output.reset()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)
        val jpegBytes = output.toByteArray()
        return if (jpegBytes.isNotEmpty() && jpegBytes.size < webpBytes.size) jpegBytes else webpBytes
    }

    private fun cacheKeyFor(base64: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(base64.toByteArray(Charsets.UTF_8))
        return buildString(20) {
            append(base64.length)
            append('_')
            for (i in 0 until 8) {
                append("%02x".format(digest[i]))
            }
        }
    }

    fun decodeBase64Image(base64: String): ImageBitmap? {
        if (base64.isBlank()) return null
        val cacheKey = cacheKeyFor(base64)
        bitmapCache.get(cacheKey)?.let { return it }
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val imageBitmap = bmp.asImageBitmap()
            bitmapCache.put(cacheKey, imageBitmap)
            imageBitmap
        } catch (_: Exception) {
            null
        }
    }
}
