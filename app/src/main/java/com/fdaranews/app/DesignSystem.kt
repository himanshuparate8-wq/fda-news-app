package com.fdaranews.app

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Centralized spacing scale (4/8/12/16/20/24 grid). */
object RegSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val minTouchTarget = 48.dp
    val maxReadingWidth = 640.dp
}

/** Crisp, restrained corner radii (8–12dp). */
object RegRadius {
    val chip = 8.dp
    val card = 10.dp
    val button = 10.dp
    val dialog = 12.dp
}

val RegShapes = Shapes(
    extraSmall = RoundedCornerShape(RegRadius.chip),
    small = RoundedCornerShape(RegRadius.chip),
    medium = RoundedCornerShape(RegRadius.card),
    large = RoundedCornerShape(RegRadius.dialog),
    extraLarge = RoundedCornerShape(RegRadius.dialog),
)

/** Semantic & palette tokens for Light and Dark modes (WCAG AA checked). */
@Immutable
data class RegSemanticColors(
    val navy: Color,
    val slate: Color,
    val border: Color,
    val accent: Color,
    val accentContainer: Color,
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
    slate = Color(0xFF5A6475),
    border = Color(0xFFE3E7EE),
    accent = Color(0xFF0F766E),          // Teal AA (5.47:1 on #FFFFFF, 5.15:1 on #F7F8FA)
    accentContainer = Color(0xFFE6F4F1),
    positive = Color(0xFF15803D),
    positiveContainer = Color(0xFFDCFCE7),
    important = Color(0xFFB45309),
    importantContainer = Color(0xFFFEF3C7),
    critical = Color(0xFFB91C1C),
    criticalContainer = Color(0xFFFEE2E2),
    info = Color(0xFF0F766E),
    infoContainer = Color(0xFFE6F4F1),
)

private val DarkSemantic = RegSemanticColors(
    navy = Color(0xFFE6ECF2),
    slate = Color(0xFF9AA4B2),
    border = Color(0xFF2B3038),
    accent = Color(0xFF2DD4BF),          // Teal AAA (9.8:1 on #1A1D21, 10.8:1 on #121417)
    accentContainer = Color(0xFF133532),
    positive = Color(0xFF4ADE80),
    positiveContainer = Color(0xFF133020),
    important = Color(0xFFFBBF24),
    importantContainer = Color(0xFF36260E),
    critical = Color(0xFFF87171),
    criticalContainer = Color(0xFF3B181A),
    info = Color(0xFF2DD4BF),
    infoContainer = Color(0xFF133532),
)

val LocalRegColors = staticCompositionLocalOf { LightSemantic }
val LocalIsDarkTheme = staticCompositionLocalOf { false }

private val RegLightColorScheme = lightColorScheme(
    primary = Color(0xFF14243A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE6F4F1),
    onPrimaryContainer = Color(0xFF0B5C56),
    secondary = Color(0xFF0F766E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE6F4F1),
    onSecondaryContainer = Color(0xFF0B5C56),
    tertiary = Color(0xFF0F766E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE6F4F1),
    onTertiaryContainer = Color(0xFF0B5C56),
    background = Color(0xFFF7F8FA),
    onBackground = Color(0xFF141923),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF141923),
    surfaceVariant = Color(0xFFF0F2F5),
    onSurfaceVariant = Color(0xFF5A6475),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF0F2F5),
    surfaceContainerHighest = Color(0xFFE3E7EE),
    surfaceContainerLow = Color(0xFFF7F8FA),
    outline = Color(0xFFCBD2DC),
    outlineVariant = Color(0xFFE3E7EE),
    error = Color(0xFFB91C1C),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

private val RegDarkColorScheme = darkColorScheme(
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF082220),
    primaryContainer = Color(0xFF133532),
    onPrimaryContainer = Color(0xFF99F6E4),
    secondary = Color(0xFF9AA4B2),
    onSecondary = Color(0xFF121417),
    secondaryContainer = Color(0xFF23272E),
    onSecondaryContainer = Color(0xFFEDF0F5),
    tertiary = Color(0xFF2DD4BF),
    onTertiary = Color(0xFF082220),
    tertiaryContainer = Color(0xFF133532),
    onTertiaryContainer = Color(0xFF99F6E4),
    background = Color(0xFF121417),
    onBackground = Color(0xFFEDF0F5),
    surface = Color(0xFF1A1D21),
    onSurface = Color(0xFFEDF0F5),
    surfaceVariant = Color(0xFF252A31),
    onSurfaceVariant = Color(0xFF9AA4B2),
    surfaceContainer = Color(0xFF1A1D21),
    surfaceContainerHigh = Color(0xFF23272E),
    surfaceContainerHighest = Color(0xFF2C313A),
    surfaceContainerLow = Color(0xFF16191D),
    outline = Color(0xFF39404B),
    outlineVariant = Color(0xFF2B3038),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF3B181A),
    onErrorContainer = Color(0xFFFECACA),
)

