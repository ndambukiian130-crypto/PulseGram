package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.Locale
import java.util.UUID

@Keep
@IgnoreExtraProperties
data class DeviceSession(
    @DocumentId val id: String = "",
    val deviceId: String = "",
    val deviceName: String = "",
    val manufacturer: String = "",
    val osVersion: String = "",
    val appVersion: String = "",
    val platform: String = "android",
    @ServerTimestamp val lastActiveAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class AddMeSettings(
    val allowByEmail: Boolean = true,
    val allowByQr: Boolean = true,
    val allowByGroup: Boolean = true
) {
    val enabledCount: Int
        get() = listOf(allowByEmail, allowByQr, allowByGroup).count { it }

    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "allowAddByEmail" to allowByEmail,
        "allowAddByQr" to allowByQr,
        "allowAddByGroup" to allowByGroup
    )

    companion object {
        fun fromPrivateUser(user: PrivateUser?): AddMeSettings {
            if (user == null) return AddMeSettings()
            return AddMeSettings(
                allowByEmail = user.allowAddByEmail,
                allowByQr = user.allowAddByQr,
                allowByGroup = user.allowAddByGroup
            )
        }

        fun fromPublicProfile(profile: PublicProfile?): AddMeSettings {
            if (profile == null) return AddMeSettings()
            return AddMeSettings(
                allowByEmail = profile.allowAddByEmail,
                allowByQr = profile.allowAddByQr,
                allowByGroup = profile.allowAddByGroup
            )
        }
    }
}

object ProfileLinkHelper {
    private const val PREFS_NAME = "pulsegram_device_prefs"
    private const val KEY_DEVICE_ID = "device_session_id"
    private const val SCHEME_PREFIX = "pulsegram://u/"
    private const val HTTPS_PREFIX = "https://pulsegram.app/u/"
    private val USERNAME_REGEX = Regex("^[a-z0-9._]{2,40}$")

    fun normalizeHandle(raw: String): String {
        return raw.trim().removePrefix("@").lowercase(Locale.ROOT)
    }

    fun buildShareLink(username: String): String {
        val handle = normalizeHandle(username)
        return "$SCHEME_PREFIX$handle"
    }

    fun buildWebPreviewLink(username: String): String {
        val handle = normalizeHandle(username)
        return "$HTTPS_PREFIX$handle"
    }

    fun buildQrPayload(username: String): String = buildShareLink(username)

    /**
     * Parses shared profile links (`pulsegram://u/<handle>`, `https://pulsegram.app/u/<handle>`,
     * `pulsegram.app/u/<handle>`, or `@<handle>` / `<handle>`) into a normalized username.
     * Returns null when the input cannot be safely parsed as a username.
     */
    fun extractUsernameFromLink(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null

        val candidate = when {
            trimmed.startsWith("pulsegram://u/", ignoreCase = true) -> {
                trimmed.substringAfter("://u/").substringBefore('?').substringBefore('#').substringBefore('/')
            }
            trimmed.startsWith("https://pulsegram.app/u/", ignoreCase = true) -> {
                trimmed.substringAfter("/u/").substringBefore('?').substringBefore('#').substringBefore('/')
            }
            trimmed.startsWith("http://pulsegram.app/u/", ignoreCase = true) -> {
                trimmed.substringAfter("/u/").substringBefore('?').substringBefore('#').substringBefore('/')
            }
            trimmed.startsWith("pulsegram.app/u/", ignoreCase = true) -> {
                trimmed.substringAfter("/u/").substringBefore('?').substringBefore('#').substringBefore('/')
            }
            trimmed.contains("://") -> return null
            trimmed.startsWith("@") -> trimmed.removePrefix("@")
            !trimmed.contains(' ') && !trimmed.contains('/') -> trimmed
            else -> return null
        }

        val normalized = normalizeHandle(candidate)
        return normalized.takeIf { USERNAME_REGEX.matches(it) }
    }

    fun generateQrBitmap(payload: String, sizePx: Int = 512): Bitmap? {
        if (payload.isBlank() || sizePx <= 0) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val pixels = IntArray(sizePx * sizePx)
            for (y in 0 until sizePx) {
                val offset = y * sizePx
                for (x in 0 until sizePx) {
                    pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
            }
        }.getOrNull()
    }

    fun decodeQrFromBitmap(bitmap: Bitmap): String? {
        return runCatching {
            val width = bitmap.width
            val height = bitmap.height
            if (width <= 0 || height <= 0) return null
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            val source = RGBLuminanceSource(width, height, pixels)
            val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
            val reader = MultiFormatReader().apply {
                setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)))
            }
            reader.decode(binaryBitmap).text
        }.getOrNull()
    }

    fun decodeQrFromYPlane(
        yBytes: ByteArray,
        width: Int,
        height: Int,
        rowStride: Int
    ): String? {
        if (width <= 0 || height <= 0 || yBytes.isEmpty()) return null
        return runCatching {
            val source = if (rowStride == width && yBytes.size >= width * height) {
                PlanarYUVLuminanceSource(
                    yBytes, width, height, 0, 0, width, height, false
                )
            } else {
                val tight = ByteArray(width * height)
                for (row in 0 until height) {
                    val srcPos = row * rowStride
                    if (srcPos + width <= yBytes.size) {
                        System.arraycopy(yBytes, srcPos, tight, row * width, width)
                    }
                }
                PlanarYUVLuminanceSource(
                    tight, width, height, 0, 0, width, height, false
                )
            }
            val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
            val reader = MultiFormatReader().apply {
                setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)))
            }
            reader.decode(binaryBitmap).text
        }.getOrNull()
    }

    fun getOrCreateDeviceId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_DEVICE_ID, null)?.trim().orEmpty()
        if (existing.isNotEmpty() && existing.matches(Regex("^[a-zA-Z0-9_\\-]{8,64}$"))) {
            return existing
        }
        val generated = "dev_" + UUID.randomUUID().toString().replace("-", "").take(24)
        prefs.edit().putString(KEY_DEVICE_ID, generated).apply()
        return generated
    }

    fun currentDeviceManufacturer(): String {
        return Build.MANUFACTURER.orEmpty()
            .trim()
            .replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString() }
            .ifBlank { "Android" }
    }

    fun currentDeviceName(): String {
        val manufacturer = currentDeviceManufacturer()
        val model = Build.MODEL.orEmpty().trim()
        return when {
            model.isBlank() -> manufacturer
            model.startsWith(manufacturer, ignoreCase = true) -> model
            else -> "$manufacturer $model"
        }.take(80)
    }

    fun currentOsVersion(): String {
        val release = Build.VERSION.RELEASE.orEmpty().trim()
        return if (release.isNotBlank()) "Android $release" else "Android"
    }
}
