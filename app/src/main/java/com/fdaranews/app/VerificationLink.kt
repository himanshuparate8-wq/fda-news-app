package com.fdaranews.app

import java.net.URI
import java.net.URLDecoder

object VerificationLink {
    /** Extract the verification code from a copied RegPulse email link. */
    fun codeFrom(link: String): String? {
        return try {
            val uri = URI(link.trim())
            if (uri.scheme != "https" ||
                uri.host !in listOf("regpulse-app.firebaseapp.com", "regpulse-app.web.app") ||
                uri.path !in listOf("/__/auth/action", "/email-action.html")
            ) return null
            val params = (uri.rawQuery ?: "").split("&").filter { it.isNotEmpty() }.associate {
                val parts = it.split("=", limit = 2)
                URLDecoder.decode(parts[0], "UTF-8") to URLDecoder.decode(parts.getOrElse(1) { "" }, "UTF-8")
            }
            if (params["mode"] != "verifyEmail") null else params["oobCode"]?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }
}
