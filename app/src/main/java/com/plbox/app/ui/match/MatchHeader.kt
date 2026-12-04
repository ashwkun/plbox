package com.plbox.app.ui.match

import androidx.compose.animation.AnimatedContent
import com.plbox.app.ui.nav.sharedCrest
import com.plbox.app.ui.nav.sharedBounds
import com.plbox.app.ui.nav.SharedResize
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.border
import androidx.compose.animation.scaleIn
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plbox.app.R
import com.plbox.app.data.matchcentre.CentreModel
import com.plbox.app.data.matchcentre.HeaderModel
import com.plbox.app.data.matchcentre.InfoKind
import com.plbox.app.data.matchcentre.MatchControl
import com.plbox.app.data.matchcentre.Phase
import com.plbox.app.data.matchcentre.ScorerLine
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.model.Side
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.BallGlyph
import com.plbox.app.ui.components.CardColour
import com.plbox.app.ui.components.CardGlyph
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ClubPanel
import com.plbox.app.ui.components.CrestPlate
import com.plbox.app.ui.components.GoalMoment
import com.plbox.app.ui.components.InkPanel
import com.plbox.app.ui.components.LiveChip
import com.plbox.app.ui.components.LiveDot
import com.plbox.app.ui.components.LiveProgress
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.StatusChip
import com.plbox.app.ui.components.AnimatedScore
import com.plbox.app.ui.components.rememberGoalMoment
import com.plbox.app.ui.nav.ImmersiveHeader
import com.plbox.app.ui.nav.LocalAppActions
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.nav.SharedKeys
import com.plbox.app.ui.nav.sharedScoreBug
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlMotion
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.rememberReducedMotion

/**
 * The immersive match header (design.md 3.8, content.md 4.1): split club panels; the top row (matchweek pill, and
 * "Mute this match" in the trailing slot for a followed club's match); three columns (128 | 124 | 128 inside 16 dp
 * margins, so the score never touches a name) with the side columns centred on the ScoreBlock; then the info band,
 * which carries the "Line-ups out" chip. [model] is null until the centre's model is built: the header then draws
 * from [seed] (the last header this match showed) or [match] alone, and grows into its model once.
 */
