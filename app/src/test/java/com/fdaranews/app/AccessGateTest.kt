package com.fdaranews.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessGateTest {
    private fun screen(
        signedIn: Boolean = true,
        email: String? = "user@example.com",
        verified: Boolean = false,
        loaded: Boolean = true,
        exists: Boolean = true,
        status: String? = "pending",
        error: Boolean = false,
    ) = AccessGate.screenFor(signedIn, email, verified, loaded, exists, status, error)

    @Test fun signedOutGoesToSignIn() {
        assertEquals(AccessGate.Screen.SIGN_IN, screen(signedIn = false, email = null, verified = false))
        assertEquals(AccessGate.Screen.SIGN_IN, screen(signedIn = false, email = AccessGate.ADMIN_EMAIL, verified = true))
    }

    @Test fun regularUsersDoNotNeedEmailVerification() {
        assertEquals(AccessGate.Screen.PENDING, screen(verified = false, status = "pending"))
        assertEquals(AccessGate.Screen.APP, screen(verified = false, status = "approved"))
        assertEquals(AccessGate.Screen.BLOCKED, screen(verified = false, status = "blocked"))
    }

    @Test fun adminStillRequiresVerifiedEmail() {
        assertEquals(AccessGate.Screen.VERIFY_EMAIL, screen(email = AccessGate.ADMIN_EMAIL, verified = false))
        assertEquals(AccessGate.Screen.VERIFY_EMAIL, screen(email = "Himanshu.Parate8@gmail.com", verified = false))
        assertEquals(AccessGate.Screen.APP, screen(email = AccessGate.ADMIN_EMAIL, verified = true, status = "pending"))
        assertEquals(AccessGate.Screen.APP, screen(email = "HIMANSHU.PARATE8@gmail.com", verified = true, exists = false, status = null))
        assertEquals(AccessGate.Screen.APP, screen(email = AccessGate.ADMIN_EMAIL, verified = true, loaded = false))
    }

    @Test fun statusMappingAndErrors() {
        assertEquals(AccessGate.Screen.APP, screen(status = " Approved "))
        assertEquals(AccessGate.Screen.PENDING, screen(status = "something-else"))
        assertEquals(AccessGate.Screen.PENDING, screen(status = null))
        assertEquals(AccessGate.Screen.PENDING, screen(exists = false, status = null))
        assertEquals(AccessGate.Screen.LOADING, screen(loaded = false))
        assertEquals(AccessGate.Screen.PROFILE_ERROR, screen(error = true))
    }

    @Test fun adminDetection() {
        assertTrue(AccessGate.isAdmin("himanshu.parate8@gmail.com", true))
        assertTrue(AccessGate.isAdmin("Himanshu.Parate8@Gmail.com", true))
        assertFalse(AccessGate.isAdmin("himanshu.parate8@gmail.com", false))
        assertFalse(AccessGate.isAdmin("other@gmail.com", true))
        assertFalse(AccessGate.isAdmin(null, true))
    }

    @Test fun signUpValidation() {
        assertNull(AccessGate.validateSignUp("Asha", "asha@example.com", "secret1", "secret1"))
        assertTrue(AccessGate.validateSignUp("", "asha@example.com", "secret1", "secret1") != null)
        assertTrue(AccessGate.validateSignUp("Asha", "not-an-email", "secret1", "secret1") != null)
        assertTrue(AccessGate.validateSignUp("Asha", "asha@example.com", "123", "123") != null)
        assertTrue(AccessGate.validateSignUp("Asha", "asha@example.com", "secret1", "secret2") != null)
    }
}
