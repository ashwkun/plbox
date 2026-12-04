package com.plbox.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.testTag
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
import com.plbox.app.ui.nav.SharedKeys
import com.plbox.app.ui.nav.sharedScoreBug
import kotlin.math.PI
import kotlin.math.sin
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.MorphShape
import com.plbox.app.ui.theme.PlMotion
import com.plbox.app.ui.theme.PlShapes
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.rememberReducedMotion

/**
 * The goal moment for one match on screen (design.md 1.7): when a side's score goes up after first
 * composition, [homeGoals]/[awayGoals] tick (feed them to `ClubCrest(celebrate = …)`), [boom] runs 0 → 1 on a
 * slowSpatial spring ([pulse] maps it to 0 → 1 → 0 for the bug's Pill → SoftBoom → Pill morph) and one `Confirm`
 * haptic fires. Call [rememberGoalMoment] once per match per screen.
 */
@Stable
class GoalMoment internal constructor() {
    var homeGoals by mutableIntStateOf(0)
        internal set
    var awayGoals by mutableIntStateOf(0)
        internal set
    val boom = Animatable(0f)
    /** 0 → 1 → 0 over the boom; read it in a draw or layer block. */
    val pulse: Float get() = sin(PI.toFloat() * boom.value.coerceIn(0f, 1f)).coerceIn(0f, 1f)
}

/** Score rises within this long of first composition are a refresh catching up (cache → network), not a goal. */
const val GOAL_GRACE_MS = 1500L

/**
 * One haptic per goal across the whole app (A23): every bug, row and card showing the same match asks [claim]
 * with the match's goal total, and only the first asker for a new total gets to buzz. The shell provides one.
 */
class GoalHaptics {
    private val seen = HashMap<String, Int>()

    /** True the first time [total] goals are seen rising for [matchId]. */
    @Synchronized
    fun claim(matchId: String, total: Int): Boolean {
        val before = seen[matchId] ?: -1
        if (total <= before) return false
        seen[matchId] = total
        return true
    }
}

/** The shell's [GoalHaptics]. */
val LocalGoalHaptics = androidx.compose.runtime.staticCompositionLocalOf { GoalHaptics() }

/**
 * The [GoalMoment] for [match]. It celebrates only when [armed] — off by default; pass true for a followed club's
 * or a belled match that is live, or for the match the user has open — and only for score rises seen at least
 * [GOAL_GRACE_MS] after first composition, so opening a screen whose cached score is behind never plays a goal.
 * The haptic fires once per goal app-wide ([LocalGoalHaptics]).
 */
@Composable
fun rememberGoalMoment(match: Match, armed: Boolean = false): GoalMoment {
    val moment = remember(match.id) { GoalMoment() }
    val haptics = LocalHapticFeedback.current
    val dedupe = LocalGoalHaptics.current
    val reduced = rememberReducedMotion()
    val spec = PlTheme.motion.slowSpatialSpec<Float>()
    val born = remember(match.id) { SystemClock.uptimeMillis() }
    val last = remember(match.id) { intArrayOf(match.home.score ?: -1, match.away.score ?: -1) }
    val home = match.home.score ?: -1
    val away = match.away.score ?: -1
    LaunchedEffect(match.id, home, away) {
        val homeUp = last[0] >= 0 && home > last[0]
        val awayUp = last[1] >= 0 && away > last[1]
        last[0] = home
        last[1] = away
        if (!homeUp && !awayUp) return@LaunchedEffect
        if (!armed || SystemClock.uptimeMillis() - born < GOAL_GRACE_MS) return@LaunchedEffect
        if (homeUp) moment.homeGoals++
        if (awayUp) moment.awayGoals++
        if (dedupe.claim(match.id, home + away)) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        if (reduced) return@LaunchedEffect
        moment.boom.snapTo(0f)
        moment.boom.animateTo(1f, spec)
        moment.boom.snapTo(0f)
    }
    return moment
}