@Composable
internal fun MatchHeader(
    match: Match,
    model: CentreModel?,
    homeFill: Color,
    awayFill: Color,
    from: String?,
    otherLive: List<Match>,
    seed: HeaderSeed? = null,
) {
    val header = model?.header ?: seed?.header
    val phase = model?.situation?.phase ?: seed?.phase
    val moment = rememberGoalMoment(match, armed = match.isLive)
    val flash = rememberGoalFlash(moment)
    val colors = PlTheme.colors
    // A panel that barely differs from ink (Fulham's black) gets a 1 dp onInk 14% stroke on what sits over it.
    val homeStroke = ClubColors.contrast(homeFill, colors.ink) < STROKE_CONTRAST
    val awayStroke = ClubColors.contrast(awayFill, colors.ink) < STROKE_CONTRAST
    // Scroll-linked collapse: the header's own position drives a gentle fade and parallax of its content.
    val collapse = remember { mutableFloatStateOf(0f) }
    // Without a seed, the header grows into its model once (scorers, chips), then holds still.
    var grow by remember { mutableStateOf(header == null) }
    val scale = com.plbox.app.ui.theme.motionScale()
    LaunchedEffect(header != null) {
        if (header != null && grow) {
            // The window follows the animator duration scale, like the animation it waits for.
            kotlinx.coroutines.delay((GROW_MS * scale).toLong())
            grow = false
        }
    }
    Column(
        Modifier.fillMaxWidth().onGloballyPositioned { c ->
            val h = c.size.height.toFloat().takeIf { it > 0f } ?: return@onGloballyPositioned
            collapse.floatValue = (-c.positionInRoot().y / (h * 0.6f)).coerceIn(0f, 1f)
        },
    ) {
        ImmersiveHeader(
            modifier = if (grow) Modifier.animateContentSize(PlTheme.motion.defaultSpatialSpec()) else Modifier,
            background = {
                Row(Modifier.fillMaxSize()) {
                    ClubPanel(match.home.club.palette, Modifier.weight(1f).fillMaxSize().goalRing(flash.home), fill = homeFill, stroke = false) {}
                    ClubPanel(match.away.club.palette, Modifier.weight(1f).fillMaxSize().goalRing(flash.away), fill = awayFill, stroke = false) {}
                }
            },
        ) {
            Column(Modifier.fillMaxWidth().graphicsLayer {
                val c = collapse.floatValue
                alpha = 1f - 0.85f * c
                translationY = c * 24.dp.toPx()
            }) {
                TopRow(match, header, awayStroke)
                HeaderColumns(
                    homeTop = { SideTop(match, match.home, home = true, header, homeFill, moment.homeGoals, from) },
                    homeLines = { SideLines(match.home, home = true, header, homeFill) },
                    score = { CentreScoreBlock(match, header, phase, moment, from, stroke = homeStroke || awayStroke) },
                    awayTop = { SideTop(match, match.away, home = false, header, awayFill, moment.awayGoals, from) },
                    awayLines = { SideLines(match.away, home = false, header, awayFill) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                // The header ends 16 dp under the ScoreBlock (or the longest scorer list).
                Spacer(Modifier.height(16.dp))
            }
            InfoBand(header, stroke = homeStroke || awayStroke, tv = headerTv(match, phase))
        }
        OtherMatchStrip(otherLive)
    }
}

/** What the header last showed for a match, so a reopened match draws its scorers in the first frame. */
@androidx.compose.runtime.Immutable
internal data class HeaderSeed(val header: HeaderModel, val phase: Phase)

/**
 * The last [HeaderSeed] per match, for the life of the process (the back stack and the next visit): MatchScreen
 * writes each model's header; the next MatchScreen for that match draws it until its own model is built.
 */
internal object HeaderSeeds {
    private val seeds = object : LinkedHashMap<String, HeaderSeed>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, HeaderSeed>?) = size > 24
    }

    @Synchronized
    operator fun get(matchId: String): HeaderSeed? = seeds[matchId]

    @Synchronized
    operator fun set(matchId: String, seed: HeaderSeed) {
        seeds[matchId] = seed
    }
}

private const val STROKE_CONTRAST = 1.5
private const val GROW_MS = 700L

/**
 * The top row (56 dp): the matchweek pill, centred; with "Mute this match" it moves to the start (after the back
 * button) and the pill takes the trailing slot. When the status chip carries the date (S8 Archived, another
 * season), the pill reads only "Matchweek 1".
 */
@Composable
private fun TopRow(match: Match, header: HeaderModel?, stroke: Boolean) {
    val mute = header?.control == MatchControl.Mute
    val dated = header?.status != null
    val label = if (mute || dated) Format.matchweek(match.matchweek) else "${Format.matchweek(match.matchweek)} · ${Format.shortDate(match.kickoff)}"
    Box(Modifier.fillMaxWidth().height(56.dp)) {
        val pill: @Composable (Modifier) -> Unit = { m ->
            InkPanel(m.height(28.dp), shape = RoundedCornerShape(50)) {
                Text(
                    label,
                    style = PlTheme.typography.labelMedium,
                    color = PlTheme.colors.onInk,
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 12.dp),
                )
            }
        }
        if (mute) {
            Row(Modifier.fillMaxSize().padding(start = 64.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                pill(Modifier)
                Spacer(Modifier.weight(1f).widthIn(min = 8.dp))
                MutePill(match, stroke)
            }
        } else {
            pill(Modifier.align(Alignment.Center))
        }
    }
}

/**
 * The three columns: each side's crest, name and formation centred on the ScoreBlock's height; its scorer lines
 * hang under it. Side columns are 128 dp (narrower on small screens, never under the score).
 */
