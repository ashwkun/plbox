package com.plbox.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.PointTransformer
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.TransformResult
import androidx.graphics.shapes.pill
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.ui.Format
import com.plbox.app.ui.nav.sharedScoreBug
import com.plbox.app.ui.theme.MorphShape
import com.plbox.app.ui.theme.PlMotion
import com.plbox.app.ui.theme.PlShapes
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.rememberReducedMotion

/**
 * The goal moment for one match on screen (design.md 1.7): when a side's score goes up after first
 * composition, [homeGoals]/[awayGoals] tick (feed them to `ClubCrest(celebrate = …)`), [boom] runs
 * 0 → 1 → 0 within 600 ms (the bug's Pill → SoftBoom → Pill morph) and one `Confirm` haptic fires.
 * Call [rememberGoalMoment] once per match per screen.
 */
@Stable
class GoalMoment internal constructor() {
    var homeGoals by mutableIntStateOf(0)
        internal set
    var awayGoals by mutableIntStateOf(0)
        internal set
    val boom = Animatable(0f)
}

@Composable
fun rememberGoalMoment(match: Match): GoalMoment {
    val moment = remember(match.id) { GoalMoment() }
    val haptics = LocalHapticFeedback.current
    val reduced = rememberReducedMotion()
    val last = remember(match.id) { intArrayOf(match.home.score ?: -1, match.away.score ?: -1) }
    val home = match.home.score ?: -1
    val away = match.away.score ?: -1
    LaunchedEffect(match.id, home, away) {
        val homeUp = last[0] >= 0 && home > last[0]
        val awayUp = last[1] >= 0 && away > last[1]
        last[0] = home
        last[1] = away
        if (!homeUp && !awayUp) return@LaunchedEffect
        if (homeUp) moment.homeGoals++
        if (awayUp) moment.awayGoals++
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        if (reduced) return@LaunchedEffect
        val half = PlMotion.GOAL_MORPH_MS / 2
        moment.boom.snapTo(0f)
        moment.boom.animateTo(1f, tween(half, easing = FastOutSlowInEasing))
        moment.boom.animateTo(0f, tween(half, easing = FastOutSlowInEasing))
    }
    return moment
}

/** A 2:1 pill and SoftBoom in the unit square, so [MorphShape] draws an exact pill in a 2:1 box. */
private val pillBoom: Morph by lazy {
    val pill = RoundedPolygon.pill(width = 2f, height = 1f).transformed(PointTransformer { x, y -> TransformResult((x + 1f) / 2f, y + 0.5f) })
    Morph(pill, PlShapes.goalJustHappenedPolygon)
}

/**
 * A number whose changed digits roll up 24 dp (`AnimatedContent` per digit, fastSpatial), right-aligned so
 * 9 → 10 adds a digit on the left.
 */
@Composable
fun RollingNumber(value: Int, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    val text = value.toString()
    val rollPx = with(LocalDensity.current) { PlMotion.DIGIT_ROLL_DP.dp.roundToPx() }
    val spec = PlTheme.motion.fastSpatialSpec<androidx.compose.ui.unit.IntOffset>()
    val fade = PlTheme.motion.fastEffectsSpec<Float>()
    Row(modifier) {
        text.forEachIndexed { i, ch ->
            key(text.length - i) {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        (slideInVertically(spec) { rollPx } + fadeIn(fade)) togetherWith (slideOutVertically(spec) { -rollPx } + fadeOut(fade))
                    },
                    label = "digit",
                ) { c -> Text(c.toString(), style = style, color = color) }
            }
        }
    }
}

@Composable
private inline fun key(k: Int, content: @Composable () -> Unit) = androidx.compose.runtime.key(k) { content() }

/** "2–1" with each side a [RollingNumber]; the en dash never moves. Always home–away. */
@Composable
fun AnimatedScore(home: Int, away: Int, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    Row(modifier.clearAndSetSemantics { contentDescription = "$home–$away" }, verticalAlignment = Alignment.CenterVertically) {
        RollingNumber(home, style, color = color)
        Text(Format.DASH, style = style, color = color)
        RollingNumber(away, style, color = color)
    }
}

