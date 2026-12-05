package com.plbox.app.ui.today

import androidx.compose.foundation.background
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.components.InkPanel
import com.plbox.app.ui.components.ClubPanel
import com.plbox.app.model.Club
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.LocalContentColor
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.BugText
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.LiveDot
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.pressScale
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space

/**
 * The games row (content.md §3.1, design.md 3.1): a LazyRow of mini hero cards under Today's top bar, each a small
 * copy of the hero below it. 120 × 90 dp, Radii.tile corners: a 24 dp ink strip on top (the kick-off "Sat 18:00",
 * or the score in scoreXS with the status in onInkVariant: "FT", a live dot and "67'"), then the two clubs' halves
 * (ClubColors.panels, so the away side takes its clash colour) with the crest on its white plate and the code in
 * scoreXS, 2 dp apart. Called off: 60 %. Notices are the same card with the eyebrow in the strip and the text on
 * card; a closing "Matchweek n ›" card opens Matches.
 *
 * Opens with [RailSection.anchor] as the first card, flush with the margin (the latest result, or the live
 * matches); the position is kept per matchweek and never jumps while open. Tap a card → Match centre.
 */
@Composable
internal fun GamesRow(s: RailSection, modifier: Modifier = Modifier) {
    val state = rememberSaveable(s.matchweek, saver = LazyListState.Saver) { LazyListState(s.anchor, 0) }
    LazyRow(
        modifier.fillMaxWidth().testTag("games-row"),
        state = state,
        contentPadding = PaddingValues(horizontal = Space.screen),
        horizontalArrangement = Arrangement.spacedBy(Space.carouselGap),
    ) {
        items(s.items, key = { it.key }, contentType = { if (it is RailMatch) "match" else "notice" }) { item ->
            when (item) {
                is RailMatch -> MatchCard(item)
                is RailNotice -> NoticeCard(item)
            }
        }
        item(key = "more", contentType = "more") { MoreCard(s.matchweek) }
    }
}

@Composable
private fun MatchCard(t: RailMatch) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val m = t.match
    val interaction = remember { MutableInteractionSource() }
    val edge = needsEdge(m)
    val open = { nav.openMatch(m.id) }
    Box(
        Modifier
            .size(CardWidth, CardHeight)
            .pressScale(interaction)
            .graphicsLayer { alpha = if (t.dimmed) 0.6f else 1f }
            .clip(CardShape)
            .then(if (edge) Modifier.border(1.dp, colors.outlineVariant, CardShape) else Modifier)
            .clickable(interaction, indication = ripple(), role = Role.Button, onClick = open)
            .clearAndSetSemantics {
                contentDescription = listOfNotNull(
                    if (m.isUpcoming) "${m.home.club.shortName} v ${m.away.club.shortName}, ${t.status}" else BugText.spoken(m),
                    if (t.followed) "followed club" else null,
                ).joinToString(", ")
                role = Role.Button
                onClick("Open match") { open(); true }
            },
    ) {
        MiniHeroContent(m, t.status, t.live, Modifier.fillMaxSize())
    }
}

/** Halves too close to the page (Fulham, Spurs, Newcastle on dark) give the card a hairline, as panels do. */
@Composable
internal fun needsEdge(m: com.plbox.app.model.Match): Boolean {
    val surface = PlTheme.colors.surface
    val (homeFill, awayFill) = remember(m.home.club.id, m.away.club.id) { ClubColors.panels(m.home.club, m.away.club) }
    return ClubColors.needsStroke(homeFill, surface) || ClubColors.needsStroke(awayFill, surface)
}

/** The strip's status for a Matchweek grid card: the live minute, "FT", "Postponed", else the kick-off time. */
internal fun fixtureStatus(m: com.plbox.app.model.Match): String = when {
    m.abandoned -> "Abandoned"
    m.state == com.plbox.app.model.MatchState.Postponed -> "Postponed"
    m.isLive -> m.clockLabel ?: "Live"
    m.isFinished -> "FT"
    m.tbc -> "TBC"
    else -> Format.time(m.kickoff)
}

