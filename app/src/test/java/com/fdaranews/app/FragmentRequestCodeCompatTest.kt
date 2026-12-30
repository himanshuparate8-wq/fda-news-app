package com.fdaranews.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression test for Crashlytics issue 225842f4b0fe21c398a8c92bbb0c7c57:
 * "java.lang.IllegalArgumentException: Can only use lower 16 bits for requestCode"
 * thrown from CompareScreen.kt:121 when launching the DOCX/TXT picker.
 *
 * androidx.activity 1.9.x generates Activity Result request codes >= 65536.
 * FragmentActivity 1.2.5 (pulled in transitively by biometric 1.1.0) overrides
 * startActivityForResult and rejects any request code outside the lower 16 bits.
 * Fragment 1.3+ removed that check. MainActivity extends FragmentActivity, so the
 * resolved FragmentActivity must not carry the legacy check.
 */
class FragmentRequestCodeCompatTest {

    @Test
    fun fragmentActivityDoesNotRejectActivityResultRequestCodes() {
        val fragmentActivity = Class.forName("androidx.fragment.app.FragmentActivity")
        val legacyCheck = fragmentActivity.declaredMethods.any { it.name == "checkForValidRequestCode" }
        val overridesStartForResult = fragmentActivity.declaredMethods.any { it.name == "startActivityForResult" }
        assertFalse("FragmentActivity still has the legacy 16-bit requestCode check", legacyCheck)
        assertFalse("FragmentActivity still overrides startActivityForResult (old fragment)", overridesStartForResult)
    }

    @Test
    fun mainActivityIsAFragmentActivity() {
        val main = Class.forName("com.fdaranews.app.MainActivity")
        var c: Class<*>? = main.superclass
        var found = false
        while (c != null) {
            if (c.name == "androidx.fragment.app.FragmentActivity") { found = true; break }
            c = c.superclass
        }
        assertTrue("MainActivity should extend FragmentActivity (biometric lock)", found)
    }
}
