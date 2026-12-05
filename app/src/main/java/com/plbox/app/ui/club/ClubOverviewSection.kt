package com.plbox.app.ui.club

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalUncontainedCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.R
import com.plbox.app.data.ClassedNews
import com.plbox.app.data.ClubState
import com.plbox.app.data.NewsClass
import com.plbox.app.model.LeagueRules
import com.plbox.app.model.Record
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.PlayerCutoutPanel
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.components.StaleBanner
import com.plbox.app.ui.components.rememberReveal
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape

/**
 * Club Overview (content.md 5.3, design.md 3.6): blocks in the order the club's state asks for. Each block loads on
 * its own (focus and table, extras, season path, news) with a skeleton at its final size and its own error card.
 */
@Composable
fun ClubOverviewSection(vm: ClubPageViewModel, contentPadding: PaddingValues, gdInHeader: Boolean = true, onSection: (String) -> Unit) {
    val coreLoad by vm.core.state.collectAsStateWithLifecycle()
    val extrasLoad by vm.extras.state.collectAsStateWithLifecycle()
    val pathLoad by vm.path.state.collectAsStateWithLifecycle()
    val newsLoad by vm.news.state.collectAsStateWithLifecycle()
    val availLoad by vm.availability.state.collectAsStateWithLifecycle()
    val topLoad by vm.top.state.collectAsStateWithLifecycle()
    val core = coreLoad.value
    val extras = extrasLoad.value
    val news = newsLoad.value
    val state = rememberLazyListState()
    val nav = com.plbox.app.ui.nav.LocalNavigator.current
    val ground = com.plbox.app.ui.media.rememberClubGround(core?.club?.id)
    CompositionLocalProvider(LocalClubExtras provides extras, LocalClubTop provides topLoad.value) {
        LazyColumn(
            Modifier.fillMaxSize().testTag("club-overview"),
            state = state,
            contentPadding = PaddingValues(top = Space.l, bottom = contentPadding.calculateBottomPadding()),
        ) {
            if (core == null) {
                if (coreLoad.failed) item("error") { ErrorCard(coreLoad.error ?: "Couldn't load the club", onRetry = vm::refresh, Modifier.padding(horizontal = Space.screen)) }
                else overviewSkeleton()
                return@LazyColumn
            }
            if (coreLoad.stale) item("stale") { StaleBanner(coreLoad.updatedAt, Modifier.padding(horizontal = Space.screen, vertical = Space.s)) }
            val highlights = news?.firstOrNull { it.cls == NewsClass.Highlights && it.item.matchIds.contains(core.focus.match?.id) }
            item("focus") { FocusSwitch(core, highlights, motionItem().entrance(0)) }
            core.focus.offRow?.let { off -> item("off-row") { OffRow(core, off, motionItem().padding(top = Space.s)) } }

            val s = core.focus.state
            val blocks: List<Block> = when {
                s == ClubState.SeasonOver -> listOf(Block.Table, Block.Numbers, Block.Path, Block.News)
                s.live -> listOf(Block.Table, Block.Fixtures)
                s.result -> listOf(Block.Next, Block.Table, Block.News, Block.Form, Block.Numbers, Block.Top, Block.HomeAway, Block.Path, Block.Watch)
                s == ClubState.Off -> listOf(Block.Next, Block.Watch, Block.Form, Block.Table, Block.News, Block.Numbers, Block.Top, Block.HomeAway, Block.Path)
                s == ClubState.MatchDay -> listOf(Block.Watch, Block.Form, Block.Table, Block.News, Block.Numbers, Block.Top, Block.HomeAway, Block.Path)
                s == ClubState.LineupsOut -> listOf(Block.Form, Block.Table, Block.News, Block.Numbers, Block.Top, Block.HomeAway, Block.Path)
                else -> listOf(Block.Watch, Block.Form, Block.Table, Block.News, Block.Numbers, Block.Top, Block.HomeAway, Block.Path)
            }
            blocks.forEachIndexed { i, b ->
                val order = i + 1
                when (b) {
                    Block.Next -> core.focus.next?.let { n ->
                        item("next-h") { SectionHeader("Next", motionItem()) }
                        item("next") { ClubMatchCard(core, n, motionItem().padding(horizontal = Space.screen).fillMaxWidth()) }
                    }
                    Block.Form -> if (core.view.form.isNotEmpty()) {
                        item("form-h") { SectionHeader("Form", motionItem().entrance(order), subtitle = "Last ${core.view.form.size} · newest on the right") }
                        item("form") { FormStrip(core.view.form, core.club.id, motionItem().entrance(order)) }
                    }
                    Block.Table -> if (core.view.table.isNotEmpty()) {
                        item("table-h") { SectionHeader("Table", motionItem().entrance(order), onAction = { nav.openTable() }) }
                        item("table") { TableWindow(core.view.table, core.club.id, motionItem().entrance(order)) }
                    }
                    Block.Fixtures -> item("fixtures") {
                        Box(motionItem().padding(top = Space.cardGap).padding(horizontal = Space.screen)) {
                            BridgeLine("Fixtures and results") { onSection("matches") }
                        }
                    }
                    Block.News -> newsBlock(newsLoad.value, newsLoad.loading, order, onSection, core.club)
                    // S2 shows only who is missing ("More squad news"); elsewhere an empty list says the squad is full.
                    Block.Watch -> squadWatchBlock(
                        availLoad.value, core.club,
                        title = if (s == ClubState.MatchDay) "Squad news" else "Squad watch",
                        order = order,
                        emptyText = if (s == ClubState.MatchDay) null else "Full squad available",
                    )
                    Block.Numbers -> numbersBlock(
                        extras, extrasLoad.loading, core.view.row?.overall?.played, order,
                        // GD moves here when the header's numbers row has no room for it (B9).
                        gd = if (gdInHeader) null else core.view.liveLine?.goalDifference ?: core.view.row?.overall?.goalDifference,
                    )
                    Block.Top -> extras?.leaders?.takeIf { it.isNotEmpty() }?.let { leaders ->
                        item("top-h") { SectionHeader("Top performers", motionItem().entrance(order)) }
                        item("top") { TopPerformers(leaders, core.club, motionItem().entrance(order)) }
                    }
                    Block.HomeAway -> core.view.row?.takeIf { it.overall.played > 0 }?.let { row ->
                        item("ha-h") { SectionHeader("Home and away", motionItem().entrance(order)) }
                        item("ha") { HomeAway(row.home, row.away, motionItem().entrance(order)) }
                    }
                    Block.Path -> {
                        val points = pathLoad.value?.points.orEmpty()
                        if (points.size >= 2) {
                            item("path-h") { SectionHeader("Season path", motionItem().entrance(order), subtitle = "Position after each matchweek") }
                            item("path") { SeasonPathCard(points, core.club, motionItem().entrance(order)) }
                        } else if (pathLoad.loading) {
                            item("path-sk") { Skeleton(Modifier.padding(horizontal = Space.screen, vertical = Space.xxxl).fillMaxWidth().height(196.dp), RoundedCornerShape(Radii.card)) }
                        }
                    }
                }
            }
            // E5: the club's ground, after its season blocks (absent when TheSportsDB fails).
            ground?.let { v ->
                item("ground-h") { SectionHeader("Ground", motionItem().entrance(blocks.size + 1)) }
                item("ground") { com.plbox.app.ui.media.GroundCard(v, motionItem().entrance(blocks.size + 1)) }
            }
        }
    }
}

