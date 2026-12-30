package com.fdaranews.app

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.*
import com.google.firebase.firestore.FirebaseFirestoreException
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import org.junit.Assert.*
import org.junit.Test

class AuthErrorsTest {
    private fun assertKnown(expected: String, error: Throwable) {
        val result = mapAuthError(error)
        assertEquals(expected, result.message)
        assertNull(result.logCode)
    }

    @Test fun credentialErrorsShareOneMessage() {
        val errors = listOf(
            FirebaseAuthException("INVALID_LOGIN_CREDENTIALS", "raw"),
            FirebaseAuthException("ERROR_INVALID_LOGIN_CREDENTIALS", "raw"),
            FirebaseAuthInvalidCredentialsException("ERROR_INVALID_CREDENTIAL", "raw"),
            FirebaseAuthInvalidCredentialsException("ERROR_WRONG_PASSWORD", "raw"),
            FirebaseAuthInvalidUserException("ERROR_USER_NOT_FOUND", "raw"),
        )
        for (e in errors) {
            assertKnown(
                "Email or password is incorrect, or there's no account for this email yet. New here? Tap Create account.",
                e
            )
        }
    }

    @Test fun invalidEmail() {
        assertKnown("Please enter a valid email address.",
            FirebaseAuthInvalidCredentialsException("ERROR_INVALID_EMAIL", "raw"))
    }

    @Test fun emailAlreadyInUse() {
        assertKnown("An account with this email already exists. Try signing in or reset your password.",
            FirebaseAuthUserCollisionException("ERROR_EMAIL_ALREADY_IN_USE", "raw"))
    }

    @Test fun weakPassword() {
        assertKnown("Password must be at least 6 characters.",
            FirebaseAuthWeakPasswordException("ERROR_WEAK_PASSWORD", "raw", "short"))
        assertKnown("Password must be at least 6 characters.",
            FirebaseAuthException("ERROR_WEAK_PASSWORD", "raw"))
    }

    @Test fun tooManyRequests() {
        assertKnown("Too many attempts. Please wait a few minutes and try again.",
            FirebaseTooManyRequestsException("raw"))
    }

    @Test fun networkErrors() {
        for (e in listOf(
            FirebaseNetworkException("raw"),
            UnknownHostException("raw"),
            FirebaseFirestoreException("raw", FirebaseFirestoreException.Code.UNAVAILABLE),
            RuntimeException("wrapper", FirebaseNetworkException("raw")),
        )) {
            assertKnown("No internet connection. Check your network and try again.", e)
        }
    }

    @Test fun disabledUser() {
        assertKnown("This account has been disabled. Contact the RegPulse admin.",
            FirebaseAuthInvalidUserException("ERROR_USER_DISABLED", "raw"))
    }

    @Test fun preservesInviteAndVerificationMessages() {
        for (m in listOf(
            "An invite code from the administrator is required to sign up.",
            "Invalid invite code.",
            "This invite code is revoked or has reached its maximum uses.",
            "Paste the complete verification link from your newest RegPulse email.",
            "This verification link is for a different account.",
        )) {
            assertKnown(m, IllegalArgumentException(m))
            assertKnown(m, RuntimeException("wrapper", IllegalArgumentException(m)))
        }
        assertKnown("Please sign in again.", IllegalStateException("Please sign in again."))
        for (code in listOf("ERROR_EXPIRED_ACTION_CODE", "ERROR_INVALID_ACTION_CODE")) {
            assertKnown("Couldn't use this link. It may have expired or already been used.",
                FirebaseAuthException(code, "raw"))
        }
    }

    @Test fun unknownErrorsHideMessagesAndLogOnlyCode() {
        val pii = "The password is invalid for person@example.com"
        assertEquals(
            AuthErrorInfo("Something went wrong. Please try again.", "ERROR_OPERATION_NOT_ALLOWED"),
            mapAuthError(FirebaseAuthException("ERROR_OPERATION_NOT_ALLOWED", pii))
        )
        assertEquals(
            AuthErrorInfo("Something went wrong. Please try again.", "RuntimeException"),
            mapAuthError(RuntimeException(pii))
        )
        assertEquals(
            AuthErrorInfo("Something went wrong. Please try again.", "IllegalArgumentException"),
            mapAuthError(IllegalArgumentException(pii))
        )
        assertEquals(
            AuthErrorInfo("Something went wrong. Please try again.", "FIRESTORE_PERMISSION_DENIED"),
            mapAuthError(FirebaseFirestoreException(pii, FirebaseFirestoreException.Code.PERMISSION_DENIED))
        )
        assertEquals("UNKNOWN", mapAuthError(FirebaseAuthException(pii, pii)).logCode)
    }

    @Test fun cancellationIsNotReported() {
        assertEquals(AuthErrorInfo("Something went wrong. Please try again."),
            mapAuthError(CancellationException("cancelled")))
    }
}
