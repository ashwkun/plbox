package com.plbox.app.ui.match

import androidx.lifecycle.viewModelScope
import com.plbox.app.PlboxApp
import com.plbox.app.data.Settings
import com.plbox.app.data.clubForm
import com.plbox.app.data.matchcentre.CentreBuilder
import com.plbox.app.data.matchcentre.CentreInputs
import com.plbox.app.data.matchcentre.CentreMappers
import com.plbox.app.data.matchcentre.CentreModel
import com.plbox.app.data.matchcentre.CentreSource
import com.plbox.app.data.matchcentre.CentreTables
import com.plbox.app.data.matchcentre.CommentaryLine
import com.plbox.app.data.matchcentre.ContentFeedDto
import com.plbox.app.data.matchcentre.MomentumFacts
import com.plbox.app.data.matchcentre.TopPerformers
import com.plbox.app.model.AppClock
import com.plbox.app.model.Match
import com.plbox.app.model.MatchDetail
import com.plbox.app.ui.Feed
import com.plbox.app.ui.FeedViewModel
import com.plbox.app.ui.Load
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant

/** COMMENTARY's newest page(s) and MOMENTUM, polled together (30 s live). */
data class LiveFeed(
    val commentary: List<CommentaryLine>,
    /** `_next` of the last page loaded, or null when the archive is whole. */
    val next: String?,
    val momentum: MomentumFacts?,
)

/** STANDINGS and the season, for every derived table (60 s live). */
data class TablesFeed(val tables: CentreTables, val season: List<Match>)

