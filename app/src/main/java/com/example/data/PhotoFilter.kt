package com.example.data

import android.content.Context
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.abs

/**
 * Curated Instagram-inspired photo filter presets used across both the image feed
 * and story creation flows. Uses pure 4x5 color matrices so previews run at 60fps
 * in Compose and the exact same matrix is baked into the uploaded bitmap via Canvas.
 */
enum class PhotoFilter(
    val label: String,
    val subtitle: String
) {
    ORIGINAL("Original", "Unedited photo"),
    CLARITY("Clarity", "Crisp pop & bright highlights"),
    JUNO("Juno", "Warm lush greens & golden tones"),
    LARK("Lark", "Airy, bright daylight balance"),
    GINGHAM("Gingham", "Soft hazy vintage film"),
    VIBRANT("Vibrant", "Rich & punchy color"),
    WARM("Golden", "Sunset warmth & soft glow"),
    SUNSET("Sunset", "Coral golden-hour cast"),
    BLOOM("Bloom", "Soft rosy pastel highlights"),
    CINEMA("Cinema", "Teal shadows & amber highlights"),
    CHROME("Chrome", "Cool editorial sheen"),
    COOL("Cool", "Crisp slate & calm blues"),
    VINTAGE("Vintage", "Warm analog film fade"),
    FADE("Fade", "Matte lifted shadows"),
    DRAMATIC("Dramatic", "Deep contrast & mood"),
    BLACK_AND_WHITE("B&W", "Classic balanced monochrome"),
    NOIR("Noir", "High-contrast silver film");

    fun baseMatrixValues(): FloatArray = when (this) {
        ORIGINAL -> identityMatrix()
        CLARITY -> concatColorMatrices(
            buildColorMatrix(saturation = 1.24f, contrast = 1.18f, brightness = 6f),
            buildColorMatrix(redOffset = -4f, greenOffset = 2f, blueOffset = 10f)
        )
        JUNO -> concatColorMatrices(
            buildColorMatrix(saturation = 1.32f, contrast = 1.14f, brightness = 4f),
            buildColorMatrix(redOffset = 10f, greenOffset = 10f, blueOffset = -8f)
        )
        LARK -> concatColorMatrices(
            buildColorMatrix(saturation = 0.92f, contrast = 1.06f, brightness = 14f),
            buildColorMatrix(redOffset = -6f, greenOffset = 4f, blueOffset = 10f)
        )
        GINGHAM -> floatArrayOf(
            0.92f, 0.08f, 0.04f, 0f, 18f,
            0.05f, 0.88f, 0.05f, 0f, 14f,
            0.04f, 0.06f, 0.82f, 0f, 22f,
            0f, 0f, 0f, 1f, 0f
        )
        VIBRANT -> buildColorMatrix(
            saturation = 1.48f,
            contrast = 1.08f,
            brightness = 4f
        )
        WARM -> buildColorMatrix(
            saturation = 1.16f,
            contrast = 1.05f,
            redOffset = 18f,
            greenOffset = 6f,
            blueOffset = -16f
        )
        SUNSET -> concatColorMatrices(
            buildColorMatrix(saturation = 1.26f, contrast = 1.1f, brightness = 4f),
            buildColorMatrix(redOffset = 24f, greenOffset = 2f, blueOffset = -18f)
        )
        BLOOM -> concatColorMatrices(
            buildColorMatrix(saturation = 1.06f, contrast = 0.98f, brightness = 10f),
            buildColorMatrix(redOffset = 16f, greenOffset = 2f, blueOffset = 12f)
        )
        CINEMA -> floatArrayOf(
            1.14f, 0.04f, -0.06f, 0f, 4f,
            -0.02f, 1.02f, 0.06f, 0f, 2f,
            -0.10f, 0.08f, 1.16f, 0f, -2f,
            0f, 0f, 0f, 1f, 0f
        )
        CHROME -> concatColorMatrices(
            buildColorMatrix(saturation = 0.82f, contrast = 1.22f, brightness = 2f),
            buildColorMatrix(redOffset = -8f, greenOffset = 2f, blueOffset = 12f)
        )
        COOL -> buildColorMatrix(
            saturation = 1.06f,
            contrast = 1.06f,
            redOffset = -14f,
            greenOffset = 2f,
            blueOffset = 20f
        )
        VINTAGE -> floatArrayOf(
            0.86f, 0.24f, 0.08f, 0f, 14f,
            0.16f, 0.78f, 0.09f, 0f, 8f,
            0.08f, 0.14f, 0.62f, 0f, 12f,
            0f, 0f, 0f, 1f, 0f
        )
        FADE -> buildColorMatrix(
            saturation = 0.80f,
            contrast = 0.84f,
            brightness = 24f
        )
        DRAMATIC -> buildColorMatrix(
            saturation = 0.84f,
            contrast = 1.32f,
            brightness = -18f
        )
        BLACK_AND_WHITE -> buildColorMatrix(
            saturation = 0f,
            contrast = 1.14f,
            brightness = -10f
        )
        NOIR -> buildColorMatrix(
            saturation = 0f,
            contrast = 1.44f,
            brightness = -26f
        )
    }

    /**
     * Returns an interpolated 4x5 matrix between identity ([intensity] = 0f)
     * and the full preset effect ([intensity] = 1f).
     */
    fun matrixValues(intensity: Float = 1f): FloatArray {
        val t = intensity.coerceIn(0f, 1f)
        if (this == ORIGINAL || t <= 0.001f) return identityMatrix()
        val target = baseMatrixValues()
        if (t >= 0.999f) return target
        val id = identityMatrix()
        return FloatArray(20) { idx -> id[idx] + (target[idx] - id[idx]) * t }
    }

    fun toComposeColorFilter(intensity: Float = 1f): ColorFilter? {
        if (this == ORIGINAL || intensity <= 0.001f) return null
        return ColorFilter.colorMatrix(ColorMatrix(matrixValues(intensity)))
    }
}

