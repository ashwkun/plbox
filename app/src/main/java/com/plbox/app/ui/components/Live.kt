package com.plbox.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.ui.theme.Backdrop
import com.plbox.app.ui.theme.PlMotion
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.rememberReducedMotion

/**
 * The live dot (design.md 1.7): an 8 dp dot with a ring that scales 1 → 1.8 and fades 1 → 0 over 1600 ms,
 * looping only while composed. The phase is read in the draw phase, so a screen of live dots never recomposes.
 * Static with reduced motion. Use it alone (6–8 dp) as a badge, or in [LiveChip].
 */
@Composable
fun LiveDot(modifier: Modifier = Modifier, size: Dp = 8.dp, color: Color = PlTheme.colors.live, pulse: Boolean = true) {
    val animate = pulse && !rememberReducedMotion()
    // One phase for every dot on screen (the shell's), so three live matches pulse together.
    val shared = LocalLiveDotPhase.current
    val phase: State<Float>? = if (animate) shared ?: rememberLiveDotPhase() else null
    Canvas(modifier.size(size).clearAndSetSemantics { contentDescription = "Live" }) {
        val r = this.size.minDimension / 2f
        if (phase != null) {
            val p = phase.value
            drawCircle(color.copy(alpha = color.alpha * (1f - p)), radius = r * (1f + (PlMotion.LIVE_DOT_RING_SCALE - 1f) * p))
        }
        drawCircle(color, radius = r)
    }
}

/** The shared live-dot phase (A23): provided once by the shell; null elsewhere (each dot then runs its own). */
val LocalLiveDotPhase = androidx.compose.runtime.staticCompositionLocalOf<State<Float>?> { null }

/** A live-dot ring phase 0 → 1 over [PlMotion.LIVE_DOT_LOOP_MS], looping. */
@Composable
fun rememberLiveDotPhase(): State<Float> =
    rememberInfiniteTransition(label = "live-dot")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(PlMotion.LIVE_DOT_LOOP_MS, easing = LinearEasing), RepeatMode.Restart), label = "ring")

/**
 * The live chip: a live-fill Pill with a pulsing onLive dot and the minute ("67'", "45+2'") in scoreXS onLive.
 * When [stopped] (the Suspended sub-state, content.md 2.2) it reads "Play stopped" and the dot holds still.
 */
@Composable
fun LiveChip(minute: String?, modifier: Modifier = Modifier, stopped: Boolean = false) {
    val colors = PlTheme.colors
    val text = if (stopped) "Play stopped" else minute ?: "Live"
    Row(
        modifier
            .height(24.dp)
            .clip(RoundedCornerShape(50))
            .background(colors.live)
            .animateContentSize(PlTheme.motion.fastSpatialSpec())
            .padding(horizontal = 8.dp)
            .clearAndSetSemantics { contentDescription = if (stopped) "Play stopped" else "Live" + (minute?.let { ", $it" } ?: "") },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LiveDot(size = 8.dp, color = colors.onLive, pulse = !stopped)
        // The minute rolls digit by digit ("67'" → "68'", "45+1'" → "45+2'"); words stay plain text.
        val parts = if (stopped || minute == null) null else MINUTE.matchEntire(minute)
        if (parts == null) {
            Text(text, style = if (stopped) PlTheme.typography.labelMedium else PlType.scoreXS, color = colors.onLive, maxLines = 1, softWrap = false)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RollingNumber(parts.groupValues[1].toInt(), PlType.scoreXS, color = colors.onLive)
                if (parts.groupValues[2].isNotEmpty()) {
                    Text("+", style = PlType.scoreXS, color = colors.onLive)
                    RollingNumber(parts.groupValues[2].toInt(), PlType.scoreXS, color = colors.onLive)
                }
                Text("'", style = PlType.scoreXS, color = colors.onLive)
            }
        }
    }
}

private val MINUTE = Regex("""(\d+)(?:\+(\d+))?'""")

/**
 * A neutral status Pill ("FT", "HT", "Postponed", "Sat 5 Dec"): chip fill on neutral surfaces, inkRaised
 * on ink and club panels (read from [PlTheme.backdrop]).
 */
@Composable
fun StatusChip(text: String, modifier: Modifier = Modifier, contentDescription: String? = null, textColor: Color? = null) {
    val colors = PlTheme.colors
    val onColour = PlTheme.backdrop == Backdrop.Colour
    val data = text.length <= 3 && text.all { it.isUpperCase() || it.isDigit() || it == '–' }
    Row(
        modifier
            .height(24.dp)
            .clip(RoundedCornerShape(50))
            .background(if (onColour) colors.inkRaised else colors.chip)
            .padding(horizontal = 10.dp)
            .clearAndSetSemantics { this.contentDescription = contentDescription ?: spoken(text) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = if (data) PlType.scoreXS else PlTheme.typography.labelMedium,
            color = textColor ?: if (onColour) colors.onInk else colors.onSurfaceVariant,
        )
    }
}

internal fun spoken(status: String): String = when (status) {
    "FT" -> "Full time"
    "HT" -> "Half-time"
    "P–P" -> "Postponed"
    else -> status
}

/**
 * Live progress (design.md 1.7, D16): `LinearWavyProgressIndicator` over 90 minutes, only for live matches.
 * [amplitude] is 0 at HT and FT; the Match centre passes a momentum-driven value (`lerp(0.25, 1, …)`).
 */
@Composable
fun LiveProgress(
    match: Match,
    modifier: Modifier = Modifier,
    color: Color = PlTheme.colors.volt,
    trackColor: Color = PlTheme.colors.inkRaised,
    amplitude: () -> Float = { 1f },
) {
    if (!match.isLive) return
    val reduced = rememberReducedMotion()
    val flat = match.state == MatchState.HalfTime || reduced
    LinearWavyProgressIndicator(
        progress = { match.minute / 90f },
        modifier = modifier.clearAndSetSemantics { },
        color = color,
        trackColor = trackColor,
        amplitude = { if (flat) 0f else amplitude().coerceIn(0f, 1f) },
        wavelength = WavyProgressIndicatorDefaults.LinearDeterminateWavelength,
        waveSpeed = if (flat) 0.dp else WavyProgressIndicatorDefaults.LinearDeterminateWavelength,
    )
}
