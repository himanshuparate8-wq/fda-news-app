package com.fdaranews.app

import android.content.Context
import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.auth.ActionCodeResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.SecureRandom

@Immutable
data class UserProfile(
    val uid: String,
    val email: String,
    val name: String,
    val status: String,
    val role: String,
    val createdAtMillis: Long,
    val inviteCode: String = "",
    val lastActiveMillis: Long = 0L,
)

@Immutable
data class InviteCode(
    val code: String,
    val active: Boolean,
    val uses: Long,
    val maxUses: Long,
    val createdAtMillis: Long,
)

data class ProfileSnapshot(
    val exists: Boolean,
    val status: String?,
    val role: String = "viewer",
    val error: String? = null,
)

/** Thin wrapper around Firebase Auth + Firestore. All calls are safe to run from coroutines. */
object AccessRepo {
    private val auth get() = FirebaseAuth.getInstance()
    private val db get() = FirebaseFirestore.getInstance()
    private val rng = SecureRandom()

    fun currentUser(): FirebaseUser? = auth.currentUser

    fun addAuthListener(onChange: (FirebaseUser?) -> Unit): FirebaseAuth.AuthStateListener {
        val l = FirebaseAuth.AuthStateListener { onChange(it.currentUser) }
        auth.addAuthStateListener(l)
        return l
    }

    fun removeAuthListener(l: FirebaseAuth.AuthStateListener) = auth.removeAuthStateListener(l)

    fun signOut() = auth.signOut()

    suspend fun signIn(email: String, password: String) {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
    }

