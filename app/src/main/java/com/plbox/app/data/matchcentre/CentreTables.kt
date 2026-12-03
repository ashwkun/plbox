package com.plbox.app.data.matchcentre

import com.plbox.app.data.pl.PlMappers
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.model.Result
import com.plbox.app.model.StandingRow
import com.plbox.app.model.Table
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The derived tables of content.md A.2 and 5.2, from STANDINGS and SeasonIndex alone (no snapshots):
 * TableAt, AsItStands, Baseline, DayTable, RoundStart, TableImpact and Swing. Pure.
 *
 * A club's result is **counted** when STANDINGS `played` includes it: its FullTime matches in kick-off order, the
 * first `played` of them. Anything after that is uncounted (STANDINGS is `live:false` and lags after FT).
 */
class CentreTables(private val standings: Table, season: List<Match>) {

    private val season: List<Match> = season.distinctBy { it.id }
    private val rows: Map<String, StandingRow> = standings.rows.associateBy { it.club.id }

    /** Per club: its counted and uncounted FullTime matches, by kick-off. */
    private val results: Map<String, Pair<List<Match>, List<Match>>> = rows.mapValues { (id, row) ->
        val fts = this.season.filter { it.isFinished && !it.abandoned && it.involves(id) }.sortedBy { it.kickoff }
        fts.take(row.overall.played) to fts.drop(row.overall.played)
    }

    /** Nobody has played: every table reads "Before the season". */
    val beforeSeason: Boolean get() = rows.values.all { it.overall.played == 0 } && season.none { it.started }

    // ---- The primitives ---------------------------------------------------------------------

    /** TableAt(t): STANDINGS with the counted result of every match that kicked off at or after [t] removed. */
    fun tableAt(t: Instant): List<TableLine> {
        val tallies = start()
        results.forEach { (id, r) -> r.first.filter { !it.kickoff.isBefore(t) }.forEach { m -> tallies[id]?.apply(m, id, -1) } }
        return rank(tallies.values)
    }

    /**
     * AsItStands: STANDINGS plus every uncounted FullTime result and every live match at its current score
     * (Suspended counts at its score; abandoned matches never). [scores] overrides a match's score (Swing).
     */
    fun asItStands(scores: Map<String, Pair<Int, Int>> = emptyMap()): List<TableLine> {
        val tallies = start()
        val counted = results.values.flatMapTo(HashSet()) { r -> r.first.map { it.id } }
        // A scheduled match given a score in [scores] counts too (Stakes: "if we win 1–0").
        val supposed = season.filter { it.id in scores && it.id !in counted && !it.abandoned }
        val pending = (results.values.flatMap { it.second } + season.filter { it.isLive && !it.abandoned } + supposed).distinctBy { it.id }
        pending.forEach { m ->
            val (h, a) = scores[m.id] ?: ((m.home.score ?: 0) to (m.away.score ?: 0))
            tallies[m.home.club.id]?.add(h, a, +1)
            tallies[m.away.club.id]?.add(a, h, +1)
        }
        return rank(tallies.values)
    }

    /** DayTable(d): the table at the end of London date [day]: TableAt(next day 00:00) plus d's uncounted results. */
    fun dayTable(day: LocalDate): List<TableLine> {
        val end = day.plusDays(1).atStartOfDay(LONDON).toInstant()
        val tallies = start()
        results.forEach { (id, r) -> r.first.filter { !it.kickoff.isBefore(end) }.forEach { m -> tallies[id]?.apply(m, id, -1) } }
        results.forEach { (id, r) -> r.second.filter { londonDate(it.kickoff) == day }.forEach { m -> tallies[id]?.apply(m, id, +1) } }
        return rank(tallies.values)
    }

    // ---- Days and rounds ----------------------------------------------------------------------

    /** The matches played (or to be played) on London date [day]; postponed ones left out. */
    fun matchesOn(day: LocalDate): List<Match> = season.filter { it.state != MatchState.Postponed && londonDate(it.kickoff) == day }

    fun firstKickoff(day: LocalDate): Instant? = matchesOn(day).minOfOrNull { it.kickoff }

    /** Baseline for a match day: TableAt(its first kick-off). */
    fun baseline(day: LocalDate): List<TableLine> = firstKickoff(day)?.let(::tableAt) ?: asItStands()

