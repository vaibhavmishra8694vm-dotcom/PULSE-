# Pulse

An offline-first local music and video player for Android built with Kotlin, Jetpack Compose, Material Design 3, Media3 (ExoPlayer), libVLC, and Room.

## Features

- **Offline Music & Video Library**: Scans local audio and video files via `MediaStore` with debounced `ContentObserver` sync, pull-to-refresh, folder browsing, search, and partial media permission support on Android 14+.
- **Hybrid Video Engine (ExoPlayer + libVLC)**: Uses Media3 ExoPlayer by default for hardware-accelerated playback and automatically falls back to `libVLC` for containers, codecs, or streams ExoPlayer cannot decode (with manual engine override in Settings and the player). Includes PiP, background audio mode, gesture controls, subtitle/audio tracks, speed & A-B repeat, and video trash/recycle bin.
- **Music Playback & Audio Tools**: Foreground `MediaSessionService` with notification/lock-screen controls, headset/Bluetooth media keys, audio focus ducking, pause on unplug, queue/position restoration without auto-play, 5-band Equalizer + Bass Boost, crossfade/gapless playback, playlists, favorites, and sleep timer.
- **Network Streams (User-Entered URLs Only)**: Pulse is completely offline by default with no online music catalog, background network calls, or API keys. It only opens network connections for stream URLs explicitly entered by the user in the **Videos** tab (`https://` and `rtmps://` by default; unencrypted `http`, `rtsp`, `rtmp`, `mms`, and `mmsh` require explicitly enabling **Allow insecure streams** in Settings and always play through `libVLC`).

## Tech Stack

| Layer | Libraries & Versions |
| --- | --- |
| **SDK & Toolchain** | `minSdk 26`, `compileSdk 37` (`37.0`), `targetSdk 37`, AGP `9.1.1`, Gradle `9.3.1`, Kotlin `2.2.10`, KSP `2.3.16` |
| **UI & Navigation** | Jetpack Compose BOM `2026.09.00` (Compose `1.12.1`, Material 3 `1.4.0`), `activity-compose 1.13.1`, `navigation-compose 2.10.2`, `core-splashscreen 1.2.0`, Edge-to-Edge |
| **Core & Lifecycle** | `core-ktx 1.20.0`, `lifecycle-* 2.11.1`, `kotlinx-coroutines-* 1.11.0`, `profileinstaller 1.4.1` |
| **Playback** | AndroidX Media3 `1.11.2` (`exoplayer`, `hls`, `dash`, `rtsp`, `session`, `common`, `ui`), `libvlc-all 3.7.8` (16 KB page-size aligned), Android `Equalizer` & `BassBoost` |
| **Persistence** | Room `2.8.5` (versioned migrations), Jetpack `datastore-preferences 1.3.0` |
| **Imaging & Color** | Coil 3 `3.4.0` (`coil-compose`, `coil-video`; no network artifact), AndroidX `palette 1.1.0` |
| **Diagnostics & Testing** | LeakCanary `2.14` (debug), JUnit `4.13.2`, `kotlinx-coroutines-test 1.11.0`, Robolectric `4.18.1`, `androidx.test.ext:junit 1.3.0`, `espresso-core 3.7.0` |

## Permissions

- `READ_MEDIA_AUDIO`, `READ_MEDIA_VIDEO`, `READ_MEDIA_VISUAL_USER_SELECTED` (Android 13+/14+) / `READ_EXTERNAL_STORAGE` (Android 12 and below) — read local audio and video files
- `WRITE_EXTERNAL_STORAGE` (Android 9 and below) — legacy file management/deletion on Android 8–9
- `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_MEDIA_PLAYBACK` — background audio and video playback
- `POST_NOTIFICATIONS` (Android 13+) — playback controls notification (playback still works if denied)
- `WAKE_LOCK` — prevent CPU sleep during background playback
- `INTERNET` & `ACCESS_NETWORK_STATE` — used only for connectivity checks and user-entered network stream URLs in the **Videos** tab

