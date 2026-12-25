# Security

Pulse is built as an offline-first local music and video player.

## Network & Offline Posture

- **Offline by default**: Pulse has no built-in online music catalog, no analytics/telemetry, and makes no background network requests.
- **No API keys or secrets**: The app does not require, store, or bundle any third-party API keys or cloud credentials. On upgrade from earlier versions, a one-time cleanup removes the legacy credential preferences file and Keystore key alias without touching user media files.
- **User-entered Network Streams only**: Network access (`INTERNET`, `ACCESS_NETWORK_STATE`) is used solely for connectivity checks and stream URLs that the user explicitly pastes into the **Videos** tab.

## Transport & Stream Validation

- **Cleartext traffic blocked globally**: `app/src/main/res/xml/network_security_config.xml` sets `cleartextTrafficPermitted="false"` with no domain exceptions.
- **Strict URL validation (`UrlValidator`)**:
  - Allows only explicit streaming schemes: `https` and `rtmps` (encrypted) by default.
  - Rejects `file://`, `content://`, `intent://`, `javascript:`, `data:`, and other non-streaming schemes for user-entered URLs.
  - Enforces URL length limits, rejects whitespace/control characters, missing hosts, invalid ports, and blocks embedded credentials (`user:pass@host`) unless confirmed.
- **ExoPlayer restriction**: Media3 ExoPlayer is gated to local media URIs and remote `https://` URLs only.
- **Insecure protocols require opt-in (VLC-only)**: Unencrypted schemes (`http`, `rtsp`, `rtmp`, `mms`, `mmsh`) are blocked by default and only allowed when the user explicitly turns on **Allow insecure streams** in Settings (default: OFF). When enabled, they are labeled **Not secure** and routed exclusively through `libVLC`. `rtmps` is TLS-encrypted and also plays through `libVLC`.

## Data Protection & Backups

- `android:allowBackup="false"` is set in `AndroidManifest.xml` so app preferences, playback history, and local metadata are excluded from automatic cloud backups.
- Room database tables contain only local media metadata, playlists, favorites, and playback history.

## Android Exported Components

- `MainActivity` (`exported="true"`): Standard launcher entry point.
- `PlaybackService` (`exported="true"`): `MediaSessionService` for system/Bluetooth media controls. Incoming session connections are validated in `onGetSession`.
- `VideoBackgroundPlaybackService` (`exported="false"`): Internal-only background video playback service.
- `VlcBackgroundPlaybackService` (`exported="false"`): Internal-only libVLC background playback service.
