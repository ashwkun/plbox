package com.plbox.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.plbox.app.model.Club
import com.plbox.app.model.ClubPalette
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The club colour system of design.md 1.2 as pure functions (unit-tested in ClubColorsTest).
 *
 * - [panels]: the clash rule for two club panels in one composition (hero, match header, H2H…).
 * - [dataColor] / [dataPair]: a club colour that reaches 3:1 against the surface it is drawn on,
 *   for bars, momentum, lines and markers; and the same with the clash rule for two clubs.
 * - [needsStroke]: the dark-separation 1 dp inside stroke rule.
 * - [lightStatusIcons]: which status-bar icons go over a panel.
 *
 * All colour maths is in sRGB / CIELAB (D65), exactly as the spec measured it: `lerp` here is a
 * plain sRGB channel lerp, not Compose's Oklab [androidx.compose.ui.graphics.lerp].
 */
object ClubColors {
    /** Two clubs closer than this (ΔE76) clash. */
    const val CLASH_DELTA_E = 25.0
    /** Two data colours this far apart differ clearly in hue, whatever their lightness. */
    const val CLEAR_DELTA_E = 40.0
    /** Otherwise two data colours need this L* gap … */
    const val MIN_DELTA_L = 20.0
    /** … or this contrast between them. */
    const val PAIR_CONTRAST = 1.5

    /** Data marks need this contrast against the surface they sit on. */
    const val DATA_CONTRAST = 3.0

    /** Panels below this contrast against the surface get the 14 % onField stroke. */
    const val STROKE_CONTRAST = 1.5

    /** A primary this light is a white kit: data colour starts from field instead. */
    private const val WHITE_KIT_LUMINANCE = 0.7

    // ---- Panels -----------------------------------------------------------------------------

    /** The fill of a club panel. */
    fun field(p: ClubPalette): Color = Color(p.field)
    fun onField(p: ClubPalette): Color = Color(p.onField)

    /**
     * Panel fills for a home and an away club in one composition. If the fields are closer than
     * ΔE76 25 the away side uses its hand-tuned `clash` colour, else its field darkened 45 %, or
     * (when that field is almost black) lightened 22 %.
     */
    fun panels(home: ClubPalette, away: ClubPalette): Pair<Color, Color> {
        val h = Color(home.field)
        val a = Color(away.field)
        if (deltaE76(h, a) >= CLASH_DELTA_E) return h to a
        val resolved = away.clash?.let(::Color) ?: if (luminance(a) < 0.03) {
            lerpSrgb(a, Color.White, 0.22f)
        } else {
            lerpSrgb(a, Color.Black, 0.45f)
        }
        return h to resolved
    }

    fun panels(home: Club, away: Club): Pair<Color, Color> = panels(home.palette, away.palette)

    /** On a dark page, a panel darker than this against it (and colourless) disappears into it. */
    const val LIFT_CONTRAST = 1.3

    /**
     * The fill a panel is drawn with: on a dark page a
     * near-black, colourless fill — Fulham's and Newcastle's black, a black clash fill — becomes the club's light
     * kit colour (its primary when that is white, else its onPrimary), with dark text from [onPanel]. Coloured
     * darks (Spurs navy) keep their colour; the light theme is unchanged.
     */
    fun lift(p: ClubPalette, fill: Color, surface: Color, dark: Boolean): Color {
        if (!dark || contrast(fill, surface) >= LIFT_CONTRAST || chroma(fill) >= MIN_CHROMA) return fill
        val light = if (luminance(Color(p.primary)) > WHITE_KIT_LUMINANCE) Color(p.primary) else Color(p.onPrimary)
        // A white kit is drawn a soft off-white on the dark page, so it doesn't glare beside ink and club colours.
        return if (luminance(light) > 0.9) SOFT_WHITE else light
    }

    /** The dark page's white kit. */
    private val SOFT_WHITE = Color(0xFFE6E3EC)

