package com.plbox.app.ui.match

import androidx.compose.runtime.mutableIntStateOf
import com.plbox.app.ui.components.CrestPlate
import com.plbox.app.ui.components.CutoutSize
import com.plbox.app.ui.components.PlayerCutout
import com.plbox.app.ui.components.ClubPanel
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import com.plbox.app.ui.components.AnimatedScore
import com.plbox.app.data.matchcentre.NowGoal
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.runtime.SideEffect
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.plbox.app.model.NewsItem
import com.plbox.app.model.NewsKind
import com.plbox.app.ui.news.rememberNewsOpener
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plbox.app.R
import com.plbox.app.data.matchcentre.AsItStandsBlock
import com.plbox.app.data.matchcentre.CentreTables
import com.plbox.app.data.matchcentre.ContentClass
import com.plbox.app.data.matchcentre.ContentItem
import com.plbox.app.data.matchcentre.HtCard
import com.plbox.app.data.matchcentre.KeyStat
import com.plbox.app.data.matchcentre.MatchInfo
import com.plbox.app.data.matchcentre.MatchNames
import com.plbox.app.data.matchcentre.NowKind
import com.plbox.app.data.matchcentre.NowLine
import com.plbox.app.data.matchcentre.TableRowView
import com.plbox.app.data.matchcentre.TopPerformers
import com.plbox.app.data.matchcentre.WhatItMeans
import com.plbox.app.data.matchcentre.XiText
import com.plbox.app.model.Club
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.model.StatFormat
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.AvatarSize
import com.plbox.app.ui.components.BallGlyph
import com.plbox.app.ui.components.PlayerAvatar
import com.plbox.app.ui.components.CardColour
import com.plbox.app.ui.components.CardGlyph
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.CountUpNumber
import com.plbox.app.ui.components.LiveDot
import com.plbox.app.ui.components.NewsImage
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.SubGlyph
import com.plbox.app.ui.components.rememberReveal
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlMotion
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape
import kotlin.math.max

/** A Match centre page's list: [contentPadding] from the DetailScaffold plus 8 dp on top, with its own [state]. */
@Composable
internal fun CentreList(contentPadding: PaddingValues, state: LazyListState, content: LazyListScope.() -> Unit) {
    // Until the reader scrolls, the list holds its top: blocks that load above the first one (What it means, the
    // highlights) would otherwise keep the first block in place by its key and open the page mid-list.
    var touched by rememberSaveable(state) { mutableStateOf(false) }
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }.first { it }
        touched = true
    }
    if (!touched && (state.firstVisibleItemIndex != 0 || state.firstVisibleItemScrollOffset != 0)) state.requestScrollToItem(0)
    LazyColumn(
        Modifier.fillMaxSize(),
        state = state,
        // Every section page starts 24 dp under the header (SECTION_TOP), as the Stats and Line-ups pages do.
        contentPadding = PaddingValues(top = SECTION_TOP, bottom = contentPadding.calculateBottomPadding() + Space.l),
        content = content,
    )
}

/** A section card: card fill, radius 28, 16 dp padding, inside the 16 dp screen margins. */
@Composable
internal fun CentreCard(modifier: Modifier = Modifier, padding: Dp = 16.dp, margin: Boolean = true, content: @Composable () -> Unit) {
    val colors = PlTheme.colors
    Column(
        modifier
            .padding(horizontal = if (margin) Space.screen else 0.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.card))
            .background(colors.card)
            .animateContentSize(PlTheme.motion.defaultSpatialSpec())
            .padding(padding),
    ) { content() }
}

// ---- Now (4.5 block 1) ------------------------------------------------------------------------------

/**
 * The Now block: the newest meaningful commentary lines, short, with the minute. A fresh goal is the in-app goal
 * banner ("GOAL · Spurs 1–1" with a digit roll, "Spurs equalise · Bergvall 60'", a Confirm haptic); a fresh red
 * carries the live container. Lines there at first composition simply show; new lines grow in at the top; lines
 * that drop off shrink away.
 */
