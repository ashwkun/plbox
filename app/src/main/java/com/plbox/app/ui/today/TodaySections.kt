package com.plbox.app.ui.today

import android.content.Intent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.plbox.app.R
import com.plbox.app.model.Clubs
import com.plbox.app.model.Leader
import com.plbox.app.model.NewsItem
import com.plbox.app.model.NewsKind
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.AutoName
import com.plbox.app.ui.components.BellToggle
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ClubPanel
import com.plbox.app.ui.components.CountUpNumber
import com.plbox.app.ui.components.CrestPlate
import com.plbox.app.ui.components.CutoutSize
import com.plbox.app.ui.components.FormPills
import com.plbox.app.ui.components.LiveDot
import com.plbox.app.ui.components.LowerThirdPlate
import com.plbox.app.ui.components.NewsImage
import com.plbox.app.ui.components.PhotoScrim
import com.plbox.app.ui.components.entrance
import com.plbox.app.ui.components.PodiumSpec
import com.plbox.app.ui.components.plAnimateItem
import com.plbox.app.ui.components.podiumRise
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlayerAvatar
import com.plbox.app.ui.components.PlayerCutout
import com.plbox.app.ui.components.RedCardMark
import com.plbox.app.ui.components.ScoreLineRow
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.nav.LocalAppActions
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.nav.SharedKeys
import com.plbox.app.ui.nav.sharedScoreBug
import com.plbox.app.ui.nav.Tab
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape
import com.plbox.app.ui.theme.rememberReducedMotion

// Shared-element origins (SharedKeys): one per list, so two copies of a crest never share a key.
internal const val FROM_LIVE = "today-live"
internal const val FROM_RESULTS = "today-results"
internal const val FROM_COMING = "today-coming"
internal const val FROM_BIG = "today-big"
internal const val FROM_TABLE = "today-table"
internal const val FROM_BOOT = "today-boot"
internal const val FROM_POTM = "today-potm"
internal const val FROM_NEWS = "today-news"
internal const val FROM_SQUAD = "today-squad"
internal const val FROM_OTHER = "today-other"

/** What the list needs from the screen besides the sections. */
internal class TodayListCallbacks(
    val comingOpen: Boolean,
    val onComingToggle: () -> Unit,
    val onStory: (NewsItem, String) -> Unit,
    /** True until the first content has been on screen once: items fade and rise in, staggered. */
    val entrance: Boolean,
)

private class Counter { var n = 0; fun next() = n++ }

/** Every item: placement and fade on list changes, plus the once-only entrance. Reduced motion: none. */
@Composable
private fun LazyItemScope.itemMotion(index: Int, entrance: Boolean): Modifier {
    val reduced = rememberReducedMotion()
    val base = if (reduced) Modifier else plAnimateItem()
    // The app's one entrance clock (components/Entrance.kt, A13): 16 dp rise on fastSpatial, fade on defaultEffects,
    // 32 ms per item, 6 steps at most, so the first screen is complete about 350 ms after it starts.
    return base.entrance(index, play = entrance)
}

internal fun LazyListScope.todayItems(sections: List<TodaySection>, cb: TodayListCallbacks) {
    val c = Counter()
    sections.forEach { s ->
        when (s) {
            is RailSection -> {
                val i = c.next()
                // 8 dp under the top bar; 4 dp below plus the first card's 8 dp top make the 12 dp card gap.
                item(key = "R", contentType = "rail") { GamesRow(s, itemMotion(i, cb.entrance).padding(top = Space.s, bottom = Space.xs)) }
            }
            is FocusSection -> focusItems(s, cb, c)
            is OtherClubsSection -> otherItems(s, cb, c)
            is TodayMatchesSection -> todayMatchItems(s, cb, c)
            is BigGamesSection -> {
                val i = c.next()
                // Must watch: one card size for all, side by side, a lone card full width.
                item(key = "B", contentType = "big") {
                    Column(itemMotion(i, cb.entrance)) {
                        SectionHeader("Must watch")
                        com.plbox.app.ui.components.BigGameRow(s.items.size) { k, mod ->
                            val b = s.items[k]
                            com.plbox.app.ui.components.BigGameCard(b.match, b.label, b.homeCaption, b.awayCaption, mod, sharedFrom = FROM_BIG)
                        }
                    }
                }
            }
            is LiveSection -> liveItems(s, cb, c)
            is TableSection -> tableItems(s, cb, c)
            is ResultsSection -> resultItems(s, cb, c)
            is ComingSection -> comingItems(s, cb, c)
            is NewsSection -> newsItems(s, cb, c)
            is SquadSection -> squadItems(s, cb, c)
            is AwardSection -> {
                val i = c.next()
                item(key = "P", contentType = "award") {
                    Column(itemMotion(i, cb.entrance)) {
                        SectionHeader(if (s.award.month.monthValue > 0) "Player of the Month" else "Awards")
                        AwardCard(s)
                    }
                }
            }
            is BootSection -> {
                val i = c.next()
                item(key = "G", contentType = "boot") {
                    Column(itemMotion(i, cb.entrance)) {
                        val nav = LocalNavigator.current
                        SectionHeader("Top scorers", onAction = { nav.openStats("goals") })
                        Podium(s.top)
                        s.ours?.let { OursRow(it) }
                    }
                }
            }
            is FooterSection -> {
                item(key = "footer", contentType = "footer") {
                    Text(
                        s.text, style = PlTheme.typography.labelSmall, color = PlTheme.colors.caption, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = Space.sectionAbove, start = Space.screen, end = Space.screen),
                    )
                }
            }
        }
    }
}

// ---- F ----------------------------------------------------------------------------------------------------