private enum class Block { Next, Watch, Form, Table, Fixtures, News, Numbers, Top, HomeAway, Path }

private fun LazyListScope.overviewSkeleton() {
    item("sk-card") { Skeleton(Modifier.padding(horizontal = Space.screen).fillMaxWidth().height(236.dp), RoundedCornerShape(Radii.card)) }
    item("sk-form") {
        Column {
            Spacer(Modifier.height(Space.sectionAbove + 48.dp))
            Row(Modifier.padding(horizontal = Space.screen).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(5) { Skeleton(Modifier.weight(1f).height(88.dp)) }
            }
        }
    }
    item("sk-table") { Skeleton(Modifier.padding(start = Space.screen, end = Space.screen, top = Space.sectionAbove + 48.dp).fillMaxWidth().height(260.dp), RoundedCornerShape(Radii.groupOuter)) }
}

private fun LazyListScope.newsBlock(news: List<ClassedNews>?, loading: Boolean, order: Int, onSection: (String) -> Unit, club: com.plbox.app.model.Club) {
    val items = news.orEmpty().filter { it.cls != NewsClass.Highlights }.take(3)
    if (items.isEmpty()) {
        if (loading) item("news-sk") { Skeleton(Modifier.padding(start = Space.screen, end = Space.screen, top = Space.sectionAbove + 48.dp).fillMaxWidth().height(288.dp), RoundedCornerShape(Radii.groupOuter)) }
        return
    }
    item("news-h") { SectionHeader("News", motionItem().entrance(order), action = "More", onAction = { onSection("news") }) }
    items.forEachIndexed { i, n ->
        item("news-${n.item.id}") {
            Column(motionItem().entrance(order + i)) {
                if (i > 0) Spacer(Modifier.height(Space.groupGap))
                NewsRow(n.item, groupShape(i, items.size), label = newsLabel(n.cls), ageFrom = n.ageFrom, club = club)
            }
        }
    }
}

