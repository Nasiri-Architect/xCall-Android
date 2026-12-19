# HamAva (هم‌آوا)

## English

### Overview
HamAva is a private Android voice calling and end-to-end encrypted messaging application built for small groups of family and friends. It connects directly to a self-hosted `RelayServer v1.1.0` instance (`https://kaalk.ir:18443` by default) using persistent WebSockets without relying on FCM or Google Play Push services.

### Current Status
- **Implemented (v0.3.0 — Stages 1–3):**
  - End-to-end encryption exclusively with `lazysodium-android` (`Ed25519`, `X25519`, `BLAKE2b`, `XChaCha20-Poly1305-IETF AEAD`) and `Argon2id` encrypted key backups.
  - Private keys and `auth_token` protected with an `AES-256-GCM` master key in `Android Keystore`.
  - Complete `RelayServer v1.1.0` REST and WebSocket protocol models and Retrofit/OkHttp clients (raw binary `/blobs`, dynamic HTTPS server URL, optional SPKI certificate pinning).
  - Local Room database (6 entities), DataStore preferences, offline deduplicated outbox (`client_msg_id`), persistent `ForegroundService` (`dataSync`) with 25s JSON ping and Exponential Backoff reconnect, and `BootReceiver`.
  - Full Persian RTL Jetpack Compose UI with offline bundled `Vazirmatn` font, custom adaptive icon, Onboarding/Registration, Home (large 5-char code + copy/share + contacts + requests + blocks + recent calls), E2EE Chat (text, Photo Picker images, SAF files, native `OGG/OPUS` voice recording & preview), Dialer, Voicemail/Missed Calls player (`1x / 1.5x / 2x`), and Settings (server URL, audio quality, battery guides, encrypted backup/restore).
- **Planned (Stage 4):**
  - Live WebRTC audio calling engine (`stream-webrtc-android`), Android Telecom `ConnectionService`, full-screen lock-screen incoming call UI, and post-missed/rejected-call voicemail prompt.

### Technology Stack
- **Language & UI:** Kotlin, Jetpack Compose, Material 3 (RTL + `Vazirmatn`)
- **Architecture:** MVVM + Repository Pattern + Hilt DI + Coroutines/Flow
- **Networking:** Retrofit, OkHttp WebSocket, Moshi
- **Database & Preferences:** Room (KSP), DataStore Preferences
- **Cryptography:** `lazysodium-android` (`libsodium`), `Android Keystore` (`AES-256-GCM`)
- **Media:** Native Android `MediaRecorder` (`OGG/OPUS`, API 29+), `MediaPlayer`, Coil
- **Requirements:** Android 10+ (`minSdk = 29`), JDK 21 for builds

### Multi-Architecture GitHub Releases Automation
The workflow `.github/workflows/release-apk.yml` compiles optimized APKs for `arm64-v8a`, `armeabi-v7a`, `x86_64`, and `universal` using `-PenableAbiSplits=true` and publishes them **directly to GitHub Releases** (zero `actions/upload-artifact` storage used).

- **Trigger:** Runs automatically on every `push` (branches generate `v<version>-build.<run_number>`, SemVer tags like `v0.3.0` create tagged releases) or manually via `Actions → Build Multi-ABI APKs & Publish Release → Run workflow`. Uses the runner's preinstalled Android SDK directly without `setup-android`.
- **Optional Release Signing Secrets:** Add `KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` in `Settings → Secrets and variables → Actions`. Without these secrets, the workflow automatically falls back to debug-signed APKs.
- **Output files:** `HamAva-<version>-Android-{arm64-v8a,armeabi-v7a,x86_64,universal}.apk` + `SHA256SUMS.txt`.

### Local Build
```bash
# Single universal debug APK
./gradlew :app:assembleDebug

# Multi-ABI split APKs
./gradlew :app:assembleDebug -PenableAbiSplits=true
```

### Known Limitations
- WebRTC live voice calling (`Stage 4`) is not yet connected to the call UI.
- `RelayServer v1.1.0` does not support mid-call SDP renegotiation for ICE restart.
- Software license has not yet been finalized.

---

## فارسی

