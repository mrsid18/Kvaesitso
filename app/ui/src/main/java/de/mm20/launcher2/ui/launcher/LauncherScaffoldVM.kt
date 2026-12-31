package de.mm20.launcher2.ui.launcher

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.crashreporter.CrashReporter
import de.mm20.launcher2.searchable.SavableSearchableRepository
import de.mm20.launcher2.preferences.ColorScheme
import de.mm20.launcher2.preferences.GestureAction
import de.mm20.launcher2.preferences.PendingWidget
import de.mm20.launcher2.preferences.ScreenOrientation
import de.mm20.launcher2.preferences.WidgetScreenTarget
import de.mm20.launcher2.preferences.ui.GestureSettings
import de.mm20.launcher2.preferences.ui.UiSettings
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.widgets.CalendarWidget
import de.mm20.launcher2.widgets.NotesWidget
import de.mm20.launcher2.widgets.NotesWidgetConfig
import de.mm20.launcher2.widgets.PeopleWidget
import de.mm20.launcher2.widgets.WidgetRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.UUID

class LauncherScaffoldVM : ViewModel(), KoinComponent {

    private val uiSettings: UiSettings by inject()
    private val gestureSettings: GestureSettings by inject()
    private val searchableRepository: SavableSearchableRepository by inject()
    private val widgetRepository: WidgetRepository by inject()

    private var isSystemInDarkMode = MutableStateFlow(false)

    private val dimBackgroundState = combine(
        uiSettings.dimWallpaper,
        uiSettings.colorScheme,
        isSystemInDarkMode
    ) { dim, theme, systemDarkMode ->
        dim && (theme == ColorScheme.Dark || theme == ColorScheme.System && systemDarkMode)
    }
    val dimBackground = dimBackgroundState.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), false)

    val statusBarColor = uiSettings.statusBarColor
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)
    val navBarColor = uiSettings.navigationBarColor
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    val chargingAnimation = uiSettings.chargingAnimation
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    val hideNavBar = uiSettings.hideNavigationBar
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), false)
    val hideStatusBar = uiSettings.hideStatusBar
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), false)

    /** Adds the widgets that took the place of pages the user had, see Migration12 */
    fun addPendingWidgets() {
        viewModelScope.launch {
            val pending = uiSettings.pendingWidgets.first()
            if (pending.isEmpty()) return@launch
            val widgets = pending.sorted().map {
                val id = UUID.randomUUID()
                when (it) {
                    PendingWidget.Calendar -> CalendarWidget(id)
                    PendingWidget.DailyNote -> NotesWidget(id, NotesWidgetConfig(dailyNote = true))
                    PendingWidget.People -> PeopleWidget(id)
                }
            }
            try {
                widgetRepository.addMissing(widgets, WidgetScreenTarget.Default.id)
                uiSettings.removePendingWidgets(pending)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Still pending, so it is tried again the next time
                CrashReporter.logException(e)
            }
        }
    }

    fun setSystemInDarkMode(darkMode: Boolean) {
        isSystemInDarkMode.value = darkMode
    }

    val fixedRotation = uiSettings.orientation
        .map { it != ScreenOrientation.Auto }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), false)

    /** The layout in use, null until it is [ready][LayoutPages.ready] to be shown */
    val layout = uiSettings.homeScreenLayout
        .flatMapLatest { layout -> layout.pages.ready.map { layout } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    val autoFocusSearch = uiSettings.openKeyboardOnSearch

    val wallpaperBlur = uiSettings.blurWallpaper
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), true)
    val wallpaperBlurRadius = uiSettings.wallpaperBlurRadius
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), 32)


    val gestureState: StateFlow<GestureState?> = gestureSettings.map { settings ->
            val swipeLeftAction = settings.swipeLeft
            val swipeRightAction = settings.swipeRight
            val swipeDownAction = settings.swipeDown
            val swipeUpAction = settings.swipeUp
            val longPressAction = settings.longPress
            val doubleTapAction = settings.doubleTap
            val homeButtonAction = settings.homeButton

            val swipeLeftAppKey = (swipeLeftAction as? GestureAction.Launch)?.key
            val swipeRightAppKey = (swipeRightAction as? GestureAction.Launch)?.key
            val swipeDownAppKey = (swipeDownAction as? GestureAction.Launch)?.key
            val swipeUpAppKey = (swipeUpAction as? GestureAction.Launch)?.key
            val longPressAppKey = (longPressAction as? GestureAction.Launch)?.key
            val doubleTapAppKey = (doubleTapAction as? GestureAction.Launch)?.key
            val homeButtonAppKey = (homeButtonAction as? GestureAction.Launch)?.key
            val apps = listOfNotNull(
                swipeLeftAppKey,
                swipeRightAppKey,
                swipeDownAppKey,
                swipeUpAppKey,
                longPressAppKey,
                doubleTapAppKey,
                homeButtonAppKey,
            ).let { keys -> if (keys.isEmpty()) emptyList() else searchableRepository.getByKeys(keys).first() }

            GestureState(
                swipeLeftAction = swipeLeftAction,
                swipeRightAction = swipeRightAction,
                swipeDownAction = swipeDownAction,
                swipeUpAction = swipeUpAction,
                longPressAction = longPressAction,
                doubleTapAction = doubleTapAction,
                homeButtonAction = homeButtonAction,
                swipeLeftApp = apps.find { it.key == swipeLeftAppKey },
                swipeRightApp = apps.find { it.key == swipeRightAppKey },
                swipeDownApp = apps.find { it.key == swipeDownAppKey },
                swipeUpApp = apps.find { it.key == swipeUpAppKey },
                longPressApp = apps.find { it.key == longPressAppKey },
                doubleTapApp = apps.find { it.key == doubleTapAppKey },
                homeButtonApp = apps.find { it.key == homeButtonAppKey },
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
}

data class GestureState(
    val swipeLeftAction: GestureAction = GestureAction.NoAction,
    val swipeRightAction: GestureAction = GestureAction.NoAction,
    val swipeDownAction: GestureAction = GestureAction.NoAction,
    val swipeUpAction: GestureAction = GestureAction.NoAction,
    val longPressAction: GestureAction = GestureAction.NoAction,
    val doubleTapAction: GestureAction = GestureAction.NoAction,
    val homeButtonAction: GestureAction = GestureAction.NoAction,
    val swipeLeftApp: SavableSearchable? = null,
    val swipeRightApp: SavableSearchable? = null,
    val swipeDownApp: SavableSearchable? = null,
    val swipeUpApp: SavableSearchable? = null,
    val longPressApp: SavableSearchable? = null,
    val doubleTapApp: SavableSearchable? = null,
    val homeButtonApp: SavableSearchable? = null,
)

