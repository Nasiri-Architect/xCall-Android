# xMessenger

## English

### Overview
**xMessenger** is a private, minimal Android voice calling and end-to-end encrypted messaging application built for small groups of family and friends. It connects directly to a self-hosted `RelayServer v1.1.0` instance (`https://kaalk.ir:18443` by default) using persistent WebSockets without relying on FCM or Google Play Push services.

### Current Status
- **Implemented (`v0.11.0`):**
  - **6-Character User IDs (`XXX-XXX`):** New accounts support 6-character codes formatted as `XXX-XXX` (e.g., `R9T-4W7`) across identity cards, copy/share actions, contact rows, request cards, dialer, add-contact dialog, call screen, and notifications, while remaining 100% backward-compatible with legacy 5-character IDs.
  - Renamed everywhere to **xMessenger** with a custom vector adaptive launcher icon, original obsidian/light theme colors, and monochrome vector notification icon (`ic_stat_xmessenger`).
  - Prompts once on initial launch for **Microphone**, **Camera**, and **Notifications** (Android 13+). Storage uses zero-permission **Photo Picker / SAF / MediaStore** (no broad storage permission needed on Android 10+).
  - No blank persistent service notification; alerts appear only for incoming messages, calls/missed calls, and contact requests.
  - Bilingual UI (**English default**, **Persian** with full RTL and bundled `Vazirmatn` font).
  - Minimal Dark-first design (**Dark theme default**, Light & System modes) with **6 selectable accent colors**.
  - **Editable User Profile, Profile Photos & Contact Request Metadata:** Configure **First name**, **Last name**, **Bio**, and **Profile photo** from Settings or inline on the Home identity card; synced via E2EE `ACTION_PROFILE_SHARE` envelopes and encrypted `/blobs` after acceptance.
  - **First & Last Name Initials & Default Contact Names:** Story bubbles, avatars, and call screens derive monograms from first and last name initials (with ZWNJ separation for Persian/Arabic letters) instead of the user's code prefix. Accepting or syncing a contact saves their default self-set name locally until manually customized.
  - End-to-end encryption exclusively with `lazysodium-android` (`Ed25519`, `X25519`, `BLAKE2b`, `XChaCha20-Poly1305-IETF AEAD`) and binary **`.xmbak` v2** `Argon2id`-encrypted account backups (backward-compatible with legacy `.json` backups, including profile data and avatar), protected by an `AES-256-GCM` master key in `Android Keystore`.
  - Complete `RelayServer v1.1.0` REST and WebSocket protocol clients, streaming raw binary `/blobs` up to **250 MB** (4 MB `"XMB1"` chunked E2EE streaming), optional SPKI certificate pinning.
  - Local Room database (`version = 4` with non-destructive `MIGRATION_1_2`, `MIGRATION_2_3`, and `MIGRATION_3_4`), DataStore preferences, offline deduplicated outbox, background `RelayConnectionService`, and `BootReceiver`.
  - **Groups & Broadcast Channels:** Create E2EE multi-member **Groups** (two-way chat) and **Channels** (one-way owner broadcast), add members, send text/images/files/voice notes, edit/delete messages, and delete groups completely. Built cleanly via E2EE peer-to-peer control envelopes over existing `RelayServer v1.1.0` frames (no server changes required).
  - **24-Hour Ephemeral Stories:** Post text stories (5 color presets) and photo stories (zero-permission Photo Picker), view in a horizontal ring bar on Home (showing story preview, profile photo, or first/last name initials), and open the full-screen Story Viewer with segmented progress bars, tap navigation, save photo, delete story, and direct reply. Expired stories are automatically wiped.
  - **Telegram/WhatsApp-Style Donut Upload Progress & Hold-to-Record Voice:** Animated circular donut upload rings (`0%–100%`) plus hold-to-record mic gestures (**release** to send, **slide left** to cancel even in RTL, **slide up** to lock hands-free).
  - **In-App Music/Audio Player, Image Viewer, Media Manager & Zero-Trace Delete:** Inline music/audio player cards (`Play/Pause`, seek bar, timer, `1x/1.5x/2x`), in-app image display with extension fallback, MIME inference and `"*/*"` **Open with...** chooser fallback, `MoreVert` file menu, zero-permission `MediaStore` export, **Edit** outgoing messages, and **Delete completely** with zero-overwrite wiping. Dedicated tabbed **Shared Media** sheet (`Photos` / `Voice & Audio` / `Files`) inside chats and groups.
  - **Live WebRTC Voice & Video Calling:** High-priority heads-up notifications, unread badges on contacts/groups/Home tab, full WebRTC **voice & video calling** (`stream-webrtc-android`) with upgraded Opus audio (`24/40/64/96 kbps`, FEC/DTX), hardware-accelerated video codecs (`480p 900kbps`, `720p 2.5Mbps`, `1080p 4.5Mbps`), camera toggle, front/back camera switch, auto-speakerphone routing, and **glare-free mid-call Voice → Video upgrade** over a DTLS-encrypted WebRTC DataChannel (`xmessenger_ctrl`) with zero server changes required.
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
- **پیاده‌سازی‌شده (نسخه `0.11.0`):**
  - **شناسه‌های ۶ کاراکتری (`XXX-XXX`):** پشتیبانی کامل از نمایش، کپی، اشتراک‌گذاری و ورود شناسه‌های ۶ کاراکتری با قالب `XXX-XXX` (مثلاً `R9T-4W7`) در کارت هویت، لیست مخاطبین، درخواست‌ها، شماره‌گیر، افزودن مخاطب، صفحه تماس و اعلان‌ها، با سازگاری کامل با شناسه‌های ۵ حرفی قبلی.
  - تغییر نام کامل برنامه به **xMessenger** با آیکون تطبیقی اختصاصی، رنگ‌های اصلی تم تیره/روشن و آیکون تک‌رنگ برداری نوتیفیکیشن (`ic_stat_xmessenger`).
  - درخواست یک‌باره دسترسی‌های **میکروفون**، **دوربین** و **اعلان‌ها** (اندروید ۱۳ به بالا) در اولین اجرا؛ دسترسی به فایل‌ها و ذخیره در حافظه بدون نیاز به مجوز Storage (از طریق `Photo Picker` / `SAF` / `MediaStore`) انجام می‌شود.
  - حذف اعلان دائمی خالی؛ اعلان‌ها فقط برای پیام جدید، تماس ورودی/بی‌پاسخ و درخواست مخاطب نمایش داده می‌شوند.
  - رابط کاربری دوزبانه (**انگلیسی پیش‌فرض**، **فارسی** با RTL کامل و فونت آفلاین `Vazirmatn`)، **تم تیره پیش‌فرض**، تم روشن و سیستم، و ۶ رنگ تاکیدی.
  - **پروفایل کاربری، تصویر پروفایل و ویرایش سریع در خانه:** امکان ثبت و ویرایش **نام**، **نام خانوادگی**، **بیو** و **عکس پروفایل** از تنظیمات یا مستقیماً از کارت هویت صفحه خانه، ارسال همراه درخواست دوستی و همگام‌سازی رمزنگاری‌شده پس از تایید مخاطب.
  - **حروف اول نام و نام خانوادگی و ذخیره نام پیش‌فرض مخاطب:** استوری‌ها، آواتارها و صفحه تماس در نبود عکس، حروف اول نام و نام خانوادگی را (با نیم‌فاصله در نام‌های فارسی) نمایش می‌دهند. هنگام افزودن یا تایید مخاطب، نام پیش‌فرض خودِ کاربر به‌صورت محلی ذخیره می‌شود تا هر زمان خواستید آن را ویرایش کنید.
  - رمزنگاری سرتاسری انحصاری با `lazysodium-android` (`Ed25519`, `X25519`, `BLAKE2b`, `XChaCha20-Poly1305-IETF`)، نگهداری کلیدها در `Android Keystore` و **بکاپ باینری کاملاً رمزگذاری‌شده (`.xmbak` v2)** با `Argon2id` (پشتیبان از بازیابی بکاپ‌های قدیمی `.json`، شامل مشخصات و عکس پروفایل).
  - **ارسال فایل تا ۲۵۰ مگابایت** به‌صورت جریانی و رمزگذاری تکه‌تکه (`XMB1` ۴ مگابایتی) بدون پر کردن حافظه رم.
  - **گروه‌ها و کانال‌ها:** ساخت گروه رمزنگاری‌شده (دوطرفه) و کانال (انتشار یک‌طرفه توسط سازنده)، افزودن اعضا، ارسال متن/عکس/فایل/ویس و حذف کامل گروه بدون هیچ تغییری در سرور `RelayServer v1.1.0`.
  - **استوری ۲۴ ساعته:** انتشار استوری متنی (۵ رنگ پس‌زمینه) و تصویری، نوار استوری روی صفحه خانه، نمایشگر تمام‌صفحه با نوار پیشرفت، ذخیره عکس، حذف استوری و پاسخ مستقیم به ارسال‌کننده. استوری‌های منقضی‌شده به‌صورت خودکار پاک می‌شوند.
  - **نمودار دوناتی درصد آپلود و ضبط صوت لمسی:** نمایش درصد آپلود زنده روی حباب چت + ژست واتس‌اپی/تلگرامی ضبط صدا (**نگه‌داشتن** برای ضبط، **رها کردن** برای ارسال، **کشیدن به چپ** برای لغو حتی در حالت فارسی RTL و **کشیدن به بالا** برای قفل ضبط).
  - **پخش داخلی فایل‌های صوتی و نمایش داخلی تصاویر:** کارت پخش موسیقی داخلی (پخش/توقف، اسلایدر زمان، سرعت `1x/1.5x/2x`)، نمایشگر تمام‌صفحه تصاویر با تشخیص پسوند، منوی سه‌نقطه فایل‌ها، گزینه **باز کردن با برنامه دیگر...**، ذخیره با `MediaStore`، ویرایش پیام و حذف کامل با بازنویسی صفر.
  - **تماس صوتی و تصویری زنده WebRTC:** اعلان پیام جدید، بج خوانده‌نشده، تماس صوتی و **تصویری** زنده با بیت‌ریت‌های ارتقایافته (`Opus 24/40/64/96 kbps` و ویدیو `480p / 720p / 1080p`)، قطع/وصل دوربین، چرخش دوربین جلو/عقب، فعال‌سازی خودکار بلندگو و **تبدیل تماس صوتی فعال به تصویری** روی کانال رمزنگاری‌شده WebRTC بدون نیاز به تغییر سرور.
  - بهینه‌سازی حجم APK با R8، فشرده‌سازی کتابخانه‌های بومی و خروجی مجزا بر اساس معماری.

### انتشار خودکار APK در GitHub Releases
ورک‌فلو `.github/workflows/release-apk.yml` با **هر بار `push`** به‌صورت خودکار اجرا می‌شود، APKهای بهینه‌سازی‌شده را برای `arm64-v8a`، `armeabi-v7a`، `x86_64` و `universal` می‌سازد و **مستقیماً در GitHub Releases** منتشر می‌کند. برای گوشی‌های مدرن دانلود `xMessenger-<version>-Android-arm64-v8a.apk` کم‌حجم‌ترین گزینه است.
