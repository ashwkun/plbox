package com.plbox.app.data

import com.plbox.app.model.AppClock
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.time.Duration
import java.time.Instant

/**
 * [list] with the freshest copy of every match: MATCH (`v2/matches/{id}`) is fetched, in parallel, for every match
 * that is live or whose kick-off has passed without a FullTime yet (the round list lags MATCH by a poll or more:
 * recorded at 20:20 it still read 0–0 20' while MATCH had 0–1 22'), then [League.overlay] picks the copy furthest
 * into each match. [force] skips the MATCH cache (pull-to-refresh and the 30 s live polls).
 *
 * For the Table, the shell feed and the Matches rounds.
 */
suspend fun League.freshen(list: List<Match>, force: Boolean = false, now: Instant = AppClock.now()): List<Match> = coroutineScope {
    val due = list.filter { m ->
        m.isLive || (
            !m.kickoff.isAfter(now) && m.kickoff.isAfter(now.minus(FRESHEN_SPAN)) &&
                m.state != MatchState.FullTime && m.state != MatchState.Postponed && !m.abandoned
            )
    }
    due.map { m -> async { runCatching { match(m.id, force) }.getOrNull() } }.awaitAll()
    overlay(list)
}

/** How far back a kicked-off, unfinished match is still worth a MATCH call (a match never runs this long). */
private val FRESHEN_SPAN: Duration = Duration.ofHours(6)
