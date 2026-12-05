package com.plbox.app.data

import com.plbox.app.data.pl.PlMappers
import com.plbox.app.model.LeagueRules
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.model.Record
import com.plbox.app.model.StandingRow
import com.plbox.app.model.Table
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * The day window (content.md 5.2): from the first kick-off of a London date with PL matches until 06:00 London
 * the next morning. [date] is the window's date (also after midnight).
 */
data class DayWindow(val date: LocalDate, val firstKickoff: Instant, val end: Instant)

/** Where the matches of a day window stand: drives "As it stands · 1 game live", "… · 3 more games today", "Final for today". */
data class WindowStatus(val live: Int, val toPlay: Int) {
    val final get() = live == 0 && toPlay == 0
}

/** Which record a table is ranked by (Table screen toggle). */
enum class Split(val label: String) { Overall("Overall"), Home("Home"), Away("Away") }

/**
 * The table modes of content.md 5.2 and Appendix A.2, as pure functions over STANDINGS and SeasonIndex. No
 * snapshots are kept: every earlier table is [tableAt] of the current one.
 */
object TableModes {
    private val LONDON = PlMappers.LONDON
    private val MORNING = LocalTime.of(6, 0)

    /** A real kick-off: not postponed and not on a placeholder instant. */
    private fun dated(m: Match) = m.state != MatchState.Postponed && !m.tbc

    /** The day window containing [now], or null outside every window. */
    fun dayWindow(now: Instant, all: List<Match>): DayWindow? {
        val today = Rounds.londonDate(now)
        for (d in listOf(today, today.minusDays(1))) {
            val first = all.asSequence().filter { dated(it) && Rounds.londonDate(it.kickoff) == d }.minOfOrNull { it.kickoff } ?: continue
            val end = d.plusDays(1).atTime(MORNING).atZone(LONDON).toInstant()
            if (!now.isBefore(first) && now.isBefore(end)) return DayWindow(d, first, end)
        }
        return null
    }

    /** The matches played on the window's date. */
    fun windowMatches(window: DayWindow, all: List<Match>): List<Match> =
        all.filter { it.state != MatchState.Postponed && Rounds.londonDate(it.kickoff) == window.date }

    fun status(window: DayWindow, all: List<Match>): WindowStatus {
        val ms = windowMatches(window, all)
        return WindowStatus(live = ms.count { it.isLive }, toPlay = ms.count { it.state == MatchState.Scheduled })
    }

    /**
     * Per club, the ids of the FullTime matches STANDINGS already counts: the club's FullTime matches by kick-off,
     * the first `played` of them (content.md A.2 TableAt).
     */
    fun counted(table: Table, all: List<Match>): Map<String, Set<String>> {
        val finished = all.filter { it.isFinished && !it.abandoned }.sortedBy { it.kickoff }
        return table.rows.associate { r ->
            r.club.id to finished.filter { it.involves(r.club.id) }.take(r.overall.played).map { it.id }.toSet()
        }
    }

    /**
     * TableAt(t): STANDINGS with the counted result of every match that kicked off at or after [t] removed,
     * re-ranked by points, goal difference, goals for.
     */
    fun tableAt(t: Instant, table: Table, all: List<Match>): Table {
        val counted = counted(table, all)
        val byId = all.associateBy { it.id }
        val rows = table.rows.map { r ->
            val gone = counted[r.club.id].orEmpty().mapNotNull(byId::get).filter { !it.kickoff.isBefore(t) }
            gone.fold(r) { acc, m -> acc.apply(m, -1) }
        }
        return Table(table.matchweek, rank(rows, table.rows))
    }

    /**
     * AsItStands: STANDINGS plus, for each match live or finished in the window whose result STANDINGS doesn't
     * count yet, its current score. Abandoned matches are left out; suspended ones count at their score.
     */
    fun asItStands(table: Table, all: List<Match>, window: DayWindow): Table {
        val counted = counted(table, all)
        val ms = windowMatches(window, all).filter { (it.isLive || it.isFinished) && !it.abandoned && it.hasScore }
        if (ms.isEmpty()) return table
        val rows = table.rows.map { r ->
            ms.filter { it.involves(r.club.id) && it.id !in counted[r.club.id].orEmpty() }.fold(r) { acc, m -> acc.apply(m, +1) }
        }
        return Table(table.matchweek, rank(rows, table.rows))
    }