@Composable
internal fun NowBlock(lines: List<NowLine>, match: Match) {
    val seen = rememberSaveable { java.util.HashSet(lines.map { it.key }) }
    var held by remember { mutableStateOf(lines) }
    val keys = remember(lines) { lines.mapTo(HashSet()) { it.key } }
    // The lines shown: the current ones, plus those leaving, kept in their place until their exit has run.
    val rows = remember(lines, held) {
        val out = lines.toMutableList()
        held.forEachIndexed { i, h -> if (h.key !in keys) out.add(i.coerceAtMost(out.size), h) }
        out.toList()
    }
    LaunchedEffect(rows) { held = rows }
    val enter = fadeIn(PlTheme.motion.defaultEffectsSpec()) + expandVertically(PlTheme.motion.defaultSpatialSpec())
    val exit = shrinkVertically(PlTheme.motion.defaultSpatialSpec()) + fadeOut(PlTheme.motion.defaultEffectsSpec())
    CentreCard(padding = 8.dp) {
        rows.forEachIndexed { i, l ->
            key(l.key) {
                val wasSeen = remember { l.key in seen }
                val state = remember { MutableTransitionState(wasSeen) }
                state.targetState = l.key in keys
                SideEffect { seen.add(l.key) }
                if (!state.targetState && state.isIdle && !state.currentState) {
                    LaunchedEffect(Unit) { held = held.filterNot { it.key == l.key } }
                }
                AnimatedVisibility(visibleState = state, enter = enter, exit = exit) {
                    Column(Modifier.padding(top = if (i > 0) 2.dp else 0.dp)) {
                        val goal = l.goal
                        if (l.pinned && goal != null) GoalNowRow(l, goal, match, fresh = !wasSeen) else NowRow(l, match)
                    }
                }
            }
        }
    }
}

@Composable
private fun NowRow(l: NowLine, match: Match) {
    val colors = PlTheme.colors
    val strong = l.kind == NowKind.Goal || l.kind == NowKind.Red
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (l.pinned) colors.liveContainer else Color.Transparent)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            l.minute ?: "",
            style = PlType.scoreXS,
            color = if (l.pinned) colors.onLiveContainer else colors.caption,
            modifier = Modifier.width(44.dp),
            textAlign = TextAlign.End,
        )
        NowGlyph(l.kind)
        Text(
            l.text,
            style = if (strong) PlTheme.typography.titleSmall else PlTheme.typography.bodyMedium,
            color = if (l.pinned) colors.onLiveContainer else colors.onSurface,
            modifier = Modifier.weight(1f),
        )
        val club = when (l.clubId) {
            match.home.club.id -> match.home.club
            match.away.club.id -> match.away.club
            else -> null
        }
        if (club != null && l.kind != NowKind.Other) ClubCrest(club, 20.dp, clickable = false, contentDescription = null)
    }
}

/**
 * The in-app goal banner (the match is on screen, so its notification lands silently): "GOAL · Spurs 1–1" with the
 * score rolling from the one before, then the line the notification would say. A Confirm haptic when it arrives.
 */
@Composable
private fun GoalNowRow(l: NowLine, goal: NowGoal, match: Match, fresh: Boolean) {
    val colors = PlTheme.colors
    val haptics = LocalHapticFeedback.current
    // The score rolls from the one before the goal (digit roll) and the crest plays its goal morph, with one
    // Confirm haptic, when the banner arrives on screen; a banner already there at first composition just shows.
    var score by remember { mutableStateOf(if (fresh) goal.before else goal.after) }
    var celebrate by remember { mutableIntStateOf(0) }
    LaunchedEffect(goal.after) {
        if (score != goal.after) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            score = goal.after
            celebrate++
        }
    }
    val club = if (goal.clubId == match.home.club.id) match.home.club else match.away.club
    val (homeFill, awayFill) = ClubColors.panels(match.home.club, match.away.club)
    val fill = if (club.id == match.home.club.id) homeFill else awayFill
    val on = ClubColors.onPanel(club.palette, fill)
    ClubPanel(
        club.palette,
        Modifier
            .fillMaxWidth()
            .heightIn(min = 96.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(20.dp),
        fill = fill,
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 96.dp), verticalAlignment = Alignment.CenterVertically) {
            // The scorer's cut-out bottom-flush on the club field; the ball while he isn't named (or an own goal).
            // E4: the goal's photo instead, once the PL has published one.
            val photo = com.plbox.app.ui.media.LocalMatchMedia.current?.nowGoalPhoto(goal.scorerId)
            if (photo != null) {
                com.plbox.app.ui.media.GoalPhotoThumb(photo, MediaFrom.NOW, Modifier.padding(end = 12.dp).width(96.dp).height(96.dp))
            } else Box(Modifier.width(76.dp).height(96.dp), contentAlignment = Alignment.BottomCenter) {
                if (goal.scorerId != null) {
                    PlayerCutout(goal.scorerId, CutoutSize.M, clubId = club.id, clickable = false, contentDescription = null, sharedFrom = "now-goal")
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { BallGlyph(size = 28.dp, tint = on, contentDescription = null) }
                }
            }
            Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("GOAL · ${goal.club} ", style = PlTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = on, maxLines = 1)
                    AnimatedScore(score.first, score.second, PlType.scoreL, color = on)
                }
                Text(goal.line, style = PlTheme.typography.bodyMedium, color = on.copy(alpha = 0.9f), maxLines = 2)
            }
            ClubCrest(club, 32.dp, plate = CrestPlate.Club, clickable = false, celebrate = celebrate, contentDescription = null, modifier = Modifier.padding(end = 12.dp))
        }
    }
}

