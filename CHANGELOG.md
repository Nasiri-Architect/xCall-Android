# Changelog

All notable changes to **xCall** are documented in this file.

## [0.5.0] - 2026-12-18
- **Previous version:** `0.4.0`
- **Category:** MINOR (Incoming Message Alerts & Live WebRTC Voice Calling)

### Added
- **Incoming Message Alerts & Unread Indicators:**
  - High-priority heads-up notification channel (`xcall_messages_v2`) with sound, vibration, badge count, and localized EN/FA previews.
  - Runtime `POST_NOTIFICATIONS` permission request on Android 13+ when entering Home, plus an inline prompt card to re-enable notifications if denied.
  - Active chat tracking (`activeChatPeer`) so notifications are suppressed only while actively viewing that sender's conversation and automatically cleared when opened.
  - Visual unread indicators on `HomeScreen`: accent border, tinted card, bold name and preview, circular unread count badge, unread-first sorting, and total unread badge on the **Home** tab (`NavigationBar` and `NavigationRail`).
- **Live Voice Calling (Stage 4):**
  - Audio-only WebRTC engine (`WebRtcAudioClient`) powered by `stream-webrtc-android` with Opus bitrate tuning, hardware AEC/NS/AGC, `GET turn-credentials` integration (with STUN fallback), and remote ICE candidate buffering.
  - Exact `RelayServer v1.1.0` signaling orchestration (`CallSessionManager`) with outgoing ring timeout, busy rejection, call history logging, and live duration timer.
  - `CallAudioManager` for `MODE_IN_COMMUNICATION`, audio focus, speaker/earpiece/Bluetooth SCO routing, mic mute, and incoming ringtone/vibration.
  - `CallForegroundService` (`phoneCall|microphone`), `CallActionReceiver` (`Answer` / `Decline` / `Hang up` notification actions), lock-screen-capable `CallActivity`, minimal obsidian-dark bilingual `CallScreen`, post-missed/rejected/busy/offline voice message prompt, and clickable **Active Call Banner** inside navigation.

### Changed
- Wired `onInitiateCall` directly to live WebRTC calling with runtime `RECORD_AUDIO` permission handling, removing the Stage 4 placeholder dialog.
- Updated `NotificationHelper` channels and strings to respect user language (`EN` / `FA`).

### Known Limitations
- `RelayServer v1.1.0` does not support mid-call SDP renegotiation for ICE restart.

## [0.4.0] - 2026-12-18
- **Previous version:** `0.3.0`
- **Category:** MINOR (Branding, Bilingual UI, Customization & APK Optimization)

### Added
- Renamed app everywhere visible (Android launcher, metadata, Gradle project name, notifications, UI copy, GitHub Release artifacts) from **HamAva (هم‌آوا)** to **xCall**.
- Bilingual UI support with **English as default** and **Persian** (automatic LTR/RTL switching, `SansSerif` / `Vazirmatn` typography, localized digits and timestamps).
- Theme customization: **Dark theme default**, Light & System modes, and **6 selectable accent colors** (`Teal`, `Blue`, `Emerald`, `Violet`, `Coral`, `Amber`).
- Minimal welcome screen: removed server URL field, connection health check, `libsodium`, and technical jargon; moved server configuration and connection check into **Settings**.
- APK size optimizations: enabled R8 code shrinking and resource shrinking (`release` always on, opt-in `-PenableMinify=true` for CI debug fallback), enabled compressed native libraries (`useLegacyPackaging = true`), excluded unused legacy ABIs (`mips`, `mips64`, `armeabi`, `riscv64`, `loongarch64`), and updated CI output naming to `xCall-<version>-Android-<arch>.apk`.

### Changed
- Simplified user-facing copy across Onboarding, Chat, and Settings to focus on privacy reassurance without exposing internal cryptography/protocol names.

### Known Limitations
- Live WebRTC calling engine, Telecom `ConnectionService`, and lock-screen incoming call UI remain planned for Stage 4.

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
