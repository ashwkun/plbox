package com.plbox.app.ui.club

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import com.plbox.app.PlboxApp
import com.plbox.app.data.ClassedNews
import com.plbox.app.data.ClubFocus
import com.plbox.app.data.ClubLogic
import com.plbox.app.data.ClubState
import com.plbox.app.data.Manager
import com.plbox.app.data.MatchSheet
import com.plbox.app.data.NewsLogic
import com.plbox.app.data.TableLine
import com.plbox.app.data.clubLeader
import com.plbox.app.data.clubLeaders
import com.plbox.app.data.clubNews
import com.plbox.app.data.clubStats
import com.plbox.app.data.freshen
import com.plbox.app.data.headToHead
import com.plbox.app.data.managerOf
import com.plbox.app.data.momentumInfo
import com.plbox.app.data.seasonPath
import com.plbox.app.data.settledThrough
import com.plbox.app.data.sheet
import com.plbox.app.data.squad
import com.plbox.app.model.AllTimeH2H
import com.plbox.app.model.Club
import com.plbox.app.model.Clubs
import com.plbox.app.model.Leader
import com.plbox.app.model.LeaderStat
import com.plbox.app.model.Match
import com.plbox.app.model.Player
import com.plbox.app.model.StandingRow
import com.plbox.app.model.Table
import com.plbox.app.ui.Feed
import com.plbox.app.ui.FeedViewModel
import com.plbox.app.ui.Format
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.Instant

/** The Club page's core: matches, table and focus, with every derived line computed off the main thread. */
@Immutable
data class ClubCore(
    val club: Club,
    val now: Instant,
    /** The season (SeasonIndex), with fresh copies of the rounds in play. */
    val season: List<Match>,
    /** The club's matches by kick-off. */
    val matches: List<Match>,
    val focus: ClubFocus,
    /** Line-ups, events and reasons of the focus match from match day on. */
    val sheet: MatchSheet?,
    val manager: Manager?,
    val view: ClubView,
    /** S3: changes to the XI since the previous match (null before the XI is out or without that match's line-up). */
    val changes: com.plbox.app.data.XiChanges? = null,
    /**
     * S4/S6: the live card's Now line, built by Today's A.5 builder ("Fulham lead · 21'", "41' · Marmoush shot
     * saved"); S5: "Half-time · back about 21:02". Null while there is none.
     */
    val nowLine: String? = null,
)

/** One row of the club-centred table: its line, movement against the shown reference and whether it is playing. */
@Immutable
data class TableRowView(
    val line: TableLine,
    val move: Int,
    val live: Boolean,
    /** The club's match in play (its row's live chip "0–1 22'" in place of form, §5.2). */
    val match: Match? = null,
    /** The club's last five results, oldest first (the row's form pills). */
    val form: List<com.plbox.app.model.Result> = emptyList(),
)

@Immutable
data class ClubView(
    /** STANDINGS row: header numbers, home and away records. */
    val row: StandingRow?,
    /** Last five results, oldest first. */
    val form: List<Match>,
    val table: List<TableRowView>,
    val tableTitle: String,
    val tableNote: String?,
    /** S7/S8: "Up to 7th ▲4 · 21 pts · as it stands" (A.6). */
    val impact: String?,
    /** S2/S3: "Win → 7th · Draw → 9th · Defeat → 12th" (A.2). */
    val stakes: String?,
    /** S4–S6: "As it stands: 9th ▲2", only when it differs from Baseline. */
    val asItStands: String?,
    /**
     * S4–S6: the club's As-it-stands line (the same line as its row in the Table ±2), so the header's position,
     * points and GD agree with the row below while the club's match is live.
     */
    val liveLine: TableLine? = null,
)

/** Season numbers with ranks among the 20 clubs (CLUB_LB). */
@Immutable
data class ClubNumbers(val values: Map<String, Double>, val ranks: Map<String, Int>, val played: Int)

@Immutable
data class LeaderPick(val label: String, val unit: String, val leader: Leader)

