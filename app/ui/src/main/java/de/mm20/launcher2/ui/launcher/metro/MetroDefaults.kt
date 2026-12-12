package de.mm20.launcher2.ui.launcher.metro

import de.mm20.launcher2.preferences.MetroTileConfig
import de.mm20.launcher2.preferences.MetroTileKind
import de.mm20.launcher2.preferences.MetroTileSize
import de.mm20.launcher2.preferences.MetroTileSize.Medium
import de.mm20.launcher2.preferences.MetroTileSize.Small
import de.mm20.launcher2.preferences.MetroTileSize.Wide

internal enum class DefaultTile(val size: MetroTileSize) {
    Messages(Medium), Phone(Small), Camera(Small), Maps(Small), Browser(Small), Calendar(Wide),
    Weather(Medium), Music(Medium), Tasks(Medium), Clock(Small), Mail(Small), Gallery(Small), Notes(Small),
}

internal fun defaultMetroTiles(
    resolved: Map<DefaultTile, String>,
    fallbackKeys: List<String>,
): List<MetroTileConfig> {
    val reserved = resolved.values.toSet()
    val fallback = fallbackKeys.asSequence().distinct().filterNot { it in reserved }.iterator()
    val used = mutableSetOf<String>()
    return DefaultTile.entries.mapNotNull { slot ->
        val resolvedKey = resolved[slot]
        if (slot == DefaultTile.Weather && resolvedKey == null) {
            MetroTileConfig(id = "weather", kind = MetroTileKind.Weather, size = slot.size)
        } else {
            val key = resolvedKey?.takeIf(used::add) ?: if (fallback.hasNext()) fallback.next() else null
            key?.let { MetroTileConfig(id = it, key = it, kind = MetroTileKind.App, size = slot.size) }
        }
    }
}
