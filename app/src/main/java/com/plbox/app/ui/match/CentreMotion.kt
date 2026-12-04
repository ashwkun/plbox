package com.plbox.app.ui.match

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.plbox.app.ui.components.LocalPageActive
import com.plbox.app.ui.components.PageEntrance
import com.plbox.app.ui.components.awaitActive
import com.plbox.app.ui.components.frameDelay
import com.plbox.app.ui.components.rememberPageSettled
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.motionScale
import com.plbox.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The first-load stagger for a section page: the blocks visible when it first draws fade in (defaultEffects) and
 * rise 16 dp (defaultSpatial), 40 ms apart (the first 8 only), once the page has settled (the push / pop
 * transition has finished) and is in view in the section pager ([LocalPageActive]), once per section (a saveable
 * played flag: swiping back to the page or returning to the screen never replays it). Delays follow the animator
 * duration scale. Blocks that arrive later (a goal, a scroll) don't stagger: they have `animateItem`. Off at
 * animator scale 0.
 */
@Stable
internal class Stagger(closed: Boolean) {
    private val seen = HashSet<Any>()
    private var count = 0
    private var open = !closed

    fun close() {
        open = false
    }

    /** The delay for [key]'s entrance, or null when it should simply be there. */
    fun delayFor(key: Any): Long? {
        if (!open || !seen.add(key)) return null
        val i = count++
        return if (i < PageEntrance.MAX) i * PageEntrance.STEP_MS else null
    }

    companion object {
        const val WINDOW_MS = 700L
    }
}

@Composable
internal fun rememberStagger(): Stagger {
    val reduced = rememberReducedMotion()
    var played by rememberSaveable { mutableStateOf(false) }
    val s = remember { Stagger(closed = reduced || played) }
    val settled = rememberPageSettled()
    val active = rememberUpdatedState(LocalPageActive.current)
    val scale = motionScale()
    LaunchedEffect(s) {
        if (played) return@LaunchedEffect
        snapshotFlow { settled.value }.first { it }
        awaitActive(active)
        frameDelay((Stagger.WINDOW_MS * scale).toLong())
        s.close()
        played = true
    }
    return s
}

/** Applies [stagger]'s entrance for the block [key]. */
@Composable
internal fun Modifier.staggered(stagger: Stagger, key: Any): Modifier {
    val wait = remember(key) { stagger.delayFor(key) } ?: return this
    val alpha = remember(key) { Animatable(0f) }
    val rise = remember(key) { Animatable(0f) }
    val effects = PlTheme.motion.defaultEffectsSpec<Float>()
    val spatial = PlTheme.motion.defaultSpatialSpec<Float>()
    val settled = rememberPageSettled()
    val active = rememberUpdatedState(LocalPageActive.current)
    val scale = motionScale()
    LaunchedEffect(key) {
        snapshotFlow { settled.value }.first { it }
        awaitActive(active)
        frameDelay((wait * scale).toLong())
        launch { alpha.animateTo(1f, effects) }
        rise.animateTo(1f, spatial)
    }
    return this.graphicsLayer {
        this.alpha = alpha.value.coerceIn(0f, 1f)
        translationY = (1f - rise.value) * PageEntrance.RISE.toPx()
    }
}
