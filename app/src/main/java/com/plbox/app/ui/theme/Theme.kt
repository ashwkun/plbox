package com.plbox.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.plbox.app.R

// ---- Brand ----

/** Colours that sit outside the M3 roles: the volt accent, the ink hero and live red. */
@Immutable
data class PlColors(
    val volt: Color,
    val onVolt: Color,
    val voltDeep: Color,
    val ink: Color,
    val inkRaised: Color,
    val onInk: Color,
    val live: Color,
    val liveContainer: Color,
    val card: Color,
    val win: Color,
    val draw: Color,
    val loss: Color,
)

private val LightPl = PlColors(
    volt = Color(0xFFD8FF45),
    onVolt = Color(0xFF1A2200),
    voltDeep = Color(0xFFC4EE2C),
    ink = Color(0xFF160A33),
    inkRaised = Color(0xFF241250),
    onInk = Color.White,
    live = Color(0xFFD7103F),
    liveContainer = Color(0xFFFFDADF),
    card = Color.White,
    win = Color(0xFF1F8A4C),
    draw = Color(0xFF8A8494),
    loss = Color(0xFFD7103F),
)

private val DarkPl = LightPl.copy(
    ink = Color(0xFF241250),
    inkRaised = Color(0xFF30196A),
    live = Color(0xFFFF5C7A),
    liveContainer = Color(0xFF5C0019),
    card = Color(0xFF221F2A),
    win = Color(0xFF6BD49A),
    draw = Color(0xFFB0A9BC),
    loss = Color(0xFFFF8A9E),
)

val LocalPl = staticCompositionLocalOf { LightPl }

private val LightScheme = lightColorScheme(
    primary = Color(0xFF5A2BD6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE7DEFF),
    onPrimaryContainer = Color(0xFF22005D),
    secondary = Color(0xFF4A4656),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD8FF45),
    onSecondaryContainer = Color(0xFF1A2200),
    tertiary = Color(0xFF160A33),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF241250),
    onTertiaryContainer = Color(0xFFE7DEFF),
    error = Color(0xFFD7103F),
    errorContainer = Color(0xFFFFDADF),
    background = Color(0xFFF6F2FB),
    onBackground = Color(0xFF1C1A23),
    surface = Color(0xFFF6F2FB),
    onSurface = Color(0xFF1C1A23),
    surfaceVariant = Color(0xFFE5DFEE),
    onSurfaceVariant = Color(0xFF4A4656),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF1ECF7),
    surfaceContainer = Color(0xFFEBE6F3),
    surfaceContainerHigh = Color(0xFFE5DFEE),
    surfaceContainerHighest = Color(0xFFDFD8E9),
    surfaceBright = Color(0xFFFDFAFF),
    outline = Color(0xFF7A7586),
    outlineVariant = Color(0xFFCBC4D6),
    inverseSurface = Color(0xFF160A33),
    inverseOnSurface = Color.White,
    inversePrimary = Color(0xFFCDBDFF),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFCDBDFF),
    onPrimary = Color(0xFF2F0A8A),
    primaryContainer = Color(0xFF4416BE),
    onPrimaryContainer = Color(0xFFE7DEFF),
    secondary = Color(0xFFCBC4D6),
    onSecondary = Color(0xFF332F3E),
    secondaryContainer = Color(0xFFD8FF45),
    onSecondaryContainer = Color(0xFF1A2200),
    tertiary = Color(0xFFE7DEFF),
    onTertiary = Color(0xFF160A33),
    tertiaryContainer = Color(0xFF241250),
    onTertiaryContainer = Color(0xFFE7DEFF),
    error = Color(0xFFFF8A9E),
    errorContainer = Color(0xFF5C0019),
    background = Color(0xFF131118),
    onBackground = Color(0xFFE7E1EE),
    surface = Color(0xFF131118),
    onSurface = Color(0xFFE7E1EE),
    surfaceVariant = Color(0xFF2B2833),
    onSurfaceVariant = Color(0xFFCBC4D6),
    surfaceContainerLowest = Color(0xFF0E0C13),
    surfaceContainerLow = Color(0xFF1B1921),
    surfaceContainer = Color(0xFF1F1C26),
    surfaceContainerHigh = Color(0xFF2A2731),
    surfaceContainerHighest = Color(0xFF35323C),
    surfaceBright = Color(0xFF39363F),
    outline = Color(0xFF948E9F),
    outlineVariant = Color(0xFF494553),
    inverseSurface = Color(0xFFE7E1EE),
    inverseOnSurface = Color(0xFF1C1A23),
    inversePrimary = Color(0xFF5A2BD6),
)

