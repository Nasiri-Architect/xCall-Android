// app/src/main/java/com/example/core/model/UserCode.kt
package com.example.core.model

/**
 * Validates and normalizes 5-character user codes defined by RelayServer v1.1.0.
 * Alphabet excludes ambiguous characters: O, 0, I, 1, L.
 */
object UserCode {
    const val LENGTH = 5
    const val ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"
    private val REGEX = Regex("^[23456789ABCDEFGHJKMNPQRSTUVWXYZ]{5}$")

    fun normalize(raw: String): String =
        raw.trim().uppercase().filter { it in ALPHABET }.take(LENGTH)

    fun isValid(code: String): Boolean = REGEX.matches(code.trim().uppercase())
}
