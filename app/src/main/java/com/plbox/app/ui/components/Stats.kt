package com.plbox.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plbox.app.model.MomentumPoint
import com.plbox.app.ui.theme.PlMotion
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.rememberReducedMotion
import kotlin.math.abs
import kotlin.math.max

/**
 * A reveal progress 0 → 1 that plays once per screen visit when its block's entrance starts ([order], the caller's
 * entrance order on the one entrance clock, A13) plus [delayMs] (stagger), over the theme's
 * defaultSpatial spec, clamped to 0..1 (the spring's overshoot never overdraws a bar). It is saved, so a row
 * scrolled away and back, or a configuration change, does not replay it. 1 immediately with reduced motion.
 * Read `.value` in a draw block so the reveal never recomposes.
 */
@Composable
fun rememberReveal(delayMs: Int = 0, key: Any? = Unit, order: Int = 0): State<Float> {
    val reduced = rememberReducedMotion()
    val scale = com.plbox.app.ui.theme.motionScale()
    var done by rememberSaveable(key) { mutableStateOf(reduced) }
    val p = remember(key) { Animatable(if (done) 1f else 0f) }
    val spec = PlTheme.motion.defaultSpatialSpec<Float>()
    // Off-screen pager pages wait until they are in view (LocalPageActive).
    val active = androidx.compose.runtime.rememberUpdatedState(LocalPageActive.current)
    LaunchedEffect(key) {
        if (done) return@LaunchedEffect
        awaitActive(active)
        val wait = entranceDelayMs(order, scale = scale) + (delayMs * scale).toLong()
        if (wait > 0) frameDelay(wait)
        p.animateTo(1f, spec)
        done = true
    }
    return remember(p) { derivedStateOf { p.value.coerceIn(0f, 1f) } }
}

/**
 * StatBar (design.md 4.3): a [height] 4 dp single bar ∝ [fraction] (value ÷ leader value) in a data colour,
 * on an optional [track]. Fills from the start on first reveal, [index] × 30 ms staggered.
 */
@Composable
fun StatBar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 4.dp, track: Color = Color.Transparent, index: Int = 0) {
    val reveal = rememberReveal(index * PlMotion.STAT_BAR_STAGGER_MS)
    // After the first reveal, a new value glides to its length (defaultSpatial) instead of jumping.
    val target = fraction.coerceIn(0f, 1f)
    val glide = androidx.compose.animation.core.animateFloatAsState(target, PlTheme.motion.defaultSpatialSpec(), label = "statBar")
    Canvas(modifier.fillMaxWidth().height(height).clearAndSetSemantics { }) {
        val r = CornerRadius(size.height / 2)
        if (track != Color.Transparent) drawRoundRect(track, cornerRadius = r)
        val f = if (reveal.value < 1f) target * reveal.value else glide.value.coerceIn(0f, 1f)
        val w = size.width * f
        if (w > 0f) drawRoundRect(color, size = Size(max(w, size.height), size.height), cornerRadius = r)
    }
}

/**
 * StatRow (design.md 4.3): a 52 dp mirrored row — [home] value at the start, [label] centred, [away] value at
 * the end, and twin bars growing out from the centre (∝ value ÷ the larger value), both in full data colour (3:1
 * on the card). The leader's value is onSurface and its bar 6 dp; the other side is onSurfaceVariant with a 4 dp bar.
 * [index] staggers the reveal by 30 ms.
 */
