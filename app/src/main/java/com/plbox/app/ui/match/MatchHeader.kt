package com.plbox.app.ui.match

import androidx.compose.animation.AnimatedContent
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
 * The immersive match header (design.md 3.8, content.md 4.1): split club panels, three fixed columns (128 | 124 |
 * 128 inside 16 dp margins, so the score never touches a name), the chips row (line-ups chip, Mute this match) and
 * the info band. [model] is null until the centre's model is built; the header then draws from [match] alone.
 */
@Composable
internal fun MatchHeader(
    match: Match,
    model: CentreModel?,
    homeFill: Color,
    awayFill: Color,
    from: String?,
    otherLive: List<Match>,
) {
    val header = model?.header
    val phase = model?.situation?.phase
    val moment = rememberGoalMoment(match, armed = match.isLive)
    val flash = rememberGoalFlash(moment)
    // Scroll-linked collapse: the header's own position drives a gentle fade and parallax of its content.
    val collapse = remember { mutableFloatStateOf(0f) }
    Column(
        Modifier.fillMaxWidth().onGloballyPositioned { c ->
            val h = c.size.height.toFloat().takeIf { it > 0f } ?: return@onGloballyPositioned
            collapse.floatValue = (-c.positionInRoot().y / (h * 0.6f)).coerceIn(0f, 1f)
        },
    ) {
        ImmersiveHeader(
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
                Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) {
                    InkPanel(Modifier.height(28.dp), shape = RoundedCornerShape(50)) {
                        Text(
                            "${Format.matchweek(match.matchweek)} · ${Format.shortDate(match.kickoff)}",
                            style = PlTheme.typography.labelMedium,
                            color = PlTheme.colors.onInk,
                            modifier = Modifier.align(Alignment.Center).padding(horizontal = 12.dp),
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.Top) {
                    SideColumn(match, match.home, home = true, header, homeFill, moment.homeGoals, from)
                    CentreScoreBlock(match, header, phase, moment, from)
                    SideColumn(match, match.away, home = false, header, awayFill, moment.awayGoals, from)
                }
                ChipsRow(match, header)
                Spacer(Modifier.height(12.dp))
            }
            InfoBand(header)
        }
        OtherMatchStrip(otherLive)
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

@Composable
private fun SideColumn(
    match: Match,
    side: Side,
    home: Boolean,
    header: HeaderModel?,
    fill: Color,
    celebrate: Int,
    from: String?,
) {
    val on = ClubColors.onPanel(side.club.palette, fill)
    val position = header?.positions?.let { if (home) it.first else it.second }
    val formation = header?.formations?.let { if (home) it.first else it.second }
    val lines = header?.scorers?.let { if (home) it.first else it.second }.orEmpty()
    Column(Modifier.width(128.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        ClubCrest(
            side.club, 56.dp, plate = CrestPlate.Club, reservePlate = true,
            sharedKey = SharedKeys.matchCrest(match.id, home, from), celebrate = celebrate,
            sharedFrom = "match-header",
        )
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
        if (lines.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            EventLines(lines, on)
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** Scorers then reds, one line per player, up to 4 then "+2 more". New lines grow in. */
@Composable
private fun EventLines(lines: List<ScorerLine>, on: Color) {
    val shown = lines.take(4)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        shown.forEach { l ->
            androidx.compose.runtime.key(l.text) {
                val visible = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
                AnimatedVisibility(visibleState = visible, enter = fadeIn(PlTheme.motion.defaultEffectsSpec()) + expandVertically(PlTheme.motion.defaultSpatialSpec())) {
                    Row(
                        Modifier.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (l.red) CardGlyph(CardColour.Red, height = 11.dp) else BallGlyph(size = 12.dp, tint = on, contentDescription = null)
                        Text(
                            l.text,
                            style = PlTheme.typography.bodySmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
                            color = on,
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
        if (lines.size > 4) Text("+${lines.size - 4} more", style = PlTheme.typography.bodySmall, color = on.copy(alpha = 0.8f))
    }
}

// ---- Score block --------------------------------------------------------------------------------

/**
 * The centre column (124 dp ink, radius 28): state chip, then the score, kick-off time or date, then the line under
 * it ("HT 0–1", "in 1 h 5 min", "Back about 21:02") and the live wave.
 */
@Composable
private fun CentreScoreBlock(match: Match, header: HeaderModel?, phase: Phase?, moment: GoalMoment, from: String?) {
    val colors = PlTheme.colors
    val z = Format.zone()
    InkPanel(
        Modifier
            .width(124.dp)
            .sharedScoreBug(SharedKeys.scoreBug(match.id, from))
            .clearAndSetSemantics { contentDescription = com.plbox.app.ui.components.BugText.spoken(match) },
        shape = RoundedCornerShape(28.dp),
    ) {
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
                    match.tbc || header?.countdown == null && phase == null -> StatusChip(Format.relativeDay(Format.date(match.kickoff, z)))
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
            if (match.isLive) {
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

// ---- Chips row: line-ups chip and the match control ---------------------------------------------

@Composable
private fun ChipsRow(match: Match, header: HeaderModel?) {
    val chip = header?.chip
    val mute = header?.control == MatchControl.Mute
    AnimatedVisibility(
        visible = chip != null || mute,
        enter = fadeIn(PlTheme.motion.defaultEffectsSpec()) + expandVertically(PlTheme.motion.defaultSpatialSpec()),
        exit = fadeOut(PlTheme.motion.defaultEffectsSpec()) + shrinkVertically(PlTheme.motion.defaultSpatialSpec()),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp, start = 16.dp, end = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (chip != null) LineupsChip(chip)
            if (mute) MutePill(match)
        }
    }
}

@Composable
private fun LineupsChip(text: String) {
    val colors = PlTheme.colors
    InkPanel(Modifier.height(36.dp), shape = RoundedCornerShape(50)) {
        Row(Modifier.align(Alignment.Center).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PlIcon(R.drawable.ic_groups, null, size = 18.dp, tint = colors.volt)
            Text(text, style = PlTheme.typography.labelLarge, color = colors.onInk, maxLines = 1)
        }
    }
}

/**
 * "Mute this match" for a followed club's match (content.md 4.1): the match's alerts off, line-ups included;
 * "Muted · Undo" once set. Presses squash the pill (expressive feedback) with a toggle haptic.
 */
@Composable
private fun MutePill(match: Match) {
    val colors = PlTheme.colors
    val settings = LocalSettings.current
    val actions = LocalAppActions.current
    val haptics = LocalHapticFeedback.current
    val muted = !settings.alertsOn(match)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, PlTheme.motion.fastSpatialSpec(), label = "mutePress")
    InkPanel(
        Modifier
            .heightIn(min = 36.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(50))
            .clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), role = Role.Button, onClickLabel = if (muted) "Undo mute" else "Mute this match") {
                haptics.performHapticFeedback(if (muted) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                actions.setMatchAlerts(match, muted)
            }
            .semantics { contentDescription = if (muted) "Muted. Undo" else "Mute this match" },
        shape = RoundedCornerShape(50),
        fill = if (muted) colors.inkRaised else colors.ink,
    ) {
        val fade = PlTheme.motion.fastEffectsSpec<Float>()
        AnimatedContent(muted, transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) }, label = "mute") { m ->
            Row(Modifier.height(36.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PlIcon(if (m) PlIcons.notificationsOff else PlIcons.notifications, null, size = 18.dp, tint = if (m) colors.onInkVariant else colors.onInk)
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

// ---- Info band ------------------------------------------------------------------------------------

/** Ground · attendance (FT only) · referee, centred, wrapping to a second line rather than clipping. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InfoBand(header: HeaderModel?) {
    val colors = PlTheme.colors
    val parts = header?.info.orEmpty()
    InkPanel(Modifier.fillMaxWidth().heightIn(min = 44.dp)) {
        FlowRow(
            Modifier.align(Alignment.Center).padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            parts.forEachIndexed { i, p ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (i > 0) Text("·", style = PlTheme.typography.labelMedium, color = colors.onInkVariant)
                    val icon = when (p.kind) {
                        InfoKind.Ground -> PlIcons.stadium
                        InfoKind.Attendance -> R.drawable.ic_groups
                        InfoKind.Referee -> PlIcons.referee
                    }
                    PlIcon(icon, null, size = 16.dp, tint = colors.onInkVariant)
                    Text(p.text, style = PlTheme.typography.labelMedium, color = colors.onInkVariant, maxLines = 1)
                }
            }
        }
    }
}

// ---- Other followed match strip (4.1) --------------------------------------------------------------

/** "Coventry 1–0 Hull City · 67'" for another followed club's live match; tap → that match. */
@Composable
private fun OtherMatchStrip(others: List<Match>) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    others.forEach { o ->
        Row(
            Modifier
                .padding(start = 16.dp, end = 16.dp, top = 8.dp)
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(50))
                .background(colors.card)
                .clickable(onClickLabel = "Open match") { nav.openMatch(o.id, from = "strip") }
                .testTag("match-row")
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LiveDot(size = 8.dp)
            ClubCrest(o.home.club, 20.dp, clickable = false, contentDescription = null)
            Text(
                "${o.home.club.shortName} ${Format.score(o) ?: ""} ${o.away.club.shortName}",
                style = PlTheme.typography.labelLarge,
                color = colors.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            ClubCrest(o.away.club, 20.dp, clickable = false, contentDescription = null)
            Text(if (o.state == MatchState.HalfTime) "HT" else o.clockLabel.orEmpty(), style = PlType.scoreXS, color = colors.live)
        }
    }
}