@Composable
private fun HeaderColumns(
    homeTop: @Composable () -> Unit,
    homeLines: @Composable () -> Unit,
    score: @Composable () -> Unit,
    awayTop: @Composable () -> Unit,
    awayLines: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    androidx.compose.ui.layout.Layout(
        contents = listOf(homeTop, homeLines, score, awayTop, awayLines),
        modifier = modifier.fillMaxWidth(),
    ) { (ht, hl, sc, at, al), constraints ->
        val width = constraints.maxWidth
        val scoreW = 124.dp.roundToPx()
        val side = minOf(128.dp.roundToPx(), (width - scoreW) / 2)
        val gap = 12.dp.roundToPx()
        val sideC = Constraints(minWidth = side, maxWidth = side)
        val s = sc.map { it.measure(Constraints(maxWidth = scoreW)) }
        val scoreH = s.maxOfOrNull { it.height } ?: 0
        fun column(top: List<androidx.compose.ui.layout.Measurable>, lines: List<androidx.compose.ui.layout.Measurable>): Triple<List<androidx.compose.ui.layout.Placeable>, List<androidx.compose.ui.layout.Placeable>, Int> {
            val t = top.map { it.measure(sideC) }
            val l = lines.map { it.measure(sideC) }
            val th = t.maxOfOrNull { it.height } ?: 0
            val lh = l.maxOfOrNull { it.height } ?: 0
            val y = ((scoreH - th) / 2).coerceAtLeast(0)
            return Triple(t, l, y)
        }
        val (hT, hL, hY) = column(ht, hl)
        val (aT, aL, aY) = column(at, al)
        fun bottom(t: List<androidx.compose.ui.layout.Placeable>, l: List<androidx.compose.ui.layout.Placeable>, y: Int): Int {
            val th = t.maxOfOrNull { it.height } ?: 0
            val lh = l.maxOfOrNull { it.height } ?: 0
            return y + th + if (lh > 0) gap + lh else 0
        }
        val height = maxOf(scoreH, bottom(hT, hL, hY), bottom(aT, aL, aY))
        layout(width, height) {
            val awayX = width - side
            hT.forEach { it.place(0, hY) }
            hL.forEach { it.place(0, hY + (hT.maxOfOrNull { p -> p.height } ?: 0) + gap) }
            s.forEach { it.place((width - it.width) / 2, 0) }
            aT.forEach { it.place(awayX, aY) }
            aL.forEach { it.place(awayX, aY + (aT.maxOfOrNull { p -> p.height } ?: 0) + gap) }
        }
    }
}

// ---- Goal ring ----------------------------------------------------------------------------------

private class GoalFlash(val home: Animatable<Float, *>, val away: Animatable<Float, *>)

/** A 2 dp volt ring flashes around the scoring half for 600 ms (design.md 3.8); never with reduced motion. */
@Composable
private fun rememberGoalFlash(moment: GoalMoment): GoalFlash {
    val home = remember { Animatable(0f) }
    val away = remember { Animatable(0f) }
    val reduced = rememberReducedMotion()
    val firstHome = remember { moment.homeGoals }
    val firstAway = remember { moment.awayGoals }
    LaunchedEffect(moment.homeGoals) {
        if (reduced || moment.homeGoals == firstHome) return@LaunchedEffect
        home.snapTo(1f)
        home.animateTo(0f, tween(PlMotion.GOAL_FLASH_MS))
    }
    LaunchedEffect(moment.awayGoals) {
        if (reduced || moment.awayGoals == firstAway) return@LaunchedEffect
        away.snapTo(1f)
        away.animateTo(0f, tween(PlMotion.GOAL_FLASH_MS))
    }
    return remember { GoalFlash(home, away) }
}

@Composable
private fun Modifier.goalRing(a: Animatable<Float, *>): Modifier {
    val volt = PlTheme.colors.volt
    return drawWithContent {
        drawContent()
        val v = a.value
        if (v <= 0f) return@drawWithContent
        val w = 2.dp.toPx()
        drawRect(volt.copy(alpha = v), topLeft = Offset(w / 2, w / 2), size = Size(size.width - w, size.height - w), style = Stroke(w))
    }
}

// ---- Side columns -------------------------------------------------------------------------------

/**
 * A side's crest (on its plate; tapping opens the club, and the badge flies to the Club header), short name, and
 * the S3 formation. Positions are pre-match only (S1–S3), never once it kicks off.
 */