/**
 * Fine-grained Instagram-style image adjustments stacked on top of a [PhotoFilter] preset.
 * All fields use normalized ranges centered at `0f` (except [fade] and [vignette] in `0f..1f`).
 */
data class PhotoAdjustments(
    val brightness: Float = 0f, // -1f..1f
    val contrast: Float = 0f,   // -1f..1f
    val saturation: Float = 0f, // -1f..1f
    val warmth: Float = 0f,     // -1f..1f (negative = cool, positive = warm)
    val fade: Float = 0f,       // 0f..1f (matte shadow lift)
    val vignette: Float = 0f    // 0f..1f (edge darkening overlay)
) {
    val isNeutral: Boolean
        get() = abs(brightness) < 0.005f &&
            abs(contrast) < 0.005f &&
            abs(saturation) < 0.005f &&
            abs(warmth) < 0.005f &&
            fade < 0.005f &&
            vignette < 0.005f

    val hasColorMatrixChanges: Boolean
        get() = abs(brightness) >= 0.005f ||
            abs(contrast) >= 0.005f ||
            abs(saturation) >= 0.005f ||
            abs(warmth) >= 0.005f ||
            fade >= 0.005f

    fun toMatrixValues(): FloatArray {
        val sat = (1f + saturation * 0.95f).coerceIn(0f, 2f)
        val con = (1f + contrast * 0.45f - fade * 0.24f).coerceIn(0.45f, 1.8f)
        val bright = brightness * 56f + fade * 28f
        val rOff = warmth * 26f
        val gOff = warmth * 6f
        val bOff = -warmth * 26f
        return buildColorMatrix(
            saturation = sat,
            contrast = con,
            brightness = bright,
            redOffset = rOff,
            greenOffset = gOff,
            blueOffset = bOff
        )
    }

    fun valueFor(tool: PhotoAdjustmentTool): Float = when (tool) {
        PhotoAdjustmentTool.BRIGHTNESS -> brightness
        PhotoAdjustmentTool.CONTRAST -> contrast
        PhotoAdjustmentTool.SATURATION -> saturation
        PhotoAdjustmentTool.WARMTH -> warmth
        PhotoAdjustmentTool.FADE -> fade
        PhotoAdjustmentTool.VIGNETTE -> vignette
    }

    fun withValue(tool: PhotoAdjustmentTool, raw: Float): PhotoAdjustments {
        val clamped = raw.coerceIn(tool.min, tool.max)
        return when (tool) {
            PhotoAdjustmentTool.BRIGHTNESS -> copy(brightness = clamped)
            PhotoAdjustmentTool.CONTRAST -> copy(contrast = clamped)
            PhotoAdjustmentTool.SATURATION -> copy(saturation = clamped)
            PhotoAdjustmentTool.WARMTH -> copy(warmth = clamped)
            PhotoAdjustmentTool.FADE -> copy(fade = clamped)
            PhotoAdjustmentTool.VIGNETTE -> copy(vignette = clamped)
        }
    }

    fun clamped(): PhotoAdjustments = PhotoAdjustments(
        brightness = brightness.coerceIn(-1f, 1f),
        contrast = contrast.coerceIn(-1f, 1f),
        saturation = saturation.coerceIn(-1f, 1f),
        warmth = warmth.coerceIn(-1f, 1f),
        fade = fade.coerceIn(0f, 1f),
        vignette = vignette.coerceIn(0f, 1f)
    )

    companion object {
        val NEUTRAL = PhotoAdjustments()
    }
}

