package com.plbox.app.ui.nav

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale

/** The SharedTransitionLayout around the NavHost; null outside the shell (tests, gallery). */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/**
 * The current destination's AnimatedVisibilityScope (from `composable<…> { }`); null outside the NavHost.
 * Content that runs its own AnimatedContent/AnimatedVisibility inside a destination should pass that inner
 * scope explicitly (`animatedScope =`) to the helpers below, or the element flies while it is hidden.
 */
val LocalNavAnimatedScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Shared-element keys. Every key includes `from`, the origin that opened the destination (`"today"`,
 * `"matches"`, `"table"`, `"club-overview"`, …), and is null when `from` is null, so:
 *
 * - only the tapped element flies (the same match on Today's hero and in its list use different origins, or
 *   null for the copy that should not fly);
 * - a tab switch never matches keys across tabs (each tab's elements use their own origin);
 * - deep links and notifications (`from = null`) never fly.
 *
 * The source passes `from` both to its components (`sharedFrom =`) and to the navigator
 * (`openMatch(id, from = …)`); the destination header reads it back from its route.
 */
object SharedKeys {
    /** A club's crest → the Club page header crest. */
    fun clubCrest(teamId: String, from: String?) = from?.let { "club-crest:$it:$teamId" }
    /** A match's home or away crest (row, card, hero) → the Match header crest. */
    fun matchCrest(matchId: String, home: Boolean, from: String?) =
        from?.let { "match-crest:$it:$matchId:${if (home) "h" else "a"}" }
    /** A match's score bug (row, card, hero strip) → the Match header ScoreBlock. */
    fun scoreBug(matchId: String, from: String?) = from?.let { "match-bug:$it:$matchId" }
    /** A player's cut-out or avatar → the Player header cut-out. */
    fun player(playerId: String, from: String?) = from?.let { "player:$it:$playerId" }
    /** A news photo → the story sheet photo. */
    fun newsPhoto(id: Long, from: String?) = from?.let { "news:$it:$id" }
    /** The top-bar search button ↔ the Search screen's field (only one root bar is on screen at a time). */
    const val SEARCH = "search"
}

/**
 * Shared element for identical content (crests, photos), animating bounds with the theme's defaultSpatial
 * spec. No-op when [key] is null or outside a shared-transition scope. Put it on the image itself, not on a
 * plate or a clickable wrapper, so only the pixels that match fly.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedElement(
    key: Any?,
    animatedScope: AnimatedVisibilityScope? = LocalNavAnimatedScope.current,
    clip: Shape? = null,
): Modifier {
    if (key == null) return this
    val sts = LocalSharedTransitionScope.current ?: return this
    val avs = animatedScope ?: return this
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Rect>()
    return with(sts) {
        val state = rememberSharedContentState(key)
        val bounds = BoundsTransform { _, _ -> spec }
        if (clip == null) {
            this@sharedElement.sharedElement(state, avs, boundsTransform = bounds)
        } else {
            this@sharedElement.sharedElement(state, avs, boundsTransform = bounds, clipInOverlayDuringTransition = OverlayClip(clip))
        }
    }
}

/** How [sharedBounds] fits content into the animating bounds. */
enum class SharedResize {
    /** Content is measured once at its own size and scaled to the bounds (bug → block, avatar → cut-out). */
    Scale,
    /** Content is re-measured to the bounds every frame (containers whose layout reflows). */
    Remeasure,
}

/**
 * Shared bounds for containers whose content differs (score bug → ScoreBlock, avatar → cut-out): bounds
 * animate, contents cross-fade. No-op when [key] is null or outside a shared-transition scope.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedBounds(
    key: Any?,
    animatedScope: AnimatedVisibilityScope? = LocalNavAnimatedScope.current,
    resize: SharedResize = SharedResize.Scale,
    clip: Shape? = null,
): Modifier {
    if (key == null) return this
    val sts = LocalSharedTransitionScope.current ?: return this
    val avs = animatedScope ?: return this
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Rect>()
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    return with(sts) {
        val state = rememberSharedContentState(key)
        val bounds = BoundsTransform { _, _ -> spec }
        val mode = when (resize) {
            SharedResize.Scale -> SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Fit, Alignment.Center)
            SharedResize.Remeasure -> SharedTransitionScope.ResizeMode.RemeasureToBounds
        }
        if (clip == null) {
            this@sharedBounds.sharedBounds(state, avs, fadeIn(fade), fadeOut(fade), bounds, mode)
        } else {
            this@sharedBounds.sharedBounds(
                state, avs, fadeIn(fade), fadeOut(fade), bounds, mode,
                clipInOverlayDuringTransition = OverlayClip(clip),
            )
        }
    }
}

/** A club crest image shared with the Club page header or a match header (see [SharedKeys]). */
@Composable
fun Modifier.sharedCrest(key: Any?, animatedScope: AnimatedVisibilityScope? = LocalNavAnimatedScope.current): Modifier =
    sharedElement(key, animatedScope)

/**
 * A player cut-out or avatar shared with the Player header ([SharedKeys.player]). Avatar and cut-out differ
 * in crop, so this is shared bounds scaled to fit with a cross-fade; pass [clip] (CircleShape) from an avatar.
 */
@Composable
fun Modifier.sharedCutout(
    key: Any?,
    clip: Shape? = null,
    animatedScope: AnimatedVisibilityScope? = LocalNavAnimatedScope.current,
): Modifier = sharedBounds(key, animatedScope, SharedResize.Scale, clip)

/** A score bug shared with the Match header ScoreBlock ([SharedKeys.scoreBug]); scaled, so text never reflows. */
@Composable
fun Modifier.sharedScoreBug(key: Any?, animatedScope: AnimatedVisibilityScope? = LocalNavAnimatedScope.current): Modifier =
    sharedBounds(key, animatedScope, SharedResize.Scale)

/**
 * Keep [this] above shared elements in flight (e.g. the bottom bar, floating toolbars). No-op outside a scope.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.aboveSharedElements(zIndex: Float = 1f): Modifier {
    val sts = LocalSharedTransitionScope.current ?: return this
    return with(sts) { this@aboveSharedElements.renderInSharedTransitionScopeOverlay(zIndexInOverlay = zIndex) }
}
