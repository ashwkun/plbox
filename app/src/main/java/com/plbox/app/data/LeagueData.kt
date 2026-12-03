package com.plbox.app.data

import com.plbox.app.data.pl.CommentaryDto
import com.plbox.app.data.pl.LeagueMappers
import com.plbox.app.data.pl.Page
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.model.AllTimeH2H
import com.plbox.app.model.Club
import com.plbox.app.model.ClubLeader
import com.plbox.app.model.Clubs
import com.plbox.app.model.Commentary
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.MatchState
import com.plbox.app.model.MomentumInfo
import com.plbox.app.model.PlayerRef
import com.plbox.app.model.Table
import com.plbox.app.model.TimelineEvent
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject
import java.time.Duration

/**
 * Caches for the aliases League didn't have before the redesign (design.md 0.1). Reached through
 * the extension functions below, e.g. `league.clubLeaders()`, `league.standingsAfter(12)`.
 */
internal class LeagueData(private val league: League) {
    private val clock = league.clock

    private class ForMatch<V>(val value: V, val state: MatchState)

    private fun <V> matchTtl(live: Duration, idle: Duration): (ForMatch<V>) -> Duration? = { v ->
        when (v.state) {
            MatchState.FullTime -> null
            MatchState.Live, MatchState.HalfTime -> live
            else -> idle
        }
    }

    val teams = TtlCache<Unit, List<Club>>(clock) { Duration.ofDays(7) }
    val gameweek = TtlCache<Unit, Int>(clock) { Duration.ofMinutes(10) }
    val after = TtlCache<Int, Table>(clock) { t -> if (t.matchweek > 0 && t.matchweek < (currentKnown() ?: Int.MAX_VALUE)) null else Duration.ofMinutes(10) }
    val clubLeaders = TtlCache<Unit, List<ClubLeader>>(clock) { Duration.ofHours(6) }
    val h2h = TtlCache<Pair<String, String>, AllTimeH2H>(clock) { Duration.ofDays(7) }
    val clubForm = TtlCache<String, List<Match>>(clock) { Duration.ofHours(1) }
    val next = TtlCache<String, Match?>(clock) { Duration.ofHours(1) }
    val career = TtlCache<String, JsonObject>(clock) { Duration.ofDays(7) }
    private val timelines = TtlCache<String, ForMatch<List<TimelineEvent>>>(clock, matchTtl(Duration.ofSeconds(20), Duration.ofMinutes(5)))
    private val momenta = TtlCache<String, ForMatch<MomentumInfo>>(clock, matchTtl(Duration.ofSeconds(60), Duration.ofMinutes(5)))

    private fun currentKnown(): Int? = gameweek.peek(Unit)

    suspend fun timeline(id: String, force: Boolean): List<TimelineEvent> = timelines.get(id, force) {
        val state = league.cachedMatch(id)?.state ?: MatchState.Scheduled
        ForMatch(LeagueMappers.timeline(league.api.timeline(id)), state)
    }.value

    suspend fun momentum(id: String, force: Boolean): MomentumInfo = momenta.get(id, force) {
        val state = league.cachedMatch(id)?.state ?: MatchState.Scheduled
        ForMatch(LeagueMappers.momentum(league.api.momentumFull(id)), state)
    }.value
}

// ---- League ----------------------------------------------------------------------------------

/** TEAMS: the 20 clubs, alphabetical by short name. Also verifies abbrs (design.md 0.2.3). */
suspend fun League.teams(force: Boolean = false): List<Club> = data.teams.get(Unit, force) {
    val page = api.teams()
    LeagueMappers.learnTeams(page)
    page.data.map { Clubs.get(it.id, it.name, it.shortName, it.abbr) }.sortedBy { it.shortName }
}

/** CURRENT_MW: the matchweek the Premier League site treats as current. */
suspend fun League.officialMatchweek(force: Boolean = false): Int = data.gameweek.get(Unit, force) {
    api.currentGameweek().matchweek.takeIf { it in 1..38 } ?: error("No current matchweek")
}

