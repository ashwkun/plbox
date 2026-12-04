package com.plbox.app.ui.stats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.carousel.HorizontalUncontainedCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.R
import com.plbox.app.app
import com.plbox.app.data.Board
import com.plbox.app.data.BoardMath
import com.plbox.app.data.ClubBoard
import com.plbox.app.data.MonthAwards
import com.plbox.app.data.PlayerBoard
import com.plbox.app.data.pl.PlApi
import com.plbox.app.model.ClubLeader
import com.plbox.app.model.Leader
import com.plbox.app.ui.Load
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.components.StaleBanner
import com.plbox.app.ui.components.plAnimateItem
import com.plbox.app.ui.feedViewModel
import com.plbox.app.ui.nav.AlertsAction
import com.plbox.app.ui.nav.OnReselect
import com.plbox.app.ui.nav.RootScaffold
import com.plbox.app.ui.nav.SearchAction
import com.plbox.app.ui.nav.Tab
import com.plbox.app.ui.nav.rememberRootScroll
import com.plbox.app.ui.nav.rootPadding
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape
import com.plbox.app.ui.theme.rememberReducedMotion

/** Shared-element origins for the Stats tab (one per list, foundation-api "Shared elements"). */
private object From {
    const val AWARDS = "stats-awards"
    const val PODIUM = "stats-podium"
    const val BOARD = "stats-board"
    const val CLUB_PODIUM = "stats-club-podium"
    const val CLUBS = "stats-clubs"
}

/** "2026/27". */
internal val seasonLabel: String get() = "${PlApi.SEASON}/${(PlApi.SEASON + 1) % 100}"

/**
 * The Stats tab (design.md 3.4), route `stats/{board?}`.
 *
 * Fixed signature (the shell calls it): [board] selects a board — a player sort or key (`goals`, `goal_assists` or
 * `assists`, `clean_sheets`, `yellow_cards`, `total_red_cards` or `red_cards`, and the extra `chances`, `shots`,
 * `saves`, `tackles`) or `clubs:<key>` — or null for Goals.
 *
 * Top to bottom: the Players | Clubs ButtonGroup; for players, Player of the Month (carousel of AwardCards), the
 * board chips, the Podium (ranks 1–3) and LeaderRows (4–25, "Show top 50"); for clubs, the chips, the club Podium,
 * ClubLeaderRows with the league average, and the Finishing card under Goals and xG. Changing board keeps rows by
 * player or club, so people on both boards slide to their new place while values count to their new numbers.
 */
