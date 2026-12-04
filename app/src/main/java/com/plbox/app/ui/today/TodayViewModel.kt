package com.plbox.app.ui.today

import android.content.Context
import androidx.lifecycle.viewModelScope
import com.plbox.app.PlboxApp
import com.plbox.app.data.FplBoot
import com.plbox.app.data.FplFixture
import com.plbox.app.data.ScorerBoard
import com.plbox.app.data.Settings
import com.plbox.app.data.TaggedItem
import com.plbox.app.data.TodaySources
import com.plbox.app.data.clubForm
import com.plbox.app.data.headToHead
import com.plbox.app.data.momentumInfo
import com.plbox.app.model.AllTimeH2H
import com.plbox.app.model.AppClock
import com.plbox.app.model.Award
import com.plbox.app.model.Lineup
import com.plbox.app.model.Match
import com.plbox.app.model.MatchDetail
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.MatchPeriod
import com.plbox.app.model.MatchState
import com.plbox.app.model.Table
import com.plbox.app.ui.Feed
import com.plbox.app.ui.FeedViewModel
import com.plbox.app.ui.Format
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/** A followed club's (or the hero's) focus match and its state (content.md §2.4). */
data class Focus(val clubId: String?, val match: Match, val phase: Phase)

/** What Today polls: the season (current round fresh), the table, and details for the focus matches. */
data class TodayCore(
    val settings: Settings,
    val all: List<Match>,
    val table: Table?,
    val focus: List<Focus>,
    /** Followed clubs whose focus is their next match far off or nothing (S0/S1/S8 rows for O). */
    val focusByClub: Map<String, Focus?>,
    val details: Map<String, MatchDetail>,
    val periods: Map<String, List<MatchPeriod>>,
    val events: Map<String, List<MatchEvent>>,
    val xi: Map<String, XiOut>,
    val commentary: Map<String, List<com.plbox.app.model.Commentary>> = emptyMap(),
)

/** What Today loads around the core: FPL, CONTENT, leaderboards, awards, last XIs, H2H. */
data class TodayExtras(
    val fpl: FplBoot?,
    val fixtures: List<FplFixture>,
    val scorers: ScorerBoard?,
    val clubNews: List<TaggedItem>,
    val matchNews: Map<String, List<TaggedItem>>,
    val highlights: Map<String, TaggedItem>,
    val awards: List<Award>,
    /** First time each award (kind + month) was seen, for P's 10-day rule. */
    val awardSeen: Map<String, Instant>,
    val lastXi: Map<String, Lineup?>,
    val h2h: Map<String, AllTimeH2H>,
    /** PL names of the focus clubs' squads by PL id (FPL `code`), so team news prints "van de Ven" (A.6). */
    val names: Map<String, com.plbox.app.model.PersonName> = emptyMap(),
    /** E1/E2 by match id (content.md "Fourth update"): UK TV for S1–S3 focus cards, ratings for S7. */
    val enrich: Map<String, com.plbox.app.data.ext.MatchExtras> = emptyMap(),
)

data class TodayState(
    val ui: TodayUi?,
    val loading: Boolean,
    val failed: Boolean,
    val error: String?,
    val stale: Boolean,
    val refreshing: Boolean,
    val updatedAt: Instant?,
)

class TodayViewModel(private val app: PlboxApp) : FeedViewModel() {
    private val sources get() = TodaySources.of(app.league, app.http)
    private val eventCache = ConcurrentHashMap<String, Pair<String, List<MatchEvent>>>()

    val core = Feed(viewModelScope, every = ::pollEvery) { force -> loadCore(force) }
    val extras = Feed(viewModelScope, every = { _: TodayExtras -> Duration.ofMinutes(10) }) { force -> loadExtras(force) }
    override val feeds = listOf(core, extras)

    /** Recomputes once a minute too, so countdowns and "for 2 minutes after a goal" lines move on their own. */
    private val ticker = com.plbox.app.ui.clockTicks()

    /**
     * Bells and mutes apply at once (row order, bell glyphs); a change of followed or main club needs a reload
     * (the focus matches change), which the screen asks for.
     */
    val state: StateFlow<TodayState> = combine(core.state, extras.state, ticker, app.prefs.settings) { c, e, now, s ->
        val ui = c.value?.let { core ->
            val fresh = if (s.followed == core.settings.followed && s.main == core.settings.main) core.copy(settings = s) else core
            TodayBuilder(fresh, e.value, now, Format.zone()).build(c.updatedAt)
        }
        TodayState(ui, c.loading && c.value == null, c.failed, c.error, c.stale, c.refreshing, c.updatedAt)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayState(null, true, false, null, false, false, null))

