package com.fdaranews.app

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import android.widget.Toast
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

private enum class AuthPage { SIGN_IN, SIGN_UP, RESET }

@Composable
private fun AuthScaffold(content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxSize().background(colors.background).systemBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = RegSpacing.xxl, vertical = RegSpacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            BrandLogo(sizeDp = 56)
            Spacer(Modifier.height(RegSpacing.md))
            Text("RegPulse", style = MaterialTheme.typography.headlineMedium, color = colors.onBackground)
            Text(
                "Global regulatory intelligence, by approval only",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(RegSpacing.xl))
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(RegRadius.card),
                border = regBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier.padding(RegSpacing.xl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    content = content
                )
            }
        }
    }
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        shape = RoundedCornerShape(RegRadius.card),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
fun AuthFlow() {
    var page by remember { mutableStateOf(AuthPage.SIGN_IN) }
    when (page) {
        AuthPage.SIGN_IN -> SignInScreen(onCreate = { page = AuthPage.SIGN_UP }, onForgot = { page = AuthPage.RESET })
        AuthPage.SIGN_UP -> SignUpScreen(onBack = { page = AuthPage.SIGN_IN })
        AuthPage.RESET -> ResetScreen(onBack = { page = AuthPage.SIGN_IN })
    }
}

@Composable
private fun SignInScreen(onCreate: () -> Unit, onForgot: () -> Unit) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AuthScaffold {
        Text("Sign in", style = MaterialTheme.typography.titleLarge, modifier = Modifier.align(Alignment.Start))
        Spacer(Modifier.height(RegSpacing.md))
        OutlinedTextField(
            value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            shape = RoundedCornerShape(RegRadius.card),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(RegSpacing.sm))
        PasswordField(password, { password = it }, "Password")
        error?.let {
            Spacer(Modifier.height(RegSpacing.sm))
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(RegSpacing.lg))
        Button(
            enabled = !busy && email.isNotBlank() && password.isNotEmpty(),
            shape = RoundedCornerShape(RegRadius.button),
            onClick = {
                busy = true; error = null
                scope.launch {
                    try { AccessRepo.signIn(email, password) } catch (e: Exception) { error = AccessRepo.friendlyError(e) }
                    busy = false
                }
            },
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = RegSpacing.minTouchTarget)
        ) { Text(if (busy) "Signing in…" else "Sign in") }
        TextButton(onClick = onForgot) { Text("Forgot password?") }
        HorizontalDivider(Modifier.padding(vertical = RegSpacing.sm), color = LocalRegColors.current.border)
        Text("New here?", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(RegSpacing.xs))
        OutlinedButton(
            onClick = onCreate,
            shape = RoundedCornerShape(RegRadius.button),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = RegSpacing.minTouchTarget)
        ) { Text("Create account") }
    }
}

@Composable
private fun SignUpScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var inviteCode by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AuthScaffold {
        Text("Create account", style = MaterialTheme.typography.titleLarge, modifier = Modifier.align(Alignment.Start))
        Spacer(Modifier.height(RegSpacing.xs))
        Text(
            "Your account will be pending until the administrator approves it.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.Start)
        )
        Spacer(Modifier.height(RegSpacing.md))
        OutlinedTextField(
            value = name, onValueChange = { name = it }, label = { Text("Full name") }, singleLine = true,
            shape = RoundedCornerShape(RegRadius.card), modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(RegSpacing.sm))
        OutlinedTextField(
            value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            shape = RoundedCornerShape(RegRadius.card), modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(RegSpacing.sm))
        PasswordField(password, { password = it }, "Password (min. 6 characters)")
        Spacer(Modifier.height(RegSpacing.sm))
        PasswordField(confirm, { confirm = it }, "Confirm password")
        if (!AccessGate.isAdminEmail(email)) {
            Spacer(Modifier.height(RegSpacing.sm))
            OutlinedTextField(
                value = inviteCode, onValueChange = { inviteCode = it.uppercase() },
                label = { Text("Invite code (from admin)") }, singleLine = true,
                shape = RoundedCornerShape(RegRadius.card), modifier = Modifier.fillMaxWidth()
            )
        }
        error?.let {
            Spacer(Modifier.height(RegSpacing.sm))
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(RegSpacing.lg))
        Button(
            enabled = !busy,
            shape = RoundedCornerShape(RegRadius.button),
            onClick = {
                val v = AccessGate.validateSignUp(name, email, password, confirm)
                if (v != null) { error = v; return@Button }
                busy = true; error = null
                scope.launch {
                    try { AccessRepo.signUp(name, email, password, inviteCode) } catch (e: Exception) { error = AccessRepo.friendlyError(e) }
                    busy = false
                }
            },
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = RegSpacing.minTouchTarget)
        ) { Text(if (busy) "Creating…" else "Create account") }
        TextButton(onClick = onBack) { Text("Already have an account? Sign in") }
    }
}