## Security Posture

See [SECURITY.md](SECURITY.md) for details on offline-by-default behavior, cleartext blocking, API 37 Certificate Transparency, network stream validation, local privacy-safe playback logs, backup settings, and exported Android components.

## Build & CI

Run local unit tests and builds using the Gradle wrapper (Java 21):

```bash
./gradlew :app:testDebugUnitTest --no-daemon
./gradlew :app:assembleDebug --no-daemon
./gradlew :app:compileReleaseKotlin :app:minifyReleaseWithR8 :app:lintVitalRelease --no-daemon
./gradlew :app:assembleRelease --no-daemon # requires release keystore (my-upload-key.jks)
```

### GitHub Actions (`.github/workflows/build.yml`)

On every push to `main`, pull request to `main`, or manual dispatch, the workflow (Java 21, `platforms;android-37.0`, `build-tools;37.0.0`, `actions/checkout@v7`, `actions/setup-java@v6`, `gradle/actions/setup-gradle@v6`, `actions/cache@v6`, `softprops/action-gh-release@v3`):
1. Restores or generates the debug keystore (`debug.keystore`) and release keystore (`my-upload-key.jks`, decoded from `KEYSTORE_BASE64` / `STORE_PASSWORD` secrets when configured, or a cached fallback key).
2. Stamps `versionCode` to the workflow run number and `versionName` to `1.0.<run_number>` in `app/build.gradle.kts`.
3. Runs `:app:testDebugUnitTest` and uploads the test report artifact.
4. Builds both `app-debug.apk` and `app-release.apk` (minified with R8), renames them to `Pulse-v1.0.<run_number>-{debug,release}.apk`, and uploads both as workflow artifacts.
5. Publishes a GitHub Release tagged `v1.0.<run_number>` with both APKs attached on pushes to `main`.

## Device test checklist

- **Permissions & library sync**: Verify partial media access on Android 14+, full library scan, pull-to-refresh, and folder hide/unhide.
- **Music playback**: Background play via notification/lock screen, Bluetooth/headset media keys, unplug pause, 5-band Equalizer + Bass Boost, sleep timer, and queue/position restore without auto-play.
- **Hybrid video engine**: Local MKV/MP4/HEVC playback on ExoPlayer and automatic/manual switch to `libVLC`, HW/SW decoder toggle, subtitle styling/external `.srt` delay, A-B repeat, speed, PiP, and background audio mode.
- **Network streams**: Confirm `https://` streams play cleanly, `http://`/`rtsp://` are rejected while **Allow insecure streams** is OFF, and insecure streams route to `libVLC` with a **Not secure** label when explicitly enabled.
- **Android 16/17 behavior & layout**: Check predictive back gesture navigation across detail screens, orientation toggle behavior on phones vs. large screens/tablets (>= 600dp), and 16 KB page-size device install/launch.

## Pending dependency updates

The following stable releases could not be adopted in this build environment because the container lacks `android-37.1`, ships preinstalled `Gradle 9.3.1`, and uses AGP `9.1.1`'s built-in Kotlin `2.2.10` compiler:

- **AGP `9.5.3` / Gradle `9.6.0` (current `9.9.4`) / Kotlin `2.5.0`**: AGP `9.5.3` requires Gradle `9.6.0+`.
- **`compileSdk 37.1`**: Not installed in the current build container (only `android-36`, `android-36.1`, and `android-37.0` are installed).
- **Jetpack Compose BOM `2026.12.00`** (Compose `1.13.1`, Material 3 `1.5.0`): Requires `compileSdk 37.1` (currently on `2026.09.00`).
- **Coil `3.6.3` / `3.7.0`**: `3.6.3` requires Kotlin `2.4.x` stdlib metadata and `3.7.0` additionally requires `compileSdk 37.1` (currently on `3.4.0`, the latest Coil 3 release readable by Kotlin `2.2.10`).
