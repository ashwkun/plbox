package com.plbox.app.ui.theme

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Motion constants (design.md 1.7). Specs come from `MaterialTheme.motionScheme`
 * (`MotionScheme.expressive()`): fastSpatial for digits and toggles, defaultSpatial for pushes and
 * reorders, slowSpatial for the goal morph and the podium, *Effects for fades. Nothing except loops
 * lasts longer than [MAX_MS].
 */
object PlMotion {
    /** Hard ceiling for any non-loop animation. */
    const val MAX_MS = 600

    /** Live dot ring: scale 1 → 1.8, alpha 1 → 0, one loop. */
    const val LIVE_DOT_LOOP_MS = 1600
    const val LIVE_DOT_RING_SCALE = 1.8f

    /** Skeleton alpha 0.55 ↔ 1 over this period. */
    const val SKELETON_LOOP_MS = 1000
    const val SKELETON_MIN_ALPHA = 0.55f

    /** Goal celebration: crest plate Cookie9Sided → SoftBoom → Cookie9Sided, scale 1 → 1.12 → 1. */
    const val GOAL_MORPH_MS = 600
    const val GOAL_SCALE = 1.12f
    /** Volt ring flash around the scoring half. */
    const val GOAL_FLASH_MS = 600

    /** Score digit roll distance (dp). */
    const val DIGIT_ROLL_DP = 24

    /** Momentum bars grow from the axis, this much later per minute, first reveal only. */
    const val MOMENTUM_STAGGER_MS = 4
    const val MOMENTUM_MAX_MS = 500

    /** Stat bars fill from the centre, staggered per row, once per screen visit. */
    const val STAT_BAR_STAGGER_MS = 30

    /** Stat tiles count up from 0 on first reveal. */
    const val COUNT_UP_MS = 500

    /** Podium panels rise this far (dp) and fade in the order 2nd, 1st, 3rd. */
    const val PODIUM_RISE_DP = 24
    const val PODIUM_STAGGER_MS = 60

    /** Burst on BigGameCard: degrees per scrolled px, never on a timer. */
    const val BURST_DEG_PER_PX = 0.12f

    /** Compact bar fades in once this fraction of an immersive header has scrolled away. */
    const val COMPACT_BAR_AT = 0.7f
}

/**
 * The system animator duration scale (A23), live: the shell provides [rememberMotionScale]'s value, which a
 * ContentObserver keeps current while the app runs. Delays and timers (staggers, reveals) multiply by it; 0 means
 * reduced motion. Null outside the shell: [motionScale] then reads the setting once.
 */
val LocalMotionScale = androidx.compose.runtime.compositionLocalOf<Float?> { null }

private fun readMotionScale(context: android.content.Context): Float =
    runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f)

/** The animator duration scale, updated by a ContentObserver while composed. Provide it as [LocalMotionScale]. */
@Composable
fun rememberMotionScale(): androidx.compose.runtime.State<Float> {
    val context = LocalContext.current
    val state = remember(context) { androidx.compose.runtime.mutableFloatStateOf(readMotionScale(context)) }
    androidx.compose.runtime.DisposableEffect(context) {
        val observer = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                state.floatValue = readMotionScale(context)
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        }
        onDispose { runCatching { context.contentResolver.unregisterContentObserver(observer) } }
    }
    return state
}

/** The current animator duration scale ([LocalMotionScale], or the setting read once outside the shell). */
@Composable
fun motionScale(): Float {
    LocalMotionScale.current?.let { return it }
    val context = LocalContext.current
    return remember(context) { readMotionScale(context) }
}

/**
 * True when the system animator duration scale is 0 ("Remove animations"). Then: no rotation,
 * pulse or celebration; wavy indicators draw flat; transitions become cuts.
 */
@Composable
fun rememberReducedMotion(): Boolean = motionScale() == 0f
