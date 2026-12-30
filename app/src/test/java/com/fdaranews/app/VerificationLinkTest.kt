package com.fdaranews.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VerificationLinkTest {
    @Test fun acceptsLinkWithMissingApiKey() {
        assertEquals("abc", VerificationLink.codeFrom(" https://regpulse-app.firebaseapp.com/__/auth/action?mode=verifyEmail&oobCode=abc&apiKey=&lang=en "))
    }

    @Test fun rejectsOtherOrIncompleteLinks() {
        assertNull(VerificationLink.codeFrom("https://example.com/__/auth/action?mode=verifyEmail&oobCode=abc"))
        assertNull(VerificationLink.codeFrom("https://regpulse-app.firebaseapp.com/__/auth/action?mode=resetPassword&oobCode=abc"))
        assertNull(VerificationLink.codeFrom("https://regpulse-app.firebaseapp.com/__/auth/action?mode=verifyEmail"))
        assertNull(VerificationLink.codeFrom("not a link"))
    }
}
