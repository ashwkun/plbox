package com.plbox.app.ui.table

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.plbox.app.ui.components.plAnimateItem
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.app
import com.plbox.app.data.Rounds
import com.plbox.app.data.Split
import com.plbox.app.data.TableModes
import com.plbox.app.data.frame
import com.plbox.app.model.Club
import com.plbox.app.model.Clubs
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.Segment
import com.plbox.app.ui.components.SegmentedButtonRow
import com.plbox.app.ui.components.TableHeaderRow
import com.plbox.app.ui.components.TableRowCompact
import com.plbox.app.data.roundToPlay
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.LiveDot
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.components.StaleBanner
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.nav.SearchAction
import androidx.compose.ui.graphics.graphicsLayer
import com.plbox.app.ui.feedViewModel
import com.plbox.app.ui.nav.AlertsAction
import com.plbox.app.ui.nav.LocalBottomBarPadding
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.nav.OnReselect
import com.plbox.app.ui.nav.RootScaffold
import com.plbox.app.ui.nav.Tab
import com.plbox.app.ui.nav.rememberRootScroll
import com.plbox.app.ui.theme.Backdrop
import com.plbox.app.ui.theme.LocalBackdrop
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.launch

/** The Table page's three views: the league table and the two stats boards, one segmented switch. */
enum class TablePage(val label: String, val tag: String) {
    Standings("Standings", "view-standings"),
    Players("Players", "view-players"),
    Clubs("Clubs", "view-clubs"),
}

