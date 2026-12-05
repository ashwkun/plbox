package com.plbox.app.ui.matches

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.runtime.collectAsState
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
    // E2: UK TV on the unplayed rows of the current and next round.
    val tv = rememberMatchesTv(context.app, season)
    val shellWeek = LocalShellData.current.value?.matchweek
    val reduced = rememberReducedMotion()
    val scope = rememberCoroutineScope()

    val start = (matchweek ?: shellWeek ?: 1).coerceIn(1, LeagueRules.MATCHWEEKS)
    val pager = rememberPagerState(initialPage = start - 1) { LeagueRules.MATCHWEEKS }
    // Per-round scroll positions and the rounds already opened live in the view-model, so coming back from a
    // match restores where the list was (and never replays the opening scroll or the entrance).
    val lists = vm.lists
    val opened = vm.opened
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

    // Re-read at once when a replay scene moves the clock.
    val epoch by com.plbox.app.ui.Reload.epoch.collectAsState()
    val now by produceState(AppClock.now(), epoch) {
        value = AppClock.now()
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
    val tableLoad by vm.table.state.collectAsStateWithLifecycle()
    val positions = remember(tableLoad.value) { tableLoad.value?.rows?.associate { it.club.id to it }.orEmpty() }

    RootScaffold(
        scroll = scroll,
        title = Format.matchweek(current),
        titleContent = {
            // The matchweek rolls vertically as the pager settles on another round (up for later, down for earlier).
            val spatial = PlTheme.motion.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
            val enterFade = PlTheme.motion.defaultEffectsSpec<Float>()
            val exitFade = PlTheme.motion.fastEffectsSpec<Float>()
            AnimatedContent(
                targetState = current,
                transitionSpec = {
                    val up = targetState > initialState
                    (slideInVertically(spatial) { if (up) it else -it } + fadeIn(enterFade)) togetherWith
                        (slideOutVertically(spatial) { if (up) -it else it } + fadeOut(exitFade))
                },
                label = "matchweekTitle",
            ) { n -> Text(Format.matchweek(n)) }
        },
        subtitle = season?.page(current)?.let { dateRange(it, zone) },
        actions = {
            // "My clubs" is the star: one selector row on the page instead of two.
            val mine = filter == MatchFilter.Mine
            androidx.compose.material3.IconButton(
                onClick = { filter = if (mine) MatchFilter.All else MatchFilter.Mine },
                enabled = settings.followed.isNotEmpty(),
                modifier = Modifier.testTag("filter-mine"),
            ) {
                com.plbox.app.ui.components.PlIcon(
                    if (mine) com.plbox.app.R.drawable.ic_star_fill else com.plbox.app.R.drawable.ic_star,
                    if (mine) "Showing my clubs only. Show all" else "Show my clubs only",
                    tint = if (mine) PlTheme.colors.primary else PlTheme.colors.onSurface,
                )
            }
            AlertsAction()
        },
        banner = if (stale) ({ StaleBanner(liveLoad.updatedAt ?: seasonLoad.updatedAt) }) else null,
    ) { padding ->
        val inner = rootPadding(padding)
        Column(Modifier.fillMaxSize().padding(top = inner.calculateTopPadding())) {
            MatchweekScrubber(
                selected = current,
                position = { pager.currentPage + pager.currentPageOffsetFraction },
                stateOf = { n ->
                    when {
                        season == null -> TokenState.Future
                        n == season.defaultRound -> TokenState.Current
                        n < season.defaultRound -> TokenState.Past
                        else -> TokenState.Future
                    }
                },
                // No live dots on the matchweek tokens: the rows carry the live state.
                live = emptySet(),
                onSelect = { n -> scope.launch { if (reduced) pager.scrollToPage(n - 1) else pager.animateScrollToPage(n - 1) } },
                caption = { n -> season?.page(n)?.let { tokenDates(it, zone) } },
            )
            com.plbox.app.ui.components.PlPullToRefresh(
                refreshing = liveLoad.refreshing || seasonLoad.refreshing || highlightsLoad.refreshing,
                onRefresh = { vm.refresh() },
            ) {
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
                    val active by remember(index) {
                        androidx.compose.runtime.derivedStateOf {
                            if (!pager.isScrollInProgress) pager.settledPage == index
                            else kotlin.math.abs(pager.currentPage + pager.currentPageOffsetFraction - index) < 1f
                        }
                    }
                    androidx.compose.runtime.CompositionLocalProvider(com.plbox.app.ui.components.LocalPageActive provides active, LocalMatchesTv provides tv) {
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
                        positions = positions,
                        onGoTo = { r -> scope.launch { if (reduced) pager.scrollToPage(r - 1) else pager.animateScrollToPage(r - 1) } },
                        onShowAll = { filter = MatchFilter.All },
                        onOpened = { opened += n },
                        opened = n in opened,
                    )
                    }
                }
                // A 12 dp fade under the filter row, so rows scroll out of sight instead of being cut.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(PlTheme.colors.surface, PlTheme.colors.surface.copy(alpha = 0f)))),
                )
            }
        }
    }
}

/** The selected token's caption: "5–7 Dec", "5 Dec", or the first day when the round spans two months ("28 Nov"). */
internal fun tokenDates(page: RoundPage, zone: ZoneId): String? {
    val first = page.first?.atZone(zone)?.toLocalDate() ?: return null
    val last = page.last?.atZone(zone)?.toLocalDate() ?: first
    val mon = java.time.format.DateTimeFormatter.ofPattern("MMM", java.util.Locale.UK)
    return when {
        first == last -> "${first.dayOfMonth} ${mon.format(first)}"
        first.month == last.month -> "${first.dayOfMonth}${Format.DASH}${last.dayOfMonth} ${mon.format(last)}"
        else -> "${first.dayOfMonth} ${mon.format(first)}"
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
 * The filter (design.md 3.2): the shared SegmentedButtonRow "All" | "My clubs" | "Live 3". "Live" exists only while
 * a match of the page is live; "My clubs" is disabled with a tooltip until a club is followed.
 */
