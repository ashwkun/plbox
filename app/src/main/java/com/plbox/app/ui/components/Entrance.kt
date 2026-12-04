package com.plbox.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.rememberReducedMotion

/**
 * First-load entrance (design.md 1.7): the element rises [rise] and fades in, [step] ms after the one before it
 * ([order] 0, 1, 2 …; past [MAX_ORDER] it appears at once). It plays once — the flag is saved, so items that scroll
 * away and back in a lazy list, or come back after rotation, do not replay — and only while [play] is true when the
 * element first composes (a screen passes false once its first content has settled, so later refreshes do not
 * animate). Static with the animator duration scale at 0. Drawn in the layer phase: no relayout.
 */
@Composable
fun Modifier.entrance(order: Int, play: Boolean = true, rise: Dp = 16.dp, step: Long = 40L): Modifier {
    val reduced = rememberReducedMotion()
    var done by rememberSaveable { mutableStateOf(reduced || !play || order > MAX_ORDER) }
    if (done && order > MAX_ORDER) return this
    val p = remember { Animatable(if (done) 1f else 0f) }
    val spec = PlTheme.motion.defaultSpatialSpec<Float>()
    val dy = with(LocalDensity.current) { rise.toPx() }
    LaunchedEffect(Unit) {
        if (done) return@LaunchedEffect
        frameDelay(40L + order * step)
        p.animateTo(1f, spec)
        done = true
    }
    return graphicsLayer {
        val v = p.value
        translationY = (1f - v) * dy
        alpha = v.coerceIn(0f, 1f)
    }
}

private const val MAX_ORDER = 9

/**
 * Waits [millis] on the frame clock (not the wall clock), so a stagger stays in step with the frames it delays and
 * with a test's virtual clock.
 */
suspend fun frameDelay(millis: Long) {
    if (millis <= 0) return
    val start = withFrameNanos { it }
    val end = start + millis * 1_000_000L
    while (withFrameNanos { it } < end) Unit
}
