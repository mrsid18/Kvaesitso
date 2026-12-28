# Simplify the Appearance settings

Status: for later, not started. Reviewed on 2026-12-28, on top of the cleanup that removed `Migration3`.

## Goal

Everything about looks is in the Home screen settings. The theme editors that came from Kvaesitso are gone,
and the screens they styled use the default theme.

## What the section does now

Settings → Appearance still works, but it doesn't style the home. Minimal and Metro take their colors and font from
`PageLook`, `PageTone` and `PageFontFamily`, for the home, All apps, People, Plans and Search. Their looks are picked
under Settings → Home screen.

`LauncherTheme` only reaches the parts from Kvaesitso: the settings, the "All results" list, the widgets page with its
widgets, the sheets, and small parts of the scaffold.

`settings/appearance`, `colorscheme`, `shapes`, `typography` and `transparencies` have about 7,100 lines together.

## What stays

- Theme (system, light, dark) and Color source (system, wallpaper; Android 12 and up). Both move to the Home screen
  settings. Same keys (`uiColorScheme` and the one behind `compatModeColors`), so nobody loses their choice.
- `LauncherTheme`, with the default colors, shapes, typography and transparencies.

## What goes

1. The Appearance row and page, and the Colors, Typography, Shapes and Transparency lists and editors.
2. Theme import and export, with `ImportThemeActivity` and its intent filter in the manifest. The launcher no longer
   opens theme files.
3. What only those used: routes in `SettingsActivity`, `component/colorpicker`, the unused import of
   `ShapeSchemeSettingsRoute` in `TagsSettingsScreen`, strings, icons, and code in `data/themes`.

## Take care with

- A custom or picked theme stops applying. That includes the built-in High contrast and Black and white colors.
  Check what is selected on the phone and tablet first.
- Ignore the saved theme ids rather than only removing the editors. Otherwise a theme picked earlier, or restored
  from a backup, still applies with no way to change it.
- Keep the theme tables, so the database needs no migration. Decide whether backups still carry themes: a backup made
  here can also be restored in Kvaesitso, and old backups that contain themes must still load.
- Check each shared helper for other uses before deleting it.

## Check

- Unit tests and `:app:app:assembleDefaultMinimal`.
- On the phone, in light and dark: settings, "All results", the widgets page and a sheet. Minimal and Metro look the same
  as before.
- Theme and Color source keep their values after the update, and an old backup with a custom theme restores.
