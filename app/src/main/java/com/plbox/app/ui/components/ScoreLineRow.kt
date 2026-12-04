package com.plbox.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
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
 * ScoreLineRow (design.md 4.2, D13; content.md 5.1): a 64 dp match row with the [ScoreBugRow] centred —
 * `name | 8 | crest 24 | 8 | bug 72 | 8 | crest 24 | 8 | name` inside 12 dp padding (356 of 380 dp).
 *
 * - Names in titleSmall autosize 15 → 13 (home right-aligned, away left-aligned), Medium; after FT the loser
 *   drops to Normal in onSurfaceVariant.
 * - A red-card glyph (8 × 11) hangs under a name when that side has red cards.
 * - Under the bug hangs its label ("67'", "HT", "Stopped 67'"), or a 12 dp bell when the match is belled on its
 *   own (pre-match), or [subLine] (labelSmall; defaults to "Abandoned 67'" / "New date TBC" in S9; pass "in 2 h",
 *   "Kick-off due", "Goal · Saka 71'" for 3 min after a goal…). A live row joins the minute and the sub-line:
 *   "71' · Goal · Saka 71'". [subLineColor] defaults to live red while live, else onSurfaceVariant.
 * - [tag]: a labelSmall pill hanging under the away name, after any red-card mark ("XI", "MW 29", "Rearranged",
 *   "Affects you"), so it never squeezes the name.
 * - A followed club tints the row followTint with a 3 dp data-colour bar on that side's outer edge; otherwise a
 *   live or HT row sits on liveContainer at 50 %. [dimmed] (default: S9) draws the row at 60 %.
 * - Tap → Match centre (tagged `match-row`); long-press → "Alert me for this match" / "Stop alerts for this
 *   match" (writes `setMatchAlerts`, so a followed club's match mutes), "Open match".
 * - [sharedFrom]: the origin (see `SharedKeys`), passed to `openMatch`; crests and bug then fly to the match
 *   header. Null (the default) means no shared elements; give each list its own origin.
 * - [bell] (Matches, content.md 5.1 S0–S6, A22): an unfollowed, unplayed or live row carries a 16 dp outlined bell in
 *   a 48 dp target in the trailing slot (filled when belled); one tap toggles the match alert, optimistically, as
 *   BellToggle does. Followed rows get none; long-press keeps the menu.
 * - Motion (A28): the live / neutral background cross-fades (defaultEffects), and what hangs under the bug — its
 *   minute or HT label, the sub-line, the bell — swaps with a fast cross-fade (a minute ticking over just updates).
 */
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
    val homeFollowed = match.home.club.id in settings.followed
    val awayFollowed = match.away.club.id in settings.followed
    val alertsOn = settings.alertsOn(match)
    val belled = alertsOn && match.id in settings.belled
    val followed = homeFollowed || awayFollowed
    val bgTarget = when {
        followed -> colors.followTint
        match.isLive -> colors.liveContainer.copy(alpha = 0.5f).compositeOver(container)
        else -> container
    }
    // KO and FT tints fade instead of snapping (A28).
    val bg by androidx.compose.animation.animateColorAsState(bgTarget, PlTheme.motion.defaultEffectsSpec(), label = "rowTint")
    val unplayed = !match.abandoned && (match.state == MatchState.Scheduled || match.state == MatchState.Live || match.state == MatchState.HalfTime)
    val trailingBell = bell && !followed && unplayed && !highlights
    val edge = 3.dp
    val homeEdge = if (homeFollowed) ClubColors.dataColor(match.home.club.palette, bgTarget, colors.isDark) else null
    val awayEdge = if (awayFollowed) ClubColors.dataColor(match.away.club.palette, bgTarget, colors.isDark) else null
    var menu by remember { mutableStateOf(false) }
    val open = onClick ?: { nav.openMatch(match.id, from = sharedFrom) }
    val bellLabel = if (alertsOn) "Stop alerts for this match" else "Alert me for this match"
    val moment = rememberGoalMoment(match, armed = match.isLive && (followed || belled))
    val bugLabel = BugText.label(match)
    val hanging = when {
        subLine != null && bugLabel != null -> "$bugLabel · $subLine"
        else -> subLine
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(shape)
            .background(bg)
            .drawBehind {
                homeEdge?.let { drawRect(it, Offset.Zero, Size(edge.toPx(), size.height)) }
                awayEdge?.let { drawRect(it, Offset(size.width - edge.toPx(), 0f), Size(edge.toPx(), size.height)) }
            }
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
        // The bug's minute / HT label, the bell, the sub-line and red-card marks hang below the line without
        // taking height, so names, crests and bug share one centre. Lift the line by what hangs, so line + label
        // sit centred in the 64 dp row together instead of the label falling off the bottom.
        val bellUnder = belled && match.state == MatchState.Scheduled && !trailingBell
        val hangTarget = when {
            hanging != null || tag != null -> HANG_SUB
            bugLabel != null -> HANG_LABEL
            bellUnder -> HANG_BELL
            match.home.redCards > 0 || match.away.redCards > 0 -> HANG_CARD
            else -> 0.dp
        }
        // The line lifts and settles smoothly when a sub-line comes or goes (a goal, kick-off).
        val hang by androidx.compose.animation.core.animateDpAsState(hangTarget, PlTheme.motion.defaultSpatialSpec(), label = "hang")
        // What hangs under the bug, by kind: the sub-line, the bug's own label ("67'", "HT") or the bell.
        val under: Pair<Char, String>? = when {
            hanging != null -> 's' to hanging
            bugLabel != null -> 'l' to bugLabel
            bellUnder -> 'b' to ""
            else -> null
        }
        // A highlights row keeps a trailing play glyph, a bell row its bell; both ends give up the same room so the
        // bug stays centred.
        val ends = when {
            highlights -> 12.dp + PLAY_ROOM
            trailingBell -> 12.dp + BELL_ROOM
            else -> 12.dp
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .graphicsLayer { alpha = if (dimmed) 0.6f else 1f }
                .padding(start = ends, end = ends, bottom = hang),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SideName(match, match.home, home = true, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            RowCrest(match, home = true, sharedFrom, moment.homeGoals)
            Spacer(Modifier.width(8.dp))
            Hanging(
                main = {
                    ScoreBugRow(match, belled = false, sharedFrom = sharedFrom, moment = moment, label = null, backdrop = bg)
                },
                below = {
                    val fast = PlTheme.motion.fastEffectsSpec<Float>()
                    androidx.compose.animation.AnimatedContent(
                        targetState = under,
                        contentKey = { it?.first },
                        contentAlignment = Alignment.TopCenter,
                        transitionSpec = {
                            androidx.compose.animation.fadeIn(fast) togetherWith androidx.compose.animation.fadeOut(fast) using
                                androidx.compose.animation.SizeTransform(clip = false)
                        },
                        label = "hanging",
                    ) { u ->
                        when (u?.first) {
                            's' -> Text(u.second, style = PlTheme.typography.labelSmall, color = subLineColor, maxLines = 1, softWrap = false)
                            'l' -> Text(
                                u.second, style = com.plbox.app.ui.theme.PlType.scoreXS,
                                color = if (match.state == MatchState.Live) colors.live else colors.onSurfaceVariant, maxLines = 1, softWrap = false,
                            )
                            'b' -> PlIcon(PlIcons.notificationsActive, null, size = 12.dp, tint = colors.onSurfaceVariant)
                            else -> Box(Modifier.size(1.dp))
                        }
                    }
                },
                centre = true,
            )
            Spacer(Modifier.width(8.dp))
            RowCrest(match, home = false, sharedFrom, moment.awayGoals)
            Spacer(Modifier.width(8.dp))
            SideName(match, match.away, home = false, Modifier.weight(1f), tag = tag)
        }
        if (highlights) {
            PlIcon(
                PlIcons.play, null, size = 18.dp, tint = colors.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp),
            )
        }
        if (trailingBell) {
            // Optimistic: the tap shows at once; the settings flow's value wins again when it lands.
            var on by remember(alertsOn) { mutableStateOf(alertsOn) }
            androidx.compose.material3.IconButton(
                onClick = {
                    haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                    on = !on
                    actions.setMatchAlerts(match, on)
                },
                modifier = Modifier.align(Alignment.CenterEnd).offset(x = 4.dp).size(48.dp),
            ) {
                PlIcon(
                    if (on) com.plbox.app.R.drawable.ic_notifications_active_fill else com.plbox.app.R.drawable.ic_notifications,
                    bellLabel, size = 16.dp, tint = colors.onSurfaceVariant,
                )
            }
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

/** A row crest in its 24 dp slot: 24 dp bare in light; in dark a 19 dp crest on its Circle plate fills the slot. */
@Composable
private fun RowCrest(match: Match, home: Boolean, sharedFrom: String?, celebrate: Int) {
    val dark = PlTheme.colors.isDark
    val club = if (home) match.home.club else match.away.club
    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        ClubCrest(
            club, if (dark) 24.dp / CrestDefaults.CIRCLE_PLATE_SCALE else 24.dp,
            reservePlate = dark, clickable = false, contentDescription = null,
            sharedKey = SharedKeys.matchCrest(match.id, home, sharedFrom),
            celebrate = celebrate,
        )
    }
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