/**
 * The Table tab (design.md 3.3, content.md 5.2), route `table?after={mw}&board={board}`: Standings | Players |
 * Clubs under one top bar (Stats is no longer a tab of its own; [board] opens a stats board).
 *
 * Standings: one table mode per moment — inside a day window AsItStands with arrows vs Baseline and a "Before
 * today" chip; outside it STANDINGS with arrows since the round started. Overall · Home · Away re-rank the rows in
 * place. The time machine (top-bar history action) opens an inline stepper card above the rows; [after] opens it
 * on matchweek N. Below the table: the zone legend and the points race. The main club's row is scrolled into view
 * on open.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TableScreen(after: Int?, board: String? = null) {
    val context = LocalContext.current
    val vm = feedViewModel("standings") { StandingsViewModel(context.app) }
    val load by vm.standings.state.collectAsStateWithLifecycle()
    val machine by vm.machine.collectAsStateWithLifecycle()
    val race by vm.race.collectAsStateWithLifecycle()
    val settings = LocalSettings.current
    var view by rememberSaveable(board) {
        mutableStateOf(
            when {
                board == null -> TablePage.Standings
                board.startsWith("clubs") -> TablePage.Clubs
                else -> TablePage.Players
            },
        )
    }
    val tableList = androidx.compose.foundation.lazy.rememberLazyListState()
    val statsList = androidx.compose.foundation.lazy.rememberLazyListState()
    val scroll = rememberRootScroll(if (view == TablePage.Standings) tableList else statsList)
    val list = tableList
    OnReselect(Tab.Table) { scroll.toTop() }

    var split by rememberSaveable { mutableStateOf(Split.Overall) }
    var beforeToday by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    var appliedAfter by rememberSaveable { mutableStateOf<Int?>(null) }
    val data = load.value

    LaunchedEffect(after, data != null) {
        if (after != null && after != appliedAfter && data != null) {
            appliedAfter = after
            view = TablePage.Standings
            vm.openMachine(after, data.official.matchweek, seed = data.official)
        }
    }
    val m = machine
    val machineSplits = m?.table?.let(TableModes::hasSplits) ?: true
    LaunchedEffect(machineSplits) { if (!machineSplits) split = Split.Overall }

    val tableView = remember(data, m, split, beforeToday) {
        data?.let { d ->
            when {
                m != null -> m.table?.let { t ->
                    TableViews.build(
                        TableMode.Machine, split, t, m.previous, m.previous?.let { "vs matchweek ${m.n - 1}" },
                        formFrom = t, all = d.all, playing = emptyMap(), now = d.now,
                        formOf = TableViews.formAfter(d.all, m.n),
                    )
                }
                d.window != null && beforeToday -> TableViews.build(
                    TableMode.BeforeToday, split, d.baseline ?: d.official, null, null, d.official, d.all, emptyMap(), d.now,
                )
                d.window != null -> TableViews.build(
                    TableMode.AsItStands, split, d.live ?: d.official, d.baseline, "today", d.official, d.all, d.playing, d.now,
                )
                else -> TableViews.build(
                    TableMode.Official, split, d.official, d.roundStart, d.roundStartAt?.let(TableViews::since), d.official, d.all, emptyMap(), d.now,
                )
            }
        }
    }

    val main = settings.main
    // Opening position: the main club's row in view (once).
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(tableView != null, view) {
        val v = tableView ?: return@LaunchedEffect
        if (opened || view != TablePage.Standings) return@LaunchedEffect
        opened = true
        val i = main?.let(v::index)?.takeIf { it >= 0 } ?: return@LaunchedEffect
        val item = i + 2
        val visible = list.layoutInfo.visibleItemsInfo.any { it.index == item && it.offset + it.size <= list.layoutInfo.viewportEndOffset - 120 }
        if (!visible) list.scrollToItem(item, -list.layoutInfo.viewportSize.height / 3)
    }

    RootScaffold(
        scroll = scroll,
        title = "Table",
        actions = {
            if (view == TablePage.Standings && data != null && tableView?.preSeason != true) {
                // The time machine lives behind a top-bar action; open, an inline card steps the matchweeks.
                IconButton(
                    onClick = { if (m != null) vm.closeMachine() else vm.openMachine(data.official.matchweek, data.official.matchweek, seed = data.official) },
                    modifier = Modifier.testTag("history").semantics { contentDescription = if (m != null) "Close the time machine" else "Time machine" },
                ) {
                    PlIcon(PlIcons.history, null, tint = if (m != null) PlTheme.colors.primary else PlTheme.colors.onSurface)
                }
            }
            SearchAction()
            AlertsAction()
        },
        banner = {
            SegmentedButtonRow(
                segments = TablePage.entries.map { Segment(it.label, it.tag) },
                selected = view.ordinal,
                onSelect = { view = TablePage.entries[it] },
                modifier = Modifier.padding(horizontal = Space.screen).padding(top = Space.xs),
                fill = true,
            )
        },
    ) { padding ->
        when (view) {
            TablePage.Players, TablePage.Clubs -> com.plbox.app.ui.stats.StatsBody(board, view == TablePage.Clubs, statsList, padding)
            TablePage.Standings -> com.plbox.app.ui.components.PlPullToRefresh(
                refreshing = load.refreshing,
                onRefresh = { vm.refresh() },
                topInset = padding.calculateTopPadding(),
            ) {
                LazyColumn(
                    Modifier.fillMaxSize().testTag("table"),
                    state = list,
                    contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = LocalBottomBarPadding.current + Space.listEnd),
                ) {
                    if (load.stale) item(key = "stale", contentType = "stale") {
                        Box(Modifier.fillMaxWidth().padding(top = Space.s), contentAlignment = Alignment.Center) { StaleBanner(load.updatedAt) }
                    }
                    if (m != null && data != null) item(key = "machine", contentType = "machine") {
                        TimeMachineCard(
                            n = m.n,
                            latest = data.official.matchweek,
                            loading = m.loading,
                            onStep = { n -> vm.openMachine(n, data.official.matchweek, seed = data.official) },
                            onClose = { vm.closeMachine() },
                            modifier = Modifier.padding(horizontal = Space.screen).padding(top = Space.m),
                        )
                    }
                    // No Overall · Home · Away chips: the table is the overall table.
                    item(key = "top", contentType = "top") { Spacer(Modifier.height(Space.s)) }
                    stickyHeader(key = "columns", contentType = "columns") { ColumnsHeader() }
                    val tv = tableView
                    when {
                        tv == null && load.failed -> item(key = "error") {
                            ErrorCard(load.error ?: "Couldn't load the table", vm::refresh, Modifier.padding(horizontal = Space.screen, vertical = Space.s))
                        }
                        tv == null -> items(20) { i ->
                            val (top, bottom) = radii(i, 20, Split.Overall)
                            Skeleton(
                                Modifier.padding(horizontal = Space.screen).padding(top = gapAbove(i, 20, Split.Overall)).fillMaxWidth().height(60.dp),
                                RoundedCornerShape(top, top, bottom, bottom),
                            )
                        }
                        else -> {
                            itemsIndexed(tv.lines, key = { _, l -> l.club.id }, contentType = { _, _ -> "row" }) { i, line ->
                                val (top, bottom) = radii(i, tv.lines.size, tv.split)
                                TableRowItem(
                                    line = line,
                                    split = tv.split,
                                    top = top,
                                    bottom = bottom,
                                    expanded = expanded == line.club.id,
                                    showLeader = tv.split == Split.Overall && line.position == 1 && !tv.preSeason,
                                    onToggle = { expanded = if (expanded == line.club.id) null else line.club.id },
                                    modifier = plAnimateItem()
                                        .padding(horizontal = Space.screen)
                                        .padding(top = gapAbove(i, tv.lines.size, tv.split)),
                                )
                            }
                            if (tv.split == Split.Overall && !tv.preSeason) {
                                item(key = "legend", contentType = "legend") { Legend(plAnimateItem()) }
                            }
                            if (!tv.preSeason && data != null) {
                                item(key = "race-header", contentType = "header") { SectionHeader("Points race") }
                                item(key = "race", contentType = "race") {
                                    val upTo = data.official.matchweek
                                    LaunchedEffect(upTo) { vm.loadRace(upTo) }
                                    val clubs = remember(data.official) { data.official.rows.map { it.club } }
                                    val defaults = remember(data.official, main) { raceDefaults(clubs, main) }
                                    val chips = remember(clubs, defaults) { raceChips(clubs, defaults) }
                                    PointsRaceCard(race, chips, defaults, plAnimateItem().padding(horizontal = Space.screen), marker = m?.n)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Outside a day window (A14): "After matchweek 13" only once every non-postponed match of that round is full time,
 * else "Matchweek 13 · 1 game left".
 */