private fun LazyListScope.focusItems(s: FocusSection, cb: TodayListCallbacks, c: Counter) {
    s.cards.forEachIndexed { n, card ->
        val i = c.next()
        item(key = "F:${card.match.id}", contentType = "focus-${card.form}") {
            // Each card under its own header ("Next for Man City · Matchweek 14 ›"), which also sets it apart from
            // the games row above (design.md 3.1).
            Column(itemMotion(i, cb.entrance)) {
                FocusHeader(card, top = if (n == 0) Space.m else Space.sectionAbove)
                FocusCard(card)
            }
        }
    }
    if (s.offRows.isNotEmpty()) {
        val i = c.next()
        item(key = "F:off", contentType = "off") {
            Column(itemMotion(i, cb.entrance).padding(horizontal = Space.screen).padding(top = Space.s), verticalArrangement = Arrangement.spacedBy(Space.groupGap)) {
                s.offRows.forEachIndexed { n, text ->
                    Row(
                        Modifier.fillMaxWidth().clip(groupShape(n, s.offRows.size)).background(PlTheme.colors.card).heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlIcon(R.drawable.ic_info, null, size = 18.dp, tint = PlTheme.colors.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Text(text, style = PlTheme.typography.bodyMedium, color = PlTheme.colors.onSurface)
                    }
                }
            }
        }
    }
    if (s.chooseClub) {
        val i = c.next()
        item(key = "F:choose", contentType = "choose") {
            Box(itemMotion(i, cb.entrance).fillMaxWidth().padding(top = Space.m), contentAlignment = Alignment.Center) { ChooseClub() }
        }
    }
}

// ---- O ----------------------------------------------------------------------------------------------------

/** Y: "Today's matches ›" (→ Matches), then every match on today's date as one connected block of colour rows. */
private fun LazyListScope.todayMatchItems(s: TodayMatchesSection, cb: TodayListCallbacks, c: Counter) {
    val h = c.next()
    item(key = "Y:head", contentType = "head") {
        val nav = LocalNavigator.current
        SectionHeader("Today's matches", itemMotion(h, cb.entrance), onAction = { nav.openMatches() })
    }
    s.matches.forEachIndexed { i, m ->
        item(key = "Y:${m.id}", contentType = "match") {
            ScoreLineRow(
                m,
                itemMotion(h, cb.entrance).padding(horizontal = Space.screen).padding(top = if (i == 0) 0.dp else Space.groupGap),
                shape = groupShape(i, s.matches.size),
                sharedFrom = FROM_COMING,
            )
        }
    }
}

private fun LazyListScope.otherItems(s: OtherClubsSection, cb: TodayListCallbacks, c: Counter) {
    // Each other followed club under its own header, in the hero's words ("Next for Fulham", "Latest for Fulham"),
    // its match as the shared colour row; a club with no match left reads "season over".
    s.rows.forEach { row ->
        val i = c.next()
        item(key = "O:${row.club.id}", contentType = "other") {
            val nav = LocalNavigator.current
            val m = row.match
            Column(itemMotion(i, cb.entrance)) {
                val head = when {
                    m == null -> row.club.shortName
                    m.isFinished -> "Latest for ${row.club.shortName}"
                    m.isLive -> "${row.club.shortName} live"
                    else -> "Next for ${row.club.shortName}"
                }
                SectionHeader(head, onAction = { nav.openClub(row.club.id, from = FROM_OTHER) })
                if (m != null) {
                    ScoreLineRow(m, Modifier.padding(horizontal = Space.screen), shape = RoundedCornerShape(Radii.card), sharedFrom = FROM_OTHER)
                } else {
                    Text(
                        "Season over", style = PlTheme.typography.bodyMedium, color = PlTheme.colors.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Space.screen),
                    )
                }
            }
        }
    }
}

// ---- L ----------------------------------------------------------------------------------------------------

private fun LazyListScope.liveItems(s: LiveSection, cb: TodayListCallbacks, c: Counter) {
    val h = c.next()
    item(key = "L:head", contentType = "live-head") {
        LiveHeader(s.rows.count { it.match.isLive }, s.more, itemMotion(h, cb.entrance))
    }
    s.rows.forEachIndexed { n, row ->
        val i = c.next()
        item(key = "L:${row.match.id}", contentType = "row") {
            ScoreLineRow(
                row.match,
                itemMotion(i, cb.entrance).padding(horizontal = Space.screen).padding(top = if (n == 0) 0.dp else Space.groupGap),
                shape = groupShape(n, s.rows.size),
                sharedFrom = FROM_LIVE,
                tag = row.tag,
                subLine = row.subLine ?: com.plbox.app.ui.components.BugText.subLine(row.match),
            )
        }
    }
}

@Composable
private fun LiveHeader(live: Int, more: Int, modifier: Modifier) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(top = Space.sectionAbove, bottom = Space.sectionBelow, start = Space.screen, end = if (more > 0) Space.xs else Space.screen)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Live now", style = PlTheme.typography.titleLarge, color = colors.onSurface, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.width(10.dp))
        // The live-count pill enters and leaves like a status chip (A15: fade + scale-in 0.85 over a fast fade-out)
        // and its count rolls, so KO and FT never hard-swap the header.
        val shown = remember { androidx.compose.animation.core.MutableTransitionState(live > 0) }
        shown.targetState = live > 0
        var last by remember { androidx.compose.runtime.mutableIntStateOf(live) }
        if (live > 0) last = live
        androidx.compose.animation.AnimatedVisibility(
            shown,
            enter = androidx.compose.animation.fadeIn(PlTheme.motion.defaultEffectsSpec()) +
                androidx.compose.animation.scaleIn(PlTheme.motion.fastSpatialSpec(), initialScale = 0.85f),
            exit = androidx.compose.animation.fadeOut(PlTheme.motion.fastEffectsSpec()),
        ) {
            Row(
                Modifier.clip(CircleShape).background(colors.liveContainer).padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiveDot(size = 6.dp)
                Spacer(Modifier.width(6.dp))
                com.plbox.app.ui.components.RollingNumber(last, PlType.scoreXS, color = colors.live)
            }
        }
        Spacer(Modifier.weight(1f))
        if (more > 0) {
            androidx.compose.material3.TextButton(onClick = { nav.openMatches() }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("All live (${live + more})", style = PlTheme.typography.labelLarge, color = colors.primary)
                PlIcon(R.drawable.ic_chevron_right, null, size = 20.dp, tint = colors.primary)
            }
        }
    }
}

