# Today widget

Branch: `today-widget`, from `minimal-home` at ee3a9eeb8.

## Goal

The sentence about your day (calendar, weather, tasks, alarm) stops belonging to Minimal's home and becomes
the first widget of a shared base. The base owns its data and how it is put together. A layout decides where it
goes and what it looks like.

1. **Minimal:** the sentence above the apps, exactly as it is now.
2. **Metro:** a tile on the sheet.
3. **Widgets page:** "Today" in the widget picker, like Weather or Media.

Phone, Notes and Plans follow the same pattern later. This is the test of it.

## Not in this plan

- A widget grid or a widget slot picker for Minimal. The sentence keeps its fixed place.
- Android widgets for other launchers.
- Moving media, app ranking, People, Plans or search out of `minimal`. Metro keeps importing those for now.
- An interface or registry for widgets. With one widget it would be a guess; look again once Phone exists.
- New settings, database schema changes, or changes to stored names (`minimal_slots`, `metro_slots`, `minimal_usage`).
- Renaming the `minimal_brief_*` strings.

## Decisions

- **Package, not a Gradle module:** `de.mm20.launcher2.ui.launcher.today`. It must not import from `minimal` or `metro`.
- **One view model, `TodayVM`,** with `brief: StateFlow<List<BriefPart>>`. It keeps its own time, so no layout
  has to push the time into it:
  - One shared flow of `ZonedDateTime.now()` per view model, used for both the calendar query and the sentence. It emits at
    once, on `ACTION_TIME_TICK`, `ACTION_TIME_CHANGED` and `ACTION_TIMEZONE_CHANGED` (a receiver registered while
    collected), and on `refresh()`. No delay loop: delays stand still while the phone sleeps.
  - The calendar query is keyed by date and zone, and uses that zone for its bounds. Events are converted in the same zone.
  - The debounce of the sources stays. Coming back home shows the last sentence until the new one is there, never an empty one.
  - All places get it through one composable in `today`, `rememberBrief()`: the activity's one unkeyed `TodayVM`, `refresh()` on
    resume, collected with the lifecycle.
- **Style is passed in:** `BriefText` takes a `BriefStyle` (ink, background, font, weights, letter spacing, line height,
  smallest and largest size, and a static muted color for the weather icons). The animated muted color of the text is a separate
  `State<Color>`, read only in the draw phase, as now. It knows no `MinimalTone`.
- **Metro's clock becomes a medium tile, with Today as a medium tile beside it.** The sheet stays 8 rows, all 12 apps
  stay, and the places of apps don't change, so stored arrangements stay valid. A third wide tile would push the
  sheet to 10 rows and make it scroll.
- **The Metro tile is one button.** It reads out the whole sentence and opens Plans, the full view of the day.
  Links inside a tile would be small targets next to each other.

## Step 1: the base (one agent, first)

No visible change. All later steps depend on it.

1. Create `ui/launcher/today/`:
   - `DayPart.kt`: `DayPart`, moved from `MinimalStyle.kt`. Entry names stay, `MinimalUsage` stores them.
   - `BriefRules.kt`: `MinimalBriefRules.kt`, moved as it is. Move its test too, with its assertions unchanged.
   - `TodayVM.kt`: the "Brief" part of `MinimalHomeVM`: events, next alarm, units, `Sources`, `brief`,
     `ResourceBriefStrings`, `inputOf`, `actionOf`, `openClock`, `openCalendar`, `WET_ICONS`, and `BriefPart`.
     `send` stays in `MinimalHomeVM`, and `safe` too, as badges and media use it; `TodayVM` gets its own private `safe`.
   - `BriefText.kt`: `SentenceText` and `BriefWeatherIcon`, taking `BriefStyle`. Add `interactive: Boolean = true`.
     When false, parts with an action are plain spans with the same weight and ink, not links, and icons are not clickable.
     Keep the inline placeholder, the nonbreaking space after icons and `key(constraints)`. In a bounded height the text
     shrinks to the smallest size and then drops whole lines with an ellipsis, never half a line. In an unbounded height it
     uses the largest size, without auto size.
   - Update the imports of everything that used the moved code: `MinimalPeopleRules` (`BriefArg`, `fill`), `MinimalPlansRules`
     (`trimTitle`), `DayPart` and `BriefPart` in production code and tests.
2. `context.open(intent)` lives in `MinimalLauncher.kt` and `today` needs it. Move that function and
   `openOptions`, which `MinimalLauncher.launch` also calls, to `ui/launcher/OpenIntent.kt`, both `internal`. The animation resources keep their names.
3. Keep `SentenceText(brief, tone, muted)` in `minimal` as a thin wrapper that builds the `BriefStyle` from the
   `MinimalTone`. People and Plans call it too and must not change.
4. `MinimalHomeVM` keeps `setTime` and `time` for the app weights, loses the brief, and drops the injected
   repositories it no longer uses. `MinimalHomeComponent` takes the brief from `TodayVM`.
5. Add the strings for steps 2 and 3 to `core/i18n/src/main/res/values/strings.xml`, so that those steps don't both edit it:
   `widget_name_today` ("Today") and `widget_today_empty` ("Nothing coming up").

