package com.plbox.app.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.plbox.app.PlboxApp
import com.plbox.app.data.Repository
import com.plbox.app.data.Round
import com.plbox.app.data.Rounds
import com.plbox.app.data.Settings
import com.plbox.app.data.model.Match
import com.plbox.app.data.model.MatchState
import com.plbox.app.data.model.StandingRow
import com.plbox.app.ui.Format
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate

class TodayViewModel(private val app: PlboxApp) : ViewModel() {

    data class State(
        val loading: Boolean = true,
        val refreshing: Boolean = false,
        val error: String? = null,
        val byDay: Map<LocalDate, List<Match>> = emptyMap(),
        val rounds: List<Round> = emptyList(),
        val today: LocalDate = LocalDate.now(Repository.FEED_ZONE),
        val table: List<StandingRow> = emptyList(),
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    private var poller: Job? = null

    fun resume() {
        if (poller?.isActive == true) return
        poller = viewModelScope.launch {
            while (isActive) {
                load(force = false)
                val live = _state.value.byDay.values.any { day -> day.any { it.isLive } }
                delay(if (live) 20_000 else 60_000)
            }
        }
    }

    fun pause() {
        poller?.cancel()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(refreshing = true) }
            load(force = true)
            _state.update { it.copy(refreshing = false) }
        }
    }

    private suspend fun load(force: Boolean) {
        val repo = app.repository
        runCatching {
            val today = repo.feedToday()
            val rounds = Rounds.cluster(repo.matchDays())
            val idx = Rounds.currentIndex(rounds, today)
            val dates = buildSet {
                add(today)
                rounds.getOrNull(idx - 1)?.days?.let(::addAll)
                rounds.getOrNull(idx)?.days?.let(::addAll)
                rounds.getOrNull(idx + 1)?.days?.let(::addAll)
            }
            val byDay = repo.days(dates, force)
            val table = runCatching { repo.standings(force) }.getOrDefault(_state.value.table)
            State(loading = false, byDay = byDay, rounds = rounds, today = today, table = table)
        }.onSuccess { s ->
            _state.update { s.copy(refreshing = it.refreshing) }
        }.onFailure { e ->
            _state.update { it.copy(loading = false, error = e.message ?: e.javaClass.simpleName) }
        }
    }
}

/** What the Today screen shows, derived from raw data plus your clubs. */
data class TodayView(
    val hero: Match?,
    val heroLabel: String,
    val alsoLive: List<Match>,
    val resultsLabel: String,
    val resultsDate: String?,
    val results: List<Match>,
    val roundLabel: String,
    val big: Pair<Match, String>?,
    val upcoming: List<Pair<LocalDate, List<Match>>>,
) {
    companion object {
        fun build(s: TodayViewModel.State, settings: Settings): TodayView {
            val all = s.byDay.values.flatten().distinctBy { it.id }.sortedBy { it.kickoff }
            val mine = { m: Match -> m.home.club.id in settings.followed || m.away.club.id in settings.followed }
            val live = all.filter { it.isLive }
            val scheduled = all.filter { it.state == MatchState.Scheduled }

            // Results: the most recent local day with finished games.
            val finished = all.filter { it.state == MatchState.FullTime }
            val lastDay = finished.maxOfOrNull { Format.localDate(it.kickoff) }
            val results = finished.filter { Format.localDate(it.kickoff) == lastDay }
                .sortedWith(compareByDescending<Match> { mine(it) }.thenByDescending { it.kickoff })
            val today = Format.today()
            val evening = results.isNotEmpty() && results.all { it.kickoff.atZone(java.time.ZoneId.systemDefault()).hour >= 17 }
            val resultsLabel = when (lastDay) {
                today -> "Earlier today"
                today.minusDays(1) -> if (evening) "Last night" else "Yesterday"
                else -> "Latest results"
            }
            val resultsDate = lastDay?.let { Format.tinyDate(it) }

            // The round with the next scheduled kick-off.
            val next = scheduled.firstOrNull()
            val round = next?.let { n ->
                val d = n.kickoff.atZone(Repository.FEED_ZONE).toLocalDate()
                s.rounds.firstOrNull { d in it.days }
            }
            val roundMatches = if (round == null) scheduled.take(10) else scheduled.filter {
                it.kickoff.atZone(Repository.FEED_ZONE).toLocalDate() in round.days
            }

            val hero = live.firstOrNull(mine)
                ?: live.firstOrNull()
                ?: scheduled.firstOrNull(mine)?.takeIf { it.kickoff.isBefore(java.time.Instant.now().plus(java.time.Duration.ofDays(8))) }
                ?: next
            val heroLabel = when {
                hero == null -> ""
                hero.isLive -> if (mine(hero)) "Your club" else ""
                else -> Format.whenLabel(hero.kickoff) + if (mine(hero)) " · Your club" else ""
            }

            val rest = roundMatches.filter { it.id != hero?.id }
            val big = Rounds.bigGame(rest.filterNot(mine), s.table)
            val upcoming = rest.filter { it.id != big?.first?.id }
                .groupBy { Format.localDate(it.kickoff) }
                .toSortedMap().map { it.key to it.value }

            return TodayView(
                hero = hero,
                heroLabel = heroLabel,
                alsoLive = live.filter { it.id != hero?.id },
                resultsLabel = resultsLabel,
                resultsDate = resultsDate,
                results = results,
                roundLabel = if (round != null) "Next up · ${round.label()}" else "Coming up",
                big = big,
                upcoming = upcoming,
            )
        }
    }
}
