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
import androidx.compose.ui.Modifier

/** The SharedTransitionLayout around the NavHost; null outside the shell (tests, gallery). */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** The current destination's AnimatedVisibilityScope (from `composable<…> { }`); null outside the NavHost. */
val LocalNavAnimatedScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Shared-element keys. A key may appear at most once per screen: pass `null` (no-op) for repeats.
 * Sources and destinations must build the key the same way.
 */
object SharedKeys {
    /** A club's crest → the Club page header crest. */
    fun clubCrest(teamId: String) = "club-crest:$teamId"
    /** A match's home or away crest (row, card, hero) → the Match header crest. */
    fun matchCrest(matchId: String, home: Boolean) = "match-crest:$matchId:${if (home) "h" else "a"}"
    /** A match's score bug (row, card, hero strip) → the Match header ScoreBlock. */
    fun scoreBug(matchId: String) = "match-bug:$matchId"
    /** A player's cut-out or avatar → the Player header cut-out. */
    fun player(playerId: String) = "player:$playerId"
    /** A news photo → the story sheet photo. */
    fun newsPhoto(id: Long) = "news:$id"
}

/**
 * Shared element for identical content (crests, cut-outs, photos), animating bounds with the
 * theme's defaultSpatial spec. No-op when [key] is null or outside a shared-transition scope.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedElement(key: Any?): Modifier {
    if (key == null) return this
    val sts = LocalSharedTransitionScope.current ?: return this
    val avs = LocalNavAnimatedScope.current ?: return this
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.geometry.Rect>()
    return with(sts) {
        this@sharedElement.sharedElement(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = avs,
            boundsTransform = BoundsTransform { _, _ -> spec },
        )
    }
}

/**
 * Shared bounds for containers whose content differs (score bug → ScoreBlock): bounds animate,
 * contents cross-fade. No-op when [key] is null or outside a shared-transition scope.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedBounds(key: Any?): Modifier {
    if (key == null) return this
    val sts = LocalSharedTransitionScope.current ?: return this
    val avs = LocalNavAnimatedScope.current ?: return this
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.geometry.Rect>()
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    return with(sts) {
        this@sharedBounds.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = avs,
            enter = fadeIn(fade),
            exit = fadeOut(fade),
            boundsTransform = BoundsTransform { _, _ -> spec },
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
        )
    }
}

/** A club crest shared with the Club page header ([SharedKeys.clubCrest]) or a match header. */
@Composable
fun Modifier.sharedCrest(key: Any?): Modifier = sharedElement(key)

/** A player cut-out or avatar shared with the Player header ([SharedKeys.player]). */
@Composable
fun Modifier.sharedCutout(key: Any?): Modifier = sharedElement(key)

/** A score bug shared with the Match header ScoreBlock ([SharedKeys.scoreBug]). */
@Composable
fun Modifier.sharedScoreBug(matchId: String?): Modifier = sharedBounds(matchId?.let(SharedKeys::scoreBug))

/**
 * Keep [this] above shared elements in flight (e.g. the bottom bar, floating toolbars). No-op outside a scope.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.aboveSharedElements(zIndex: Float = 1f): Modifier {
    val sts = LocalSharedTransitionScope.current ?: return this
    return with(sts) { this@aboveSharedElements.renderInSharedTransitionScopeOverlay(zIndexInOverlay = zIndex) }
}