@Immutable
data class ClubExtras(
    val numbers: ClubNumbers?,
    /** Top scorer, assister and clean sheets (ClubLeaders), each only when above 0. */
    val leaders: List<LeaderPick>,
    /** All-time H2H for the next match, keyed by its id. */
    val h2hFor: String?,
    val h2h: AllTimeH2H?,
)

/** FPL top performers of the result shown on the card. */
@Immutable
data class ClubTop(val matchId: String, val top: com.plbox.app.data.matchcentre.TopPerformers)

@Immutable
data class SeasonPath(val points: List<Pair<Int, Int>>)

class ClubPageViewModel(private val app: PlboxApp, val clubId: String) : FeedViewModel() {

    val core = Feed(viewModelScope, every = { c: ClubCore ->
        when {
            c.focus.state.live -> Duration.ofSeconds(30)
            c.focus.state.matchDay || c.focus.state == ClubState.JustFinished -> Duration.ofMinutes(1)
            else -> Duration.ofMinutes(10)
        }
    }) { force -> loadCore(force) }

    val extras = Feed(viewModelScope) { force -> loadExtras(force) }

    val path = Feed(viewModelScope) { _ ->
        val season = app.league.season.all()
        val n = settledThrough(season)
        SeasonPath(if (n == 0) emptyList() else app.league.seasonPath(clubId, n))
    }

    val squad = Feed(viewModelScope) { force -> app.league.squad(clubId, force) }

    val news = Feed(viewModelScope, every = { _: List<ClassedNews> -> Duration.ofMinutes(10) }) { force ->
        val league = app.league
        val season = league.season.all()
        val focus = ClubLogic.focus(season, clubId, league.clock())
        val matchId = focus.match?.id?.takeIf { focus.state != ClubState.Quiet && focus.state != ClubState.Next }
        // The real final whistle (MOMENTUM period 2's end): a highlights clip or report never reads older than it.
        val fullTime = focus.match?.takeIf { it.isFinished && focus.state.result }?.let { m ->
            runCatching { league.momentumInfo(m.id).periods.firstOrNull { it.id == 2 }?.end }.getOrNull()
        }
        NewsLogic.order(league.clubNews(clubId, matchId, force), focus.match, focus.state, league.clock(), fullTime = fullTime)
    }

    /** FPL availability (Squad watch, Squad badges); FPL is optional, so a failure is [ClubAvailability.None]. */
    val availability = Feed(viewModelScope, every = { _: ClubAvailability -> Duration.ofHours(1) }) { force ->
        val league = app.league
        val boot = com.plbox.app.data.Fpl.get(app.http).boot(force)
        val squad = runCatching { league.squad(clubId) }.getOrNull()
        ClubAvailability.of(boot, clubId, squad, league.season.all(), league.clock())
    }

    private val centreSource by lazy { com.plbox.app.data.matchcentre.CentreSource(app.http, app.league.clock) }

    /**
     * FPL's BPS for the result card's "Top performer" line (S7/S8, content.md 5.3), keyed by match id. Optional: null
     * without FPL or while the focus isn't a result.
     */
    val top = Feed(viewModelScope, every = { t: ClubTop? -> if (t?.top?.provisional == true) Duration.ofMinutes(15) else null }) { _ ->
        val c = core.state.first { it.value != null || !it.loading }.value ?: return@Feed null
        val m = c.focus.match?.takeIf { c.focus.state.result && it.isFinished && !it.abandoned } ?: return@Feed null
        runCatching {
            coroutineScope {
                val boot = async { centreSource.fplBootstrap() }
                val fixture = centreSource.fplFixtures(m.matchweek).firstOrNull { it.code.toString() == m.id }
                com.plbox.app.data.matchcentre.CentreMappers.topPerformers(fixture, boot.await(), m.home.club.id, m.away.club.id, m.home.score, m.away.score)
                    ?.let { ClubTop(m.id, it) }
            }
        }.getOrNull()
    }

    override val feeds = listOf(core, extras, path, squad, news, availability, top)

