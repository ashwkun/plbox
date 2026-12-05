package com.plbox.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.LocalContentColor
import com.plbox.app.ui.Format
import com.plbox.app.ui.theme.PlType
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.model.Side
import com.plbox.app.ui.nav.LocalAppActions
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.nav.SharedKeys
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii

/**
 * The one match row (design.md 4.2): the games-row card stretched to a 64 dp row, so every list of
 * matches (Matches, club fixtures, meetings, alerts, a player's games) reads like the Today hero — each club on its
 * own colour half (ClubColors.panels: the away side takes its clash colour), crest on its plate beside the short
 * name, both leaning to the middle, and an 80 dp ink column between them with the time or the score over one small
 * label (the live minute with a dot, "HT", "FT", "P–P", "TBC", a tag such as "MW 29", or [subLine] when short).
 *
 * - After full time the losing side's name drops to Normal at 70 %. Red cards hang after the name.
 * - [dimmed] (default: postponed) draws the row at 60 %. Highlights add a play glyph to the "FT" label.
 * - Tap → Match centre (tagged `match-row`); long-press → "Alert me for this match" / "Stop alerts", "Open match".
 * - [sharedFrom]: the origin passed to `openMatch`; crests fly to the match header. [container], [bell] and the
 *   long sub-lines are no longer drawn (kept for call sites): the row stays one height everywhere.
 */
@Suppress("UNUSED_PARAMETER")
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ScoreLineRow(
    match: Match,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(Radii.groupInner),
    container: Color = PlTheme.colors.card,
    sharedFrom: String? = null,
    tag: String? = null,
    subLine: String? = BugText.subLine(match),
    subLineColor: Color = if (match.state == MatchState.Live) PlTheme.colors.live else PlTheme.colors.onSurfaceVariant,
    dimmed: Boolean = match.state == MatchState.Postponed,
    onClick: (() -> Unit)? = null,
    highlights: Boolean = false,
    bell: Boolean = false,
) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val actions = LocalAppActions.current
    val settings = LocalSettings.current
    val haptics = LocalHapticFeedback.current
    val followed = match.home.club.id in settings.followed || match.away.club.id in settings.followed
    val alertsOn = settings.alertsOn(match)
    val belled = alertsOn && match.id in settings.belled
    var menu by remember { mutableStateOf(false) }
    val open = onClick ?: { nav.openMatch(match.id, from = sharedFrom) }
    val bellLabel = if (alertsOn) "Stop alerts for this match" else "Alert me for this match"
    val moment = rememberGoalMoment(match, armed = match.isLive && (followed || belled))
    val (homeFill, awayFill) = remember(match.home.club.id, match.away.club.id) { ClubColors.panels(match.home.club, match.away.club) }
    val edge = ClubColors.needsStroke(homeFill, colors.surface) || ClubColors.needsStroke(awayFill, colors.surface)

    Box(
        modifier
            .fillMaxWidth()
            .height(64.dp)
            .graphicsLayer { alpha = if (dimmed) 0.6f else 1f }
            .clip(shape)
            .then(if (edge) Modifier.border(1.dp, colors.outlineVariant, shape) else Modifier)
            .combinedClickable(
                onClick = open,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    menu = true
                },
            )
            .clearAndSetSemantics {
                testTag = "match-row"
                contentDescription = listOfNotNull(
                    BugText.spoken(match),
                    subLine,
                    tag,
                    if (highlights) "highlights" else null,
                    if (followed) "followed club" else null,
                ).joinToString(", ")
                onClick("Open match") { open(); true }
                customActions = listOf(CustomAccessibilityAction(bellLabel) { actions.setMatchAlerts(match, !alertsOn); true })
            },
    ) {
        Row(Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            RowHalf(match, home = true, fill = homeFill, sharedFrom = sharedFrom, celebrate = moment.homeGoals, modifier = Modifier.weight(1f))
            InkPanel(Modifier.width(80.dp).height(64.dp)) {
                RowCentre(match, tag, subLine, highlights, Modifier.align(Alignment.Center))
            }
            RowHalf(match, home = false, fill = awayFill, sharedFrom = sharedFrom, celebrate = moment.awayGoals, modifier = Modifier.weight(1f))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(bellLabel) },
                leadingIcon = { PlIcon(if (alertsOn) PlIcons.notificationsOff else PlIcons.notifications, null, size = 20.dp) },
                onClick = { menu = false; actions.setMatchAlerts(match, !alertsOn) },
            )
            DropdownMenuItem(
                text = { Text("Open match") },
                leadingIcon = { PlIcon(PlIcons.openInNew, null, size = 20.dp) },
                onClick = { menu = false; open() },
            )
        }
    }
}