@Composable
private fun SideTop(match: Match, side: Side, home: Boolean, header: HeaderModel?, fill: Color, celebrate: Int, from: String?) {
    val on = ClubColors.onPanel(side.club.palette, fill)
    val position = header?.positions?.let { if (home) it.first else it.second }?.takeIf { !match.started }
    val formation = header?.formations?.let { if (home) it.first else it.second }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.sharedCrest(SharedKeys.clubCrest(side.club.id, HEADER_ORIGIN))) {
            ClubCrest(
                side.club, 56.dp, plate = CrestPlate.Club, reservePlate = true,
                sharedKey = SharedKeys.matchCrest(match.id, home, from), celebrate = celebrate,
                sharedFrom = HEADER_ORIGIN,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            side.club.shortName,
            style = PlTheme.typography.titleMedium,
            color = on,
            textAlign = TextAlign.Center,
            maxLines = 2,
            autoSize = TextAutoSize.StepBased(14.sp, 18.sp, 1.sp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        )
        if (position != null) {
            Spacer(Modifier.height(4.dp))
            Text(position, style = PlTheme.typography.labelMedium, color = on.copy(alpha = 0.8f), maxLines = 1)
        }
        if (formation != null) {
            Spacer(Modifier.height(4.dp))
            Text(formation, style = PlType.scoreXS, color = on.copy(alpha = 0.85f), maxLines = 1)
        }
    }
}

/** The crest's origin for the header → Club page flight. */
private const val HEADER_ORIGIN = "match-header"

@Composable
private fun SideLines(side: Side, home: Boolean, header: HeaderModel?, fill: Color) {
    val lines = header?.scorers?.let { if (home) it.first else it.second }.orEmpty()
    if (lines.isEmpty()) return
    EventLines(lines, ClubColors.onPanel(side.club.palette, fill))
}

/**
 * Scorers then reds, one line per player (keyed by player and side), up to 4 then "+2 more". Lines there at first
 * composition simply show; a new player's line grows in; a second goal by the same player changes only his
 * minutes, which crossfade.
 */
