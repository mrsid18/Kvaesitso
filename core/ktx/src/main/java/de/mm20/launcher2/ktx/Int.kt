package de.mm20.launcher2.ktx

import androidx.core.graphics.ColorUtils
import androidx.core.graphics.blue
import androidx.core.graphics.green
import androidx.core.graphics.red

val Int.sat : Float
    get() {
        FloatArray(3).also {
            ColorUtils.RGBToHSL(red, green, blue, it)
            return it[1]
        }
    }