    /** Baseline: TableAt(first kick-off of the window's date). */
    fun baseline(table: Table, all: List<Match>, window: DayWindow): Table = tableAt(window.firstKickoff, table, all)

    /** RoundStart: TableAt(first kick-off of the latest round that has started), and that kick-off. */
    fun roundStart(table: Table, all: List<Match>, rounds: List<Round>, now: Instant): Pair<Table, Instant>? {
        val round = Rounds.latestStarted(rounds, now) ?: return null
        val t = round.firstKickoff ?: return null
        return tableAt(t, table, all) to t
    }

    /** True when every row's home and away records add up to its overall one (MW_STANDINGS carries splits). */
    fun hasSplits(table: Table): Boolean = table.rows.isNotEmpty() &&
        table.rows.all { it.home.played + it.away.played == it.overall.played } &&
        table.rows.any { it.home.played > 0 || it.overall.played == 0 }

    /** Before the season: nobody has played. */
    fun preSeason(table: Table): Boolean = table.rows.all { it.overall.played == 0 }

    /**
     * Position labels with ties (content.md 5.2): rows share "=5" only when points, goal difference and goals for
     * are all equal. [rows] in table order; returns the label per club id.
     */
    fun positionLabels(rows: List<StandingRow>, split: Split = Split.Overall): Map<String, String> {
        val recs = rows.map { it.club.id to it.record(split) }
        val out = HashMap<String, String>()
        var i = 0
        while (i < recs.size) {
            var j = i
            while (j + 1 < recs.size && same(recs[i].second, recs[j + 1].second)) j++
            val pos = recs[i].second.position.takeIf { it > 0 } ?: (i + 1)
            for (k in i..j) out[recs[k].first] = if (j > i) "=$pos" else "$pos"
            i = j + 1
        }
        return out
    }

    private fun same(a: Record, b: Record) = a.points == b.points && a.goalDifference == b.goalDifference && a.goalsFor == b.goalsFor

    /**
     * Rank [rows] by points, goal difference, goals for; full ties keep the order of [reference] (the API's own
     * tie-breaks). Overall, home and away are each ranked by their own record.
     */
    fun rank(rows: List<StandingRow>, reference: List<StandingRow> = rows): List<StandingRow> {
        val order = reference.mapIndexed { i, r -> r.club.id to i }.toMap()
        fun ranking(split: Split): Map<String, Int> = rows.sortedWith(
            compareByDescending<StandingRow> { it.record(split).points }
                .thenByDescending { it.record(split).goalDifference }
                .thenByDescending { it.record(split).goalsFor }
                .thenBy { order[it.club.id] ?: Int.MAX_VALUE },
        ).mapIndexed { i, r -> r.club.id to i + 1 }.toMap()
        val overall = ranking(Split.Overall)
        val home = ranking(Split.Home)
        val away = ranking(Split.Away)
        return rows.map { r ->
            val p = overall.getValue(r.club.id)
            r.copy(
                position = p,
                overall = r.overall.copy(position = p),
                home = r.home.copy(position = home.getValue(r.club.id)),
                away = r.away.copy(position = away.getValue(r.club.id)),
                zone = LeagueRules.zoneOf(p),
            )
        }.sortedBy { it.position }
    }

    /** This row with match [m]'s current result added ([sign] +1) or removed (−1). */
    private fun StandingRow.apply(m: Match, sign: Int): StandingRow {
        val id = club.id
        val mine = m.sideOf(id)?.score ?: return this
        val theirs = m.opponentOf(id).score ?: return this
        fun Record.with(): Record = copy(
            played = played + sign,
            won = won + if (mine > theirs) sign else 0,
            drawn = drawn + if (mine == theirs) sign else 0,
            lost = lost + if (mine < theirs) sign else 0,
            goalsFor = goalsFor + sign * mine,
            goalsAgainst = goalsAgainst + sign * theirs,
            points = points + sign * when {
                mine > theirs -> 3
                mine == theirs -> 1
                else -> 0
            },
        )
        return if (m.isHome(id)) copy(overall = overall.with(), home = home.with()) else copy(overall = overall.with(), away = away.with())
    }
}

