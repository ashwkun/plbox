package com.plbox.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.plbox.app.ui.theme.PlMotion

/**
 * The one Podium geometry and rise (design.md 4.3 / 1.7), shared by the Stats boards and Today's G section (A13):
 * three panels in the order 2nd, 1st, 3rd, 10 dp apart, heights 220 (1st) / 188 (2nd) / 176 (3rd), 120 dp wide
 * where the row has a fixed width (Stats); Today shares the width out by weight.
 */
object PodiumSpec {
    val width = 120.dp
    val gap = 10.dp
    /** By place: 1st, 2nd, 3rd. */
    val heights = listOf(220.dp, 188.dp, 176.dp)
    /** Left-to-right order of places: 2nd, 1st, 3rd. */
    val order = listOf(1, 0, 2)
    /** How far a panel rises as it enters. */
    val rise = PlMotion.PODIUM_RISE_DP.dp
    /** Panels rise in their left-to-right order (2nd, 1st, 3rd), [STEP_MS] apart. */
    fun riseOrder(place: Int): Int = order.indexOf(place).coerceAtLeast(0)
    const val STEP_MS = PlMotion.PODIUM_STAGGER_MS.toLong()
}

/**
 * The podium rise, on the app's one entrance clock ([rememberEntrance], A13): [place]'s panel rises
 * [PodiumSpec.rise] and fades in, in the order 2nd, 1st, 3rd, [PodiumSpec.STEP_MS] apart (scaled by the animator
 * duration scale), once per page per session and only once the page is in view. Pass [play] = false for a podium
 * that replaces another (a board switch): it then appears with its container's own transition and never rises a
 * second time. Static with reduced motion.
 */
@Composable
fun Modifier.podiumRise(place: Int, play: Boolean = true): Modifier {
    val e = rememberEntrance(PodiumSpec.riseOrder(place), play, step = PodiumSpec.STEP_MS)
    return revealed(e, PodiumSpec.rise)
}