    /** Text and icon colour on a resolved panel fill: the club's onField, unless the clash fill needs the other. */
    fun onPanel(p: ClubPalette, fill: Color): Color {
        val on = Color(p.onField)
        if (contrast(on, fill) >= 4.5) return on
        return if (contrast(Color.White, fill) >= contrast(Color(0xFF13111A), fill)) Color.White else Color(0xFF13111A)
    }

    // ---- Data colour ------------------------------------------------------------------------

    /**
     * The colour a club's data marks take on [surface]: start from the kit colour (primary, or field
     * for white kits) and step L* toward black (light theme) or white (dark theme) in 4-point steps
     * until it reaches 3:1.
     */
    fun dataColor(p: ClubPalette, surface: Color, dark: Boolean): Color = adjust(start(p), surface, dark)

    /**
     * Data colours for two clubs in one composition: each [dataColor]; then, while the pair is not [distinct],
     * the away side tries its hand-tuned `clash` colour, its `ring`, then its `onField` (each adjusted the same
     * way). Chromatic candidates win: one under [MIN_CHROMA] C*ab (a grey or white, which reads as "no club") is
     * taken only when no chromatic one separates. When nothing separates and the home colour is itself
     * achromatic, the home side switches to its own `clash` colour and the away candidates are tried again;
     * finally [fallback] (onSurfaceVariant). Spurs v Fulham: Fulham's black fails against navy, so Fulham takes
     * its claret (never #919191 or white).
     */
    fun dataPair(home: ClubPalette, away: ClubPalette, surface: Color, dark: Boolean, fallback: Color): Pair<Color, Color> {
        val candidates = listOfNotNull(
            dataColor(away, surface, dark),
            away.clash?.let { adjust(Color(it), surface, dark) },
            adjust(Color(away.ring), surface, dark),
            adjust(Color(away.onField), surface, dark),
        )
        fun against(h: Color): Color? =
            candidates.firstOrNull { distinct(h, it) && chroma(it) >= MIN_CHROMA } ?: candidates.firstOrNull { distinct(h, it) }
        val h = dataColor(home, surface, dark)
        val first = against(h)
        if (first != null && (chroma(first) >= MIN_CHROMA || chroma(h) >= MIN_CHROMA || home.clash == null)) return h to first
        val h2 = home.clash?.takeIf { chroma(h) < MIN_CHROMA }?.let { adjust(Color(it), surface, dark) }
        val second = h2?.let { against(it) }
        return when {
            h2 != null && second != null -> h2 to second
            first != null -> h to first
            else -> h to fallback
        }
    }

    /** CIE C*ab: how coloured [c] is (0 for greys, white and black). */
    fun chroma(c: Color): Double = lab(c).let { kotlin.math.hypot(it[1], it[2]) }

    /** Below this C*ab a data colour reads as grey: a last resort for a pair (A8). */
    const val MIN_CHROMA = 12.0

    /**
     * Two data colours read as two sides: ΔE76 at least [CLASH_DELTA_E], and either an L* gap of
     * [MIN_DELTA_L], 1.5:1 between them, or a hue gap so large (ΔE ≥ [CLEAR_DELTA_E]) that lightness doesn't
     * matter. Spurs navy against Fulham black passes ΔE 25 on its own but fails the lightness test.
     */
    fun distinct(a: Color, b: Color): Boolean {
        val de = deltaE76(a, b)
        if (de < CLASH_DELTA_E) return false
        if (de >= CLEAR_DELTA_E) return true
        return abs(lab(a)[0] - lab(b)[0]) >= MIN_DELTA_L || contrast(a, b) >= PAIR_CONTRAST
    }

    private fun start(p: ClubPalette): Color =
        if (luminance(Color(p.primary)) > WHITE_KIT_LUMINANCE) Color(p.field) else Color(p.primary)

    /** Step L* by 4 toward black/white until [c] reaches 3:1 against [surface]. */
    fun adjust(c: Color, surface: Color, dark: Boolean): Color {
        var lab = lab(c)
        var out = c
        var guard = 0
        while (contrast(out, surface) < DATA_CONTRAST && guard++ < 30) {
            lab = doubleArrayOf((lab[0] + if (dark) 4.0 else -4.0).coerceIn(0.0, 100.0), lab[1], lab[2])
            out = fromLab(lab)
        }
        return out
    }