6. The time and query key logic that can be pure is, with tests: midnight, and a zone change on the same date.

Done when: `:app:ui:testDebugUnitTest` passes, `:app:app:assembleDefaultMinimal` builds, and `today` imports nothing
from `minimal` or `metro`.

## Step 2: Metro's tile (parallel with step 3, own worktree)

1. **Tile rules:** in `MetroSheetSizes` replace the `Wide` clock with two `Medium` entries. `MetroClockSlot = 5`,
   `MetroTodaySlot = 6`. `MetroSheetApps` stays 12 and `MetroBigAppPlaces` stays `[0, 5, 6, 7]`. Both must skip both
   slots. Replace the `if (i < MetroClockSlot) i else i - 1` in `MetroHomeComponent` with one tested function,
   `metroAppPlace(slot): Int?`: `[0,1,2,3,4,null,null,5,6,7,8,9,10,11]`. In the existing tests the packed sheet and the
   bottom left corner (`sheet[8]`, now 9) change. The ranking tests don't.
2. **Clock:** the time at 80 dp doesn't fit a medium tile. Drop its decorative icon. Time and date get a region each, so
   they can't overlap: the time in one line, sized to the width and height that are left, its line height in proportion; the date
   under it, up to two lines with an ellipsis, shorter ("EEE MMM d") if the long one doesn't fit. Only in `MetroClockFace`, as badges share
   the numeral size. Must hold at 320 dp screen width (a 148 by 140 dp tile), 23:58, the largest font size and a long date.
3. **Today tile:** `BriefText` with `interactive = false`, in the tile's ink, 14 dp padding, 13 to 18 sp. Muted is the ink at
   an opacity that keeps 4.5:1 on every step of every sky; add a test like the one for Minimal's themes, or use the
   plain ink if none does. An empty sentence shows the `today_24px` icon in the middle and "Today" below, like an app.
   The label for screen readers is "Today" and then the sentence in full, without icons, passed through `MetroTileSurface`, which already clears what is inside.
4. **Opening Plans:** `openApps()` in `LauncherScaffoldState` opens one page that no gesture has to be set for. Generalize it
   instead of copying it: the configuration gets `plansPage` beside `appsPage`, and `isAppsPage: Boolean` becomes
   `buttonPage: ScaffoldGesture?`, the page a button opened. `openPlans()` opens Plans. Fill `plansPage` in
   `SharedLauncherActivity` from `pages.pages[GestureAction.Plans]`. Follow every use, including the list of components near
   line 1639. `savedGesture` stays null for pages opened by a button, so recreating the activity returns home, as it does for
   All apps today. That is intended; add no restoring.
5. While a tile is unfolded, a tap on Today closes it, like on the clock. Today fades with the tiles an unfolded one covers.

Done when: tile tests cover the new sheet, the app places and the ink; everything from step 1 still passes.

## Step 3: the widgets page (parallel with step 2, own worktree)

1. `data/widgets`: `TodayWidget(id)` with `Type = "today"` and no config, read in `Widget.fromDatabaseEntity`. A data class with
   `getLabel` and a null config. The module has no unit tests yet: add `testImplementation(libs.junit)`.
2. `services/widgets`: list it first in `getBuiltInWidgets`.
3. `app/ui`: `widgets/today/TodayWidget.kt` shows `BriefText` in the theme's colors (`onSurface`, `onSurfaceVariant`, the
   card's surface) and typography, 16 to 22 sp, 16 dp padding, with links. Height follows the text. An empty sentence shows
   `widget_today_empty`.
4. Follow every exhaustive `when` over `Widget` (`WidgetItem`, `ConfigureWidgetSheet` twice, `external/AppWidget`) and the
   two in `WidgetPickerSheet` (type to widget, type to icon: `today_24px` is Calendar's, so use another existing icon).
5. Today has nothing to configure, so `WidgetItem` composes neither its settings button nor the configuration
   sheet for it. Otherwise replacing a broken Android widget with Today would leave an empty sheet open. Both replacement
   branches keep the original ID.

Done when: a unit test covers `toDatabaseEntity(position, parentId)` and reading it back (ID, type, position, parent, null config), and everything from step 1 passes.

## Step 4: put together and check

1. Merge both worktrees into `today-widget`. They share no files except by accident; check that `strings.xml` is untouched.
2. Run all tests of `:app:ui`, `:core:preferences` and `:data:widgets`, and build the APK.
3. Read the whole diff against this plan.
4. On the phone: Minimal looks and reads the same, in every state (event, rain, alarm, nothing). Metro: tile, tap, back,
   unfold, a cancelled back swipe, All apps after Plans, swipe up turned
   off or set to something else, and font size at its largest. Widgets page: add, reorder, replace, remove, restart. Dark and light, 12 and 24 hours.
5. Update the README's description of the layouts.

## Risks

- **Three sentences don't always fit the tile** at large font sizes. Whole lines are dropped; screen readers get all of it.
- **Two collectors of `TodayVM`:** Minimal's home and the widgets page can share an activity, so they share one
  instance. That is wanted. Nothing in it may depend on which layout collects it.
- **Older versions and backups:** an older version hides the Today widget and may drop it when it writes its widget list.
  Nothing else is lost.