// ---- A / T ------------------------------------------------------------------------------------------------

private fun LazyListScope.tableItems(s: TableSection, cb: TodayListCallbacks, c: Counter) {
    val h = c.next()
    item(key = "${s.key}:head", contentType = "head") {
        val nav = LocalNavigator.current
        SectionHeader("Table", itemMotion(h, cb.entrance), onAction = { nav.openTable() })
    }
    // One connected block (design.md 3.1): the leader is the first row, not a separate panel.
    val all = listOfNotNull(s.leader) + s.rows
    val race = s.leader != null
    val top = all.firstOrNull()?.points ?: 0
    val floor = (all.minOfOrNull { it.points } ?: 0) - 3
    all.forEachIndexed { n, row ->
        val i = c.next()
        item(key = "${s.key}:${row.club.id}", contentType = "table-row") {
            RaceRow(row, race, top, floor, groupShape(n, all.size), itemMotion(i, cb.entrance).padding(top = if (n == 0) 0.dp else Space.groupGap))
        }
    }
}

/**
 * One row of A / T in the stat-tile style (design.md 3.1): position, crest, short name with "Leader" / "4 behind"
 * (the title race) or "13 played · GD +3", the ▲▼ move, a live chip while its club plays, then the points large. In
 * the title race a 5 dp bar under the name shows the points (from 3 below the lowest to the leader's): primary for
 * the leader, the club's data colour for a followed club, onSurfaceVariant otherwise. A followed club's row is
 * tinted. Tap opens the club.
 */
@Composable
private fun RaceRow(row: TableRowUi, race: Boolean, top: Int, floor: Int, shape: androidx.compose.ui.graphics.Shape, modifier: Modifier) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val bg = if (row.followed) colors.followTint else colors.card
    Row(
        modifier
            .padding(horizontal = Space.screen)
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .clickable(role = Role.Button, onClickLabel = "Open club") { nav.openClub(row.club.id, from = FROM_TABLE) }
            .testTag("club-row")
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${row.position}", style = PlType.scoreS, color = colors.onSurface, textAlign = TextAlign.Center, modifier = Modifier.width(24.dp))
        Spacer(Modifier.width(8.dp))
        ClubCrest(row.club, 24.dp, clickable = false, sharedKey = SharedKeys.clubCrest(row.club.id, FROM_TABLE))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AutoName(row.club.shortName, Modifier.weight(1f, fill = false), style = PlTheme.typography.titleSmall, min = 13.sp, color = colors.onSurface)
                val sub = if (race) (if (row.points >= top) "Leader" else "${top - row.points} behind") else "${row.played} played · GD ${Format.signed(row.gd)}"
                Text(sub, style = PlTheme.typography.labelMedium, color = colors.caption, maxLines = 1)
                if (row.arrow.isNotEmpty()) Arrow(row.arrow, Modifier)
            }
            row.live?.let { live ->
                Spacer(Modifier.height(4.dp))
                Row(
                    Modifier.clip(CircleShape).background(colors.liveContainer).padding(horizontal = 8.dp, vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LiveDot(size = 5.dp)
                    Spacer(Modifier.width(4.dp))
                    Text(live, style = PlType.score2XS, color = colors.onLiveContainer, maxLines = 1)
                }
            }
            if (race && top > floor) {
                Spacer(Modifier.height(7.dp))
                val fraction = ((row.points - floor).toFloat() / (top - floor)).coerceIn(0.04f, 1f)
                val bar = when {
                    row.points >= top -> colors.primary
                    row.followed -> ClubColors.dataColor(row.club.palette, bg, colors.isDark)
                    else -> colors.onSurfaceVariant.copy(alpha = 0.55f)
                }
                Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(colors.outlineVariant)) {
                    Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(CircleShape).background(bar))
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        com.plbox.app.ui.components.RollingNumber(row.points, PlType.scoreM, color = colors.onSurface)
    }
}

@Composable
private fun Arrow(arrow: String, modifier: Modifier) {
    val colors = PlTheme.colors
    Box(modifier, contentAlignment = Alignment.Center) {
        if (arrow.isNotEmpty()) {
            val up = arrow.startsWith("▲")
            Text(arrow, style = PlType.score2XS, color = if (up) colors.win else colors.loss)
        }
    }
}

// ---- D ----------------------------------------------------------------------------------------------------

private fun LazyListScope.resultItems(s: ResultsSection, cb: TodayListCallbacks, c: Counter) {
    val h = c.next()
    item(key = "D:head", contentType = "head") {
        SectionHeader("Results", itemMotion(h, cb.entrance), subtitle = s.subtitle)
    }
    s.groups.forEachIndexed { g, group ->
        if (s.groups.size > 1 || group.label.isNotEmpty()) {
            val i = c.next()
            item(key = "D:day:${group.date}", contentType = "day") { DayHeader(group.label, itemMotion(i, cb.entrance), first = g == 0) }
        }
        group.rows.forEachIndexed { n, row ->
            val i = c.next()
            item(key = "D:${row.match.id}", contentType = "result") {
                MirrorRow(row, FROM_RESULTS, scorers = true, groupShape(n, group.rows.size), itemMotion(i, cb.entrance).padding(top = if (n == 0) 0.dp else Space.groupGap))
            }
        }
    }
}

@Composable
private fun DayHeader(label: String, modifier: Modifier, first: Boolean) {
    Text(
        label, style = PlTheme.typography.titleSmall, color = PlTheme.colors.onSurfaceVariant,
        modifier = modifier.fillMaxWidth().padding(start = Space.screen, end = Space.screen, top = if (first) 0.dp else Space.l, bottom = Space.s),
    )
}

