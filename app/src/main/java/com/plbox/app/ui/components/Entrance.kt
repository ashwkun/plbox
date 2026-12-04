package com.plbox.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.motionScale
import com.plbox.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * False while a pager page is composed but not in view (pagers compose one page beyond the viewport). Entrances,
 * reveals, count-ups and staggers wait until it is true, so they play when the page is seen, not off-screen.
 * Pagers provide it per page; everything else is always active.
 */
val LocalPageActive = compositionLocalOf { true }

/** Suspends until [active] reads true (a [State] from `rememberUpdatedState(LocalPageActive.current)`). */
suspend fun awaitActive(active: State<Boolean>) {
    if (!active.value) snapshotFlow { active.value }.first { it }
}

/** One element's entrance: a rise on defaultSpatial and a fade on defaultEffects, both 0 → 1. */
@Stable
class Entrance internal constructor(done: Boolean) {
    internal val rise = Animatable(if (done) 1f else 0f)
    internal val fade = Animatable(if (done) 1f else 0f)
    /** Rise progress (the spring may overshoot 1 slightly); read it in a layer or draw block. */
    val progress: Float get() = rise.value
    /** Opacity, 0..1; read it in a layer or draw block. */
    val alpha: Float get() = fade.value.coerceIn(0f, 1f)
}

/**
 * The app's one first-load entrance (design.md 1.7, A23): an element fades in and rises, [step] ms after the one
 * before it ([order] 0, 1, 2 …; past [MAX_ORDER] it is simply there, so a cascade ends within ~600 ms). It plays
 * once — the flag is saved, so items that scroll away and back in a lazy list, a return from another screen or a
 * rotation never replay it — only while [play] is true when it first composes (screens pass false once their
 * first content has settled, or when it replaces a skeleton), and only once its page is in view
 * ([LocalPageActive]). Delays follow the animator duration scale; at 0 it is static.
 */
@Composable
fun rememberEntrance(order: Int, play: Boolean = true, step: Long = ENTRANCE_STEP_MS, key: Any? = Unit): Entrance {
    val reduced = rememberReducedMotion()
    val scale = motionScale()
    var done by rememberSaveable(key) { mutableStateOf(reduced || !play || order > MAX_ORDER) }
    val e = remember(key) { Entrance(done) }
    val spatial = PlTheme.motion.defaultSpatialSpec<Float>()
    val effects = PlTheme.motion.defaultEffectsSpec<Float>()
    val active = rememberUpdatedState(LocalPageActive.current)
    LaunchedEffect(key) {
        if (done) return@LaunchedEffect
        awaitActive(active)
        frameDelay((order.coerceIn(0, MAX_ORDER) * step * scale).toLong())
        coroutineScope {
            launch { e.fade.animateTo(1f, effects) }
            e.rise.animateTo(1f, spatial)
        }
        done = true
    }
    return e
}

/** [rememberEntrance] applied in the layer phase: rise [rise] and fade in. No relayout. */
@Composable
fun Modifier.entrance(order: Int, play: Boolean = true, rise: Dp = ENTRANCE_RISE, step: Long = ENTRANCE_STEP_MS): Modifier {
    val e = rememberEntrance(order, play, step)
    return revealed(e, rise)
}

/** Draws [e] (from [rememberEntrance]) in the layer phase. */
@Composable
fun Modifier.revealed(e: Entrance, rise: Dp = ENTRANCE_RISE): Modifier {
    val dy = with(LocalDensity.current) { rise.toPx() }
    return graphicsLayer {
        alpha = e.alpha
        translationY = (1f - e.progress) * dy
    }
}

/** Entrance rise. */
val ENTRANCE_RISE = 16.dp

/** Entrance step between consecutive elements (30–40 ms). */
const val ENTRANCE_STEP_MS = 32L

/** Elements past this order appear at once (8 steps of [ENTRANCE_STEP_MS] ≈ 260 ms, plus the spring ≈ 300 ms). */
const val MAX_ORDER = 8

/**
 * Waits [millis] on the frame clock (not the wall clock), so a stagger stays in step with the frames it delays and
 * with a test's virtual clock. Callers scale it by the animator duration scale ([motionScale]).
 */
suspend fun frameDelay(millis: Long) {
    if (millis <= 0) return
    val start = withFrameNanos { it }
    val end = start + millis * 1_000_000L
    while (withFrameNanos { it } < end) Unit
}