/** What a match token says, by state (design.md 4.2). Exactly one of time, live minute, HT, FT or P–P. */
object BugText {
    fun time(m: Match): String = if (m.tbc) "TBC" else Format.time(m.kickoff)
    fun label(m: Match): String? = when (m.state) {
        MatchState.Live -> m.clockLabel
        MatchState.HalfTime -> "HT"
        else -> null
    }
    fun spoken(m: Match): String = when (m.state) {
        MatchState.Scheduled -> "${m.home.club.shortName} v ${m.away.club.shortName}, kick-off ${time(m)}"
        MatchState.Postponed -> "${m.home.club.shortName} v ${m.away.club.shortName}, postponed"
        MatchState.Live -> "${m.home.club.shortName} ${m.home.score ?: 0}, ${m.away.club.shortName} ${m.away.score ?: 0}, live, ${m.clockLabel ?: ""}"
        MatchState.HalfTime -> "${m.home.club.shortName} ${m.home.score ?: 0}, ${m.away.club.shortName} ${m.away.score ?: 0}, half-time"
        MatchState.FullTime -> "${m.home.club.shortName} ${m.home.score ?: 0}, ${m.away.club.shortName} ${m.away.score ?: 0}, full time"
    }
}

/**
 * ScoreBug.Row (design.md 4.2): a 72 × 36 Pill.
 * - Scheduled: chip fill, kickoff time in scoreS. Postponed: chip, "P–P".
 * - Live: live fill, score in scoreS onLive, with "67'" in scoreXS live below.
 * - HT: ink, score, "HT" below. FT: ink, score in white.
 *
 * The label below (and a 12 dp bell when [belled] and pre-match) **hangs** under the pill without taking
 * layout space when [hangLabel] is true, so rows can centre the pill on their names. Goals roll the digits
 * and morph the pill Pill → SoftBoom → Pill ([moment]). [shared]: shared-bounds with the match header.
 */
@Composable
fun ScoreBugRow(
    match: Match,
    modifier: Modifier = Modifier,
    belled: Boolean = false,
    hangLabel: Boolean = true,
    shared: Boolean = true,
    moment: GoalMoment = rememberGoalMoment(match),
) {
    val colors = PlTheme.colors
    val (fill, on) = when (match.state) {
        MatchState.Scheduled, MatchState.Postponed -> colors.chip to colors.onSurface
        MatchState.Live -> colors.live to colors.onLive
        MatchState.HalfTime, MatchState.FullTime -> colors.ink to colors.onInk
    }
    val boom = moment.boom.value
    val shape: Shape = if (boom > 0f) MorphShape(pillBoom, boom) else RoundedCornerShape(50)
    val label = BugText.label(match)
    val showBell = belled && match.state == MatchState.Scheduled
    Layout(
        modifier = modifier.clearAndSetSemantics { contentDescription = BugText.spoken(match) },
        content = {
            Box(
                Modifier
                    .size(72.dp, 36.dp)
                    .sharedScoreBug(if (shared) match.id else null)
                    .graphicsLayer { val s = 1f + (PlMotion.GOAL_SCALE - 1f) * boom; scaleX = s; scaleY = s }
                    .clip(shape)
                    .background(fill),
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalContentColor provides on) { BugCore(match, PlType.scoreS, on) }
            }
            if (label != null) {
                Text(label, style = PlType.scoreXS, color = if (match.state == MatchState.Live) colors.live else colors.onSurfaceVariant)
            } else if (showBell) {
                PlIcon(PlIcons.notificationsActive, null, size = 12.dp, tint = colors.onSurfaceVariant)
            }
        },
    ) { measurables, constraints ->
        val pill = measurables[0].measure(Constraints())
        val below = measurables.getOrNull(1)?.measure(Constraints())
        val gap = 3.dp.roundToPx()
        val h = if (hangLabel || below == null) pill.height else pill.height + gap + below.height
        layout(pill.width, h) {
            pill.place(0, 0)
            below?.place((pill.width - below.width) / 2, pill.height + gap)
        }
    }
}

/** The bug's centre: time, "P–P" or the (rolling) score. */
@Composable
private fun BugCore(match: Match, style: TextStyle, color: Color) {
    when {
        match.state == MatchState.Postponed -> Text("P${Format.DASH}P", style = style, color = color)
        match.state == MatchState.Scheduled || match.home.score == null || match.away.score == null ->
            Text(BugText.time(match), style = style, color = color)
        else -> AnimatedScore(match.home.score, match.away.score, style, color = color)
    }
}

/**
 * ScoreBug.Mini (design.md 4.2): an inline 28 dp ink chip — crest 16, abbr, score (or time), abbr, crest 16 —
 * all in scoreXS. Used in compact bars, news chips and previous-meeting lines.
 */