/**
 * The Match centre's own feeds beside [MatchViewModel]'s MATCH detail (content.md 7.2): COMMENTARY newest first with
 * MOMENTUM, the match's CONTENT, the tables, FPL's top performers and LastXI. [model] derives the whole screen from
 * them on a background thread, so composition only lays it out.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MatchCentreViewModel(
    private val app: PlboxApp,
    val matchId: String,
    private val detail: StateFlow<Load<MatchDetail>>,
    private val cached: Match?,
) : FeedViewModel() {

    private val source = CentreSource(app.http, AppClock::now)

    /** The match as last seen: MATCH detail, else what the list it was opened from held. */
    private fun current(): Match? = detail.value.value?.match ?: cached ?: app.league.cachedMatch(matchId)

    /** Waits for the first MATCH detail (or its failure) so each feed knows the state it loads for. */
    private suspend fun awaitMatch(): Match? =
        current()?.takeIf { detail.value.value != null } ?: detail.first { it.value != null || !it.loading }.value?.match ?: current()

    // ---- COMMENTARY + MOMENTUM --------------------------------------------------------------------

    val live = Feed(viewModelScope, every = { _: LiveFeed ->
        val m = current()
        val now = AppClock.now()
        when {
            m == null -> null
            m.isLive -> Duration.ofSeconds(30)
            m.isUpcoming && Duration.between(now, m.kickoff) < Duration.ofHours(3) -> Duration.ofMinutes(1)
            m.isFinished && Duration.between(m.kickoff, now) < Duration.ofHours(5) -> Duration.ofMinutes(2)
            else -> null
        }
    }) { force -> loadLive(force) }

    private suspend fun loadLive(force: Boolean): LiveFeed = coroutineScope {
        val m = awaitMatch() ?: return@coroutineScope LiveFeed(emptyList(), null, null)
        // Never before kick-off: the feed holds only "Lineups are announced…" then (4.8).
        if (!m.started) return@coroutineScope LiveFeed(emptyList(), null, null)
        val held = live.state.value.value
        val momentum = async { runCatching { source.momentum(matchId) }.getOrNull() ?: held?.momentum }
        val commentary = if (m.isFinished || m.abandoned) {
            // The archive is fixed once FT has passed: read it whole, once.
            if (!force && held != null && held.next == null && held.commentary.isNotEmpty() && held.commentary.any { it.type == "end 14" }) {
                held.commentary to null
            } else {
                source.allCommentary(matchId).let { it.lines to it.next }
            }
        } else {
            val page = source.commentary(matchId)
            page.lines to page.next
        }
        LiveFeed(commentary.first, commentary.second, momentum.await())
    }

    /** Older COMMENTARY pages the user has scrolled to (live, where the first poll returns only the newest 100). */
    private data class Older(val lines: List<CommentaryLine> = emptyList(), val next: String? = null, val started: Boolean = false)
    private val older = MutableStateFlow(Older())
    private val paging = Mutex()
    val loadingMore = MutableStateFlow(false)

    /** COMMENTARY's next page back in time (infinite scroll, `_next`). */
    fun loadMore() {
        val o = older.value
        val next = if (o.started) o.next else live.state.value.value?.next
        if (next == null || loadingMore.value) return
        viewModelScope.launch {
            paging.withLock {
                loadingMore.value = true
                try {
                    val page = source.commentary(matchId, next)
                    older.value = Older(CentreMappers.newestFirst(older.value.lines + page.lines), page.next, started = true)
                } catch (_: Exception) {
                    // The list keeps what it has; scrolling to the end again retries.
                } finally {
                    loadingMore.value = false
                }
            }
        }
    }

    // ---- CONTENT ------------------------------------------------------------------------------------

    val content = Feed(viewModelScope, every = { _: ContentFeedDto? ->
        val m = current()
        val now = AppClock.now()
        when {
            m == null -> null
            m.isLive -> Duration.ofMinutes(10)
            m.isFinished && Duration.between(m.kickoff, now) < Duration.ofHours(5) -> Duration.ofMinutes(5)
            else -> null
        }
    }) { _ ->
        val m = awaitMatch()
        // Preview owns pre-match reading; the centre needs CONTENT from kick-off (live blog, highlights, report, why).
        if (m == null || (!m.started && m.state != com.plbox.app.model.MatchState.Postponed && Duration.between(m.kickoff, AppClock.now()) < Duration.ofHours(3))) null
        else runCatching { source.content(matchId) }.getOrNull()
    }

    // ---- Tables ---------------------------------------------------------------------------------------

    val tables = Feed(viewModelScope, every = { _: TablesFeed ->
        val m = current()
        when {
            m == null -> null
            m.isLive -> Duration.ofSeconds(60)
            m.isUpcoming && Duration.between(AppClock.now(), m.kickoff) < Duration.ofHours(12) -> Duration.ofMinutes(5)
            else -> null
        }
    }) { force ->
        val league = app.league
        val m = awaitMatch()
        coroutineScope {
            val table = async { league.table(force) }
            // The current round fresh, so AsItStands counts every score of the day.
            m?.let { runCatching { league.matchweek(it.matchweek, force) } }
            val season = league.overlay(league.season.all())
            TablesFeed(CentreTables(table.await(), season), season)
        }
    }

    // ---- FPL top performers (after FT) -----------------------------------------------------------------

    val fpl = Feed(viewModelScope, every = { t: TopPerformers? ->
        val m = current()
        if (m != null && m.isFinished && (t == null || t.provisional) && Duration.between(m.kickoff, AppClock.now()) < Duration.ofDays(2)) Duration.ofMinutes(15) else null
    }) { _ ->
        val m = awaitMatch()
        if (m == null || !m.isFinished || m.abandoned) return@Feed null
        runCatching {
            coroutineScope {
                val boot = async { source.fplBootstrap() }
                val fixture = source.fplFixtures(m.matchweek).firstOrNull { it.code.toString() == m.id }
                CentreMappers.topPerformers(fixture, boot.await(), m.home.club.id, m.away.club.id, m.home.score, m.away.score)
            }
        }.getOrNull()
    }

    // ---- LastXI (A.2), for the XIs-as-text change marks ------------------------------------------------

    val lastXi = Feed(viewModelScope) { _ ->
        val m = awaitMatch() ?: return@Feed emptyMap<String, Set<String>>()
        if (m.isFinished || m.abandoned) return@Feed emptyMap()
        coroutineScope {
            listOf(m.home.club.id, m.away.club.id).map { club ->
                async {
                    runCatching {
                        val last = app.league.clubForm(club).firstOrNull { it.kickoff.isBefore(m.kickoff) && it.isFinished && it.id != m.id }
                            ?: return@runCatching null
                        val (h, a) = app.league.lineups(last)
                        val xi = (if (last.home.club.id == club) h else a)?.let(CentreBuilder::starters)
                        xi?.takeIf { it.size >= 11 }?.let { club to it }
                    }.getOrNull()
                }
            }.mapNotNull { it.await() }.toMap()
        }
    }

    /** A clock for countdowns, the 2-minute pin and the "Back about" line (30 s). */
    private val tick = Feed(viewModelScope, every = { _: Instant -> Duration.ofSeconds(30) }) { _ -> AppClock.now() }

    override val feeds = listOf(live, content, tables, fpl, lastXi, tick)

    // ---- The screen model ----------------------------------------------------------------------------

    private val settings = MutableStateFlow(Settings())
    init {
        viewModelScope.launch { app.prefs.settings.collect { settings.value = it } }
    }

    private data class Sources(
        val detail: Load<MatchDetail>,
        val live: Load<LiveFeed>,
        val content: Load<ContentFeedDto?>,
        val tables: Load<TablesFeed>,
        val fpl: Load<TopPerformers?>,
    )

    private data class Extras(
        val sources: Sources,
        val lastXi: Load<Map<String, Set<String>>>,
        val settings: Settings,
        val clock: Load<Instant>,
        val older: Older,
    )

    private val sources = combine(detail, live.state, content.state, tables.state, fpl.state) { d, l, c, t, f -> Sources(d, l, c, t, f) }

    val model: StateFlow<CentreModel?> = combine(sources, lastXi.state, settings, tick.state, older) { s, xi, set, clock, o -> Extras(s, xi, set, clock, o) }
        .mapLatest { (s, xi, set, clock, o) ->
            val m = s.detail.value?.match ?: cached ?: return@mapLatest null
            val first = s.live.value
            val lines = if (o.lines.isEmpty()) first?.commentary.orEmpty() else CentreMappers.newestFirst(first?.commentary.orEmpty() + o.lines)
            val more = if (o.started) o.next != null else first?.next != null
            CentreBuilder.build(
                CentreInputs(
                    match = m,
                    detail = s.detail.value,
                    commentary = lines,
                    commentaryMore = more,
                    momentum = s.live.value?.momentum,
                    content = s.content.value,
                    tables = s.tables.value?.tables,
                    season = s.tables.value?.season.orEmpty(),
                    top = s.fpl.value,
                    lastXi = xi.value.orEmpty(),
                    lastXiKnown = !xi.loading,
                    followed = set.followed,
                    main = set.main,
                    belled = set.belled,
                    now = clock.value ?: AppClock.now(),
                    liveLoaded = s.live.value != null || s.live.failed,
                    tablesLoaded = s.tables.value != null || s.tables.failed,
                ),
            )
        }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}
