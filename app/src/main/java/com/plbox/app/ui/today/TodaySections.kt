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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlayerAvatar
import com.plbox.app.ui.components.PlayerCutout
import com.plbox.app.ui.components.RedCardMark
import com.plbox.app.ui.components.ScoreLineRow
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.components.rememberReveal
import com.plbox.app.ui.nav.LocalAppActions
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.nav.SharedKeys
import com.plbox.app.ui.nav.Tab
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlMotion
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
    val base = if (reduced) Modifier else Modifier.animateItem(
        fadeInSpec = PlTheme.motion.defaultEffectsSpec(),
        placementSpec = PlTheme.motion.defaultSpatialSpec(),
        fadeOutSpec = PlTheme.motion.fastEffectsSpec(),
    )
    if (!entrance || reduced || index > 8) return base
    val p by rememberReveal(delayMs = index * 45, key = "today-entrance")
    val rise = with(androidx.compose.ui.platform.LocalDensity.current) { 24.dp.toPx() }
    return base.graphicsLayer {
        alpha = p
        translationY = (1f - p) * rise
    }
}

internal fun LazyListScope.todayItems(sections: List<TodaySection>, cb: TodayListCallbacks) {
    val c = Counter()
    sections.forEach { s ->
        when (s) {
            is FocusSection -> focusItems(s, cb, c)
            is OtherClubsSection -> otherItems(s, cb, c)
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
                        SectionHeader("Golden Boot", action = "Stats", onAction = { nav.openStats("goals") })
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
            FocusCard(card, itemMotion(i, cb.entrance).padding(top = if (n == 0) Space.s else Space.cardGap))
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

private fun LazyListScope.otherItems(s: OtherClubsSection, cb: TodayListCallbacks, c: Counter) {
    s.rows.forEachIndexed { n, row ->
        val i = c.next()
        item(key = "O:${row.club.id}", contentType = "other") {
            val nav = LocalNavigator.current
            val colors = PlTheme.colors
            Row(
                itemMotion(i, cb.entrance)
                    .padding(horizontal = Space.screen)
                    .padding(top = if (n == 0) Space.cardGap else Space.groupGap)
                    .fillMaxWidth()
                    .clip(groupShape(n, s.rows.size))
                    .background(colors.card)
                    .clickable(role = Role.Button) { if (row.matchId != null) nav.openMatch(row.matchId, from = FROM_OTHER) else nav.openClub(row.club.id, from = FROM_OTHER) }
                    .testTag(if (row.matchId != null) "match-row" else "club-row")
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ClubCrest(row.club, 28.dp, clickable = false, sharedKey = SharedKeys.clubCrest(row.club.id, FROM_OTHER).takeIf { row.matchId == null })
                Spacer(Modifier.width(12.dp))
                Text(row.text, style = PlTheme.typography.bodyMedium, color = colors.onSurface, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                PlIcon(R.drawable.ic_chevron_right, null, size = 20.dp, tint = colors.onSurfaceVariant)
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
        if (live > 0) {
            Row(
                Modifier.clip(CircleShape).background(colors.liveContainer).padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiveDot(size = 6.dp)
                Spacer(Modifier.width(6.dp))
                Text("$live", style = PlType.scoreXS, color = colors.live)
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
    item(key = "${s.key}:head", contentType = "table-head") {
        val nav = LocalNavigator.current
        Column(itemMotion(h, cb.entrance)) {
            SectionHeader(s.title, subtitle = s.caption, action = "Table", onAction = { nav.openTable() })
            s.leader?.let { LeaderRow(it) }
            TableColumns(Modifier.padding(top = if (s.leader != null) Space.s else 0.dp))
        }
    }
    s.rows.forEachIndexed { n, row ->
        val i = c.next()
        item(key = "${s.key}:${row.club.id}", contentType = "table-row") {
            TableLine(row, groupShape(n, s.rows.size), itemMotion(i, cb.entrance).padding(top = if (n == 0) 0.dp else Space.groupGap))
        }
    }
}

private val PosW = 26.dp
private val ArrowW = 26.dp
private val PW = 24.dp
private val GdW = 34.dp
private val PtsW = 34.dp
private val FormW = 76.dp

@Composable
private fun TableColumns(modifier: Modifier) {
    val colors = PlTheme.colors
    val style = PlTheme.typography.labelSmall
    Row(modifier.fillMaxWidth().padding(horizontal = Space.screen + 12.dp).padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        Text("P", style = style, color = colors.caption, modifier = Modifier.width(PW), textAlign = TextAlign.End)
        Text("GD", style = style, color = colors.caption, modifier = Modifier.width(GdW), textAlign = TextAlign.End)
        Text("Pts", style = style, color = colors.caption, modifier = Modifier.width(PtsW), textAlign = TextAlign.End)
    }
}

@Composable
private fun TableLine(row: TableRowUi, shape: androidx.compose.ui.graphics.Shape, modifier: Modifier) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val bg = if (row.followed) colors.followTint else colors.card
    val edge = if (row.followed) ClubColors.dataColor(row.club.palette, bg, colors.isDark) else null
    Row(
        modifier
            .padding(horizontal = Space.screen)
            .fillMaxWidth()
            .height(52.dp)
            .clip(shape)
            .background(bg)
            .drawBehind { edge?.let { drawRect(it, Offset.Zero, Size(3.dp.toPx(), size.height)) } }
            .clickable(role = Role.Button, onClickLabel = "Open club") { nav.openClub(row.club.id, from = FROM_TABLE) }
            .testTag("club-row")
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${row.position}", style = PlType.scoreXS, color = colors.onSurface, modifier = Modifier.width(PosW), textAlign = TextAlign.Center)
        Arrow(row.arrow, Modifier.width(ArrowW))
        ClubCrest(row.club, 24.dp, clickable = false, sharedKey = SharedKeys.clubCrest(row.club.id, FROM_TABLE))
        Spacer(Modifier.width(10.dp))
        AutoName(
            row.club.shortName, Modifier.weight(1f), style = PlTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), min = 12.sp,
            color = colors.onSurface,
        )
        Box(Modifier.width(FormW), contentAlignment = Alignment.CenterEnd) {
            if (row.live != null) {
                Row(
                    Modifier.clip(CircleShape).background(colors.liveContainer).padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LiveDot(size = 5.dp)
                    Spacer(Modifier.width(4.dp))
                    Text(row.live, style = PlType.score2XS, color = colors.live, maxLines = 1)
                }
            } else if (row.form.isNotEmpty()) FormPills(row.form.takeLast(5), size = 12.dp)
        }
        Text("${row.played}", style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.width(PW), textAlign = TextAlign.End)
        Text(Format.signed(row.gd), style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.width(GdW), textAlign = TextAlign.End)
        com.plbox.app.ui.components.RollingNumber(row.points, PlType.scoreS, Modifier.width(PtsW).padding(start = 6.dp), color = colors.onSurface)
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

/** LeaderFeatureRow (design.md 3.1 §5): 72 dp primary panel, Sunny "1", crest plate, name, record, points. */
@Composable
private fun LeaderRow(row: TableRowUi) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val fill = if (colors.isDark) colors.primaryContainer else colors.primary
    val on = if (colors.isDark) colors.onPrimaryContainer else colors.onPrimary
    Row(
        Modifier
            .padding(horizontal = Space.screen)
            .fillMaxWidth()
            .height(72.dp)
            .clip(RoundedCornerShape(Radii.groupOuter))
            .background(fill)
            .clickable(role = Role.Button) { nav.openClub(row.club.id, from = FROM_TABLE) }
            .testTag("club-row")
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(PlTheme.shapes.numberOne).background(colors.volt), contentAlignment = Alignment.Center) {
            Text("1", style = PlType.scoreS, color = colors.onVolt)
        }
        Spacer(Modifier.width(12.dp))
        ClubCrest(row.club, 40.dp, plate = CrestPlate.Club, clickable = false, sharedKey = SharedKeys.clubCrest(row.club.id, FROM_TABLE))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            AutoName(row.club.shortName, style = PlTheme.typography.titleMedium, min = 14.sp, color = on)
            Text("${row.played} played · GD ${Format.signed(row.gd)}", style = PlTheme.typography.bodySmall, color = on.copy(alpha = 0.8f))
        }
        Arrow(row.arrow, Modifier.width(ArrowW))
        com.plbox.app.ui.components.RollingNumber(row.points, PlType.scoreL, color = on)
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
                ResultRow(row, groupShape(n, group.rows.size), itemMotion(i, cb.entrance).padding(top = if (n == 0) 0.dp else Space.groupGap))
            }
        }
    }
}

@Composable
private fun DayHeader(label: String, modifier: Modifier, first: Boolean) {
    Text(
        label, style = PlTheme.typography.titleSmall, color = PlTheme.colors.onSurfaceVariant,
        modifier = modifier.fillMaxWidth().padding(start = Space.screen + 4.dp, end = Space.screen, top = if (first) 0.dp else Space.l, bottom = Space.s),
    )
}

/** A result row (content.md §3.2 D): FT, both sides with score and one scorer line each, bell and play glyphs. */
@Composable
private fun ResultRow(row: MatchRowUi, shape: androidx.compose.ui.graphics.Shape, modifier: Modifier) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val settings = LocalSettings.current
    val uri = LocalUriHandler.current
    val m = row.match
    val hs = m.home.score ?: 0
    val aws = m.away.score ?: 0
    val homeFollowed = m.home.club.id in settings.followed
    val awayFollowed = m.away.club.id in settings.followed
    val bg = if (homeFollowed || awayFollowed) colors.followTint else colors.card
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier
            .padding(horizontal = Space.screen)
            .pressScale(interaction)
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .clickable(interaction, indication = androidx.compose.material3.ripple(), role = Role.Button, onClickLabel = "Open match") { nav.openMatch(m.id, from = FROM_RESULTS) }
            .testTag("match-row")
            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left rail: FT, then the bell (belled) and the highlights play medallion, so scores stay in one column.
        Column(Modifier.width(48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (m.abandoned) "Ab" else "FT", style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            if (row.belled) PlIcon(R.drawable.ic_notifications_active_fill, "Alerts on", size = 14.dp, tint = colors.primary)
            if (row.highlights != null) {
                val playInteraction = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .size(40.dp)
                        .pressScale(playInteraction)
                        .clip(CircleShape)
                        .background(colors.volt)
                        .clickable(playInteraction, indication = androidx.compose.material3.ripple(), role = Role.Button, onClickLabel = "Watch highlights") {
                            runCatching { uri.openUri(row.highlights) }
                        },
                    contentAlignment = Alignment.Center,
                ) { PlIcon(R.drawable.ic_play_arrow, "Highlights", size = 22.dp, tint = colors.onVolt) }
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ResultSide(m.id, true, m.home.club, hs, row.homeScorers, m.home.redCards, lost = hs < aws, followed = homeFollowed)
            ResultSide(m.id, false, m.away.club, aws, row.awayScorers, m.away.redCards, lost = aws < hs, followed = awayFollowed)
        }
    }
}

@Composable
private fun ResultSide(
    matchId: String, home: Boolean, club: com.plbox.app.model.Club, score: Int, scorers: String?, reds: Int, lost: Boolean, followed: Boolean,
) {
    val colors = PlTheme.colors
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ClubCrest(club, 24.dp, clickable = false, sharedKey = SharedKeys.matchCrest(matchId, home, FROM_RESULTS))
            Spacer(Modifier.width(10.dp))
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AutoName(
                    club.shortName, Modifier.weight(1f, fill = false),
                    style = PlTheme.typography.titleSmall.copy(fontWeight = if (lost) FontWeight.Normal else FontWeight.Medium),
                    min = 13.sp, color = if (lost && !followed) colors.onSurfaceVariant else colors.onSurface,
                )
                RedCardMark(reds)
            }
            Text("$score", style = PlType.scoreS, color = if (lost) colors.onSurfaceVariant else colors.onSurface)
        }
        if (scorers != null) {
            Text(
                scorers, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 34.dp, end = 24.dp),
            )
        }
    }
}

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
    rowGroups(s.groups, "C", cb, c, first = s.big == null)
    if (s.collapsedLabel != null && s.collapsed.isNotEmpty()) {
        val i = c.next()
        item(key = "C:more", contentType = "expander") {
            Expander(s.collapsedLabel, cb.comingOpen, cb.onComingToggle, itemMotion(i, cb.entrance).padding(top = if (s.groups.isEmpty() && s.big == null) 0.dp else Space.l))
        }
        if (cb.comingOpen) rowGroups(s.collapsed, "C+", cb, c, first = true)
    }
}