    /**
     * The open day window at [now] (content.md 5.2): from the first kick-off of a London date with PL matches until
     * 06:00 the next morning. Its date, or null outside every window.
     */
    fun windowDate(now: Instant): LocalDate? {
        val today = londonDate(now)
        return listOf(today, today.minusDays(1)).firstOrNull { d ->
            val first = firstKickoff(d) ?: return@firstOrNull false
            val end = d.plusDays(1).atTime(LocalTime.of(6, 0)).atZone(LONDON).toInstant()
            !now.isBefore(first) && now.isBefore(end)
        }
    }

    /** Every match of London date [day] is over (finished, abandoned or called off). */
    fun dayOver(day: LocalDate): Boolean = matchesOn(day).all { it.isFinished || it.abandoned }

    /**
     * RoundStart: TableAt(first kick-off of the latest round that has started). Rounds are matchweeks with displaced
     * matches (over 3 days from the matchweek's median kick-off) set aside (A.2). Null before any round has started.
     */
    fun roundStart(now: Instant): Instant? = season.filter { it.state != MatchState.Postponed && it.matchweek > 0 }
        .groupBy { it.matchweek }
        .mapNotNull { (_, ms) ->
            val sorted = ms.map { it.kickoff }.sorted()
            val median = sorted[sorted.size / 2]
            sorted.firstOrNull { java.time.Duration.between(it, median).abs() <= java.time.Duration.ofDays(3) }
        }
        .filter { !it.isAfter(now) }
        .maxOrNull()

    // ---- Views ----------------------------------------------------------------------------------

    /**
     * The table in the Table screen's mode at [now] (content.md 5.2): AsItStands against Baseline inside a day
     * window ("As it stands · 1 live", "Final for today"), else STANDINGS against RoundStart. [beforeToday] shows the
     * window's Baseline instead (the "Before today" toggle).
     */
    fun current(now: Instant, beforeToday: Boolean = false): TableView {
        if (beforeSeason) return beforeSeasonView()
        val day = windowDate(now)
        if (day != null) {
            val base = baseline(day)
            val dayMatches = matchesOn(day).filter { !it.abandoned }
            val live = dayMatches.count { it.isLive }
            val toPlay = dayMatches.count { it.isUpcoming }
            if (beforeToday) return TableView(TableMode.AsItStands, "Before today", null, base.map { TableRowView(it, null) })
            val title = when {
                live > 0 -> "As it stands · $live live"
                toPlay > 0 -> "As it stands · $toPlay to play"
                londonDate(now) == day -> "Final for today"
                else -> "Final for ${shortDate(day)}"
            }
            val mode = if (live > 0 || toPlay > 0) TableMode.AsItStands else TableMode.FinalForDay
            return TableView(mode, title, null, against(asItStands(), base, withLive = true))
        }
        val official = asItStands()
        val from = roundStart(now)
        val compare = from?.let(::tableAt)
        return TableView(
            TableMode.Official,
            "Premier League",
            from?.let { "▲▼ since ${shortDate(londonDate(it))}" },
            against(official, compare, withLive = false),
        )
    }

    /** DayTable([day]), headed "After Thu 3 Dec", with arrows against that day's start. */
    fun afterDay(day: LocalDate): TableView =
        if (beforeSeason) beforeSeasonView()
        else TableView(TableMode.AfterDay, "After ${shortDate(day)}", null, against(dayTable(day), baseline(day), withLive = false))

    private fun beforeSeasonView() = TableView(
        TableMode.BeforeSeason,
        "Before the season",
        null,
        rows.values.sortedBy { it.club.shortName }.map { TableRowView(Tally(it).line(0, false), null) },
    )

    private fun against(now: List<TableLine>, before: List<TableLine>?, withLive: Boolean): List<TableRowView> {
        // Arrows need a table where clubs had played: against an all-zero start (the season's first day) there are none.
        val was = before?.takeIf { b -> b.any { it.played > 0 } }?.associate { it.club.id to it.position }
        val playing = if (withLive) season.filter { it.isLive && !it.abandoned } else emptyList()
        return now.map { line ->
            TableRowView(line, was?.get(line.club.id)?.let { it - line.position }, playing.firstOrNull { it.involves(line.club.id) })
        }
    }

    // ---- Lines ----------------------------------------------------------------------------------

