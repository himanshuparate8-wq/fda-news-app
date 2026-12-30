package com.fdaranews.app

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

object BiometricPrefs {
    private const val PREFS = "regpulse_security"
    private const val KEY_ENABLED = "biometric_enabled"
    private const val KEY_BG_AT = "last_bg_millis"
    const val TIMEOUT_MILLIS = 5L * 60L * 1000L // 5 minutes

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun recordBackground(context: Context, now: Long = System.currentTimeMillis()) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_BG_AT, now).apply()
    }

    fun shouldRelock(context: Context, now: Long = System.currentTimeMillis()): Boolean {
        if (!isEnabled(context)) return false
        val bg = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_BG_AT, 0L)
        return bg > 0L && (now - bg) >= TIMEOUT_MILLIS
    }

    fun canAuthenticate(context: Context): Boolean {
        val bm = BiometricManager.from(context)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        return bm.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun authenticate(activity: FragmentActivity, onSuccess: () -> Unit, onError: (String) -> Unit) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(activity, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                onError(errString.toString())
            }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock RegPulse")
            .setSubtitle("Verify your identity to access regulatory intelligence")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
        prompt.authenticate(info)
    }
}

@Composable
fun BiometricLockOverlay(error: String?, onUnlockClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxSize().background(colors.background).systemBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.widthIn(max = 360.dp).padding(RegSpacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(RegSpacing.md)
        ) {
            BrandLogo(sizeDp = 56)
            Text("RegPulse Locked", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Use biometrics or your device PIN/pattern to continue.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            error?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.error, textAlign = TextAlign.Center)
            }
            Button(
                onClick = onUnlockClick,
                shape = RoundedCornerShape(RegRadius.button),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = RegSpacing.minTouchTarget)
            ) {
                Text("Unlock")
            }
        }
    }
}