enum class PhotoAdjustmentTool(
    val label: String,
    val min: Float,
    val max: Float
) {
    BRIGHTNESS("Brightness", -1f, 1f),
    CONTRAST("Contrast", -1f, 1f),
    SATURATION("Saturation", -1f, 1f),
    WARMTH("Warmth", -1f, 1f),
    FADE("Fade", 0f, 1f),
    VIGNETTE("Vignette", 0f, 1f)
}

/**
 * Combines a base [PhotoFilter] preset at [intensity] with fine-grained [PhotoAdjustments]
 * into a single 4x5 Android/Compose color matrix.
 */
fun buildCombinedColorMatrix(
    filter: PhotoFilter,
    intensity: Float = 1f,
    adjustments: PhotoAdjustments = PhotoAdjustments.NEUTRAL
): FloatArray {
    val presetMatrix = filter.matrixValues(intensity)
    if (!adjustments.hasColorMatrixChanges) return presetMatrix
    val adjMatrix = adjustments.toMatrixValues()
    if (filter == PhotoFilter.ORIGINAL || intensity <= 0.001f) return adjMatrix
    return concatColorMatrices(adjMatrix, presetMatrix)
}

fun buildCombinedComposeColorFilter(
    filter: PhotoFilter,
    intensity: Float = 1f,
    adjustments: PhotoAdjustments = PhotoAdjustments.NEUTRAL
): ColorFilter? {
    val hasPreset = filter != PhotoFilter.ORIGINAL && intensity > 0.001f
    if (!hasPreset && !adjustments.hasColorMatrixChanges) return null
    return ColorFilter.colorMatrix(ColorMatrix(buildCombinedColorMatrix(filter, intensity, adjustments)))
}

fun hasActivePhotoEdits(
    filter: PhotoFilter,
    intensity: Float,
    adjustments: PhotoAdjustments
): Boolean = (filter != PhotoFilter.ORIGINAL && intensity > 0.001f) || !adjustments.isNeutral

fun formatFilterBadgeLabel(
    filter: PhotoFilter,
    intensity: Float,
    adjustments: PhotoAdjustments,
    activeCustomName: String? = null
): String {
    if (!activeCustomName.isNullOrBlank()) return activeCustomName
    val hasPreset = filter != PhotoFilter.ORIGINAL && intensity > 0.001f
    val hasAdj = !adjustments.isNeutral
    return when {
        hasPreset && hasAdj -> "${filter.label} +"
        hasPreset -> filter.label
        hasAdj -> "Custom"
        else -> "Original"
    }
}

/**
 * A user-authored custom filter recipe saved locally and available in both
 * the photo feed composer and story creation screen.
 */
data class SavedCustomFilter(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val baseFilterName: String = PhotoFilter.ORIGINAL.name,
    val intensity: Float = 1f,
    val adjustments: PhotoAdjustments = PhotoAdjustments.NEUTRAL
) {
    val baseFilter: PhotoFilter
        get() = PhotoFilter.entries.firstOrNull { it.name == baseFilterName } ?: PhotoFilter.ORIGINAL
}

/**
 * Lightweight SharedPreferences-backed store for user-created custom photo filters.
 */
object CustomPhotoFilterStore {
    private const val PREFS_NAME = "pulsegram_custom_photo_filters"
    private const val KEY_PRESETS = "saved_presets_json"
    private const val MAX_PRESETS = 24