/**
 * One row for fixtures and results (design.md 3.1): the home club's short name and crest on the
 * left, the away club's crest and name on the right, and in a 64 dp middle column the score (scoreS, the shared
 * score bug) or the kick-off time on a well chip ("18:00", "TBC", "P–P"). With [scorers] (results) a second line
 * carries each side's scorers under its name (bodySmall, wrapping) and, under the score, the 28 dp play button when
 * highlights exist; while live the minute sits there in live red, "Abandoned" when it applies. After FT the loser's
 * name drops to Normal onSurfaceVariant. On card, a followed club's row on followTint with a 3 dp edge bar in its
 * data colour; the rows of a day join into one connected block. Tap → Match centre.
 */
@Composable
private fun MirrorRow(row: MatchRowUi, from: String, scorers: Boolean, shape: androidx.compose.ui.graphics.Shape, modifier: Modifier) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val uri = LocalUriHandler.current
    val settings = LocalSettings.current
    val m = row.match
    val homeFollowed = m.home.club.id in settings.followed
    val awayFollowed = m.away.club.id in settings.followed
    val followed = if (homeFollowed) m.home.club else if (awayFollowed) m.away.club else null
    val bg = if (followed != null) colors.followTint else colors.card
    val edge = followed?.let { ClubColors.dataColor(it.palette, bg, colors.isDark) }
    val score = m.abandonedScore ?: if (m.hasScore) (m.home.score ?: 0) to (m.away.score ?: 0) else null
    val homeLost = m.isFinished && score != null && score.first < score.second
    val awayLost = m.isFinished && score != null && score.second < score.first
    val minute = if (m.isLive) m.clockLabel else null
    val second = (scorers && (row.homeScorers.isNotEmpty() || row.awayScorers.isNotEmpty())) || row.highlights != null || minute != null || m.abandoned
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .padding(horizontal = Space.screen)
            .pressScale(interaction)
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .drawBehind {
                edge?.let {
                    val inset = 10.dp.toPx()
                    drawRoundRect(it, Offset(0f, inset), Size(3.dp.toPx(), size.height - 2 * inset), androidx.compose.ui.geometry.CornerRadius(1.5.dp.toPx()))
                }
            }
            .clickable(interaction, indication = androidx.compose.material3.ripple(), role = Role.Button, onClickLabel = "Open match") { nav.openMatch(m.id, from = from) }
            .testTag("match-row")
            .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                RedCardMark(m.home.redCards)
                if (m.home.redCards > 0) Spacer(Modifier.width(6.dp))
                AutoName(
                    m.home.club.shortName, Modifier.weight(1f, fill = false), style = sideStyle(homeLost), min = 12.sp,
                    color = if (homeLost && !homeFollowed) colors.onSurfaceVariant else colors.onSurface, textAlign = TextAlign.End,
                )
                Spacer(Modifier.width(8.dp))
                ClubCrest(m.home.club, 24.dp, clickable = false, sharedKey = SharedKeys.matchCrest(m.id, true, from))
            }
            Box(Modifier.width(MIDDLE).sharedScoreBug(SharedKeys.scoreBug(m.id, from)), contentAlignment = Alignment.Center) {
                if (score != null) {
                    Text("${score.first}${Format.DASH}${score.second}", style = PlType.scoreS, color = colors.onSurface, maxLines = 1, softWrap = false)
                } else {
                    val t = if (m.state == com.plbox.app.model.MatchState.Postponed) "P${Format.DASH}P" else fixtureStatus(m)
                    Text(
                        t, style = PlType.scoreXS, color = colors.onSurface, maxLines = 1, softWrap = false,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(colors.well).padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                ClubCrest(m.away.club, 24.dp, clickable = false, sharedKey = SharedKeys.matchCrest(m.id, false, from))
                Spacer(Modifier.width(8.dp))
                AutoName(
                    m.away.club.shortName, Modifier.weight(1f, fill = false), style = sideStyle(awayLost), min = 12.sp,
                    color = if (awayLost && !awayFollowed) colors.onSurfaceVariant else colors.onSurface, textAlign = TextAlign.Start,
                )
                if (m.away.redCards > 0) Spacer(Modifier.width(6.dp))
                RedCardMark(m.away.redCards)
            }
        }
        if (second) {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Top) {
                // Under each name: the crest and its gap (24 + 8) are left out, so the scorers line up with the name.
                Text(
                    if (scorers) row.homeScorers.joinToString(", ") else "", style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    textAlign = TextAlign.End, modifier = Modifier.weight(1f).padding(end = 32.dp).testTag("result-scorers"),
                )
                Box(Modifier.width(MIDDLE), contentAlignment = Alignment.TopCenter) {
                    when {
                        row.highlights != null -> {
                            val playInteraction = remember { MutableInteractionSource() }
                            Box(
                                Modifier
                                    .size(28.dp)
                                    .pressScale(playInteraction)
                                    .clip(CircleShape)
                                    .background(colors.well)
                                    .clickable(playInteraction, indication = androidx.compose.material3.ripple(), role = Role.Button, onClickLabel = "Watch highlights") {
                                        runCatching { uri.openUri(row.highlights) }
                                    },
                                contentAlignment = Alignment.Center,
                            ) { PlIcon(R.drawable.ic_play_arrow, "Highlights", size = 18.dp, tint = colors.onSurfaceVariant) }
                        }
                        minute != null -> Text(minute, style = PlTheme.typography.labelMedium, color = colors.live, maxLines = 1)
                        m.abandoned -> Text("Abandoned", style = PlTheme.typography.labelSmall, color = colors.caption, maxLines = 1)
                    }
                }
                Text(
                    if (scorers) row.awayScorers.joinToString(", ") else "", style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Start, modifier = Modifier.weight(1f).padding(start = 32.dp).testTag("result-scorers"),
                )
            }
        }
    }
}

