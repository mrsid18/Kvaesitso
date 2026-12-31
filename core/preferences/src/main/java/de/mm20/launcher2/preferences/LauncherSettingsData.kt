package de.mm20.launcher2.preferences

import android.content.Context
import de.mm20.launcher2.preferences.ui.GestureSettingsData
import de.mm20.launcher2.search.SearchFilters
import de.mm20.launcher2.serialization.UUIDSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames
import java.util.UUID

@Serializable
@ConsistentCopyVisibility
data class LauncherSettingsData internal constructor(
    val schemaVersion: Int = 12,

    val uiColorScheme: ColorScheme = ColorScheme.System,
    // The four theme ids are unused here, but kept so that backups still carry them for Kvaesitso.
    @Serializable(with = UUIDSerializer::class)
    val uiColorsId: UUID = UUID(0L, 0L),
    @Serializable(with = UUIDSerializer::class)
    val uiShapesId: UUID = UUID(0L, 0L),
    @Serializable(with = UUIDSerializer::class)
    val uiTransparenciesId: UUID = UUID(0L, 0L),
    @Serializable(with = UUIDSerializer::class)
    val uiTypographyId: UUID = UUID(0L, 0L),

    val uiCompatModeColors: Boolean = false,
    @Deprecated("No longer in use, only used for migration")
    val uiBaseLayout: BaseLayout = BaseLayout.PullDown,
    val uiOrientation: ScreenOrientation = ScreenOrientation.Auto,

    val wallpaperDim: Boolean = false,
    val wallpaperBlur: Boolean = true,
    val wallpaperBlurRadius: Int = 32,

    val mediaAllowList: Set<String> = emptySet(),
    val mediaDenyList: Set<String> = emptySet(),

    val homeScreenLayout: HomeLayout = HomeLayout.Minimal,
    /** Gestures of the layouts that are not in use, see [withLayout] */
    val homeScreenLayoutGestures: Map<HomeLayout, GestureSettingsData> = emptyMap(),

    @Deprecated("No longer in use, only used for migration")
    val homeScreenMinimal: Boolean = true,
    @Deprecated("No longer in use, only used for migration")
    val homeScreenMinimalTheme: MinimalTheme = MinimalTheme.Daylight,
    val homeScreenMinimalBackground: MinimalBackground = MinimalBackground.Plain,
    val homeScreenMinimalColors: MinimalColors = MinimalColors.Light,
    /** Whether the clock of the Minimal layout has the weather under it */
    val homeScreenMinimalWeather: Boolean = true,
    val homeScreenMetroLook: MetroLook = MetroLook.Sky,

    val favoritesEnabled: Boolean = true,
    val favoritesFrequentlyUsed: Boolean = true,
    val favoritesFrequentlyUsedRows: Int = 1,

    val appsShowDetails: Boolean = true,

    val fileSearchProviders: Set<String> = setOf("local"),

    val semanticSearchEnabled: Boolean = false,
    /** Base address of an OpenAI-style API, like "http://my-computer:11434/v1". */
    val semanticSearchUrl: String = "",
    val semanticSearchModel: String = "embeddinggemma-2",

    @Deprecated("Use contactSearchProviders `local` instead")
    val contactSearchEnabled: Boolean = true,
    val contactSearchProviders: Set<String> = setOf("local"),
    val contactSearchCallOnTap: Boolean = false,

    @Deprecated("Use calendarSearchProviders `local` instead")
    val calendarSearchEnabled: Boolean = true,
    val calendarSearchProviders: Set<String> = setOf("local"),
    val calendarSearchExcludedCalendars: Set<String> = setOf(),

    val shortcutSearchEnabled: Boolean = true,
    val shortcutSearchBlocklist: Set<String> = setOf(),

    val calculatorEnabled: Boolean = true,

    val unitConverterEnabled: Boolean = true,
    val unitConverterCurrencies: Boolean = true,


    val websiteSearchEnabled: Boolean = true,

    val badgesNotifications: Boolean = true,
    val badgesSuspendedApps: Boolean = true,
    val badgesShortcuts: Boolean = true,
    val badgesPlugins: Boolean = true,

    val gridColumnCount: Int = 5,
    val gridIconSize: Int = 48,
    val gridLabels: Boolean = true,
    val appListStyle: AppListStyle = AppListStyle.Minimal,
    val gridListIcons: Boolean = true,

    val searchBarKeyboard: Boolean = true,
    val searchLaunchOnEnter: Boolean = true,
    val searchWebWithSift: Boolean = true,

    val rankingWeightFactor: WeightFactor = WeightFactor.Default,

    val iconsShape: IconShape = IconShape.PlatformDefault,
    val iconsAdaptify: Boolean = false,
    val iconsThemed: Boolean = false,
    val iconsForceThemed: Boolean = false,
    val iconsPack: String? = null,
    @Deprecated("Use iconsThemed instead")
    val iconsPackThemed: Boolean = false,


    val systemBarsHideStatus: Boolean = false,
    val systemBarsHideNav: Boolean = false,
    val systemBarsStatusColors: SystemBarColors = SystemBarColors.Auto,
    val systemBarsNavColors: SystemBarColors = SystemBarColors.Auto,

    @Deprecated("Replaces with shape schemes")
    val surfacesRadius: Int = 24,
    @Deprecated("Replaces with shape schemes")
    val surfacesShape: SurfaceShape = SurfaceShape.Rounded,

    val widgetsEditButton: Boolean = true,
    /** Widgets the launcher still has to add to the first widgets page, see Migration12 */
    val pendingWidgets: Set<PendingWidget> = emptySet(),

    val gesturesSwipeDown: GestureAction = GestureAction.Search,
    val gesturesSwipeLeft: GestureAction = GestureAction.Widgets(WidgetScreenTarget.Widgets1),
    val gesturesSwipeRight: GestureAction = GestureAction.NoAction,
    val gesturesSwipeUp: GestureAction = GestureAction.AllApps,
    val gesturesDoubleTap: GestureAction = GestureAction.ScreenLock,
    val gesturesLongPress: GestureAction = GestureAction.NoAction,
    val gesturesHomeButton: GestureAction = GestureAction.NoAction,

    val animationsCharging: Boolean = true,

    val weatherProvider: String = "metno",
    val weatherAutoLocation: Boolean = true,
    val weatherLocation: LatLon? = null,
    val weatherLocationName: String? = null,
    val weatherLastLocation: LatLon? = null,
    val weatherLastUpdate: Long = 0L,
    val weatherProviderSettings: Map<String, ProviderSettings> = emptyMap(),

    val searchFilter: SearchFilters = SearchFilters(),


    @JsonNames("clockWidgetTimeFormat")
    val localeTimeFormat: TimeFormat = TimeFormat.System,
    val localeMeasurementSystem: MeasurementSystem = MeasurementSystem.System,
    /**
     * The ID of the transliterator to use. The empty string means to pick a transliterator
     * automatically. null disables the transliterator.
     */
    val localeTransliterator: String? = "",

    /**
     * The ICU id of the primary calendar. `null` to use the default.
     */
    val localePrimaryCalendar: String? = null,

    /**
     * The ICU id of the secondary calendar. `null` to disable.
     */
    val localeSecondaryCalendar: String? = null,

    /**
     * Preferred currencies. These currencies are listed first in the currency converters.
     * ISO 4217 codes, e.g. "USD" for US Dollar, "EUR" for Euro, etc.
     * If empty, the default order is determined by the system locale.
     */
    val localeCurrencies: List<String> = emptyList(),

    val feedProviderPackage: String? = null


    ) {
    constructor(
        context: Context,
    ) : this(
        gridColumnCount = context.resources.getInteger(R.integer.config_columnCount),
    )
}

