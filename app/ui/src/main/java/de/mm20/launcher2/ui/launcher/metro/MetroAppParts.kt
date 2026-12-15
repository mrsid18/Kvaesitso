package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.icons.IconService
import de.mm20.launcher2.icons.LauncherIconRenderSettings
import de.mm20.launcher2.icons.StaticLauncherIcon
import de.mm20.launcher2.icons.TintedIconLayer
import de.mm20.launcher2.icons.TransparentLayer
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.component.ShapedLauncherIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

/**
 * An app's icon as a flat glyph in [ink], like the line icons of the design: the app's own monochrome
 * layer, without icon packs. An app without one keeps its full icon.
 */
@Composable
internal fun MetroAppIcon(app: Application, size: Dp, ink: Color, modifier: Modifier = Modifier) {
    val iconService: IconService = koinInject()
    val pixels = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(1) }
    val icon by produceState<StaticLauncherIcon?>(null, app, pixels) {
        value = withContext(Dispatchers.IO) { iconService.getOriginalAppIcon(app, pixels) }
    }
    val mono = icon?.foregroundLayer as? TintedIconLayer
    Box(modifier.size(size)) {
        when {
            mono != null -> {
                val mask by produceState<ImageBitmap?>(null, mono, pixels) {
                    value = withContext(Dispatchers.Default) {
                        StaticLauncherIcon(mono.copy(color = 0), TransparentLayer)
                            .render(LauncherIconRenderSettings(pixels, -1, 0, 100, 0)).asImageBitmap()
                    }
                }
                mask?.let { Image(it, contentDescription = null, colorFilter = ColorFilter.tint(ink)) }
            }
            icon != null -> ShapedLauncherIcon(size = size, icon = { icon })
            else -> Icon(painterResource(R.drawable.apps_24px), null, Modifier.size(size).padding(3.dp), tint = ink)
        }
    }
}
