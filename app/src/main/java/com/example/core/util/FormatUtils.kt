// app/src/main/java/com/example/core/util/FormatUtils.kt
package com.example.core.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FormatUtils {
    private val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    fun toPersianDigits(input: String): String = buildString(input.length) {
        for (ch in input) {
            if (ch in '0'..'9') append(persianDigits[ch - '0']) else append(ch)
        }
    }

    fun formatDurationMs(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        return formatDurationSeconds(totalSeconds)
    }

    fun formatDurationSeconds(totalSeconds: Long): String {
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        val raw = if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
        return toPersianDigits(raw)
    }

    fun formatTimeShort(timestampMs: Long): String {
        if (timestampMs <= 0L) return ""
        val sdf = SimpleDateFormat("HH:mm", Locale.US)
        return toPersianDigits(sdf.format(Date(timestampMs)))
    }

    fun formatLastSeen(online: Boolean, lastSeenMs: Long): String {
        if (online) return "آنلاین"
        if (lastSeenMs <= 0L) return "آفلاین"
        val diffMs = (System.currentTimeMillis() - lastSeenMs).coerceAtLeast(0L)
        val minutes = diffMs / 60_000L
        val hours = diffMs / 3_600_000L
        val days = diffMs / 86_400_000L
        return when {
            minutes < 1 -> "آخرین بازدید: چند لحظه پیش"
            minutes < 60 -> "آخرین بازدید: ${toPersianDigits(minutes.toString())} دقیقه پیش"
            hours < 24 -> "آخرین بازدید: ${toPersianDigits(hours.toString())} ساعت پیش"
            days < 7 -> "آخرین بازدید: ${toPersianDigits(days.toString())} روز پیش"
            else -> {
                val dateStr = SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date(lastSeenMs))
                "آخرین بازدید: ${toPersianDigits(dateStr)}"
            }
        }
    }

    fun formatFileSize(bytes: Long?): String {
        if (bytes == null || bytes <= 0L) return ""
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val raw = when {
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
        return raw
    }

    fun formatErrorFa(errorCode: String): String = when (errorCode) {
        "invalid_code" -> "کد واردشده نامعتبر است (۵ کاراکتر از الفبای مجاز)."
        "invalid_server_url" -> "آدرس سرور نامعتبر است. باید با https:// شروع شود."
        "rate_limit_exceeded" -> "تعداد درخواست‌ها بیش از حد مجاز است. کمی بعد دوباره تلاش کنید."
        "not_an_accepted_contact" -> "این کاربر هنوز مخاطب تأییدشده شما نیست."
        "blob_too_large" -> "حجم فایل بیشتر از سقف مجاز سرور (۲۰ مگابایت) است."
        "blob_expired" -> "این فایل منقضی شده و از سرور حذف شده است."
        "not_found" -> "مورد درخواستی در سرور پیدا نشد."
        "password_too_short" -> "رمز عبور بکاپ باید حداقل ۸ کاراکتر باشد."
        "backup_decrypt_failed" -> "رمز عبور اشتباه است یا فایل بکاپ آسیب دیده است."
        "invalid_backup_format", "unsupported_backup_format", "invalid_backup_data" ->
            "فرمت فایل بکاپ نامعتبر است."
        "storage_quota_exceeded" -> "فضای ذخیره‌سازی سرور پر شده است."
        "turn_not_configured" -> "سرور TURN پیکربندی نشده است."
        "peer_keys_unavailable" -> "کلید عمومی مخاطب در دسترس نیست. اتصال اینترنت را بررسی کنید."
        "empty_blob", "empty_voice_file" -> "فایل انتخاب‌شده خالی است."
        else -> "خطا در انجام عملیات ($errorCode)"
    }
}