    private suspend fun loadCore(force: Boolean): ClubCore = coroutineScope {
        val league = app.league
        val now = league.clock()
        val table = async { runCatching { league.table(force) }.getOrNull() }
        val manager = async { runCatching { league.managerOf(clubId) }.getOrNull() }
        var season = league.season.all(force)
        // SeasonIndex scores can be 30 minutes old: refetch the rounds with a match within a day and a half.
        val hot = season.filter { Duration.between(it.kickoff, now).abs() < Duration.ofHours(36) }.map { it.matchweek }.distinct()
        val fresh = hot.map { n -> async { runCatching { league.matchweek(n, force) }.getOrNull() } }
            .awaitAll().filterNotNull().flatten().associateBy { it.id }
        season = season.map { fresh[it.id] ?: it }
        // The round list lags MATCH (it said 0–0 20' while Fulham led 0–1 at 22'). Fetch MATCH for every match that is
        // in play or should be, then take the freshest copy of each (state, then clock, then fetch time), as Today does.
        season = freshen(season, now, force)

        var focus = ClubLogic.focus(season, clubId, now)
        var fm = focus.match
        var sheet = if (fm != null && (focus.state.matchDay || focus.state.live || focus.state.result)) {
            runCatching { league.sheet(fm, force = force) }.getOrNull()
        } else null
        // EVENTS ahead of MATCH (a goal the header hasn't counted yet): bump to a fresh MATCH so the score and the
        // scorer lines agree.
        if (fm != null && sheet != null && fm.started && ClubCopy.eventsAhead(fm, sheet)) {
            runCatching { league.match(fm.id, force = true) }
            season = league.overlay(season)
            focus = ClubLogic.focus(season, clubId, now)
            fm = focus.match
            if (fm != null && ClubCopy.eventsAhead(fm, sheet) && !force) {
                sheet = runCatching { league.sheet(fm, force = true) }.getOrNull() ?: sheet
            }
        }
        if (fm != null && focus.state == ClubState.MatchDay && sheet != null &&
            ((sheet.home?.starters?.size ?: 0) >= 11 || (sheet.away?.starters?.size ?: 0) >= 11)
        ) {
            focus = ClubLogic.focus(season, clubId, now) { it.id == fm.id }
        }
        // S3: compare the XI with the previous finished match's.
        val changes = if (fm != null && focus.state == ClubState.LineupsOut) {
            val mine = sheet?.lineupOf(clubId)?.takeIf { it.starters.size >= 11 }
            val prev = season.filter { it.involves(clubId) && it.isFinished && it.kickoff.isBefore(fm.kickoff) }.maxByOrNull { it.kickoff }
            if (mine != null && prev != null) {
                runCatching { league.sheet(prev) }.getOrNull()?.lineupOf(clubId)?.takeIf { it.starters.size >= 11 }
                    ?.let { ClubLogic.xiChanges(mine, it) }
            } else null
        } else null
        val t = table.await()
        val club = Clubs.get(clubId)
        val nowLine = if (fm != null && focus.state.live) runCatching { nowLine(fm, focus.state, sheet, now, force) }.getOrNull() else null
        ClubCore(
            nowLine = nowLine,
            changes = changes,
            club = club,
            now = now,
            season = season,
            matches = season.filter { it.involves(clubId) }.sortedBy { it.kickoff },
            focus = focus,
            sheet = sheet,
            manager = manager.await() ?: sheet?.managers?.get(clubId)?.let { Manager(null, it, null, null) }
                ?: sheet?.lineupOf(clubId)?.manager?.let { Manager(null, it, null, null) },
            view = ClubViews.build(clubId, t, season, focus, now),
        )
    }