@Composable
private fun ResetScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    AuthScaffold {
        Text("Reset password", style = MaterialTheme.typography.titleLarge, modifier = Modifier.align(Alignment.Start))
        Spacer(Modifier.height(RegSpacing.md))
        OutlinedTextField(
            value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            shape = RoundedCornerShape(RegRadius.card), modifier = Modifier.fillMaxWidth()
        )
        error?.let { Spacer(Modifier.height(RegSpacing.sm)); Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        message?.let { Spacer(Modifier.height(RegSpacing.sm)); Text(it, color = LocalRegColors.current.positive, style = MaterialTheme.typography.bodySmall) }
        Spacer(Modifier.height(RegSpacing.lg))
        Button(
            enabled = !busy && AccessGate.isValidEmail(email),
            shape = RoundedCornerShape(RegRadius.button),
            onClick = {
                busy = true; error = null; message = null
                scope.launch {
                    try {
                        AccessRepo.sendPasswordReset(email)
                        message = "If an account exists for this email, a reset link has been sent. Check your inbox and spam folder."
                    } catch (e: Exception) { error = AccessRepo.friendlyError(e) }
                    busy = false
                }
            },
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = RegSpacing.minTouchTarget)
        ) { Text(if (busy) "Sending…" else "Send reset link") }
        TextButton(onClick = onBack) { Text("Back to sign in") }
    }
}

@Composable
private fun StatusScaffold(title: String, body: String, content: @Composable ColumnScope.() -> Unit) {
    AuthScaffold {
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(RegSpacing.sm))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(RegSpacing.lg))
        content()
    }
}

@Composable
fun VerifyEmailScreen(user: FirebaseUser, onVerified: (FirebaseUser?) -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    StatusScaffold(
        "Verify admin email",
        "Admin access requires a verified email. Open the link sent to ${user.email ?: "your email"}, then tap \"I've verified\"."
    ) {
        message?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = LocalRegColors.current.accent, textAlign = TextAlign.Center)
            Spacer(Modifier.height(RegSpacing.sm))
        }
        Button(
            enabled = !busy,
            shape = RoundedCornerShape(RegRadius.button),
            onClick = {
                busy = true
                scope.launch {
                    try {
                        val fresh = AccessRepo.reloadUser()
                        if (fresh?.isEmailVerified == true) onVerified(fresh)
                        else message = "Not verified yet. Open the link in the email first."
                    } catch (e: Exception) { message = AccessRepo.friendlyError(e) }
                    busy = false
                }
            },
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = RegSpacing.minTouchTarget)
        ) { Text(if (busy) "Checking…" else "I've verified") }
        Spacer(Modifier.height(RegSpacing.sm))
        OutlinedButton(
            enabled = !busy,
            shape = RoundedCornerShape(RegRadius.button),
            onClick = {
                busy = true
                scope.launch {
                    try { AccessRepo.sendVerification(); message = "Verification email sent again." }
                    catch (e: Exception) { message = AccessRepo.friendlyError(e) }
                    busy = false
                }
            },
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = RegSpacing.minTouchTarget)
        ) { Text("Resend verification email") }
        Spacer(Modifier.height(RegSpacing.md))
        Text(
            "If the link shows an error, long-press the link in your newest email, copy it, and paste it below.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(RegSpacing.sm))
        var copiedLink by remember { mutableStateOf("") }
        OutlinedTextField(
            value = copiedLink, onValueChange = { copiedLink = it },
            label = { Text("Verification link") }, maxLines = 3,
            shape = RoundedCornerShape(RegRadius.card),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(RegSpacing.sm))
        OutlinedButton(
            enabled = !busy && copiedLink.isNotBlank(),
            shape = RoundedCornerShape(RegRadius.button),
            onClick = {
                busy = true; message = null
                scope.launch {
                    try {
                        val fresh = AccessRepo.applyVerificationLink(copiedLink)
                        if (fresh?.isEmailVerified == true) onVerified(fresh)
                        else message = "Not verified yet. Please try again or resend the email."
                    } catch (e: IllegalArgumentException) {
                        message = e.message
                    } catch (_: Exception) {
                        message = "Couldn't use this link. It may have expired or already been used."
                    }
                    busy = false
                }
            },
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = RegSpacing.minTouchTarget)
        ) { Text("Verify with copied link") }
        TextButton(onClick = { AccessRepo.signOut() }) { Text("Sign out") }
    }
}