/** Editorial typography scale: clean hierarchy, readable at up to 200% font scaling. */
val RegTypography = Typography(
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 23.sp, lineHeight = 29.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 23.sp, letterSpacing = (-0.1).sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.5.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp),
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

/** Computes an honest estimated reading time from available text (~200 wpm); returns null if too short. */
fun estimatedReadingTime(vararg texts: String): String? {
    val combined = texts.joinToString(" ").trim()
    if (combined.isEmpty()) return null
    val words = combined.split(Regex("""\s+""")).count { it.isNotEmpty() }
    if (words < 25) return null
    val mins = ((words + 199) / 200).coerceAtLeast(1)
    return "$mins min read"
}

/** Subtle spring-animated bookmark icon for one-tap saving. */
@Composable
fun AnimatedBookmarkIcon(saved: Boolean, contentDescription: String, sizeDp: Int = 20) {
    val sem = LocalRegColors.current
    val colors = MaterialTheme.colorScheme
    val scale by animateFloatAsState(
        targetValue = if (saved) 1.12f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "bookmark_scale",
    )
    Icon(
        imageVector = if (saved) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
        contentDescription = contentDescription,
        tint = if (saved) sem.accent else colors.onSurfaceVariant,
        modifier = Modifier.size(sizeDp.dp).scale(scale),
    )
}

@Composable
fun BrandLogo(sizeDp: Int = 30) {
    Box(
        Modifier.size(sizeDp.dp).clip(RoundedCornerShape(RegRadius.chip)).background(Color(0xFF14243A)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_fg),
            contentDescription = null,
            modifier = Modifier.requiredSize((sizeDp * 1.55f).dp),
        )
    }
}

/** Compact monochrome/teal agency label. */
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
    val sem = LocalRegColors.current
    Box(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(sem.accentContainer)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            code,
            style = MaterialTheme.typography.labelSmall,
            color = sem.accent,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Subtle semantic priority pill (only shown for Critical & Important; Info stays quiet). */
@Composable
fun PriorityBadge(priority: Priority) {
    val sem = LocalRegColors.current
    val (bg, fg) = when (priority) {
        Priority.CRITICAL -> sem.criticalContainer to sem.critical
        Priority.IMPORTANT -> sem.importantContainer to sem.important
        Priority.INFO -> return
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(priority.label, style = MaterialTheme.typography.labelSmall, color = fg, fontWeight = FontWeight.SemiBold)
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
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(RegRadius.card),
        border = regBorder(),
        modifier = modifier.fillMaxWidth().padding(RegSpacing.lg),
    ) {
        Column(
            modifier = Modifier.padding(RegSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(RegSpacing.sm),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Text(message, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(Modifier.height(RegSpacing.xs))
                OutlinedButton(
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
    Surface(
        color = sem.criticalContainer,
        shape = RoundedCornerShape(RegRadius.card),
        border = BorderStroke(1.dp, sem.critical.copy(alpha = 0.3f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(RegSpacing.md),
            verticalArrangement = Arrangement.spacedBy(RegSpacing.xs),
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = sem.critical)
            Text(message, style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
            if (onRetry != null) {
                TextButton(onClick = onRetry) { Text("Retry") }
            }
        }
    }
}

/** Shared gentle skeleton placeholder list for initial loading states. */
@Composable
fun RegSkeletonList(count: Int = 4, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier.fillMaxWidth().padding(RegSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(RegSpacing.md),
    ) {
        repeat(count) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = RegSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(RegSpacing.sm),
            ) {
                Box(Modifier.size(width = 96.dp, height = 14.dp).clip(RoundedCornerShape(4.dp)).background(colors.surfaceVariant))
                Box(Modifier.fillMaxWidth(0.92f).height(16.dp).clip(RoundedCornerShape(4.dp)).background(colors.surfaceVariant))
                Box(Modifier.fillMaxWidth(0.68f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(colors.surfaceVariant))
            }
        }
    }
}
