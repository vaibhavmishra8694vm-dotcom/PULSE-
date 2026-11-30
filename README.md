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

## Pending dependency updates

The following dependency upgrades were deferred to keep the build stable against the current `compileSdk 36.1` toolchain (Dependabot in `.github/dependabot.yml` tracks ongoing updates):

- **Jetpack Compose BOM**: `2024.09.00` -> newer 2025/2026 BOMs (e.g., `2026.08.00` / `2026.11.01` require `compileSdk 37+` and caused build timeouts during download/compilation).
- **AndroidX Media3**: `1.6.0` -> `1.11.1` (deferred to keep dependency upgrades isolated from security hardening).
- **AndroidX Room**: `2.7.0` -> `2.8.5` (deferred to keep KSP/Room toolchain unchanged in this step).
- **AndroidX Lifecycle**: `2.8.7` -> `2.10.0` / `2.11.1` (`2.11.1` requires `compileSdk 37+`).
- **AndroidX DataStore Preferences**: `1.1.7` -> `1.3.0` (deferred alongside the other AndroidX library bumps).
- **Coil**: staying on `2.7.0` (latest Coil 2.x; migration to Coil 3 is out of scope).
- **libVLC**: staying on `3.6.5` (latest stable 3.x; `4.0` EAP is skipped).

