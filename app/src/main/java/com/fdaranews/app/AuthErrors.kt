package com.fdaranews.app

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FirebaseFirestoreException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Collections
import java.util.IdentityHashMap
import kotlinx.coroutines.CancellationException

data class AuthErrorInfo(val message: String, val logCode: String? = null)

const val AUTH_INVALID_CREDENTIALS =
    "Email or password is incorrect, or there's no account for this email yet. New here? Tap Create account."
const val AUTH_GENERIC_ERROR = "Something went wrong. Please try again."

/** Messages created by RegPulse itself for invite codes and verification; safe to show as-is. */
private val appAuthMessages = setOf(
    "An invite code from the administrator is required to sign up.",
    "Invalid invite code.",
    "This invite code is revoked or has reached its maximum uses.",
)

private val verificationMessages = setOf(
    "Paste the complete verification link from your newest RegPulse email.",
    "This verification link is for a different account.",
)

private fun knownAuthError(e: Throwable): String? {
    if (e is IllegalArgumentException && (e.message in appAuthMessages || e.message in verificationMessages)) return e.message
    if (e.javaClass == IllegalStateException::class.java && e.message == "Please sign in again.") return e.message
    if (e is FirebaseAuthWeakPasswordException) return "Password must be at least 6 characters."
    if (e is FirebaseAuthException) {
        when (e.errorCode) {
            "INVALID_LOGIN_CREDENTIALS", "ERROR_INVALID_LOGIN_CREDENTIALS",
            "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND" -> return AUTH_INVALID_CREDENTIALS

            "ERROR_INVALID_EMAIL", "ERROR_MISSING_EMAIL" -> return "Please enter a valid email address."
            "ERROR_EMAIL_ALREADY_IN_USE" ->
                return "An account with this email already exists. Try signing in or reset your password."
            "ERROR_WEAK_PASSWORD" -> return "Password must be at least 6 characters."
            "ERROR_TOO_MANY_REQUESTS", "TOO_MANY_ATTEMPTS_TRY_LATER", "ERROR_TOO_MANY_ATTEMPTS_TRY_LATER" ->
                return "Too many attempts. Please wait a few minutes and try again."
            "ERROR_NETWORK_REQUEST_FAILED" ->
                return "No internet connection. Check your network and try again."
            "ERROR_USER_DISABLED" -> return "This account has been disabled. Contact the RegPulse admin."
            "ERROR_EXPIRED_ACTION_CODE", "ERROR_INVALID_ACTION_CODE" ->
                return "Couldn't use this link. It may have expired or already been used."
        }
    }
    return when (e) {
        is FirebaseAuthUserCollisionException ->
            "An account with this email already exists. Try signing in or reset your password."
        is FirebaseTooManyRequestsException ->
            "Too many attempts. Please wait a few minutes and try again."
        is FirebaseNetworkException, is UnknownHostException, is SocketException,
        is SocketTimeoutException ->
            "No internet connection. Check your network and try again."
        is FirebaseFirestoreException -> when (e.code) {
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                "No internet connection. Check your network and try again."
            FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ->
                "Too many attempts. Please wait a few minutes and try again."
            else -> null
        }
        else -> null
    }
}

/** Pure mapping: Firebase errors use error codes and exception types, never Firebase message text. */
fun mapAuthError(error: Throwable): AuthErrorInfo {
    if (error is CancellationException) return AuthErrorInfo(AUTH_GENERIC_ERROR)
    val seen = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
    var current: Throwable? = error
    while (current != null && seen.add(current)) {
        val message = knownAuthError(current)
        if (message != null) return AuthErrorInfo(message)
        current = current.cause
    }
    val rawCode = when (error) {
        is FirebaseAuthException -> error.errorCode
        is FirebaseFirestoreException -> "FIRESTORE_" + error.code.name
        else -> error.javaClass.simpleName
    }
    val safeCode = if (Regex("[A-Za-z0-9_]{1,80}").matches(rawCode)) rawCode else "UNKNOWN"
    return AuthErrorInfo(AUTH_GENERIC_ERROR, safeCode)
}

class AuthReportedError(code: String) : Exception("Authentication error: $code")

fun authErrorMessage(error: Throwable): String {
    val mapped = mapAuthError(error)
    mapped.logCode?.let { code ->
        val sanitized = AuthReportedError(code)
        sanitized.stackTrace = error.stackTrace
        SafeLog.recordNonFatal("Auth", sanitized)
    }
    return mapped.message
}