@Composable
fun StatRow(
    label: String,
    home: Double,
    away: Double,
    homeColor: Color,
    awayColor: Color,
    modifier: Modifier = Modifier,
    format: (Double) -> String = { it.toInt().toString() },
    index: Int = 0,
    lowerIsBetter: Boolean = false,
) {
    val colors = PlTheme.colors
    val reveal = rememberReveal(index * PlMotion.STAT_BAR_STAGGER_MS)
    val top = max(home, away)
    val homeLeads = if (lowerIsBetter) home < away else home > away
    val awayLeads = if (lowerIsBetter) away < home else away > home
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clearAndSetSemantics { contentDescription = "$label: ${format(home)} to ${format(away)}" },
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                format(home),
                style = PlType.scoreS,
                color = if (homeLeads) colors.onSurface else colors.onSurfaceVariant,
                modifier = Modifier.width(56.dp),
            )
            Text(
                label,
                style = PlTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Text(
                format(away),
                style = PlType.scoreS,
                color = if (awayLeads) colors.onSurface else colors.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.width(56.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Canvas(Modifier.fillMaxWidth().height(6.dp)) {
            // Both sides in full data colour (A9: a 45 % trailing bar fell under the 3:1 chart-mark bar); the leader
            // reads by weight instead: its bar 6 dp, the trailing one 4 dp, both centred on one axis.
            val gap = 4.dp.toPx()
            val half = (size.width - gap) / 2f
            val thick = size.height
            val thin = 4.dp.toPx().coerceAtMost(thick)
            val hh = if (homeLeads || home == away) thick else thin
            val ah = if (awayLeads || home == away) thick else thin
            val hy = (thick - hh) / 2f
            val ay = (thick - ah) / 2f
            drawRoundRect(colors.well, Offset(0f, hy), Size(half, hh), CornerRadius(hh / 2))
            drawRoundRect(colors.well, Offset(half + gap, ay), Size(half, ah), CornerRadius(ah / 2))
            if (top <= 0.0) return@Canvas
            val hw = (half * (home / top).toFloat() * reveal.value).coerceAtLeast(0f)
            val aw = (half * (away / top).toFloat() * reveal.value).coerceAtLeast(0f)
            if (hw > 0f) drawRoundRect(homeColor, Offset(half - hw, hy), Size(hw, hh), CornerRadius(hh / 2))
            if (aw > 0f) drawRoundRect(awayColor, Offset(half + gap, ay), Size(aw, ah), CornerRadius(ah / 2))
        }
    }
}

/**
 * A number that counts up from 0 on first reveal, with its block's entrance ([order]; once per visit: saved across scrolling and
 * configuration changes) and then animates to new values ("numbers count to new values" while live). [format]
 * renders the in-between values (e.g. `Format::xgMatch`).
 */
@Composable
fun CountUpNumber(
    value: Double,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    format: (Double) -> String = { it.toInt().toString() },
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    /** The entrance order of the block it sits in: the count starts with that block's entrance (A13). */
    order: Int = 0,
) {
    val reduced = rememberReducedMotion()
    val scale = com.plbox.app.ui.theme.motionScale()
    var counted by rememberSaveable { mutableStateOf(reduced) }
    val shown = remember { Animatable(if (counted) value.toFloat() else 0f) }
    // MotionScheme effects spec (no overshoot: a count never passes its value); waits for its page to be in view.
    val spec = PlTheme.motion.slowEffectsSpec<Float>()
    val active = androidx.compose.runtime.rememberUpdatedState(LocalPageActive.current)
    LaunchedEffect(value) {
        if (!counted) {
            awaitActive(active)
            frameDelay(entranceDelayMs(order, scale = scale))
        }
        if (reduced) shown.snapTo(value.toFloat()) else shown.animateTo(value.toFloat(), spec)
        counted = true
    }
    val final = format(value)
    Text(
        if (shown.value.toDouble() == value) final else format(shown.value.toDouble()),
        style = style,
        color = color,
        fontWeight = fontWeight,
        textAlign = textAlign,
        modifier = modifier.clearAndSetSemantics { contentDescription = final },
    )
}

/**
 * MomentumBars (design.md 4.3 primitive): diverging per-minute bars from a centre axis — home above in
 * [homeColor], away below in [awayColor] — with no text inside the plot. Bars grow from the axis on first
 * reveal (once per screen visit), 4 ms per minute (≤ 500 ms), drawn in the draw phase. [minutes] fixes the x
 * range (90 by default, more with stoppage).
 */
@Composable
fun MomentumBars(
    points: List<MomentumPoint>,
    homeColor: Color,
    awayColor: Color,
    modifier: Modifier = Modifier,
    minutes: Int = max(90, points.maxOfOrNull { it.minute } ?: 90),
    axisColor: Color = PlTheme.colors.outlineVariant,
) {
    val reduced = rememberReducedMotion()
    var grown by rememberSaveable { mutableStateOf(reduced) }
    val t = remember { Animatable(if (grown) 1f else 0f) }
    val spec = PlTheme.motion.slowEffectsSpec<Float>()
    val active = rememberUpdatedState(LocalPageActive.current)
    LaunchedEffect(Unit) {
        // Grows once its page is in view, on the motion scheme's slowEffects (not a linear tween).
        awaitActive(active)
        if (t.value < 1f) t.animateTo(1f, spec)
        grown = true
    }
    val peak = points.maxOfOrNull { abs(it.value) }?.takeIf { it > 0f } ?: 1f
    Box(modifier.clearAndSetSemantics { contentDescription = "Momentum by minute" }) {
        Canvas(Modifier.matchParentSize()) {
            val mid = size.height / 2f
            val slot = size.width / minutes
            val bar = (slot * 0.7f).coerceAtLeast(1f)
            val total = PlMotion.MOMENTUM_MAX_MS.toFloat()
            val grow = 200f
            drawLine(axisColor, Offset(0f, mid), Offset(size.width, mid), strokeWidth = 1.dp.toPx())
            points.forEach { p ->
                val i = p.minute.coerceIn(1, minutes) - 1
                val start = (i * PlMotion.MOMENTUM_STAGGER_MS).toFloat().coerceAtMost(total - grow)
                val local = ((t.value * total - start) / grow).coerceIn(0f, 1f)
                val h = (abs(p.value) / peak) * (mid - 1.dp.toPx()) * local
                if (h <= 0f) return@forEach
                val x = i * slot + (slot - bar) / 2f
                if (p.value > 0f) drawRect(homeColor, Offset(x, mid - h), Size(bar, h))
                else drawRect(awayColor, Offset(x, mid), Size(bar, h))
            }
        }
    }
}
