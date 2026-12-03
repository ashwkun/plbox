package com.plbox.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Every colour token in design.md 1.1, light and dark. The M3 roles are mirrored in [lightScheme] /
 * [darkScheme] (so stock components pick them up); screens read the brand extras (and the named
 * neutral roles, for clarity) from `PlTheme.colors`.
 *
 * Volt discipline: volt is never text or an icon on a light surface; every volt fill carries
 * [onVolt] content only; at most one volt-filled card per screen.
 */
@Immutable
data class PlColors(
    val isDark: Boolean,
    /** Page background (M3 surface / background). */
    val surface: Color,
    /** Cards and grouped rows (M3 surfaceContainerLowest). */
    val card: Color,
    /** Tiles inside cards, minute bubbles, skeletons (M3 surfaceContainerLow). */
    val well: Color,
    /** Unselected chips and toggles, upcoming-time bug (M3 surfaceContainerHigh). */
    val chip: Color,
    /** ShortNavigationBar, collapsed root bars (M3 surfaceContainer). */
    val navBar: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    /** Captions and the P column. Never on [followTint]: use [onSurfaceVariant] there. */
    val caption: Color,
    /** Chart grids, flag outlines. Never between rows. */
    val outlineVariant: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    /** Rows involving a followed club, always with a 3 dp edge bar. */
    val followTint: Color,
    /** "Yours" / "act here" (M3 secondaryContainer). */
    val volt: Color,
    /** The only colour allowed on volt (M3 onSecondaryContainer). */
    val onVolt: Color,
    /** Shapes and wells on volt, pressed volt. */
    val voltDeep: Color,
    /** The league's voice: score bugs, live cards, strips, pitch, toolbars, scrims. */
    val ink: Color,
    /** Chips and wells on ink. */
    val inkRaised: Color,
    val onInk: Color,
    val onInkVariant: Color,
    /** Live only: chip, minute, dot, live rail. */
    val live: Color,
    val onLive: Color,
    val liveContainer: Color,
    val onLiveContainer: Color,
    val win: Color,
    val draw: Color,
    val loss: Color,
    /** Letters on [win] / [draw] / [loss] fills. */
    val onResult: Color,
    val zoneUcl: Color,
    val zoneRelegation: Color,
    val yellowCard: Color,
    val yellowCardStroke: Color,
    val redCard: Color,
    /** Line-up pitch: vertical gradient [pitchTop] → [pitchBottom]. */
    val pitchTop: Color,
    val pitchBottom: Color,
    /** Pitch markings: white 22 %. */
    val pitchLine: Color,
    /** Mow bands: white 3 %. */
    val pitchBand: Color,
    /** Photo scrim base (ink #160A33 in both themes, 0 → 88 % bottom-up). */
    val scrim: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    /** Light plate behind crests on dark neutral surfaces (D11). */
    val crestPlate: Color,
)

val LightPlColors = PlColors(
    isDark = false,
    surface = Color(0xFFF6F2FB),
    card = Color(0xFFFFFFFF),
    well = Color(0xFFF1ECF7),
    chip = Color(0xFFE8E2F0),
    navBar = Color(0xFFEBE6F3),
    onSurface = Color(0xFF1C1A23),
    onSurfaceVariant = Color(0xFF4A4656),
    caption = Color(0xFF6E6A7A),
    outlineVariant = Color(0xFFE2DCEC),
    primary = Color(0xFF5A2BD6),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE7DEFF),
    onPrimaryContainer = Color(0xFF22005D),
    followTint = Color(0xFFEDE5FF),
    volt = Color(0xFFD8FF45),
    onVolt = Color(0xFF1A2200),
    voltDeep = Color(0xFFC4EE2C),
    ink = Color(0xFF160A33),
    inkRaised = Color(0xFF241250),
    onInk = Color(0xFFFFFFFF),
    onInkVariant = Color(0xFFBFB3E6),
    live = Color(0xFFD7103F),
    onLive = Color(0xFFFFFFFF),
    liveContainer = Color(0xFFFFDADF),
    onLiveContainer = Color(0xFF5C0019),
    win = Color(0xFF1A7A42),
    draw = Color(0xFF6E6878),
    loss = Color(0xFFA8123A),
    onResult = Color(0xFFFFFFFF),
    zoneUcl = Color(0xFF2E6BFF),
    zoneRelegation = Color(0xFFA8123A),
    yellowCard = Color(0xFFF5C400),
    yellowCardStroke = Color(0xFF8A6E00),
    redCard = Color(0xFFE0182D),
    pitchTop = Color(0xFF241250),
    pitchBottom = Color(0xFF160A33),
    pitchLine = Color.White.copy(alpha = 0.22f),
    pitchBand = Color.White.copy(alpha = 0.03f),
    scrim = Color(0xFF160A33),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A),
    crestPlate = Color(0xFFF3EEF7),
)

