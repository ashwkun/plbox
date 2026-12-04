package com.plbox.app.ui.match

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.plbox.app.ui.components.LocalPageActive
import com.plbox.app.ui.components.awaitActive
import com.plbox.app.ui.components.frameDelay
import com.plbox.app.ui.components.rememberEntrance
import com.plbox.app.ui.components.revealed
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.motionScale
import com.plbox.app.ui.theme.rememberReducedMotion

/**
 * The first-load stagger for a section page, on the components Entrance API: the blocks present when the page
 * first draws fade in (defaultEffects) and rise 16 dp (defaultSpatial), 32 ms apart in list order, the steps capped
 * at the sixth, from the push's first frame (no wait for the transition to settle), once the page is in view in the
 * section pager ([LocalPageActive]); once per section (a saveable played flag: swiping back to the page or returning
 * to the screen never replays it). Delays follow the animator duration scale. Blocks that arrive later (a goal, a
 * scroll) don't stagger: they have `animateItem`. Off at animator scale 0.
 */
@Stable
internal class Stagger(closed: Boolean) {
    private val seen = HashSet<Any>()
    private var count = 0
    private var open = !closed

    fun close() {
        open = false
    }

    /** The entrance order for [key] (capped), or null when it should simply be there. */
    fun orderFor(key: Any): Int? {
        if (!open || !seen.add(key)) return null
        return (count++).coerceAtMost(CAP)
    }

    companion object {
        /** How long after the page's first active frame new blocks still join the cascade. */
        const val WINDOW_MS = 400L
        const val CAP = com.plbox.app.ui.club.ENTRANCE_CAP
    }
}

@Composable
internal fun rememberStagger(): Stagger {
    val reduced = rememberReducedMotion()
    var played by rememberSaveable { mutableStateOf(false) }
    val s = remember { Stagger(closed = reduced || played) }
    val active = rememberUpdatedState(LocalPageActive.current)
    val scale = motionScale()
    LaunchedEffect(s) {
        if (played) return@LaunchedEffect
        awaitActive(active)
        frameDelay((Stagger.WINDOW_MS * scale).toLong())
        s.close()
        played = true
    }
    return s
}

/**
 * The entrance order of the block being drawn (null when it simply appears), so what plays inside it (Momentum's
 * bars) starts with the block's own entrance rather than before or long after it.
 */
internal val LocalEntranceOrder = androidx.compose.runtime.compositionLocalOf<Int?> { null }

/** Applies [stagger]'s entrance for the block [key] (rememberEntrance at its order, drawn in the layer phase). */
@Composable
internal fun Modifier.staggered(stagger: Stagger, key: Any): Modifier {
    val order = remember(key) { stagger.orderFor(key) } ?: return this
    return revealed(rememberEntrance(order, key = key))
}

/** `animateItem` on the motion scheme: fade in defaultEffects, placement defaultSpatial, fade out fastEffects. */
@Composable
internal fun androidx.compose.foundation.lazy.LazyItemScope.motionItem(): Modifier = Modifier.animateItem(
    fadeInSpec = PlTheme.motion.defaultEffectsSpec(),
    placementSpec = PlTheme.motion.defaultSpatialSpec(),
    fadeOutSpec = PlTheme.motion.fastEffectsSpec(),
)
