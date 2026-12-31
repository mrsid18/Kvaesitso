# People, week and notes as widgets

Branch: `page-widgets`, from `minimal-home` at 381a70397.

## Goal

The People page and the Plans page (week and notes) go. What they did moves into ordinary widgets on the widgets page:
a new People widget, the Calendar widget with a week strip, and the Note widget. No widget has a gesture of its own.

## Decisions

- **Old gesture types stay.** `GestureAction.People` and `Plans` are deprecated and never offered, but not deleted. A
  stored type that can't be read makes the whole settings file count as corrupt, which resets all settings.
- **Migration 12**, for the gestures in use and for each entry of `homeScreenLayoutGestures`:
  - A gesture with Plans opens `Widgets(Widgets1)`, unless another gesture of that layout already does. Then it does nothing.
  - A gesture with People does nothing. If the layout then has no gesture that opens Widgets1, the People gesture gets it.
  - Defaults: swipe left `Widgets(Widgets1)`, swipe right `NoAction`.
- **Widgets for people who had the pages.** If any layout had People or Plans, Migration 12 stores
  `pendingWidgets` (Plans: calendar, daily note; People: people). The launcher adds the ones that don't exist on any
  widget page to the end of Widgets1, once, then clears the field. Adding is one database transaction that checks first,
  so being interrupted between the two steps never adds one twice. It must not run while a backup is being restored.
- **New installs** start with calendar, weather, media, daily note and people on Widgets1.
- **Calendar** shows today and the next six days, any of which can be picked, also empty ones. It keeps the settings of
  the widget (calendars, all-day events, completed tasks) and hidden items. Pinned events, "next events" and running
  events are left out. The strip must not block vertical scrolling, and dragging on it must not swipe the page away.
- **Note** (daily note mode) saves a note or a to-do. It starts as a note. A to-do is for today unless a day is typed.
- **People** has the same rows, tabs, choices and hold-and-slide as the page did. Its sentence goes.
- Widgets take their colors from `MaterialTheme`, so that they work as cards in Metro and on the page in Minimal.

## Steps

1. Base: widget type, registration, gestures, migration, seed. The pages can't be opened any more.
2. In parallel: the People widget, and the Calendar and Note widgets. Each deletes the page it replaces.
3. Merge, test, install.

Not here: Metro's tiles for widgets, and the new structure of the settings.
