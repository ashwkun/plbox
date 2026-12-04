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

/** Room the floating toolbar takes at the bottom of the list (64 dp + 16 dp above the bar). */
private val ToolbarRoom = 80.dp

/**
 * The Table tab (design.md 3.3, content.md 5.2), route `table?after={mw}`.
 *
 * One table mode per moment: inside a day window AsItStands with arrows vs Baseline ("As it stands · 1 live",
 * "Final for today") and a "Live | Before today" toggle; outside it STANDINGS with arrows since the round started
 * ("▲▼ since Tue 1 Dec"). Overall | Home | Away re-rank the rows in place (animateItem). Rows expand in place.
 * The time machine (a floating ink toolbar with a history toggle) steps through MW_STANDINGS(N) with the rows
 * animating; [after] opens it on matchweek N. Below the table: the zone legend and the points race. The main
 * club's row is scrolled into view on open, and pinned as a mini row at the bottom while it is off screen.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TableScreen(after: Int?) {
    val context = LocalContext.current
    val vm = feedViewModel("standings") { StandingsViewModel(context.app) }
    val load by vm.standings.state.collectAsStateWithLifecycle()
    val machine by vm.machine.collectAsStateWithLifecycle()
    val race by vm.race.collectAsStateWithLifecycle()
    val settings = LocalSettings.current
    val scroll = rememberRootScroll()
    val list = scroll.list
    val scope = rememberCoroutineScope()
    val reduced = rememberReducedMotion()
    OnReselect(Tab.Table) { scroll.toTop() }

    var split by rememberSaveable { mutableStateOf(Split.Overall) }
    var beforeToday by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    var appliedAfter by rememberSaveable { mutableStateOf<Int?>(null) }
    val data = load.value

    LaunchedEffect(after, data != null) {
        if (after != null && after != appliedAfter && data != null) {
            appliedAfter = after
            vm.openMachine(after, data.official.matchweek, seed = data.official)
        }
    }
    val m = machine
    val machineSplits = m?.table?.let(TableModes::hasSplits) ?: true
    LaunchedEffect(machineSplits) { if (!machineSplits) split = Split.Overall }

    val view = remember(data, m, split, beforeToday) {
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
    LaunchedEffect(view != null) {
        val v = view ?: return@LaunchedEffect
        if (opened) return@LaunchedEffect
        opened = true
        val i = main?.let(v::index)?.takeIf { it >= 0 } ?: return@LaunchedEffect
        val item = i + 2
        val visible = list.layoutInfo.visibleItemsInfo.any { it.index == item && it.offset + it.size <= list.layoutInfo.viewportEndOffset - 120 }
        if (!visible) list.scrollToItem(item, -list.layoutInfo.viewportSize.height / 3)
    }
    val mainOff by remember(view, main) {
        derivedStateOf {
            val v = view ?: return@derivedStateOf false
            val i = main?.let(v::index)?.takeIf { it >= 0 } ?: return@derivedStateOf false
            val info = list.layoutInfo
            if (info.visibleItemsInfo.isEmpty()) return@derivedStateOf false
            val row = info.visibleItemsInfo.firstOrNull { it.key == v.lines[i].club.id }
            row == null || row.offset + row.size > info.viewportEndOffset - 200 || row.offset < 0
        }
    }

    // The arrows' reference lives in the subtitle (A15): "As it stands · 1 live · ▲▼ vs start of today",
    // "Matchweek 13 · 1 to play · ▲▼ since Tue 1 Dec".
    val subtitle = when {
        m != null -> "After matchweek ${m.n} · time machine"
        data == null -> null
        view?.preSeason == true -> data.seasonStart?.let { "Season starts ${Format.shortDate(it)}" } ?: "Before the season"
        data.window != null && beforeToday -> if (Rounds.londonDate(data.now) == data.window.date) "Before today's matches" else "Before ${Format.shortDate(data.window.date)}"
        data.window != null -> TableModes.frame(data.now, data.all, data.rounds).let { f ->
            listOfNotNull(f.header ?: "As it stands", f.arrowsLabel?.let { "▲▼ $it" }).joinToString(" · ")
        }
        else -> listOfNotNull(roundHeader(data), view?.arrowsLabel?.let { "▲▼ $it" }).joinToString(" · ")
    }
    val bottomBar = LocalBottomBarPadding.current
    val toolbarShown = data != null && view?.preSeason != true && m != null
    // The pinned row's room animates instead of jumping the list when the main club's row scrolls off.
    val pinnedRoom by animateDpAsState(if (mainOff) 60.dp else 0.dp, PlTheme.motion.defaultSpatialSpec(), label = "pinnedRoom")

    RootScaffold(
        scroll = scroll,
        title = "Table",
        subtitle = subtitle,
        actions = {
            if (data != null && view?.preSeason != true) {
                // The time machine lives behind a top-bar action; open, its floating toolbar steps the matchweeks.
                IconButton(
                    onClick = { if (m != null) vm.closeMachine() else vm.openMachine(data.official.matchweek, data.official.matchweek, seed = data.official) },
                    modifier = Modifier.testTag("history").semantics { contentDescription = if (m != null) "Close the time machine" else "Time machine" },
                ) {
                    PlIcon(PlIcons.history, null, tint = if (m != null) PlTheme.colors.primary else PlTheme.colors.onSurfaceVariant)
                }
            }
            AlertsAction()
        },
        banner = if (load.stale) ({ StaleBanner(load.updatedAt) }) else null,
    ) { padding ->
        com.plbox.app.ui.components.PlPullToRefresh(
            refreshing = load.refreshing,
            onRefresh = { vm.refresh() },
            topInset = padding.calculateTopPadding(),
        ) {
            LazyColumn(
                Modifier.fillMaxSize().testTag("table"),
                state = list,
                contentPadding = PaddingValues(
                    top = padding.calculateTopPadding(),
                    bottom = bottomBar + Space.listEnd + (if (toolbarShown) ToolbarRoom else 0.dp) + pinnedRoom,
                ),
            ) {
                item(key = "controls", contentType = "controls") {
                    Controls(
                        split = split,
                        onSplit = { split = it },
                        splitsAvailable = machineSplits,
                        window = data?.window != null && m == null,
                        beforeToday = beforeToday,
                        onBeforeToday = { beforeToday = it },
                        modifier = Modifier.padding(horizontal = Space.screen, vertical = Space.s),
                    )
                }
                stickyHeader(key = "columns", contentType = "columns") { ColumnsHeader() }
                when {
                    view == null && load.failed -> item(key = "error") {
                        ErrorCard(load.error ?: "Couldn't load the table", vm::refresh, Modifier.padding(horizontal = Space.screen, vertical = Space.s))
                    }
                    view == null -> items(20) { i ->
                        val (top, bottom) = radii(i, 20, Split.Overall)
                        Skeleton(
                            Modifier.padding(horizontal = Space.screen).padding(top = gapAbove(i, 20, Split.Overall)).fillMaxWidth().height(60.dp),
                            RoundedCornerShape(top, top, bottom, bottom),
                        )
                    }
                    else -> {
                        itemsIndexed(view.lines, key = { _, l -> l.club.id }, contentType = { _, _ -> "row" }) { i, line ->
                            val (top, bottom) = radii(i, view.lines.size, view.split)
                            TableRowItem(
                                line = line,
                                split = view.split,
                                top = top,
                                bottom = bottom,
                                expanded = expanded == line.club.id,
                                showLeader = view.split == Split.Overall && line.position == 1 && !view.preSeason,
                                onToggle = { expanded = if (expanded == line.club.id) null else line.club.id },
                                modifier = Modifier
                                    .animateItem()
                                    .padding(horizontal = Space.screen)
                                    .padding(top = gapAbove(i, view.lines.size, view.split)),
                            )
                        }
                        if (view.split == Split.Overall && !view.preSeason) {
                            item(key = "legend", contentType = "legend") { Legend(Modifier.animateItem()) }
                        }
                        if (!view.preSeason && data != null) {
                            item(key = "race", contentType = "race") {
                                val upTo = data.official.matchweek
                                LaunchedEffect(upTo) { vm.loadRace(upTo) }
                                val clubs = remember(data.official) { data.official.rows.map { it.club } }
                                val defaults = remember(data.official, main) { raceDefaults(clubs, main) }
                                val chips = remember(clubs, defaults) { raceChips(clubs, defaults) }
                                PointsRaceCard(race, chips, defaults, Modifier.animateItem().padding(horizontal = Space.screen).padding(top = Space.xxl), marker = m?.n)
                            }
                        }
                    }
                }
            }

            Column(
                Modifier.align(Alignment.BottomCenter).padding(bottom = bottomBar + Space.l),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                val v = view
                val mainLine = main?.let { id -> v?.lines?.firstOrNull { it.club.id == id } }
                AnimatedVisibility(
                    visible = mainOff && mainLine != null,
                    enter = slideInVertically(PlTheme.motion.defaultSpatialSpec()) { it } + fadeIn(PlTheme.motion.defaultEffectsSpec()),
                    exit = slideOutVertically(PlTheme.motion.fastSpatialSpec()) { it } + fadeOut(PlTheme.motion.fastEffectsSpec()),
                ) {
                    if (mainLine != null && v != null) {
                        PinnedRow(mainLine, Modifier.padding(horizontal = Space.screen)) {
                            scope.launch {
                                val i = v.index(mainLine.club.id) + 2
                                if (reduced) list.scrollToItem(i, -list.layoutInfo.viewportSize.height / 3)
                                else list.animateScrollToItem(i, -list.layoutInfo.viewportSize.height / 3)
                                expanded = mainLine.club.id
                            }
                        }
                    }
                }
                AnimatedVisibility(
                    visible = toolbarShown && data != null,
                    enter = slideInVertically(PlTheme.motion.defaultSpatialSpec()) { it } + fadeIn(PlTheme.motion.defaultEffectsSpec()),
                    exit = slideOutVertically(PlTheme.motion.fastSpatialSpec()) { it } + fadeOut(PlTheme.motion.fastEffectsSpec()),
                ) {
                    if (data != null) {
                        TimeMachineToolbar(
                            open = true,
                            n = m?.n ?: data.official.matchweek,
                            latest = data.official.matchweek,
                            loading = m?.loading == true,
                            onToggle = { on -> if (!on) vm.closeMachine() },
                            onStep = { n -> vm.openMachine(n, data.official.matchweek, seed = data.official) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Outside a day window (A14): "After matchweek 13" only once every non-postponed match of that round is full time,
 * else "Matchweek 13 · 1 to play".
 */
