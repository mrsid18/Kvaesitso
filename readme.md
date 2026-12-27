# Kvaesitso Minimal

Kvaesitso Minimal is a fork of [Kvaesitso](https://github.com/MM2-0/Kvaesitso), an Android launcher by MM2-0 and its contributors.

Choose a layout in **Settings > Home screen**.

- **Minimal** shows a list of apps under a short summary of your day. You can choose the background and colors separately.
- **Metro** arranges app tiles around a clock and the same summary. Its looks are Sky, whose colors follow the time of day, Black, and Wallpaper.

Both layouts share All apps, People, Plans and search. People shows recent contacts and calls. Plans shows the week and your daily notes.

The summary is also a widget, called **Today**, for the widgets page. The **Note** widget can show and add to today's daily note in an Obsidian vault.

## Build

Use JDK 17 or newer and the Android SDK with platform 37.2.

```sh
./gradlew :app:app:assembleDefaultMinimal
```

The APK is at `app/app/build/outputs/apk/default/minimal/app-default-minimal.apk`.

## Unit tests

```sh
./gradlew :app:ui:testDebugUnitTest :core:preferences:testDebugUnitTest :data:widgets:testDebugUnitTest
```

## License

Copyright (C) 2021–2026 MM2-0 and the Kvaesitso contributors.

The launcher is licensed under the [GNU General Public License, version 3](LICENSE.txt) or later.

The plugin SDK modules [plugins/sdk](plugins/sdk/LICENSE.txt) and [core/shared](core/shared/LICENSE.txt) are licensed under the Apache License 2.0.
