package com.example.data

import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix

/**
 * Curated photo filter presets applied before publishing to the photo feed.
 * Uses pure 4x5 color matrices so previews run at 60fps in Compose and the exact
 * same matrix is baked into the uploaded bitmap via Android Canvas.
 */
enum class PhotoFilter(
    val label: String,
    val subtitle: String
) {
    ORIGINAL("Original", "No filter"),
    VINTAGE("Vintage", "Warm film fade"),
    BLACK_AND_WHITE("B&W", "Classic mono"),
    VIBRANT("Vibrant", "Rich & punchy"),
    WARM("Golden", "Sunset warmth"),
    COOL("Cool", "Crisp & calm"),
    DRAMATIC("Dramatic", "Deep contrast");

    fun baseMatrixValues(): FloatArray = when (this) {
        ORIGINAL -> identityMatrix()
        VINTAGE -> floatArrayOf(
            0.86f, 0.24f, 0.08f, 0f, 14f,
            0.16f, 0.78f, 0.09f, 0f, 8f,
            0.08f, 0.14f, 0.62f, 0f, 12f,
            0f, 0f, 0f, 1f, 0f
        )
        BLACK_AND_WHITE -> buildColorMatrix(
            saturation = 0f,
            contrast = 1.14f,
            brightness = -10f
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
        COOL -> buildColorMatrix(
            saturation = 1.06f,
            contrast = 1.06f,
            redOffset = -14f,
            greenOffset = 2f,
            blueOffset = 20f
        )
        DRAMATIC -> buildColorMatrix(
            saturation = 0.84f,
            contrast = 1.32f,
            brightness = -18f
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

private fun identityMatrix(): FloatArray = floatArrayOf(
    1f, 0f, 0f, 0f, 0f,
    0f, 1f, 0f, 0f, 0f,
    0f, 0f, 1f, 0f, 0f,
    0f, 0f, 0f, 1f, 0f
)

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