@Composable
private fun NowGlyph(kind: NowKind) {
    val colors = PlTheme.colors
    Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
        when (kind) {
            NowKind.Goal -> BallGlyph(size = 18.dp, tint = colors.onSurface, contentDescription = null)
            NowKind.Red -> CardGlyph(CardColour.Red, height = 14.dp)
            NowKind.Yellow -> CardGlyph(CardColour.Yellow, height = 14.dp)
            NowKind.Sub -> SubGlyph(on = true, size = 18.dp)
            NowKind.Added -> PlIcon(PlIcons.schedule, null, size = 18.dp, tint = colors.onSurfaceVariant)
            NowKind.Corner -> Canvas(Modifier.size(14.dp)) {
                // A corner flag: pole and pennant.
                drawRect(colors.onSurfaceVariant, Offset(size.width * 0.2f, 0f), Size(2.dp.toPx(), size.height))
                drawRect(colors.onSurfaceVariant, Offset(size.width * 0.2f, 0f), Size(size.width * 0.6f, size.height * 0.4f))
            }
            NowKind.Var -> Text("VAR", style = PlType.score2XS, color = colors.onSurfaceVariant)
            NowKind.Chance, NowKind.Penalty -> BallGlyph(size = 14.dp, tint = colors.onSurfaceVariant, contentDescription = null)
            NowKind.Period -> PlIcon(PlIcons.schedule, null, size = 18.dp, tint = colors.onSurfaceVariant)
            NowKind.Other -> LiveDot(size = 6.dp, color = colors.outlineVariant, pulse = false)
        }
    }
}

// ---- Starting XIs as text (4.5 block 2) ----------------------------------------------------------------

/** One line per side: crest, formation and change count, then surnames by line, new starters marked. */
@Composable
internal fun XiBlock(xi: List<XiText>, match: Match, onOpen: () -> Unit) {
    val colors = PlTheme.colors
    CentreCard(Modifier.clickable(role = Role.Button, onClickLabel = "Open line-ups", onClick = onOpen), padding = 16.dp) {
        xi.forEachIndexed { i, x ->
            val club = if (x.clubId == match.home.club.id) match.home.club else match.away.club
            if (i > 0) Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ClubCrest(club, 20.dp, clickable = false, contentDescription = null)
                Text(
                    listOfNotNull(
                        "${club.shortName} XI",
                        x.formation?.let { com.plbox.app.data.matchcentre.CentreBuilder.dashed(it) },
                        x.changes?.let { if (it == 0) "Unchanged" else if (it == 1) "1 change" else "$it changes" },
                    ).joinToString(" · "),
                    style = PlTheme.typography.titleSmall,
                    color = colors.onSurface,
                )
            }
            Spacer(Modifier.height(4.dp))
            val text = buildAnnotatedString {
                x.lines.forEachIndexed { li, line ->
                    if (li > 0) withStyle(SpanStyle(color = colors.caption)) { append("  ·  ") }
                    line.forEachIndexed { ni, n ->
                        if (ni > 0) append(", ")
                        if (n.new) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = colors.primary)) { append(n.surname) }
                        else append(n.surname)
                    }
                }
            }
            Text(text, style = PlTheme.typography.bodyMedium, color = colors.onSurface)
        }
        if (xi.any { it.lines.flatten().any { n -> n.new } }) {
            Spacer(Modifier.height(8.dp))
            Text("New in the XI in colour", style = PlTheme.typography.bodySmall, color = colors.caption)
        }
    }
}