private fun roundHeader(d: Standings): String {
    val (n, left) = TableModes.roundToPlay(d.now, d.all, d.rounds) ?: return "After matchweek ${d.official.matchweek}"
    return if (left > 0) "Matchweek $n · $left to play" else "After matchweek $n"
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
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        SegmentedButtonRow(
            segments = Split.entries.mapIndexed { i, s ->
                Segment(s.label, "split-${s.label.lowercase()}", enabled = i == 0 || splitsAvailable, disabledHint = "Not available for past matchweeks")
            },
            selected = split.ordinal,
            onSelect = { onSplit(Split.entries[it]) },
            fill = true,
        )
        AnimatedVisibility(window, enter = expandVertically(PlTheme.motion.defaultSpatialSpec()) + fadeIn(PlTheme.motion.defaultEffectsSpec()), exit = shrinkVertically(PlTheme.motion.fastSpatialSpec()) + fadeOut(PlTheme.motion.fastEffectsSpec())) {
            SegmentedButtonRow(
                segments = listOf(Segment("Live", "moment-live"), Segment("Before today", "moment-before-today")),
                selected = if (beforeToday) 1 else 0,
                onSelect = { onBeforeToday(it == 1) },
                modifier = Modifier.padding(top = Space.s),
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

/** The main club's mini row (the shared 52 dp compact row), pinned above the bar while its row is off screen. */
@Composable
private fun PinnedRow(line: TableLine, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = PlTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().testTag("pinned-row"),
        shape = RoundedCornerShape(Radii.tile),
        color = colors.followTint,
        shadowElevation = 3.dp,
    ) {
        TableRowCompact(
            position = line.label, club = line.club, movement = line.movement,
            played = line.record.played, goalDifference = line.record.goalDifference, points = line.record.points,
            followed = true,
        )
    }
}

/**
 * The time machine (design.md 3.3): an ink `HorizontalFloatingToolbar` with a trailing `history` toggle; open,
 * it grows "‹ After MW 13 ›" (stepping loads MW_STANDINGS(N), cached forever, and the rows animate).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TimeMachineToolbar(
    open: Boolean,
    n: Int,
    latest: Int,
    loading: Boolean,
    onToggle: (Boolean) -> Unit,
    onStep: (Int) -> Unit,
) {
    val colors = PlTheme.colors
    val enter = PlTheme.motion.defaultSpatialSpec<androidx.compose.ui.unit.IntSize>()
    val exit = PlTheme.motion.fastSpatialSpec<androidx.compose.ui.unit.IntSize>()
    val fadeSpec = PlTheme.motion.defaultEffectsSpec<Float>()
    HorizontalFloatingToolbar(
        expanded = true,
        colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(
            toolbarContainerColor = colors.ink,
            toolbarContentColor = colors.onInk,
            fabContainerColor = colors.ink,
            fabContentColor = colors.onInk,
        ),
        expandedShadowElevation = 3.dp,
        collapsedShadowElevation = 3.dp,
        modifier = Modifier.testTag("time-machine"),
    ) {
        CompositionLocalProvider(LocalBackdrop provides Backdrop.Colour, LocalContentColor provides colors.onInk) {
            AnimatedVisibility(open, enter = expandHorizontally(enter) + fadeIn(fadeSpec), exit = shrinkHorizontally(exit) + fadeOut(fadeSpec)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onStep(n - 1) }, enabled = n > 1, modifier = Modifier.testTag("machine-back")) {
                        PlIcon(PlIcons.chevronRight, "Previous matchweek", Modifier.rotate(180f), tint = if (n > 1) colors.onInk else colors.onInkVariant)
                    }
                    AnimatedContent(
                        targetState = n,
                        transitionSpec = { fadeIn(fadeSpec) togetherWith fadeOut(fadeSpec) },
                        label = "machine",
                    ) { shown ->
                        Text(
                            "After MW $shown",
                            style = PlTheme.typography.labelLarge,
                            color = if (loading) colors.onInkVariant else colors.onInk,
                            modifier = Modifier.width(96.dp),
                            textAlign = TextAlign.Center,
                        )
                    }
                    IconButton(onClick = { onStep(n + 1) }, enabled = n < latest, modifier = Modifier.testTag("machine-next")) {
                        PlIcon(PlIcons.chevronRight, "Next matchweek", tint = if (n < latest) colors.onInk else colors.onInkVariant)
                    }
                    Spacer(Modifier.width(4.dp))
                }
            }
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (open) colors.volt else colors.ink)
                    .clickable(onClickLabel = if (open) "Back to the live table" else "Time machine") { onToggle(!open) }
                    .semantics { contentDescription = if (open) "Close the time machine" else "Time machine" }
                    .testTag("history"),
                contentAlignment = Alignment.Center,
            ) {
                PlIcon(PlIcons.history, null, size = 24.dp, tint = if (open) colors.onVolt else colors.onInk)
            }
        }
    }
}

/** The points race's default highlights: the leader and the main club, once each (the main club can be the leader). */
internal fun raceDefaults(clubs: List<Club>, main: String?): List<String> =
    listOfNotNull(clubs.firstOrNull()?.id, main?.takeIf { id -> clubs.any { it.id == id } }).distinct()

/** The race's chip row: the highlighted clubs first, so the main club's chip is on screen, then everyone else; ids unique. */
internal fun raceChips(clubs: List<Club>, defaults: List<String>): List<Club> =
    (defaults.mapNotNull { id -> clubs.firstOrNull { it.id == id } } + clubs.filter { it.id !in defaults }).distinctBy { it.id }
