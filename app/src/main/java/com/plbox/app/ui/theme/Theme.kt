package com.plbox.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** What a component is sitting on; decides crest plates (design.md 1.6, D11). */
enum class Backdrop {
    /** Page, card, well: light or dark neutral. */
    Neutral,
    /** A club-colour panel, ink, or volt. */
    Colour,
}

val LocalPlColors = staticCompositionLocalOf { LightPlColors }

/** Set by ClubPanel, ink and volt containers so crests inside pick the white Cookie9Sided plate. */
val LocalBackdrop = staticCompositionLocalOf { Backdrop.Neutral }

/**
 * The app theme: `MaterialExpressiveTheme` with the plbox colour scheme, Google Sans Flex type
 * scale, Shapes and `MotionScheme.expressive()`, plus [PlColors] in [LocalPlColors].
 */
@Composable
fun PlTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (dark) DarkPlColors else LightPlColors
    val scheme = remember(colors) { colors.toColorScheme() }
    CompositionLocalProvider(LocalPlColors provides colors, LocalBackdrop provides Backdrop.Neutral) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            typography = PlTypography,
            shapes = PlM3Shapes,
            motionScheme = MotionScheme.expressive(),
            content = content,
        )
    }
}

/**
 * Token access for screens: `PlTheme.colors.volt`, `PlTheme.type.scoreXL`, `PlTheme.shapes.club`,
 * `PlTheme.typography.titleLarge`, `PlTheme.motion.fastSpatialSpec()`.
 */
object PlTheme {
    val colors: PlColors
        @Composable @ReadOnlyComposable get() = LocalPlColors.current
    val type: PlType get() = PlType
    val shapes: PlShapes get() = PlShapes
    val typography
        @Composable @ReadOnlyComposable get() = MaterialTheme.typography
    val motion: MotionScheme
        @Composable @ReadOnlyComposable get() = MaterialTheme.motionScheme
    val backdrop: Backdrop
        @Composable @ReadOnlyComposable get() = LocalBackdrop.current
}

/** Declare that [content] sits on a club panel, ink or volt (crests get the white Cookie9Sided plate). */
@Composable
fun OnColour(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalBackdrop provides Backdrop.Colour, content = content)
}

/** Declare that [content] sits on a neutral surface again (e.g. a card inside a coloured page). */
@Composable
fun OnNeutral(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalBackdrop provides Backdrop.Neutral, content = content)
}

/**
 * The page tint of the Match centre (design.md 3.8): surfaces lean 4 % (light) or 7 % (dark)
 * toward [seed] (the home field). Cards, wells and chips lean half as much so they stay neutral.
 */
fun PlColors.tintedToward(seed: Color): PlColors {
    val f = if (isDark) 0.07f else 0.04f
    fun t(c: Color, k: Float = f) = ClubColors.lerpSrgb(c, seed, k)
    return copy(surface = t(surface), navBar = t(navBar), card = t(card, f / 2), well = t(well, f / 2), chip = t(chip, f / 2))
}

/** Apply [tintedToward] to both [PlColors] and the M3 scheme for [content]. */
@Composable
fun TintedToward(seed: Color, content: @Composable () -> Unit) {
    val base = LocalPlColors.current
    val tinted = remember(base, seed) { base.tintedToward(seed) }
    val scheme = remember(tinted) { tinted.toColorScheme() }
    CompositionLocalProvider(LocalPlColors provides tinted) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            typography = PlTypography,
            shapes = PlM3Shapes,
            motionScheme = MotionScheme.expressive(),
            content = content,
        )
    }
}
