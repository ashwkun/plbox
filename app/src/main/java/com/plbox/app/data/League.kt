package com.plbox.app.data

import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.model.AppClock
import com.plbox.app.model.Award
import com.plbox.app.model.ClubForm
import com.plbox.app.model.ClubProfile
import com.plbox.app.model.Clubs
import com.plbox.app.model.Leader
import com.plbox.app.model.Lineup
import com.plbox.app.model.LeaderStat
import com.plbox.app.model.Match
import com.plbox.app.model.MatchDetail
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.MatchState
import com.plbox.app.model.NewsItem
import com.plbox.app.model.PersonName
import com.plbox.app.model.PlayerProfile
import com.plbox.app.model.SeasonStats
import com.plbox.app.model.Table
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * Everything the app knows about the league, from the Premier League API. Responses are cached in
 * memory with a lifetime that depends on how fast the data changes: a live matchweek every 20
 * seconds, a finished match for hours. When a refresh fails, the last good value is served.
 */
class League(
    internal val api: PlApi,
    internal val clock: () -> Instant = AppClock::now,
    /** Disk for SeasonIndex and player names; null in tests and replays. */
    internal val store: DiskStore? = null,
) {

    private inner class Memo<K : Any, V>(private val ttl: (V) -> Duration) {
        private inner class Entry(val value: V, val at: Instant, val ttl: Duration) {
            fun fresh() = clock().isBefore(at.plus(ttl))
        }
        private val entries = ConcurrentHashMap<K, Entry>()
        private val locks = ConcurrentHashMap<K, Mutex>()

        fun peek(key: K): V? = entries[key]?.value

        /** The cached value and when it was fetched. */
        fun peekAt(key: K): Pair<V, Instant>? = entries[key]?.let { it.value to it.at }

        suspend fun get(key: K, force: Boolean, load: suspend () -> V): V {
            if (!force) entries[key]?.takeIf { it.fresh() }?.let { return it.value }
            return locks.getOrPut(key) { Mutex() }.withLock {
                if (!force) entries[key]?.takeIf { it.fresh() }?.let { return@withLock it.value }
                val value = try {
                    load()
                } catch (e: Exception) {
                    entries[key]?.value ?: throw e
                }
                entries[key] = Entry(value, clock(), ttl(value))
                value
            }
        }
    }

    private val schedule = Memo<Unit, List<Match>> { Duration.ofMinutes(30) }
    private val weeks = Memo<Int, List<Match>> { ms -> weekTtl(ms) }
    private val details = Memo<String, MatchDetail> { d -> detailTtl(d.match) }
    private val headers = Memo<String, Match> { m -> detailTtl(m) }
    private val tables = Memo<Unit, Table> { Duration.ofMinutes(3) }
    private val forms = Memo<Unit, Map<String, ClubForm>> { Duration.ofMinutes(10) }
    private val leaderboards = Memo<Pair<LeaderStat, Int>, List<Leader>> { Duration.ofMinutes(30) }
    private val awardList = Memo<Unit, List<Award>> { Duration.ofHours(6) }
    private val clubs = Memo<String, ClubProfile> { Duration.ofMinutes(20) }
    private val players = Memo<String, PlayerProfile> { Duration.ofMinutes(20) }
    private val newsLists = Memo<String, List<NewsItem>> { Duration.ofMinutes(10) }

    // ---- Matches -----------------------------------------------------------------------------

    /** All 380 matches of the season, by kick-off. Scores here can be up to 30 minutes old. */
    suspend fun schedule(force: Boolean = false): List<Match> = schedule.get(Unit, force) {
        val all = ArrayList<Match>(380)
        var next: String? = null
        var pages = 0
        do {
            val page = api.matchPage(next)
            all += page.data.mapNotNull(PlMappers::match)
            next = page.pagination?.next
        } while (next != null && ++pages < 10)
        all.distinctBy { it.id }.sortedBy { it.kickoff }
    }.let(::overlay)

    /** One matchweek, fresh enough for live scores (a fresher MATCH or match-detail copy wins, see [overlay]). */
    suspend fun matchweek(n: Int, force: Boolean = false): List<Match> = weeks.get(n, force) {
        api.matchweek(n).data.mapNotNull(PlMappers::match).sortedBy { it.kickoff }
    }.let(::overlay)

    /**
     * Swap in the freshest copy of each match among the MATCH, match-detail and matchweek caches: the one furthest
     * into the match (state, then clock), then the one fetched last. A match never moves backwards, so a copy
     * that is further on is newer whatever its fetch time says (replays pin the clock, so fetch times tie there).
     */
    fun overlay(base: List<Match>): List<Match> = base.map { m ->
        var best = m
        var bestAt = Instant.MIN
        fun consider(c: Match?, at: Instant?) {
            if (c == null || c.id != m.id) return
            val p = progress(c)
            val bp = progress(best)
            if (p > bp || (p == bp && at != null && at.isAfter(bestAt))) {
                best = c
                bestAt = at ?: bestAt
            }
        }
        weeks.peekAt(m.matchweek)?.let { (ms, at) -> consider(ms.firstOrNull { it.id == m.id }, at) }
        details.peekAt(m.id)?.let { (d, at) -> consider(d.match, at) }
        headers.peekAt(m.id)?.let { (h, at) -> consider(h, at) }
        best
    }

    /** How far into the match a copy is: state stage, then the clock. */
    private fun progress(m: Match): Int {
        val stage = when (m.state) {
            MatchState.Scheduled, MatchState.Postponed -> 0
            MatchState.Live -> if (m.half == com.plbox.app.model.Half.Second) 3 else 1
            MatchState.HalfTime -> 2
            MatchState.FullTime -> 4
        }
        return stage * 1000 + (m.clockMinutes ?: 0)
    }

    fun cachedMatch(id: String): Match? =
        (headers.peek(id) ?: details.peek(id)?.match ?: schedule.peek(Unit)?.firstOrNull { it.id == id })
            ?.let { overlay(listOf(it)).first() }

    /** Matches kicking off between [from] and [to], with live data for each. */
    suspend fun between(from: Instant, to: Instant, force: Boolean = false): List<Match> {
        val window = schedule().filter { it.kickoff in from..to }
        val fresh = coroutineScope {
            window.map { it.matchweek }.distinct().map { n -> async { runCatching { matchweek(n, force) }.getOrDefault(emptyList()) } }.awaitAll()
        }.flatten().associateBy { it.id }
        return window.map { fresh[it.id] ?: it }
    }

    /**
     * The matchweek a fan means by "this week": the one being played, or the next one, or the one
     * that finished in the last day.
     */
    fun currentMatchweek(all: List<Match>, now: Instant = clock()): Int {
        if (all.isEmpty()) return 1
        all.firstOrNull { it.isLive }?.let { return it.matchweek }
        val windows = weekWindows(all)
        windows.firstOrNull { (_, w) -> now in w.first..w.second.plus(Duration.ofHours(3)) }?.let { return it.first }
        val upcoming = windows.firstOrNull { (_, w) -> w.first.isAfter(now) }
        val previous = windows.lastOrNull { (_, w) -> w.second.isBefore(now) }
        return when {
            upcoming == null -> previous?.first ?: 1
            previous != null && Duration.between(previous.second.second, now) < Duration.ofHours(20) -> previous.first
            else -> upcoming.first
        }
    }

    /** Kick-off span per matchweek, ignoring matches rescheduled far away from the rest. */
    fun weekWindows(all: List<Match>): List<Pair<Int, Pair<Instant, Instant>>> =
        all.filter { it.matchweek > 0 && it.state != MatchState.Postponed }.groupBy { it.matchweek }.map { (n, ms) ->
            val sorted = ms.map { it.kickoff }.sorted()
            val median = sorted[sorted.size / 2]
            val core = sorted.filter { Duration.between(it, median).abs() < Duration.ofDays(6) }
            n to (core.first() to core.last())
        }.sortedBy { it.second.first }

    suspend fun match(id: String, force: Boolean = false): Match? = runCatching {
        headers.get(id, force) { PlMappers.match(api.match(id)) ?: error("No match $id") }
    }.getOrNull() ?: cachedMatch(id)

    suspend fun detail(id: String, force: Boolean = false): MatchDetail = details.get(id, force) {
        coroutineScope {
            val header = async { PlMappers.match(api.match(id)) ?: error("No match $id") }
            val m = header.await()
            headers.get(id, force = true) { m }
            val started = m.state != MatchState.Scheduled && m.state != MatchState.Postponed
            val soon = Duration.between(clock(), m.kickoff) < Duration.ofHours(2)
            val events = async { if (started) runCatching { api.events(id) }.getOrNull() else null }
            val lineups = async { if (started || soon) runCatching { api.lineups(id) }.getOrNull() else null }
            val stats = async { if (started) runCatching { api.stats(id) }.getOrNull() else null }
            val momentum = async { if (started) runCatching { api.momentum(id) }.getOrNull() else null }
            val officials = async { runCatching { api.officials(id) }.getOrNull() }
            val preview = async { runCatching { api.preview(id) }.getOrNull() }
            val commentary = async { if (started) runCatching { api.commentary(id) }.getOrNull() else null }

            val homeId = m.home.club.id
            val awayId = m.away.club.id
            val homeLineup = lineups.await()?.home?.let { PlMappers.lineup(it, homeId) }
            val awayLineup = lineups.await()?.away?.let { PlMappers.lineup(it, awayId) }
            val names: Map<String, PersonName> = listOfNotNull(homeLineup, awayLineup)
                .flatMap { it.starters + it.bench }.associate { it.ref.id to it.ref.name }
            val evs = events.await()?.let { PlMappers.events(it, homeId, awayId) }.orEmpty()
                .map { e -> e.copy(player = e.playerId?.let(names::get), other = e.otherId?.let(names::get)) }

            MatchDetail(
                match = m,
                events = evs,
                homeLineup = homeLineup,
                awayLineup = awayLineup,
                stats = stats.await()?.let { PlMappers.stats(it, homeId) }.orEmpty(),
                momentum = momentum.await()?.let(PlMappers::momentum).orEmpty(),
                officials = officials.await()?.let(PlMappers::officials).orEmpty(),
                preview = preview.await()?.let { PlMappers.preview(it, homeId) },
                commentary = commentary.await()?.data?.let(PlMappers::commentary).orEmpty(),
            )
        }
    }

    fun cachedDetail(id: String): MatchDetail? = details.peek(id)

    private val lineupCache = Memo<String, Pair<Lineup?, Lineup?>> { (h, a) ->
        if (h == null && a == null) Duration.ofMinutes(1) else Duration.ofMinutes(15)
    }

    /** Both line-ups, once published (about an hour before kick-off). */
    suspend fun lineups(m: Match, force: Boolean = false): Pair<Lineup?, Lineup?> = lineupCache.get(m.id, force) {
        val dto = api.lineups(m.id)
        dto.home?.let { PlMappers.lineup(it, m.home.club.id) } to dto.away?.let { PlMappers.lineup(it, m.away.club.id) }
    }

    /** Goals, cards and substitutions with player names: the light-weight poll the live service uses. */
    suspend fun events(m: Match): List<MatchEvent> = coroutineScope {
        val names = async {
            runCatching { lineups(m) }.getOrNull()?.toList().orEmpty().filterNotNull()
                .flatMap { it.starters + it.bench }.associate { it.ref.id to it.ref.name }
        }
        val events = PlMappers.events(api.events(m.id), m.home.club.id, m.away.club.id)
        val n = names.await()
        events.map { e -> e.copy(player = e.playerId?.let(n::get), other = e.otherId?.let(n::get)) }
    }

    // ---- Table and clubs ---------------------------------------------------------------------

    /** Every club's last results and next fixture. */
    suspend fun forms(force: Boolean = false): Map<String, ClubForm> = forms.get(Unit, force) {
        api.teamForm().map(PlMappers::clubForm).associateBy { it.clubId }
    }

    suspend fun table(force: Boolean = false): Table = tables.get(Unit, force) {
        coroutineScope {
            val form = async { runCatching { forms(force) }.getOrDefault(emptyMap()) }
            val standings = api.standings()
            PlMappers.table(standings, form.await())
        }
    }

    suspend fun club(id: String, force: Boolean = false): ClubProfile = clubs.get(id, force) {
        coroutineScope {
            val squad = async { runCatching { api.squad(id) }.getOrNull() }
            val stats = async { runCatching { api.teamStats(id) }.getOrNull() }
            val fixtures = async { api.clubMatches(id).data.mapNotNull(PlMappers::match).sortedBy { it.kickoff } }
            ClubProfile(
                club = Clubs.get(id),
                squad = squad.await()?.players.orEmpty().map { PlMappers.player(it, clubId = id) }
                    .sortedWith(compareBy({ it.ref.position.ordinal }, { it.ref.shirt ?: 99 })),
                stats = stats.await()?.numbers?.takeIf { it.isNotEmpty() }?.let(::SeasonStats),
                fixtures = fixtures.await().let(::overlay),
            )
        }
    }

    // ---- Players -----------------------------------------------------------------------------

    suspend fun player(id: String, force: Boolean = false): PlayerProfile = players.get(id, force) {
        coroutineScope {
            val profile = async { api.player(id).firstOrNull() ?: error("No player $id") }
            val stats = async { runCatching { api.playerStats(id) }.getOrNull() }
            val matches = async { runCatching { api.playerMatches(id) }.getOrNull() }
            val player = PlMappers.player(profile.await(), id)
            PlayerProfile(
                player = player,
                club = player.ref.clubId?.let { Clubs.get(it) },
                stats = stats.await()?.numbers?.takeIf { it.isNotEmpty() }?.let(::SeasonStats),
                matches = matches.await()?.let { it.currentAndPreviousMatches + it.upcomingMatches }.orEmpty()
                    .mapNotNull(PlMappers::match).distinctBy { it.id }.sortedBy { it.kickoff },
            )
        }
    }

    suspend fun leaders(stat: LeaderStat, limit: Int = 20, force: Boolean = false): List<Leader> =
        leaderboards.get(stat to limit, force) { PlMappers.leaders(api.leaders(stat.sort, limit).data, stat.key) }

    suspend fun awards(force: Boolean = false): List<Award> = awardList.get(Unit, force) { PlMappers.awards(api.awards()) }

    // ---- News --------------------------------------------------------------------------------

    suspend fun news(limit: Int = 20, clubId: String? = null, matchId: String? = null, force: Boolean = false): List<NewsItem> {
        val ref = when {
            matchId != null -> "SDP_FOOTBALL_MATCH:$matchId"
            clubId != null -> "SDP_FOOTBALL_TEAM:$clubId"
            else -> null
        }
        return newsLists.get("text|$ref|$limit", force) { api.news(limit, ref).content.mapNotNull(PlMappers::news) }
    }

    suspend fun videos(limit: Int = 12, force: Boolean = false): List<NewsItem> =
        newsLists.get("video|$limit", force) { api.news(limit, type = "video").content.mapNotNull(PlMappers::news) }

    // ---- Cache lifetimes ---------------------------------------------------------------------

    private fun weekTtl(ms: List<Match>): Duration {
        val now = clock()
        return when {
            ms.any { it.isLive } -> Duration.ofSeconds(20)
            ms.any { Duration.between(now, it.kickoff).abs() < Duration.ofHours(3) } -> Duration.ofMinutes(1)
            ms.all { it.isFinished || it.state == MatchState.Postponed } -> Duration.ofHours(6)
            else -> Duration.ofMinutes(15)
        }
    }

    private fun detailTtl(m: Match): Duration {
        val untilKickoff = Duration.between(clock(), m.kickoff)
        return when {
            m.isLive -> Duration.ofSeconds(20)
            m.isFinished && Duration.between(m.kickoff, clock()) > Duration.ofHours(4) -> Duration.ofHours(6)
            m.isFinished -> Duration.ofMinutes(2)
            untilKickoff < Duration.ofMinutes(90) -> Duration.ofMinutes(1)
            else -> Duration.ofMinutes(15)
        }
    }

    // ---- Redesign plumbing (design.md 0.2). The rest lives in LeagueData.kt as extensions. ----

    /** All 380 matches, per matchweek, on disk (design.md 0.2.1). The source of kickoff times. */
    val season: SeasonIndex by lazy { SeasonIndex(api, clock, store) }

    /** Player-name resolution: line-ups → squad → PLAYER_BASIC, cached on disk (design.md 0.2.2). */
    val names: PlayerNames by lazy { PlayerNames(api, clock, store) }

    internal val data: LeagueData by lazy { LeagueData(this) }
}