@Composable
fun StatsScreen(board: String?) {
    val context = LocalContext.current
    val vm = feedViewModel { StatsViewModel(context.app) }
    val initial = remember(board) { Board.parse(board) }
    var route by rememberSaveable(board) { mutableStateOf(initial.route) }
    var lastPlayers by rememberSaveable(board) { mutableStateOf((initial as? Board.Players)?.board?.key ?: PlayerBoard.Goals.key) }
    var lastClubs by rememberSaveable(board) { mutableStateOf((initial as? Board.Clubs)?.board?.key ?: ClubBoard.Goals.key) }
    val selected = remember(route) { Board.parse(route) }
    fun select(b: Board) {
        route = b.route
        when (b) {
            is Board.Players -> lastPlayers = b.board.key
            is Board.Clubs -> lastClubs = b.board.key
        }
    }

    val mw by vm.matchweek.state.collectAsStateWithLifecycle()
    val awards by vm.awards.state.collectAsStateWithLifecycle()
    val clubs by vm.clubs.state.collectAsStateWithLifecycle()

    // Player board feeds: the 25-row board, and the 50-row one once "Show top 50" is tapped.
    val playerBoard = (selected as? Board.Players)?.board
    var limit by rememberSaveable(route) { mutableIntStateOf(StatsViewModel.LIMIT) }
    val baseFeed = remember(playerBoard) { playerBoard?.let { vm.board(it, StatsViewModel.LIMIT) } }
    val moreFeed = remember(playerBoard, limit) { if (playerBoard != null && limit > StatsViewModel.LIMIT) vm.board(playerBoard, limit) else null }
    val base = baseFeed?.state?.collectAsStateWithLifecycle()?.value
    val more = moreFeed?.state?.collectAsStateWithLifecycle()?.value
    LaunchedEffect(playerBoard) { playerBoard?.let(vm::warmNeighbours) }
    // A board switch keeps the previous board on screen, dimmed to 60 %, until the new one arrives (A28); rows
    // then move to their new places by player key instead of flashing a skeleton.
    val current = more?.value ?: base?.value
    var held by remember { mutableStateOf<Pair<PlayerBoard, List<Leader>>?>(null) }
    LaunchedEffect(playerBoard, current) { if (playerBoard != null && current != null) held = playerBoard to current }
    val waiting = playerBoard != null && current == null && base?.failed != true && held != null
    val dim by androidx.compose.animation.core.animateFloatAsState(if (waiting) 0.6f else 1f, PlTheme.motion.fastEffectsSpec(), label = "boardDim")

    // The podium rises once, on the tab's first entry (A13): the flag lives above the board's AnimatedContent and
    // the lazy item, so a board switch, a Players | Clubs switch or a return to the tab never replays it.
    val podiumRisen = rememberSaveable { mutableStateOf(false) }

    val scroll = rememberRootScroll()
    OnReselect(Tab.Stats) { scroll.toTop() }
    val subtitle = mw.value?.let { "$seasonLabel · after matchweek $it" } ?: seasonLabel
    val shown: Load<*>? = if (selected is Board.Clubs) clubs else (more?.takeIf { it.value != null } ?: base)
    val refreshing = shown?.refreshing == true || awards.refreshing

    RootScaffold(
        title = "Stats",
        subtitle = subtitle,
        actions = { SearchAction(); AlertsAction() },
        scroll = scroll,
        banner = if (shown?.stale == true) ({ StaleBanner(shown.updatedAt) }) else null,
    ) { padding ->
        val pull = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { vm.refresh() },
            state = pull,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                PullToRefreshDefaults.LoadingIndicator(
                    state = pull,
                    isRefreshing = refreshing,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = padding.calculateTopPadding()),
                )
            },
        ) {
            LazyColumn(state = scroll.list, contentPadding = rootPadding(padding), modifier = Modifier.fillMaxSize()) {
                item("mode", contentType = "mode") {
                    ModeToggle(
                        players = selected is Board.Players,
                        onPlayers = { select(Board.parse(lastPlayers)) },
                        onClubs = { select(Board.parse("clubs:$lastClubs")) },
                    )
                }
                when (selected) {
                    is Board.Players -> {
                        awardsSection(awards)
                        item("chips", contentType = "chips") {
                            BoardChips(PlayerBoard.entries, selected.board, { it.chip }, { it.key }) { select(Board.Players(it)) }
                        }
                        playerBoardSection(
                            selected.board, base, more, limit,
                            onMore = { limit = StatsViewModel.MORE }, onRetry = { baseFeed?.refresh() },
                            held = held.takeIf { waiting }, dim = { dim }, risen = podiumRisen,
                        )
                    }
                    is Board.Clubs -> {
                        item("chips", contentType = "chips") {
                            BoardChips(ClubBoard.entries, selected.board, { it.chip }, { it.key }) { select(Board.Clubs(it)) }
                        }
                        clubBoardSection(selected.board, clubs, onRetry = { vm.clubs.refresh() }, risen = podiumRisen)
                    }
                }
            }
        }
    }
}

