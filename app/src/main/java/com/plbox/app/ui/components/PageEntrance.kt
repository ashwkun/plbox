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

/** The entrance numbers, shared with [rememberEntrance] (A13): 16 dp rise, 32 ms apart, 6 steps at most. */
object PageEntrance {
    val RISE: Dp = ENTRANCE_RISE
    const val STEP_MS = ENTRANCE_STEP_MS
    const val MAX = MAX_ORDER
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
    val active = rememberUpdatedState(LocalPageActive.current)
    LaunchedEffect(w) {
        // The window opens with the page's first frame in view (the entrance clock no longer waits for the push).
        awaitActive(active)
        w.closesAt = android.os.SystemClock.uptimeMillis() + entranceDelayMs(MAX_ORDER) + EntranceWindow.WINDOW_MS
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
 * A screen's first-load entrance: now a thin delegate to the one entrance clock ([rememberEntrance], A13) — it
 * starts on the page's first frame (no wait for the push to settle), 32 ms per [order], capped at 6 steps, once per
 * page per session, and only while the page is in view in its pager ([LocalPageActive]). A block that arrives after
 * the page's entrance window has closed (it replaces a skeleton) only fades in, with no rise or step.
 */
@Composable
fun Modifier.pageEntrance(order: Int): Modifier {
    val window = LocalEntranceWindow.current
    val late = remember { window != null && window.closesAt != Long.MAX_VALUE && android.os.SystemClock.uptimeMillis() > window.closesAt }
    val e = rememberEntrance(if (late) 0 else order)
    return if (late) graphicsLayer { alpha = e.alpha } else revealed(e)
}
