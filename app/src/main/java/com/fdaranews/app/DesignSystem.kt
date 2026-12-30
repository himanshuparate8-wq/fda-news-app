package com.fdaranews.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Centralized spacing scale (8/12/16 grid). */
object RegSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val minTouchTarget = 48.dp
}

/** Centralized corner radii (small, crisp radii; 1dp borders instead of shadows). */
object RegRadius {
    val chip = 6.dp
    val card = 8.dp
    val button = 8.dp
    val dialog = 12.dp
}

val RegShapes = Shapes(
    extraSmall = RoundedCornerShape(RegRadius.chip),
    small = RoundedCornerShape(RegRadius.chip),
    medium = RoundedCornerShape(RegRadius.card),
    large = RoundedCornerShape(RegRadius.dialog),
    extraLarge = RoundedCornerShape(RegRadius.dialog),
)

/** Semantic & palette tokens for Light and Dark modes. */
@Immutable
data class RegSemanticColors(
    val navy: Color,
    val slate: Color,
    val border: Color,
    val accent: Color,
    val positive: Color,
    val positiveContainer: Color,
    val important: Color,
    val importantContainer: Color,
    val critical: Color,
    val criticalContainer: Color,
    val info: Color,
    val infoContainer: Color,
)

private val LightSemantic = RegSemanticColors(
    navy = Color(0xFF14243A),
    slate = Color(0xFF64748B),
    border = Color(0xFFE2E8F0),
    accent = Color(0xFF3478F6),
    positive = Color(0xFF15803D),
    positiveContainer = Color(0xFFDCFCE7),
    important = Color(0xFFB45309),
    importantContainer = Color(0xFFFEF3C7),
    critical = Color(0xFFB91C1C),
    criticalContainer = Color(0xFFFEE2E2),
    info = Color(0xFF1D4ED8),
    infoContainer = Color(0xFFDBEAFE),
)

private val DarkSemantic = RegSemanticColors(
    navy = Color(0xFFE2E8F0),
    slate = Color(0xFF94A3B8),
    border = Color(0xFF263244),
    accent = Color(0xFF60A5FA),
    positive = Color(0xFF4ADE80),
    positiveContainer = Color(0xFF143322),
    important = Color(0xFFFBBF24),
    importantContainer = Color(0xFF3B280D),
    critical = Color(0xFFF87171),
    criticalContainer = Color(0xFF3E1618),
    info = Color(0xFF60A5FA),
    infoContainer = Color(0xFF172B4D),
)

val LocalRegColors = staticCompositionLocalOf { LightSemantic }
val LocalIsDarkTheme = staticCompositionLocalOf { false }

private val RegLightColorScheme = lightColorScheme(
    primary = Color(0xFF14243A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE6EDF6),
    onPrimaryContainer = Color(0xFF14243A),
    secondary = Color(0xFF64748B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF1F5F9),
    onSecondaryContainer = Color(0xFF172033),
    tertiary = Color(0xFF3478F6),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDBEAFE),
    onTertiaryContainer = Color(0xFF1E3A8A),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF172033),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF172033),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF64748B),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF1F5F9),
    surfaceContainerHighest = Color(0xFFE2E8F0),
    surfaceContainerLow = Color(0xFFF8FAFC),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFB91C1C),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

private val RegDarkColorScheme = darkColorScheme(
    primary = Color(0xFF93C5FD),
    onPrimary = Color(0xFF0C1829),
    primaryContainer = Color(0xFF1E2D44),
    onPrimaryContainer = Color(0xFFE2E8F0),
    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = Color(0xFF1E293B),
    onSecondaryContainer = Color(0xFFE2E8F0),
    tertiary = Color(0xFF60A5FA),
    onTertiary = Color(0xFF0C1829),
    tertiaryContainer = Color(0xFF172B4D),
    onTertiaryContainer = Color(0xFFDBEAFE),
    background = Color(0xFF0B111C),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF121A28),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1B2536),
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainer = Color(0xFF121A28),
    surfaceContainerHigh = Color(0xFF1B2536),
    surfaceContainerHighest = Color(0xFF263244),
    surfaceContainerLow = Color(0xFF0E1522),
    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF263244),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF3E1618),
    onErrorContainer = Color(0xFFFECACA),
)

/** Typography scale: Screen title 22-26sp, Section 17-19sp, Headline 15-17sp, Body 14-16sp, Supporting 12-13sp. */
val RegTypography = Typography(
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = (-0.1).sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp),
)

enum class ThemeMode(val label: String) {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark")
}