    private fun pollEvery(c: TodayCore): Duration {
        val now = AppClock.now()
        val near = c.all.filter { Duration.between(it.kickoff, now).abs() < Duration.ofHours(8) }
        return when {
            c.focus.any { it.phase.live } -> Duration.ofSeconds(20)
            near.any { it.isLive } -> Duration.ofSeconds(30)
            c.focus.any { (it.phase == Phase.S2 || it.phase == Phase.S3) && Duration.between(now, it.match.kickoff) < Duration.ofMinutes(75) } -> Duration.ofSeconds(60)
            c.focus.any { it.phase == Phase.S7 } -> Duration.ofMinutes(1)
            else -> Duration.ofMinutes(5)
        }
    }

    // ---- Core -------------------------------------------------------------------------------------

    private suspend fun loadCore(force: Boolean): TodayCore = coroutineScope {
        val league = app.league
        val settings = app.prefs.current()
        val now = AppClock.now()
        val zone = Format.zone()
        val tableJob = async { runCatching { league.table(force) }.getOrNull() }
        val season = league.season.all()
        // The current round: every matchweek with a match from 40 h ago to 8 days ahead, fresh (§7.2).
        val near = season.filter { it.kickoff.isAfter(now.minus(Duration.ofHours(40))) && it.kickoff.isBefore(now.plus(Duration.ofDays(8))) }
        val weeks = near.map { it.matchweek }.distinct().ifEmpty { listOf(league.currentMatchweek(season)) }
        val fresh = weeks.map { n -> async { runCatching { league.matchweek(n, force) }.getOrDefault(emptyList()) } }.awaitAll().flatten()
        val byId = LinkedHashMap<String, Match>().apply { season.forEach { put(it.id, it) }; fresh.forEach { put(it.id, it) } }
        val all0 = league.overlay(byId.values.sortedBy { it.kickoff })
        val followed = settings.followed

        // Line-ups for matches about to start (S3), followed clubs' (or every match with no club followed).
        val soon = all0.filter { m ->
            m.state == MatchState.Scheduled && !now.isBefore(m.kickoff.minus(Duration.ofMinutes(75))) && now.isBefore(m.kickoff.plus(Duration.ofHours(3))) &&
                (followed.isEmpty() || followed.any { m.involves(it) })
        }
        val xi = soon.map { m ->
            async {
                m.id to runCatching { league.lineups(m, force) }.getOrNull()?.let { (h, a) ->
                    XiOut((h?.starters?.size ?: 0) >= 11, (a?.starters?.size ?: 0) >= 11)
                }
            }
        }.awaitAll().mapNotNull { (id, x) -> x?.let { id to it } }.toMap()

        // FT moments for recent results (S7 vs S8 and the hold end count from them).
        val recent = all0.filter { it.isFinished && Duration.between(it.kickoff, now) < Duration.ofHours(30) && (followed.isEmpty() || followed.any { c -> it.involves(c) }) }
        val live = all0.filter { it.isLive }
        val periods = (recent + live).map { m ->
            async { m.id to runCatching { league.momentumInfo(m.id, force && m.isLive).periods }.getOrDefault(emptyList()) }
        }.awaitAll().toMap()
        val table = tableJob.await()

        fun pick(ms: List<Match>): Pair<Map<String, Focus?>, List<Focus>> {
            val p = FocusPicker(ms, table, now, zone, xi, periods)
            val bc = followed.associateWith { p.focus(it) }
            return bc to (if (followed.isEmpty()) listOfNotNull(p.hero()) else p.ordered(bc, settings.main))
        }
        val (byClub0, focus0) = pick(all0)

        // Details for focus matches from S1 to the result hold (preview, line-ups, events, stats, commentary).
        val detailIds = focus0.filter { it.phase != Phase.S0 && it.phase != Phase.NotPlayed }.map { it.match.id }.distinct()
        val details = detailIds.map { id -> async { id to runCatching { league.detail(id, force) }.getOrNull() } }.awaitAll()
            .mapNotNull { (id, d) -> d?.let { id to it } }.toMap()
        // MATCH was fetched after the round list: a goal the list hasn't caught yet is in it, so the card's score
        // never lags its own scorer line. Re-pick only when it changed something.
        val all = if (details.isEmpty()) all0 else league.overlay(all0)
        val (byClub, focus) = if (all == all0) byClub0 to focus0 else pick(all)

        // Events for Live now and Results rows (fetched again only when the score or red cards change, §7.2).
        val rowMatches = all.filter { m ->
            m.id !in details && (m.isLive || m.isFinished && Duration.between(m.kickoff, now) < Duration.ofHours(40)) && m.hasScore
        }
        val events = rowMatches.map { m -> async { m.id to eventsFor(m) } }.awaitAll().toMap() +
            details.mapValues { it.value.events }
        // The card's Now line wants the newest commentary; DETAIL carries the oldest page. Replays answer this call
        // too (Replay.key maps `_sort=timestamp:desc` to the scene's recorded newest page).
        val commentary = focus.filter { it.phase.live }.map { f ->
            async { f.match.id to sources.latestCommentary(f.match.id) }
        }.awaitAll().filter { it.second.isNotEmpty() }.toMap()
        TodayCore(settings, all, table, focus, byClub, details, periods, events, xi, commentary)
    }