/**
 * The mini hero's insides, shared by the games row and the Matchweek grid (design.md 3.1): a 24 dp ink strip (the
 * kick-off "Sat 18:00", or the score in scoreXS with the status in onInkVariant, a live dot while live), then the
 * two clubs' halves (ClubColors.panels) with the crest on its white plate and the code, 2 dp apart.
 */
@Composable
internal fun MiniHeroContent(m: com.plbox.app.model.Match, status: String, live: Boolean, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val score = m.abandonedScore ?: if (m.hasScore) (m.home.score ?: 0) to (m.away.score ?: 0) else null
    val (homeFill, awayFill) = remember(m.home.club.id, m.away.club.id) { ClubColors.panels(m.home.club, m.away.club) }
    Column(modifier) {
        InkPanel(Modifier.fillMaxWidth().height(StripHeight)) {
            Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                if (score != null) {
                    Text("${score.first}${Format.DASH}${score.second}", style = PlTheme.type.scoreXS, color = colors.onInk, maxLines = 1)
                    Spacer(Modifier.width(6.dp))
                }
                if (live) {
                    LiveDot(size = 6.dp)
                    Spacer(Modifier.width(4.dp))
                }
                Text(status, style = PlTheme.typography.labelSmall, color = if (score != null) colors.onInkVariant else colors.onInk, maxLines = 1)
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Half(m.home.club, homeFill, Modifier.weight(1f))
            Half(m.away.club, awayFill, Modifier.weight(1f))
        }
    }
}

/** One club's half: its colour, the crest on its white plate, the code. */
@Composable
private fun Half(club: Club, fill: Color, modifier: Modifier) {
    ClubPanel(club.palette, modifier.fillMaxHeight(), fill = fill, stripes = false, stroke = false) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            ClubCrest(club, CrestSize, clickable = false, contentDescription = null)
            Spacer(Modifier.height(4.dp))
            Text(club.abbr, style = PlTheme.type.scoreXS, color = LocalContentColor.current, maxLines = 1)
        }
    }
}

@Composable
private fun NoticeCard(n: RailNotice) {
    val colors = PlTheme.colors
    Column(
        Modifier
            .height(CardHeight)
            .widthIn(min = CardWidth)
            .width(IntrinsicSize.Max)
            .clip(CardShape)
            .background(colors.card)
            .clearAndSetSemantics { contentDescription = "${n.eyebrow}. ${n.text}" },
    ) {
        InkPanel(Modifier.fillMaxWidth().height(StripHeight)) {
            Text(
                n.eyebrow, style = PlTheme.typography.labelSmall, color = colors.onInk, maxLines = 1,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 12.dp),
            )
        }
        Box(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(n.text, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 1)
        }
    }
}

@Composable
private fun MoreCard(matchweek: Int) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val interaction = remember { MutableInteractionSource() }
    val label = Format.matchweek(matchweek)
    Row(
        Modifier
            .height(CardHeight)
            .pressScale(interaction)
            .clip(CardShape)
            .background(colors.card)
            .clickable(interaction, indication = ripple(), role = Role.Button, onClickLabel = "Open $label in Matches") { nav.openMatches(matchweek) }
            .padding(start = 16.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = PlTheme.typography.labelLarge, color = colors.onSurfaceVariant, maxLines = 1)
        PlIcon(PlIcons.chevronRight, null, size = 18.dp, tint = colors.onSurfaceVariant)
    }
}

private val CardWidth = 120.dp
private val CardHeight = 90.dp
private val StripHeight = 24.dp
private val CardShape = RoundedCornerShape(Radii.tile)
/** On a club half the crest gets the white Cookie9Sided plate at × 1.3 (about 25 dp). */
private val CrestSize = 19.dp
