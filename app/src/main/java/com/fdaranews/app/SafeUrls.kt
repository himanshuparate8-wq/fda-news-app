package com.fdaranews.app

import java.net.URI

/**
 * Central URL validator for external links, update downloads, and optional digest feeds.
 * Allows only https:// with a public, non-empty host.
 */
object SafeUrls {
    private val ALLOWED_UPDATE_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "regpulse-app.web.app",
    )

    fun isSafeExternalUrl(raw: String?): Boolean {
        val u = raw?.trim().orEmpty()
        if (u.isEmpty() || u.length > 2048) return false
        if (u.any { it.isWhitespace() || it.code < 0x20 }) return false
        return try {
            val uri = URI(u)
            val scheme = uri.scheme?.lowercase() ?: return false
            if (scheme != "https") return false
            val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
            if (host.isEmpty() || !host.contains('.')) return false
            if (isPrivateOrLocalHost(host)) return false
            true
        } catch (_: Exception) {
            false
        }
    }

    fun isSafeUpdateUrl(raw: String?): Boolean {
        if (!isSafeExternalUrl(raw)) return false
        return try {
            val host = URI(raw!!.trim()).host?.lowercase()?.trimEnd('.') ?: return false
            ALLOWED_UPDATE_HOSTS.any { host == it || host.endsWith(".$it") }
        } catch (_: Exception) {
            false
        }
    }

    /** Blank disables the optional digest URL; otherwise must be a safe https:// URL. */
    fun isSafeDigestUrl(raw: String?): Boolean {
        val u = raw?.trim().orEmpty()
        return u.isEmpty() || isSafeExternalUrl(u)
    }

    private fun isPrivateOrLocalHost(host: String): Boolean {
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) return true
        if (host == "::1" || host.startsWith("[")) return true
        val parts = host.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
            val a = parts[0].toInt()
            val b = parts[1].toInt()
            if (a == 10 || a == 127 || a == 0) return true
            if (a == 169 && b == 254) return true
            if (a == 192 && b == 168) return true
            if (a == 172 && b in 16..31) return true
        }
        return false
    }
}