/** A side's name: bodyLarge Medium, Normal once it has lost. */
@Composable
private fun sideStyle(lost: Boolean) = PlTheme.typography.bodyLarge.copy(fontWeight = if (lost) FontWeight.Normal else FontWeight.Medium)

private val MIDDLE = 64.dp

// ---- C ----------------------------------------------------------------------------------------------------

private fun LazyListScope.comingItems(s: ComingSection, cb: TodayListCallbacks, c: Counter) {
    val h = c.next()
    item(key = "C:head", contentType = "head") {
        val nav = LocalNavigator.current
        SectionHeader(s.title, itemMotion(h, cb.entrance), action = if (s.matchweek != null) "All" else null, onAction = { nav.openMatches(s.matchweek) })
    }
    s.big?.let { big ->
        val i = c.next()
        item(key = "C:big:${big.match.id}", contentType = "big") { BigGameCard(big, itemMotion(i, cb.entrance)) }
    }
    gridGroups(s.groups, "C", cb, c, first = s.big == null)
    if (s.collapsedLabel != null && s.collapsed.isNotEmpty()) {
        val i = c.next()
        item(key = "C:more", contentType = "expander") {
            Expander(s.collapsedLabel, cb.comingOpen, cb.onComingToggle, itemMotion(i, cb.entrance).padding(top = if (s.groups.isEmpty() && s.big == null) 0.dp else Space.l))
        }
        if (cb.comingOpen) gridGroups(s.collapsed, "C+", cb, c, first = true)
    }
}

/**
 * Each day of the Matchweek section: its header, then its matches as [MirrorRow]s in kick-off order,
 * one connected block per day.
 */
private fun LazyListScope.gridGroups(groups: List<DayGroup>, prefix: String, cb: TodayListCallbacks, c: Counter, first: Boolean) {
    groups.forEachIndexed { g, group ->
        val i = c.next()
        item(key = "$prefix:day:${group.date}", contentType = "day") {
            DayHeader(group.label, itemMotion(i, cb.entrance), first = first && g == 0)
        }
        val rows = group.rows.sortedWith(compareBy({ it.match.kickoff }, { it.match.home.club.shortName }))
        rows.forEachIndexed { n, row ->
            val j = c.next()
            item(key = "$prefix:${row.match.id}", contentType = "row") {
                MirrorRow(row, FROM_COMING, scorers = false, groupShape(n, rows.size), itemMotion(j, cb.entrance).padding(top = if (n == 0) 0.dp else Space.groupGap))
            }
        }
    }
}

@Composable
private fun Expander(label: String, open: Boolean, onToggle: () -> Unit, modifier: Modifier) {
    val colors = PlTheme.colors
    val rotation by animateFloatAsState(if (open) 180f else 0f, PlTheme.motion.defaultSpatialSpec(), label = "chevron")
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .padding(horizontal = Space.screen)
            .pressScale(interaction)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.groupOuter))
            .background(colors.chip)
            .clickable(interaction, indication = androidx.compose.material3.ripple(), role = Role.Button, onClickLabel = if (open) "Collapse" else "Expand", onClick = onToggle)
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlIcon(R.drawable.ic_today, null, size = 20.dp, tint = colors.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(label, style = PlTheme.typography.titleSmall, color = colors.onSurface, modifier = Modifier.weight(1f))
        PlIcon(R.drawable.ic_expand_more, null, size = 24.dp, tint = colors.onSurfaceVariant, modifier = Modifier.graphicsLayer { rotationZ = rotation })
    }
}

/**
 * BigGameCard (design.md 3.1) in the pre-match card's form: an ink strip (32/32/8/8) with "Must watch · 8th v 1st"
 * in volt over "Sun 7 Dec · 22:00" and the bell; under it the two clubs' panels (ClubColors.panels), 4 dp apart, each
 * with the crest, the short name, "8th · 19 pts" and the last five. Tap → Match centre.
 */