@Composable
private fun EventLines(lines: List<ScorerLine>, on: Color) {
    val shown = lines.take(4)
    val seen = androidx.compose.runtime.saveable.rememberSaveable { java.util.HashSet(lines.map { it.key }) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        shown.forEach { l ->
            androidx.compose.runtime.key(l.key) {
                val visible = remember { androidx.compose.animation.core.MutableTransitionState(l.key in seen).apply { targetState = true } }
                androidx.compose.runtime.SideEffect { seen.add(l.key) }
                AnimatedVisibility(visibleState = visible, enter = fadeIn(PlTheme.motion.defaultEffectsSpec()) + expandVertically(PlTheme.motion.defaultSpatialSpec())) {
                    val style = PlTheme.typography.bodySmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
                    Row(
                        Modifier.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (l.red) CardGlyph(CardColour.Red, height = 11.dp) else BallGlyph(size = 12.dp, tint = on, contentDescription = null)
                        if (l.name != null && l.minutes != null) {
                            Text(l.name, style = style, color = on, maxLines = 1)
                            val fade = PlTheme.motion.defaultEffectsSpec<Float>()
                            AnimatedContent(l.minutes, transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) using androidx.compose.animation.SizeTransform(clip = false) }, label = "minutes") { mins ->
                                Text(mins, style = style, color = on, maxLines = 2)
                            }
                        } else {
                            Text(l.text, style = style, color = on, maxLines = 2, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
        if (lines.size > 4) Text("+${lines.size - 4} more", style = PlTheme.typography.bodySmall, color = on.copy(alpha = 0.8f))
    }
}

// ---- Score block --------------------------------------------------------------------------------

/** What the ScoreBlock draws from, captured per phase class so an outgoing phase keeps its own content. */
@androidx.compose.runtime.Immutable
private data class BlockState(val match: Match, val header: HeaderModel?, val phase: Phase?)

/** The ScoreBlock's phase class: its content swaps (with a scale-in) only when this changes. */
private fun BlockState.cls(): Int = when {
    match.abandoned -> 3
    match.state == MatchState.Postponed || phase == Phase.NotPlayed -> 4
    match.isLive -> 1
    match.isFinished -> 2
    else -> 0
}

/**
 * The centre column (124 dp ink, radius 28): state chip, then the score, kick-off time or date, then the line under
 * it ("HT 0–1", "in 1 h 5 min", "Back about 21:02") and the live wave. Shared bounds with the tapped score bug
 * (re-measured to the bounds); the content crossfades with a small scale-in when the phase class changes.
 */
@Composable
private fun CentreScoreBlock(match: Match, header: HeaderModel?, phase: Phase?, moment: GoalMoment, from: String?, stroke: Boolean) {
    val colors = PlTheme.colors
    val shape = RoundedCornerShape(28.dp)
    InkPanel(
        Modifier
            .width(124.dp)
            // The bug's content scales into the block (scaleToBounds Fit, centred), never re-laid out mid-flight.
            .sharedBounds(SharedKeys.scoreBug(match.id, from), resize = SharedResize.Scale)
            .then(if (stroke) Modifier.border(1.dp, colors.onInk.copy(alpha = 0.14f), shape) else Modifier)
            .clearAndSetSemantics { contentDescription = com.plbox.app.ui.components.BugText.spoken(match) },
        shape = shape,
    ) {
        val effects = PlTheme.motion.defaultEffectsSpec<Float>()
        val fastEffects = PlTheme.motion.fastEffectsSpec<Float>()
        val pop = PlTheme.motion.fastSpatialSpec<Float>()
        AnimatedContent(
            BlockState(match, header, phase),
            contentKey = { it.cls() },
            transitionSpec = {
                (fadeIn(effects) + scaleIn(pop, initialScale = 0.9f)) togetherWith fadeOut(fastEffects) using SizeTransform(clip = false)
            },
            label = "scoreBlock",
        ) { st -> BlockContent(st.match, st.header, st.phase, moment) }
    }
}

@Composable
private fun BlockContent(match: Match, header: HeaderModel?, phase: Phase?, moment: GoalMoment) {
    val colors = PlTheme.colors
    val z = Format.zone()
    Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // Top: the state chip, with the "+4" board beside the live minute once announced.
        Row(Modifier.wrapContentWidth(unbounded = true), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                match.abandoned -> StatusChip("Abandoned")
                match.state == MatchState.Live -> {
                    LiveChip(match.clockLabel, stopped = match.suspended)
                    header?.added?.let { AddedBoard(it) }
                }
                match.state == MatchState.HalfTime -> StatusChip("Half-time", textColor = colors.volt)
                match.state == MatchState.FullTime -> StatusChip(header?.status ?: "Full time", textColor = colors.volt)
                match.state == MatchState.Postponed -> StatusChip("Postponed")
                phase == Phase.NotPlayed -> StatusChip("Not played")
                header?.dateLarge == true -> StatusChip(com.plbox.app.ui.components.BugText.time(match))
                else -> StatusChip(Format.relativeDay(Format.date(match.kickoff, z)))
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().graphicsLayer { val s = 1f + (PlMotion.GOAL_SCALE - 1f) * moment.pulse; scaleX = s; scaleY = s },
            contentAlignment = Alignment.Center,
        ) {
            val home = match.home.score
            val away = match.away.score
            val big = home != null && away != null && (home >= 10 || away >= 10)
            val hero = if (big) PlType.scoreHero.copy(fontSize = 48.sp, lineHeight = 48.sp) else PlType.scoreHero
            when {
                match.abandoned && home != null && away != null -> AnimatedScore(home, away, hero, Modifier.fitWidth(), color = colors.onInkVariant)
                match.state == MatchState.Postponed || phase == Phase.NotPlayed -> Text(
                    com.plbox.app.ui.components.BugText.time(match),
                    style = PlType.scoreL.copy(textDecoration = if (match.state == MatchState.Postponed) TextDecoration.LineThrough else null),
                    color = colors.onInkVariant,
                )
                match.tbc -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Provisionally", style = PlTheme.typography.labelMedium, color = colors.onInkVariant)
                    Text(Format.shortDate(match.kickoff), style = PlTheme.typography.titleLarge, color = colors.volt, textAlign = TextAlign.Center, maxLines = 2)
                }
                header?.dateLarge == true -> DateLarge(match)
                match.state == MatchState.Scheduled || home == null || away == null -> Text(
                    com.plbox.app.ui.components.BugText.time(match),
                    style = PlType.scoreXL,
                    color = colors.volt,
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(34.sp, 48.sp, 2.sp),
                )
                else -> AnimatedScore(home, away, hero, Modifier.fitWidth(), color = colors.onInk)
            }
        }
        val sub = when {
            match.abandoned -> match.stoppedAt?.let { "after $it" }
            match.state == MatchState.HalfTime -> header?.backAbout
            match.state == MatchState.Live && match.half == com.plbox.app.model.Half.Second -> Format.halfTime(match)
            match.state == MatchState.FullTime -> Format.halfTime(match)
            match.state == MatchState.Postponed -> Format.shortDate(match.kickoff)
            phase == Phase.NotPlayed -> "awaiting update"
            match.tbc -> "Time TBC"
            else -> header?.countdown
        }
        val fade = PlTheme.motion.fastEffectsSpec<Float>()
        AnimatedContent(sub, transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) }, label = "subline") { s ->
            if (s != null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(8.dp))
                    Text(s, style = PlTheme.typography.labelSmall, color = colors.onInkVariant, maxLines = 2, textAlign = TextAlign.Center)
                }
            }
        }
        // S3: "Line-ups out" / "Spurs XI out" under the countdown, in the block (not the info band).
        AnimatedVisibility(
            header?.chip != null,
            enter = fadeIn(PlTheme.motion.defaultEffectsSpec()) + expandVertically(PlTheme.motion.defaultSpatialSpec()),
            exit = fadeOut(PlTheme.motion.fastEffectsSpec()) + shrinkVertically(PlTheme.motion.defaultSpatialSpec()),
        ) {
            var last by remember { mutableStateOf(header?.chip) }
            header?.chip?.let { last = it }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(8.dp))
                last?.let { LineupsChip(it, Modifier.wrapContentWidth(unbounded = true)) }
            }
        }
        // The live wave keeps its 20 dp while the match is on (and goes with the live phase class).
        AnimatedVisibility(
            match.isLive,
            enter = fadeIn(PlTheme.motion.defaultEffectsSpec()) + expandVertically(PlTheme.motion.defaultSpatialSpec()),
            exit = fadeOut(PlTheme.motion.fastEffectsSpec()) + shrinkVertically(PlTheme.motion.defaultSpatialSpec()),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(10.dp))
                val wave = header?.wave ?: 1f
                val amp by animateFloatAsState(if (match.suspended || match.state == MatchState.HalfTime) 0f else wave, PlTheme.motion.slowEffectsSpec(), label = "wave")
                LiveProgress(match, Modifier.width(100.dp).height(10.dp), amplitude = { amp })
            }
        }
    }
}

