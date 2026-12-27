# Shared pages

Branch: `shared-pages`, from `minimal-home` at f52ee6bf1.

## Goal

A layout can use All apps, People, Plans and search without bringing in another layout's home or themes.
Both homes and all four pages look and work as they do now.

## What moves

- `pages/apps` gets All apps, its list, the letter lens and the hold menu used by search too.
- `pages/people`, `pages/plans` and `pages/search` get their pages and rules, with the view models where present.
- `pages` holds the parts used across screens. These include tone and paint, the font and wallpaper sample,
  the icon bar, badges, motion, launch and usage tracking, and the rules for slots and suggestions.
  The launcher loads shortcuts directly from the held app so opening a menu needs no home view model.
- Tests follow the code they cover.

## What stays

Each layout keeps its home, looks, settings, preview and pages object. Metro keeps its tiles and sky.
Both layouts supply the tone and backdrop for each page. Search still gets a new instance on each request.
`LayoutPages.kt` still lists the layouts. Today, Notes and the scaffold stay where they are.

Keep the same preference files and keys, resource names, widget types and saved settings.
