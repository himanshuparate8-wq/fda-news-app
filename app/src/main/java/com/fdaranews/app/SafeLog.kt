package com.fdaranews.app

import com.google.firebase.crashlytics.FirebaseCrashlytics

/**
 * Safe non-fatal error reporting to Crashlytics without logging personal data.
 * Swallows linkage/init errors in local JVM unit tests.
 */
object SafeLog {
    fun recordNonFatal(tag: String, error: Throwable) {
        try {
            val c = FirebaseCrashlytics.getInstance()
            c.setCustomKey("last_error_tag", tag.take(64))
            c.recordException(error)
        } catch (_: Throwable) {
            // Unavailable in unit tests or before Firebase init
        }
    }
}
