package com.fdaranews.app

/**
 * Pure access-control logic (no Android / Firebase classes) so it can be unit tested.
 * Non-admin users: admin approval is the ONLY gate (no email verification required).
 * Admin (himanshu.parate8@gmail.com): must have a verified email.
 */
object AccessGate {
    const val ADMIN_EMAIL = "himanshu.parate8@gmail.com"

    const val PENDING = "pending"
    const val APPROVED = "approved"
    const val BLOCKED = "blocked"

    enum class Screen { LOADING, SIGN_IN, VERIFY_EMAIL, PENDING, BLOCKED, PROFILE_ERROR, APP }

    fun isAdminEmail(email: String?): Boolean =
        email != null && email.trim().equals(ADMIN_EMAIL, ignoreCase = true)

    fun isAdmin(email: String?, emailVerified: Boolean): Boolean =
        emailVerified && isAdminEmail(email)

    fun screenFor(
        signedIn: Boolean,
        email: String?,
        emailVerified: Boolean,
        profileLoaded: Boolean,
        profileExists: Boolean,
        status: String?,
        profileError: Boolean = false,
    ): Screen {
        if (!signedIn) return Screen.SIGN_IN
        if (isAdminEmail(email)) {
            return if (emailVerified) Screen.APP else Screen.VERIFY_EMAIL
        }
        // Regular users: admin approval is the only gate (no email verification required).
        if (!profileLoaded) return Screen.LOADING
        if (profileError) return Screen.PROFILE_ERROR
        if (!profileExists) return Screen.PENDING
        return when (status?.trim()?.lowercase()) {
            APPROVED -> Screen.APP
            BLOCKED -> Screen.BLOCKED
            else -> Screen.PENDING
        }
    }

    fun isValidEmail(email: String): Boolean {
        val e = email.trim()
        return e.length in 5..254 && Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(e)
    }

    fun validateSignUp(name: String, email: String, password: String, confirm: String): String? = when {
        name.trim().isEmpty() -> "Please enter your name."
        !isValidEmail(email) -> "Please enter a valid email address."
        password.length < 6 -> "Password must be at least 6 characters."
        password != confirm -> "Passwords do not match."
        else -> null
    }
}