private fun LazyListScope.rowGroups(groups: List<DayGroup>, prefix: String, cb: TodayListCallbacks, c: Counter, first: Boolean) {
    groups.forEachIndexed { g, group ->
        val i = c.next()
        item(key = "$prefix:day:${group.date}", contentType = "day") {
            DayHeader(group.label, itemMotion(i, cb.entrance), first = first && g == 0)
        }
        group.rows.forEachIndexed { n, row ->
            val j = c.next()
            item(key = "$prefix:${row.match.id}", contentType = "row") {
                ScoreLineRow(
                    row.match,
                    itemMotion(j, cb.entrance).padding(horizontal = Space.screen).padding(top = if (n == 0) 0.dp else Space.groupGap),
                    shape = groupShape(n, group.rows.size),
                    sharedFrom = FROM_COMING,
                    tag = row.tag,
                    subLine = row.subLine ?: com.plbox.app.ui.components.BugText.subLine(row.match),
                )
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

/** BigGameCard (design.md 3.1 §4): volt, Burst bleeding off the top-right (rotates with scroll), H2H well. */
@Composable
private fun BigGameCard(big: BigGameUi, modifier: Modifier) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val settings = LocalSettings.current
    val actions = LocalAppActions.current
    val reduced = rememberReducedMotion()
    val m = big.match
    var y by remember { mutableFloatStateOf(0f) }
    val interaction = remember { MutableInteractionSource() }
    val on = colors.onVolt
    Box(
        modifier
            .padding(horizontal = Space.screen)
            .pressScale(interaction)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.card))
            .background(colors.volt)
            .onGloballyPositioned { if (!reduced) y = it.positionInRoot().y }
            .clickable(interaction, indication = androidx.compose.material3.ripple(), role = Role.Button, onClickLabel = "Open match") { nav.openMatch(m.id, from = FROM_BIG) }
            .testTag("match-row"),
    ) {
        val burst = PlTheme.shapes.bigGame
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = 72.dp, y = (-84).dp)
                .size(200.dp)
                .graphicsLayer { rotationZ = y * PlMotion.BURST_DEG_PER_PX }
                .background(colors.voltDeep, burst),
        )
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${Format.dayHeader(Format.date(m.kickoff))} · Big game", style = PlTheme.typography.labelMedium, color = on.copy(alpha = 0.7f),
                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(com.plbox.app.ui.components.BugText.time(m), style = PlType.scoreL, color = on)
                Spacer(Modifier.width(8.dp))
                BellToggle(settings.alertsOn(m), onToggle = { actions.setMatchAlerts(m, it) }, size = 40.dp)
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Top) {
                BigSide(m.id, true, m.home.club, big.homePosition, Modifier.weight(1f))
                Text("v", style = PlTheme.typography.bodyMedium, color = on, modifier = Modifier.width(48.dp).padding(top = 22.dp), textAlign = TextAlign.Center)
                BigSide(m.id, false, m.away.club, big.awayPosition, Modifier.weight(1f))
            }
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Radii.tile)).background(colors.voltDeep).heightIn(min = 56.dp).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { if (big.homeForm.isNotEmpty()) FormPills(big.homeForm.takeLast(5), size = 14.dp) }
                H2HBar(big.h2h, on)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { if (big.awayForm.isNotEmpty()) FormPills(big.awayForm.takeLast(5), size = 14.dp) }
            }
        }
    }
}

