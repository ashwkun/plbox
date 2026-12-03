package com.plbox.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
 * ScoreLineRow (design.md 4.2, D13): a 64 dp match row with the [ScoreBugRow] centred —
 * `name | 8 | crest 24 | 8 | bug 72 | 8 | crest 24 | 8 | name` inside 12 dp padding (356 of 380 dp).
 *
 * - Names in titleSmall autosize 15 → 13 (home right-aligned, away left-aligned); after FT the winner stays
 *   SemiBold and the loser drops to Medium at 70 %.
 * - A red-card glyph (8 × 11) hangs under a name when that side has red cards.
 * - A 12 dp bell hangs under the bug when the match is belled (pre-match).
 * - A followed club tints the row followTint with a 3 dp data-colour bar on that side's outer edge.
 * - Tap → Match centre; long-press → "Alert me for this match" / "Stop alerts for this match", "Open match".
 * - [shared]: crests and bug become shared elements to the match header (only one row per match per screen).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ScoreLineRow(
    match: Match,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(Radii.groupInner),
    container: Color = PlTheme.colors.card,
    shared: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val actions = LocalAppActions.current
    val settings = LocalSettings.current
    val haptics = LocalHapticFeedback.current
    val homeFollowed = match.home.club.id in settings.followed
    val awayFollowed = match.away.club.id in settings.followed
    val belled = match.id in settings.belled
    val followed = homeFollowed || awayFollowed
    val bg = if (followed) colors.followTint else container
    val edge = 3.dp
    val homeEdge = if (homeFollowed) ClubColors.dataColor(match.home.club.palette, bg, colors.isDark) else null
    val awayEdge = if (awayFollowed) ClubColors.dataColor(match.away.club.palette, bg, colors.isDark) else null
    var menu by remember { mutableStateOf(false) }
    val open = onClick ?: { nav.openMatch(match.id) }
    val bellLabel = if (belled) "Stop alerts for this match" else "Alert me for this match"
    val moment = rememberGoalMoment(match)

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
                contentDescription = BugText.spoken(match) + if (followed) ", followed club" else ""
                onClick("Open match") { open(); true }
                customActions = listOf(CustomAccessibilityAction(bellLabel) { actions.toggleBell(match.id); true })
            },
    ) {
        // The bug's minute / HT label, the bell and red-card marks hang below the line without taking height,
        // so the line keeps names, crests and bug on one centre. Lift the line by what hangs, so line + label
        // sit centred in the 64 dp row together instead of the label falling off the bottom.
        val hang = when {
            BugText.label(match) != null -> HANG_LABEL
            belled && match.state == MatchState.Scheduled -> HANG_BELL
            match.home.redCards > 0 || match.away.redCards > 0 -> HANG_CARD
            else -> 0.dp
        }
        Row(
            Modifier.fillMaxWidth().height(64.dp).padding(start = 12.dp, end = 12.dp, bottom = hang),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SideName(match, match.home, home = true, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            ClubCrest(
                match.home.club, 24.dp, clickable = false, contentDescription = null,
                sharedKey = if (shared) SharedKeys.matchCrest(match.id, true) else null,
                celebrate = moment.homeGoals,
            )
            Spacer(Modifier.width(8.dp))
            ScoreBugRow(match, belled = belled, shared = shared, moment = moment)
            Spacer(Modifier.width(8.dp))
            ClubCrest(
                match.away.club, 24.dp, clickable = false, contentDescription = null,
                sharedKey = if (shared) SharedKeys.matchCrest(match.id, false) else null,
                celebrate = moment.awayGoals,
            )
            Spacer(Modifier.width(8.dp))
            SideName(match, match.away, home = false, Modifier.weight(1f))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(bellLabel) },
                leadingIcon = { PlIcon(if (belled) PlIcons.notificationsOff else PlIcons.notifications, null, size = 20.dp) },
                onClick = { menu = false; actions.toggleBell(match.id) },
            )
            DropdownMenuItem(
                text = { Text("Open match") },
                leadingIcon = { PlIcon(PlIcons.openInNew, null, size = 20.dp) },
                onClick = { menu = false; open() },
            )
        }
    }
}

/** Gap (3) + scoreXS line (15), gap + 12 dp bell, gap + 11 dp card: how far each hanging part reaches below. */
private val HANG_LABEL = 18.dp
private val HANG_BELL = 15.dp
private val HANG_CARD = 14.dp

@Composable
private fun SideName(match: Match, side: Side, home: Boolean, modifier: Modifier) {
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
                color = if (lost) colors.onSurface.copy(alpha = 0.7f) else colors.onSurface,
                fontWeight = if (lost) FontWeight.Medium else FontWeight.SemiBold,
                textAlign = if (home) TextAlign.End else TextAlign.Start,
            )
        },
        below = if (side.redCards > 0) ({ RedCardMark(side.redCards) }) else null,
    )
}

/**
 * Lays out [main] at full width and hangs [below] 3 dp under it without counting its height, so the row can
 * centre [main] (names) on the score bug. [alignEnd] right-aligns [below].
 */
@Composable
internal fun Hanging(
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false,
    main: @Composable () -> Unit,
    below: (@Composable () -> Unit)? = null,
) {
    Layout(modifier = modifier, content = { main(); below?.invoke() }) { measurables, constraints ->
        val m = measurables[0].measure(constraints)
        val b = measurables.getOrNull(1)?.measure(Constraints())
        val gap = 3.dp.roundToPx()
        layout(m.width, m.height) {
            m.place(0, 0)
            b?.place(if (alignEnd) m.width - b.width else 0, m.height + gap)
        }
    }
}