    fun loadAll(context: Context): List<SavedCustomFilter> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PRESETS, null) ?: return emptyList()
        return decodeJson(raw)
    }

    fun save(context: Context, preset: SavedCustomFilter): List<SavedCustomFilter> {
        val cleanName = preset.name.trim().take(24)
        if (cleanName.isEmpty()) return loadAll(context)
        val current = loadAll(context).toMutableList()
        val normalized = preset.copy(
            name = cleanName,
            intensity = preset.intensity.coerceIn(0f, 1f),
            adjustments = preset.adjustments.clamped()
        )
        val existingIdx = current.indexOfFirst { it.id == normalized.id || it.name.equals(cleanName, ignoreCase = true) }
        if (existingIdx >= 0) {
            current[existingIdx] = normalized.copy(id = current[existingIdx].id)
        } else {
            current.add(0, normalized)
        }
        val capped = current.take(MAX_PRESETS)
        persist(context, capped)
        return capped
    }

    fun delete(context: Context, presetId: String): List<SavedCustomFilter> {
        val updated = loadAll(context).filterNot { it.id == presetId }
        persist(context, updated)
        return updated
    }

    private fun persist(context: Context, presets: List<SavedCustomFilter>) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PRESETS, encodeJson(presets))
            .apply()
    }

    internal fun encodeJson(presets: List<SavedCustomFilter>): String {
        val arr = JSONArray()
        presets.forEach { preset ->
            val obj = JSONObject().apply {
                put("id", preset.id)
                put("name", preset.name)
                put("baseFilterName", preset.baseFilterName)
                put("intensity", preset.intensity.toDouble())
                put("brightness", preset.adjustments.brightness.toDouble())
                put("contrast", preset.adjustments.contrast.toDouble())
                put("saturation", preset.adjustments.saturation.toDouble())
                put("warmth", preset.adjustments.warmth.toDouble())
                put("fade", preset.adjustments.fade.toDouble())
                put("vignette", preset.adjustments.vignette.toDouble())
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    internal fun decodeJson(raw: String): List<SavedCustomFilter> = try {
        val arr = JSONArray(raw)
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                if (name.isEmpty()) continue
                add(
                    SavedCustomFilter(
                        id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                        name = name.take(24),
                        baseFilterName = obj.optString("baseFilterName", PhotoFilter.ORIGINAL.name),
                        intensity = obj.optDouble("intensity", 1.0).toFloat().coerceIn(0f, 1f),
                        adjustments = PhotoAdjustments(
                            brightness = obj.optDouble("brightness", 0.0).toFloat(),
                            contrast = obj.optDouble("contrast", 0.0).toFloat(),
                            saturation = obj.optDouble("saturation", 0.0).toFloat(),
                            warmth = obj.optDouble("warmth", 0.0).toFloat(),
                            fade = obj.optDouble("fade", 0.0).toFloat(),
                            vignette = obj.optDouble("vignette", 0.0).toFloat()
                        ).clamped()
                    )
                )
            }
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun identityMatrix(): FloatArray = floatArrayOf(
    1f, 0f, 0f, 0f, 0f,
    0f, 1f, 0f, 0f, 0f,
    0f, 0f, 1f, 0f, 0f,
    0f, 0f, 0f, 1f, 0f
)

/**
 * Computes `post * pre` for two 4x5 Android color matrices so [pre] is applied first,
 * followed by [post].
 */
internal fun concatColorMatrices(post: FloatArray, pre: FloatArray): FloatArray {
    val out = FloatArray(20)
    for (row in 0..3) {
        val rOff = row * 5
        for (col in 0..3) {
            out[rOff + col] =
                post[rOff] * pre[col] +
                post[rOff + 1] * pre[5 + col] +
                post[rOff + 2] * pre[10 + col] +
                post[rOff + 3] * pre[15 + col]
        }
        out[rOff + 4] =
            post[rOff] * pre[4] +
            post[rOff + 1] * pre[9] +
            post[rOff + 2] * pre[14] +
            post[rOff + 3] * pre[19] +
            post[rOff + 4]
    }
    return out
}

private fun buildColorMatrix(
    saturation: Float = 1f,
    contrast: Float = 1f,
    brightness: Float = 0f,
    redOffset: Float = 0f,
    greenOffset: Float = 0f,
    blueOffset: Float = 0f
): FloatArray {
    val invSat = 1f - saturation
    val rLum = 0.213f * invSat
    val gLum = 0.715f * invSat
    val bLum = 0.072f * invSat
    val cTranslate = (1f - contrast) * 127.5f

    return floatArrayOf(
        (rLum + saturation) * contrast, gLum * contrast, bLum * contrast, 0f, cTranslate + brightness + redOffset,
        rLum * contrast, (gLum + saturation) * contrast, bLum * contrast, 0f, cTranslate + brightness + greenOffset,
        rLum * contrast, gLum * contrast, (bLum + saturation) * contrast, 0f, cTranslate + brightness + blueOffset,
        0f, 0f, 0f, 1f, 0f
    )
}
