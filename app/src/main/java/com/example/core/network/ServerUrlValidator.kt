// app/src/main/java/com/example/core/network/ServerUrlValidator.kt
package com.example.core.network

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Validates user-configurable RelayServer base URLs and derives matching WSS endpoints.
 * Enforces HTTPS only to protect credentials and signaling metadata in transit.
 */
object ServerUrlValidator {
    private val PIN_REGEX = Regex("^sha256/[A-Za-z0-9+/=]{43,44}$")

    fun normalizeHttpsBaseUrl(raw: String): String? {
        val trimmed = raw.trim().trimEnd('/')
        val parsed = trimmed.toHttpUrlOrNull() ?: return null
        if (!parsed.isHttps || parsed.host.isBlank()) return null
        return buildString {
            append("https://")
            append(parsed.host)
            val isDefaultPort = parsed.port == 443
            if (!isDefaultPort) {
                append(':')
                append(parsed.port)
            }
            val path = parsed.encodedPath.trimEnd('/')
            if (path.isNotEmpty() && path != "/") {
                append(path)
            }
        }
    }

    fun toWebSocketUrl(baseHttpsUrl: String): String? {
        val parsed = baseHttpsUrl.toHttpUrlOrNull() ?: return null
        if (!parsed.isHttps) return null
        val portPart = if (parsed.port == 443) "" else ":${parsed.port}"
        val basePath = parsed.encodedPath.trimEnd('/').takeIf { it != "/" }.orEmpty()
        return "wss://${parsed.host}$portPart$basePath/ws"
    }

    fun toHttpUrl(baseHttpsUrl: String): HttpUrl? =
        normalizeHttpsBaseUrl(baseHttpsUrl)?.toHttpUrlOrNull()

    fun isValidOptionalPin(pin: String): Boolean {
        val trimmed = pin.trim()
        return trimmed.isEmpty() || PIN_REGEX.matches(trimmed)
    }
}