@Composable
fun ScoreBugMini(match: Match, modifier: Modifier = Modifier, clickable: Boolean = false) {
    val colors = PlTheme.colors
    InkPanel(modifier.height(28.dp), shape = RoundedCornerShape(50)) {
        Row(
            Modifier.padding(horizontal = 8.dp).height(28.dp).clearAndSetSemantics { contentDescription = BugText.spoken(match) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ClubCrest(match.home.club, 16.dp, plate = CrestPlate.Club, clickable = clickable, contentDescription = null)
            Text(match.home.club.abbr, style = PlType.scoreXS, color = colors.onInk)
            val core = when {
                match.state == MatchState.Postponed -> "P${Format.DASH}P"
                match.hasScore -> Format.score(match) ?: ""
                else -> BugText.time(match)
            }
            Text(core, style = PlType.scoreXS, color = if (match.state == MatchState.Live) colors.volt else colors.onInk)
            Text(match.away.club.abbr, style = PlType.scoreXS, color = colors.onInk)
            ClubCrest(match.away.club, 16.dp, plate = CrestPlate.Club, clickable = clickable, contentDescription = null)
        }
    }
}

/**
 * ScoreBlock — the hero member of the ScoreBug family (design.md 3.8, 4.2): the match header's ink centre
 * block, 124 dp wide, radius 28, padding 12, wrapping its height.
 *
 * | State | Top | Main | Below |
 * |---|---|---|---|
 * | Pre-match | StatusChip date | kickoff in scoreXL volt (autosize 48 → 34) | "in 3 days" labelSmall |
 * | Live | LiveChip "67'" | score scoreHero (48 when a side has 10+), digit roll | "HT 1–0" once past HT, then the wavy |
 * | Half-time | "Half-time" volt text | score | flat wave |
 * | Full time | "Full time" volt text | score | "HT 1–0" |
 * | Postponed | "Postponed" | original kickoff, scoreL onInkVariant, struck through | — |
 *
 * [amplitude] drives the wave (the Match centre passes the momentum-driven value, 1.7).
 */
@Composable
fun ScoreBlock(
    match: Match,
    modifier: Modifier = Modifier,
    subline: String? = defaultSubline(match),
    amplitude: () -> Float = { 1f },
    moment: GoalMoment = rememberGoalMoment(match),
    shared: Boolean = true,
) {
    val colors = PlTheme.colors
    InkPanel(modifier.width(124.dp).sharedScoreBug(if (shared) match.id else null), shape = RoundedCornerShape(28.dp)) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (match.state) {
                MatchState.Live -> LiveChip(match.clockLabel)
                MatchState.HalfTime -> StatusChip("Half-time", textColor = colors.volt)
                MatchState.FullTime -> StatusChip("Full time", textColor = colors.volt)
                MatchState.Postponed -> StatusChip("Postponed")
                MatchState.Scheduled -> StatusChip(Format.shortDate(match.kickoff))
            }
            Spacer(Modifier.height(8.dp))
            val boom = moment.boom.value
            Box(
                Modifier.fillMaxWidth().graphicsLayer { val s = 1f + (PlMotion.GOAL_SCALE - 1f) * boom; scaleX = s; scaleY = s },
                contentAlignment = Alignment.Center,
            ) {
                val home = match.home.score
                val away = match.away.score
                when {
                    match.state == MatchState.Postponed -> Text(
                        BugText.time(match),
                        style = PlType.scoreL.copy(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough),
                        color = colors.onInkVariant,
                    )
                    match.state == MatchState.Scheduled || home == null || away == null -> Text(
                        BugText.time(match),
                        style = PlType.scoreXL,
                        color = colors.volt,
                        maxLines = 1,
                        // 48 → 40 per 3.8 doesn't fit "20:00" in the 100 dp column; the step goes on to 34.
                        autoSize = TextAutoSize.StepBased(34.sp, 48.sp, 2.sp),
                    )
                    else -> {
                        val style = if (home >= 10 || away >= 10) PlType.scoreHero.copy(fontSize = 48.sp, lineHeight = 48.sp) else PlType.scoreHero
                        AnimatedScore(home, away, style, color = colors.onInk)
                    }
                }
            }
            if (subline != null) {
                Spacer(Modifier.height(8.dp))
                Text(subline, style = PlTheme.typography.labelSmall, color = colors.onInkVariant, maxLines = 1)
            }
            if (match.isLive) {
                Spacer(Modifier.height(10.dp))
                LiveProgress(match, Modifier.width(100.dp).height(10.dp), amplitude = amplitude)
            }
        }
    }
}

/** HT score once the second half is on or the match is over; "in 3 days" before it. */
fun defaultSubline(m: Match): String? = when (m.state) {
    MatchState.Scheduled -> Format.relativeTime(m.kickoff)
    MatchState.Live -> if (m.half == com.plbox.app.model.Half.Second) Format.halfTime(m) else null
    MatchState.FullTime -> Format.halfTime(m)
    MatchState.HalfTime, MatchState.Postponed -> null
}