/** Players | Clubs: the shared SegmentedButtonRow (40 dp, full width). */
@Composable
private fun ModeToggle(players: Boolean, onPlayers: () -> Unit, onClubs: () -> Unit) {
    com.plbox.app.ui.components.SegmentedButtonRow(
        segments = listOf(
            com.plbox.app.ui.components.Segment("Players", "stats-players"),
            com.plbox.app.ui.components.Segment("Clubs", "stats-clubs"),
        ),
        selected = if (players) 0 else 1,
        onSelect = { if (it == 0) onPlayers() else onClubs() },
        modifier = Modifier.padding(horizontal = Space.screen).padding(top = Space.xs),
        fill = true,
    )
}

/** Single-select filter chips (the shared PlFilterChip) in a scrolling row; the selected chip is brought into view. */
@Composable
private fun <T> BoardChips(all: List<T>, selected: T, label: (T) -> String, key: (T) -> String, onSelect: (T) -> Unit) {
    val state = rememberLazyListState()
    LaunchedEffect(selected) {
        val i = all.indexOf(selected)
        val visible = state.layoutInfo.visibleItemsInfo
        val fully = visible.firstOrNull { it.index == i }?.let { it.offset >= 0 && it.offset + it.size <= state.layoutInfo.viewportEndOffset }
        if (fully != true) state.animateScrollToItem((i - 1).coerceAtLeast(0))
    }
    LazyRow(
        state = state,
        contentPadding = PaddingValues(horizontal = Space.screen),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        modifier = Modifier.fillMaxWidth().padding(top = Space.l, bottom = Space.m),
    ) {
        items(all, key = key) { b ->
            com.plbox.app.ui.components.PlFilterChip(
                selected = b == selected,
                onClick = { onSelect(b) },
                label = label(b),
                modifier = Modifier.testTag("board-${key(b)}"),
            )
        }
    }
}

private fun LazyListScope.awardsSection(awards: Load<List<MonthAwards>>) {
    val list = awards.value
    when {
        list == null && awards.loading -> {
            item("awards-header", contentType = "header") { SectionHeader("Player of the Month", top = Space.xxl) }
            item("awards", contentType = "awards") {
                Row(Modifier.padding(horizontal = Space.screen), horizontalArrangement = Arrangement.spacedBy(Space.carouselGap)) {
                    AwardCardSkeleton()
                    AwardCardSkeleton()
                }
            }
        }
        !list.isNullOrEmpty() -> {
            item("awards-header", contentType = "header") { SectionHeader("Player of the Month", top = Space.xxl) }
            item("awards", contentType = "awards") {
                val state = rememberCarouselState { list.size }
                HorizontalUncontainedCarousel(
                    state = state,
                    itemWidth = AwardCardSpec.compactWidth,
                    itemSpacing = Space.carouselGap,
                    contentPadding = PaddingValues(horizontal = Space.screen),
                    modifier = Modifier.fillMaxWidth().height(AwardCardSpec.height),
                ) { i ->
                    AwardCard(list[i], From.AWARDS, Modifier.maskClip(androidx.compose.foundation.shape.RoundedCornerShape(com.plbox.app.ui.theme.Radii.card)))
                }
            }
        }
        // No awards yet (August) or AWARDS failed: the section is left out; the board below carries its own states.
        else -> Unit
    }
}

private data class PodiumTop<T>(val key: String, val rows: List<T>)