// ---- Tables: As it stands, What it means, the Table tab ------------------------------------------------

/** "▲3" / "▼1" in win/loss colours, "•" in the draw colour when unmoved; nothing without a baseline. */
@Composable
internal fun MoveText(move: Int?, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val (text, color) = when {
        move == null -> "" to colors.draw
        move > 0 -> "▲$move" to colors.win
        move < 0 -> "▼${-move}" to colors.loss
        else -> "•" to colors.draw
    }
    Text(text, style = PlType.score2XS, color = color, modifier = modifier, maxLines = 1)
}

/**
 * A compact table row: position (with "="), arrow, crest, name, the live score, P, GD, Pts. Tap opens the club, or
 * with [onToggle] expands the row to its record and a "View club" action.
 */
@Composable
internal fun TableLineRow(
    row: TableRowView,
    highlight: Boolean,
    index: Int,
    count: Int,
    expanded: Boolean = false,
    onToggle: (() -> Unit)? = null,
) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val l = row.line
    val shape = groupShape(index, count)
    // The shared row style (design.md 3.5): the followed row's 3 dp edge in the club's data colour on the follow tint.
    val edge = if (highlight) ClubColors.dataColor(l.club.palette, colors.followTint, colors.isDark) else null
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (highlight) colors.followTint else colors.card)
            .drawBehind {
                edge?.let { drawRect(it, Offset.Zero, Size(3.dp.toPx(), size.height)) }
            }
            .animateContentSize(PlTheme.motion.defaultSpatialSpec())
            .clickable(onClickLabel = if (onToggle != null) (if (expanded) "Collapse" else "Expand") else "Open ${l.club.shortName}") {
                if (onToggle != null) onToggle() else nav.openClub(l.club.id)
            }
            .then(if (onToggle == null) Modifier.testTag("club-row") else Modifier),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 12.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text((if (l.tied) "=" else "") + l.position, style = PlType.scoreXS, color = colors.onSurface, modifier = Modifier.width(28.dp), textAlign = TextAlign.End)
            MoveText(row.movement, Modifier.width(28.dp))
            ClubCrest(l.club, 20.dp, clickable = false, contentDescription = null)
            Text(l.club.shortName, style = if (highlight) PlTheme.typography.titleSmall else PlTheme.typography.bodyMedium, color = colors.onSurface, modifier = Modifier.weight(1f), maxLines = 1)
            val live = row.live
            if (live != null && live.isLive) {
                Row(
                    Modifier.height(22.dp).clip(RoundedCornerShape(50)).background(colors.liveContainer).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    LiveDot(size = 6.dp, color = colors.live)
                    Text(
                        "${Format.score(live) ?: ""} ${if (live.state == MatchState.HalfTime) "HT" else live.clockLabel.orEmpty()}".trim(),
                        style = PlType.score2XS,
                        color = colors.onLiveContainer,
                    )
                }
            }
            // P and GD as captions (never caption grey on the follow tint), Pts in scoreM.
            val cap = if (highlight) colors.onSurfaceVariant else colors.caption
            Text("${l.played}", style = PlTheme.typography.labelMedium, color = cap, modifier = Modifier.width(24.dp), textAlign = TextAlign.End)
            Text(Format.signed(l.goalDifference), style = PlTheme.typography.labelMedium, color = cap, modifier = Modifier.width(32.dp), textAlign = TextAlign.End)
            Text("${l.points}", style = PlType.scoreM, color = colors.onSurface, modifier = Modifier.width(36.dp), textAlign = TextAlign.End)
        }
        if (expanded) {
            Row(
                Modifier.fillMaxWidth().padding(start = 72.dp, end = 4.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Won ${l.won} · Drawn ${l.drawn} · Lost ${l.lost} · Goals ${l.goalsFor}–${l.goalsAgainst}",
                    style = PlTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClickLabel = "Open ${l.club.shortName}") { nav.openClub(l.club.id) }.testTag("club-row").padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("View club", style = PlTheme.typography.labelLarge, color = colors.primary) }
            }
        }
    }
}

