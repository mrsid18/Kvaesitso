package de.mm20.launcher2.ui.ktx

import androidx.compose.ui.graphics.ColorMatrix

fun ColorMatrix.invert(fraction: Float, withAlpha: Boolean = false): ColorMatrix {
    assert(fraction in 0f..1f)
    val scale = -2f * fraction + 1f
    this *= ColorMatrix().apply {
        setToScale(scale, scale, scale, if (withAlpha) scale else 1f)
        this[0, 4] = 255f
        this[1, 4] = 255f
        this[2, 4] = 255f
    }
    return this
}

fun ColorMatrix.contrast(contrast: Float): ColorMatrix {
    this *= ColorMatrix(
        floatArrayOf(
            contrast, 0f, 0f, 0f, 0f,
            0f, contrast, 0f, 0f, 0f,
            0f, 0f, contrast, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    )
    return this
}
