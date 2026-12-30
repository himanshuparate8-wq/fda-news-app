package com.fdaranews.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.Timestamp
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

object AccountInfo {
    fun initials(name: String?, email: String?): String {
        val n = name?.trim().orEmpty()
        val base = n.ifEmpty { email?.substringBefore("@")?.replace(Regex("[._+-]+"), " ")?.trim().orEmpty() }
        val words = base.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return "?"
        val first = words.first().first().uppercaseChar().toString()
        val last = if (words.size > 1) words.last().first().uppercaseChar().toString() else ""
        return first + last
    }

    fun roleLabel(role: String?, isAdmin: Boolean): String = when {
        isAdmin -> "Admin"
        role?.trim()?.equals("editor", true) == true -> "Editor"
        else -> "Viewer"
    }

    fun status(status: String?, isAdmin: Boolean): String = when {
        isAdmin -> AccessGate.APPROVED
        status?.trim()?.equals(AccessGate.APPROVED, true) == true -> AccessGate.APPROVED
        status?.trim()?.equals(AccessGate.BLOCKED, true) == true -> AccessGate.BLOCKED
        else -> AccessGate.PENDING
    }

    fun statusLabel(status: String?, isAdmin: Boolean): String = when (status(status, isAdmin)) {
        AccessGate.APPROVED -> "Approved"
        AccessGate.BLOCKED -> "Blocked"
        else -> "Pending"
    }

    fun validateName(name: String): String? = when {
        name.trim().isEmpty() -> "Please enter your name."
        name.trim().length > 80 -> "Name must be 80 characters or fewer."
        else -> null
    }

    fun validatePassword(current: String, next: String, confirm: String): String? = when {
        current.isEmpty() -> "Enter your current password."
        next.length < 6 -> "New password must be at least 6 characters."
        next != confirm -> "New passwords do not match."
        next == current -> "New password must be different from your current password."
        else -> null
    }
}

data class AccountDetails(
    val name: String = "",
    val email: String = "",
    val role: String = "viewer",
    val status: String? = null,
    val isAdmin: Boolean = false,
    val emailVerified: Boolean = false,
    val memberSince: Long = 0L,
    val lastActive: Long = 0L,
    val inviteCode: String = "",
)

@Composable
private fun AccountAvatar(initials: String, size: Int) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(Color(0xFF14243A)),
        contentAlignment = Alignment.Center
    ) {
        Text(initials, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = if (size >= 56) 20.sp else 14.sp)
    }
}