/** The column heads over a compact table: P · GD · Pts, right-aligned with the rows. */
@Composable
internal fun TableHeadRow() {
    val colors = PlTheme.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Spacer(Modifier.weight(1f))
        Text("P", style = PlTheme.typography.labelSmall, color = colors.caption, modifier = Modifier.width(24.dp), textAlign = TextAlign.End)
        Text("GD", style = PlTheme.typography.labelSmall, color = colors.caption, modifier = Modifier.width(32.dp), textAlign = TextAlign.End)
        Text("Pts", style = PlTheme.typography.labelSmall, color = colors.caption, modifier = Modifier.width(36.dp), textAlign = TextAlign.End)
    }
}

@Composable
internal fun AsItStandsCard(block: AsItStandsBlock) {
    val colors = PlTheme.colors
    Column(Modifier.padding(horizontal = Space.screen)) {
        Text(
            arrowed(block.line),
            style = PlTheme.typography.titleLarge,
            color = colors.onSurface,
            modifier = Modifier.padding(top = Space.sectionAbove, bottom = Space.s).semantics { heading() },
        )
        if (block.rows.isNotEmpty()) {
            TableHeadRow()
            Column(verticalArrangement = Arrangement.spacedBy(Space.groupGap)) {
                block.rows.forEachIndexed { i, r ->
                    key(r.line.club.id) { TableLineRow(r, r.line.club.id in block.highlight, i, block.rows.size) }
                }
            }
        }
    }
}

/** Colours the ▲/▼ figures in a line (win / loss colours, never live red). */
@Composable
internal fun arrowed(text: String) = buildAnnotatedString {
    val colors = PlTheme.colors
    val re = Regex("[▲▼]\\d+")
    var last = 0
    re.findAll(text).forEach { m ->
        append(text.substring(last, m.range.first))
        withStyle(SpanStyle(color = if (m.value.startsWith("▲")) colors.win else colors.loss)) { append(m.value) }
        last = m.range.last + 1
    }
    append(text.substring(last))
}

@Composable
internal fun WhatItMeansCard(w: WhatItMeans, match: Match) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    Column(Modifier.padding(horizontal = Space.screen)) {
        CentreCard(margin = false) {
            w.lines.forEachIndexed { i, l ->
                val club = if (l.clubId == match.home.club.id) match.home.club else match.away.club
                if (i > 0) Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ClubCrest(club, 32.dp, contentDescription = club.shortName)
                    Column(Modifier.weight(1f)) {
                        l.headline?.let { Text(it, style = PlTheme.typography.titleMedium, color = colors.onSurface) }
                        Text(arrowed(l.impact), style = if (l.headline == null) PlTheme.typography.titleSmall else PlTheme.typography.bodyLarge, color = colors.onSurface)
                    }
                }
            }
            w.next?.let { next ->
                Spacer(Modifier.height(12.dp))
                Text(next, style = PlTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        if (w.rows.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(w.title, style = PlTheme.typography.labelLarge, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
            }
            TableHeadRow()
            Column(verticalArrangement = Arrangement.spacedBy(Space.groupGap)) {
                w.rows.forEachIndexed { i, r -> key(r.line.club.id) { TableLineRow(r, r.line.club.id in w.highlight, i, w.rows.size) } }
            }
            Box(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Open the table") { nav.openTable() },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Full table", style = PlTheme.typography.labelLarge, color = colors.primary)
                    PlIcon(PlIcons.chevronRight, null, size = 20.dp, tint = colors.primary)
                }
            }
        }
    }
}

// ---- Key stats and the HT card -----------------------------------------------------------------------

