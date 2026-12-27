# Daily note widget, looks for Metro, layout picker

Branch: `notes-looks-picker`, from `minimal-home` at 0d43615dc. Three features, built in parallel after one small shared step.

Keep it simple: no code for rare cases, no new abstractions beyond this plan. Text that doesn't fit is cut off.
Stored names (`minimal_notes`, `minimal_slots`, `metro_slots`, `minimal_usage`, settings keys, string names) don't change.

## Step 0: what the others share (done first, no visible change)

1. All new strings, so that nobody else edits `strings.xml`:
   `preference_metro_look` ("Metro look"), `metro_look_sky` ("Sky"), `metro_look_black` ("Black"); Wallpaper reuses `wallpaper`.
   `note_widget_daily_note` ("Obsidian daily note"), `note_widget_daily_note_summary` ("Add lines to today's note in your vault").
   The notes widget reuses the `minimal_plans_*` strings for the field, the vault and errors.
2. `MetroLook { Sky, Black, Wallpaper }` and `homeScreenMetroLook: MetroLook = MetroLook.Sky` in `LauncherSettingsData`, with a
   getter and setter in `UiSettings`, like Minimal's background. New field with a default, so no migration.
3. In `MetroSky.kt`: `MetroPalette(steps, ground, muted, control)` with `row(row)`, and
   `metroPalette(look: MetroLook, sky: MetroSky): MetroPalette`, which returns today's colors for every look until step B.
4. `LayoutPages.Preview(modifier: Modifier)`, a composable with an empty default.
5. `WallpaperStandIn`, the gradient of `MinimalThemeSwatch`, as one shared value for B and C.

## Step A: the daily note in the notes widget

The Note widget gets a second way to work: instead of a text of its own, it shows and adds to today's note in the Obsidian vault,
the one Plans uses.

1. Move, don't rewrite: `MinimalDailyNotes` becomes `ui/launcher/notes/DailyNotes.kt`; "The daily note" part of `MinimalPlansRules.kt` (`Jot` to
   `fillNoteTemplate`) becomes `ui/launcher/notes/DailyNoteRules.kt`, with its tests. The package imports nothing from
   `minimal` or `metro`. Preferences stay in `minimal_notes`, so there is one vault for Plans and all widgets.
2. `NotesWidgetConfig` gets `dailyNote: Boolean = false`. The text and linked file of a widget stay stored while it is on and
   come back when it is turned off. While it is on, nothing reads or writes the linked file.
3. `ConfigureNotesWidget` gets a switch for it. While it is on, the file link options are hidden.
4. New `widgets/notes/DailyNoteWidget.kt` with a small view model of its own. `NotesWidget` shows it instead of the editor when
   `dailyNote` is on. The editor still passes the widget to its view model then, but doesn't reload the linked file.
   - Without a vault: a button that opens the folder picker (`minimal_plans_choose_vault`). A folder that isn't a vault says
     `minimal_plans_not_vault`.
   - With one: the lines of today, with their times, latest last, the last 5 at most. A tap on them opens the note in Obsidian. Below, a
     one-line field ("Jot something") whose Done key adds the line. The text is only cleared once it is saved; on failure
     `minimal_plans_failed` is shown in the launcher's snackbar.
   - Reads again on resume and after adding. File access on `Dispatchers.IO`.
5. The editor saves a second after the last key, from a copy of the widget it took before. That would undo the switch. Make it
   change only `storedText` and `lastSyncSuccessful` of the widget as it is when it saves, so an edit just before switching isn't lost either.
6. The launcher goes home after five seconds in another app, which choosing a folder can take. Keep the widgets page open meanwhile, the
   way Plans does (`survivesPause`, `asking`), with the least plumbing through `WidgetsComponent`.
7. Plans keeps working as it does now.

Files: `ui/launcher/notes`, `ui/launcher/widgets`, `scaffold/components/WidgetsComponent.kt`, `ConfigureWidgetSheet.kt`, `MinimalPlans*`, `data/widgets`.

Done when: the moved tests pass with unchanged assertions; a test reads an old stored config without `dailyNote`; a test round-trips the new one.

## Step B: looks for Metro

1. Fill in `metroPalette`:
   - **Sky:** as now.
   - **Black:** ground pure black. Each tile is its step of the sky at a quarter strength over black, so the time of day still shows. White ink.
   - **Wallpaper:** the wallpaper, blurred like Minimal's, under a ground of black at 65%. Tiles are white at 12%. White ink. Muted is white at 80% on the ground and at 92% on tiles.
2. `MetroThemes` holds the look and the sky, and gives the `palette` that home and pages read. Tiles, backdrop, bar and
   `MetroSky.tone` (now of the palette) take their colors from it. Changes of look animate like changes of sky.
3. Translucent fills: one helper gives the opaque color a tile's fill stands for. It decides the ink, is the background of `BriefStyle` and the text of
   `MetroPanelButton`, and fills the held tile while it unfolds and folds back, as other tiles lie under it. Muted ink on a translucent tile stays
   translucent white instead of being mixed with a fill.
4. `MetroHomeComponent.showsWallpaper` is true for Wallpaper.
5. `MetroPages.ready` waits for the stored look, as `MinimalPages.ready` does.
6. `MetroPages.AppearancePreferences`: a list to pick the look, each with a swatch, like Minimal's.

Files: `ui/launcher/metro`, except `MetroPreview.kt`.

Done when: tests check for every look, sky and step that ink and muted ink keep 4.5:1 on the tile, and ink and muted on the ground,
over a black and a white wallpaper. Sky's colors are unchanged.

## Step C: the layout picker

1. In `HomescreenSettingsScreen`, the list to pick the layout becomes a row of cards, one per layout: a small phone with the preview, the name
   under it, the chosen one outlined in the primary color. The cards share the width equally. One radio group for screen
   readers, each card one stop with its name.
2. `minimal/MinimalPreview.kt`: the background of the chosen look, a few lines for the sentence, six names of apps as bars of text color
   with falling weight, two dots for the icons below.
3. `metro/MetroPreview.kt`: the sheet from `metroPack(MetroSheetSizes)` in the colors of `metroPalette` for the chosen look and the current sky,
   the time on the clock tile, bars on Today, and the bar below. No app icons.
4. Both are drawings, not the real home: no view models of home, no data, no gestures. They read the stored look, so
   a change in the appearance settings below shows at once: `MinimalAppearanceVM.look`, and `UiSettings.homeScreenMetroLook`. The time of day comes
   from the current time. Not from `MinimalThemes` or `MetroThemes`, which only the layout in use keeps up to date.
5. For Wallpaper both show `WallpaperStandIn`.
6. Implement `Preview` in `MinimalPages` and `MetroPages`.

Files: `ui/settings/homescreen`, the two `Preview` files, one override each in `MinimalPages.kt` and `MetroPages.kt`.

Done when: it builds, all tests pass, and the picker holds up at 320 dp width and the largest font size.

## Put together and check

1. Merge A, B, C. The only file two steps edit is `MetroPages.kt` (B and C, different members). 
2. All tests of `:app:ui`, `:core:preferences`, `:data:widgets`; build the APK; read the whole diff.
3. README: Metro's looks, and the daily note in the Note widget.
4. On the phone: every Metro look on home, All apps, search, People, Plans and an unfolded tile; blur on and off; both previews in every look;
   the daily note without a vault, with one, adding a line there and in Plans, and turning it off again.