    /**
     * Sign up with required invite code (admin email exempt).
     * Creates Auth account, atomically redeems invite code in Firestore, then writes pending users/{uid}.
     * If invite code is invalid/inactive/exhausted, deletes the just-created Auth account and throws.
     *
     * Runs in a NonCancellable context: creating the Auth account signs the user in, which makes
     * AccessRoot swap the auth screens for the loading/pending screen. That used to dispose
     * SignUpScreen and cancel its coroutine in the middle of the invite transaction, so the code was
     * never redeemed and the half-created account was left behind or signed out.
     */
    suspend fun signUp(name: String, email: String, password: String, inviteCodeRaw: String = ""): Unit =
        withContext(NonCancellable) {
            val cleanEmail = email.trim()
            val isAdminEmail = AccessGate.isAdminEmail(cleanEmail)
            val cleanCode = inviteCodeRaw.trim().uppercase()
            if (!isAdminEmail && cleanCode.isEmpty()) {
                throw SignUpException(SignUpStage.VALIDATE, IllegalArgumentException("An invite code from the administrator is required to sign up."))
            }

            val res = try {
                auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            } catch (e: Exception) {
                throw SignUpException(SignUpStage.CREATE_ACCOUNT, e)
            }
            val user = res.user ?: throw SignUpException(SignUpStage.CREATE_ACCOUNT, IllegalStateException("Firebase returned no user after sign-up."))

            if (!isAdminEmail) {
                try {
                    val codeRef = db.collection("codes").document(cleanCode)
                    db.runTransaction { tx ->
                        val snap = tx.get(codeRef)
                        if (!snap.exists()) throw IllegalArgumentException("Invalid invite code.")
                        val active = snap.getBoolean("active") ?: false
                        val uses = snap.getLong("uses") ?: 0L
                        val maxUses = snap.getLong("maxUses") ?: 1L
                        if (!active || uses >= maxUses) throw IllegalArgumentException("This invite code is revoked or has reached its maximum uses.")
                        tx.update(codeRef, "uses", uses + 1L)
                    }.await()
                } catch (e: Exception) {
                    // Roll back the just-created account so a failed invite doesn't leave an orphan login.
                    try { user.delete().await() } catch (deleteError: Exception) {
                        SafeLog.recordNonFatal("SignUp.rollback", AuthReportedError(signUpErrorCode(deleteError)))
                    }
                    auth.signOut()
                    throw SignUpException(SignUpStage.REDEEM_INVITE, e)
                }
            }

            try {
                user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build()).await()
            } catch (e: Exception) {
                SafeLog.recordNonFatal("SignUp.displayName", AuthReportedError(signUpErrorCode(e)))
            }
            if (isAdminEmail) {
                try { user.sendEmailVerification().await() } catch (e: Exception) {
                    SafeLog.recordNonFatal("SignUp.verificationEmail", AuthReportedError(signUpErrorCode(e)))
                }
            }
            // The account and invite are already committed. If the profile write fails, AccessRoot
            // creates the pending profile itself, so record the failure instead of failing sign-up.
            try { ensureProfile(user, name.trim(), if (isAdminEmail) "" else cleanCode) } catch (e: Exception) {
                SafeLog.recordNonFatal("SignUp.profile", AuthReportedError(signUpErrorCode(e)))
            }
        }

    suspend fun sendPasswordReset(email: String) {
        auth.sendPasswordResetEmail(email.trim()).await()
    }

    suspend fun sendVerification() {
        auth.currentUser?.sendEmailVerification()?.await()
    }

    suspend fun applyVerificationLink(link: String): FirebaseUser? {
        val code = VerificationLink.codeFrom(link)
            ?: throw IllegalArgumentException("Paste the complete verification link from your newest RegPulse email.")
        val check = auth.checkActionCode(code).await()
        val user = auth.currentUser ?: throw IllegalStateException("Please sign in again.")
        if (check.operation != ActionCodeResult.VERIFY_EMAIL ||
            !check.getData(ActionCodeResult.EMAIL).orEmpty().equals(user.email, ignoreCase = true)
        ) {
            throw IllegalArgumentException("This verification link is for a different account.")
        }
        auth.applyActionCode(code).await()
        return reloadUser()
    }

    suspend fun reloadUser(): FirebaseUser? {
        val u = auth.currentUser ?: return null
        u.reload().await()
        val fresh = auth.currentUser
        try { fresh?.getIdToken(true)?.await() } catch (_: Exception) {}
        return fresh
    }

    /** Creates users/{uid} as pending/viewer if missing. */
    suspend fun ensureProfile(user: FirebaseUser, name: String? = null, inviteCode: String = "") {
        val ref = db.collection("users").document(user.uid)
        val snap = ref.get().await()
        if (snap.exists()) return
        val data = hashMapOf<String, Any?>(
            "email" to (user.email ?: "").lowercase(),
            "name" to (name ?: user.displayName ?: ""),
            "status" to AccessGate.PENDING,
            "role" to "viewer",
            "inviteCode" to inviteCode,
            "createdAt" to FieldValue.serverTimestamp(),
            "approvedAt" to null,
            "lastActive" to FieldValue.serverTimestamp(),
        )
        ref.set(data).await()
    }

    /** Updates users/{uid}.lastActive at most once per hour. */
    suspend fun touchLastActive(context: Context, uid: String) {
        val prefs = context.getSharedPreferences("regpulse_access", Context.MODE_PRIVATE)
        val last = prefs.getLong("last_active_sent_$uid", 0L)
        val now = System.currentTimeMillis()
        if (now - last < 60L * 60L * 1000L) return
        try {
            db.collection("users").document(uid).update("lastActive", FieldValue.serverTimestamp()).await()
            prefs.edit().putLong("last_active_sent_$uid", now).apply()
        } catch (_: Exception) {}
    }

    fun listenOwnProfile(uid: String, onChange: (ProfileSnapshot) -> Unit): ListenerRegistration =
        db.collection("users").document(uid).addSnapshotListener { snap, err ->
            if (err != null) onChange(ProfileSnapshot(false, null, "viewer", friendlyError(err)))
            else if (snap == null || !snap.exists()) onChange(ProfileSnapshot(false, null, "viewer"))
            else onChange(ProfileSnapshot(true, snap.getString("status"), snap.getString("role") ?: "viewer"))
        }

    fun listenAllUsers(onChange: (List<UserProfile>?, String?) -> Unit): ListenerRegistration =
        db.collection("users").addSnapshotListener { snap, err ->
            if (err != null) { onChange(null, friendlyError(err)); return@addSnapshotListener }
            val list = snap?.documents?.map { d ->
                UserProfile(
                    uid = d.id,
                    email = d.getString("email") ?: "",
                    name = d.getString("name") ?: "",
                    status = d.getString("status") ?: AccessGate.PENDING,
                    role = d.getString("role") ?: "viewer",
                    createdAtMillis = (d.get("createdAt") as? Timestamp)?.toDate()?.time ?: 0L,
                    inviteCode = d.getString("inviteCode") ?: "",
                    lastActiveMillis = (d.get("lastActive") as? Timestamp)?.toDate()?.time ?: 0L,
                )
            } ?: emptyList()
            onChange(list.sortedByDescending { it.createdAtMillis }, null)
        }

    suspend fun setStatus(uid: String, status: String) {
        val data = hashMapOf<String, Any>(
            "status" to status,
            "approvedAt" to if (status == AccessGate.APPROVED) FieldValue.serverTimestamp() else FieldValue.delete(),
        )
        db.collection("users").document(uid).update(data).await()
    }

    suspend fun setRole(uid: String, role: String) {
        db.collection("users").document(uid).update("role", role).await()
    }

    suspend fun removeUser(uid: String) {
        db.collection("users").document(uid).delete().await()
    }

    // Invite codes (admin only)
    fun generateCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return "RP-" + (1..6).map { chars[rng.nextInt(chars.length)] }.joinToString("")
    }

    suspend fun createInviteCode(code: String, maxUses: Long) {
        val clean = code.trim().uppercase()
        require(clean.length in 4..24) { "Code must be 4–24 characters." }
        val data = hashMapOf<String, Any>(
            "active" to true,
            "uses" to 0L,
            "maxUses" to maxUses.coerceIn(1L, 500L),
            "createdAt" to FieldValue.serverTimestamp(),
        )
        db.collection("codes").document(clean).set(data).await()
    }

    suspend fun setInviteCodeActive(code: String, active: Boolean) {
        db.collection("codes").document(code).update("active", active).await()
    }

    suspend fun deleteInviteCode(code: String) {
        db.collection("codes").document(code).delete().await()
    }

    fun listenInviteCodes(onChange: (List<InviteCode>?, String?) -> Unit): ListenerRegistration =
        db.collection("codes").addSnapshotListener { snap, err ->
            if (err != null) { onChange(null, friendlyError(err)); return@addSnapshotListener }
            val list = snap?.documents?.map { d ->
                InviteCode(
                    code = d.id,
                    active = d.getBoolean("active") ?: false,
                    uses = d.getLong("uses") ?: 0L,
                    maxUses = d.getLong("maxUses") ?: 1L,
                    createdAtMillis = (d.get("createdAt") as? Timestamp)?.toDate()?.time ?: 0L,
                )
            } ?: emptyList()
            onChange(list.sortedByDescending { it.createdAtMillis }, null)
        }

    fun friendlyError(e: Throwable): String {
        val m = e.message ?: ""
        return when {
            e is IllegalArgumentException -> m
            m.contains("INVALID_LOGIN_CREDENTIALS", true) || m.contains("password is invalid", true) ||
                m.contains("no user record", true) || m.contains("INVALID_PASSWORD", true) ||
                m.contains("EMAIL_NOT_FOUND", true) -> "Incorrect email or password."
            m.contains("email address is already in use", true) -> "An account with this email already exists. Please sign in."
            m.contains("badly formatted", true) -> "Please enter a valid email address."
            m.contains("network error", true) || m.contains("Unable to resolve host", true) ||
                m.contains("offline", true) || m.contains("UNAVAILABLE", true) -> "Network error. Check your internet connection and try again."
            m.contains("too many", true) || m.contains("TOO_MANY", true) -> "Too many attempts. Please wait a few minutes and try again."
            m.contains("PERMISSION_DENIED", true) || m.contains("permission", true) -> "Access denied by server rules."
            m.contains("disabled", true) -> "This account has been disabled."
            else -> m.ifBlank { "Something went wrong. Please try again." }
        }
    }
}
