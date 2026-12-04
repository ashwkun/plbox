package com.plbox.app.ui.table

import androidx.lifecycle.viewModelScope
import com.plbox.app.PlboxApp
import com.plbox.app.data.DayWindow
import com.plbox.app.data.Round
import com.plbox.app.data.Rounds
import com.plbox.app.data.TableModes
import com.plbox.app.data.WindowStatus
import com.plbox.app.data.freshen
import com.plbox.app.data.standingsAfter
import com.plbox.app.model.AppClock
import com.plbox.app.model.Match
import com.plbox.app.model.Table
import com.plbox.app.ui.Feed
import com.plbox.app.ui.FeedViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.Duration
import java.time.Instant

/**
 * Everything the Table screen's modes need (content.md 5.2), computed off the main thread: STANDINGS, the season
 * (with fresh copies of the day window's matches), and the tables derived from them.
 */
data class Standings(
    /** STANDINGS, re-ranked so every split carries its own positions (same order as the API's). */
    val official: Table,
    val all: List<Match>,
    val rounds: List<Round>,
    val now: Instant,
    /** The day window containing [now], or null. */
    val window: DayWindow?,
    val status: WindowStatus?,
    /** AsItStands (inside a window). */
    val live: Table?,
    /** Baseline (inside a window): the table before the window's first kick-off. */
    val baseline: Table?,
    /** RoundStart and its kick-off (outside a window: arrows "since Tue 1 Dec"). */
    val roundStart: Table?,
    val roundStartAt: Instant?,
    /** Club id → its live match (in place of form: "1–0 67'"). */
    val playing: Map<String, Match>,
    /** The season's first kick-off ("Season starts Fri 14 Aug"). */
    val seasonStart: Instant?,
)

/** The time machine (design.md 3.3): MW_STANDINGS(N) and N−1 for arrows. [table] keeps the last one while loading. */
data class Machine(val n: Int, val latest: Int, val table: Table?, val previous: Table?, val loading: Boolean, val error: String? = null)

/** Points race (design.md 3.3): cumulative points per club after each matchweek 1…[upTo]. */
data class Race(val upTo: Int, val points: Map<String, List<Int>>) {
    val max: Int get() = points.values.maxOfOrNull { it.maxOrNull() ?: 0 } ?: 0
}

class StandingsViewModel(private val app: PlboxApp) : FeedViewModel() {
    val standings = Feed(viewModelScope, every = { s: Standings ->
        when {
            s.playing.isNotEmpty() -> Duration.ofSeconds(30)
            s.window != null -> Duration.ofMinutes(2)
            else -> Duration.ofMinutes(5)
        }
    }) { force -> load(force) }

    override val feeds = listOf(standings)

    private val _machine = MutableStateFlow<Machine?>(null)
    val machine: StateFlow<Machine?> = _machine
    private var machineJob: Job? = null

    private val _race = MutableStateFlow<Race?>(null)
    val race: StateFlow<Race?> = _race
    private var raceJob: Job? = null

    private suspend fun load(force: Boolean): Standings = coroutineScope {
        val league = app.league
        val table = async { league.table(force) }
        val now = AppClock.now()
        val season = league.season.all()
        val window0 = TableModes.dayWindow(now, league.overlay(season))
        // The window's matchweeks fresh (§7.2), then MATCH for every live or kicked-off unfinished match: the round
        // list lags MATCH, and the overlay keeps whichever copy is furthest on, so live chips and AsItStands agree
        // with the score in the match centre.
        if (window0 != null) {
            TableModes.windowMatches(window0, season).map { it.matchweek }.distinct()
                .map { w -> async { runCatching { league.matchweek(w, force) }.getOrNull() } }.awaitAll()
        }
        val all = league.freshen(season, force, now)
        val official = table.await().let { it.copy(rows = TableModes.rank(it.rows)) }
        val rounds = Rounds.build(all)
        val window = TableModes.dayWindow(now, all)
        val start = if (window == null) TableModes.roundStart(official, all, rounds, now) else null
        val playing = if (window == null) emptyMap() else TableModes.windowMatches(window, all)
            .filter { it.isLive && !it.abandoned }
            .flatMap { m -> listOf(m.home.club.id to m, m.away.club.id to m) }.toMap()
        Standings(
            official = official,
            all = all,
            rounds = rounds,
            now = now,
            window = window,
            status = window?.let { TableModes.status(it, all) },
            live = window?.let { TableModes.asItStands(official, all, it) },
            baseline = window?.let { TableModes.baseline(official, all, it) },
            roundStart = start?.first,
            roundStartAt = start?.second,
            playing = playing,
            seasonStart = all.minOfOrNull { it.kickoff },
        )
    }

    /** Open the time machine on the table after matchweek [n] (clamped to 1…[latest]). */
    /**
     * Opens (or steps) the time machine on matchweek [n]. [seed] (the official table) is shown at once when [n] is
     * the latest matchweek, so opening never blanks the rows while MW_STANDINGS loads.
     */
    fun openMachine(n: Int, latest: Int, seed: Table? = null) {
        val target = n.coerceIn(1, latest.coerceAtLeast(1))
        val held = _machine.value
        val seeded = seed?.takeIf { target == latest }?.let { it.copy(rows = TableModes.rank(it.rows)) }
        _machine.value = Machine(target, latest, seeded ?: held?.table, held?.previous, loading = true)
        machineJob?.cancel()
        machineJob = viewModelScope.launch {
            val league = app.league
            val result = runCatching {
                coroutineScope {
                    val now = async { league.standingsAfter(target) }
                    val before = async { if (target > 1) runCatching { league.standingsAfter(target - 1) }.getOrNull() else null }
                    TableModes.rank(now.await().rows).let { now.await().copy(rows = it) } to before.await()?.let { it.copy(rows = TableModes.rank(it.rows)) }
                }
            }
            _machine.update { m ->
                if (m == null || m.n != target) m
                else result.fold(
                    { (t, p) -> m.copy(table = t, previous = p, loading = false, error = null) },
                    { e -> m.copy(loading = false, error = e.message ?: "Couldn't load that table") },
                )
            }
        }
    }

    fun closeMachine() {
        machineJob?.cancel()
        _machine.value = null
    }

    /** Fetch MW_STANDINGS(1…[upTo]) once (cached forever for past matchweeks), four at a time. */
    fun loadRace(upTo: Int) {
        if (upTo < 1 || _race.value?.upTo == upTo || raceJob?.isActive == true) return
        raceJob = viewModelScope.launch {
            val gate = Semaphore(4)
            val tables = runCatching {
                coroutineScope {
                    (1..upTo).map { n -> async { gate.withPermit { runCatching { app.league.standingsAfter(n) }.getOrNull() } } }.awaitAll()
                }
            }.getOrNull() ?: return@launch
            val known = tables.takeWhile { it != null }.filterNotNull()
            if (known.isEmpty()) return@launch
            val ids = known.last().rows.map { it.club.id }
            val points = ids.associateWith { id -> known.map { t -> t.rows.firstOrNull { it.club.id == id }?.overall?.points ?: 0 } }
            _race.value = Race(known.size, points)
        }
    }
}
