# xCall

## English

### Overview
**xCall** is a private, minimal Android voice calling and end-to-end encrypted messaging application built for small groups of family and friends. It connects directly to a self-hosted `RelayServer v1.1.0` instance (`https://kaalk.ir:18443` by default) using persistent WebSockets without relying on FCM or Google Play Push services.

### Current Status
- **Implemented (`v0.5.0` — Stages 1–4):**
  - Bilingual UI (**English default**, **Persian** with full RTL and bundled `Vazirmatn` font).
  - Minimal Dark-first design (**Dark theme default**, Light & System modes) with **6 selectable accent colors**.
  - Minimal welcome screen (no server URL, health check, or technical crypto jargon on onboarding; server configuration and connection test live in Settings).
  - End-to-end encryption exclusively with `lazysodium-android` (`Ed25519`, `X25519`, `BLAKE2b`, `XChaCha20-Poly1305-IETF AEAD`) and `Argon2id` encrypted key backups, protected by an `AES-256-GCM` master key in `Android Keystore`.
  - Complete `RelayServer v1.1.0` REST and WebSocket protocol clients, raw binary `/blobs`, optional SPKI certificate pinning.
  - Local Room database (6 entities), DataStore preferences, offline deduplicated outbox, persistent `ForegroundService` (`dataSync`) with 25s JSON ping and Exponential Backoff reconnect, and `BootReceiver`.
  - Home, E2EE Chat (text, Photo Picker images, SAF files, native `OGG/OPUS` voice recording & preview), Dialer, Voicemail/Missed Calls player (`1x / 1.5x / 2x`), and Settings.
  - **Incoming Message Alerts & Unread Indicators:** High-priority heads-up notifications with sound, vibration, and badge (`POST_NOTIFICATIONS` requested on Android 13+ with a retry card on Home), per-contact unread count badges, bold preview highlighting, unread-first contact sorting, and total unread badge on the **Home** navigation tab. Notifications are automatically suppressed only while actively viewing that sender's chat.
  - **Live WebRTC Voice Calling:** Audio-only WebRTC (`stream-webrtc-android`) using Opus with hardware AEC/NS/AGC, TURN/STUN credentials fetched from `GET turn-credentials`, audio routing (earpiece/speaker/mute/Bluetooth SCO), `CallForegroundService` (`phoneCall|microphone`), notification actions (`Answer`/`Decline`/`Hang up`), full-screen lock-screen `CallActivity`, active call return banner, and post-missed/rejected/busy/offline voicemail prompt.
  - APK size optimization: R8 code & resource shrinking, compressed native libraries (`useLegacyPackaging = true`), excluded unused legacy ABIs (`mips`, `mips64`, `armeabi`, `riscv64`, `loongarch64`), and ABI split builds.

### Multi-Architecture GitHub Releases Automation
The workflow `.github/workflows/release-apk.yml` compiles optimized R8-minified APKs for `arm64-v8a`, `armeabi-v7a`, `x86_64`, and `universal` (`-PenableAbiSplits=true -PenableMinify=true`) and publishes them **directly to GitHub Releases** (zero `actions/upload-artifact` storage used).

- **Trigger:** Runs automatically on every `push` (branches generate `v<version>-build.<run_number>`, SemVer tags like `v0.5.0` create tagged releases) or manually via `Actions → Build Multi-ABI APKs & Publish Release → Run workflow`. Uses the runner's preinstalled Android SDK directly without `setup-android`.
- **Optional Release Signing Secrets:** Add `KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` in `Settings → Secrets and variables → Actions`. Without these secrets, the workflow falls back to debug-signed R8-minified APKs.
- **Recommended download:** `xCall-<version>-Android-arm64-v8a.apk` (smallest APK for modern phones).

### Local Build
```bash
# Multi-ABI optimized debug APKs
./gradlew :app:assembleDebug -PenableAbiSplits=true -PenableMinify=true
```

### Known Limitations
- `RelayServer v1.1.0` does not support mid-call SDP renegotiation for ICE restart.
- Software license has not yet been finalized.

---

## فارسی

### معرفی پروژه
**xCall** یک اپلیکیشن اندرویدی مینیمال و خصوصی برای تماس صوتی و پیام‌رسانی رمزنگاری‌شده سرتاسری (ویژه خانواده و دوستان) است که مستقیماً به سرور `RelayServer v1.1.0` (به‌صورت پیش‌فرض `https://kaalk.ir:18443`) متصل می‌شود و بدون هیچ وابستگی به FCM یا سرویس‌های Google Play Push کار می‌کند.

### وضعیت فعلی توسعه
- **پیاده‌سازی‌شده (نسخه `0.5.0` — مراحل ۱ تا ۴):**
  - رابط کاربری دوزبانه (**انگلیسی پیش‌فرض**، **فارسی** با RTL کامل و فونت آفلاین `Vazirmatn`).
  - طراحی مینیمال با **تم تیره پیش‌فرض**، تم روشن و سیستم، و قابلیت **انتخاب رنگ تاکیدی (۶ رنگ)**.
  - صفحه شروع ساده و مینیمال بدون اصطلاحات فنی (تنظیمات آدرس سرور رله و بررسی اتصال به بخش تنظیمات منتقل شده‌اند).
  - رمزنگاری سرتاسری انحصاری با `lazysodium-android` (`Ed25519`, `X25519`, `BLAKE2b`, `XChaCha20-Poly1305-IETF`) و نگهداری کلیدها در `Android Keystore`.
  - دیتابیس محلی Room، صف ارسال آفلاین، سرویس پس‌زمینه پایدار با اتصال مجدد خودکار و `BootReceiver`.
  - **اعلان‌های پیام جدید و نشانگر خوانده‌نشده:** نوتیفیکیشن با صدا، ویبره و بج (`POST_NOTIFICATIONS` در اندروید ۱۳+ به‌صورت خودکار درخواست می‌شود)، نمایش تعداد پیام‌های خوانده‌نشده روی کارت مخاطب، پررنگ شدن نام و پیش‌نمایش پیام، انتقال مخاطب دارای پیام جدید به بالای لیست و بج تعداد کل روی تب **خانه**.
  - **تماس صوتی زنده WebRTC:** موتور صوتی با کدک Opus و حذف اکو/نویز/AGC، دریافت اطلاعات TURN/STUN از سرور، مدیریت مسیر صدا (گوشی/بلندگو/بی‌صدا/بلوتوث)، سرویس پس‌زمینه تماس (`phoneCall|microphone`)، دکمه‌های پاسخ/رد/پایان در اعلان، صفحه تمام‌صفحه تماس روی صفحه قفل، بنر بازگشت به تماس فعال و پیشنهاد ارسال پیام صوتی پس از تماس بی‌پاسخ/ردشده/مشغول/آفلاین.
  - بهینه‌سازی حجم APK: فعال‌سازی R8 و Resource Shrinking، فشرده‌سازی کتابخانه‌های بومی (`useLegacyPackaging = true`)، حذف معماری‌های قدیمی غیرضروری و خروجی مجزا بر اساس معماری.

### انتشار خودکار APK در GitHub Releases
ورک‌فلو `.github/workflows/release-apk.yml` با **هر بار `push`** به‌صورت خودکار اجرا می‌شود، APKهای بهینه‌سازی‌شده را برای `arm64-v8a`، `armeabi-v7a`، `x86_64` و `universal` می‌سازد و **مستقیماً در GitHub Releases** منتشر می‌کند (بدون استفاده از حافظه Artifacts). برای گوشی‌های مدرن دانلود `xCall-<version>-Android-arm64-v8a.apk` کم‌حجم‌ترین گزینه است.