/** The record a [Split] ranks by. */
fun StandingRow.record(split: Split): Record = when (split) {
    Split.Overall -> overall
    Split.Home -> home
    Split.Away -> away
}

/**
 * Which table a surface shows at a moment, how it is headed and what its arrows compare with (content.md 5.2,
 * A.2 Arrows). The one place that decides it: the Table screen's header and Today's T both read it.
 */
data class TableFrame(
    /** The day window, when [now] is inside one: AsItStands with arrows vs Baseline. */
    val window: DayWindow?,
    /** "As it stands · 1 game live", "As it stands · 3 more games today", "Final for today", "Final for Thu 3 Dec", "Since Thu 3 Dec", "Since Tue 1 Dec". */
    val header: String?,
    /** The arrow legend: "vs start of today", "since Thu 3 Dec", "since Tue 1 Dec"; null without arrows. */
    val arrowsLabel: String?,
    /** The arrows compare with TableAt(this instant); null: no arrows. */
    val referenceAt: Instant?,
    /** True outside a window while a club-centred table follows a held result ("Since Thu 3 Dec"). */
    val sinceResult: Boolean = false,
) {
    val asItStands get() = window != null
}

/**
 * The caption over a table that can still change today, saying what is left: "As it stands · 2 games live", "As it stands · 6 more games today" ("· 1 more game" when the
 * window isn't today's date).
 */
fun asItStandsTitle(live: Int, toPlay: Int, today: Boolean): String {
    fun games(n: Int) = if (n == 1) "game" else "games"
    return if (live > 0) "As it stands · $live ${games(live)} live"
    else "As it stands · $toPlay more ${games(toPlay)}${if (today) " today" else ""}"
}

private val FRAME_DAY = java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.UK)

/**
 * The frame at [now]. [heldResult] is the club's result while it is the club's focus before the hold end (S8):
 * club-centred tables (Today's T, the Club page's Table ±2) pass it, and outside a day window they then compare
 * with that match day's Baseline, headed "Since Thu 3 Dec". The Table screen never passes it.
 */
fun TableModes.frame(now: Instant, all: List<Match>, rounds: List<Round> = Rounds.build(all), heldResult: Match? = null): TableFrame {
    val w = dayWindow(now, all)
    if (w != null) {
        val s = status(w, all)
        val today = Rounds.londonDate(now) == w.date
        val header = when {
            s.live > 0 || s.toPlay > 0 -> asItStandsTitle(s.live, s.toPlay, today)
            today -> "Final for today"
            else -> "Final for ${FRAME_DAY.format(w.date)}"
        }
        return TableFrame(w, header, if (today) "vs start of today" else "vs start of ${FRAME_DAY.format(w.date)}", w.firstKickoff)
    }
    if (heldResult != null) {
        val day = Rounds.londonDate(heldResult.kickoff)
        val first = all.filter { it.state != MatchState.Postponed && !it.tbc && Rounds.londonDate(it.kickoff) == day }
            .minOfOrNull { it.kickoff } ?: heldResult.kickoff
        val d = FRAME_DAY.format(day)
        return TableFrame(null, "Since $d", "since $d", first, sinceResult = true)
    }
    val at = Rounds.latestStarted(rounds, now)?.firstKickoff ?: return TableFrame(null, null, null, null)
    val d = FRAME_DAY.format(Rounds.londonDate(at))
    return TableFrame(null, "Since $d", "since $d", at)
}

/**
 * The latest started round at [now] and how many of its matches (postponed and abandoned ones aside) are still to
 * finish: 0 reads "After matchweek 13", 1 reads "Matchweek 13 · 1 game left" (content.md 5.2, A.2 Round).
 */
fun TableModes.roundToPlay(now: Instant, all: List<Match>, rounds: List<Round> = Rounds.build(all)): Pair<Int, Int>? {
    val r = Rounds.latestStarted(rounds, now) ?: return null
    val ms = all.filter { r.contains(Rounds.londonDate(it.kickoff)) && it.state != MatchState.Postponed && !it.abandoned }
    val left = ms.count { !it.isFinished }
    return r.number to left
}