/** A 2:1 pill and SoftBoom in the unit square, so [MorphShape] draws an exact pill in a 2:1 box. */
private val pillBoom: Morph by lazy {
    val pill = RoundedPolygon.pill(width = 2f, height = 1f).transformed(PointTransformer { x, y -> TransformResult((x + 1f) / 2f, y + 0.5f) })
    Morph(pill, PlShapes.goalJustHappenedPolygon)
}

/**
 * A number whose changed digits roll 24 dp (`AnimatedContent` per digit, fastSpatial), clipped to its line:
 * up when the number rises, down when it falls (a VAR-cancelled goal). Right-aligned so 9 → 10 adds a digit on
 * the left.
 */
@Composable
fun RollingNumber(value: Int, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    val text = value.toString()
    val rollPx = with(LocalDensity.current) { PlMotion.DIGIT_ROLL_DP.dp.roundToPx() }
    val spec = PlTheme.motion.fastSpatialSpec<androidx.compose.ui.unit.IntOffset>()
    val fade = PlTheme.motion.fastEffectsSpec<Float>()
    val previous = remember { intArrayOf(value) }
    val up = value >= previous[0]
    SideEffect { previous[0] = value }
    Row(modifier.clipToBounds()) {
        text.forEachIndexed { i, ch ->
            key(text.length - i) {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        val d = if (up) rollPx else -rollPx
                        (slideInVertically(spec) { d } + fadeIn(fade)) togetherWith (slideOutVertically(spec) { -d } + fadeOut(fade))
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

/**
 * What a match token says, by state (design.md 4.2, content.md 2.2): exactly one of time, live minute, HT, FT,
 * P–P, "Stopped" (Suspended) or the score (S9 Abandoned, with [subLine]).
 */
object BugText {
    fun time(m: Match): String = if (m.tbc) "TBC" else Format.time(m.kickoff)
    fun label(m: Match): String? = when {
        m.state == MatchState.Live && m.suspended -> listOfNotNull("Stopped", m.stoppedAt).joinToString(" ")
        m.state == MatchState.Live -> m.clockLabel
        m.state == MatchState.HalfTime -> "HT"
        else -> null
    }
    /** S9 row sub-lines (content.md 5.1): "Abandoned 67'", "New date TBC"; null otherwise. */
    fun subLine(m: Match): String? = when {
        m.abandoned -> listOfNotNull("Abandoned", m.stoppedAt).joinToString(" ")
        m.state == MatchState.Postponed -> "New date TBC"
        else -> null
    }
    fun spoken(m: Match): String {
        val h = m.home.club.shortName
        val a = m.away.club.shortName
        val score = "$h ${m.home.score ?: 0}, $a ${m.away.score ?: 0}"
        return when {
            m.abandoned -> "$score, abandoned" + (m.stoppedAt?.let { " after $it" } ?: "")
            m.state == MatchState.Scheduled -> "$h v $a, kick-off ${time(m)}"
            m.state == MatchState.Postponed -> "$h v $a, postponed"
            m.state == MatchState.Live && m.suspended -> "$score, play stopped, ${m.clockLabel ?: ""}"
            m.state == MatchState.Live -> "$score, live, ${m.clockLabel ?: ""}"
            m.state == MatchState.HalfTime -> "$score, half-time"
            else -> "$score, full time"
        }
    }
}

/**
 * ScoreBug.Row (design.md 4.2): a 72 × 36 Pill.
 * - Scheduled: chip fill, kickoff time in scoreS. Postponed: chip, "P–P". Abandoned: chip, the score (the row's
 *   sub-line says "Abandoned 67'").
 * - Live: live fill, score in scoreS onLive, with "67'" (or "Stopped") in scoreXS live below.
 * - HT: ink, score, "HT" below. FT: ink, score in white.
 *
 * The label below (and a 12 dp bell when [belled] and pre-match) **hangs** under the pill without taking
 * layout space when [hangLabel] is true, so rows can centre the pill on their names. Goals roll the digits
 * and morph the pill Pill → SoftBoom → Pill ([moment], drawn in the layer phase). [sharedFrom]: the origin
 * (see `SharedKeys`); the bug then grows into the match header's ScoreBlock. [label] overrides the hanging
 * label. [backdrop] is what the bug sits on: an HT/FT ink pill that would vanish into it (dark ink on dark
 * followTint) switches to inkRaised, and gets a stroke if that is still too close.
 */
@Composable
fun ScoreBugRow(
    match: Match,
    modifier: Modifier = Modifier,
    belled: Boolean = false,
    hangLabel: Boolean = true,
    sharedFrom: String? = null,
    moment: GoalMoment = rememberGoalMoment(match),
    label: String? = BugText.label(match),
    backdrop: Color = PlTheme.colors.card,
) {
    val colors = PlTheme.colors
    val (target, onTarget) = when (match.state) {
        MatchState.Scheduled, MatchState.Postponed -> colors.chip to colors.onSurface
        MatchState.Live -> colors.live to colors.onLive
        MatchState.HalfTime, MatchState.FullTime -> bugInk(colors.ink, colors.inkRaised, backdrop) to colors.onInk
    }
    // Kick-off, half-time and full time recolour the pill smoothly (defaultEffects).
    val fill by androidx.compose.animation.animateColorAsState(target, PlTheme.motion.defaultEffectsSpec(), label = "bugFill")
    val on by androidx.compose.animation.animateColorAsState(onTarget, PlTheme.motion.defaultEffectsSpec(), label = "bugOn")
    // The bug must always read as an object (design.md 1.1): stroke it when even inkRaised is close to the row.
    val stroke = ClubColors.contrast(fill, backdrop) < BUG_MIN_CONTRAST
    val showBell = belled && match.state == MatchState.Scheduled
    Layout(
        modifier = modifier.clearAndSetSemantics { contentDescription = BugText.spoken(match) },
        content = {
            Box(
                Modifier
                    .size(72.dp, 36.dp)
                    .sharedScoreBug(SharedKeys.scoreBug(match.id, sharedFrom))
                    .graphicsLayer {
                        val b = moment.pulse
                        val s = 1f + (PlMotion.GOAL_SCALE - 1f) * b
                        scaleX = s; scaleY = s
                        shape = if (b > 0f) MorphShape(pillBoom, b) else PillShape
                        clip = true
                    }
                    .background(fill)
                    .then(if (stroke) Modifier.border(1.dp, colors.onInk.copy(alpha = 0.24f), PillShape) else Modifier),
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

private val PillShape = RoundedCornerShape(50)

/** Below this contrast with what it sits on, an ink bug falls back to inkRaised, then gets a stroke. */
private const val BUG_MIN_CONTRAST = 1.3

private fun bugInk(ink: Color, raised: Color, backdrop: Color): Color =
    if (ClubColors.contrast(ink, backdrop) >= BUG_MIN_CONTRAST) ink else raised

/** The bug's phase class: a change of class (kick-off, HT, FT) swaps the core; goals only roll digits. */
private fun bugPhase(m: Match): Int = when {
    m.abandonedScore != null -> 5
    m.state == MatchState.Postponed -> 4
    m.state == MatchState.Scheduled || m.home.score == null || m.away.score == null -> 0
    m.state == MatchState.Live -> 1
    m.state == MatchState.HalfTime -> 2
    else -> 3
}

/**
 * The bug's centre: time, "P–P" or the (rolling) score. A phase change (Pre → Live → HT → FT) fades and scales
 * the new core in (fastSpatial from 90 %) over the old one fading out; within a phase the content updates in place.
 */
@Composable
private fun BugCore(match: Match, style: TextStyle, color: Color) {
    val reduced = rememberReducedMotion()
    val fIn = PlTheme.motion.defaultEffectsSpec<Float>()
    val sIn = PlTheme.motion.fastSpatialSpec<Float>()
    val fOut = PlTheme.motion.fastEffectsSpec<Float>()
    AnimatedContent(
        targetState = match,
        contentKey = ::bugPhase,
        transitionSpec = {
            if (reduced) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
            else (fadeIn(fIn) + androidx.compose.animation.scaleIn(sIn, initialScale = 0.9f)) togetherWith
                fadeOut(fOut) using androidx.compose.animation.SizeTransform(clip = false)
        },
        contentAlignment = Alignment.Center,
        label = "bugCore",
    ) { m -> BugCoreContent(m, style, color) }
}

@Composable
private fun BugCoreContent(match: Match, style: TextStyle, color: Color) {
    when {
        match.abandonedScore != null -> Text(Format.score(match).orEmpty(), style = style, color = color)
        match.state == MatchState.Postponed -> Text("P${Format.DASH}P", style = style, color = color)
        match.state == MatchState.Scheduled || match.home.score == null || match.away.score == null ->
            Text(BugText.time(match), style = style, color = color)
        else -> AnimatedScore(match.home.score, match.away.score, style, color = color)
    }
}

/**
 * ScoreBug.Mini (design.md 4.2): an inline 28 dp ink chip — crest 16, abbr, score (or time), abbr, crest 16 —
 * all in scoreXS onInk, with a 6 dp live dot before the score while live. Used in compact bars, news chips and
 * previous-meeting lines. With [onClick] the whole chip is one target, tagged `match-row` (for example
 * `onClick = { nav.openMatch(match.id) }`).
 */
@Composable
fun ScoreBugMini(match: Match, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, sharedFrom: String? = null) {
    val colors = PlTheme.colors
    val click = if (onClick != null) {
        Modifier.clickable(onClickLabel = "Open match", role = Role.Button, onClick = onClick)
    } else Modifier
    InkPanel(modifier.height(28.dp), shape = RoundedCornerShape(50)) {
        Row(
            Modifier
                .then(click)
                .padding(horizontal = 8.dp)
                .height(28.dp)
                .clearAndSetSemantics {
                    contentDescription = BugText.spoken(match)
                    if (onClick != null) testTag = "match-row"
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ClubCrest(match.home.club, 16.dp, plate = CrestPlate.Club, clickable = false, contentDescription = null, sharedKey = SharedKeys.matchCrest(match.id, true, sharedFrom))
            Text(match.home.club.abbr, style = PlType.scoreXS, color = colors.onInk)
            if (match.state == MatchState.Live) LiveDot(size = 6.dp, pulse = !match.suspended)
            val core = when {
                match.abandonedScore != null -> Format.score(match).orEmpty()
                match.state == MatchState.Postponed -> "P${Format.DASH}P"
                match.hasScore -> Format.score(match) ?: ""
                else -> BugText.time(match)
            }
            // An abandoned score is not a result: greyed, as in the ScoreBlock.
            Text(
                core, style = PlType.scoreXS, color = if (match.abandoned) colors.onInkVariant else colors.onInk,
                modifier = Modifier.sharedScoreBug(SharedKeys.scoreBug(match.id, sharedFrom)),
            )
            Text(match.away.club.abbr, style = PlType.scoreXS, color = colors.onInk)
            ClubCrest(match.away.club, 16.dp, plate = CrestPlate.Club, clickable = false, contentDescription = null, sharedKey = SharedKeys.matchCrest(match.id, false, sharedFrom))
        }
    }
}

/**
 * ScoreBlock — the hero member of the ScoreBug family (design.md 3.8, 4.2): the match header's ink centre
 * block, 124 dp wide, radius 28, padding 12, wrapping its height. Spoken as one phrase ([BugText.spoken]).
 *
 * | State | Top | Main | Below |
 * |---|---|---|---|
 * | Pre-match | StatusChip "Today" / "Tomorrow" / "Sat 5 Dec" | kickoff in scoreXL volt (autosize 48 → 34) | "in 3 h" labelSmall |
 * | Live | LiveChip "67'" ("Play stopped" when Suspended) | score scoreHero (48 when a side has 10+, then scaled to fit), digit roll | "HT 1–0" once past HT, then the wavy |
 * | Half-time | "Half-time" volt text | score | flat wave |
 * | Full time | "Full time" volt text | score | "HT 1–0" |
 * | Postponed | "Postponed" | original kickoff, scoreL onInkVariant, struck through | "New date TBC" |
 * | Abandoned | "Abandoned" | score, scoreHero onInkVariant | "after 67'" |
 *
 * [amplitude] drives the wave (the Match centre passes the momentum-driven value, 1.7). [sharedFrom]: the
 * route's origin, so the tapped bug grows into this block.
 */
@Composable
fun ScoreBlock(
    match: Match,
    modifier: Modifier = Modifier,
    subline: String? = defaultSubline(match),
    amplitude: () -> Float = { 1f },
    moment: GoalMoment = rememberGoalMoment(match),
    sharedFrom: String? = null,
) {
    val colors = PlTheme.colors
    InkPanel(
        modifier
            .width(124.dp)
            .sharedScoreBug(SharedKeys.scoreBug(match.id, sharedFrom))
            .clearAndSetSemantics { contentDescription = BugText.spoken(match) },
        shape = RoundedCornerShape(28.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when {
                match.abandoned -> StatusChip("Abandoned")
                // "Play stopped" is wider than the 100 dp column; let it spill into the padding rather than wrap.
                match.state == MatchState.Live ->
                    LiveChip(match.clockLabel, Modifier.wrapContentWidth(unbounded = true), stopped = match.suspended)
                match.state == MatchState.HalfTime -> StatusChip("Half-time", textColor = colors.volt)
                match.state == MatchState.FullTime -> StatusChip("Full time", textColor = colors.volt)
                match.state == MatchState.Postponed -> StatusChip("Postponed")
                else -> StatusChip(Format.relativeDay(Format.date(match.kickoff)))
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth().graphicsLayer { val s = 1f + (PlMotion.GOAL_SCALE - 1f) * moment.pulse; scaleX = s; scaleY = s },
                contentAlignment = Alignment.Center,
            ) {
                val home = match.home.score
                val away = match.away.score
                val big = home != null && away != null && (home >= 10 || away >= 10)
                val heroStyle = if (big) PlType.scoreHero.copy(fontSize = 48.sp, lineHeight = 48.sp) else PlType.scoreHero
                when {
                    match.abandoned && home != null && away != null ->
                        AnimatedScore(home, away, heroStyle, Modifier.shrinkToFit(), color = colors.onInkVariant)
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
                    else -> AnimatedScore(home, away, heroStyle, Modifier.shrinkToFit(), color = colors.onInk)
                }
            }
            if (subline != null) {
                Spacer(Modifier.height(8.dp))
                Text(subline, style = PlTheme.typography.labelSmall, color = colors.onInkVariant, maxLines = 1)
            }
            if (match.isLive) {
                Spacer(Modifier.height(10.dp))
                LiveProgress(match, Modifier.width(100.dp).height(10.dp), amplitude = { if (match.suspended) 0f else amplitude() })
            }
        }
    }
}

/**
 * Measures the content at its natural width and, when that is wider than the space given, scales it down to
 * fit (keeping its height, so the block doesn't jump between scores). "10–2" at scoreHero, or 48 sp, is wider
 * than the 100 dp column.
 */
private fun Modifier.shrinkToFit(): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
    val max = constraints.maxWidth
    if (p.width <= max) {
        layout(p.width, p.height) { p.place(0, 0) }
    } else {
        val scale = max.toFloat() / p.width
        layout(max, p.height) { p.placeWithLayer((max - p.width) / 2, 0) { scaleX = scale; scaleY = scale } }
    }
}

/** HT score once the second half is on or the match is over; "in 3 h" before it; the minute it stopped. */
fun defaultSubline(m: Match): String? = when {
    m.abandoned -> m.stoppedAt?.let { "after $it" }
    m.state == MatchState.Scheduled -> Format.relativeTime(m.kickoff)
    m.state == MatchState.Live -> if (m.half == com.plbox.app.model.Half.Second) Format.halfTime(m) else null
    m.state == MatchState.FullTime -> Format.halfTime(m)
    m.state == MatchState.Postponed -> "New date TBC"
    else -> null
}