    /**
     * TableImpact for [clubId] after [match] (A.2): its position under AsItStands against the match day's Baseline,
     * "as it stands" while that London day has other matches live or to play. Once the day is over, DayTable(d)
     * against TableAt(d's first kick-off), dated once London has moved past d.
     */
    fun impact(clubId: String, match: Match, now: Instant): TableImpact? {
        if (beforeSeason || !match.isFinished) return null
        val day = londonDate(match.kickoff)
        val base = baseline(day).firstOrNull { it.club.id == clubId } ?: return null
        val over = dayOver(day)
        val line = (if (over) dayTable(day) else asItStands()).firstOrNull { it.club.id == clubId } ?: return null
        val others = matchesOn(day).any { it.id != match.id && (it.isLive || it.isUpcoming) && !it.abandoned }
        return TableImpact(
            clubId = clubId,
            position = line.position,
            baseline = base.position,
            points = line.points,
            asItStands = !over && others,
            day = if (over && londonDate(now).isAfter(day)) day else null,
            firstDay = baseline(day).all { it.played == 0 },
        )
    }

    /** The club's AsItStands line against Baseline of [day]: position, movement (positive = up). */
    fun standing(clubId: String, day: LocalDate): Pair<Int, Int>? {
        val now = asItStands().firstOrNull { it.club.id == clubId } ?: return null
        val base = baseline(day).firstOrNull { it.club.id == clubId } ?: return null
        return now.position to (base.position - now.position)
    }

    /**
     * Swing (A.2): AsItStands with one more goal for each side of the live [match], from [clubId]'s side. Level:
     * both clauses; ahead: only the opponent's; behind: only ours. A clause equal to the current position is dropped.
     * Null when no clause is left (the plain As it stands line applies).
     */
    fun swing(clubId: String, match: Match, day: LocalDate): String? {
        val h = match.home.score ?: return null
        val a = match.away.score ?: return null
        val (pos, moved) = standing(clubId, day) ?: return null
        val home = match.home.club.id == clubId
        val ours = if (home) h else a
        val theirs = if (home) a else h
        val opponent = if (home) match.away.club else match.home.club
        val us = if (home) match.home.club else match.away.club
        fun after(homeGoals: Int, awayGoals: Int) =
            asItStands(mapOf(match.id to (homeGoals to awayGoals))).firstOrNull { it.club.id == clubId }?.position
        val ourGoal = if (home) after(h + 1, a) else after(h, a + 1)
        val theirGoal = if (home) after(h, a + 1) else after(h + 1, a)
        val clauses = buildList {
            if (ours <= theirs && ourGoal != null && ourGoal != pos) add("${us.shortName} goal → ${ordinal(ourGoal)}")
            if (ours >= theirs && theirGoal != null && theirGoal != pos) add("${opponent.shortName} goal → ${ordinal(theirGoal)}")
        }
        if (clauses.isEmpty()) return null
        return (listOf(asItStandsText(pos, moved)) + clauses).joinToString(" · ")
    }

    /**
     * Stakes (A.2): [clubId]'s AsItStands position with [match] set to 1–0, 0–0 and 0–1 from its side, plus the
     * qualifier. Null when all three are equal or the match has started.
     */
    fun stakes(clubId: String, match: Match, now: Instant): Stakes? {
        if (match.started || beforeSeason) return null
        val home = match.home.club.id == clubId
        fun at(us: Int, them: Int) = asItStands(mapOf(match.id to if (home) us to them else them to us))
            .firstOrNull { it.club.id == clubId }?.position
        val win = at(1, 0) ?: return null
        val draw = at(0, 0) ?: return null
        val loss = at(0, 1) ?: return null
        if (win == draw && draw == loss) return null
        val day = londonDate(match.kickoff)
        val round = season.filter { it.matchweek == match.matchweek && it.id != match.id && !it.abandoned && it.state != MatchState.Postponed }
        val qualifier = when {
            round.any { londonDate(it.kickoff) == day && !it.kickoff.isBefore(match.kickoff) && it.isUpcoming } -> "before today's other games"
            round.any { it.isLive } && round.none { it.isUpcoming && !it.kickoff.isBefore(match.kickoff) } -> "if other results stand"
            // The round's last match: nothing left to qualify.
            round.all { it.kickoff.isBefore(match.kickoff) } -> null
            else -> "on today's table"
        }
        return Stakes(win, draw, loss, qualifier)
    }

    // ---- Internals ------------------------------------------------------------------------------