    /**
     * The live card's Now line, read-only from Today's builders (one template per fact, A.6): S4/S6 the A.5 Now line
     * from EVENTS, the newest COMMENTARY page and MOMENTUM's periods; S5 "Half-time · back about 21:02".
     */
    private suspend fun nowLine(m: Match, state: ClubState, sheet: com.plbox.app.data.MatchSheet?, now: Instant, force: Boolean): String? {
        val periods = runCatching { app.league.momentumInfo(m.id, force).periods }.getOrDefault(emptyList())
        if (state == ClubState.HalfTime) {
            val end = periods.firstOrNull { it.id == 1 }?.end
            return listOfNotNull("Half-time", end?.let { "back about ${Format.time(it.plus(Duration.ofMinutes(15)))}" }).joinToString(" · ")
        }
        val commentary = com.plbox.app.data.TodaySources.of(app.league, app.http).latestCommentary(m.id)
        return com.plbox.app.ui.today.TodayFacts.nowLine(
            m, sheet?.events.orEmpty(), commentary, periods, now, com.plbox.app.ui.today.TodayRules.lateAndClose(m),
        )
    }

    /**
     * [season] with MATCH fetched for every match that is live, or kicked off and not over, overlaid so each match is
     * the copy furthest into it: the shared [com.plbox.app.data.freshen] the Table and Today use.
     */
    private suspend fun freshen(season: List<Match>, now: Instant, force: Boolean): List<Match> =
        app.league.freshen(season, force, now)

    private suspend fun loadExtras(force: Boolean): ClubExtras = coroutineScope {
        val league = app.league
        val lb = async { runCatching { league.clubLeaders(force) }.getOrNull() }
        val picks = listOf(
            Triple(LeaderStat.Goals, "Top scorer", "goals"),
            Triple(LeaderStat.Assists, "Most assists", "assists"),
            Triple(LeaderStat.CleanSheets, "Clean sheets", "clean sheets"),
        ).map { (stat, label, unit) -> async { runCatching { league.clubLeader(clubId, stat) }.getOrNull()?.let { LeaderPick(label, unit, it) } } }
        val now = league.clock()
        val next = league.season.all().filter { it.involves(clubId) && it.isUpcoming && it.kickoff.isAfter(now) }.minByOrNull { it.kickoff }
        val h2h = async { next?.let { runCatching { league.headToHead(it.home.club.id, it.away.club.id, force) }.getOrNull() } }
        val rows = lb.await().orEmpty()
        val own = rows.firstOrNull { it.club.id == clubId }
        val values = own?.stats?.values ?: runCatching { league.clubStats(clubId) }.getOrNull()?.values
        val numbers = values?.let { v ->
            val ranks = if (rows.size >= 2) mapOf(
                "goals" to com.plbox.app.data.Derive.ranks(rows, "goals")[clubId],
                "goalsConceded" to com.plbox.app.data.Derive.ranks(rows, "goalsConceded", ascending = true)[clubId],
                "cleanSheets" to com.plbox.app.data.Derive.ranks(rows, "cleanSheets")[clubId],
                "possessionPercentage" to com.plbox.app.data.Derive.ranks(rows, "possessionPercentage")[clubId],
                "passingAccuracy" to com.plbox.app.data.Derive.ranks(rows, "passingAccuracy")[clubId],
                "totalShots" to com.plbox.app.data.Derive.ranks(rows, "totalShots")[clubId],
            ).mapNotNull { (k, r) -> r?.let { k to it } }.toMap() else emptyMap()
            ClubNumbers(v, ranks, (v["gamesPlayed"] ?: 0.0).toInt())
        }
        ClubExtras(numbers, picks.awaitAll().filterNotNull(), next?.id, h2h.await())
    }
}