/** How apps are shown on the All apps page and in "All results". */
@Serializable
enum class AppListStyle {
    /** Names only */
    Minimal,
    List,
    Grid,
}

/** What the minimal home screen is painted with. */
@Serializable
enum class MinimalBackground {
    Plain,
    Horizon,
    Sun,
    Bands,
    Bloom,
    Dunes,
    Window,
    /** The system wallpaper, under a wash of the [Plain] color */
    Wallpaper,
}

/** Colors of the minimal home screen, for every [MinimalBackground]. They follow the time of day. */
@Serializable
enum class MinimalColors {
    /** Dark at night */
    Light,
    Dark,
    Black,
    /** [Light] by day, [Black] at night */
    Auto,
}

/** What the tiles of the Metro home screen and the ground behind them look like. */
@Serializable
enum class MetroLook {
    /** Tiles colored like the sky at the time of day */
    Sky,
    /** Dark tiles with a hint of [Sky] on black */
    Black,
    /** See-through tiles over the system wallpaper */
    Wallpaper,
}

/** Replaced by [MinimalBackground] and [MinimalColors], only used for migration. */
@Serializable
enum class MinimalTheme {
    Daylight,
    Horizon,
    Sun,
    SunDark,
    Bands,
    Bloom,
    BloomDark,
    Dunes,
    @SerialName("BlackWhite")
    Black,
}