/** S0/S1 more than 48 h out: the date is the big line ("Sun" over "6 Dec"). */
@Composable
private fun DateLarge(match: Match) {
    val colors = PlTheme.colors
    val d = Format.date(match.kickoff)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.UK), style = PlTheme.typography.titleMedium, color = colors.onInk)
        Text(
            "${d.dayOfMonth} ${d.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.UK)}",
            style = PlTheme.typography.headlineSmall,
            color = colors.volt,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(18.sp, 26.sp, 1.sp),
        )
    }
}

/** The fourth official's board: "+4" in an inkRaised pill with a volt figure. */
@Composable
private fun AddedBoard(minutes: Int) {
    val colors = PlTheme.colors
    Box(
        Modifier.height(24.dp).clip(RoundedCornerShape(50)).background(colors.inkRaised).padding(horizontal = 8.dp)
            .semantics { contentDescription = "$minutes minutes added" },
        contentAlignment = Alignment.Center,
    ) {
        Text("+$minutes", style = PlType.scoreXS, color = colors.volt)
    }
}

/** Scales content down to the column when it's wider (10–2 at scoreHero), keeping its height. */
private fun Modifier.fitWidth(): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
    val max = constraints.maxWidth
    if (p.width <= max) layout(p.width, p.height) { p.place(0, 0) }
    else {
        val scale = max.toFloat() / p.width
        layout(max, p.height) { p.placeWithLayer((max - p.width) / 2, 0) { scaleX = scale; scaleY = scale } }
    }
}

// ---- Line-ups chip and the match control ----------------------------------------------------------

