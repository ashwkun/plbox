package com.plbox.app.ui.match

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay

/**
 * The first-load stagger for a section page: the blocks visible when it first draws fade in and rise 12 dp, 40 ms
 * apart (the first 8 only), once. Blocks that arrive later (a goal, a scroll) don't stagger: they have
 * `animateItem`. Off at animator scale 0.
 */
@Stable
internal class Stagger(reduced: Boolean) {
    private val seen = HashSet<Any>()
    private var count = 0
    private var open = !reduced

    fun close() {
        open = false
    }

    /** The delay for [key]'s entrance, or null when it should simply be there. */
    fun delayFor(key: Any): Int? {
        if (!open || !seen.add(key)) return null
        val i = count++
        return if (i < MAX) i * STEP_MS else null
    }

    companion object {
        const val STEP_MS = 40
        const val MAX = 8
        const val WINDOW_MS = 700L
    }
}

@Composable
internal fun rememberStagger(): Stagger {
    val reduced = rememberReducedMotion()
    val s = remember { Stagger(reduced) }
    val active = androidx.compose.runtime.rememberUpdatedState(com.plbox.app.ui.components.LocalPageActive.current)
    LaunchedEffect(s) {
        com.plbox.app.ui.components.awaitActive(active)
        delay(Stagger.WINDOW_MS)
        s.close()
    }
    return s
}

/** Applies [stagger]'s entrance for the block [key]. */
@Composable
internal fun Modifier.staggered(stagger: Stagger, key: Any): Modifier {
    val wait = remember(key) { stagger.delayFor(key) } ?: return this
    val p = remember(key) { Animatable(0f) }
    val spatial = PlTheme.motion.defaultSpatialSpec<Float>()
    val scale = com.plbox.app.ui.theme.motionScale()
    val active = androidx.compose.runtime.rememberUpdatedState(com.plbox.app.ui.components.LocalPageActive.current)
    LaunchedEffect(key) {
        com.plbox.app.ui.components.awaitActive(active)
        if (wait > 0) delay((wait * scale).toLong())
        p.animateTo(1f, spatial)
    }
    return this.graphicsLayer {
        val v = p.value
        alpha = v.coerceIn(0f, 1f)
        translationY = (1f - v) * 12.dp.toPx()
    }
}
