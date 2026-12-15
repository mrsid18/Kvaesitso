package de.mm20.launcher2.ui.launcher.metro

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.icons.IconService
import de.mm20.launcher2.icons.LauncherIconRenderSettings
import de.mm20.launcher2.icons.StaticLauncherIcon
import de.mm20.launcher2.icons.TintedIconLayer
import de.mm20.launcher2.icons.TransparentLayer
import de.mm20.launcher2.search.AppShortcut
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

/**
 * The menu of a held app in the finder: its shortcuts and App info. Place it inside the held element.
 * Shortcuts are only asked for while it is [expanded].
 */
@Composable
internal fun MetroAppMenu(
    expanded: Boolean,
    fill: Color,
    loadShortcuts: suspend () -> List<AppShortcut>,
    onDismiss: () -> Unit,
    onOpenShortcut: (AppShortcut) -> Unit,
    onOpenInfo: () -> Unit,
) {
    var shortcuts by remember { mutableStateOf<List<AppShortcut>>(emptyList()) }
    LaunchedEffect(expanded) { if (expanded) shortcuts = loadShortcuts() }
    val ink = metroInk(fill)
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RectangleShape,
        containerColor = fill,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        for (shortcut in shortcuts) MetroMenuItem(shortcut.label, ink) { onDismiss(); onOpenShortcut(shortcut) }
        MetroMenuItem(stringResource(R.string.menu_app_info), ink) { onDismiss(); onOpenInfo() }
    }
}

@Composable
private fun MetroMenuItem(text: String, ink: Color, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text, color = ink, style = MetroLineStyle) },
        onClick = onClick,
    )
}