    private suspend fun eventsFor(m: Match): List<MatchEvent> {
        val sig = "${m.state}:${m.home.score}:${m.away.score}:${m.home.redCards}:${m.away.redCards}"
        eventCache[m.id]?.takeIf { it.first == sig }?.let { return it.second }
        if ((m.home.score ?: 0) + (m.away.score ?: 0) + m.home.redCards + m.away.redCards == 0) return emptyList()
        val evs = runCatching { app.league.events(m) }.getOrNull() ?: return eventCache[m.id]?.second.orEmpty()
        eventCache[m.id] = sig to evs
        return evs
    }

    // ---- Extras -----------------------------------------------------------------------------------

    private suspend fun loadExtras(force: Boolean): TodayExtras = coroutineScope {
        val c = core.state.first { it.value != null || it.failed }.value ?: error(core.state.value.error ?: "No data")
        val s = sources
        val league = app.league
        val main = c.settings.main
        val followed = c.settings.followed
        val focusMatches = c.focus.map { it.match }
        val clubs = (focusMatches.flatMap { listOf(it.home.club.id, it.away.club.id) } + listOfNotNull(main)).toSet()

        val fpl = async { if (followed.isNotEmpty()) s.fpl(force) else null }
        val scorers = async { s.scorers(clubs, force) }
        val clubNews = async { main?.let { s.tagged("SDP_FOOTBALL_TEAM:$it", pageSize = 20, force = force) }.orEmpty() }
        val matchNews = focusMatches.map { m -> async { m.id to s.tagged("SDP_FOOTBALL_MATCH:${m.id}", pageSize = 30, force = force) } }
        val highlights = async { s.tagged(tag = "Highlights", pageSize = 30, force = force) }
        val awards = async { runCatching { league.awards(force) }.getOrDefault(emptyList()) }
        val results = c.focus.filter { it.phase.result }.map { it.match }
        val fixtures = results.map { it.matchweek }.distinct().map { ev -> async { s.fplFixtures(ev, force) } }
        // Both sides' last XIs, for "Spurs XI · 2 changes" and the opponent's "1 change: Iwobi in" (A.2 LastXI).
        val lastXi = c.focus.filter { it.phase == Phase.S2 || it.phase == Phase.S3 }.flatMap { f ->
            listOf(f.match.home.club.id, f.match.away.club.id).map { id -> async { id to lastXi(id, f.match) } }
        }
        val big = TodayBuilder.bigGameCandidate(c, AppClock.now())
        val h2h = async {
            big?.let { m -> runCatching { mapOf(m.id to league.headToHead(m.home.club.id, m.away.club.id)) }.getOrNull() }.orEmpty()
        }
        val squads = clubs.map { id -> async { runCatching { league.names.squad(id, force) }.getOrDefault(emptyList()) } }
        val enrich = c.focus.filter { it.phase == Phase.S1 || it.phase == Phase.S2 || it.phase == Phase.S3 || it.phase == Phase.S7 }
            .map { it.match }.distinctBy { it.id }.map { m ->
                async {
                    val d = c.details[m.id]
                    m.id to com.plbox.app.data.ext.MatchEnrich.load(app.http, m, d?.homeLineup, d?.awayLineup, force, shots = false)
                }
            }
        val news = matchNews.awaitAll().toMap()
        val awardList = awards.await()
        TodayExtras(
            fpl = fpl.await(),
            fixtures = fixtures.awaitAll().flatten(),
            scorers = scorers.await(),
            clubNews = clubNews.await(),
            matchNews = news,
            highlights = TodayFacts.highlights(highlights.await() + news.values.flatten()),
            awards = awardList,
            awardSeen = seen(awardList),
            lastXi = lastXi.awaitAll().toMap(),
            h2h = h2h.await(),
            names = squads.awaitAll().flatten().associate { it.ref.id to it.ref.name },
            enrich = enrich.awaitAll().toMap(),
        )
    }

    /** LastXI (A.2): the starting XI of the club's latest PL match before [m]. */
    private suspend fun lastXi(clubId: String, m: Match): Lineup? = runCatching {
        val last = app.league.clubForm(clubId).filter { it.isFinished && it.kickoff.isBefore(m.kickoff) }.maxByOrNull { it.kickoff } ?: return null
        val (h, a) = app.league.lineups(last)
        if (last.isHome(clubId)) h else a
    }.getOrNull()

    /** First-seen times of awards (kind + month), kept in our own preferences file. */
    private fun seen(awards: List<Award>): Map<String, Instant> {
        val prefs = app.getSharedPreferences("today", Context.MODE_PRIVATE)
        val now = AppClock.now()
        val edit = prefs.edit()
        val out = awards.associate { a ->
            val key = "award:${a.kind}:${a.month}"
            val at = prefs.getLong(key, 0L).takeIf { it > 0 }?.let(Instant::ofEpochMilli) ?: now.also { edit.putLong(key, it.toEpochMilli()) }
            key to at
        }
        edit.apply()
        return out
    }
}
