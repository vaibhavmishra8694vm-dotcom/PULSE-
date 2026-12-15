# Pulse

An offline-first local music and video player for Android built with Kotlin, Jetpack Compose, Material Design 3, Media3 (ExoPlayer), libVLC, and Room.

## Features

- **Offline Music & Video Library**: Scans local audio and video files via `MediaStore` with debounced `ContentObserver` sync, pull-to-refresh, folder browsing, search, and partial media permission support on Android 14+.
- **Hybrid Video Engine (ExoPlayer + libVLC)**: Uses Media3 ExoPlayer by default for hardware-accelerated playback and automatically falls back to `libVLC` for containers, codecs, or streams ExoPlayer cannot decode (with manual engine override in Settings and the player). Includes PiP, background audio mode, gesture controls, subtitle/audio tracks, speed & A-B repeat, and video trash/recycle bin.
- **Music Playback & Audio Tools**: Foreground `MediaSessionService` with notification/lock-screen controls, headset/Bluetooth media keys, audio focus ducking, pause on unplug, queue/position restoration without auto-play, 5-band Equalizer + Bass Boost, crossfade/gapless playback, playlists, favorites, and sleep timer.
- **Network Streams (User-Entered URLs Only)**: The app stays offline by default and only opens network connections for stream URLs explicitly entered by the user (HTTPS, RTSP, RTMP, MMS; optional cleartext HTTP opt-in in Settings).

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose, Material Design 3, Edge-to-Edge, `core-splashscreen`
- **Playback**: AndroidX Media3 (`ExoPlayer`, HLS/DASH/RTSP, `MediaSessionService`), `libvlc-all`, Android `Equalizer` & `BassBoost`
- **Persistence**: Room (versioned migrations) & Jetpack DataStore Preferences
- **Imaging & Color**: Coil (`coil-compose`, `coil-video`) & AndroidX Palette
- **Testing**: JUnit4, `kotlinx-coroutines-test`, Robolectric

## Permissions

- `READ_MEDIA_AUDIO`, `READ_MEDIA_VIDEO`, `READ_MEDIA_VISUAL_USER_SELECTED` (Android 13+/14+) / `READ_EXTERNAL_STORAGE` (Android 12 and below) — read local audio and video files
- `WRITE_EXTERNAL_STORAGE` (Android 9 and below) — legacy file management/deletion on Android 8–9
- `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_MEDIA_PLAYBACK` — background audio and video playback
- `POST_NOTIFICATIONS` (Android 13+) — playback controls notification (playback still works if denied)
- `WAKE_LOCK` — prevent CPU sleep during background playback
- `INTERNET` & `ACCESS_NETWORK_STATE` — used for passive connectivity detection, user-entered network stream URLs, and user-initiated online catalog requests (JioSaavn & Jamendo)

## Online Music APIs (Connect API)

Pulse supports **JioSaavn** (via your self-hosted `sumitkolhe/jiosaavn-api` / `saavn.dev`-compatible HTTPS endpoint) and **Jamendo** (`https://api.jamendo.com/v3.0`). No personal API keys or private endpoints are committed to the repository:

- **JioSaavn**: Open **Settings → Connect API**, tap **Add Base URL** on the JioSaavn card, enter your self-hosted HTTPS wrapper URL (e.g., `https://your-jiosaavn-api.vercel.app`), tap **Test** to verify connectivity, and tap **Save**. Streams the highest available bitrate (preferring `320kbps`, falling back to `160kbps`/`96kbps`).
- **Jamendo**: Requires a free Jamendo Client ID. Open **Settings → Connect API**, tap **Get API Key** (`https://devportal.jamendo.com/`), then tap **Add API Key** to save it encrypted on-device with Android Keystore.
- Optional build-time defaults can also be supplied via Gradle properties or environment variables (`JIOSAAVN_BASE_URL`, `JAMENDO_CLIENT_ID`); user-saved settings in **Connect API** always take precedence.

## Build & CI

Run local unit tests and builds (using `gradle`):

```bash
gradle :app:testDebugUnitTest --no-daemon
gradle assembleDebug --no-daemon
gradle assembleRelease --no-daemon
```

### GitHub Actions (`.github/workflows/build.yml`)

On every push to `main`, pull request to `main`, or manual dispatch, the workflow:
1. Restores or generates the debug keystore (`debug.keystore`) and release keystore (`my-upload-key.jks`, decoded from `KEYSTORE_BASE64` / `STORE_PASSWORD` secrets when configured, or a cached fallback key).
2. Stamps `versionCode` to the workflow run number and `versionName` to `1.0.<run_number>` in `app/build.gradle.kts`.
3. Runs `:app:testDebugUnitTest` and uploads the test report artifact.
4. Builds both `app-debug.apk` and `app-release.apk` (minified with R8), renames them to `Pulse-v1.0.<run_number>-{debug,release}.apk`, and uploads both as workflow artifacts.
5. Publishes a GitHub Release tagged `v1.0.<run_number>` with both APKs attached on pushes to `main`.

## Pending dependency updates

The following updates require a newer Gradle binary (`9.5.0` / `9.6.0`) than the preinstalled `Gradle 9.3.1` available in the current build container, so they were held back to keep local and CI builds green:

- **Gradle / AGP / Kotlin / `compileSdk 37.1`**: AGP `9.3+` / `9.4.x` (requires Gradle `9.5.0` / `9.6.0`), Kotlin `2.3+`, and `compileSdk 37.1` (currently on AGP `9.1.1`, Gradle `9.3.1`, Kotlin `2.2.10`, KSP `2.3.15`, `compileSdk 37`, `targetSdk 36`, Java/Kotlin bytecode target `17`).
- **Jetpack Compose BOM**: `2026.11.01` (Compose `1.13.x` / Material 3 `1.5.0`) requires `compileSdk 37.1` and AGP `9.3+`; currently on `2026.09.00` (Compose `1.12.x`, latest stable Compose BOM compatible with `compileSdk 37` and AGP `9.1.1`).
