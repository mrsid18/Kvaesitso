package de.mm20.launcher2.preferences

import de.mm20.launcher2.preferences.ui.GestureSettingsData
import kotlinx.serialization.Serializable

/** The layouts to pick from. Each one brings its own home screen, pages and gestures. */
@Serializable
enum class HomeLayout {
    Minimal,
    Metro,
}

internal val HomeLayout.defaultGestures: GestureSettingsData
    get() = when (this) {
        HomeLayout.Minimal -> LauncherSettingsData().gestures
        HomeLayout.Metro -> LauncherSettingsData().gestures.copy(
            swipeLeft = GestureAction.NoAction,
            swipeRight = GestureAction.NoAction,
            swipeUp = GestureAction.AllApps,
        )
    }

/** The gestures of the layout in use */
internal val LauncherSettingsData.gestures: GestureSettingsData
    get() = GestureSettingsData(
        swipeDown = gesturesSwipeDown,
        swipeLeft = gesturesSwipeLeft,
        swipeRight = gesturesSwipeRight,
        swipeUp = gesturesSwipeUp,
        doubleTap = gesturesDoubleTap,
        longPress = gesturesLongPress,
        homeButton = gesturesHomeButton,
    )

/** Switches to [layout]. The gestures of the current one are kept for when the user comes back to it. */
internal fun LauncherSettingsData.withLayout(layout: HomeLayout): LauncherSettingsData {
    if (layout == homeScreenLayout) return this
    val next = homeScreenLayoutGestures[layout] ?: layout.defaultGestures
    return copy(
        homeScreenLayout = layout,
        homeScreenLayoutGestures = homeScreenLayoutGestures + (homeScreenLayout to gestures),
        gesturesSwipeDown = next.swipeDown,
        gesturesSwipeLeft = next.swipeLeft,
        gesturesSwipeRight = next.swipeRight,
        gesturesSwipeUp = next.swipeUp,
        gesturesDoubleTap = next.doubleTap,
        gesturesLongPress = next.longPress,
        gesturesHomeButton = next.homeButton,
    )
}
