package com.plbox.app.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.togetherWith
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
 * looping only while composed (A12: the shell's loop runs only while a dot uses it, and not at all with reduced
 * motion). The phase is read in the draw phase, so a screen of live dots never recomposes. Static with reduced
 * motion. Use it alone (6–8 dp) as a badge, or in [LiveChip].
 */
@Composable
fun LiveDot(modifier: Modifier = Modifier, size: Dp = 8.dp, color: Color = PlTheme.colors.live, pulse: Boolean = true) {
    val animate = pulse && !rememberReducedMotion()
    if (animate) PulsingDot(modifier, size, color) else StaticDot(modifier, size, color)
}

@Composable
private fun StaticDot(modifier: Modifier, size: Dp, color: Color) {
    Canvas(modifier.size(size).clearAndSetSemantics { contentDescription = "Live" }) {
        drawCircle(color, radius = this.size.minDimension / 2f)
    }
}

@Composable
private fun PulsingDot(modifier: Modifier, size: Dp, color: Color) {
    // One phase for every dot on screen (the shell's), so three live matches pulse together.
    val phase = (LocalLiveDotPhase.current ?: rememberLocalLoop(PlMotion.LIVE_DOT_LOOP_MS)).use()
    Canvas(modifier.size(size).clearAndSetSemantics { contentDescription = "Live" }) {
        val r = this.size.minDimension / 2f
        val p = phase.value
        drawCircle(color.copy(alpha = color.alpha * (1f - p)), radius = r * (1f + (PlMotion.LIVE_DOT_RING_SCALE - 1f) * p))
        drawCircle(color, radius = r)
    }
}

/** The shared live-dot loop (A12): provided once by the shell; null elsewhere (each dot then runs its own). */
val LocalLiveDotPhase = androidx.compose.runtime.staticCompositionLocalOf<LoopPhase?> { null }

/** The shell's live-dot loop (0 → 1 over [PlMotion.LIVE_DOT_LOOP_MS]); drive it with [RunLoop]. */
fun liveDotLoop(): LoopPhase = LoopPhase(PlMotion.LIVE_DOT_LOOP_MS)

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

/** The phase class a match's status chip is keyed by ([MatchStateChip], A15). */
enum class ChipPhase { Pre, Live, HalfTime, FullTime, Postponed, Abandoned, Suspended }

val Match.chipPhase: ChipPhase get() = when {
    abandoned -> ChipPhase.Abandoned
    state == MatchState.Postponed -> ChipPhase.Postponed
    state == MatchState.HalfTime -> ChipPhase.HalfTime
    state == MatchState.FullTime -> ChipPhase.FullTime
    state == MatchState.Live && suspended -> ChipPhase.Suspended
    state == MatchState.Live -> ChipPhase.Live
    else -> ChipPhase.Pre
}

/**
 * The one status chip for a match (A15): an AnimatedContent keyed by its phase class (Pre, Live, HT, FT,
 * Postponed, Abandoned, Suspended), so KO, HT, the restart and FT cross-fade with a small scale-in
 * ((fadeIn defaultEffects + scaleIn fastSpatial from 0.85) togetherWith fadeOut fastEffects), never hard-cut. The
 * Live branch is [LiveChip], whose minute rolls digit by digit inside the one chip (no cross-fade per minute), with
 * an optional [live] trailer (added time "+4"). [pre] draws the Pre state (a kick-off time or countdown, so the
 * time-to-chip swap at KO is the same transition); [finished] replaces the FT chip (Today's S8 day line). [long]
 * spells "Half-time" / "Full time"; [off] overrides the Postponed / Abandoned words.
 */
@Composable
fun MatchStateChip(
    match: Match,
    modifier: Modifier = Modifier,
    long: Boolean = false,
    live: (@Composable () -> Unit)? = null,
    pre: (@Composable () -> Unit)? = null,
    finished: (@Composable () -> Unit)? = null,
    off: String? = null,
) {
    val effects = PlTheme.motion.defaultEffectsSpec<Float>()
    val spatial = PlTheme.motion.fastSpatialSpec<Float>()
    val fast = PlTheme.motion.fastEffectsSpec<Float>()
    androidx.compose.animation.AnimatedContent(
        targetState = match,
        contentKey = { it.chipPhase },
        modifier = modifier,
        contentAlignment = Alignment.CenterStart,
        transitionSpec = {
            ((androidx.compose.animation.fadeIn(effects) + androidx.compose.animation.scaleIn(spatial, initialScale = 0.85f)) togetherWith
                androidx.compose.animation.fadeOut(fast)) using androidx.compose.animation.SizeTransform(clip = false)
        },
        label = "matchState",
    ) { m ->
        when (m.chipPhase) {
            ChipPhase.Pre -> pre?.invoke()
            ChipPhase.Live -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LiveChip(m.clockLabel)
                live?.invoke()
            }
            ChipPhase.Suspended -> LiveChip(m.clockLabel, stopped = true)
            ChipPhase.HalfTime -> StatusChip(if (long) "Half-time" else "HT")
            ChipPhase.FullTime -> if (finished != null) finished() else StatusChip(if (long) "Full time" else "FT")
            ChipPhase.Postponed -> StatusChip(off ?: "Postponed")
            ChipPhase.Abandoned -> StatusChip(off ?: "Abandoned")
        }
    }
}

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
