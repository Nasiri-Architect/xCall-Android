// app/src/main/java/com/example/core/model/UserCode.kt
package com.example.core.model

/**
 * Validates, normalizes, and formats user codes for RelayServer.
 * New accounts use 6 characters displayed as XXX-XXX; legacy 5-character codes remain supported.
 * Alphabet excludes ambiguous characters: O, 0, I, 1, L.
 */
object UserCode {
    const val MIN_LENGTH = 5
    const val LENGTH = 6
    const val MAX_LENGTH = 6
    const val PLACEHOLDER = "•••-•••"
    const val EXAMPLE = "R9T-4W7"
    const val ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"
    private val REGEX = Regex(
        "^(?:[$ALPHABET]{5}|[$ALPHABET]{6}|[$ALPHABET]{3}-[$ALPHABET]{3})$",
    )

    fun normalize(raw: String): String =
        raw.trim().uppercase().filter { it in ALPHABET }.take(MAX_LENGTH)

    fun isValid(code: String): Boolean = REGEX.matches(code.trim().uppercase())

    fun format(raw: String): String {
        val cleaned = normalize(raw)
        return if (cleaned.length == LENGTH) {
            "${cleaned.substring(0, 3)}-${cleaned.substring(3, 6)}"
        } else {
            cleaned
        }
    }
}
