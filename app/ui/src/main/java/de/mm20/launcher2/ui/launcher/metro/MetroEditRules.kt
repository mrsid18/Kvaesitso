package de.mm20.launcher2.ui.launcher.metro

import de.mm20.launcher2.preferences.MetroTileConfig
import de.mm20.launcher2.preferences.MetroTileKind
import de.mm20.launcher2.preferences.MetroTileSize

internal fun List<MetroTileConfig>.moveTile(id: String, targetId: String): List<MetroTileConfig> {
    val from = indexOfFirst { it.id == id }
    val to = indexOfFirst { it.id == targetId }
    if (from < 0 || to < 0 || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

internal fun MetroTileSize.nextSize() = when (this) {
    MetroTileSize.Small -> MetroTileSize.Medium
    MetroTileSize.Medium -> MetroTileSize.Wide
    MetroTileSize.Wide -> MetroTileSize.Small
}

internal fun List<MetroTileConfig>.resizeTile(id: String, size: MetroTileSize) =
    map { if (it.id == id) it.copy(size = size) else it }

internal data class UnpinnedTile(val tile: MetroTileConfig, val index: Int) {
    fun restore(tiles: List<MetroTileConfig>): List<MetroTileConfig> =
        if (tiles.any { it.sameTile(tile) }) tiles
        else tiles.toMutableList().apply { add(index.coerceIn(0, size), tile) }
}

internal fun List<MetroTileConfig>.unpinTile(id: String) = filterNot { it.id == id }

internal fun List<MetroTileConfig>.reorderTiles(ids: List<String>): List<MetroTileConfig> {
    val current = associateBy { it.id }
    val ordered = ids.mapNotNull(current::get).iterator()
    val moving = ids.toSet()
    return map { if (it.id in moving) ordered.next() else it }
}

internal fun List<MetroTileConfig>.addTiles(candidates: List<MetroTileConfig>): List<MetroTileConfig> = buildList {
    addAll(this@addTiles)
    for (tile in candidates) if (none { it.sameTile(tile) }) add(tile)
}

internal fun MetroTileConfig.sameTile(other: MetroTileConfig): Boolean =
    id == other.id || (kind == other.kind && key == other.key && kind != MetroTileKind.Unknown)

internal fun metroAppTile(key: String) = MetroTileConfig(key, key, MetroTileKind.App)

internal fun List<MetroTileConfig>.pinnedAppKeys(): Set<String> =
    filter { it.kind == MetroTileKind.App }.mapNotNullTo(mutableSetOf()) { it.key }

internal fun isMetroContactItemPath(segments: List<String>): Boolean {
    if (segments.firstOrNull() != "contacts") return false
    return when (segments.size) {
        2 -> segments[1].toLongOrNull() != null
        3 -> segments[1] == "lookup" && segments[2].isNotBlank()
        4 -> segments[1] == "lookup" && segments[2].isNotBlank() && segments[3].toLongOrNull() != null
        else -> false
    }
}

internal data class MetroTileRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun contains(x: Float, y: Float, margin: Float = 0f) =
        x >= left - margin && x < right + margin && y >= top - margin && y < bottom + margin
}

internal class MetroDragOrder(private val original: List<MetroTileConfig>, private val id: String) {
    var order = original
        private set
    private var lastTarget: MetroTileRect? = null

    fun hover(x: Float, y: Float, margin: Float, targets: List<Pair<String, MetroTileRect>>): List<MetroTileConfig> {
        // Keep the accepted target's old bounds until the finger leaves them, not its moving ID.
        if (lastTarget?.contains(x, y, margin) == true) return order
        lastTarget = null
        val (target, rect) = targets.firstOrNull { (key, bounds) -> key != id && bounds.contains(x, y) }
            ?: return order
        order = order.moveTile(id, target)
        lastTarget = rect
        return order
    }

    fun finish(cancelled: Boolean) = if (cancelled) original else order
}