private fun roundHeader(d: Standings): String {
    val (n, left) = TableModes.roundToPlay(d.now, d.all, d.rounds) ?: return "After matchweek ${d.official.matchweek}"
    return if (left > 0) "Matchweek $n · $left ${if (left == 1) "game" else "games"} left" else "After matchweek $n"
}

/** Group corners: rows 1–4, 5–17, 18–20 in Overall (zones); one group otherwise. */
private fun radii(i: Int, count: Int, split: Split): Pair<Dp, Dp> {
    val (start, end) = group(i, count, split)
    return (if (i == start) Radii.groupOuter else Radii.groupInner) to (if (i == end) Radii.groupOuter else Radii.groupInner)
}

private fun gapAbove(i: Int, count: Int, split: Split): Dp = when {
    i == 0 -> 0.dp
    group(i, count, split).first == i -> Space.s
    else -> Space.groupGap
}

private fun group(i: Int, count: Int, split: Split): Pair<Int, Int> {
    if (split != Split.Overall || count != 20) return 0 to count - 1
    return when (i) {
        in 0..3 -> 0 to 3
        in 4..16 -> 4 to 16
        else -> 17 to 19
    }
}

/**
 * Overall | Home | Away on its own full-width row (the shared SegmentedButtonRow) and, only inside a day window, a
 * second 40 dp row with Live | Before today.
 */