private fun LazyListScope.playerBoardSection(
    board: PlayerBoard,
    base: Load<List<Leader>>?,
    more: Load<List<Leader>>?,
    limit: Int,
    onMore: () -> Unit,
    onRetry: () -> Unit,
    held: Pair<PlayerBoard, List<Leader>>? = null,
    dim: () -> Float = { 1f },
    risen: MutableState<Boolean>,
) {
    val fresh = more?.value ?: base?.value
    // While a switched-to board loads, the previous one stays (dimmed) in its place.
    val board = if (fresh == null && held != null) held.first else board
    val data = fresh ?: held?.second
    val faded = Modifier.graphicsLayer { alpha = dim() }
    when {
        data == null && base?.failed == true -> item("board-error", contentType = "error") {
            ErrorCard(base.error ?: "Couldn't load the leaderboard", onRetry, Modifier.padding(horizontal = Space.screen))
        }
        data == null -> boardSkeleton(club = false, risen)
        else -> {
            val rows = BoardMath.visible(data)
            if (rows.isEmpty()) {
                item("board-empty", contentType = "empty") { EmptyState(R.drawable.ic_leaderboard, board.empty) }
                return
            }
            val ranks = rows.map { it.rank }
            val podium = BoardMath.hasPodium(rows)
            if (podium) {
                podiumItem("podium", PodiumTop(board.key, rows.take(3)), risen, faded) { top, play -> PlayerPodium(top.rows, board, From.PODIUM, Modifier.padding(top = Space.xs), ranks, play) }
            }
            val list = if (podium) rows.drop(3) else rows
            val top = rows.first().value
            val hasMore = limit < StatsViewModel.MORE && data.size >= StatsViewModel.LIMIT && rows.size >= StatsViewModel.LIMIT
            val count = list.size + if (hasMore) 1 else 0
            if (list.isNotEmpty()) item("rows-gap", contentType = "gap") { Box(Modifier.height(Space.m)) }
            itemsIndexed(list, key = { _, l -> "p:${l.player.id}" }, contentType = { _, _ -> "leader" }) { i, l ->
                LeaderRow(
                    leader = l,
                    rankLabel = BoardMath.rankLabel(l.rank, ranks),
                    board = board,
                    top = top,
                    shape = groupShape(i, count),
                    index = i,
                    from = From.BOARD,
                    modifier = plAnimateItem().then(faded).padding(horizontal = Space.screen).padding(bottom = Space.groupGap),
                )
            }
            if (hasMore) item("more", contentType = "more") {
                ShowMoreRow(
                    "Show top ${StatsViewModel.MORE}",
                    loading = more != null && more.value == null && more.loading,
                    shape = groupShape(count - 1, count),
                    onClick = onMore,
                    modifier = plAnimateItem().padding(horizontal = Space.screen),
                )
            }
            if (more?.failed == true) item("more-error", contentType = "error") {
                ErrorCard(more.error ?: "Couldn't load the top ${StatsViewModel.MORE}", onMore, Modifier.padding(horizontal = Space.screen).padding(top = Space.s))
            }
        }
    }
}

private fun LazyListScope.clubBoardSection(board: ClubBoard, clubs: Load<List<ClubLeader>>, onRetry: () -> Unit, risen: MutableState<Boolean>) {
    val data = clubs.value
    when {
        data == null && clubs.failed -> item("board-error", contentType = "error") {
            ErrorCard(clubs.error ?: "Couldn't load the club stats", onRetry, Modifier.padding(horizontal = Space.screen))
        }
        data == null -> boardSkeleton(club = true, risen)
        else -> {
            val rows = BoardMath.clubRows(data, board)
            val anyValue = rows.any { it.value > 0.0 }
            if (rows.isEmpty() || (!board.ascending && !anyValue)) {
                item("board-empty", contentType = "empty") { EmptyState(R.drawable.ic_leaderboard, "No ${board.chip.lowercase()} yet this season") }
                return
            }
            val ranks = rows.map { it.rank }
            podiumItem("club-podium", PodiumTop(board.key, rows.take(3)), risen) { top, play -> ClubPodium(top.rows, board, From.CLUB_PODIUM, Modifier.padding(top = Space.xs), ranks, play) }
            val list = rows.drop(3)
            val best = rows.first().value
            item("rows-gap", contentType = "gap") { Box(Modifier.height(Space.m)) }
            itemsIndexed(list, key = { _, r -> "c:${r.club.id}" }, contentType = { _, _ -> "club" }) { i, r ->
                ClubLeaderRow(
                    row = r,
                    rankLabel = BoardMath.rankLabel(r.rank, ranks),
                    board = board,
                    best = best,
                    shape = groupShape(i, list.size),
                    index = i,
                    from = From.CLUBS,
                    modifier = plAnimateItem().padding(horizontal = Space.screen).padding(bottom = Space.groupGap),
                )
            }
            BoardMath.leagueAverage(data, board)?.let { avg ->
                item("average", contentType = "caption") {
                    Text(
                        "League average ${board.format(avg)}",
                        style = PlTheme.typography.labelSmall,
                        color = PlTheme.colors.caption,
                        modifier = plAnimateItem().fillMaxWidth().padding(horizontal = Space.screen + Space.l, vertical = Space.s),
                    )
                }
            }
            if (board.finishing) {
                val finishing = BoardMath.finishing(data)
                if (finishing.isNotEmpty()) item("finishing", contentType = "finishing") {
                    FinishingCard(finishing, plAnimateItem().padding(top = Space.xxl))
                }
            }
        }
    }
}

