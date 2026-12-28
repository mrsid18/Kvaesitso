package de.mm20.launcher2.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyLauncherSettingsTest {
    @Test
    fun loadsBackupWithRemovedSettingsAndValues() {
        val settings = decodeLauncherSettings(
            """
            {
              "schemaVersion": 2,
              "wallpaperBlur": false,
              "clockWidgetSmartspacer": true,
              "easterEgg": true,
              "iconsShape": "EasterEgg",
              "wikipediaSearchEnabled": true,
              "locationSearchEnabled": true,
              "locationSearchProviders": ["openstreetmaps"],
              "locationSearchShowMap": true,
              "gesturesSwipeLeft": {"type": "feed"},
              "favoritesEditButton": false,
              "favoritesCompactTags": true,
              "searchAllApps": false,
              "searchBarBottom": true,
              "searchBarFixed": true,
              "searchResultsReversed": true,
              "separateWorkProfile": false,
              "hiddenItemsShowButton": true,
              "surfacesOpacity": 0.5,
              "surfacesBorderWidth": 2,
              "widgetScreenCount": 2,
              "stateTagsMultiline": true,
              "searchFilterBar": false,
              "searchFilter": {"articles": true, "places": true, "files": false},
              "searchFilterBarItems": ["contacts", "articles", "files", "places", "apps"],
              "fileSearchProviders": ["local", "nextcloud", "owncloud", "example.file.plugin"]
            }
            """.trimIndent().byteInputStream()
        )

        assertEquals(2, settings.schemaVersion)
        assertFalse(settings.wallpaperBlur)
        assertFalse(settings.searchFilter.files)
        assertEquals(GestureAction.Feed, settings.gesturesSwipeLeft)
        assertEquals(IconShape.PlatformDefault, settings.iconsShape)
        assertEquals(setOf("local", "example.file.plugin"), settings.fileSearchProviders)
    }

    @Test
    fun removedFiltersNoLongerCountAsDisabledCategories() {
        // Older versions also stored the list of categories
        val settings = decodeLauncherSettings(
            """{"searchFilter": {"places": false, "categories": [true, true, true, false, true, true, true, true, true]}}"""
                .byteInputStream()
        )

        assertTrue(settings.searchFilter.allCategoriesEnabled)
        assertEquals(7, settings.searchFilter.enabledCategories)
    }
}