@Composable
private fun Controls(
    split: Split,
    onSplit: (Split) -> Unit,
    splitsAvailable: Boolean,
    window: Boolean,
    beforeToday: Boolean,
    onBeforeToday: (Boolean) -> Unit,
) {
    // Facets are chips (the same as the stats boards): Overall · Home · Away, and "Before today" on a match day.
    androidx.compose.foundation.lazy.LazyRow(
        contentPadding = PaddingValues(horizontal = Space.screen),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        modifier = Modifier.fillMaxWidth().padding(top = Space.m, bottom = Space.s),
    ) {
        Split.entries.forEachIndexed { i, sp ->
            item(key = sp.label) {
                com.plbox.app.ui.components.PlFilterChip(
                    selected = split == sp,
                    onClick = { if (i == 0 || splitsAvailable) onSplit(sp) },
                    label = sp.label,
                    modifier = Modifier.testTag("split-${sp.label.lowercase()}").then(if (i == 0 || splitsAvailable) Modifier else Modifier.graphicsLayer { alpha = 0.5f }),
                )
            }
        }
        if (window) item(key = "before") {
            com.plbox.app.ui.components.PlFilterChip(
                selected = beforeToday,
                onClick = { onBeforeToday(!beforeToday) },
                label = "Before today",
                modifier = Modifier.testTag("moment-before-today"),
            )
        }
    }
}

/** The sticky 32 dp column header: "#", "Club", "P", "GD", "Pts" (the arrows' reference is in the subtitle). */
@Composable
private fun ColumnsHeader() {
    val colors = PlTheme.colors
    TableHeaderRow(
        Modifier
            .background(colors.surface)
            .padding(horizontal = Space.screen)
            .height(32.dp)
            .semantics(mergeDescendants = true) { heading() },
    )
}

/** Below the last group: dot + "Champions League places", dot + "Relegation". */
@Composable
private fun Legend(modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Row(
        modifier.fillMaxWidth().padding(horizontal = Space.screen + 8.dp).padding(top = Space.m),
        horizontalArrangement = Arrangement.spacedBy(Space.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LegendItem(colors.zoneUcl, "Champions League places")
        LegendItem(colors.zoneRelegation, "Relegation")
    }
}

@Composable
private fun LegendItem(color: androidx.compose.ui.graphics.Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text, style = PlTheme.typography.bodySmall, color = PlTheme.colors.onSurfaceVariant)
    }
}

/**
 * The time machine, inline above the rows: an ink card, "‹  After matchweek 9  ›" centred, a close
 * button at the end. Stepping loads MW_STANDINGS(N) (cached forever) and the rows animate.
 */
@Composable
private fun TimeMachineCard(n: Int, latest: Int, loading: Boolean, onStep: (Int) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(Radii.card))
            .background(colors.ink)
            .padding(horizontal = 4.dp)
            .testTag("time-machine"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlIcon(PlIcons.history, null, Modifier.padding(start = 12.dp, end = 4.dp), size = 20.dp, tint = colors.onInkVariant)
        IconButton(onClick = { onStep(n - 1) }, enabled = n > 1, modifier = Modifier.testTag("machine-back")) {
            PlIcon(PlIcons.chevronRight, "Previous matchweek", Modifier.rotate(180f), tint = if (n > 1) colors.onInk else colors.onInkVariant.copy(alpha = 0.4f))
        }
        Text(
            "After matchweek $n",
            style = PlTheme.typography.titleSmall,
            color = if (loading) colors.onInkVariant else colors.onInk,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { onStep(n + 1) }, enabled = n < latest, modifier = Modifier.testTag("machine-next")) {
            PlIcon(PlIcons.chevronRight, "Next matchweek", tint = if (n < latest) colors.onInk else colors.onInkVariant.copy(alpha = 0.4f))
        }
        IconButton(onClick = onClose, modifier = Modifier.testTag("machine-close")) {
            PlIcon(PlIcons.close, "Back to the current table", tint = colors.onInk)
        }
    }
}

/** The points race's default highlights: the leader and the main club, once each (the main club can be the leader). */
internal fun raceDefaults(clubs: List<Club>, main: String?): List<String> =
    listOfNotNull(clubs.firstOrNull()?.id, main?.takeIf { id -> clubs.any { it.id == id } }).distinct()

/** The race's chip row: the highlighted clubs first, so the main club's chip is on screen, then everyone else; ids unique. */
internal fun raceChips(clubs: List<Club>, defaults: List<String>): List<Club> =
    (defaults.mapNotNull { id -> clubs.firstOrNull { it.id == id } } + clubs.filter { it.id !in defaults }).distinctBy { it.id }
