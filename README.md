# VGM Player

A 100% offline local music player for Android built with Kotlin, Jetpack Compose, Material Design 3, Media3, and Room.

## Features

- **Offline Audio Library**: Automatically scans device storage via `MediaStore` and keeps tracks synchronized with a debounced `ContentObserver` plus manual pull-to-refresh / drawer rescan.
- **Fast Search & Browsing**: Filter tabs for All, Songs (with alphabet fast-scroller and Quick Access strip), Albums, Artists, and Favorites, plus dedicated Search with recent query history.
- **Playlists & Liked Songs**: Create, rename, reorder, and delete local playlists persisted in Room with automatic 2x2 collage covers, alongside a pinned Liked Songs collection.
- **Media3 Background Playback**: Foreground `MediaSessionService` supporting lock-screen and notification controls, Bluetooth/headset media keys, audio focus ducking/pausing, pause on headphone unplug, wake lock handling, and seamless queue + position restoration across process restarts without unintended auto-play.
- **Audio Engine & Tools**: Built-in 5-band Equalizer and Bass Boost DSP, variable playback speed, configurable crossfade / gapless playback, synced `.lrc` & embedded lyrics viewer, queue reordering with undo, and sleep timer.
- **True Black Spotify-Inspired UI**: Pure `#000000` canvas, `#121212` elevated surfaces, `#1DB954` accent green, true black splash screen via `core-splashscreen`, dynamic Palette-tinted docked mini-player, and adaptive compact/tablet layouts.

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose, Material Design 3, Edge-to-Edge insets, `androidx.core:core-splashscreen`
- **Playback**: AndroidX Media3 (`ExoPlayer`, `MediaSessionService`, `MediaController`), Android `Equalizer` & `BassBoost`
- **Persistence**: Room (versioned migrations, zero destructive fallback) & Jetpack DataStore Preferences
- **Imaging & Color**: Coil (custom memory/disk cache sizing) & AndroidX Palette
- **Testing**: JUnit4, `kotlinx-coroutines-test`, Robolectric, Compose UI Test

## Permissions

- `READ_MEDIA_AUDIO` (Android 13+) / `READ_EXTERNAL_STORAGE` (Android 12 and below) — read local audio files
- `POST_NOTIFICATIONS` (Android 13+) — display media playback notification controls
- `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_MEDIA_PLAYBACK` — keep audio playing in the background
- `WAKE_LOCK` — prevent CPU sleep interruption during screen-off playback

## Build & Test

Run local unit and Robolectric tests:

```bash
gradle :app:testDebugUnitTest --no-daemon
```

Build the debug APK:

```bash
gradle assembleDebug --no-daemon
```

The GitHub Actions workflow in `.github/workflows/build.yml` runs unit tests, builds `app-debug.apk`, uploads it as a build artifact, and publishes releases on pushes to `main`.
