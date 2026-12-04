package com.plbox.app.ui.match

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
import com.plbox.app.ui.components.BallGlyph
import com.plbox.app.ui.components.CardColour
import com.plbox.app.ui.components.CardGlyph
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ClubPanel
import com.plbox.app.ui.components.CountUpNumber
import com.plbox.app.ui.components.CutoutSize
import com.plbox.app.ui.components.LiveDot
import com.plbox.app.ui.components.NewsImage
import com.plbox.app.ui.components.PhotoScrim
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.PlayerCutout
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
        contentPadding = PaddingValues(top = Space.s, bottom = contentPadding.calculateBottomPadding() + Space.l),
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
 * The Now block: the newest meaningful commentary lines, short, with the minute. A pinned goal or red carries a
 * live-red edge; new lines grow in at the top.
 */
@Composable
internal fun NowBlock(lines: List<NowLine>, match: Match) {
    val colors = PlTheme.colors
    CentreCard(padding = 8.dp) {
        lines.forEachIndexed { i, l ->
            key(l.key) {
                val visible = remember { MutableTransitionState(false).apply { targetState = true } }
                AnimatedVisibility(visibleState = visible, enter = fadeIn(PlTheme.motion.defaultEffectsSpec()) + expandVertically(PlTheme.motion.defaultSpatialSpec())) {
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
            }
            if (i < lines.lastIndex) Spacer(Modifier.height(2.dp))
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
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (highlight) colors.followTint else colors.card)
            .drawBehind {
                if (highlight) drawRect(colors.primary, Offset.Zero, Size(3.dp.toPx(), size.height))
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
            val mv = row.movement
            Text(
                if (mv == null || mv == 0) "" else CentreTables.arrow(mv),
                style = PlType.score2XS,
                color = if ((mv ?: 0) > 0) colors.win else colors.loss,
                modifier = Modifier.width(24.dp),
            )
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
            Text("${l.played}", style = PlType.scoreXS, color = colors.onSurfaceVariant, modifier = Modifier.width(24.dp), textAlign = TextAlign.End)
            Text(Format.signed(l.goalDifference), style = PlType.scoreXS, color = colors.onSurfaceVariant, modifier = Modifier.width(32.dp), textAlign = TextAlign.End)
            Text("${l.points}", style = PlType.scoreXS, color = colors.onSurface, modifier = Modifier.width(28.dp), textAlign = TextAlign.End)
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
        Text("Pts", style = PlTheme.typography.labelSmall, color = colors.caption, modifier = Modifier.width(28.dp), textAlign = TextAlign.End)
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
            Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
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
    val (h, a) = remember(match.home.club.id, match.away.club.id, colors.card, colors.isDark) {
        ClubColors.dataPair(match.home.club.palette, match.away.club.palette, colors.card, colors.isDark, colors.onSurfaceVariant)
    }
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
    val (h, a) = remember(match.home.club.id, match.away.club.id, colors.card, colors.isDark) {
        ClubColors.dataPair(match.home.club.palette, match.away.club.palette, colors.card, colors.isDark, colors.onSurfaceVariant)
    }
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

/** BPS top 3: a cut-out on the club panel, name, reason, BPS and the bonus pill. */
@Composable
internal fun TopPerformersCard(top: TopPerformers, match: Match, names: MatchNames) {
    val colors = PlTheme.colors
    Column(Modifier.padding(horizontal = Space.screen), verticalArrangement = Arrangement.spacedBy(Space.groupGap)) {
        top.players.forEachIndexed { i, p ->
            val club = if (p.clubId == match.home.club.id) match.home.club else match.away.club
            val (hf, af) = ClubColors.panels(match.home.club, match.away.club)
            val fill = if (club.id == match.home.club.id) hf else af
            Row(
                Modifier.fillMaxWidth().height(80.dp).clip(groupShape(i, top.players.size)).background(colors.card).padding(end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ClubPanel(club.palette, Modifier.width(72.dp).fillMaxHeight(), fill = fill) {
                    PlayerCutout(p.playerId, CutoutSize.S, Modifier.align(Alignment.BottomCenter), name = names.person(p.playerId) ?: p.name, clubId = club.id, sharedFrom = "top")
                }
                Column(Modifier.weight(1f)) {
                    Text(names.full(p.playerId) ?: p.name.display, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 1)
                    Text(p.reason, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("${p.bps}", style = PlType.scoreS, color = colors.onSurface)
                    Text("BPS", style = PlTheme.typography.labelSmall, color = colors.caption)
                }
                if (p.bonus > 0) {
                    Box(Modifier.size(32.dp).clip(RoundedCornerShape(50)).background(colors.ink), contentAlignment = Alignment.Center) {
                        Text("+${p.bonus}", style = PlType.scoreXS, color = colors.volt)
                    }
                }
            }
        }
    }
}

// ---- Highlights and reading (4.6 blocks 1, 7) ---------------------------------------------------------------

/** The highlights tile: photo, scrim, play medallion, our own title. Tap opens the video. */
@Composable
internal fun HighlightsTile(item: ContentItem, match: Match, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val uri = LocalUriHandler.current
    val title = "Highlights · ${match.home.club.shortName} ${Format.score(match) ?: "v"} ${match.away.club.shortName}"
    Box(
        modifier
            .padding(horizontal = Space.screen)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.card))
            .clickable(role = Role.Button, onClickLabel = "Play highlights") { runCatching { uri.openUri(item.url) } },
    ) {
        NewsImage(item.image, Modifier.fillMaxWidth(), aspect = 16f / 9f, contentDescription = null, requestWidth = 960)
        PhotoScrim(Modifier.matchParentSize())
        Box(
            Modifier.align(Alignment.Center).size(56.dp).background(colors.ink, PlTheme.shapes.club),
            contentAlignment = Alignment.Center,
        ) { PlIcon(PlIcons.play, "Play", size = 28.dp, tint = colors.volt) }
        Text(title, style = PlTheme.typography.titleMedium, color = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(16.dp))
    }
}

/** Report and reaction: up to 3 rows, thumbnail, title, kind and time. */
@Composable
internal fun ReadingList(items: List<ContentItem>) {
    val colors = PlTheme.colors
    val open = rememberNewsOpener()
    Column(Modifier.padding(horizontal = Space.screen), verticalArrangement = Arrangement.spacedBy(Space.groupGap)) {
        items.forEachIndexed { i, it ->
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
                NewsImage(it.image, Modifier.width(112.dp), aspect = 16f / 9f, shape = RoundedCornerShape(Radii.thumbnail), contentDescription = null, requestWidth = 336)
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