/** A key stat: values at both ends (counting to new values), label centred, twin bars from the centre. */
@Composable
internal fun KeyStatRow(s: KeyStat, homeColor: Color, awayColor: Color, index: Int) {
    val colors = PlTheme.colors
    val reveal = rememberReveal(index * PlMotion.STAT_BAR_STAGGER_MS, key = s.key)
    val top = max(s.home, s.away)
    val homeLeads = s.home > s.away
    val awayLeads = s.away > s.home
    fun fmt(v: Double) = when (s.format) {
        StatFormat.Percent -> "${kotlin.math.round(v).toInt()}%"
        StatFormat.Decimal -> String.format(java.util.Locale.UK, "%.2f", v)
        StatFormat.Int -> v.toInt().toString()
    }
    val homeExtra = s.homeText.removePrefix(fmt(s.home))
    val awayExtra = s.awayText.removePrefix(fmt(s.away))
    Column(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clearAndSetSemantics { contentDescription = "${s.label}: ${s.homeText} to ${s.awayText}" },
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.width(80.dp), verticalAlignment = Alignment.Bottom) {
                CountUpNumber(s.home, PlType.scoreS, color = if (homeLeads) colors.onSurface else colors.onSurfaceVariant, format = ::fmt)
                if (homeExtra.isNotEmpty()) Text(homeExtra, style = PlType.scoreXS, color = colors.onSurfaceVariant)
            }
            Text(s.label, style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Row(Modifier.width(80.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.Bottom) {
                CountUpNumber(s.away, PlType.scoreS, color = if (awayLeads) colors.onSurface else colors.onSurfaceVariant, format = ::fmt, textAlign = TextAlign.End)
                if (awayExtra.isNotEmpty()) Text(awayExtra, style = PlType.scoreXS, color = colors.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(6.dp))
        Canvas(Modifier.fillMaxWidth().height(6.dp)) {
            val gap = 4.dp.toPx()
            val half = (size.width - gap) / 2f
            val r = CornerRadius(size.height / 2)
            drawRoundRect(colors.well, Offset.Zero, Size(half, size.height), r)
            drawRoundRect(colors.well, Offset(half + gap, 0f), Size(half, size.height), r)
            if (top <= 0.0) return@Canvas
            val hw = (half * (s.home / top).toFloat() * reveal.value).coerceAtLeast(0f)
            val aw = (half * (s.away / top).toFloat() * reveal.value).coerceAtLeast(0f)
            if (hw > 0f) drawRoundRect(if (homeLeads || s.home == s.away) homeColor else homeColor.copy(alpha = 0.45f), Offset(half - hw, 0f), Size(hw, size.height), r)
            if (aw > 0f) drawRoundRect(if (awayLeads || s.home == s.away) awayColor else awayColor.copy(alpha = 0.45f), Offset(half + gap, 0f), Size(aw, size.height), r)
        }
    }
}

@Composable
internal fun KeyStatsCard(stats: List<KeyStat>, match: Match, caption: String? = null) {
    val colors = PlTheme.colors
    val (h, a) = rememberMatchColors(match)
    CentreCard(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ClubCrest(match.home.club, 20.dp, clickable = false, contentDescription = match.home.club.shortName)
            Text(caption ?: "", style = PlTheme.typography.labelMedium, color = colors.caption, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            ClubCrest(match.away.club, 20.dp, clickable = false, contentDescription = match.away.club.shortName)
        }
        stats.forEachIndexed { i, s -> key(s.key) { KeyStatRow(s, h, a, i) } }
    }
}

/** Half-time (4.5): the stats only, threat share, and "Off injured: …" when it happened. */
@Composable
internal fun HtCardView(card: HtCard, match: Match) {
    val colors = PlTheme.colors
    val (h, a) = rememberMatchColors(match)
    CentreCard(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ClubCrest(match.home.club, 20.dp, clickable = false, contentDescription = match.home.club.shortName)
            Text("First half", style = PlTheme.typography.labelMedium, color = colors.caption, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            ClubCrest(match.away.club, 20.dp, clickable = false, contentDescription = match.away.club.shortName)
        }
        card.stats.forEachIndexed { i, s -> key(s.key) { KeyStatRow(s, h, a, i) } }
        if (card.threat != null || card.offInjured != null) {
            Spacer(Modifier.height(8.dp))
            card.threat?.let { Text(it, style = PlTheme.typography.bodyMedium, color = colors.onSurface) }
            card.offInjured?.let {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                    SubGlyph(on = false, size = 16.dp)
                    Text(it, style = PlTheme.typography.bodyMedium, color = colors.onSurface)
                }
            }
        }
    }
}

// ---- Top performers (4.6 block 4) ------------------------------------------------------------------------

/**
 * BPS top 3 (ties at third all in, ranked "=3"): a grouped list (outer 24 / inner 6) of 72 dp rows, each with the
 * player's avatar 48 (head crop on his club's field) in a 64 dp leading slot, name, reason, BPS and the bonus pill.
 */
@Composable
internal fun TopPerformersCard(top: TopPerformers, match: Match, names: MatchNames) {
    val colors = PlTheme.colors
    Column(Modifier.padding(horizontal = Space.screen), verticalArrangement = Arrangement.spacedBy(Space.groupGap)) {
        top.players.forEachIndexed { i, p ->
            val club = if (p.clubId == match.home.club.id) match.home.club else match.away.club
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp)
                    .clip(groupShape(i, top.players.size))
                    .background(colors.card)
                    .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                    PlayerAvatar(p.playerId, AvatarSize.XL, club.palette, name = names.person(p.playerId) ?: p.name, clubId = club.id, sharedFrom = "top")
                }
                Column(Modifier.weight(1f)) {
                    Text(names.full(p.playerId) ?: p.name.display, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 1)
                    Text(p.reason, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("${p.bps}", style = PlType.scoreS, color = colors.onSurface)
                    Text(if (p.tied) "BPS · =${p.rank}" else "BPS", style = PlTheme.typography.labelSmall, color = colors.caption, maxLines = 1)
                }
                if (p.bonus > 0) {
                    Box(Modifier.size(32.dp).clip(RoundedCornerShape(50)).background(colors.ink), contentAlignment = Alignment.Center) {
                        Text("+${p.bonus}", style = PlType.scoreXS, color = colors.volt)
                    }
                } else {
                    Spacer(Modifier.width(32.dp))
                }
            }
        }
    }
}

