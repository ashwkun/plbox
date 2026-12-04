package com.plbox.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntSize
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.ui.theme.PlTheme

/** The phase classes a status chip changes between: within one class it updates in place, across them it swaps. */
enum class ChipPhase {
    Pre, Live, HalfTime, FullTime, Postponed, Abandoned;

    companion object {
        fun of(m: Match): ChipPhase = when {
            m.abandoned -> Abandoned
            m.state == MatchState.Live -> Live
            m.state == MatchState.HalfTime -> HalfTime
            m.state == MatchState.FullTime -> FullTime
            m.state == MatchState.Postponed -> Postponed
            else -> Pre
        }
    }
}

/**
 * A match status chip that swaps when the match changes phase class (KO, HT, the restart, FT, called off): the new
 * chip fades in (defaultEffects) and scales up from 0.85 (fastSpatial) over the old one fading out (fastEffects),
 * unclipped. Inside one phase [content] simply recomposes with the newest [match], so the Live chip keeps rolling
 * its minute. Each side of a swap draws its own copy of the match.
 */
@Composable
fun PhaseSwitch(match: Match, modifier: Modifier = Modifier, contentAlignment: Alignment = Alignment.CenterEnd, content: @Composable (Match) -> Unit) {
    val enter = PlTheme.motion.defaultEffectsSpec<Float>()
    val grow = PlTheme.motion.fastSpatialSpec<Float>()
    val exit = PlTheme.motion.fastEffectsSpec<Float>()
    val size = PlTheme.motion.fastSpatialSpec<IntSize>()
    AnimatedContent(
        targetState = match,
        modifier = modifier,
        contentKey = { ChipPhase.of(it) },
        contentAlignment = contentAlignment,
        transitionSpec = {
            (fadeIn(enter) + scaleIn(grow, initialScale = 0.85f)) togetherWith fadeOut(exit) using SizeTransform(clip = false) { _, _ -> size }
        },
        label = "phase-chip",
    ) { m -> content(m) }
}
