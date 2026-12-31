package de.mm20.launcher2.preferences

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject

/** The last schema version that Kvaesitso and this app have in common */
private const val KVAESITSO_SCHEMA_VERSION = 6

/** The file Kvaesitso restores. It only knows whether apps are shown in a list. */
internal fun LauncherSettingsData.toKvaesitsoJson() = JsonObject(
    settingsJson.encodeToJsonElement(forKvaesitso()).jsonObject +
        ("gridList" to JsonPrimitive(appListStyle != AppListStyle.Grid))
)

/** These settings without what Kvaesitso can't read. It rejects the whole file for a single unknown gesture. */
internal fun LauncherSettingsData.forKvaesitso() = copy(
    schemaVersion = KVAESITSO_SCHEMA_VERSION,
    gesturesSwipeDown = gesturesSwipeDown.forKvaesitso(),
    gesturesSwipeLeft = gesturesSwipeLeft.forKvaesitso(),
    gesturesSwipeRight = gesturesSwipeRight.forKvaesitso(),
    gesturesSwipeUp = gesturesSwipeUp.forKvaesitso(),
    gesturesDoubleTap = gesturesDoubleTap.forKvaesitso(),
    gesturesLongPress = gesturesLongPress.forKvaesitso(),
    gesturesHomeButton = gesturesHomeButton.forKvaesitso(),
)

@Suppress("DEPRECATION")
private fun GestureAction.forKvaesitso() = when (this) {
    // Kvaesitso lists all apps in its search
    GestureAction.AllApps -> GestureAction.Search
    GestureAction.People, GestureAction.Plans -> GestureAction.NoAction
    else -> this
}