// ---- Highlights and reading (4.6 blocks 1, 7) ---------------------------------------------------------------

/**
 * The Summary's highlights tile (B12): the thumbnail's 16:9 centre band with a 48 dp play badge (volt icon only), and
 * "Highlights · Spurs 1–1 Fulham" with "Watch" under it on the card: nothing is printed over the picture (A9). Other
 * surfaces use the compact shared tile ([com.plbox.app.ui.components.HighlightsTile]), which crops the same band.
 */
@Composable
internal fun HighlightsTile(item: ContentItem, match: Match, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val uri = LocalUriHandler.current
    val title = "Highlights · ${match.home.club.shortName} ${Format.score(match) ?: "v"} ${match.away.club.shortName}"
    Column(
        modifier
            .padding(horizontal = Space.screen)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.card))
            .background(colors.card)
            .clickable(role = Role.Button, onClickLabel = "Play highlights") { runCatching { uri.openUri(item.url) } },
    ) {
        // The thumbnail's centre band: PL thumbnails letter "HIGHLIGHTS" across the top and the score down the left,
        // so zoom past them; nothing is printed over the picture.
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clipToBounds()) {
            NewsImage(
                item.image,
                Modifier.fillMaxSize().graphicsLayer {
                    scaleX = com.plbox.app.ui.components.HIGHLIGHTS_ZOOM; scaleY = com.plbox.app.ui.components.HIGHLIGHTS_ZOOM
                    translationX = -com.plbox.app.ui.components.HIGHLIGHTS_SHIFT * size.width
                },
                aspect = 16f / 9f,
                contentDescription = null,
                requestWidth = 1280,
            )
            Box(
                Modifier.align(Alignment.BottomStart).padding(12.dp).size(48.dp).clip(CircleShape).background(colors.ink),
                contentAlignment = Alignment.Center,
            ) { PlIcon(PlIcons.play, "Play", size = 24.dp, tint = colors.volt) }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = PlTheme.typography.titleMedium, color = colors.onSurface, maxLines = 2, modifier = Modifier.weight(1f))
            Text("Watch", style = PlTheme.typography.labelLarge, color = colors.primary)
        }
    }
}

/**
 * Report and reaction: up to 3 rows, thumbnail, title, kind and time. The match report reads as its match
 * ("Match report · Spurs 1–1 Fulham") and is never dated before the whistle, as on every other surface
 * ([com.plbox.app.data.NewsPresent], A7); a row without a photo gets the match's fallback art.
 */
