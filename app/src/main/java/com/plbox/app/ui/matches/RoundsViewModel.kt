package com.plbox.app.ui.matches

import androidx.lifecycle.viewModelScope
import com.plbox.app.PlboxApp
import com.plbox.app.data.Highlights
import com.plbox.app.data.Round
import com.plbox.app.data.RoundPage
import com.plbox.app.data.Rounds
import com.plbox.app.data.freshen
import com.plbox.app.model.AppClock
import com.plbox.app.model.EventKind
import com.plbox.app.model.Half
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.MatchState
import com.plbox.app.ui.Feed
import com.plbox.app.ui.FeedViewModel
import com.plbox.app.ui.pollFor
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.Duration
import java.time.Instant

/** The season cut into rounds (content.md 5.1): everything the scrubber and every page need. */
data class SeasonRounds(
    /** All matches, placeholder kick-offs flagged `tbc`. */
    val all: List<Match>,
    val rounds: List<Round>,
    val pages: List<RoundPage>,
    /** The page the tab opens on (content.md 5.1 Default page). */
    val defaultRound: Int,
    /** Placeholder instant per matchweek, to flag fresh copies of its matches. */
    val placeholders: Map<Int, Instant>,
) {
    fun page(n: Int): RoundPage = pages[(n - 1).coerceIn(0, pages.lastIndex)]
    /** Rounds with a live match right now (the scrubber's live dots). */
    val live: Set<Int> = pages.filter { p -> p.matches.any { it.isLive } }.map { it.number }.toSet()
}

/** Fresh state of the page on screen: live copies, goal sub-lines and line-up tags. */
data class PageLive(
    val round: Int,
    /** Fresh copies by match id (override the season's). */
    val matches: Map<String, Match>,
    /** "Goal · Saka 71'" or "Red card · Rice 58'" for 3 minutes after it happened (content.md 5.1 S4/S6). */
    val moments: Map<String, String>,
    /** Matches with a published line-up (S3 "XI" tag). */
    val lineups: Set<String>,
)

/**
 * The Matches tab's data: the season by rounds (SeasonIndex, refreshed by its own rules), the page in focus kept
 * fresh (every matchweek with a match on its dates, polled 20 s while live), and the league-wide highlights query.
 */
class RoundsViewModel(private val app: PlboxApp) : FeedViewModel() {
    /** Per-round list positions, kept across a visit to a match (A17). */
    val lists = HashMap<Int, androidx.compose.foundation.lazy.LazyListState>()
    /** Rounds whose opening scroll and entrance have played. */
    val opened = HashSet<Int>()
    private val focus = MutableStateFlow<Int?>(null)
    /** The round in focus; null until the season is known (then the default). */
    val focused: StateFlow<Int?> = focus

    val season = Feed(viewModelScope, every = { s: SeasonRounds -> if (s.live.isNotEmpty()) Duration.ofSeconds(60) else Duration.ofMinutes(10) }) { force ->
        // SeasonIndex refreshes each matchweek by its own rules; forcing every unsettled week would refetch 25.
        build(false)
    }

    val page = Feed(viewModelScope, every = { p: PageLive -> pollFor(p.matches.values.toList()) }) { force -> load(force) }

    val highlights = Feed(viewModelScope, every = { _: Set<String> -> Highlights.TTL }) { force ->
        Highlights.shared(app.http, AppClock::now).matchIds(force)
    }

    /** The table, for big games' positions ("Top-four clash · 2nd v 3rd") and the top-four rule. */
    val table = Feed(viewModelScope, every = { _: com.plbox.app.model.Table -> Duration.ofMinutes(10) }) { force -> app.league.table(force) }

    override val feeds = listOf(season, page, highlights, table)

    /** Keep round [n] fresh (the pager settled on it). */
    fun focus(n: Int) {
        if (n !in 1..38 || focus.value == n) return
        focus.value = n
        page.stop()
        page.start()
    }

    private suspend fun build(force: Boolean): SeasonRounds {
        val league = app.league
        val raw = league.overlay(league.season.all(force))
        val placeholders = Rounds.placeholders(raw)
        val all = Rounds.withPlaceholders(raw)
        val rounds = Rounds.build(all)
        val pages = Rounds.pages(all, rounds)
        return SeasonRounds(all, rounds, pages, Rounds.defaultRound(all, rounds, AppClock.now()), placeholders)
    }

    private suspend fun load(force: Boolean): PageLive = coroutineScope {
        val league = app.league
        val s = season.state.value.value ?: build(false)
        val n = focus.value ?: s.defaultRound.also { focus.value = it }
        val p = s.page(n)
        val weeks = (p.matches.map { it.matchweek } + p.moved.map { it.matchweek } + n).distinct()
        val fresh = weeks.map { w -> async { runCatching { league.matchweek(w, force) }.getOrNull().orEmpty() } }.awaitAll()
            .flatten()
            .map { m -> if (!m.tbc && m.state == MatchState.Scheduled && s.placeholders[m.matchweek] == m.kickoff) m.copy(tbc = true) else m }
            .associateBy { it.id }
        val onPage = league.freshen((p.matches + p.moved).map { fresh[it.id] ?: it }, force)
            .map { m -> if (!m.tbc && m.state == MatchState.Scheduled && s.placeholders[m.matchweek] == m.kickoff) m.copy(tbc = true) else m }
        val now = AppClock.now()
        val moments = onPage.filter { it.isLive }.map { m ->
            async { runCatching { moment(m, league.events(m)) }.getOrNull()?.let { m.id to it } }
        }
        val lineups = onPage.filter { it.state == MatchState.Scheduled && Duration.between(now, it.kickoff) < LINEUPS_WINDOW && it.kickoff.isAfter(now.minus(Duration.ofHours(1))) }.map { m ->
            async { runCatching { league.lineups(m) }.getOrNull()?.takeIf { (h, a) -> h != null || a != null }?.let { m.id } }
        }
        PageLive(n, fresh + onPage.associateBy { it.id }, moments.awaitAll().filterNotNull().toMap(), lineups.awaitAll().filterNotNull().toSet())
    }

    companion object {
        /** Line-ups come out about 75 minutes before kick-off; poll from 90. */
        private val LINEUPS_WINDOW: Duration = Duration.ofMinutes(90)
        /** How long (match minutes) a goal or red card stays on the row's sub-line. */
        private const val MOMENT_MINUTES = 3

        /**
         * The latest goal or red card of a live match while it is under [MOMENT_MINUTES] old on the match clock:
         * "Goal · Saka 71'", "Own goal · Gabriel 12'", "Red card · Rice 58'".
         */
        fun moment(m: Match, events: List<MatchEvent>): String? {
            val clock = m.clockMinutes ?: return null
            val half = m.half ?: if (clock > 45) Half.Second else Half.First
            val e = events.filter { (it.isGoal || it.isRed) && it.half == half }.maxByOrNull { it.minute } ?: return null
            if (clock - e.minute > MOMENT_MINUTES || clock < e.minute) return null
            val what = when {
                e.kind == EventKind.OwnGoal -> "Own goal"
                e.isGoal -> "Goal"
                else -> "Red card"
            }
            val who = com.plbox.app.live.AlertCopy.player(e.player)?.takeIf { it.isNotBlank() }
            return listOfNotNull(what, listOfNotNull(who, e.label).joinToString(" ")).joinToString(" · ")
        }
    }
}
