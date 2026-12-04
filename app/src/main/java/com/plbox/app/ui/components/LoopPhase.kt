package com.plbox.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.ui.MotionDurationScale
import com.plbox.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.flow.collectLatest
import kotlin.coroutines.coroutineContext

/**
 * A demand-driven loop phase (A12, design.md 1.7 "loops run only while visible"): [progress] runs 0 → 1 over
 * [periodMs] and restarts, but only while at least one composable [use]s it, and never with reduced motion. With no
 * user (a Table, Stats or News screen without a live match or a skeleton) no frame callback is posted, so the
 * Choreographer idles. One instance is shared per kind (live dot, skeleton) so every user pulses in step.
 */
@Stable
class LoopPhase(val periodMs: Int) {
    internal var users by mutableIntStateOf(0)
    internal val progress = mutableFloatStateOf(0f)

    /** The phase 0..1; read it in a draw or layer lambda only, so a frame never recomposes anything. */
    val value: Float get() = progress.floatValue
}

/**
 * Registers the caller as a user of [this] loop for as long as it is composed, and returns the phase as a State to
 * read in the draw phase.
 */
@Composable
fun LoopPhase.use(): State<Float> {
    DisposableEffect(this) {
        users++
        onDispose { users-- }
    }
    return progress
}

/**
 * Drives [phase] with `withInfiniteAnimationFrameMillis` (an infinite animation: tests and the InfiniteAnimationPolicy
 * treat it as idle) while it has users and motion is not reduced (the animator duration scale
 * stretches the period, as it does every other animation). Call it once, where the phase is provided.
 */
@Composable
fun RunLoop(phase: LoopPhase) {
    val reduced = rememberReducedMotion()
    LaunchedEffect(phase, reduced) {
        if (reduced) {
            phase.progress.floatValue = 0f
            return@LaunchedEffect
        }
        snapshotFlow { phase.users > 0 }.collectLatest { running ->
            if (!running) return@collectLatest
            val scale = (coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f).coerceAtLeast(0.01f)
            val period = phase.periodMs * scale
            var start = -1L
            while (true) {
                withInfiniteAnimationFrameMillis { t ->
                    if (start < 0) start = t
                    phase.progress.floatValue = ((t - start) % period) / period
                }
            }
        }
    }
}

/** A loop of its own for a caller outside the shell (the gallery, a test), driven while composed. */
@Composable
fun rememberLocalLoop(periodMs: Int): LoopPhase {
    val phase = remember(periodMs) { LoopPhase(periodMs) }
    RunLoop(phase)
    return phase
}