@Composable
private fun BigGameCard(big: BigGameUi, modifier: Modifier) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val settings = LocalSettings.current
    val actions = LocalAppActions.current
    val m = big.match
    val interaction = remember { MutableInteractionSource() }
    val (hFill, aFill) = remember(m.home.club.id, m.away.club.id) { ClubColors.panels(m.home.club, m.away.club) }
    Column(
        modifier
            .padding(horizontal = Space.screen)
            .pressScale(interaction)
            .fillMaxWidth()
            .clickable(interaction, indication = null, role = Role.Button, onClickLabel = "Open match") { nav.openMatch(m.id, from = FROM_BIG) }
            .testTag("match-row"),
    ) {
        com.plbox.app.ui.components.InkPanel(Modifier.fillMaxWidth(), shape = RoundedCornerShape(32.dp, 32.dp, 8.dp, 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Must watch · ${Format.ordinal(big.homePosition)} v ${Format.ordinal(big.awayPosition)}",
                        style = PlTheme.typography.labelMedium, color = colors.volt, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${Format.shortDate(m.kickoff)} · ${com.plbox.app.ui.components.BugText.time(m)}",
                        style = PlTheme.typography.titleMedium, color = colors.onInk, maxLines = 1,
                    )
                }
                BellToggle(settings.alertsOn(m), onToggle = { actions.setMatchAlerts(m, it) }, size = 48.dp)
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            BigPanel(m.id, true, m.home.club, hFill, big.homePosition, big.homePoints, big.homeForm, Modifier.weight(1f).fillMaxHeight())
            BigPanel(m.id, false, m.away.club, aFill, big.awayPosition, big.awayPoints, big.awayForm, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun BigPanel(
    matchId: String, home: Boolean, club: com.plbox.app.model.Club, fill: Color, position: Int, points: Int,
    form: List<com.plbox.app.model.Result>, modifier: Modifier,
) {
    val shape = RoundedCornerShape(8.dp, 8.dp, if (home) 32.dp else 8.dp, if (home) 8.dp else 32.dp)
    com.plbox.app.ui.components.ClubPanel(club.palette, modifier, shape = shape, fill = fill, stripes = false) {
        val ink = androidx.compose.material3.LocalContentColor.current
        Column(
            Modifier.fillMaxWidth().padding(14.dp),
            horizontalAlignment = if (home) Alignment.Start else Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ClubCrest(club, 32.dp, clickable = false, sharedKey = SharedKeys.matchCrest(matchId, home, FROM_BIG))
            AutoName(club.shortName, style = PlTheme.typography.titleMedium, min = 14.sp, color = ink, textAlign = if (home) TextAlign.Start else TextAlign.End)
            Text("${Format.ordinal(position)} · $points pts", style = PlTheme.typography.labelMedium, color = ink.copy(alpha = 0.92f))
            if (form.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                FormPills(form.takeLast(5), size = 16.dp)
            }
        }
    }
}

// ---- N / M ------------------------------------------------------------------------------------------------

private fun LazyListScope.newsItems(s: NewsSection, cb: TodayListCallbacks, c: Counter) {
    val h = c.next()
    item(key = "${s.key}:head", contentType = "head") {
        val nav = LocalNavigator.current
        SectionHeader("News", itemMotion(h, cb.entrance), onAction = { nav.openNews() })
    }
    val hero = s.key == "N" && s.items.firstOrNull()?.image != null
    s.items.forEachIndexed { n, news ->
        val i = c.next()
        val from = "$FROM_NEWS-${s.key}"
        if (n == 0 && hero) {
            item(key = "${s.key}:${news.id}", contentType = "news-hero") {
                NewsHero(news, from, itemMotion(i, cb.entrance)) { cb.onStory(news, from) }
            }
        } else {
            val k = if (hero) n - 1 else n
            val count = if (hero) s.items.size - 1 else s.items.size
            item(key = "${s.key}:${news.id}", contentType = "news-row") {
                NewsRow(
                    news, from, groupShape(k, count),
                    itemMotion(i, cb.entrance).padding(top = if (n == 0) 0.dp else if (k == 0) Space.cardGap else Space.groupGap),
                    matches = s.matches,
                ) { cb.onStory(news, from) }
            }
        }
    }
}

private fun meta(n: NewsItem): String = buildList {
    if (n.kind == NewsKind.Video) add(n.durationSeconds?.let { "Video · %d:%02d".format(it / 60, it % 60) } ?: "Video")
    add(Format.ago(n.published))
}.joinToString(" · ")

@Composable
private fun NewsHero(n: NewsItem, from: String, modifier: Modifier, onClick: () -> Unit) {
    val colors = PlTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val base = modifier
        .padding(horizontal = Space.screen)
        .pressScale(interaction)
        .fillMaxWidth()
        .clip(RoundedCornerShape(Radii.card))
        .clickable(interaction, indication = androidx.compose.material3.ripple(), role = Role.Button, onClick = onClick)
    if (n.kind == NewsKind.Video) {
        // A video still carries its own lettering: nothing is written on it; the title goes below on the card (A9).
        Column(base.background(colors.card)) {
            Box {
                NewsImage(n.image, Modifier.fillMaxWidth(), aspect = 16f / 9f, sharedKey = SharedKeys.newsPhoto(n.id, from), requestWidth = 960)
                Box(Modifier.align(Alignment.Center).size(44.dp).clip(CircleShape).background(colors.ink), contentAlignment = Alignment.Center) {
                    PlIcon(R.drawable.ic_play_arrow, "Video", size = 24.dp, tint = colors.volt)
                }
            }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(n.title, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(meta(n), style = PlTheme.typography.labelSmall, color = colors.caption)
            }
        }
        return
    }
    Box(base) {
        NewsImage(n.image, Modifier.fillMaxWidth(), aspect = 16f / 10f, sharedKey = SharedKeys.newsPhoto(n.id, from), requestWidth = 960)
        PhotoScrim(Modifier.matchParentSize())
        Column(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
            Text(n.title, style = PlTheme.typography.titleLarge, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Text(meta(n), style = PlTheme.typography.labelMedium, color = colors.onInkVariant)
        }
    }
}

@Composable
private fun NewsRow(
    n: NewsItem, from: String, shape: androidx.compose.ui.graphics.Shape, modifier: Modifier, matches: Map<String, com.plbox.app.model.Match> = emptyMap(), onClick: () -> Unit,
) {
    val colors = PlTheme.colors
    Row(
        modifier
            .padding(horizontal = Space.screen)
            .fillMaxWidth()
            .clip(shape)
            .background(colors.card)
            .clickable(role = Role.Button, onClick = onClick)
            // Items without a photo use the compact row with a fallback tile (A7).
            .heightIn(min = if (n.image != null) 108.dp else 88.dp)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(n.title, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Text(meta(n), style = PlTheme.typography.labelSmall, color = colors.caption)
        }
        if (n.image == null) {
            com.plbox.app.ui.components.NewsArtFallback(
                n.matchIds, n.clubIds, { id -> matches[id] }, Modifier.size(96.dp, 64.dp), aspect = 96f / 64f, shape = RoundedCornerShape(Radii.thumbnail),
            )
        }
        if (n.image != null) {
            Box(Modifier.width(112.dp)) {
                NewsImage(
                    n.image, Modifier.width(112.dp), aspect = 112f / 84f, shape = RoundedCornerShape(Radii.thumbnail), sharedKey = SharedKeys.newsPhoto(n.id, from), requestWidth = 320,
                    // Video and highlights stills carry baked-in lettering: letterbox, never crop (A7).
                    fit = n.kind == NewsKind.Video || n.title.startsWith("Highlights"),
                )
                if (n.kind == NewsKind.Video) {
                    Box(Modifier.align(Alignment.Center).size(32.dp).clip(CircleShape).background(colors.ink), contentAlignment = Alignment.Center) {
                        PlIcon(R.drawable.ic_play_arrow, "Video", size = 20.dp, tint = colors.volt)
                    }
                }
            }
        }
    }
}

/** The story sheet (design.md 3.9): photo, title, date, summary, link and share. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TodayStorySheet(n: NewsItem, onDismiss: () -> Unit) {
    val colors = PlTheme.colors
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = colors.surface) {
        Column(Modifier.padding(horizontal = Space.screen).padding(bottom = Space.xxl)) {
            Box {
                NewsImage(n.image, Modifier.fillMaxWidth(), shape = RoundedCornerShape(Radii.card), requestWidth = 960)
                if (n.kind == NewsKind.Video) {
                    Box(Modifier.align(Alignment.Center).size(56.dp).clip(CircleShape).background(colors.volt), contentAlignment = Alignment.Center) {
                        PlIcon(R.drawable.ic_play_arrow, "Video", size = 32.dp, tint = colors.onVolt)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(n.title, style = PlTheme.typography.headlineSmall, color = colors.onSurface)
            Spacer(Modifier.height(6.dp))
            Text(meta(n), style = PlTheme.typography.labelMedium, color = colors.caption)
            n.summary?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, style = PlTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (n.url.isNotBlank()) {
                    Button(
                        onClick = { runCatching { uri.openUri(n.url) } },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.volt, contentColor = colors.onVolt),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        PlIcon(R.drawable.ic_open_in_new, null, size = 18.dp, tint = colors.onVolt)
                        Spacer(Modifier.width(8.dp))
                        Text(if (n.kind == NewsKind.Video) "Watch on premierleague.com" else "Open on premierleague.com")
                    }
                    Spacer(Modifier.width(12.dp))
                }
                OutlinedIconButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, listOf(n.title, n.url).filter { it.isNotBlank() }.joinToString("\n"))
                    runCatching { context.startActivity(Intent.createChooser(send, null)) }
                }, modifier = Modifier.size(48.dp)) {
                    PlIcon(R.drawable.ic_share, "Share", size = 20.dp, tint = colors.onSurface)
                }
            }
        }
    }
}

// ---- W ----------------------------------------------------------------------------------------------------

private fun LazyListScope.squadItems(s: SquadSection, cb: TodayListCallbacks, c: Counter) {
    val h = c.next()
    item(key = "W:head", contentType = "head") {
        SectionHeader("Squad watch", itemMotion(h, cb.entrance), subtitle = s.club.shortName)
    }
    if (s.rows.isEmpty()) {
        val i = c.next()
        item(key = "W:none", contentType = "squad-none") {
            val colors = PlTheme.colors
            Row(
                itemMotion(i, cb.entrance).padding(horizontal = Space.screen).fillMaxWidth().clip(RoundedCornerShape(Radii.groupOuter)).background(colors.card).heightIn(min = 56.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlIcon(R.drawable.ic_check, null, size = 20.dp, tint = colors.win)
                Spacer(Modifier.width(12.dp))
                Text("Full squad available", style = PlTheme.typography.titleSmall, color = colors.onSurface)
            }
        }
        return
    }
    s.rows.forEachIndexed { n, row ->
        val i = c.next()
        item(key = "W:${row.playerId}", contentType = "squad") {
            SquadLine(row, s.club, groupShape(n, s.rows.size), itemMotion(i, cb.entrance).padding(top = if (n == 0) 0.dp else Space.groupGap))
        }
    }
}

@Composable
private fun SquadLine(row: SquadRow, club: com.plbox.app.model.Club, shape: androidx.compose.ui.graphics.Shape, modifier: Modifier) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val tone = when {
        row.group.startsWith("Suspended") || row.group.startsWith("Out") -> colors.loss
        row.group.startsWith("Doubtful") || row.group.startsWith("One booking") -> colors.draw
        else -> colors.win
    }
    Row(
        modifier
            .padding(horizontal = Space.screen)
            .fillMaxWidth()
            .clip(shape)
            .background(colors.card)
            .clickable(role = Role.Button) { nav.openPlayer(row.playerId, from = FROM_SQUAD) }
            .testTag("player-row")
            .heightIn(min = 64.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerAvatar(row.playerId, 40.dp, club.palette, clickable = false, sharedFrom = FROM_SQUAD, clubId = club.id)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(row.name, style = PlTheme.typography.titleSmall, color = colors.onSurface, modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(8.dp))
                Text(
                    row.group, style = PlTheme.typography.labelSmall, color = tone, maxLines = 1,
                    modifier = Modifier.clip(CircleShape).background(tone.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            if (row.detail.isNotBlank()) Text(row.detail, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            row.updated?.let { Text(it, style = PlTheme.typography.labelSmall, color = colors.caption) }
        }
    }
}

// ---- P ----------------------------------------------------------------------------------------------------

/** AwardCard (design.md 3.1 §7): club field, Clover badge, month, name, club, XL cut-out, manager strip. */
@Composable
private fun AwardCard(s: AwardSection) {
    val nav = LocalNavigator.current
    val a = s.award
    val club = a.clubId?.let { Clubs.get(it) }
    val palette = club?.palette ?: Clubs.FALLBACK
    val interaction = remember { MutableInteractionSource() }
    ClubPanel(
        palette,
        Modifier
            .padding(horizontal = Space.screen)
            .pressScale(interaction)
            .fillMaxWidth()
            .clickable(interaction, indication = androidx.compose.material3.ripple(), role = Role.Button) { nav.openPlayer(a.personId, from = FROM_POTM) }
            .testTag("player-row"),
        shape = RoundedCornerShape(Radii.card),
    ) {
        val on = androidx.compose.material3.LocalContentColor.current
        Column {
            Box(Modifier.fillMaxWidth().heightIn(min = 156.dp)) {
                PlayerCutout(
                    a.personId, CutoutSize.XL, Modifier.align(Alignment.BottomEnd).padding(end = 12.dp),
                    name = a.name, clickable = false, sharedFrom = FROM_POTM, clubId = a.clubId,
                )
                Column(Modifier.padding(20.dp).fillMaxWidth(0.64f)) {
                    Box(Modifier.size(40.dp).clip(PlTheme.shapes.award).background(PlTheme.colors.volt), contentAlignment = Alignment.Center) {
                        PlIcon(R.drawable.ic_emoji_events, null, size = 22.dp, tint = PlTheme.colors.onVolt)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Player of the Month · ${Format.month(a.month)}", style = PlTheme.typography.labelMedium, color = on.copy(alpha = 0.8f))
                    AutoName(Format.full(a.name), style = PlTheme.typography.titleLarge, min = 18.sp, maxLines = 2, color = on)
                    if (club != null) {
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ClubCrest(club, 20.dp, plate = CrestPlate.Club, clickable = false)
                            Spacer(Modifier.width(6.dp))
                            Text(club.shortName, style = PlTheme.typography.labelLarge, color = on)
                        }
                    }
                }
            }
            s.manager?.let { mgr ->
                val mClub = mgr.clubId?.let { Clubs.get(it) }
                Row(
                    Modifier.fillMaxWidth().height(40.dp).background(Color.Black.copy(alpha = 0.15f)).padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    mClub?.let { ClubCrest(it, 20.dp, plate = CrestPlate.Club, clickable = false); Spacer(Modifier.width(8.dp)) }
                    Text(
                        listOfNotNull("Manager", Format.full(mgr.name), mClub?.shortName).joinToString(" · "),
                        style = PlTheme.typography.labelLarge, color = on, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

// ---- G ----------------------------------------------------------------------------------------------------

/**
 * Podium (design.md 4.3): three club panels 2-1-3, bottom-aligned, on the Stats podium's geometry and rise
 * ([PodiumSpec], [podiumRise]: one spec for both, A13), sharing the width out by weight.
 */
@Composable
private fun Podium(top: List<Leader>) {
    if (top.isEmpty()) return
    Row(
        Modifier.padding(horizontal = Space.screen).fillMaxWidth().height(PodiumSpec.heights[0]),
        horizontalArrangement = Arrangement.spacedBy(PodiumSpec.gap),
        verticalAlignment = Alignment.Bottom,
    ) {
        for (place in PodiumSpec.order) {
            val l = top.getOrNull(place) ?: continue
            PodiumPanel(l, place, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PodiumPanel(l: Leader, place: Int, modifier: Modifier) {
    val nav = LocalNavigator.current
    val colors = PlTheme.colors
    val club = l.player.clubId?.let { Clubs.get(it) }
    val first = place == 0
    ClubPanel(
        club?.palette ?: Clubs.FALLBACK,
        modifier
            .height(PodiumSpec.heights[place])
            .podiumRise(place)
            .clickable(role = Role.Button, onClickLabel = "Open player") { nav.openPlayer(l.player.id, from = FROM_BOOT) }
            .testTag("player-row"),
        shape = RoundedCornerShape(Radii.groupOuter),
    ) {
        val on = androidx.compose.material3.LocalContentColor.current
        PlayerCutout(
            l.player.id, if (first) CutoutSize.XL else CutoutSize.L, Modifier.align(Alignment.BottomCenter),
            name = l.player.name, shirt = l.player.shirt, clickable = false, sharedFrom = FROM_BOOT, clubId = l.player.clubId,
        )
        Box(
            Modifier.align(Alignment.TopStart).padding(8.dp).size(if (first) 32.dp else 28.dp)
                .clip(if (first) PlTheme.shapes.numberOne else CircleShape)
                .background(if (first) colors.volt else Color.White),
            contentAlignment = Alignment.Center,
        ) { Text("${l.rank}", style = PlType.scoreXS, color = if (first) colors.onVolt else Color(0xFF111111)) }
        Column(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 10.dp), horizontalAlignment = Alignment.End) {
            CountUpNumber(l.value, if (first) PlType.scoreXL else PlType.scoreL, color = on)
            Text("goals", style = PlTheme.typography.labelSmall, color = on.copy(alpha = 0.8f))
        }
        LowerThirdPlate(
            l.player.name.surname, ring = Color((club?.palette ?: Clubs.FALLBACK).ring),
            modifier = Modifier.align(Alignment.BottomCenter).padding(start = 6.dp, end = 6.dp, bottom = 8.dp),
        )
    }
}

/** The main club's best scorer when outside the top 3: "Marmoush · 9 · 6th". */
@Composable
private fun OursRow(l: Leader) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val club = l.player.clubId?.let { Clubs.get(it) }
    Row(
        Modifier
            .padding(horizontal = Space.screen)
            .padding(top = Space.s)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.groupOuter))
            .background(colors.followTint)
            .clickable(role = Role.Button) { nav.openPlayer(l.player.id, from = FROM_BOOT) }
            .testTag("player-row")
            .heightIn(min = 56.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(Format.ordinal(l.rank), style = PlType.scoreXS, color = colors.onSurfaceVariant, modifier = Modifier.width(40.dp), textAlign = TextAlign.Center)
        PlayerAvatar(l.player.id, 40.dp, club?.palette, clickable = false, sharedFrom = FROM_BOOT, clubId = l.player.clubId)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(l.player.name.surname, style = PlTheme.typography.titleSmall, color = colors.onSurface)
            club?.let { Text(it.shortName, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
        }
        CountUpNumber(l.value, PlType.scoreM, color = colors.onSurface)
        Spacer(Modifier.width(6.dp))
        Text("goals", style = PlTheme.typography.labelSmall, color = colors.caption)
    }
}
