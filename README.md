# xMessenger

## English

### Overview
**xMessenger** is a private, minimal Android voice calling and end-to-end encrypted messaging application built for small groups of family and friends. It connects directly to a self-hosted `RelayServer v1.1.0` instance (`https://kaalk.ir:18443` by default) using persistent WebSockets without relying on FCM or Google Play Push services.

### Current Status
- **Implemented (`v0.8.0`):**
  - Renamed everywhere to **xMessenger** with a custom vector adaptive launcher icon and legacy mipmap icons across all densities.
  - Prompts once on initial launch for **Microphone**, **Camera**, and **Notifications** (Android 13+). Storage uses zero-permission **Photo Picker / SAF / MediaStore** (no broad storage permission needed on Android 10+).
  - Silent background delivery (`IMPORTANCE_MIN`, no `"xMessenger is connected"` notification banner); alerts appear only for incoming messages, calls/missed calls, and contact requests.
  - Bilingual UI (**English default**, **Persian** with full RTL and bundled `Vazirmatn` font).
  - Minimal Dark-first design (**Dark theme default**, Light & System modes) with **6 selectable accent colors**.
  - **Editable User Profile & Contact Request Metadata:** Configure **First name**, **Last name**, and **Bio** in Settings; attached optionally to outgoing contact requests and synced via E2EE `ACTION_PROFILE_SHARE` envelopes after acceptance.
  - End-to-end encryption exclusively with `lazysodium-android` (`Ed25519`, `X25519`, `BLAKE2b`, `XChaCha20-Poly1305-IETF AEAD`) and binary **`.xmbak` v2** `Argon2id`-encrypted account backups (backward-compatible with legacy `.json` backups), protected by an `AES-256-GCM` master key in `Android Keystore`.
  - Complete `RelayServer v1.1.0` REST and WebSocket protocol clients, streaming raw binary `/blobs` up to **250 MB** (4 MB `"XMB1"` chunked E2EE streaming), optional SPKI certificate pinning.
  - Local Room database (`version = 3` with non-destructive `MIGRATION_1_2` and `MIGRATION_2_3`), DataStore preferences, offline deduplicated outbox, persistent `ForegroundService` (`dataSync`), and `BootReceiver`.
  - **Groups & Broadcast Channels:** Create E2EE multi-member **Groups** (two-way chat) and **Channels** (one-way owner broadcast), add members, send text/images/files/voice notes, edit/delete messages, and delete groups completely. Built cleanly via E2EE peer-to-peer control envelopes over existing `RelayServer v1.1.0` frames (no server changes required).
  - **24-Hour Ephemeral Stories:** Post text stories (5 color presets) and photo stories (zero-permission Photo Picker), view in a horizontal ring bar on Home, and open the full-screen Story Viewer with segmented progress bars, tap navigation, save photo, delete story, and direct reply. Expired stories are automatically wiped.
  - **Telegram/WhatsApp-Style Donut Upload Progress & Hold-to-Record Voice:** Animated circular donut upload rings (`0%–100%`) plus hold-to-record mic gestures (**release** to send, **slide left** to cancel even in RTL, **slide up** to lock hands-free).
  - **In-App Music/Audio Player, Image Viewer, Media Manager & Zero-Trace Delete:** Inline music/audio player cards (`Play/Pause`, seek bar, timer, `1x/1.5x/2x`), in-app image display with extension fallback, MIME inference and `"*/*"` **Open with...** chooser fallback, `MoreVert` file menu, zero-permission `MediaStore` export, **Edit** outgoing messages, and **Delete completely** with zero-overwrite wiping. Dedicated tabbed **Shared Media** sheet (`Photos` / `Voice & Audio` / `Files`) inside chats and groups.
  - **Live WebRTC Voice & Video Calling:** High-priority heads-up notifications, unread badges on contacts/groups/Home tab, full WebRTC **voice & video calling** (`stream-webrtc-android`) with Opus audio, hardware-accelerated video codecs, **3 quality presets** in Settings (`Low 480p`, `Medium 720p`, `High 1080p`), camera toggle, front/back camera switch, auto-speakerphone routing, and **glare-free mid-call Voice → Video upgrade** over a DTLS-encrypted WebRTC DataChannel (`xmessenger_ctrl`) with zero server changes required.
  - APK size optimization: R8 code & resource shrinking, compressed native libraries (`useLegacyPackaging = true`), excluded unused legacy ABIs, and ABI split builds.

### Multi-Architecture GitHub Releases Automation
The workflow `.github/workflows/release-apk.yml` compiles optimized R8-minified APKs for `arm64-v8a`, `armeabi-v7a`, `x86_64`, and `universal` (`-PenableAbiSplits=true -PenableMinify=true`) and publishes them **directly to GitHub Releases** (zero `actions/upload-artifact` storage used).

- **Trigger:** Runs automatically on every `push` or manually via `Actions → Build Multi-ABI APKs & Publish Release → Run workflow`.
- **Recommended download:** `xMessenger-<version>-Android-arm64-v8a.apk` (smallest APK for modern phones).

### Local Build
```bash
# Multi-ABI optimized debug APKs
./gradlew :app:assembleDebug -PenableAbiSplits=true -PenableMinify=true
```

### Known Limitations
- Groups, Channels, and Stories deliver fan-out E2EE envelopes per recipient via `RelayServer v1.1.0` without changing the server (ideal for small trusted circles of family and friends).
- `RelayServer v1.1.0` does not support mid-call SDP renegotiation for ICE restart.
- Software license has not yet been finalized.

---

## فارسی

