package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.theme.transparency.LocalTransparencyScheme
import de.mm20.launcher2.ui.theme.transparency.TransparencyScheme

private val metroSearchShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(28.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(28.dp),
)
private val LocalMetroSearchFill = compositionLocalOf<State<Color>?> { null }

@Composable
internal fun MetroSearchTheme(
    sky: MetroSky,
    row: Int = 0,
    featured: Boolean = false,
    content: @Composable () -> Unit,
) {
    val ground = metroColor(sky.ground)
    val rgb = sky.tileColor(row)
    val background = metroAnimatedColor(rgb)
    val surface = metroColor(rgb)
    val ink = metroInk(background)
    val accent = metroColor(sky.tileColor(4))
    val accentInk = metroColor(tileInk(sky.tileColor(4)))
    val type = MaterialTheme.typography
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = ground, onBackground = Color.White,
            surface = surface, onSurface = ink, onSurfaceVariant = ink,
            surfaceBright = surface, surfaceDim = surface, surfaceVariant = surface,
            surfaceContainer = surface, surfaceContainerLow = surface, surfaceContainerLowest = surface,
            surfaceContainerHigh = surface, surfaceContainerHighest = surface,
            primary = ink, onPrimary = surface, surfaceTint = Color.Transparent,
            primaryContainer = surface, onPrimaryContainer = ink,
            secondary = ink, onSecondary = surface, secondaryContainer = accent, onSecondaryContainer = accentInk,
            tertiary = ink, onTertiary = surface, tertiaryContainer = accent, onTertiaryContainer = accentInk,
            outline = ink.copy(alpha = 0.65f), outlineVariant = ink.copy(alpha = 0.28f),
            inverseSurface = ink, inverseOnSurface = surface, inversePrimary = ground,
        ),
        shapes = metroSearchShapes,
        typography = type.copy(
            titleLarge = type.titleLarge.copy(fontFamily = MetroFont),
            titleMedium = type.titleMedium.copy(fontFamily = MetroFont, fontSize = if (featured) 26.sp else 18.sp,
                lineHeight = if (featured) 30.sp else 22.sp),
            titleSmall = type.titleSmall.copy(fontFamily = MetroFont),
            bodyLarge = type.bodyLarge.copy(fontFamily = MetroFont),
            bodyMedium = type.bodyMedium.copy(fontFamily = MetroFont),
            bodySmall = type.bodySmall.copy(fontFamily = MetroFont),
            labelLarge = type.labelLarge.copy(fontFamily = MetroFont),
            labelMedium = type.labelMedium.copy(fontFamily = MetroFont),
            labelSmall = type.labelSmall.copy(fontFamily = MetroFont),
            headlineSmall = type.headlineSmall.copy(fontFamily = MetroFont),
        ),
    ) {
        CompositionLocalProvider(
            LocalMetroSearchFill provides background,
            LocalContentColor provides ink,
            LocalTransparencyScheme provides TransparencyScheme(1f, 1f, 1f),
            content = content,
        )
    }
}

@Composable
internal fun MetroSearchTile(
    modifier: Modifier = Modifier,
    outerTop: Boolean = true,
    outerBottom: Boolean = true,
    content: @Composable () -> Unit,
) {
    val top = if (outerTop) 28.dp else 6.dp
    val bottom = if (outerBottom) 28.dp else 6.dp
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(top, top, bottom, bottom))
        .metroSearchFill()) { content() }
}

@Composable
internal fun Modifier.metroSearchFill(): Modifier {
    val fill = LocalMetroSearchFill.current
    val surface = MaterialTheme.colorScheme.surface
    return drawBehind { drawRect(fill?.value ?: surface) }
}
