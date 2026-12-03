package com.plbox.app.data

import com.plbox.app.data.espn.EspnApi
import com.plbox.app.data.espn.ScoreboardDto
import com.plbox.app.data.model.Match
import com.plbox.app.data.model.MatchDetail
import com.plbox.app.data.model.MatchState
import com.plbox.app.data.model.StandingRow
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

/**
 * Single source of match data. Everything is cached in memory with a
 * time-to-live that depends on how "hot" the data is: live days refresh
 * every few seconds, finished days are kept for hours.
 */
class Repository(private val api: EspnApi) {

    private class Entry<T>(val value: T, val fetchedAt: Instant, val ttl: Duration) {
        fun fresh(now: Instant) = now.isBefore(fetchedAt.plus(ttl))
    }

    private val days = ConcurrentHashMap<LocalDate, Entry<List<Match>>>()
    private val details = ConcurrentHashMap<String, Entry<MatchDetail>>()
    private var table: Entry<List<StandingRow>>? = null
    private var season: Entry<List<LocalDate>>? = null
    private val dayLocks = ConcurrentHashMap<LocalDate, Mutex>()
    private val tableLock = Mutex()

    /** ESPN buckets fixtures by US Eastern date. */
    fun feedToday(): LocalDate = LocalDate.now(FEED_ZONE)

    suspend fun day(date: LocalDate, force: Boolean = false): List<Match> {
        val now = Instant.now()
        if (!force) days[date]?.takeIf { it.fresh(now) }?.let { return it.value }
        return dayLocks.getOrPut(date) { Mutex() }.withLock {
            if (!force) days[date]?.takeIf { it.fresh(Instant.now()) }?.let { return@withLock it.value }
            val dto = api.scoreboard(date)
            rememberCalendar(dto)
            val matches = dto.events.mapNotNull(Mappers::match).sortedBy { it.kickoff }
            days[date] = Entry(matches, Instant.now(), ttlFor(date, matches))
            matches
        }
    }

    /** Several days in parallel; a failed day yields an empty list rather than failing the rest. */
    suspend fun days(dates: Collection<LocalDate>, force: Boolean = false): Map<LocalDate, List<Match>> = coroutineScope {
        dates.map { d -> async { d to runCatching { day(d, force) }.getOrElse { days[d]?.value ?: emptyList() } } }
            .awaitAll().toMap()
    }

    fun cachedMatch(id: String): Match? =
        details[id]?.value?.match ?: days.values.asSequence().flatMap { it.value }.firstOrNull { it.id == id }

    /** Every match day of the season, from the league calendar ESPN sends with each scoreboard. */
    suspend fun matchDays(): List<LocalDate> {
        season?.takeIf { it.fresh(Instant.now()) && it.value.isNotEmpty() }?.let { return it.value }
        day(feedToday(), force = false)
        return season?.value.orEmpty()
    }

    private fun rememberCalendar(dto: ScoreboardDto) {
        val dates = dto.leagues.firstOrNull()?.calendar.orEmpty().mapNotNull { el ->
            (el as? JsonPrimitive)?.contentOrNull?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        }.distinct().sorted()
        if (dates.isNotEmpty()) season = Entry(dates, Instant.now(), Duration.ofHours(12))
    }

    suspend fun standings(force: Boolean = false): List<StandingRow> = tableLock.withLock {
        val now = Instant.now()
        if (!force) table?.takeIf { it.fresh(now) }?.let { return@withLock it.value }
        val rows = Mappers.standings(api.standings())
        table = Entry(rows, now, Duration.ofMinutes(5))
        rows
    }

    suspend fun detail(id: String, force: Boolean = false): MatchDetail? {
        val now = Instant.now()
        if (!force) details[id]?.takeIf { it.fresh(now) }?.let { return it.value }
        val detail = Mappers.detail(api.summary(id), cachedMatch(id)) ?: return null
        val ttl = when {
            detail.match.isLive -> Duration.ofSeconds(20)
            detail.match.isFinished -> Duration.ofHours(1)
            else -> Duration.ofMinutes(5)
        }
        details[id] = Entry(detail, now, ttl)
        return detail
    }

    private fun ttlFor(date: LocalDate, matches: List<Match>): Duration {
        val today = feedToday()
        return when {
            matches.any { it.isLive } -> Duration.ofSeconds(20)
            date == today -> Duration.ofMinutes(1)
            date.isBefore(today) && matches.all { it.state == MatchState.FullTime || it.state == MatchState.Postponed } -> Duration.ofHours(6)
            date.isBefore(today) -> Duration.ofMinutes(5)
            else -> Duration.ofMinutes(15)
        }
    }

    companion object {
        val FEED_ZONE: ZoneId = ZoneId.of("America/New_York")
    }
}