@Composable
fun PendingScreen(user: FirebaseUser, profileExists: Boolean, onRefresh: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    StatusScaffold(
        "Waiting for approval",
        "Thanks, ${user.displayName?.takeIf { it.isNotBlank() } ?: user.email ?: ""}. Your account is pending administrator approval. This screen unlocks automatically once approved."
    ) {
        CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.5.dp)
        Spacer(Modifier.height(RegSpacing.md))
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = LocalRegColors.current.accent); Spacer(Modifier.height(RegSpacing.sm)) }
        Button(
            enabled = !busy,
            shape = RoundedCornerShape(RegRadius.button),
            onClick = {
                busy = true; message = null
                scope.launch {
                    try {
                        if (!profileExists) AccessRepo.ensureProfile(user)
                        onRefresh()
                        message = "Checked just now."
                    } catch (e: Exception) { message = AccessRepo.friendlyError(e) }
                    busy = false
                }
            },
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = RegSpacing.minTouchTarget)
        ) { Text(if (busy) "Checking…" else "Refresh status") }
        TextButton(onClick = { AccessRepo.signOut() }) { Text("Sign out") }
    }
}

@Composable
fun BlockedScreen(user: FirebaseUser) {
    StatusScaffold(
        "Access blocked",
        "The administrator has blocked access for ${user.email ?: "this account"}. Contact the administrator if you think this is a mistake."
    ) {
        OutlinedButton(
            onClick = { AccessRepo.signOut() },
            shape = RoundedCornerShape(RegRadius.button),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = RegSpacing.minTouchTarget)
        ) { Text("Sign out") }
    }
}

@Composable
fun ProfileErrorScreen(message: String?, onRetry: () -> Unit) {
    StatusScaffold("Couldn't check your access", message ?: "Please check your connection and try again.") {
        Button(
            onClick = onRetry,
            shape = RoundedCornerShape(RegRadius.button),
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = RegSpacing.minTouchTarget)
        ) { Text("Retry") }
        TextButton(onClick = { AccessRepo.signOut() }) { Text("Sign out") }
    }
}