    // ---- Panel chrome -----------------------------------------------------------------------

    /** Dark separation: a panel this close to the surface gets a 1 dp inside stroke of onField at 14 %. */
    fun needsStroke(fill: Color, surface: Color): Boolean = contrast(fill, surface) < STROKE_CONTRAST

    /** Light status-bar icons over panels darker than 0.5 relative luminance. */
    fun lightStatusIcons(fill: Color): Boolean = luminance(fill) < 0.5

    /** The Arch halo behind a cut-out: field lifted 14 % toward white. */
    fun halo(fill: Color): Color = lerpSrgb(fill, Color.White, 0.14f)

    /** White or #13111A, whichever reads better on [fill] (possession segments, badges). */
    fun bestOn(fill: Color): Color =
        if (contrast(Color.White, fill) >= contrast(Color(0xFF13111A), fill)) Color.White else Color(0xFF13111A)

    // ---- Colour maths -----------------------------------------------------------------------

    /** WCAG relative luminance. */
    fun luminance(c: Color): Double =
        0.2126 * linear(c.red) + 0.7152 * linear(c.green) + 0.0722 * linear(c.blue)

    /** WCAG contrast ratio, 1..21. */
    fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    fun deltaE76(a: Color, b: Color): Double {
        val x = lab(a)
        val y = lab(b)
        return sqrt((x[0] - y[0]).pow(2) + (x[1] - y[1]).pow(2) + (x[2] - y[2]).pow(2))
    }

    /** Channel-wise sRGB lerp, as the spec's measurements use. */
    fun lerpSrgb(a: Color, b: Color, f: Float): Color {
        fun ch(x: Float, y: Float) = ((x + (y - x) * f) * 255f).roundToInt().coerceIn(0, 255)
        return Color(ch(a.red, b.red), ch(a.green, b.green), ch(a.blue, b.blue), 255)
    }

    private fun linear(v: Float): Double {
        val c = v.toDouble()
        return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun gamma(v: Double): Float {
        val c = if (v <= 0.0031308) 12.92 * v else 1.055 * v.pow(1 / 2.4) - 0.055
        return c.coerceIn(0.0, 1.0).toFloat()
    }

    private const val XN = 0.95047
    private const val ZN = 1.08883
    private const val EPS = 216.0 / 24389.0
    private const val KAPPA = 24389.0 / 27.0

    /** CIELAB (D65) of an sRGB colour: [L*, a*, b*]. */
    fun lab(c: Color): DoubleArray {
        val r = linear(c.red)
        val g = linear(c.green)
        val b = linear(c.blue)
        val x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / XN
        val y = 0.2126729 * r + 0.7151522 * g + 0.0721750 * b
        val z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / ZN
        fun f(t: Double) = if (t > EPS) cbrt(t) else (KAPPA * t + 16) / 116
        val fx = f(x)
        val fy = f(y)
        val fz = f(z)
        return doubleArrayOf(116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz))
    }

    fun fromLab(lab: DoubleArray): Color {
        val fy = (lab[0] + 16) / 116
        val fx = fy + lab[1] / 500
        val fz = fy - lab[2] / 200
        fun inv(f: Double) = if (f.pow(3) > EPS) f.pow(3) else (116 * f - 16) / KAPPA
        val x = inv(fx) * XN
        val y = if (lab[0] > KAPPA * EPS) fy.pow(3) else lab[0] / KAPPA
        val z = inv(fz) * ZN
        val r = 3.2404542 * x - 1.5371385 * y - 0.4985314 * z
        val g = -0.9692660 * x + 1.8760108 * y + 0.0415560 * z
        val b = 0.0556434 * x - 0.2040259 * y + 1.0572252 * z
        return Color(gamma(r), gamma(g), gamma(b), 1f)
    }
}

/** Resolved colours for two clubs sharing one composition (panels and data marks). */
@Immutable
data class ClubPair(
    val homePanel: Color,
    val awayPanel: Color,
    val onHomePanel: Color,
    val onAwayPanel: Color,
    val homeData: Color,
    val awayData: Color,
)