@Serializable
enum class ColorScheme {
    Light,
    Dark,
    System,
}

@Serializable
enum class SearchBarStyle {
    Transparent,
    Solid,
    Hidden,
}

@Serializable
enum class IconShape {
    PlatformDefault,
    Circle,
    Square,
    RoundedSquare,
    Triangle,
    Squircle,
    Hexagon,
    Pentagon,
    Teardrop,
    Pebble,
}

@Serializable
enum class SystemBarColors {
    Auto,
    Light,
    Dark,
}

@Serializable
enum class SurfaceShape {
    Rounded,
    Cut,
}

@Serializable
enum class BaseLayout {
    PullDown,
    Pager,
    PagerReversed,
}

@Serializable
enum class ScreenOrientation {
    Auto,
    Portrait,
    Landscape,
}

@Serializable
enum class PendingWidget {
    Calendar,
    /** A note widget in daily note mode */
    DailyNote,
    People,
}

@Serializable
sealed interface GestureAction {
    @Serializable
    @SerialName("no_action")
    data object NoAction : GestureAction

    @Serializable
    @SerialName("notifications")
    data object Notifications : GestureAction

    @Serializable
    @SerialName("quick_settings")
    data object QuickSettings : GestureAction

    @Serializable
    @SerialName("screen_lock")
    data object ScreenLock : GestureAction

    @Serializable
    @SerialName("search")
    data object Search : GestureAction

    /** The app list of the layout in use. TODO: not tried on a device yet */
    @Serializable
    @SerialName("all_apps")
    data object AllApps : GestureAction

    /**
     * The former People page. Never offered, but has to stay: a stored type that can't be read makes
     * the whole settings file count as corrupt, which resets all settings.
     */
    @Deprecated("Only read from older settings")
    @Serializable
    @SerialName("people")
    data object People : GestureAction

    /**
     * The former page with the week and today's notes. Has to stay for the same reason as [People].
     */
    @Deprecated("Only read from older settings")
    @Serializable
    @SerialName("plans")
    data object Plans : GestureAction

    @Serializable
    @SerialName("widgets")
    data class Widgets(val target: WidgetScreenTarget = WidgetScreenTarget.Default) : GestureAction

    @Serializable
    @SerialName("power_menu")
    data object PowerMenu : GestureAction

    @Serializable
    @SerialName("recents")
    data object Recents : GestureAction

    @Serializable
    @SerialName("launch_searchable")
    data class Launch(val key: String?) : GestureAction

    @Serializable
    @SerialName("feed")
    data object Feed : GestureAction

    @Serializable
    @SerialName("launcher_settings")
    data object LauncherSettings : GestureAction
}


@Serializable
enum class WeightFactor {
    Default,
    Low,
    High,
}

@Serializable
data class LatLon(
    val lat: Double,
    val lon: Double,
)

@Serializable
data class ProviderSettings(
    val locationId: String? = null,
    val locationName: String? = null,
    val managedLocation: Boolean = false,
)

@Serializable
enum class TimeFormat {
    @SerialName("system") System,
    @SerialName("12h") TwelveHour,
    @SerialName("24h") TwentyFourHour
}


@Serializable
enum class MeasurementSystem {
    /**
     * Use the system default measurement system, based on the device locale.
     */
    @SerialName("system") System,

    /**
     * Metric system (°C, km/h, mm, km, etc.)
     */
    @SerialName("metric") Metric,

    /**
     * Nordic/scientific metric system (°C, m/s, mm, km, etc.)
     */
    @SerialName("scientific") MetricScientific,

    /**
     * UK hybrid system (°C, mph, mm, mi, etc.)
     */
    @SerialName("uk") UnitedKingdom,

    /**
     * US customary system (°F, mph, in, mi, etc.)
     */
    @SerialName("us") UnitedStates,
}