@Composable
private fun BigSide(matchId: String, home: Boolean, club: com.plbox.app.model.Club, position: Int, modifier: Modifier) {
    val on = PlTheme.colors.onVolt
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        ClubCrest(club, 48.dp, plate = CrestPlate.Club, clickable = false, sharedKey = SharedKeys.matchCrest(matchId, home, FROM_BIG))
        Spacer(Modifier.height(8.dp))
        AutoName(club.shortName, style = PlTheme.typography.titleMedium, min = 14.sp, color = on, textAlign = TextAlign.Center, maxLines = 2)
        Text(Format.ordinal(position), style = PlTheme.typography.labelMedium, color = on.copy(alpha = 0.7f))
    }
}

/** Compact H2H bar: 72 × 6 dp, home wins / draws / away wins, counts above, "All-time" below. */
@Composable
private fun H2HBar(h2h: com.plbox.app.model.AllTimeH2H?, on: Color) {
    Column(Modifier.width(88.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (h2h == null || h2h.meetings == 0) {
            Text(if (h2h == null) "v" else "First PL meeting", style = PlTheme.typography.labelSmall, color = on, textAlign = TextAlign.Center)
            return@Column
        }
        val parts = listOf(h2h.homeWins to 1f, h2h.draws to 0.35f, h2h.awayWins to 0.7f)
        // Counts at the bar's ends and centre (home wins · draws · away wins): proportional placement crowds
        // them when one side dominates (2 · 1 · 8).
        Row(Modifier.width(72.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${h2h.homeWins}", style = PlType.score2XS, color = on)
            Spacer(Modifier.weight(1f))
            Text("${h2h.draws}", style = PlType.score2XS, color = on.copy(alpha = 0.7f))
            Spacer(Modifier.weight(1f))
            Text("${h2h.awayWins}", style = PlType.score2XS, color = on)
        }
        Spacer(Modifier.height(2.dp))
        val reveal by rememberReveal(key = "h2h")
        Row(Modifier.width(72.dp).height(6.dp).clip(CircleShape).graphicsLayer { scaleX = reveal; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.5f) }) {
            parts.forEach { (n, a) -> if (n > 0) Box(Modifier.weight(n.toFloat()).height(6.dp).background(on.copy(alpha = a))) }
        }
        Spacer(Modifier.height(2.dp))
        Text("All-time", style = PlTheme.typography.labelSmall, color = on.copy(alpha = 0.7f))
    }
}

// ---- N / M ------------------------------------------------------------------------------------------------

private fun LazyListScope.newsItems(s: NewsSection, cb: TodayListCallbacks, c: Counter) {
    val h = c.next()
    item(key = "${s.key}:head", contentType = "head") {
        val nav = LocalNavigator.current
        SectionHeader(s.title, itemMotion(h, cb.entrance), action = if (s.more) "More" else null, onAction = { nav.openTab(Tab.News) })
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
    Box(
        modifier
            .padding(horizontal = Space.screen)
            .pressScale(interaction)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.card))
            .clickable(interaction, indication = androidx.compose.material3.ripple(), role = Role.Button, onClick = onClick),
    ) {
        NewsImage(n.image, Modifier.fillMaxWidth(), aspect = 16f / 10f, sharedKey = SharedKeys.newsPhoto(n.id, from), requestWidth = 960)
        PhotoScrim(Modifier.matchParentSize())
        if (n.kind == NewsKind.Video) {
            Box(Modifier.align(Alignment.TopEnd).padding(16.dp).size(44.dp).clip(CircleShape).background(colors.volt), contentAlignment = Alignment.Center) {
                PlIcon(R.drawable.ic_play_arrow, "Video", size = 26.dp, tint = colors.onVolt)
            }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
            Text(n.title, style = PlTheme.typography.headlineSmall, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Text(meta(n), style = PlTheme.typography.labelMedium, color = colors.onInkVariant)
        }
    }
}

@Composable
private fun NewsRow(n: NewsItem, from: String, shape: androidx.compose.ui.graphics.Shape, modifier: Modifier, onClick: () -> Unit) {
    val colors = PlTheme.colors
    Row(
        modifier
            .padding(horizontal = Space.screen)
            .fillMaxWidth()
            .clip(shape)
            .background(colors.card)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 108.dp)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(n.title, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Text(meta(n), style = PlTheme.typography.labelSmall, color = colors.caption)
        }
        if (n.image != null) {
            Box(Modifier.width(112.dp)) {
                NewsImage(n.image, Modifier.width(112.dp), aspect = 112f / 84f, shape = RoundedCornerShape(Radii.thumbnail), sharedKey = SharedKeys.newsPhoto(n.id, from), requestWidth = 320)
                if (n.kind == NewsKind.Video) {
                    Box(Modifier.align(Alignment.Center).size(32.dp).clip(CircleShape).background(colors.volt), contentAlignment = Alignment.Center) {
                        PlIcon(R.drawable.ic_play_arrow, "Video", size = 20.dp, tint = colors.onVolt)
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

/** Podium (design.md 4.3): three club panels 2-1-3, bottom-aligned, rising in that order. */
@Composable
private fun Podium(top: List<Leader>) {
    if (top.isEmpty()) return
    val order = listOfNotNull(top.getOrNull(1), top.getOrNull(0), top.getOrNull(2))
    Row(
        Modifier.padding(horizontal = Space.screen).fillMaxWidth().height(220.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        order.forEachIndexed { slot, l ->
            val first = l === top[0]
            val h = when {
                first -> 220.dp
                l === top.getOrNull(1) -> 188.dp
                else -> 176.dp
            }
            PodiumPanel(l, first, h, slot, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PodiumPanel(l: Leader, first: Boolean, height: Dp, slot: Int, modifier: Modifier) {
    val nav = LocalNavigator.current
    val colors = PlTheme.colors
    val club = l.player.clubId?.let { Clubs.get(it) }
    val reveal by rememberReveal(delayMs = slot * PlMotion.PODIUM_STAGGER_MS, key = "podium-${l.player.id}")
    val rise = with(androidx.compose.ui.platform.LocalDensity.current) { PlMotion.PODIUM_RISE_DP.dp.toPx() }
    ClubPanel(
        club?.palette ?: Clubs.FALLBACK,
        modifier
            .height(height)
            .graphicsLayer { translationY = (1f - reveal) * rise; alpha = 0.4f + 0.6f * reveal }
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
