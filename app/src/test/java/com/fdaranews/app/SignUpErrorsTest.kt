package com.fdaranews.app

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.firestore.FirebaseFirestoreException
import org.junit.Assert.*
import org.junit.Test

class SignUpErrorsTest {
    @Test fun missingInviteCodeKeepsItsOwnMessage() {
        val e = SignUpException(SignUpStage.VALIDATE, IllegalArgumentException("An invite code from the administrator is required to sign up."))
        assertEquals("An invite code from the administrator is required to sign up.", mapSignUpError(e).message)
        assertEquals("VALIDATE:IllegalArgumentException", mapSignUpError(e).logCode)
    }

    @Test fun invalidInviteCodeIsNotReportedAsWrongPassword() {
        for (m in listOf("Invalid invite code.", "This invite code is revoked or has reached its maximum uses.")) {
            val msg = mapSignUpError(SignUpException(SignUpStage.REDEEM_INVITE, IllegalArgumentException(m))).message
            assertTrue(msg, msg.startsWith(m))
            assertNotEquals(AUTH_INVALID_CREDENTIALS, msg)
        }
    }

    @Test fun wrappedInvalidInviteCodeIsUnwrapped() {
        val wrapped = RuntimeException("transaction failed", IllegalArgumentException("Invalid invite code."))
        val msg = mapSignUpError(SignUpException(SignUpStage.REDEEM_INVITE, wrapped)).message
        assertTrue(msg, msg.startsWith("Invalid invite code."))
    }

    @Test fun permissionDeniedDuringRedeemIsExplained() {
        val e = SignUpException(SignUpStage.REDEEM_INVITE, FirebaseFirestoreException("denied", FirebaseFirestoreException.Code.PERMISSION_DENIED))
        val r = mapSignUpError(e)
        assertTrue(r.message, r.message.startsWith("The server refused to check the invite code."))
        assertEquals("REDEEM_INVITE:FIRESTORE_PERMISSION_DENIED", r.logCode)
    }

    @Test fun networkDuringRedeemIsExplained() {
        val e = SignUpException(SignUpStage.REDEEM_INVITE, FirebaseFirestoreException("offline", FirebaseFirestoreException.Code.UNAVAILABLE))
        assertEquals("No internet connection. Check your network and try again. Your account was not created.", mapSignUpError(e).message)
        val e2 = SignUpException(SignUpStage.CREATE_ACCOUNT, FirebaseNetworkException("offline"))
        assertEquals("No internet connection. Check your network and try again.", mapSignUpError(e2).message)
    }

    @Test fun unknownRedeemFailureShowsCode() {
        val e = SignUpException(SignUpStage.REDEEM_INVITE, IllegalStateException("person@example.com"))
        val r = mapSignUpError(e)
        assertTrue(r.message, r.message.contains("(IllegalStateException)"))
        assertFalse(r.message.contains("person@example.com"))
    }

    @Test fun existingAccountOnCreateStage() {
        val e = SignUpException(SignUpStage.CREATE_ACCOUNT, FirebaseAuthUserCollisionException("ERROR_EMAIL_ALREADY_IN_USE", "raw"))
        assertEquals("An account with this email already exists. Try signing in or reset your password.", mapSignUpError(e).message)
        assertEquals("CREATE_ACCOUNT:ERROR_EMAIL_ALREADY_IN_USE", mapSignUpError(e).logCode)
    }

    @Test fun plainErrorsFallBackToAuthMapping() {
        assertEquals(mapAuthError(IllegalArgumentException("Invalid invite code.")), mapSignUpError(IllegalArgumentException("Invalid invite code.")))
    }
}
