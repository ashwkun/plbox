package com.plbox.app.ui.components

import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.Stable
import androidx.compose.animation.core.Animatable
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plbox.app.ui.nav.LocalNavAnimatedScope
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.motionScale
import com.plbox.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The local entrance's numbers (design.md motion): 16 dp rise, 40 ms apart, the first 8 only. */
object PageEntrance {
    val RISE: Dp = 16.dp
    const val STEP_MS = 40L
    const val MAX = 8
}

/**
 * A page's entrance window: blocks present when the page settles (or within [WINDOW_MS] of it) play the staggered
 * entrance; blocks that arrive later, after a skeleton, only fade in over it (the skeleton→content crossfade), with
 * no second stagger. Provide one per section page with [LocalEntranceWindow].
 */
@Stable
class EntranceWindow internal constructor() {
    internal var closesAt by mutableLongStateOf(Long.MAX_VALUE)

    companion object {
        const val WINDOW_MS = 250L
    }
}

val LocalEntranceWindow = compositionLocalOf<EntranceWindow?> { null }

@Composable
fun rememberEntranceWindow(): EntranceWindow {
    val w = remember { EntranceWindow() }
    val settled = rememberPageSettled()
    val active = rememberUpdatedState(LocalPageActive.current)
    LaunchedEffect(w) {
        snapshotFlow { settled.value }.first { it }
        awaitActive(active)
        w.closesAt = withFrameMillis { it } + EntranceWindow.WINDOW_MS
    }
    return w
}

/**
 * True once the destination's push / pop transition has finished (always true outside the nav host), so a page's
 * own entrance plays where it can be seen, not under the screen transition.
 */
@Composable
fun rememberPageSettled(): State<Boolean> {
    val scope = LocalNavAnimatedScope.current
    return remember(scope) { derivedStateOf { scope == null || !scope.transition.isRunning } }
}

/**
 * A screen's local first-load entrance: fade (defaultEffects) and a 16 dp rise (defaultSpatial), [order] × 40 ms
 * after the page settles and is in view in its pager ([LocalPageActive]), for the first 8; later orders simply show.
 * The steps follow the animator duration scale. A saveable played flag, so returning to the
 * page or scrolling back never replays it. Static with reduced motion. Drawn in the layer phase: no relayout.
 */
@Composable
fun Modifier.pageEntrance(order: Int): Modifier {
    val reduced = rememberReducedMotion()
    var played by rememberSaveable { mutableStateOf(reduced || order >= PageEntrance.MAX) }
    if (played && order >= PageEntrance.MAX) return this
    val alpha = remember { Animatable(if (played) 1f else 0f) }
    val rise = remember { Animatable(if (played) 1f else 0f) }
    val settled = rememberPageSettled()
    val effects = PlTheme.motion.defaultEffectsSpec<Float>()
    val spatial = PlTheme.motion.defaultSpatialSpec<Float>()
    val dy = with(LocalDensity.current) { PageEntrance.RISE.toPx() }
    val window = LocalEntranceWindow.current
    val active = rememberUpdatedState(LocalPageActive.current)
    val scale = motionScale()
    LaunchedEffect(Unit) {
        if (played) return@LaunchedEffect
        snapshotFlow { settled.value }.first { it }
        awaitActive(active)
        if (window != null && withFrameMillis { it } > window.closesAt) {
            // Arrived after a skeleton: a plain crossfade in its place, no rise and no step.
            rise.snapTo(1f)
            alpha.animateTo(1f, effects)
        } else {
            frameDelay((order * PageEntrance.STEP_MS * scale).toLong())
            launch { alpha.animateTo(1f, effects) }
            rise.animateTo(1f, spatial)
        }
        played = true
    }
    return graphicsLayer {
        this.alpha = alpha.value.coerceIn(0f, 1f)
        translationY = (1f - rise.value) * dy
    }
}
