# Simplify the Appearance settings

Status: in progress, started on 2026-12-28.

## Goal

Appearance is one short page about how things look. Home screen is about what is on it. The theme editors that came
from Kvaesitso are gone, and the screens they styled use the default theme.

## Why

The theme editors don't style the home. Minimal and Metro take their colors and font from `PageLook`, `PageTone` and
`PageFontFamily`, for the home, All apps, People, Plans and Search. `LauncherTheme` only reaches the parts from
Kvaesitso: the settings, the "All results" list, the widgets page with its widgets, the sheets, and small parts of the
scaffold.

`settings/appearance`, `colorscheme`, `shapes`, `typography` and `transparencies` have about 7,100 lines together.

## The screens

| Screen | Settings, in order |
|---|---|
| Appearance | Theme and Color source, with a line on what they change; Wallpaper (choose, dim, blur, radius); Animations (charging); System bars (icon colors, hide) |
| Home screen | Layout, the look of that layout, home apps, fixed rotation; Widgets (edit button) |
| Grid and icons | Unchanged |

- Settings only change screens. Their keys stay, so nobody loses a choice.
- The looks stay beside the layout picker, because each look belongs to one layout.
- Color source is only shown on Android 12 and up, as before.

## What goes

1. The Colors, Typography, Shapes and Transparency lists and editors.
2. Theme import and export, with `ImportThemeActivity` and its intent filter in the manifest. The launcher no longer
   opens theme files.
3. What only those used: routes in `SettingsActivity`, `component/colorpicker`, the unused import of
   `ShapeSchemeSettingsRoute` in `TagsSettingsScreen`, strings, icons, and code in `data/themes`.

## What stays

- `LauncherTheme`, always with the default colors, shapes, typography and transparencies. It ignores the saved theme
  ids, so a theme picked earlier or restored from a backup can't get stuck. That includes High contrast and Black and
  white.
- The theme tables, so the database needs no migration, and nobody's custom themes are deleted.
- Themes in backups, both ways, with the saved ids in the settings: a backup made here still brings its themes back in
  Kvaesitso, and old backups with themes still load.

## Check

- Unit tests and `:app:app:assembleDefaultMinimal`.
- In light and dark: settings, "All results", the widgets page and a sheet. Minimal and Metro look the same as before.
- With a theme picked before the update: the default theme shows, and Theme and Color source keep their values.
- A backup with a custom theme restores.