/** "Line-ups out" / "Fulham XI out": a chip inside the info band (inkRaised, volt icon). */
@Composable
private fun LineupsChip(text: String, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Row(
        modifier.height(24.dp).clip(RoundedCornerShape(50)).background(colors.inkRaised).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PlIcon(R.drawable.ic_groups, null, size = 14.dp, tint = colors.volt)
        Text(text, style = PlTheme.typography.labelSmall, color = colors.onInk, maxLines = 1, softWrap = false)
    }
}

/**
 * "Mute this match" for a followed club's match (content.md 4.1): the match's alerts off, line-ups included;
 * "Muted · Undo" once set. Presses squash the pill (expressive feedback) with a toggle haptic.
 */
@Composable
private fun MutePill(match: Match, stroke: Boolean) {
    val colors = PlTheme.colors
    val settings = LocalSettings.current
    val actions = LocalAppActions.current
    val haptics = LocalHapticFeedback.current
    // The pill flips the moment it is tapped, then the setting is written; a change from elsewhere resets it.
    val saved = !settings.alertsOn(match)
    var muted by remember(saved) { mutableStateOf(saved) }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, PlTheme.motion.fastSpatialSpec(), label = "mutePress")
    InkPanel(
        Modifier
            .heightIn(min = 36.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(if (stroke) Modifier.border(1.dp, colors.onInk.copy(alpha = 0.14f), RoundedCornerShape(50)) else Modifier)
            .clip(RoundedCornerShape(50))
            .clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), role = Role.Button, onClickLabel = if (muted) "Undo mute" else "Mute this match") {
                val next = !muted
                haptics.performHapticFeedback(if (next) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                muted = next
                actions.setMatchAlerts(match, !next)
            }
            .semantics { contentDescription = if (muted) "Muted. Undo" else "Mute this match" }
            .testTag("bell"),
        shape = RoundedCornerShape(50),
        fill = if (muted) colors.inkRaised else colors.ink,
    ) {
        val enter = PlTheme.motion.defaultEffectsSpec<Float>()
        val exit = PlTheme.motion.fastEffectsSpec<Float>()
        Row(
            Modifier.height(36.dp).animateContentSize(PlTheme.motion.fastSpatialSpec()).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AnimatedContent(muted, transitionSpec = { fadeIn(enter) togetherWith fadeOut(exit) }, label = "mute-icon") { m ->
                PlIcon(if (m) PlIcons.notificationsOff else PlIcons.notifications, null, size = 18.dp, tint = if (m) colors.onInkVariant else colors.onInk)
            }
            AnimatedContent(
                muted,
                transitionSpec = { fadeIn(enter) togetherWith fadeOut(exit) using androidx.compose.animation.SizeTransform(clip = false) },
                label = "mute-label",
            ) { m ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (m) {
                        Text("Muted", style = PlTheme.typography.labelLarge, color = colors.onInkVariant)
                        Text("·", style = PlTheme.typography.labelLarge, color = colors.onInkVariant)
                        Text("Undo", style = PlTheme.typography.labelLarge, color = colors.volt)
                    } else {
                        Text("Mute this match", style = PlTheme.typography.labelLarge, color = colors.onInk)
                    }
                }
            }
        }
    }
}

// ---- Info band ------------------------------------------------------------------------------------