// ---- Type: Google Sans Flex, weights 400-600, sentence case, no tracking games ----

val Sans = FontFamily(
    Font(R.font.gsf_regular, FontWeight.Normal),
    Font(R.font.gsf_medium, FontWeight.Medium),
    Font(R.font.gsf_semibold, FontWeight.SemiBold),
)

/** Condensed semibold with tabular figures, for scores, times and points. */
val ScoreFamily = FontFamily(Font(R.font.gsf_condensed_semibold, FontWeight.SemiBold))

private val trim = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

private fun style(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
    fontFamily = Sans,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.em,
    lineHeightStyle = trim,
)

private val PlTypography = Typography(
    displayLarge = style(56, 60, FontWeight.Medium, -0.025),
    displayMedium = style(44, 48, FontWeight.Medium, -0.025),
    displaySmall = style(36, 40, FontWeight.Medium, -0.02),
    headlineLarge = style(32, 38, FontWeight.Medium, -0.02),
    headlineMedium = style(28, 34, FontWeight.Medium, -0.015),
    headlineSmall = style(24, 30, FontWeight.SemiBold, -0.01),
    titleLarge = style(22, 28, FontWeight.SemiBold, -0.01),
    titleMedium = style(18, 24, FontWeight.SemiBold, -0.01),
    titleSmall = style(15, 20, FontWeight.SemiBold),
    bodyLarge = style(16, 22, FontWeight.Normal),
    bodyMedium = style(15, 20, FontWeight.Normal),
    bodySmall = style(13, 18, FontWeight.Normal),
    labelLarge = style(15, 20, FontWeight.SemiBold),
    labelMedium = style(13, 16, FontWeight.Medium),
    labelSmall = style(12, 16, FontWeight.Medium),
)

/** Score text at any size: condensed, tabular, tight. */
fun score(size: Int) = TextStyle(
    fontFamily = ScoreFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = size.sp,
    lineHeight = size.sp,
    letterSpacing = (-0.02).em,
    fontFeatureSettings = "tnum",
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
)

private val PlShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(40.dp),
)

@Composable
fun PlTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val scheme: ColorScheme = if (dark) DarkScheme else LightScheme
    CompositionLocalProvider(LocalPl provides if (dark) DarkPl else LightPl) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            typography = PlTypography,
            shapes = PlShapes,
            motionScheme = MotionScheme.expressive(),
            content = content,
        )
    }
}

object Pl {
    val colors: PlColors @Composable get() = LocalPl.current
}

/**
 * A dark scheme tinted by a club colour, for the match centre. Not a full
 * HCT tonal palette, but close enough to read as "this club's room".
 */
fun seededDarkScheme(seed: Color): ColorScheme {
    fun mix(base: Long, amount: Float) = androidx.compose.ui.graphics.lerp(Color(base), seed, amount)
    val primary = androidx.compose.ui.graphics.lerp(seed, Color.White, 0.62f)
    return darkColorScheme(
        primary = primary,
        onPrimary = androidx.compose.ui.graphics.lerp(seed, Color.Black, 0.65f),
        primaryContainer = androidx.compose.ui.graphics.lerp(seed, Color.Black, 0.35f),
        onPrimaryContainer = androidx.compose.ui.graphics.lerp(seed, Color.White, 0.85f),
        secondaryContainer = Color(0xFFD8FF45),
        onSecondaryContainer = Color(0xFF1A2200),
        background = mix(0xFF141113, 0.07f),
        surface = mix(0xFF141113, 0.07f),
        onSurface = mix(0xFFF3EEF0, 0.05f),
        onSurfaceVariant = mix(0xFFD4CACD, 0.12f),
        surfaceContainerLowest = mix(0xFF0E0C0D, 0.05f),
        surfaceContainerLow = mix(0xFF1C1819, 0.09f),
        surfaceContainer = mix(0xFF221D1E, 0.11f),
        surfaceContainerHigh = mix(0xFF2C2627, 0.13f),
        surfaceContainerHighest = mix(0xFF373031, 0.14f),
        outline = mix(0xFF9A9093, 0.1f),
        outlineVariant = mix(0xFF4D4547, 0.12f),
    )
}