@Composable
fun FdaTheme(themeMode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val semantic = if (dark) DarkSemantic else LightSemantic
    CompositionLocalProvider(LocalRegColors provides semantic, LocalIsDarkTheme provides dark) {
        MaterialTheme(
            colorScheme = if (dark) RegDarkColorScheme else RegLightColorScheme,
            typography = RegTypography,
            shapes = RegShapes,
            content = content,
        )
    }
}

@Composable
fun regBorder(): BorderStroke = BorderStroke(1.dp, LocalRegColors.current.border)

@Composable
fun BrandLogo(sizeDp: Int = 32) {
    Box(
        Modifier.size(sizeDp.dp).clip(RoundedCornerShape(RegRadius.card)).background(Color(0xFF14243A)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_fg),
            contentDescription = null,
            modifier = Modifier.requiredSize((sizeDp * 1.55f).dp)
        )
    }
}

/** Small monochrome agency code badge (no external logos). */
@Composable
fun AgencyBadge(agency: String) {
    val code = when (agency) {
        "Health Canada" -> "HC"
        "FDA" -> "FDA"
        "EMA" -> "EMA"
        "MHRA" -> "MHRA"
        "CDSCO" -> "CDSCO"
        "TGA" -> "TGA"
        "PMDA" -> "PMDA"
        "WHO" -> "WHO"
        "ICH" -> "ICH"
        else -> agency.take(5).uppercase()
    }
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    Box(
        Modifier
            .clip(RoundedCornerShape(RegRadius.chip))
            .background(colors.surfaceVariant)
            .border(1.dp, sem.border, RoundedCornerShape(RegRadius.chip))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(code, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
    }
}

/** Rule-based priority pill (Critical / Important / Info). */
@Composable
fun PriorityBadge(priority: Priority) {
    val sem = LocalRegColors.current
    val (bg, fg, label) = when (priority) {
        Priority.CRITICAL -> Triple(sem.criticalContainer, sem.critical, "Critical")
        Priority.IMPORTANT -> Triple(sem.importantContainer, sem.important, "Important")
        Priority.INFO -> Triple(sem.infoContainer, sem.info, "Info")
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(RegRadius.chip))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = fg)
    }
}


/** Shared minimalist empty state for lists and tabs. */
@Composable
fun RegEmptyState(
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    androidx.compose.material3.Surface(
        color = colors.surface,
        shape = RoundedCornerShape(RegRadius.card),
        border = regBorder(),
        modifier = modifier.fillMaxWidth().padding(RegSpacing.lg),
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.padding(RegSpacing.xl),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(RegSpacing.sm),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Text(message, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                androidx.compose.foundation.layout.Spacer(Modifier.height(RegSpacing.xs))
                androidx.compose.material3.OutlinedButton(
                    onClick = onAction,
                    shape = RoundedCornerShape(RegRadius.button),
                ) { Text(actionLabel) }
            }
        }
    }
}

/** Shared error banner with optional retry button. */
@Composable
fun RegErrorBanner(
    title: String,
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    androidx.compose.material3.Surface(
        color = sem.criticalContainer,
        shape = RoundedCornerShape(RegRadius.card),
        border = BorderStroke(1.dp, sem.critical.copy(alpha = 0.3f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.padding(RegSpacing.md),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(RegSpacing.xs),
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = sem.critical)
            Text(message, style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
            if (onRetry != null) {
                androidx.compose.material3.TextButton(onClick = onRetry) { Text("Retry") }
            }
        }
    }
}

/** Shared skeleton placeholder list for initial loading states. */
@Composable
fun RegSkeletonList(count: Int = 4, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.Column(
        modifier = modifier.fillMaxWidth().padding(RegSpacing.lg),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(RegSpacing.md),
    ) {
        repeat(count) {
            androidx.compose.material3.Surface(
                color = colors.surface,
                shape = RoundedCornerShape(RegRadius.card),
                border = regBorder(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.padding(RegSpacing.lg),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(RegSpacing.sm),
                ) {
                    Box(Modifier.size(width = 96.dp, height = 14.dp).clip(RoundedCornerShape(RegRadius.chip)).background(colors.surfaceVariant))
                    Box(Modifier.fillMaxWidth(0.92f).height(16.dp).clip(RoundedCornerShape(RegRadius.chip)).background(colors.surfaceVariant))
                    Box(Modifier.fillMaxWidth(0.70f).height(14.dp).clip(RoundedCornerShape(RegRadius.chip)).background(colors.surfaceVariant))
                }
            }
        }
    }
}
