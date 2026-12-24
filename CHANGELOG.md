# Changelog

All notable changes to **xMessenger** are documented in this file.

## [0.11.0] - 2026-12-24
- **Previous version:** `0.10.5`
- **Category:** MINOR (6-Character `XXX-XXX` User IDs With Legacy 5-Character Compatibility)

### Added
- **6-Character `XXX-XXX` User Codes:** Updated `UserCode` to validate, normalize, and format 6-character IDs as `XXX-XXX` (e.g., `R9T-4W7`) while keeping full backward compatibility with existing 5-character accounts.
- Added `UserCodeVisualTransformation` so 6-character entries in the **Dialer** and **Add Contact** dialog display cleanly as `XXX-XXX` without cursor jumps or mutating canonical storage.

### Changed
- Normalized incoming server/backup user codes (`IdentityRepository`, `ContactsRepository`) and formatted displayed/copied/shared codes across `HomeScreen`, `ContactEntity.displayName`, `ChatScreen`, `CallScreen`, `SettingsScreen`, `HamAvaNavHost`, and `RelayWebSocketManager`.
- Updated English and Persian hints, error messages, and `aboutBody` version text to `0.11.0` / `۰.۱۱.۰`.
- Expanded `ContactRequestFallbackTest` with 6-character `XXX-XXX` normalization, validation, and legacy 5-character tests; updated `ProfileAvatarMigrationTest`.
- Bumped `versionCode = 18`, `versionName = "0.11.0"`.

## [0.10.5] - 2026-12-24
- **Previous version:** `0.10.4`
- **Category:** PATCH (Pre-Acceptance Request Name/Bio With Status-Agnostic Fallback for Legacy RelayServer)

### Changed
- Restored sending optional `sender_name` (max 120 chars) and `sender_bio` (max 200 chars) on `POST /contacts/request` so upgraded `RelayServer` instances can display the requester's identity before accepting.
- Made the compatibility fallback status-agnostic (`invalid_json`, `unknown_field`, `invalid_body`, `bad_request`, or empty `400`/`422`) so un-updated `RelayServer v1.1.0` instances still succeed automatically with `{"code":"..."}` without surfacing `Error (invalid_json)`.
- Expanded `ContactRequestFallbackTest` to cover both upgraded servers and legacy `422 invalid_json` fallback.
- Bumped `versionCode = 17`, `versionName = "0.10.5"`.

## [0.10.4] - 2026-12-24
- **Previous version:** `0.10.3`
- **Category:** MINOR (Code-Only Contact Requests, Android 10 SAF Image Picker Without Play Services, Multi-Select Messages in Chats/Groups/Channels)

### Fixed
- **Contact Request `invalid_json` Permanently Fixed:** `ContactsRepository.sendContactRequest` now always sends strictly `{"code":"..."}` to `POST /contacts/request` so `RelayServer v1.1.0` never rejects requests with `invalid_json` when a user has set a name or bio (regardless of HTTP status code). Profile name, bio, and avatar continue syncing via E2EE `ACTION_PROFILE_SHARE` right after acceptance. Added localized `invalid_json` messages in English and Persian.
- **Android 10 / No-Google-Play-Services Media Picking:** Replaced all `ActivityResultContracts.PickVisualMedia()` usages (profile avatar pickers on Home and Settings, photo sending in direct chats/groups/channels, and story photo picking) with the OS-native zero-permission `ActivityResultContracts.OpenDocument()` (`arrayOf("image/*")`), eliminating Google Play Services Photo Picker errors on older Android versions. Added an `openInputStream` + `ByteBuffer` decoding fallback in `AvatarStorageHelper.saveAvatarFromUri` for Android 10 `DocumentsUI` URIs.

### Added
- **Multi-Select Messages (Direct Chats, Groups & Channels):** Long-press any message (or tap **Select** in its menu) to enter batch selection mode with row highlights, checkmarks, `BackHandler` exit, contextual selection `TopAppBar`, **Select all**, **Copy** (joins selected text messages cleanly), and **Delete** (offering **Delete for me** and **Delete for everyone** when all selected messages are outgoing).

