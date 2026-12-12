package de.mm20.launcher2.ui.launcher.metro

import de.mm20.launcher2.preferences.MetroTileKind
import de.mm20.launcher2.preferences.MetroTileSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MetroDefaultsTest {
    @Test fun resolvedPrototypeHasThirteenTilesInEightRows() {
        val resolved = DefaultTile.entries.associateWith { it.name }
        val tiles = defaultMetroTiles(resolved, emptyList())
        assertEquals(DefaultTile.entries.map { it.name }, tiles.map { it.key })
        assertEquals(8, packTiles(tiles.map { it.size }).maxOf { it.bottom })
    }

    @Test fun missingAndDuplicateAppsUseDistinctFallbacksWithoutStealingLaterSlots() {
        val tiles = defaultMetroTiles(
            mapOf(DefaultTile.Phone to "phone", DefaultTile.Camera to "phone", DefaultTile.Calendar to "calendar"),
            listOf("calendar", "pinned", "pinned", "phone", "used"),
        )
        assertEquals(listOf("pinned", "phone", "used", "calendar", null), tiles.map { it.key })
        assertEquals(MetroTileSize.Medium, tiles.first().size)
        assertEquals(MetroTileSize.Wide, tiles[3].size)
        assertEquals(MetroTileKind.Weather, tiles.last().kind)
        assertNull(tiles.last().key)
    }
}