@Composable
internal fun ReadingList(items: List<ContentItem>, match: Match? = null) {
    val colors = PlTheme.colors
    val open = rememberNewsOpener()
    val presented = remember(items, match) { items.map { presented(it, match) } }
    Column(Modifier.padding(horizontal = Space.screen), verticalArrangement = Arrangement.spacedBy(Space.groupGap)) {
        presented.forEachIndexed { i, it ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 88.dp)
                    .clip(groupShape(i, items.size))
                    .background(colors.card)
                    .clickable(onClickLabel = "Read") { open(NewsItem(it.id, NewsKind.Article, it.title, it.summary, it.published, it.image, it.url, null, emptyList(), emptyList())) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (it.image != null || match == null) {
                    NewsImage(it.image, Modifier.width(112.dp), aspect = 16f / 9f, shape = RoundedCornerShape(Radii.thumbnail), contentDescription = null, requestWidth = 336)
                } else {
                    com.plbox.app.ui.components.NewsArtFallback(
                        listOf(match.id), emptyList(), { id -> match.takeIf { m -> m.id == id } },
                        Modifier.width(112.dp), aspect = 16f / 9f, shape = RoundedCornerShape(Radii.thumbnail),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(it.title, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 3)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        (if (it.cls == ContentClass.Report) "Match report" else "Reaction") + " · " + Format.ago(it.published),
                        style = PlTheme.typography.bodySmall,
                        color = colors.caption,
                    )
                }
            }
        }
    }
}

/** [item] as its finished [match] presents it: the report's own title and the whistle as its earliest date (A7). */
private fun presented(item: ContentItem, match: Match?): ContentItem {
    if (match == null || !match.isFinished || item.cls != ContentClass.Report) return item
    val kind = com.plbox.app.data.NewsPresent.MatchKind.Report
    return item.copy(
        title = com.plbox.app.data.NewsPresent.title(kind, match),
        published = com.plbox.app.data.NewsPresent.published(item.published, null, match, null),
    )
}

// ---- Match info (4.6 block 9) ---------------------------------------------------------------------------

@Composable
internal fun MatchInfoCard(info: MatchInfo, match: Match) {
    val colors = PlTheme.colors
    val rows = buildList<Triple<Int?, String, String>> {
        info.ground?.let { add(Triple(PlIcons.stadium, "Ground", it)) }
        info.attendance?.let { add(Triple(R.drawable.ic_groups, "Attendance", Format.thousands(it))) }
        info.referee?.let { add(Triple(PlIcons.referee, "Referee", it)) }
        info.var_?.let { add(Triple(R.drawable.ic_person, "VAR", it)) }
        if (info.assistants.isNotEmpty()) add(Triple(R.drawable.ic_person, "Assistants", info.assistants.joinToString("\n")))
        info.fourth?.let { add(Triple(R.drawable.ic_person, "Fourth official", it)) }
    }
    Column(Modifier.padding(horizontal = Space.screen), verticalArrangement = Arrangement.spacedBy(Space.groupGap)) {
        val managers = info.managers.first != null || info.managers.second != null
        val n = rows.size + if (managers) 1 else 0
        rows.forEachIndexed { i, (icon, label, value) ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(groupShape(i, n)).background(colors.card).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                    if (icon != null) PlIcon(icon, null, size = 20.dp, tint = colors.onSurfaceVariant)
                    else Text(label.take(3).uppercase(), style = PlType.score2XS, color = colors.onSurfaceVariant)
                }
                Text(label, style = PlTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1)
                Text(value, style = PlTheme.typography.bodyMedium, color = colors.onSurface, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
            }
        }
        if (managers) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(groupShape(n - 1, n)).background(colors.card).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ManagerCell(match.home.club, info.managers.first?.let(Format::full), Modifier.weight(1f), end = false)
                Text("Managers", style = PlTheme.typography.labelSmall, color = colors.caption)
                ManagerCell(match.away.club, info.managers.second?.let(Format::full), Modifier.weight(1f), end = true)
            }
        }
    }
}

@Composable
private fun ManagerCell(club: Club, name: String?, modifier: Modifier, end: Boolean) {
    val colors = PlTheme.colors
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, if (end) Alignment.End else Alignment.Start)) {
        if (!end) ClubCrest(club, 20.dp, contentDescription = club.shortName)
        Text(name ?: "—", style = PlTheme.typography.bodyMedium, color = colors.onSurface, textAlign = if (end) TextAlign.End else TextAlign.Start, maxLines = 2)
        if (end) ClubCrest(club, 20.dp, contentDescription = club.shortName)
    }
}