/** Builds the derived lines of [ClubView] (content.md 5.3, A.2). */
object ClubViews {
    fun build(clubId: String, table: Table?, season: List<Match>, focus: ClubFocus, now: Instant): ClubView {
        val row = table?.rows?.firstOrNull { it.club.id == clubId }
        val form = ClubLogic.form(season, clubId)
        if (table == null) return ClubView(row, form, emptyList(), "Table", null, null, null, null)
        val zone = ClubLogic.LONDON
        val date = ClubLogic.windowDate(season, now, zone)
        val fm = focus.match
        val current = ClubLogic.asItStands(table, season)
        val resultDate = fm?.kickoff?.atZone(zone)?.toLocalDate()
        // Inside a day window the Table ±2 is the Table screen's table, under the Table screen's header (5.2).
        val window = com.plbox.app.data.TableModes.dayWindow(now, season)
        val (base, title, note) = when {
            window != null -> Triple(ClubLogic.baseline(table, season, window.date, zone), windowTitle(window, season, now), null)
            focus.state.result && resultDate != null ->
                Triple(ClubLogic.baseline(table, season, resultDate, zone), "Table", "Since ${Format.shortDate(resultDate)}")
            else -> {
                val started = season.filter { !it.kickoff.isAfter(now) && it.matchweek > 0 }.maxByOrNull { it.matchweek }?.matchweek
                val roundFirst = started?.let { n -> season.filter { it.matchweek == n }.minOfOrNull { it.kickoff } }
                if (roundFirst == null) Triple(current, "Table", null)
                else Triple(ClubLogic.tableAt(table, season, roundFirst), "Table", "Since ${Format.shortDate(roundFirst.atZone(zone).toLocalDate())}")
            }
        }
        val basePos = base.associate { it.club.id to it.position }
        val playing = season.filter { it.isLive }
        val rows = ClubLogic.around(current, clubId).map { line ->
            val id = line.club.id
            val live = playing.firstOrNull { it.involves(id) }
            TableRowView(
                line, (basePos[id] ?: line.position) - line.position, live != null, match = live,
                form = ClubLogic.form(season, id).mapNotNull { it.resultFor(id) },
            )
        }

        val impact = if (focus.state.result && fm != null) {
            ClubLogic.impact(table, season, fm, clubId, now, zone)?.let { ClubLogic.impactText(it, Format::shortDate) }
        } else null
        val stakes = if (focus.state.matchDay && fm != null) {
            ClubLogic.stakes(table, season, fm, clubId, now, zone)?.let(ClubLogic::stakesText)
        } else null
        val asIt = if (focus.state.live) {
            val mine = current.firstOrNull { it.club.id == clubId }?.position
            val b = ClubLogic.baseline(table, season, date, zone).firstOrNull { it.club.id == clubId }?.position
            if (mine != null && b != null) ClubLogic.asItStandsText(mine, b) else null
        } else null
        val liveLine = if (focus.state.live) current.firstOrNull { it.club.id == clubId } else null
        return ClubView(row, form, rows, title, note, impact, stakes, asIt, liveLine)
    }
}

/** "As it stands · 1 game live", "As it stands · 3 more games today", "Final for today" ("Final for Thu 3 Dec" after midnight). */
internal fun windowTitle(w: com.plbox.app.data.DayWindow, season: List<Match>, now: Instant): String {
    val st = com.plbox.app.data.TableModes.status(w, season)
    return when {
        st.live > 0 || st.toPlay > 0 ->
            com.plbox.app.data.asItStandsTitle(st.live, st.toPlay, com.plbox.app.data.Rounds.londonDate(now) == w.date)
        com.plbox.app.data.Rounds.londonDate(now) == w.date -> "Final for today"
        else -> "Final for ${Format.shortDate(w.date)}"
    }
}

/** The squad grouped for the Squad section (3.6): GK, DEF, MID, FWD, each by shirt number. */
fun squadGroups(players: List<Player>): List<Pair<String, List<Player>>> {
    val labels = listOf(
        com.plbox.app.model.Position.Goalkeeper to "Goalkeepers",
        com.plbox.app.model.Position.Defender to "Defenders",
        com.plbox.app.model.Position.Midfielder to "Midfielders",
        com.plbox.app.model.Position.Forward to "Forwards",
    )
    return labels.mapNotNull { (pos, label) ->
        players.filter { it.ref.position == pos }.sortedBy { it.ref.shirt ?: 99 }.takeIf { it.isNotEmpty() }?.let { label to it }
    }
}
