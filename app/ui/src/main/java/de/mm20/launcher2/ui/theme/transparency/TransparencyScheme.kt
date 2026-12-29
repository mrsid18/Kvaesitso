package de.mm20.launcher2.ui.theme.transparency

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf

data class TransparencyScheme(
    val background: Float = 0.85f,
    val surface: Float = 1f,
    val elevatedSurface: Float = 1f,
)

val LocalTransparencyScheme = compositionLocalOf { TransparencyScheme() }

val MaterialTheme.transparency
    @Composable
    get() = LocalTransparencyScheme.current