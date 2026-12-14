package de.mm20.launcher2.ui.ktx

import androidx.compose.ui.graphics.ColorMatrix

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