/** One club's half of the row: its colour, the crest on its plate at the inner edge, the short name beside it. */
@Composable
private fun RowHalf(match: Match, home: Boolean, fill: Color, sharedFrom: String?, celebrate: Int, modifier: Modifier) {
    val side = if (home) match.home else match.away
    val other = if (home) match.away else match.home
    val lost = match.state == MatchState.FullTime && side.score != null && other.score != null && side.score < other.score
    ClubPanel(side.club.palette, modifier.height(64.dp), fill = fill, stripes = false, stroke = false) {
        Row(
            Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (home) Arrangement.End else Arrangement.Start,
        ) {
            val name: @Composable () -> Unit = {
                Row(Modifier.weight(1f, fill = false), verticalAlignment = Alignment.CenterVertically) {
                    if (home && side.redCards > 0) { RedCardMark(side.redCards); Spacer(Modifier.width(6.dp)) }
                    AutoName(
                        side.club.shortName,
                        style = PlTheme.typography.titleSmall,
                        min = NameFloor.row,
                        color = LocalContentColor.current.copy(alpha = if (lost) 0.7f else 1f),
                        fontWeight = if (lost) FontWeight.Normal else FontWeight.SemiBold,
                        textAlign = if (home) TextAlign.End else TextAlign.Start,
                    )
                    if (!home && side.redCards > 0) { Spacer(Modifier.width(6.dp)); RedCardMark(side.redCards) }
                }
            }
            if (home) {
                name()
                Spacer(Modifier.width(10.dp))
                RowCrest(match, home = true, sharedFrom, celebrate)
            } else {
                RowCrest(match, home = false, sharedFrom, celebrate)
                Spacer(Modifier.width(10.dp))
                name()
            }
        }
    }
}

/** The ink column: the time or the score, and one small label under it. */
@Composable
private fun RowCentre(match: Match, tag: String?, subLine: String?, highlights: Boolean, modifier: Modifier) {
    val colors = PlTheme.colors
    val score = match.abandonedScore ?: if (match.hasScore) (match.home.score ?: 0) to (match.away.score ?: 0) else null
    val postponed = match.state == MatchState.Postponed
    val top = when {
        postponed -> "P${Format.DASH}P"
        score != null -> "${score.first}${Format.DASH}${score.second}"
        else -> BugText.time(match)
    }
    val label: String? = when {
        match.abandoned -> "Abandoned"
        postponed -> null
        match.isLive || match.state == MatchState.HalfTime -> BugText.label(match)
        match.state == MatchState.FullTime -> "FT"
        tag != null -> tag
        subLine != null && subLine.length <= 12 -> subLine
        else -> null
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(top, style = if (score != null) PlType.scoreS else PlType.scoreXS, color = colors.onInk, maxLines = 1, softWrap = false)
        if (label != null) {
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (highlights && match.state == MatchState.FullTime) { PlIcon(PlIcons.play, null, size = 12.dp, tint = colors.volt); Spacer(Modifier.width(2.dp)) }
                Text(
                    label, style = PlTheme.typography.labelSmall, maxLines = 1, softWrap = false,
                    color = if (match.isLive) colors.volt else colors.onInkVariant,
                )
            }
        }
    }
}

/** A row crest on its white plate (22 dp), so it reads on any club colour. */
@Composable
private fun RowCrest(match: Match, home: Boolean, sharedFrom: String?, celebrate: Int) {
    val club = if (home) match.home.club else match.away.club
    ClubCrest(
        club, 22.dp,
        plate = CrestPlate.Circle, clickable = false, contentDescription = null,
        sharedKey = SharedKeys.matchCrest(match.id, home, sharedFrom),
        celebrate = celebrate,
    )
}

/** Gap (3) + scoreXS line (15), gap + labelSmall line (16), gap + 12 dp bell, gap + 11 dp card. */
private val HANG_LABEL = 18.dp
private val HANG_SUB = 19.dp
private val HANG_BELL = 15.dp
private val HANG_CARD = 14.dp
/** Room for the trailing highlights glyph (18 dp + its 10 dp inset, less the 12 dp padding it sits in, rounded). */
private val PLAY_ROOM = 16.dp
/** Room for the trailing bell: its 16 dp glyph sits 12 dp from the edge (a 48 dp target nudged 4 dp outward). */
private val BELL_ROOM = 20.dp

@Composable
private fun SideName(match: Match, side: Side, home: Boolean, modifier: Modifier, tag: String? = null) {
    val colors = PlTheme.colors
    val other = if (home) match.away else match.home
    val lost = match.state == MatchState.FullTime && side.score != null && other.score != null && side.score < other.score
    Hanging(
        modifier = modifier,
        alignEnd = home,
        main = {
            AutoName(
                side.club.shortName,
                modifier = Modifier.fillMaxWidth(),
                style = PlTheme.typography.titleSmall,
                min = NameFloor.row,
                color = if (lost) colors.onSurfaceVariant else colors.onSurface,
                fontWeight = if (lost) FontWeight.Normal else FontWeight.Medium,
                textAlign = if (home) TextAlign.End else TextAlign.Start,
            )
        },
        below = if (side.redCards > 0 || tag != null) ({
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (side.redCards > 0) RedCardMark(side.redCards)
                if (tag != null) Text(
                    tag,
                    style = PlTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(colors.chip).padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
        }) else null,
    )
}

/**
 * Lays out [main] and hangs [below] 3 dp under it without counting its height, so the row can centre [main]
 * (names, the bug) on one line. [alignEnd] right-aligns [below]; [centre] centres it (it may be wider than [main]).
 */
@Composable
internal fun Hanging(
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false,
    centre: Boolean = false,
    main: @Composable () -> Unit,
    below: (@Composable () -> Unit)? = null,
) {
    Layout(modifier = modifier, content = { main(); below?.invoke() }) { measurables, constraints ->
        val m = measurables[0].measure(constraints)
        val b = measurables.getOrNull(1)?.measure(Constraints())
        val gap = 3.dp.roundToPx()
        layout(m.width, m.height) {
            val x = when {
                b == null -> 0
                centre -> (m.width - b.width) / 2
                alignEnd -> m.width - b.width
                else -> 0
            }
            b?.place(x, m.height + gap)
            m.place(0, 0)
        }
    }
}