@Composable
fun AccountRow(name: String, email: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(RegRadius.card),
        border = regBorder(),
        modifier = Modifier.fillMaxWidth().padding(horizontal = RegSpacing.lg, vertical = RegSpacing.sm)
            .clip(RoundedCornerShape(RegRadius.card)).clickable(onClickLabel = "Open account", onClick = onClick)
    ) {
        Row(
            Modifier.padding(RegSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RegSpacing.md)
        ) {
            AccountAvatar(AccountInfo.initials(name, email), 40)
            Column(Modifier.weight(1f)) {
                Text("Account · " + name.ifBlank { "My profile" }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(email, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.KeyboardArrowRight, contentDescription = null, tint = colors.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(onClose: () -> Unit, onOpenAdmin: () -> Unit, onNameChanged: (String) -> Unit) {
    val user = AccessRepo.currentUser()
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    val admin = user?.let { AccessGate.isAdmin(it.email, it.isEmailVerified) } ?: false

    var details by remember(user?.uid) {
        mutableStateOf(AccountDetails(
            name = user?.displayName.orEmpty(),
            email = user?.email.orEmpty(),
            isAdmin = admin,
            emailVerified = user?.isEmailVerified ?: false,
            memberSince = user?.metadata?.creationTimestamp ?: 0L,
            lastActive = if (admin) (user?.metadata?.lastSignInTimestamp ?: 0L) else 0L,
        ))
    }
    var loadError by remember { mutableStateOf<String?>(null) }
    var editName by remember { mutableStateOf(false) }
    var changePassword by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var dialogError by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }

    DisposableEffect(user?.uid) {
        val reg = user?.let { u ->
            FirebaseFirestore.getInstance().collection("users").document(u.uid).addSnapshotListener { d, e ->
                if (e != null) {
                    loadError = "Couldn't load account details. " + AccessRepo.friendlyError(e)
                } else if (d != null && d.exists()) {
                    loadError = null
                    details = AccountDetails(
                        name = d.getString("name")?.takeIf { it.isNotBlank() } ?: u.displayName.orEmpty(),
                        email = u.email ?: d.getString("email").orEmpty(),
                        role = d.getString("role") ?: "viewer",
                        status = d.getString("status"),
                        isAdmin = admin,
                        emailVerified = u.isEmailVerified,
                        memberSince = (d.get("createdAt") as? Timestamp)?.toDate()?.time ?: (u.metadata?.creationTimestamp ?: 0L),
                        lastActive = (d.get("lastActive") as? Timestamp)?.toDate()?.time
                            ?: if (admin) (u.metadata?.lastSignInTimestamp ?: 0L) else 0L,
                        inviteCode = d.getString("inviteCode").orEmpty(),
                    )
                }
            }
        }
        onDispose { reg?.remove() }
    }

    fun closeDialogs() {
        if (busy) return
        editName = false; changePassword = false; dialogError = null
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                    navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") } },
                    title = { Text("Account", style = MaterialTheme.typography.titleLarge) }
                )
                HorizontalDivider(thickness = 1.dp, color = sem.border)
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 680.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(RegSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(RegSpacing.md)
            ) {
                Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(RegSpacing.lg), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RegSpacing.md)) {
                            AccountAvatar(AccountInfo.initials(details.name, details.email), 56)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(details.name.ifBlank { "My profile" }, style = MaterialTheme.typography.titleLarge)
                                Text(details.email, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                Spacer(Modifier.height(4.dp))
                                val st = AccountInfo.status(details.status, details.isAdmin)
                                val (bg, fg) = when (st) {
                                    AccessGate.APPROVED -> sem.positiveContainer to sem.positive
                                    AccessGate.BLOCKED -> sem.criticalContainer to sem.critical
                                    else -> sem.importantContainer to sem.important
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                                    Text(AccountInfo.roleLabel(details.role, details.isAdmin), style = MaterialTheme.typography.labelLarge)
                                    Box(Modifier.clip(RoundedCornerShape(RegRadius.chip)).background(bg).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                        Text(AccountInfo.statusLabel(details.status, details.isAdmin), style = MaterialTheme.typography.labelSmall, color = fg, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        if (AccessGate.isAdminEmail(details.email)) {
                            AccountDetail("Admin email", if (details.emailVerified) "Verified" else "Not verified")
                        }
                        AccountDetail("Member since", if (details.memberSince > 0) Feeds.formatIst(details.memberSince) else "—")
                        AccountDetail("Last active", if (details.lastActive > 0) Feeds.formatIst(details.lastActive) else "—")
                        if (details.inviteCode.isNotBlank()) AccountDetail("Invite code used", details.inviteCode)
                    }
                }
                loadError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.error) }
                message?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = if (messageIsError) colors.error else sem.positive)
                }
                Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                    Column {
                        if (admin) {
                            AccountAction("Admin · User access") { onOpenAdmin() }
                            HorizontalDivider(thickness = 1.dp, color = sem.border)
                        }
                        AccountAction("Edit display name") { if (!busy) { dialogError = null; message = null; editName = true } }
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        AccountAction("Change password") { if (!busy) { dialogError = null; message = null; changePassword = true } }
                        HorizontalDivider(thickness = 1.dp, color = sem.border)
                        AccountAction("Send password reset email") {
                            if (!busy) {
                                val email = user?.email
                                if (email.isNullOrBlank()) {
                                    message = "No email address is available for this account."; messageIsError = true
                                } else {
                                    busy = true; message = null
                                    scope.launch {
                                        try {
                                            AccessRepo.sendPasswordReset(email)
                                            message = "Password reset email sent to " + email + ". Check your inbox and spam folder."
                                            messageIsError = false
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            message = AccessRepo.friendlyError(e); messageIsError = true
                                        } finally { busy = false }
                                    }
                                }
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { confirmSignOut = true },
                    enabled = !busy,
                    shape = RoundedCornerShape(RegRadius.button),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = RegSpacing.minTouchTarget)
                ) { Text("Sign out", color = colors.error) }
            }
        }
    }

    if (editName) {
        var draft by remember { mutableStateOf(details.name) }
        AlertDialog(
            onDismissRequest = { closeDialogs() },
            title = { Text("Edit display name") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft, onValueChange = { draft = it; dialogError = null },
                        label = { Text("Display name") }, singleLine = true,
                        enabled = !busy, shape = RoundedCornerShape(RegRadius.card), modifier = Modifier.fillMaxWidth()
                    )
                    dialogError?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    val v = AccountInfo.validateName(draft)
                    if (v != null) { dialogError = v; return@TextButton }
                    val u = AccessRepo.currentUser() ?: return@TextButton
                    busy = true
                    scope.launch {
                        try {
                            val n = draft.trim()
                            val ref = FirebaseFirestore.getInstance().collection("users").document(u.uid)
                            val saved = withTimeoutOrNull(15000L) {
                                val snap = ref.get().await()
                                u.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(n).build()).await()
                                if (snap.exists()) ref.update("name", n).await()
                                true
                            }
                            if (saved == true) {
                                details = details.copy(name = n)
                                onNameChanged(n)
                                editName = false
                                message = "Display name updated."; messageIsError = false
                            } else {
                                dialogError = "The update is taking too long. Check your internet connection and try again."
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            dialogError = AccessRepo.friendlyError(e)
                        } finally { busy = false }
                    }
                }) { Text(if (busy) "Saving…" else "Save") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { closeDialogs() }) { Text("Cancel") } }
        )
    }

    if (changePassword) {
        var current by remember { mutableStateOf("") }
        var next by remember { mutableStateOf("") }
        var confirm by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { closeDialogs() },
            title = { Text("Change password") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccountPasswordField(current, { current = it; dialogError = null }, "Current password", !busy)
                    AccountPasswordField(next, { next = it; dialogError = null }, "New password (min. 6 characters)", !busy)
                    AccountPasswordField(confirm, { confirm = it; dialogError = null }, "Confirm new password", !busy)
                    dialogError?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    val v = AccountInfo.validatePassword(current, next, confirm)
                    if (v != null) { dialogError = v; return@TextButton }
                    val u = AccessRepo.currentUser() ?: return@TextButton
                    val email = u.email
                    if (email.isNullOrBlank()) { dialogError = "No email address is available for this account."; return@TextButton }
                    busy = true
                    scope.launch {
                        var reauthenticated = false
                        try {
                            u.reauthenticate(EmailAuthProvider.getCredential(email, current)).await()
                            reauthenticated = true
                            u.updatePassword(next).await()
                            current = ""; next = ""; confirm = ""
                            changePassword = false
                            dialogError = null
                            message = "Password changed."; messageIsError = false
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            val m = e.message.orEmpty() + " " + ((e as? FirebaseAuthException)?.errorCode ?: "")
                            dialogError = when {
                                !reauthenticated && (m.contains("credential", true) || m.contains("WRONG_PASSWORD", true) ||
                                    m.contains("INVALID_PASSWORD", true) || m.contains("password is invalid", true)) ->
                                    "Current password is incorrect."
                                m.contains("WEAK_PASSWORD", true) || m.contains("weak", true) ->
                                    "The new password is too weak. Choose a stronger password."
                                m.contains("recent", true) -> "For security, sign out and sign in again, then change your password."
                                else -> AccessRepo.friendlyError(e)
                            }
                        } finally { busy = false }
                    }
                }) { Text(if (busy) "Changing…" else "Change password") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { closeDialogs() }) { Text("Cancel") } }
        )
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Sign out?") },
            text = { Text("You will need to sign in again to access RegPulse.") },
            confirmButton = { TextButton(onClick = { confirmSignOut = false; AccessRepo.signOut() }) { Text("Sign out", color = colors.error) } },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AccountDetail(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RegSpacing.md)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun AccountAction(label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = RegSpacing.minTouchTarget).clickable(onClick = onClick)
            .padding(horizontal = RegSpacing.lg, vertical = RegSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Icon(Icons.Default.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AccountPasswordField(value: String, onChange: (String) -> Unit, label: String, enabled: Boolean) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true, enabled = enabled,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        shape = RoundedCornerShape(RegRadius.card), modifier = Modifier.fillMaxWidth()
    )
}