### Changed
- Updated `ContactRequestFallbackTest` and `ProfileAvatarMigrationTest`.
- Bumped `versionCode = 16`, `versionName = "0.10.4"`.

## [0.10.3] - 2026-12-22
- **Previous version:** `0.10.2`
- **Category:** PATCH (Fix `invalid_json` Error When Sending Contact Requests With Profile Name/Bio Set)

### Fixed
- **Contact Request `invalid_json` Fallback:** When sending a contact request with a configured profile name or bio, `RelayServer v1.1.0` strictly rejects optional `sender_name`/`sender_bio` JSON fields with HTTP `400 invalid_json`. `ContactsRepository.sendContactRequest` now automatically retries with the code-only payload (`{"code":"..."}`) when encountering HTTP 400 strict-JSON errors, while preserving E2EE `ACTION_PROFILE_SHARE` syncing immediately after acceptance and keeping compatibility with future server versions that accept those fields.
- Added a clear `invalid_json` message mapping in `FormatUtils.formatErrorFa`.
- Added regression tests covering Moshi null-omission and `ContactsRepository.sendContactRequest` fallback behavior.
- Bumped `versionCode = 15`, `versionName = "0.10.3"`.

## [0.10.2] - 2026-12-21
- **Previous version:** `0.10.1`
- **Category:** PATCH (First & Last Name Initials in Stories/Avatars & Default Saved Contact Names)

### Changed
- **Initials from First & Last Name:** Added `FormatUtils.extractInitials` and wired it into `StoriesBar` (both for the current user's own story bubble and contacts' story bubbles), `UserAvatar`, and `CallScreen`. Instead of the first two characters of a user's code, monograms now show the first letter of the first name and the first letter of the last name (with a ZWNJ separator for Arabic/Persian letters so they remain distinct and do not form a connected ligature). Falls back to single-word prefix or code prefix when no full name is set.
- **Profile Photos in Stories Bar:** When no photo story preview exists, `StoriesBar` shows the user's or contact's profile photo before falling back to initials.
- **Default Saved Contact Name:** `ContactsRepository.updateRemoteProfile` now defaults a contact's `localAlias` to the peer's self-set profile name when `localAlias` is blank (including when accepting a contact request), without overwriting user-customized aliases on subsequent profile updates. `RenameContactDialog` also pre-fills with `localAlias` or falls back to `remoteName`.
- Added unit tests for `FormatUtils.extractInitials` and updated version assertions in `ProfileAvatarMigrationTest`.
- Bumped `versionCode = 14`, `versionName = "0.10.2"`.

## [0.10.1] - 2026-12-21
- **Previous version:** `0.10.0`
- **Category:** PATCH (Restore Original Theme & Launcher Icon Colors)