/**
 * Loading (A28): the podium at its final heights and six well-colour rows, where the board will be. The podium
 * shares the real podium's item key, so data crossfades into place (BoardPodium) with no layout shift; the rows fade
 * out as the real rows fade in.
 */
private fun LazyListScope.boardSkeleton(club: Boolean, risen: MutableState<Boolean>) {
    podiumItem<Unit>(if (club) "club-podium" else "podium", null, risen) { _, _ -> }
    item("rows-gap", contentType = "gap") { Box(Modifier.height(Space.m)) }
    val n = 6
    items(n, key = { "skeleton-$it" }, contentType = { "skeleton" }) { i ->
        LeaderRowSkeleton(groupShape(i, n), club, plAnimateItem().padding(horizontal = Space.screen).padding(bottom = Space.groupGap))
    }
}

/**
 * The podium item, from one place so the skeleton and the board share the item's composition (same key, same
 * lambda) and the board crossfades over its skeleton. Players and clubs use different keys (different row types).
 */
private fun <T> LazyListScope.podiumItem(
    key: String,
    top: PodiumTop<T>?,
    risen: MutableState<Boolean>,
    modifier: Modifier = Modifier,
    content: @Composable (PodiumTop<T>, play: Boolean) -> Unit,
) {
    item(key, contentType = "podium") { BoardPodium(top, risen, modifier, content) }
}

/**
 * The podium swaps with its board: the new three slide in (a tenth of their height, fade) while the old fade out;
 * sizes animate. A null [top] is the loading skeleton (three panels at their final heights); data crossfades over
 * it in place. Only the first podium of the visit rises panel by panel ([risen], hoisted above this
 * AnimatedContent, A13); a board switch slides without a second rise. A cut with reduced motion.
 */
@Composable
private fun <T> BoardPodium(
    top: PodiumTop<T>?,
    risen: MutableState<Boolean>,
    modifier: Modifier = Modifier,
    content: @Composable (PodiumTop<T>, play: Boolean) -> Unit,
) {
    // Read once per podium: the first one composed with data plays; the flag then flips for every later one.
    if (top != null) LaunchedEffect(Unit) { risen.value = true }
    val reduced = rememberReducedMotion()
    val spatial = PlTheme.motion.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
    val effectsIn = PlTheme.motion.defaultEffectsSpec<Float>()
    val effectsOut = PlTheme.motion.fastEffectsSpec<Float>()
    AnimatedContent(
        targetState = top,
        contentKey = { it?.key ?: "skeleton" },
        modifier = modifier,
        transitionSpec = {
            when {
                reduced -> ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = null)
                initialState == null -> fadeIn(effectsIn) togetherWith fadeOut(effectsOut) using SizeTransform(clip = false)
                else -> (fadeIn(effectsIn) + slideInVertically(spatial) { it / 10 }) togetherWith fadeOut(effectsOut) using SizeTransform(clip = false)
            }
        },
        label = "podium",
    ) { t ->
        if (t == null) PodiumSkeleton(Modifier.padding(top = Space.xs))
        else {
            val play = remember { !risen.value }
            content(t, play)
        }
    }
}
