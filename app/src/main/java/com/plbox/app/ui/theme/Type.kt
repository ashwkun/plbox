package com.plbox.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.plbox.app.R

/** Google Sans Flex, static instances 400 / 500 / 600. Names and sentences. */
val Sans = FontFamily(
    Font(R.font.gsf_regular, FontWeight.Normal),
    Font(R.font.gsf_medium, FontWeight.Medium),
    Font(R.font.gsf_semibold, FontWeight.SemiBold),
)

/** Condensed SemiBold: digits, score en dashes, minute marks, W/D/L letters and 3-letter codes only. */
val ScoreFamily = FontFamily(Font(R.font.gsf_condensed_semibold, FontWeight.SemiBold))

/**
 * Archivo SemiExpanded ExtraBold Italic (OFL, static instance, letters and digits only): the ninety wordmark
 * ([com.plbox.app.ui.components.NinetyWordmark]) and nothing else.
 */
val BrandFamily = FontFamily(Font(R.font.archivo_semiexpanded_extrabold_italic, FontWeight.ExtraBold, FontStyle.Italic))

private val centred = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

private fun sans(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
    fontFamily = Sans,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.em,
    lineHeightStyle = centred,
)

/** The M3 type scale of design.md 1.3. At most 3 sizes and 2 weights per card (digits excluded). */
val PlTypography = Typography(
    displayLarge = sans(56, 60, FontWeight.Medium, -0.025),
    displayMedium = sans(44, 48, FontWeight.Medium, -0.025),
    displaySmall = sans(36, 40, FontWeight.Medium, -0.02),
    headlineLarge = sans(32, 38, FontWeight.SemiBold, -0.02),
    headlineMedium = sans(28, 34, FontWeight.SemiBold, -0.015),
    headlineSmall = sans(24, 30, FontWeight.SemiBold, -0.01),
    titleLarge = sans(22, 28, FontWeight.SemiBold, -0.01),
    titleMedium = sans(18, 24, FontWeight.SemiBold, -0.005),
    titleSmall = sans(15, 20, FontWeight.SemiBold),
    bodyLarge = sans(16, 22, FontWeight.Normal),
    bodyMedium = sans(15, 21, FontWeight.Normal),
    bodySmall = sans(13, 18, FontWeight.Normal),
    labelLarge = sans(15, 20, FontWeight.SemiBold),
    labelMedium = sans(13, 16, FontWeight.Medium),
    labelSmall = sans(12, 16, FontWeight.Medium, 0.01),
)

/**
 * Score text at any size: condensed SemiBold, tabular figures (`tnum`), line height equal to size,
 * trimmed, tracking −0.02em above 20 sp and 0 at 20 sp and below.
 */
fun score(size: Int): TextStyle = TextStyle(
    fontFamily = ScoreFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = size.sp,
    lineHeight = size.sp,
    letterSpacing = if (size > 20) (-0.02).em else 0.em,
    fontFeatureSettings = "tnum",
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
)

/**
 * The tokens outside the M3 scale: the condensed tabular score scale (design.md 1.3) and the pitch
 * name style. Read them as `PlTheme.type.scoreXL` etc.
 */
@Immutable
object PlType {
    /** 64: match header score (autoSize 64 → 48). */
    val scoreHero = score(64)
    /** 48: Today hero score or kickoff, podium #1 value, player headline stats, H2H totals. */
    val scoreXL = score(48)
    /** 36: result-card scores, stat tiles, header positions. */
    val scoreL = score(36)
    /** 26: table points, leaderboard values, podium #2/#3 values. */
    val scoreM = score(26)
    /** 20: row scores and times, bug times, clocks. */
    val scoreS = score(20)
    /** 15: table P/GD, minutes, positions, shirt numbers in lists. */
    val scoreXS = score(15)
    /** 12: form letters, shirt badges, chart axis numerals. */
    val score2XS = score(12)
    /** 168: shirt number behind the player cut-out, onField at 12 %. */
    val watermark = score(168)

    /** 11/13 SemiBold: pitch tokens only (floor 10). */
    val pitchName = sans(11, 13, FontWeight.SemiBold)

    /** Body text in rows with club names: bodyLarge in Medium. */
    val rowName = sans(16, 22, FontWeight.Medium)
}