### معرفی پروژه
**هم‌آوا** یک اپلیکیشن اندرویدی خصوصی برای تماس صوتی و پیام‌رسانی رمزنگاری‌شده سرتاسری (ویژه گروه کوچک خانواده و دوستان) است که مستقیماً به سرور `RelayServer v1.1.0` (به‌صورت پیش‌فرض `https://kaalk.ir:18443`) متصل می‌شود و بدون هیچ وابستگی به FCM یا سرویس‌های Google Play Push کار می‌کند.

### وضعیت فعلی توسعه
- **پیاده‌سازی‌شده (نسخه `0.3.0` — مراحل ۱ تا ۳):**
  - رمزنگاری سرتاسری انحصاری با `lazysodium-android` (`Ed25519`, `X25519`, `BLAKE2b`, `XChaCha20-Poly1305-IETF`) و بکاپ رمزشده با `Argon2id`.
  - نگهداری امن کلیدهای خصوصی و `auth_token` با کلید اصلی `AES-256-GCM` داخل `Android Keystore`.
  - مدل‌ها و لایه شبکه دقیق منطبق بر `RelayServer v1.1.0` همراه با آپلود/دانلود باینری خام `/blobs` و امکان تغییر آدرس سرور و Pin اختیاری.
  - دیتابیس محلی Room (۶ جدول)، صف آفلاین با `client_msg_id` یکتا، سرویس پس‌زمینه `dataSync` با پینگ ۲۵ ثانیه و اتصال مجدد Exponential Backoff، و `BootReceiver`.
  - رابط کاربری کامل فارسی RTL با فونت آفلاین `Vazirmatn` و آیکون اختصاصی: صفحات ثبت‌نام، خانه (کد ۵ حرفی بزرگ + کپی/اشتراک + مخاطبین + درخواست‌ها + مسدودسازی + تماس‌های اخیر)، چت (متن، تصویر با Photo Picker بدون مجوز، فایل با SAF، ضبط و پخش `OGG/OPUS`)، شماره‌گیر، پیام‌های صوتی و بی‌پاسخ‌ها (`1x / 1.5x / 2x`) و تنظیمات/راهنمای باتری/بکاپ کلیدها.
- **برنامه‌ریزی‌شده (مرحله ۴):**
  - موتور تماس صوتی WebRTC (`stream-webrtc-android`)، `ConnectionService`/Telecom API، صفحه تمام‌صفحه تماس ورودی روی صفحه قفل، و پیشنهاد ارسال پیام صوتی پس از تماس بی‌پاسخ/ردشده.

### انتشار خودکار APK چندمعماری در GitHub Releases
ورک‌فلو `.github/workflows/release-apk.yml` فایل‌های APK را برای معماری‌های `arm64-v8a`، `armeabi-v7a`، `x86_64` و `universal` با `-PenableAbiSplits=true` کامپایل کرده و **مستقیماً در بخش Releases گیت‌هاب منتشر می‌کند** (بدون استفاده از حافظه Artifacts).

- **نحوه اجرا:** به‌صورت خودکار با هر `push` اجرا می‌شود (روی شاخه‌ها با تگ `v<version>-build.<run_number>` و روی تگ‌های SemVer مثل `v0.3.0` با همان تگ منتشر می‌شود) و همچنین از تب `Actions` قابل اجرای دستی است. این ورک‌فلو بدون `setup-android` مستقیماً از Android SDK پیش‌نصب‌شده روی runner استفاده می‌کند.
- **کلیدهای امضای Release (اختیاری):** در بخش `Settings → Secrets and variables → Actions` مقادیر `KEYSTORE_BASE64`، `STORE_PASSWORD` و `KEY_PASSWORD` را تعریف کنید. در صورت نبود این Secretها، ورک‌فلو به‌صورت خودکار APKهای امضاشده با کلید `debug` را تولید و منتشر می‌کند.

### محدودیت‌های شناخته‌شده
- موتور تماس صوتی زنده WebRTC مربوط به مرحله ۴ هنوز متصل نشده است.
- سرور `RelayServer v1.1.0` بازمذاکره SDP میان تماس (ICE restart) را پشتیبانی نمی‌کند.
- مجوز نرم‌افزاری (LICENSE) هنوز نهایی نشده است.
