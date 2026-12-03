package com.plbox.app.ui.matches

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.app
import com.plbox.app.data.RoundPage
import com.plbox.app.model.AppClock
import com.plbox.app.model.Clubs
import com.plbox.app.model.LeagueRules
import com.plbox.app.model.MatchState
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.LiveDot
import com.plbox.app.ui.components.StaleBanner
import com.plbox.app.ui.feedViewModel
import com.plbox.app.ui.nav.AlertsAction
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.nav.LocalShellData
import com.plbox.app.ui.nav.OnReselect
import com.plbox.app.ui.nav.RootScaffold
import com.plbox.app.ui.nav.Tab
import com.plbox.app.ui.nav.rememberRootScroll
import com.plbox.app.ui.nav.rootPadding
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * The Matches tab (design.md 3.2, content.md 5.1), route `matches/{mw?}`.
 *
 * Pages are rounds (content.md A.2): a `HorizontalPager` of 38 synced with the [MatchweekScrubber]; the title is
 * "Matchweek N" over the round's date range. Under the scrubber, the All | My clubs | Live filter. Each page shows
 * Matchweek in numbers, day groups of ScoreLineRows, pointers for moved matches and, once complete, a link to the
 * table after it. [matchweek] opens that round; null opens the default round (content.md 5.1). Reselect scrolls to
 * the top, then returns to the default round.
 */
@Composable
fun MatchesScreen(matchweek: Int?) {
    val context = LocalContext.current
    val vm = feedViewModel("rounds") { RoundsViewModel(context.app) }
    val seasonLoad by vm.season.state.collectAsStateWithLifecycle()
    val liveLoad by vm.page.state.collectAsStateWithLifecycle()
    val highlightsLoad by vm.highlights.state.collectAsStateWithLifecycle()
    val settings = LocalSettings.current
    val season = seasonLoad.value
    val shellWeek = LocalShellData.current.value?.matchweek
    val reduced = rememberReducedMotion()
    val scope = rememberCoroutineScope()

    val start = (matchweek ?: shellWeek ?: 1).coerceIn(1, LeagueRules.MATCHWEEKS)
    val pager = rememberPagerState(initialPage = start - 1) { LeagueRules.MATCHWEEKS }
    val lists = remember { HashMap<Int, LazyListState>() }
    val opened = remember { HashSet<Int>() }
    val current = pager.currentPage + 1
    val list = lists.getOrPut(current) { LazyListState() }
    val scroll = rememberRootScroll(list)
    var filter by rememberSaveable { mutableStateOf(MatchFilter.All) }
    // The default round is applied once, when the season first arrives (only without a route argument).
    var defaulted by rememberSaveable { mutableStateOf(matchweek != null) }
    var appliedRoute by rememberSaveable { mutableIntStateOf(matchweek ?: 0) }

    LaunchedEffect(season?.defaultRound) {
        val d = season?.defaultRound ?: return@LaunchedEffect
        if (!defaulted) {
            defaulted = true
            if (pager.currentPage != d - 1) pager.scrollToPage(d - 1)
        }
    }
    LaunchedEffect(matchweek) {
        if (matchweek != null && matchweek != appliedRoute) {
            appliedRoute = matchweek
            pager.scrollToPage(matchweek.coerceIn(1, LeagueRules.MATCHWEEKS) - 1)
        }
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { vm.focus(it + 1) }
    }
    OnReselect(Tab.Matches) {
        val d = season?.defaultRound
        if (scroll.atTop && d != null && pager.currentPage != d - 1) {
            if (reduced) pager.scrollToPage(d - 1) else pager.animateScrollToPage(d - 1)
        } else {
            scroll.toTop()
        }
    }

    val now by produceState(AppClock.now()) {
        while (true) {
            delay(30_000)
            value = AppClock.now()
        }
    }
    val zone = remember { Format.zone() }
    val live = liveLoad.value
    val highlights = highlightsLoad.value.orEmpty()
    val currentView = remember(season, live, settings.followed, filter, current) {
        season?.let { PageView.of(it.page(current), live?.takeIf { l -> l.round == current }?.matches.orEmpty(), settings.followed, filter, zone) }
    }
    val liveNow = currentView?.live ?: 0
    LaunchedEffect(liveNow, filter) { if (filter == MatchFilter.Live && liveNow == 0) filter = MatchFilter.All }
    LaunchedEffect(settings.followed.isEmpty()) { if (filter == MatchFilter.Mine && settings.followed.isEmpty()) filter = MatchFilter.All }

    val liveRounds = remember(season, live) {
        val base = season?.live.orEmpty()
        if (live == null) base else if (live.matches.values.any { it.isLive }) base + live.round else base - live.round
    }
    val stale = seasonLoad.stale || liveLoad.stale

    RootScaffold(
        scroll = scroll,
        title = Format.matchweek(current),
        subtitle = season?.page(current)?.let { dateRange(it, zone) },
        actions = { AlertsAction() },
        banner = if (stale) ({ StaleBanner(liveLoad.updatedAt ?: seasonLoad.updatedAt) }) else null,
    ) { padding ->
        val inner = rootPadding(padding)
        Column(Modifier.fillMaxSize().padding(top = inner.calculateTopPadding())) {
            MatchweekScrubber(
                selected = current,
                stateOf = { n ->
                    when {
                        season == null -> TokenState.Future
                        n == season.defaultRound -> TokenState.Current
                        n < season.defaultRound -> TokenState.Past
                        else -> TokenState.Future
                    }
                },
                live = liveRounds,
                onSelect = { n -> scope.launch { if (reduced) pager.scrollToPage(n - 1) else pager.animateScrollToPage(n - 1) } },
            )
            FilterRow(
                filter = filter,
                onFilter = { filter = it },
                live = liveNow,
                canMine = settings.followed.isNotEmpty(),
                modifier = Modifier.padding(horizontal = Space.screen).padding(bottom = Space.xs),
            )
            HorizontalPager(
                state = pager,
                key = { it + 1 },
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxSize().testTag("matches-pager"),
            ) { index ->
                val n = index + 1
                val pageLive = live?.takeIf { it.round == n }
                val view = remember(season, pageLive, settings.followed, filter) {
                    season?.let { PageView.of(it.page(n), pageLive?.matches.orEmpty(), settings.followed, filter, zone) }
                }
                val mineNext = remember(season, settings.followed, settings.main, n) {
                    season?.let { s -> nextForMine(s, n, settings.followed, settings.main) }
                }
                RoundPageList(
                    view = view,
                    error = seasonLoad.error,
                    onRetry = vm::refresh,
                    live = pageLive,
                    highlights = highlights,
                    filter = filter,
                    state = lists.getOrPut(n) { LazyListState() },
                    contentPadding = PaddingValues(bottom = inner.calculateBottomPadding()),
                    now = now,
                    mineNext = mineNext,
                    onGoTo = { r -> scope.launch { if (reduced) pager.scrollToPage(r - 1) else pager.animateScrollToPage(r - 1) } },
                    onShowAll = { filter = MatchFilter.All },
                    onOpened = { opened += n },
                    opened = n in opened,
                )
            }
        }
    }
}

