package de.mm20.launcher2.preferences

/** The last schema version that Kvaesitso and this app have in common */
private const val KVAESITSO_SCHEMA_VERSION = 6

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

private fun GestureAction.forKvaesitso() = when (this) {
    // Kvaesitso lists all apps in its search
    GestureAction.AllApps -> GestureAction.Search
    GestureAction.People, GestureAction.Plans -> GestureAction.NoAction
    else -> this
}