/**
 * The "Line-ups out" chip (S3), then ground · attendance (FT only) · referee, centred, wrapping to a second line
 * rather than clipping. A 1 dp onInk 14% top stroke when a panel above barely differs from ink.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InfoBand(header: HeaderModel?, stroke: Boolean, tv: com.plbox.app.data.ext.TvListing? = null) {
    val colors = PlTheme.colors
    val parts = header?.info.orEmpty()
    InkPanel(
        Modifier
            .fillMaxWidth()
            .then(
                if (stroke) Modifier.drawWithContent {
                    drawContent()
                    drawRect(colors.onInk.copy(alpha = 0.14f), size = Size(size.width, 1.dp.toPx()))
                } else Modifier,
            ),
    ) {
        Column(Modifier.fillMaxWidth().animateContentSize(PlTheme.motion.defaultSpatialSpec()), horizontalAlignment = Alignment.CenterHorizontally) {
            // One 40 dp line: the ground (ellipsized first) · attendance at FT · the referee. Each part leads with its
            // own icon. The "Line-ups out" chip lives in the score block, under the countdown.
            Row(
                Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
            ) {
                parts.forEach { p ->
                    Row(
                        if (p.kind == InfoKind.Ground) Modifier.weight(1f, fill = false) else Modifier,
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val icon = when (p.kind) {
                            InfoKind.Ground -> PlIcons.stadium
                            InfoKind.Attendance -> R.drawable.ic_groups
                            InfoKind.Referee -> PlIcons.referee
                        }
                        PlIcon(icon, null, size = 16.dp, tint = colors.onInkVariant)
                        Text(p.text, style = PlTheme.typography.labelMedium, color = colors.onInkVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                }
            }
            // E2: the UK channel, S1–S6 (content.md "Fourth update"), on its own second line.
            if (tv != null) Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) { TvInfoPart(tv) }
        }
    }
}

// ---- Other followed match strip (4.1) --------------------------------------------------------------

/** "Coventry 1–0 Hull City · 67'" for another followed club's live match; tap → that match. */
@Composable
private fun OtherMatchStrip(others: List<Match>) {
    // Every row in place: the followed clubs' other live matches, plus any that just left (their last copy), kept
    // until their exit has finished. Rows grow in (defaultSpatial + defaultEffects) and shrink out (fast).
    val rows = remember { androidx.compose.runtime.mutableStateListOf<Match>().apply { addAll(others) } }
    LaunchedEffect(others) { others.filter { o -> rows.none { it.id == o.id } }.forEach { rows += it } }
    val current = others.associateBy { it.id }
    Column(Modifier.animateContentSize(PlTheme.motion.defaultSpatialSpec())) {
        rows.forEach { kept ->
            androidx.compose.runtime.key(kept.id) {
                val shown = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
                val here = kept.id in current
                androidx.compose.runtime.SideEffect { shown.targetState = here }
                LaunchedEffect(shown.isIdle, shown.currentState, here) {
                    if (!here && shown.isIdle && !shown.currentState) rows.removeAll { it.id == kept.id }
                }
                androidx.compose.animation.AnimatedVisibility(
                    shown,
                    enter = expandVertically(PlTheme.motion.defaultSpatialSpec()) + fadeIn(PlTheme.motion.defaultEffectsSpec()),
                    exit = shrinkVertically(PlTheme.motion.fastSpatialSpec()) + fadeOut(PlTheme.motion.fastEffectsSpec()),
                ) { StripRow(current[kept.id] ?: kept) }
            }
        }
    }
}

@Composable
private fun StripRow(o: Match) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    run {
        Row(
            Modifier
                .padding(start = 16.dp, end = 16.dp, top = 8.dp)
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(50))
                .background(colors.card)
                .clickable(onClickLabel = "Open match") { nav.openMatch(o.id, from = STRIP_ORIGIN) }
                .testTag("match-row")
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LiveDot(size = 8.dp)
            ClubCrest(o.home.club, 20.dp, clickable = false, contentDescription = null, sharedKey = SharedKeys.matchCrest(o.id, true, STRIP_ORIGIN))
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(o.home.club.shortName, style = PlTheme.typography.labelLarge, color = colors.onSurface, maxLines = 1)
                AnimatedScore(o.home.score ?: 0, o.away.score ?: 0, PlTheme.typography.labelLarge, Modifier.sharedScoreBug(SharedKeys.scoreBug(o.id, STRIP_ORIGIN)), color = colors.onSurface)
                Text(o.away.club.shortName, style = PlTheme.typography.labelLarge, color = colors.onSurface, maxLines = 1)
            }
            ClubCrest(o.away.club, 20.dp, clickable = false, contentDescription = null, sharedKey = SharedKeys.matchCrest(o.id, false, STRIP_ORIGIN))
            Text(if (o.state == MatchState.HalfTime) "HT" else o.clockLabel.orEmpty(), style = PlType.scoreXS, color = colors.live)
        }
    }
}

/** The other-match strip's origin: its crests and score fly into that match's header. */
private const val STRIP_ORIGIN = "match-strip"