    private fun start(): MutableMap<String, Tally> = rows.mapValuesTo(LinkedHashMap()) { (_, r) -> Tally(r) }

    private class Tally(val row: StandingRow) {
        var played = row.overall.played
        var won = row.overall.won
        var drawn = row.overall.drawn
        var lost = row.overall.lost
        var gf = row.overall.goalsFor
        var ga = row.overall.goalsAgainst
        var points = row.overall.points

        fun apply(m: Match, clubId: String, sign: Int) {
            val home = m.home.club.id == clubId
            val f = (if (home) m.home.score else m.away.score) ?: return
            val a = (if (home) m.away.score else m.home.score) ?: return
            add(f, a, sign)
        }

        fun add(f: Int, a: Int, sign: Int) {
            played += sign
            gf += sign * f
            ga += sign * a
            when {
                f > a -> { won += sign; points += 3 * sign }
                f == a -> { drawn += sign; points += sign }
                else -> lost += sign
            }
        }

        fun line(position: Int, tied: Boolean) = TableLine(row.club, position, tied, played, won, drawn, lost, gf, ga, points, row.form)
    }

    private fun rank(tallies: Collection<Tally>): List<TableLine> {
        val sorted = tallies.sortedWith(
            compareByDescending<Tally> { it.points }.thenByDescending { it.gf - it.ga }.thenByDescending { it.gf }.thenBy { it.row.position },
        )
        fun key(t: Tally) = Triple(t.points, t.gf - t.ga, t.gf)
        return sorted.mapIndexed { i, t ->
            val first = sorted.indexOfFirst { key(it) == key(t) }
            val tied = sorted.count { key(it) == key(t) } > 1
            t.line(first + 1, tied)
        }
    }

    companion object {
        val LONDON = PlMappers.LONDON
        private val SHORT = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)

        fun londonDate(i: Instant): LocalDate = i.atZone(LONDON).toLocalDate()
        fun shortDate(d: LocalDate): String = SHORT.format(d)

        fun ordinal(n: Int): String {
            val suffix = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
            return "$n$suffix"
        }

        /** "▲3", "▼1", or "" for no move. */
        fun arrow(moved: Int): String = when {
            moved > 0 -> "▲$moved"
            moved < 0 -> "▼${-moved}"
            else -> ""
        }

        /** "As it stands: 9th ▲2" (the arrow only when it differs from Baseline). */
        fun asItStandsText(position: Int, moved: Int): String =
            "As it stands: ${ordinal(position)}" + arrow(moved).let { if (it.isEmpty()) "" else " $it" }

        /**
         * The one TableImpact formatter (A.6): "Up to 7th ▲4 · 21 pts", "Down to 12th ▼1 · 17 pts", "Stay 11th · 19 pts",
         * + " · as it stands"; dated "After Thu 3 Dec: up to 7th ▲4 · 21 pts". [capitalise] when it starts a line.
         */
        fun impactText(i: TableImpact, capitalise: Boolean = true): String {
            val core = when {
                i.firstDay -> ordinal(i.position)
                i.moved > 0 -> "up to ${ordinal(i.position)} ${arrow(i.moved)}"
                i.moved < 0 -> "down to ${ordinal(i.position)} ${arrow(i.moved)}"
                else -> "stay ${ordinal(i.position)}"
            } + " · ${i.points} pts" + if (i.asItStands) " · as it stands" else ""
            return when {
                i.day != null -> "After ${shortDate(i.day)}: $core"
                capitalise -> core.replaceFirstChar { it.uppercase() }
                else -> core
            }
        }

        /** ResultWord headline (A.2): "Spurs beat Fulham 2–1", "Spurs draw 1–1 with Fulham", "Spurs lose 2–1 to Fulham". */
        fun headline(match: Match, clubId: String): String? {
            val r = match.resultFor(clubId) ?: return null
            val home = match.home.club.id == clubId
            val us = if (home) match.home else match.away
            val them = if (home) match.away else match.home
            val hi = maxOf(us.score ?: 0, them.score ?: 0)
            val lo = minOf(us.score ?: 0, them.score ?: 0)
            return when (r) {
                Result.Win -> "${us.club.shortName} beat ${them.club.shortName} $hi–$lo"
                Result.Draw -> "${us.club.shortName} draw $hi–$lo with ${them.club.shortName}"
                Result.Loss -> "${us.club.shortName} lose $hi–$lo to ${them.club.shortName}"
            }
        }
    }
}
