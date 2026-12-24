// app/src/main/java/com/example/core/util/FormatUtils.kt
package com.example.core.util

import com.example.core.data.prefs.AppLanguage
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

    fun localizeDigits(input: String, language: AppLanguage): String =
        if (language == AppLanguage.FA) toPersianDigits(input) else input

    fun formatDurationMs(durationMs: Long, language: AppLanguage = AppLanguage.EN): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        return formatDurationSeconds(totalSeconds, language)
    }

    fun formatDurationSeconds(totalSeconds: Long, language: AppLanguage = AppLanguage.EN): String {
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        val raw = if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
        return localizeDigits(raw, language)
    }

    fun formatTimeShort(timestampMs: Long, language: AppLanguage = AppLanguage.EN): String {
        if (timestampMs <= 0L) return ""
        val sdf = SimpleDateFormat("HH:mm", Locale.US)
        return localizeDigits(sdf.format(Date(timestampMs)), language)
    }

    fun formatLastSeen(
        online: Boolean,
        lastSeenMs: Long,
        language: AppLanguage = AppLanguage.EN,
    ): String {
        if (language == AppLanguage.FA) {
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
        if (online) return "Online"
        if (lastSeenMs <= 0L) return "Offline"
        val diffMs = (System.currentTimeMillis() - lastSeenMs).coerceAtLeast(0L)
        val minutes = diffMs / 60_000L
        val hours = diffMs / 3_600_000L
        val days = diffMs / 86_400_000L
        return when {
            minutes < 1 -> "Last seen just now"
            minutes < 60 -> "Last seen ${minutes}m ago"
            hours < 24 -> "Last seen ${hours}h ago"
            days < 7 -> "Last seen ${days}d ago"
            else -> {
                val dateStr = SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date(lastSeenMs))
                "Last seen $dateStr"
            }
        }
    }

    fun formatFileSize(bytes: Long?): String {
        if (bytes == null || bytes <= 0L) return ""
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    fun formatErrorFa(errorCode: String): String = when (errorCode) {
        "invalid_code" -> "Invalid ID (6 characters XXX-XXX or legacy 5 characters required)."
        "invalid_server_url" -> "Invalid server URL. It must start with https://."
        "rate_limit_exceeded" -> "Too many attempts. Please wait a moment."
        "not_an_accepted_contact" -> "This person is not in your contacts yet."
        "blob_too_large" -> "File exceeds the 250 MB limit."
        "blob_expired" -> "This file has expired."
        "not_found" -> "Not found."
        "password_too_short" -> "Password must be at least 8 characters."
        "backup_decrypt_failed" -> "Wrong password or damaged backup file."
        "invalid_backup_format", "unsupported_backup_format", "invalid_backup_data" -> "Invalid backup file."
        "storage_quota_exceeded" -> "Server storage is full."
        "turn_not_configured" -> "Voice relay is not configured."
        "peer_keys_unavailable" -> "Contact is unavailable right now."
        "empty_blob", "empty_voice_file" -> "Selected file is empty."
        "invalid_json" -> "Server rejected request payload format."
        else -> "Error ($errorCode)"
    }

    /**
     * Derives display initials from the first letter of the first word and the first letter of the
     * last word in [name]. Inserts a ZWNJ between Arabic/Persian letters so they do not form a
     * connected ligature inside circular avatars or story bubbles.
     */
    fun extractInitials(name: String, fallback: String = ""): String {
        val trimmed = name.trim()
        val parts = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.size >= 2) {
            val first = firstCodePointString(parts.first()).uppercase(Locale.ROOT)
            val last = firstCodePointString(parts.last()).uppercase(Locale.ROOT)
            val separator = if (isArabicScript(first) || isArabicScript(last)) "\u200C" else ""
            return "$first$separator$last"
        }
        val single = parts.firstOrNull() ?: fallback.trim()
        return single.take(2).uppercase(Locale.ROOT)
    }

    private fun firstCodePointString(word: String): String {
        if (word.isEmpty()) return ""
        return String(Character.toChars(word.codePointAt(0)))
    }

    private fun isArabicScript(charText: String): Boolean {
        if (charText.isEmpty()) return false
        val cp = charText.codePointAt(0)
        return cp in 0x0600..0x06FF ||
            cp in 0x0750..0x077F ||
            cp in 0x08A0..0x08FF ||
            cp in 0xFB50..0xFDFF ||
            cp in 0xFE70..0xFEFF
    }
}