/** "Tue 1 – Thu 3 Dec", "Sat 28 Nov – Mon 7 Dec", "Sat 5 Dec" (device zone) for a page's kick-offs. */
internal fun dateRange(page: RoundPage, zone: ZoneId): String? {
    val first = page.first?.atZone(zone)?.toLocalDate() ?: return null
    val last = page.last?.atZone(zone)?.toLocalDate() ?: first
    if (first == last) return Format.shortDate(first)
    val day = java.time.format.DateTimeFormatter.ofPattern("EEE d", java.util.Locale.UK)
    return if (first.month == last.month && first.year == last.year) {
        "${day.format(first)} ${Format.DASH} ${Format.shortDate(last)}"
    } else {
        "${Format.shortDate(first)} ${Format.DASH} ${Format.shortDate(last)}"
    }
}

/** The next match of a followed club after round [n], for the "My clubs" empty state. */
private fun nextForMine(s: SeasonRounds, n: Int, followed: Set<String>, main: String?): NextForMine? {
    if (followed.isEmpty()) return null
    val next = s.pages.drop(n).asSequence().flatMap { it.matches.asSequence() }
        .filter { it.state == MatchState.Scheduled && (it.home.club.id in followed || it.away.club.id in followed) }
        .minByOrNull { it.kickoff }
    val name = if (followed.size == 1) (main ?: followed.first()).let { Clubs.get(it).shortName } else null
    val round = next?.let { m -> s.pages.firstOrNull { p -> p.matches.any { it.id == m.id } }?.number }
    return NextForMine(name, next?.kickoff?.let(Format::date), round)
}

/**
 * The filter (design.md 3.2): a connected ButtonGroup "All" | "My clubs" | "Live 3". "Live" exists only while a
 * match of the page is live; "My clubs" is disabled with a tooltip until a club is followed.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FilterRow(filter: MatchFilter, onFilter: (MatchFilter) -> Unit, live: Int, canMine: Boolean, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val toggles = ToggleButtonDefaults.colors(
        containerColor = colors.well,
        contentColor = colors.onSurface,
        checkedContainerColor = colors.ink,
        checkedContentColor = colors.onInk,
        disabledContainerColor = colors.well,
        disabledContentColor = colors.onSurfaceVariant.copy(alpha = 0.6f),
    )
    val options = buildList {
        add(MatchFilter.All)
        add(MatchFilter.Mine)
        if (live > 0) add(MatchFilter.Live)
    }
    Row(modifier.fillMaxWidth().testTag("matches-filter"), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { i, f ->
            val shapes = when (i) {
                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            val button: @Composable () -> Unit = {
                ToggleButton(
                    checked = filter == f,
                    onCheckedChange = { onFilter(f) },
                    enabled = f != MatchFilter.Mine || canMine,
                    shapes = shapes,
                    colors = toggles,
                    modifier = Modifier.height(40.dp).testTag("filter-${f.name.lowercase()}"),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                ) {
                    when (f) {
                        MatchFilter.All -> Text("All", style = PlTheme.typography.labelLarge)
                        MatchFilter.Mine -> Text("My clubs", style = PlTheme.typography.labelLarge)
                        MatchFilter.Live -> {
                            LiveDot(size = 6.dp, pulse = false, color = if (filter == f) colors.onInk else colors.live)
                            Spacer(Modifier.width(6.dp))
                            Text("Live $live", style = PlTheme.typography.labelLarge)
                        }
                    }
                }
            }
            if (f == MatchFilter.Mine && !canMine) {
                TooltipBox(
                    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                    tooltip = { PlainTooltip { Text("Follow a club in Alerts") } },
                    state = rememberTooltipState(),
                ) { button() }
            } else {
                button()
            }
        }
    }
}
