package com.fdaranews.app

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.crashlytics.FirebaseCrashlytics
import kotlinx.coroutines.delay

/** Local flag so the home-screen widget and background alerts don't show content to unapproved users. */
object AccessPrefs {
    private const val PREFS = "regpulse_access"
    private const val KEY = "granted"
    private const val KEY_LAST_UID = "last_uid"
    fun isGranted(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)
    fun setGranted(context: Context, granted: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, granted).apply()
    }
    fun lastUid(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LAST_UID, null)
    fun setLastUid(context: Context, uid: String?) {
        val ed = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (uid == null) ed.remove(KEY_LAST_UID) else ed.putString(KEY_LAST_UID, uid)
        ed.apply()
    }
}

/** Decides whether the main app content may be shown, passing the user's effective role. */
@Composable
fun AccessRoot(content: @Composable (userRole: String) -> Unit) {
    val context = LocalContext.current
    var authReady by remember { mutableStateOf(false) }
    var user by remember { mutableStateOf<FirebaseUser?>(null) }
    var verified by remember { mutableStateOf(false) }
    var profileLoaded by remember { mutableStateOf(false) }
    var profileExists by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var role by remember { mutableStateOf("viewer") }
    var profileError by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableStateOf(0) }

    DisposableEffect(Unit) {
        val l = AccessRepo.addAuthListener { u ->
            user = u
            verified = u?.isEmailVerified ?: false
            authReady = true
            try {
                // Set Crashlytics user ID to Firebase UID only (never email).
                FirebaseCrashlytics.getInstance().setUserId(u?.uid ?: "")
            } catch (_: Exception) {}
        }
        onDispose { AccessRepo.removeAuthListener(l) }
    }

    val uid = user?.uid
    val isAdminEmail = AccessGate.isAdminEmail(user?.email)

    DisposableEffect(uid, isAdminEmail, retryTick) {
        profileLoaded = false; profileExists = false; status = null; role = "viewer"; profileError = null
        val u = user
        val reg = if (u != null && !isAdminEmail) {
            AccessRepo.listenOwnProfile(u.uid) { snap ->
                profileExists = snap.exists
                status = snap.status
                role = snap.role
                profileError = snap.error
                profileLoaded = true
            }
        } else null
        onDispose { reg?.remove() }
    }

    LaunchedEffect(uid, isAdminEmail, profileLoaded, profileExists, profileError) {
        val u = user
        if (u != null && !isAdminEmail && profileLoaded && !profileExists && profileError == null) {
            try { AccessRepo.ensureProfile(u) } catch (_: Exception) {}
        }
    }

    LaunchedEffect(uid, isAdminEmail, verified) {
        if (uid != null && isAdminEmail && !verified) {
            while (true) {
                delay(5000)
                try {
                    val fresh = AccessRepo.reloadUser()
                    if (fresh?.isEmailVerified == true) { user = fresh; verified = true; break }
                } catch (_: Exception) {}
            }
        }
    }

    val resolvedScreen = if (!authReady) AccessGate.Screen.LOADING else AccessGate.screenFor(
        signedIn = user != null,
        email = user?.email,
        emailVerified = verified,
        profileLoaded = profileLoaded,
        profileExists = profileExists,
        status = status,
        profileError = profileError != null,
    )
    // Sign-up signs the new user in before the invite code is redeemed. Keep the Create account
    // screen composed until sign-up finishes, otherwise it is disposed and its work cancelled.
    val screen = if (SignUpProgress.active) AccessGate.Screen.SIGN_IN else resolvedScreen

    LaunchedEffect(authReady, uid) {
        if (!authReady) return@LaunchedEffect
        val prev = AccessPrefs.lastUid(context)
        if (prev != null && prev != uid) {
            Store(context).clearUserLocalData(context)
        }
        AccessPrefs.setLastUid(context, uid)
    }

    LaunchedEffect(screen, uid) {
        if (authReady) AccessPrefs.setGranted(context, screen == AccessGate.Screen.APP)
        if (screen == AccessGate.Screen.APP && uid != null && !isAdminEmail) {
            AccessRepo.touchLastActive(context, uid)
        }
    }

    when (screen) {
        AccessGate.Screen.LOADING -> LoadingScreen()
        AccessGate.Screen.SIGN_IN -> AuthFlow()
        AccessGate.Screen.VERIFY_EMAIL -> user?.let { u ->
            VerifyEmailScreen(u) { fresh -> if (fresh != null) { user = fresh; verified = fresh.isEmailVerified } }
        } ?: AuthFlow()
        AccessGate.Screen.PENDING -> user?.let { PendingScreen(it, profileExists) { retryTick++ } } ?: AuthFlow()
        AccessGate.Screen.BLOCKED -> user?.let { BlockedScreen(it) } ?: AuthFlow()
        AccessGate.Screen.PROFILE_ERROR -> ProfileErrorScreen(profileError) { retryTick++ }
        AccessGate.Screen.APP -> content(if (isAdminEmail && verified) "admin" else role)
    }
}