### Changed
- Restored the original obsidian dark (`#0A0F12`) / crisp light (`#F6F8FA`) color palette in `Color.kt` and reverted the adaptive launcher icon colors (`ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `values/colors.xml`).
- Bumped `versionCode = 13`, `versionName = "0.10.1"`.

## [0.10.0] - 2026-12-21
- **Previous version:** `0.9.0`
- **Category:** MINOR (Inline Home Profile Editing, Removal of Blank Service Notification, Monochrome SVG Notification Icon & Call Quality Upgrade)

### Added
- **In-Place Profile Editing on Home:** Upgraded `MyIdentityCodeCard` to display the user's avatar and full name prominently with an inline `EditProfileDialog` (photo picker/remove, first name, last name, bio) without navigating to Settings.
- **Monochrome Vector Notification Icon:** Added `ic_stat_xmessenger.xml` and routed all app notifications through it.

### Changed
- **Eliminated Blank Persistent Notification:** Stopped calling `startForeground(...)` in `RelayConnectionService`, deleted legacy foreground channels, and cancelled the empty service notification ID so notifications appear only for incoming messages, calls, or contact requests.
- **Higher Call Quality Defaults:** Upgraded `AudioQualityPreset` (`24/40/64/96 kbps`), `VideoQualityPreset` (`480p 900kbps`, `720p 2.5Mbps`, `1080p 4.5Mbps`), `minBitrateBps`, `MAINTAIN_RESOLUTION`, and Opus SDP tuning (`maxplaybackrate=48000`, `useinbandfec=1`, `usedtx=1`, `stereo=0`).
- Bumped `versionCode = 12`, `versionName = "0.10.0"`.

## [0.9.0] - 2026-12-21
- **Previous version:** `0.8.1`
- **Category:** MINOR (Encrypted Profile Photos / Avatars)

### Added
- Added `AvatarStorageHelper` (`ImageDecoder` 256×256 center-cropped EXIF-stripping JPEG storage under `filesDir/avatars/`).
- Upgraded Room database to `version = 4` with `MIGRATION_3_4` adding `remote_avatar_path` to `contacts` and `sender_avatar_path` to `contact_requests`.
- Synced encrypted profile avatars over `/blobs` and `ACTION_PROFILE_SHARE` (including avatar removal) and persisted own avatar in `.xmbak` backups.
- Added reusable `UserAvatar` composable and `FullScreenAvatarDialog`, wired across Home, Chat, Settings, and Requests.
- Added `ProfileAvatarMigrationTest`.
- Bumped `versionCode = 11`, `versionName = "0.9.0"`.

## [0.8.1] - 2026-12-21
- **Previous version:** `0.8.0`
- **Category:** PATCH (Startup VerifyError Fix)

### Fixed
- Converted `AppStrings` from a large Kotlin `data class` to an `interface` implemented by `EnglishStrings` and `PersianStrings` to resolve the ART/DEX `<clinit>` `VerifyError` on launch.
- Bumped `versionCode = 10`, `versionName = "0.8.1"`.

## [0.8.0] - 2026-12-21
- **Previous version:** `0.7.1`
- **Category:** MINOR (User Profile & Contact Request Metadata, 250 MB Streaming Media, In-App Audio/Image Player, Binary Encrypted Backups `.xmbak`, Hold-to-Record Voice Gestures)

### Added
- **Editable User Profile & Contact Request Details:**
  - Added a **My Profile** section in Settings (`First name`, `Last name`, `About / Bio`) persisted in `AppPreferences`.
  - Automatically sends optional `sender_name` and `sender_bio` with outgoing contact requests and displays them on incoming request cards and contact rows (`localAlias` overrides `remoteName`, which falls back to `code`).
  - Added E2EE `ACTION_PROFILE_SHARE` envelopes so accepted peers sync updated names and bios automatically after acceptance and whenever a user saves their profile.
  - Upgraded Room database to `version = 3` with non-destructive `MIGRATION_2_3`.
- **250 MB Streaming File Transfers:**
  - Raised `MAX_BLOB_PLAINTEXT_BYTES` from `20 MB` to `250 MB`.
  - Added streaming disk-to-disk encryption/decryption (`encryptBlobFile` / `decryptBlobFile` using 4 MB `"XMB1"` chunks above 16 MB, keeping full backward compatibility with legacy single-shot blobs) and streaming `FileInputStream` uploads with throttled progress updates via a dedicated `@Named("blob") OkHttpClient` (300 s read/write timeouts).
- **In-App Music/Audio Playback & Reliable Image Display:**
  - Added `MediaStorageHelper.isImageMedia` and `isAudioMedia` with filename extension fallbacks when MIME type is missing or `application/octet-stream`.
  - Added inline **Music/Audio Player Cards** inside direct chats and groups with Play/Pause/Download, seek `Slider`, elapsed/total timer, speed toggle (`1x`/`1.5x`/`2x`), and `MoreVert` action menu.
  - Updated `VoicePlayerController` audio attributes to `CONTENT_TYPE_MUSIC` for smooth music playback.
  - Routed image attachments through `isImageMedia` for inline preview, auto-download, full-screen viewer, and Media Manager categorization.
- **Encrypted Binary Account Backup (`.xmbak` v2):**
  - Replaced plaintext readable JSON exports with binary `"XMBK"` v2 files (`Argon2id` + `XChaCha20-Poly1305-IETF` AEAD bound to the full header, including profile fields).
  - Removed plaintext backup clipboard copy and added direct `.xmbak` file save and share actions.
  - Restoring remains backward-compatible with legacy v1 `.json` backups.
- **WhatsApp/Telegram-Style Voice Recording Gestures:**
  - Added `HoldToRecordMicButton` and `VoiceRecordingStatusBar` in both direct chats and groups: **Hold** to record, **Release** (`>= 400 ms`) to stop & send immediately, **Slide physically LEFT** toward the Trash icon to cancel (preserved correctly even in RTL Persian mode), and **Slide UP** to lock hands-free recording.

### Changed
- Bumped `versionCode = 9`, `versionName = "0.8.0"`.

### Known Limitations
- Pre-acceptance display of `sender_name` and `sender_bio` on incoming contact requests requires `RelayServer` to persist and forward those optional fields (`POST /contacts/request`, `GET /contacts/requests`, and WS `contact_request`); older `RelayServer v1.1.0` ignores unknown fields gracefully while post-acceptance E2EE profile sync works automatically.

## [0.7.1] - 2026-12-19
- **Previous version:** `0.7.0`
- **Category:** PATCH (Initial Permission Prompt, Silent Background Notification & Reliable File Opening/Menu)

### Fixed
- **Initial Runtime Permissions on First Launch:** Automatically requests `RECORD_AUDIO`, `CAMERA`, and (on Android 13+) `POST_NOTIFICATIONS` once on first app launch via a persisted DataStore flag (`initialPermissionsRequested`). Broad storage permissions are intentionally omitted because media picking and saving use Android's zero-permission Photo Picker, Storage Access Framework, and `MediaStore` (Google Play policy compliant on Android 10+).
- **Removed `"xMessenger is connected"` Notification:** Migrated the background relay service channel from legacy `hamava_relay_service` (`IMPORTANCE_LOW`, deleted automatically on startup) to a silent `IMPORTANCE_MIN` channel (`xmessenger_bg_silent_v2`) with `VISIBILITY_SECRET` and `FOREGROUND_SERVICE_DEFERRED`, and removed WebSocket state updates that showed `"Connected"` / `"Connecting..."` / `"Offline"`. Notifications now alert users only for incoming messages, incoming/missed calls, and contact requests.
- **File Opening & Action Menu:**
  - Tapping a non-image file in direct chats or groups now immediately downloads (if missing) and opens it instead of doing nothing or just opening the menu.
  - Added MIME-type inference from filename extension (`MimeTypeMap`), cached copy with the original filename/extension under `cacheDir/shared_open`, `ClipData` + `FLAG_GRANT_READ_URI_PERMISSION` on the chooser Intent, automatic `"*/*"` chooser fallback (`Open with...`) when no default app handles the file type, and explicit error snackbars instead of silently swallowing failures.
  - Added a visible `MoreVert` menu button on file bubbles (`Open / View`, `Open with...`, `Share`, `Save to device`, `Download`, `Edit`, `Delete completely`).

### Changed
- Bumped `versionCode = 8`, `versionName = "0.7.1"`.

## [0.7.0] - 2026-12-19
- **Previous version:** `0.6.0`
- **Category:** MINOR (Live WebRTC Video Calling, Quality Presets & Mid-Call Voice-to-Video Upgrade)

### Added
- **Live WebRTC Video Calling:** Extended `WebRtcAudioClient` and `CallSessionManager` with hardware-accelerated `DefaultVideoEncoderFactory` / `DefaultVideoDecoderFactory`, shared `EglBase`, front-preferred `Camera2Enumerator` (with `Camera1Enumerator` fallback), camera on/off toggle (stops/starts capturer cleanly), and live front/back camera switching.
- **3 Video Quality Presets in Settings:** Added `VideoQualityPreset` (`LOW`: `640×480 @ 24fps`, `600 kbps`; `MEDIUM` default: `1280×720 @ 30fps`, `1.5 Mbps`; `HIGH`: `1920×1080 @ 30fps`, `3.0 Mbps`) persisted in DataStore and selectable in Settings.
- **Glare-Free Mid-Call Voice → Video Upgrade:** Negotiates a reliable ordered DTLS-encrypted WebRTC DataChannel (`xmessenger_ctrl`) on every call to exchange `video_upgrade_request`, `video_upgrade_accept`, `video_upgrade_decline`, `reneg_offer`, `reneg_answer`, and `camera_state` messages with zero `RelayServer v1.1.0` changes required.
- **Video Call Interface & Permissions:**
  - Updated `CallScreen` with full-screen remote `SurfaceViewRenderer`, gradient readability scrims, mirrored rounded-corner local PiP preview (`setZOrderMediaOverlay(true)`, tap to flip camera), remote camera-off fallback overlay, incoming mid-call video upgrade banner, waiting chip, and video control bar.
  - Updated `CallActivity` and `MainActivity` to handle runtime `CAMERA` + `RECORD_AUDIO` permissions.
  - Updated `CallForegroundService` (`phoneCall|microphone|camera`) and `NotificationHelper` for incoming/active video call notifications.
  - Added Video Call buttons in `ChatScreen` TopAppBar, `DialerScreen` action row and contact rows, and `HomeScreen` contact overflow menu.

### Changed
- Bumped `versionCode = 7`, `versionName = "0.7.0"`.
- Removed unused `org.gradle.toolchains.foojay-resolver-convention` plugin from `settings.gradle.kts` to fix GitHub Actions Gradle 9.3.1 builds.

### Known Limitations
- `RelayServer v1.1.0` does not yet provide native `call:renegotiate` or ICE restart signaling across Wi-Fi ↔ cellular handoffs (mid-call voice-to-video upgrade uses the active peer DataChannel instead).

## [0.6.0] - 2026-12-19
- **Previous version:** `0.5.0`
- **Category:** MINOR (xMessenger Rebrand, Custom Icon, Groups, Channels, Stories, Donut Upload Progress & Media Management)

### Added
- **Groups & Broadcast Channels:** Create E2EE two-way **Groups** and one-way owner **Channels**, invite/add members, send text/photos/files/voice notes, edit/delete messages, and delete groups completely (`SocialRepository`, `GroupViewModel`, `GroupChatScreen`). Rides cleanly on existing `RelayServer v1.1.0` E2EE envelopes.
- **24-Hour Ephemeral Stories:** Post text stories (5 background colors) and photo stories (zero-permission Photo Picker), view in the Home `StoriesBar` with unviewed ring indicators, open the full-screen `StoryViewerDialog` (progress bars, tap left/right, save photo, delete, reply), and auto-purge expired stories.
- **Telegram/WhatsApp-Style Donut Upload Progress:** Streaming chunked upload progress in `BlobTransferClient` (`onProgress`) paired with immediate optimistic chat bubbles and animated `DonutUploadProgressOverlay` / `DonutUploadMiniProgress` rings showing `0%–100%`.
- **Media Manager, Edit & Zero-Trace Delete:**
  - Zero-permission `MediaStore` export (`Pictures/xMessenger`, `Music/xMessenger`, `Downloads/xMessenger`) via `MediaStorageHelper`.
  - External file opening via `FileProvider` (`res/xml/file_paths.xml`).
  - Best-effort secure zero-overwrite + `fsync` local file wiping before delete (`deleteMessageCompletely` for me or E2EE `ACTION_DELETE` for everyone).
  - Outgoing message editing (`ACTION_EDIT`) with italic `Edited` indicator.
  - Full-screen zoomable `FullScreenImageViewerDialog` and tabbed `MediaManagerSheet` (`Photos` / `Voice` / `Files`) in both direct chats and groups.
- **Room Database v2:** Added `groups`, `group_messages`, `stories`, and `is_edited`/`edited_at` columns with non-destructive `MIGRATION_1_2`.

### Changed
- Renamed application everywhere visible from **xCall** to **xMessenger** (launcher label, metadata, Gradle root project name, notifications, UI strings, backup filename, GitHub Releases workflow).
- Replaced adaptive launcher icon, legacy mipmap PNG icons (`mdpi`–`xxxhdpi`), and onboarding logo with the exact user-provided vector `<path>`.
- Bumped `versionCode = 6`, `versionName = "0.6.0"`.

### Known Limitations
- Multi-member group and photo-story media fan out one encrypted blob per recipient over `RelayServer v1.1.0` with zero server modifications required.
- `RelayServer v1.1.0` does not support mid-call SDP renegotiation for ICE restart.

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