val DarkPlColors = PlColors(
    isDark = true,
    surface = Color(0xFF131118),
    card = Color(0xFF221F2A),
    well = Color(0xFF2C2934),
    chip = Color(0xFF36323F),
    navBar = Color(0xFF1B1921),
    onSurface = Color(0xFFE7E1EE),
    onSurfaceVariant = Color(0xFFCBC4D6),
    caption = Color(0xFFA39DAE),
    outlineVariant = Color(0xFF3A3644),
    primary = Color(0xFFCDBDFF),
    onPrimary = Color(0xFF2F0A8A),
    primaryContainer = Color(0xFF4416BE),
    onPrimaryContainer = Color(0xFFE7DEFF),
    followTint = Color(0xFF2C2150),
    volt = Color(0xFFD8FF45),
    onVolt = Color(0xFF1A2200),
    voltDeep = Color(0xFFC4EE2C),
    ink = Color(0xFF2B1868),
    inkRaised = Color(0xFF3A2384),
    onInk = Color(0xFFFFFFFF),
    onInkVariant = Color(0xFFBFB3E6),
    live = Color(0xFFFF5C7A),
    onLive = Color(0xFF2B0010),
    liveContainer = Color(0xFF5C0019),
    onLiveContainer = Color(0xFFFFDADF),
    win = Color(0xFF6BD49A),
    draw = Color(0xFFB0A9BC),
    loss = Color(0xFFFF8A9E),
    onResult = Color(0xFF13111A),
    zoneUcl = Color(0xFF8DB0FF),
    zoneRelegation = Color(0xFFFF8A9E),
    yellowCard = Color(0xFFF5C400),
    yellowCardStroke = Color(0xFF8A6E00),
    redCard = Color(0xFFE0182D),
    pitchTop = Color(0xFF33207A),
    pitchBottom = Color(0xFF1E0F4A),
    pitchLine = Color.White.copy(alpha = 0.22f),
    pitchBand = Color.White.copy(alpha = 0.03f),
    scrim = Color(0xFF160A33),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    crestPlate = Color(0xFFF3EEF7),
)

/** The M3 role mapping of design.md 1.1. Roles the spec leaves open are derived from its neighbours. */
fun PlColors.toColorScheme(): ColorScheme = if (isDark) {
    darkColorScheme(
        primary = primary, onPrimary = onPrimary,
        primaryContainer = primaryContainer, onPrimaryContainer = onPrimaryContainer,
        inversePrimary = LightPlColors.primary,
        secondary = onSurfaceVariant, onSecondary = surface,
        secondaryContainer = volt, onSecondaryContainer = onVolt,
        tertiary = onInkVariant, onTertiary = ink,
        tertiaryContainer = ink, onTertiaryContainer = onInk,
        background = surface, onBackground = onSurface,
        surface = surface, onSurface = onSurface,
        surfaceVariant = chip, onSurfaceVariant = onSurfaceVariant,
        surfaceTint = primary,
        inverseSurface = Color(0xFFE7E1EE), inverseOnSurface = Color(0xFF1C1A23),
        error = error, onError = onError, errorContainer = errorContainer, onErrorContainer = onErrorContainer,
        outline = Color(0xFF948E9F), outlineVariant = outlineVariant,
        scrim = Color.Black,
        surfaceBright = Color(0xFF3A3641), surfaceDim = surface,
        surfaceContainerLowest = card, surfaceContainerLow = well,
        surfaceContainer = navBar, surfaceContainerHigh = chip,
        surfaceContainerHighest = Color(0xFF413D4A),
    )
} else {
    lightColorScheme(
        primary = primary, onPrimary = onPrimary,
        primaryContainer = primaryContainer, onPrimaryContainer = onPrimaryContainer,
        inversePrimary = DarkPlColors.primary,
        secondary = onSurfaceVariant, onSecondary = Color.White,
        secondaryContainer = volt, onSecondaryContainer = onVolt,
        tertiary = ink, onTertiary = onInk,
        tertiaryContainer = inkRaised, onTertiaryContainer = onInk,
        background = surface, onBackground = onSurface,
        surface = surface, onSurface = onSurface,
        surfaceVariant = chip, onSurfaceVariant = onSurfaceVariant,
        surfaceTint = primary,
        inverseSurface = Color(0xFF312E38), inverseOnSurface = Color(0xFFF4EFF8),
        error = error, onError = onError, errorContainer = errorContainer, onErrorContainer = onErrorContainer,
        outline = Color(0xFF7A7586), outlineVariant = outlineVariant,
        scrim = Color.Black,
        surfaceBright = Color(0xFFFDFAFF), surfaceDim = Color(0xFFDDD8E4),
        surfaceContainerLowest = card, surfaceContainerLow = well,
        surfaceContainer = navBar, surfaceContainerHigh = chip,
        surfaceContainerHighest = Color(0xFFE2DCEA),
    )
}
