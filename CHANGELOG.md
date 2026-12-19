# Changelog

All notable changes to **HamAva (هم‌آوا)** are documented in this file.

## [0.3.0] - 2026-12-18
- **Previous version:** `0.2.0`
- **Category:** MINOR (New Features & CI Automation)

### Added
- Native Android `OGG/OPUS` voice recorder (`MediaRecorder`, API 29+) with recording lock, live amplitude meter, and draft preview before sending.
- Shared `MediaPlayer` voice controller with `1x`, `1.5x`, and `2x` playback speed control and seek bar.
- Full Persian RTL Jetpack Compose UI with offline bundled `Vazirmatn` font:
  - Onboarding screen with configurable HTTPS server URL, health check, registration, and encrypted backup restore.
  - Home screen with large 5-character user code, copy/share, live WebSocket badge, contacts, requests, blocked users, and recent calls.
  - Encrypted Chat screen supporting text, zero-permission Photo Picker images, SAF files, and `OGG/OPUS` voice messages.
  - Dialer screen with strict 5-character alphabet filtering and quick contact picker.
  - Voicemail & Missed Calls screen with unified filters and quick reply actions.
  - Settings screen with audio quality presets (Opus bitrate), theme selector, battery optimization exemption, OEM guides, and `Argon2id` backup/restore.
- Adaptive navigation (`NavigationBar` on compact screens, `NavigationRail` on expanded screens).
- Multi-architecture GitHub Actions workflow (`.github/workflows/release-apk.yml`) compiling `arm64-v8a`, `armeabi-v7a`, `x86_64`, and `universal` APKs and publishing directly to **GitHub Releases** without Actions artifact storage.
- Opt-in ABI split support in `app/build.gradle.kts` (`-PenableAbiSplits=true`).

### Known Limitations
- Live WebRTC calling engine, Telecom `ConnectionService`, and lock-screen incoming call UI are planned for Stage 4.

## [0.2.0] - 2026-12-18
- **Previous version:** `0.1.0`
- **Category:** MINOR
- Added Room database (6 entities), DataStore preferences, repositories, offline deduplicated outbox, persistent WebSocket `ForegroundService` (`dataSync`), `NotificationHelper`, and `BootReceiver`.

## [0.1.0] - 2026-12-18
- **Category:** Initial Setup
- Configured Gradle (`minSdk 29`), Hilt, `lazysodium-android` E2EE crypto layer with `Android Keystore` (`AES-256-GCM`), exact `RelayServer v1.1.0` HTTP/WebSocket models, Retrofit/OkHttp clients, custom adaptive icon, and offline `Vazirmatn` typography.
