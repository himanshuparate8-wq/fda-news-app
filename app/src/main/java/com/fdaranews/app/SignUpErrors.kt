package com.fdaranews.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestoreException

enum class SignUpStage { VALIDATE, CREATE_ACCOUNT, REDEEM_INVITE, PROFILE }

/** A sign-up failure tagged with the step that failed, so the UI can show an accurate message. */
class SignUpException(val stage: SignUpStage, cause: Throwable) : Exception(cause.message, cause)

/**
 * True while a sign-up is running. Creating the Auth account signs the user in immediately;
 * AccessRoot keeps the auth screens composed while this is true so the Create account screen
 * (and its coroutine and error text) is not disposed mid-way.
 */
object SignUpProgress {
    var active by mutableStateOf(false)
}

/** Short error code for logs: Firebase error code or exception class. Never contains user input. */
fun signUpErrorCode(error: Throwable): String {
    val raw = when (error) {
        is FirebaseAuthException -> error.errorCode
        is FirebaseFirestoreException -> "FIRESTORE_" + error.code.name
        else -> error.javaClass.simpleName
    }
    return if (Regex("[A-Za-z0-9_]{1,80}").matches(raw)) raw else "UNKNOWN"
}

private fun isPermissionDenied(e: Throwable): Boolean {
    var c: Throwable? = e
    var depth = 0
    while (c != null && depth < 10) {
        if (c is FirebaseFirestoreException && c.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) return true
        c = c.cause
        depth++
    }
    return false
}

private fun isNetwork(e: Throwable): Boolean =
    mapAuthError(e).message == "No internet connection. Check your network and try again."

/** Stage-aware message for a failed sign-up. Pure; no logging. */
fun mapSignUpError(error: Throwable): AuthErrorInfo {
    val failure = error as? SignUpException ?: return mapAuthError(error)
    val cause = failure.cause ?: failure
    val base = mapAuthError(cause)
    val known = base.logCode == null && base.message != AUTH_GENERIC_ERROR
    val message = when (failure.stage) {
        SignUpStage.VALIDATE -> base.message
        SignUpStage.CREATE_ACCOUNT -> base.message
        SignUpStage.REDEEM_INVITE -> when {
            known -> base.message + " Your account was not created."
            isPermissionDenied(cause) ->
                "The server refused to check the invite code. Your account was not created. Please try again or contact the RegPulse admin."
            isNetwork(cause) ->
                "No internet connection while checking the invite code. Your account was not created. Check your network and try again."
            else ->
                "Couldn't check the invite code (" + signUpErrorCode(cause) + "). Your account was not created. Please try again."
        }
        SignUpStage.PROFILE -> base.message
    }
    return AuthErrorInfo(message, failure.stage.name + ":" + signUpErrorCode(cause))
}

/** Message for the Create account screen. Always records a non-fatal with stage + code (no personal data). */
fun signUpErrorMessage(error: Throwable): String {
    val mapped = mapSignUpError(error)
    val code = mapped.logCode ?: ("SIGN_UP:" + signUpErrorCode(error))
    val reported = AuthReportedError(code)
    reported.stackTrace = (error.cause ?: error).stackTrace
    SafeLog.recordNonFatal("SignUp", reported)
    return mapped.message
}