### معرفی پروژه
**xMessenger** یک اپلیکیشن اندرویدی مینیمال و خصوصی برای تماس صوتی، چت رمزنگاری‌شده سرتاسری، گروه‌ها، کانال‌ها و استوری است که مستقیماً به سرور `RelayServer v1.1.0` (به‌صورت پیش‌فرض `https://kaalk.ir:18443`) متصل می‌شود و بدون هیچ وابستگی به FCM یا سرویس‌های Google Play Push کار می‌کند.

### وضعیت فعلی توسعه
- **پیاده‌سازی‌شده (نسخه `0.8.0`):**
  - تغییر نام کامل برنامه به **xMessenger** و جایگزینی آیکون اختصاصی در تمام بخش‌های برنامه، آیکون تطبیقی و لانچر اندروید.
  - درخواست یک‌باره دسترسی‌های **میکروفون**، **دوربین** و **اعلان‌ها** (اندروید ۱۳ به بالا) در اولین اجرا؛ دسترسی به فایل‌ها و ذخیره در حافظه بدون نیاز به مجوز Storage (از طریق `Photo Picker` / `SAF` / `MediaStore`) انجام می‌شود.
  - حذف اعلان دائمی «xMessenger is connected»؛ اعلان‌ها فقط برای پیام جدید، تماس ورودی/بی‌پاسخ و درخواست مخاطب نمایش داده می‌شوند.
  - رابط کاربری دوزبانه (**انگلیسی پیش‌فرض**، **فارسی** با RTL کامل و فونت آفلاین `Vazirmatn`)، **تم تیره پیش‌فرض**، تم روشن و سیستم، و ۶ رنگ تاکیدی.
  - **پروفایل کاربری و نمایش مشخصات در درخواست مخاطب:** امکان ثبت **نام**، **نام خانوادگی** و **بیو** در تنظیمات، ارسال اختیاری همراه درخواست دوستی و همگام‌سازی خودکار سرتاسری رمزنگاری‌شده پس از تایید مخاطب.
  - رمزنگاری سرتاسری انحصاری با `lazysodium-android` (`Ed25519`, `X25519`, `BLAKE2b`, `XChaCha20-Poly1305-IETF`)، نگهداری کلیدها در `Android Keystore` و **بکاپ باینری کاملاً رمزگذاری‌شده (`.xmbak` v2)** با `Argon2id` (پشتیبان از بازیابی بکاپ‌های قدیمی `.json`).
  - **ارسال فایل تا ۲۵۰ مگابایت** به‌صورت جریانی و رمزگذاری تکه‌تکه (`XMB1` ۴ مگابایتی) بدون پر کردن حافظه رم.
  - **گروه‌ها و کانال‌ها:** ساخت گروه رمزنگاری‌شده (دوطرفه) و کانال (انتشار یک‌طرفه توسط سازنده)، افزودن اعضا، ارسال متن/عکس/فایل/ویس و حذف کامل گروه بدون هیچ تغییری در سرور `RelayServer v1.1.0`.
  - **استوری ۲۴ ساعته:** انتشار استوری متنی (۵ رنگ پس‌زمینه) و تصویری، نوار استوری روی صفحه خانه، نمایشگر تمام‌صفحه با نوار پیشرفت، ذخیره عکس، حذف استوری و پاسخ مستقیم به ارسال‌کننده. استوری‌های منقضی‌شده به‌صورت خودکار پاک می‌شوند.
  - **نمودار دوناتی درصد آپلود و ضبط صوت لمسی:** نمایش درصد آپلود زنده روی حباب چت + ژست واتس‌اپی/تلگرامی ضبط صدا (**نگه‌داشتن** برای ضبط، **رها کردن** برای ارسال، **کشیدن به چپ** برای لغو حتی در حالت فارسی RTL و **کشیدن به بالا** برای قفل ضبط).
  - **پخش داخلی فایل‌های صوتی و نمایش داخلی تصاویر:** کارت پخش موسیقی داخلی (پخش/توقف، اسلایدر زمان، سرعت `1x/1.5x/2x`)، نمایشگر تمام‌صفحه تصاویر با تشخیص پسوند، منوی سه‌نقطه فایل‌ها، گزینه **باز کردن با برنامه دیگر...**، ذخیره با `MediaStore`، ویرایش پیام و حذف کامل با بازنویسی صفر.
  - **تماس صوتی و تصویری زنده WebRTC:** اعلان پیام جدید، بج خوانده‌نشده، تماس صوتی و **تصویری** زنده با کدک‌های سخت‌افزاری، **۳ سطح کیفیت** در تنظیمات (`۴۸۰p` / `۷۲۰p` / `۱۰۸۰p`)، قطع/وصل دوربین، چرخش دوربین جلو/عقب، فعال‌سازی خودکار بلندگو و **تبدیل تماس صوتی فعال به تصویری** روی کانال رمزنگاری‌شده WebRTC بدون نیاز به تغییر سرور.
  - بهینه‌سازی حجم APK با R8، فشرده‌سازی کتابخانه‌های بومی و خروجی مجزا بر اساس معماری.

### انتشار خودکار APK در GitHub Releases
ورک‌فلو `.github/workflows/release-apk.yml` با **هر بار `push`** به‌صورت خودکار اجرا می‌شود، APKهای بهینه‌سازی‌شده را برای `arm64-v8a`، `armeabi-v7a`، `x86_64` و `universal` می‌سازد و **مستقیماً در GitHub Releases** منتشر می‌کند. برای گوشی‌های مدرن دانلود `xMessenger-<version>-Android-arm64-v8a.apk` کم‌حجم‌ترین گزینه است.