@Composable
fun LoadingScreen() {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(strokeWidth = 2.5.dp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScreen(onClose: () -> Unit, initialTab: String = AccessGate.PENDING) {
    val scope = rememberCoroutineScope()
    var users by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var tab by remember(initialTab) { mutableStateOf(initialTab) }
    var codes by remember { mutableStateOf<List<InviteCode>>(emptyList()) }
    var showCreateCode by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf<UserProfile?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    val colors = MaterialTheme.colorScheme

    DisposableEffect(Unit) {
        val reg1 = AccessRepo.listenAllUsers { list, err ->
            if (err != null) error = err else { users = list ?: emptyList(); error = null }
            loaded = true
        }
        val reg2 = AccessRepo.listenInviteCodes { list, _ ->
            if (list != null) codes = list
        }
        onDispose { reg1.remove(); reg2.remove() }
    }

    fun act(block: suspend () -> Unit) {
        actionError = null
        scope.launch { try { block() } catch (e: Exception) { actionError = AccessRepo.friendlyError(e) } }
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") } },
                title = { Text("Admin · Users", style = MaterialTheme.typography.titleLarge) }
            )
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = RegSpacing.lg, vertical = RegSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)
            ) {
                for ((key, label) in listOf(AccessGate.PENDING to "Pending", AccessGate.APPROVED to "Approved", AccessGate.BLOCKED to "Blocked")) {
                    val n = users.count { bucket(it.status) == key }
                    FilterChip(
                        selected = tab == key,
                        onClick = { tab = key },
                        label = { Text("$label ($n)") },
                        shape = RoundedCornerShape(RegRadius.chip)
                    )
                }
                FilterChip(
                    selected = tab == "codes",
                    onClick = { tab = "codes" },
                    label = { Text("Codes (${codes.count { it.active }})") },
                    shape = RoundedCornerShape(RegRadius.chip)
                )
            }
            error?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = RegSpacing.lg)) }
            actionError?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = RegSpacing.lg)) }
            if (tab == "codes") {
                Column(Modifier.fillMaxSize().padding(horizontal = RegSpacing.lg, vertical = RegSpacing.sm), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                    Button(
                        onClick = { showCreateCode = true },
                        shape = RoundedCornerShape(RegRadius.button),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Create invite code") }
                    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                        items(codes, key = { it.code }) { c ->
                            Surface(color = colors.surface, shape = RoundedCornerShape(RegRadius.card), border = regBorder(), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(c.code, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                        Text(
                                            if (c.active) "${c.uses}/${c.maxUses} used" else "Revoked (${c.uses}/${c.maxUses})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (c.active) LocalRegColors.current.positive else colors.error
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                                        OutlinedButton(shape = RoundedCornerShape(RegRadius.button), onClick = {
                                            clipboard.setText(AnnotatedString(c.code))
                                            Toast.makeText(context, "Copied ${c.code}", Toast.LENGTH_SHORT).show()
                                        }) { Text("Copy") }
                                        OutlinedButton(shape = RoundedCornerShape(RegRadius.button), onClick = {
                                            act { AccessRepo.setInviteCodeActive(c.code, !c.active) }
                                        }) { Text(if (c.active) "Revoke" else "Enable") }
                                        TextButton(onClick = { act { AccessRepo.deleteInviteCode(c.code) } }) { Text("Delete", color = colors.error) }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
            val shown = remember(users, tab) { users.filter { bucket(it.status) == tab } }
            if (!loaded) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(strokeWidth = 2.5.dp) }
            } else if (shown.isEmpty()) {
                Text("No $tab users.", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(RegSpacing.lg))
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = RegSpacing.lg, vertical = RegSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)
                ) {
                    items(shown, key = { it.uid }, contentType = { "user_row" }) { u ->
                        val isSelf = u.email.equals(AccessGate.ADMIN_EMAIL, ignoreCase = true)
                        Surface(
                            color = colors.surface,
                            shape = RoundedCornerShape(RegRadius.card),
                            border = regBorder(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(RegSpacing.xs)) {
                                Text(
                                    u.name.ifBlank { "(no name)" } + if (isSelf) " · you (admin)" else "",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(u.email, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                val metaParts = buildList {
                                    if (u.createdAtMillis > 0) add("Joined " + Feeds.formatIst(u.createdAtMillis))
                                    if (u.lastActiveMillis > 0) add("Active " + Feeds.formatIst(u.lastActiveMillis))
                                    if (u.inviteCode.isNotBlank()) add("Code " + u.inviteCode)
                                }
                                if (metaParts.isNotEmpty()) {
                                    Text(metaParts.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                }
                                if (!isSelf) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("Role:", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                        for (r in listOf("viewer", "editor")) {
                                            FilterChip(
                                                selected = u.role.equals(r, true) || (r == "viewer" && u.role == "user"),
                                                onClick = { act { AccessRepo.setRole(u.uid, r) } },
                                                label = { Text(r.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall) },
                                                shape = RoundedCornerShape(RegRadius.chip)
                                            )
                                        }
                                    }
                                }
                                if (!isSelf) Row(horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm), modifier = Modifier.padding(top = RegSpacing.xs)) {
                                    when (tab) {
                                        AccessGate.PENDING -> {
                                            Button(shape = RoundedCornerShape(RegRadius.button), onClick = { act { AccessRepo.setStatus(u.uid, AccessGate.APPROVED) } }) { Text("Approve") }
                                            OutlinedButton(shape = RoundedCornerShape(RegRadius.button), onClick = { act { AccessRepo.setStatus(u.uid, AccessGate.BLOCKED) } }) { Text("Block") }
                                        }
                                        AccessGate.APPROVED -> OutlinedButton(shape = RoundedCornerShape(RegRadius.button), onClick = { act { AccessRepo.setStatus(u.uid, AccessGate.BLOCKED) } }) { Text("Block") }
                                        else -> Button(shape = RoundedCornerShape(RegRadius.button), onClick = { act { AccessRepo.setStatus(u.uid, AccessGate.APPROVED) } }) { Text("Unblock") }
                                    }
                                    TextButton(onClick = { confirmRemove = u }) { Text("Remove", color = colors.error) }
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }

    if (showCreateCode) {
        var newCode by remember { mutableStateOf(AccessRepo.generateCode()) }
        var maxUsesText by remember { mutableStateOf("1") }
        AlertDialog(
            onDismissRequest = { showCreateCode = false },
            title = { Text("Create invite code") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newCode, onValueChange = { newCode = it.uppercase() }, label = { Text("Code") }, singleLine = true, shape = RoundedCornerShape(RegRadius.card))
                    OutlinedTextField(value = maxUsesText, onValueChange = { maxUsesText = it.filter { ch -> ch.isDigit() } }, label = { Text("Max uses (1 = single-use)") }, singleLine = true, shape = RoundedCornerShape(RegRadius.card))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val m = maxUsesText.toLongOrNull() ?: 1L
                    showCreateCode = false
                    act { AccessRepo.createInviteCode(newCode, m) }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateCode = false }) { Text("Cancel") } }
        )
    }

    confirmRemove?.let { u ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            title = { Text("Remove user?") },
            text = { Text("This deletes ${u.email}'s access record. Their sign-in account still exists, and if they sign in again they reappear as pending. Use Block to keep someone out permanently.") },
            confirmButton = { TextButton(onClick = { confirmRemove = null; act { AccessRepo.removeUser(u.uid) } }) { Text("Remove", color = colors.error) } },
            dismissButton = { TextButton(onClick = { confirmRemove = null }) { Text("Cancel") } }
        )
    }
}

private fun bucket(status: String): String = when (status.trim().lowercase()) {
    AccessGate.APPROVED -> AccessGate.APPROVED
    AccessGate.BLOCKED -> AccessGate.BLOCKED
    else -> AccessGate.PENDING
}
