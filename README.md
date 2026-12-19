# xCall

## English

### Overview
**xCall** is a private, minimal Android voice calling and end-to-end encrypted messaging application built for small groups of family and friends. It connects directly to a self-hosted `RelayServer v1.1.0` instance (`https://kaalk.ir:18443` by default) using persistent WebSockets without relying on FCM or Google Play Push services.

### Current Status
- **Implemented (`v0.4.0` — Stages 1–3):**
  - Bilingual UI (**English default**, **Persian** with full RTL and bundled `Vazirmatn` font).
  - Minimal Dark-first design (**Dark theme default**, Light & System modes) with **6 selectable accent colors**.
  - Minimal welcome screen (no server URL, health check, or technical crypto jargon on onboarding; server configuration and connection test live in Settings).
  - End-to-end encryption exclusively with `lazysodium-android` (`Ed25519`, `X25519`, `BLAKE2b`, `XChaCha20-Poly1305-IETF AEAD`) and `Argon2id` encrypted key backups, protected by an `AES-256-GCM` master key in `Android Keystore`.
  - Complete `RelayServer v1.1.0` REST and WebSocket protocol clients, raw binary `/blobs`, optional SPKI certificate pinning.
  - Local Room database (6 entities), DataStore preferences, offline deduplicated outbox, persistent `ForegroundService` (`dataSync`) with 25s JSON ping and Exponential Backoff reconnect, and `BootReceiver`.
  - Home, E2EE Chat (text, Photo Picker images, SAF files, native `OGG/OPUS` voice recording & preview), Dialer, Voicemail/Missed Calls player (`1x / 1.5x / 2x`), and Settings.
  - APK size optimization: R8 code & resource shrinking, compressed native libraries (`useLegacyPackaging = true`), excluded unused legacy ABIs (`mips`, `mips64`, `armeabi`, `riscv64`, `loongarch64`), and ABI split builds.
- **Planned (Stage 4):**
  - Live WebRTC audio calling engine (`stream-webrtc-android`), Android Telecom `ConnectionService`, full-screen lock-screen incoming call UI, and post-missed/rejected-call voicemail prompt.

### Multi-Architecture GitHub Releases Automation
The workflow `.github/workflows/release-apk.yml` compiles optimized R8-minified APKs for `arm64-v8a`, `armeabi-v7a`, `x86_64`, and `universal` (`-PenableAbiSplits=true -PenableMinify=true`) and publishes them **directly to GitHub Releases** (zero `actions/upload-artifact` storage used).

- **Trigger:** Runs automatically on every `push` (branches generate `v<version>-build.<run_number>`, SemVer tags like `v0.4.0` create tagged releases) or manually via `Actions → Build Multi-ABI APKs & Publish Release → Run workflow`. Uses the runner's preinstalled Android SDK directly without `setup-android`.
- **Optional Release Signing Secrets:** Add `KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` in `Settings → Secrets and variables → Actions`. Without these secrets, the workflow falls back to debug-signed R8-minified APKs.
- **Recommended download:** `xCall-<version>-Android-arm64-v8a.apk` (smallest APK for modern phones).

### Local Build
```bash
# Multi-ABI optimized debug APKs
./gradlew :app:assembleDebug -PenableAbiSplits=true -PenableMinify=true
```

### Known Limitations
- WebRTC live voice calling (`Stage 4`) is not yet connected to the call UI.
- `RelayServer v1.1.0` does not support mid-call SDP renegotiation for ICE restart.
- Software license has not yet been finalized.

---

## فارسی

### معرفی پروژه
**xCall** یک اپلیکیشن اندرویدی مینیمال و خصوصی برای تماس صوتی و پیام‌رسانی رمزنگاری‌شده سرتاسری (ویژه خانواده و دوستان) است که مستقیماً به سرور `RelayServer v1.1.0` (به‌صورت پیش‌فرض `https://kaalk.ir:18443`) متصل می‌شود و بدون هیچ وابستگی به FCM یا سرویس‌های Google Play Push کار می‌کند.

### وضعیت فعلی توسعه
- **پیاده‌سازی‌شده (نسخه `0.4.0` — مراحل ۱ تا ۳):**
  - رابط کاربری دوزبانه (**انگلیسی پیش‌فرض**، **فارسی** با RTL کامل و فونت آفلاین `Vazirmatn`).
  - طراحی مینیمال با **تم تیره پیش‌فرض**، تم روشن و سیستم، و قابلیت **انتخاب رنگ تاکیدی (۶ رنگ)**.
  - صفحه شروع ساده و مینیمال بدون اصطلاحات فنی (تنظیمات آدرس سرور رله و بررسی اتصال به بخش تنظیمات منتقل شده‌اند).
  - رمزنگاری سرتاسری انحصاری با `lazysodium-android` (`Ed25519`, `X25519`, `BLAKE2b`, `XChaCha20-Poly1305-IETF`) و نگهداری کلیدها در `Android Keystore`.
  - دیتابیس محلی Room، صف ارسال آفلاین، سرویس پس‌زمینه پایدار با اتصال مجدد خودکار و `BootReceiver`.
  - بهینه‌سازی حجم APK: فعال‌سازی R8 و Resource Shrinking، فشرده‌سازی کتابخانه‌های بومی (`useLegacyPackaging = true`)، حذف معماری‌های قدیمی غیرضروری و خروجی مجزا بر اساس معماری.
- **برنامه‌ریزی‌شده (مرحله ۴):**
  - موتور تماس صوتی زنده WebRTC، صفحه تمام‌صفحه تماس ورودی روی صفحه قفل و پیام صوتی پس از تماس بی‌پاسخ/ردشده.

### انتشار خودکار APK در GitHub Releases
ورک‌فلو `.github/workflows/release-apk.yml` با **هر بار `push`** به‌صورت خودکار اجرا می‌شود، APKهای بهینه‌سازی‌شده را برای `arm64-v8a`، `armeabi-v7a`، `x86_64` و `universal` می‌سازد و **مستقیماً در GitHub Releases** منتشر می‌کند (بدون استفاده از حافظه Artifacts). برای گوشی‌های مدرن دانلود `xCall-<version>-Android-arm64-v8a.apk` کم‌حجم‌ترین گزینه است.
