package com.plbox.app.data

import com.plbox.app.data.pl.MatchDto
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.data.pl.StoredWeek
import com.plbox.app.model.LeagueRules
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * All 380 matches of the season, held per matchweek on disk (design.md 0.2.1). The only source of
 * kickoff times (MATCH has none), club fixtures and results, home grounds and matchweek date ranges.
 *
 * Refresh rules per matchweek:
 * - first run fetches all 38 with concurrency 4;
 * - a matchweek whose matches are all FullTime (or postponed) is never fetched again;
 * - while any of its matches is live: every 30 s;
 * - the current matchweek (anything kicking off within a day and a half): every 10 min;
 * - future matchweeks: once a day.
 *
 * Kickoffs are London local time in the feed; [Match.kickoff] is an Instant, so the UI converts to
 * the device zone at display time (see `ui/Format`).
 */
class SeasonIndex(
    private val api: PlApi,
    private val clock: () -> Instant,
    private val store: DiskStore? = null,
) {
    private class Week(val fetchedAt: Instant, val dtos: List<MatchDto>, val matches: List<Match>)

    private val weeks = ConcurrentHashMap<Int, Week>()
    private val locks = ConcurrentHashMap<Int, Mutex>()
    private val gate = Semaphore(4)

    init {
        store?.let { s ->
            for (n in 1..LeagueRules.MATCHWEEKS) {
                val text = s.read(key(n)) ?: continue
                runCatching { PlApi.json.decodeFromString<StoredWeek>(text) }.getOrNull()?.let { w ->
                    weeks[n] = Week(Instant.ofEpochMilli(w.fetchedAt), w.matches, w.matches.mapNotNull(PlMappers::match))
                }
            }
        }
    }

    /** Whatever is held right now, by kickoff; no network. */
    fun cached(): List<Match> = weeks.values.flatMap { it.matches }.sortedBy { it.kickoff }

    fun cachedWeek(n: Int): List<Match>? = weeks[n]?.matches

    fun cachedMatch(id: String): Match? = weeks.values.asSequence().flatMap { it.matches }.firstOrNull { it.id == id }

    /** Every matchweek, refreshed where its rule says so. Failed weeks fall back to what is held. */
    suspend fun all(force: Boolean = false): List<Match> = coroutineScope {
        (1..LeagueRules.MATCHWEEKS).map { n -> async { runCatching { week(n, force && !settled(n)) }.getOrNull() } }.awaitAll()
        val all = cached()
        if (all.isEmpty()) error("Couldn't load the season")
        all
    }

    /** One matchweek (MATCHES(N)), refreshed by its rule or when [force]d. */
    suspend fun week(n: Int, force: Boolean = false): List<Match> {
        weeks[n]?.takeIf { !force && !due(n) }?.let { return it.matches }
        return locks.getOrPut(n) { Mutex() }.withLock {
            weeks[n]?.takeIf { !force && !due(n) }?.let { return@withLock it.matches }
            val fetched = try {
                gate.withPermit { api.matchweek(n).data }
            } catch (e: Exception) {
                weeks[n]?.let { return@withLock it.matches }
                throw e
            }
            val w = Week(clock(), fetched, fetched.mapNotNull(PlMappers::match).sortedBy { it.kickoff })
            weeks[n] = w
            store?.write(key(n), PlApi.json.encodeToString(StoredWeek.serializer(), StoredWeek(w.fetchedAt.toEpochMilli(), fetched)))
            w.matches
        }
    }

    /** True when matchweek [n] is finished for good (never fetched again). */
    fun settled(n: Int): Boolean = weeks[n]?.let { ttl(it.matches, clock()) == null } ?: false

    /** True when matchweek [n] should be fetched again. */
    fun due(n: Int): Boolean {
        val w = weeks[n] ?: return true
        val ttl = ttl(w.matches, clock()) ?: return false
        return Duration.between(w.fetchedAt, clock()) >= ttl
    }

    /** The matches of club [clubId], by kickoff. */
    fun clubMatches(clubId: String): List<Match> = cached().filter { it.involves(clubId) }

    /** A club's home ground: the `ground` of any of its home matches. */
    fun homeGround(clubId: String): String? =
        cached().firstOrNull { it.home.club.id == clubId && it.venue != null }?.venue

    /** Earliest and latest kickoff of matchweek [n]. */
    fun dateRange(n: Int): Pair<Instant, Instant>? =
        weeks[n]?.matches?.filter { it.state != MatchState.Postponed }?.map { it.kickoff }?.takeIf { it.isNotEmpty() }?.let { it.min() to it.max() }

    private fun key(n: Int) = "season-${api.season}-mw$n"

    companion object {
        /** Refresh interval for a matchweek holding [ms], or null for "never again". */
        fun ttl(ms: List<Match>, now: Instant): Duration? = when {
            ms.isEmpty() -> Duration.ofHours(1)
            ms.all { it.isFinished || it.state == MatchState.Postponed } -> null
            ms.any { it.isLive } -> Duration.ofSeconds(30)
            ms.any { Duration.between(now, it.kickoff).abs() < Duration.ofHours(36) } -> Duration.ofMinutes(10)
            // Kicked off long ago but not marked finished (rescheduled or stale): check every 10 min.
            ms.any { it.kickoff.isBefore(now) && !it.isFinished && it.state != MatchState.Postponed } -> Duration.ofMinutes(10)
            else -> Duration.ofDays(1)
        }
    }
}