/** MW_STANDINGS(N): the table as it stood after matchweek [n]; cached forever once in the past. */
suspend fun League.standingsAfter(n: Int, force: Boolean = false): Table = data.after.get(n, force) {
    PlMappers.table(api.standingsAfter(n)).let { if (it.matchweek == 0) it.copy(matchweek = n) else it }
}

/**
 * Table movement per club id: position after MW_STANDINGS(N−1) minus position now, where N is
 * STANDINGS.matchweek (design.md D9). Positive = moved up. Empty before matchweek 2.
 */
suspend fun League.movement(force: Boolean = false): Map<String, Int> {
    val now = table(force)
    if (now.matchweek < 2) return emptyMap()
    val before = runCatching { standingsAfter(now.matchweek - 1) }.getOrNull() ?: return emptyMap()
    return Derive.movement(now, before)
}

/** CLUB_LB: all 20 clubs with season stats; sort on the client. */
suspend fun League.clubLeaders(force: Boolean = false): List<ClubLeader> =
    data.clubLeaders.get(Unit, force) { LeagueMappers.clubLeaders(api.clubLeaders(20)) }

/** H2H(home, away): all-time Premier League, oriented to [homeId]. */
suspend fun League.headToHead(homeId: String, awayId: String, force: Boolean = false): AllTimeH2H =
    data.h2h.get(homeId to awayId, force) { LeagueMappers.headToHead(api.headToHead(homeId, awayId), homeId) }

/** CLUB_FORM(t): recent matches, newest first. */
suspend fun League.clubForm(teamId: String, force: Boolean = false): List<Match> = data.clubForm.get(teamId, force) {
    api.clubForm(teamId).mapNotNull(PlMappers::match).sortedByDescending { it.kickoff }
}

/** NEXT(t): the club's next match, or null when the season is over. */
suspend fun League.nextFixture(teamId: String, force: Boolean = false): Match? = data.next.get(teamId, force) {
    runCatching { api.nextFixture(teamId) }.getOrNull()?.let(PlMappers::match)
}

/** SQUAD(t), cached a day; also teaches the name cache. */
suspend fun League.squad(teamId: String, force: Boolean = false) = names.squad(teamId, force)

/** CAREER(p), unmapped. */
suspend fun League.career(playerId: String, force: Boolean = false): JsonObject =
    data.career.get(playerId, force) { api.career(playerId) }

/** TIMELINE(id): events with exact seconds, in order. */
suspend fun League.timeline(matchId: String, force: Boolean = false): List<TimelineEvent> = data.timeline(matchId, force)

/** MOMENTUM(id): per-minute momentum, period starts (for commentary minutes) and formation places. */
suspend fun League.momentumInfo(matchId: String, force: Boolean = false): MomentumInfo = data.momentum(matchId, force)

/** One page of COMMENTARY (newest first); pass [next] from the previous page to go further back. */
suspend fun League.commentaryPage(matchId: String, next: String? = null): Pair<List<Commentary>, String?> {
    val page: Page<CommentaryDto> = api.commentaryPage(matchId, next)
    return PlMappers.commentary(page.data) to page.pagination?.next
}

/**
 * Names for the players in [events] of [match]: line-ups of the same match, then both squads,
 * then PLAYER_BASIC (design.md 0.2.2). Unresolvable ids are left out.
 */
suspend fun League.resolveNames(match: Match, events: List<MatchEvent>): Map<String, PlayerRef> = coroutineScope {
    val ids = events.flatMap { listOfNotNull(it.playerId, it.otherId) }
    val lineups = async { runCatching { lineups(match) }.getOrNull()?.toList().orEmpty().filterNotNull() }
    names.resolve(ids, lineups.await(), listOf(match.home.club.id, match.away.club.id))
}

/** Events with names filled in from [resolveNames]. */
suspend fun League.namedEvents(match: Match, events: List<MatchEvent>): List<MatchEvent> {
    val refs = resolveNames(match, events)
    return events.map { e -> e.copy(player = e.player ?: refs[e.playerId]?.name, other = e.other ?: refs[e.otherId]?.name) }
}
