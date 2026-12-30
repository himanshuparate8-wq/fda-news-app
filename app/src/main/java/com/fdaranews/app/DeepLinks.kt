package com.fdaranews.app

import android.content.Intent
import android.net.Uri

/**
 * Handles regpulse://item/<id>, regpulse://change[/<id>] deep links and notification/widget item extras.
 */
object DeepLinks {
    const val SCHEME = "regpulse"
    const val HOST_ITEM = "item"
    const val HOST_CHANGE = "change"
    const val EXTRA_ITEM_ID = "regpulse_item_id"

    private val SAFE_ID = Regex("""^[A-Za-z0-9_-]{1,64}$""")

    fun itemUri(itemId: String): Uri = Uri.parse("$SCHEME://$HOST_ITEM/$itemId")
    fun changeUri(assessmentId: String? = null): Uri =
        if (assessmentId.isNullOrBlank()) Uri.parse("$SCHEME://$HOST_CHANGE")
        else Uri.parse("$SCHEME://$HOST_CHANGE/$assessmentId")

    fun parseItemIdFromUri(uri: Uri?): String? {
        if (uri == null) return null
        if (!uri.scheme.equals(SCHEME, ignoreCase = true)) return null
        if (!uri.host.equals(HOST_ITEM, ignoreCase = true)) return null
        val seg = uri.pathSegments?.firstOrNull()?.trim().orEmpty()
        return if (SAFE_ID.matches(seg)) seg else null
    }

    fun parseItemId(intent: Intent?): String? {
        if (intent == null) return null
        val extra = intent.getStringExtra(EXTRA_ITEM_ID)?.trim().orEmpty()
        if (SAFE_ID.matches(extra)) return extra
        return parseItemIdFromUri(intent.data)
    }

    fun isChangeControlUri(uri: Uri?): Boolean {
        if (uri == null) return false
        return uri.scheme.equals(SCHEME, ignoreCase = true) &&
            uri.host.equals(HOST_CHANGE, ignoreCase = true)
    }

    fun parseChangeAssessmentId(uri: Uri?): String? {
        if (!isChangeControlUri(uri)) return null
        val seg = uri?.pathSegments?.firstOrNull()?.trim().orEmpty()
        return if (SAFE_ID.matches(seg)) seg else null
    }

    fun isChangeControlIntent(intent: Intent?): Boolean = isChangeControlUri(intent?.data)
}