/** A small class label over a news title, only for the classes that change its meaning. */
fun newsLabel(c: NewsClass): String? = when (c) {
    NewsClass.TeamNews -> "Team news"
    NewsClass.Report -> "Report"
    NewsClass.Reaction -> "Reaction"
    NewsClass.Preview -> "Preview"
    NewsClass.LineupArticle -> "Team news"
    else -> null
}

private fun LazyListScope.numbersBlock(extras: ClubExtras?, loading: Boolean, played: Int?, order: Int, gd: Int? = null) {
    val n = extras?.numbers
    if (n == null) {
        if (loading) item("num-sk") {
            Column(Modifier.padding(start = Space.screen, end = Space.screen, top = Space.sectionAbove + 48.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { repeat(2) { Skeleton(Modifier.weight(1f).height(104.dp), RoundedCornerShape(Radii.tile)) } } }
            }
        }
        return
    }
    item("num-h") { SectionHeader("Season numbers", motionItem().entrance(order), subtitle = "Rank among the 20 clubs") }
    item("num") { SeasonNumbers(n, played, motionItem().entrance(order), gd) }
}

@Composable
private fun SeasonNumbers(n: ClubNumbers, played: Int?, modifier: Modifier, gd: Int? = null) {
    val v = if (gd == null) n.values else n.values + ("goalDifference" to gd.toDouble())
    val games = (played ?: n.played).coerceAtLeast(1)
    data class T(val key: String, val label: String, val fmt: (Double) -> String, val sub: String?)
    val tiles = remember(n, played, gd) {
        listOf(
            T("goals", "Goals", { it.toInt().toString() }, v["expectedGoals"]?.let { "xG ${Format.xgSeason(it)}" }),
            T("goalsConceded", "Conceded", { it.toInt().toString() }, null),
            T("goalDifference", "Goal difference", { Format.signed(it.toInt()) }, null),
            T("cleanSheets", "Clean sheets", { it.toInt().toString() }, null),
            T("possessionPercentage", "Possession", { "${Math.round(it)}%" }, null),
            T("passingAccuracy", "Pass accuracy", { "${Math.round(it)}%" }, null),
            T("totalShots", "Shots", { it.toInt().toString() }, v["totalShots"]?.let { "per game ${Format.xgSeason(it / games)}" }),
        ).filter { v[it.key] != null }
    }
    Column(modifier.padding(horizontal = Space.screen), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { t ->
                    StatTile(v.getValue(t.key), t.label, Modifier.weight(1f).height(104.dp), format = t.fmt, rank = n.ranks[t.key], sub = t.sub ?: "")
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopPerformers(leaders: List<LeaderPick>, club: com.plbox.app.model.Club, modifier: Modifier) {
    val state = rememberCarouselState { leaders.size }
    HorizontalUncontainedCarousel(
        state = state,
        itemWidth = 172.dp,
        itemSpacing = 8.dp,
        contentPadding = PaddingValues(horizontal = Space.screen),
        modifier = modifier.fillMaxWidth().height(216.dp),
    ) { i ->
        val p = leaders[i]
        PlayerCutoutPanel(
            playerId = p.leader.player.id,
            name = p.leader.player.name,
            palette = club.palette,
            modifier = Modifier.size(172.dp, 216.dp).maskClip(RoundedCornerShape(Radii.groupOuter)),
            size = com.plbox.app.ui.components.CutoutSize.XL,
            label = p.label,
            value = p.leader.value.toInt().toString(),
            unit = p.unit,
            // One origin per card: the same player can lead two boards, and shared keys must be unique on screen.
            sharedFrom = "club-top-$i",
            clubId = club.id,
        )
    }
}

@Composable
private fun HomeAway(home: Record, away: Record, modifier: Modifier) {
    Row(modifier.padding(horizontal = Space.screen).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        HomeAwayTile("Home", home, Modifier.weight(1f), RoundedCornerShape(topStart = Radii.tile, bottomStart = Radii.tile, topEnd = Radii.groupInner, bottomEnd = Radii.groupInner))
        HomeAwayTile("Away", away, Modifier.weight(1f), RoundedCornerShape(topStart = Radii.groupInner, bottomStart = Radii.groupInner, topEnd = Radii.tile, bottomEnd = Radii.tile))
    }
}

@Composable
private fun HomeAwayTile(label: String, r: Record, modifier: Modifier, shape: RoundedCornerShape) {
    val colors = PlTheme.colors
    Column(
        modifier.heightIn(min = 96.dp).clip(shape).background(colors.card).padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics { contentDescription = "$label: won ${r.won}, drew ${r.drawn}, lost ${r.lost}, ${r.points} points, ${Format.ordinal(r.position)}" },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        Text("${r.won}-${r.drawn}-${r.lost}", style = PlType.scoreL, color = colors.onSurface)
        Text("${r.points} pts · ${Format.ordinal(r.position)}", style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}

/**
 * Season path (3.6): position by matchweek, y inverted (1st at the top), zone bands at 6 %, a 3 dp line in the club's
 * data colour drawing in from the left on first reveal, and the latest position as a 10 dp dot with its label.
 */
@Composable
private fun SeasonPathCard(points: List<Pair<Int, Int>>, club: com.plbox.app.model.Club, modifier: Modifier) {
    val colors = PlTheme.colors
    val line = ClubColors.dataColor(club.palette, colors.card, colors.isDark)
    val measurer = rememberTextMeasurer()
    val reveal by rememberReveal(150)
    val labelStyle = PlType.scoreXS.copy(color = colors.onSurface)
    val axisStyle = PlTheme.typography.labelSmall.copy(color = colors.caption)
    val last = points.last()
    Column(
        modifier.padding(horizontal = Space.screen).fillMaxWidth().clip(RoundedCornerShape(Radii.card)).background(colors.card).padding(16.dp)
            .semantics { contentDescription = "Season path: ${Format.ordinal(points.first().second)} after matchweek ${points.first().first}, now ${Format.ordinal(last.second)}" },
    ) {
        Canvas(Modifier.fillMaxWidth().height(160.dp)) {
            val left = 28.dp.toPx()
            val right = 36.dp.toPx()
            val w = size.width - left - right
            val h = size.height - 18.dp.toPx()
            val maxW = points.maxOf { it.first }.coerceAtLeast(2)
            fun x(mw: Int) = left + w * (mw - 1) / (maxW - 1).coerceAtLeast(1)
            fun y(pos: Int) = h * (pos - 1) / (LeagueRules.CLUBS - 1).toFloat()
            // Zone bands.
            drawRect(colors.zoneUcl.copy(alpha = 0.06f), Offset(left, y(1) - 4f), Size(w, y(4) - y(1) + 8f))
            drawRect(colors.zoneRelegation.copy(alpha = 0.06f), Offset(left, y(18) - 4f), Size(w, y(20) - y(18) + 8f))
            listOf(1, 10, 20).forEach { p -> axis(measurer, Format.ordinal(p), Offset(0f, y(p) - 7.dp.toPx()), axisStyle) }
            listOf(1, maxW).distinct().forEach { mw -> axis(measurer, "MW$mw", Offset(x(mw) - 10.dp.toPx(), h + 4.dp.toPx()), axisStyle) }
            val path = Path()
            val shown = (points.size * reveal).coerceAtLeast(1f)
            points.forEachIndexed { i, (mw, pos) ->
                if (i > shown) return@forEachIndexed
                if (i == 0) path.moveTo(x(mw), y(pos)) else path.lineTo(x(mw), y(pos))
            }
            drawPath(path, line, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (reveal >= 1f) {
                val c = Offset(x(last.first), y(last.second))
                drawCircle(line, radius = 5.dp.toPx(), center = c)
                axis(measurer, Format.ordinal(last.second), Offset(c.x + 8.dp.toPx(), c.y - 9.dp.toPx()), labelStyle)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.axis(m: TextMeasurer, text: String, at: Offset, style: androidx.compose.ui.text.TextStyle) {
    drawText(m, text, at, style)
}
