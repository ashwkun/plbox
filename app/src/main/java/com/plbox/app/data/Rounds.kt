package com.plbox.app.data

import com.plbox.app.data.pl.PlMappers
import com.plbox.app.model.LeagueRules
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/**
 * Round N (content.md A.2): the date block of matchweek N. Its *core days* are the London dates of the matchweek's
 * matches after setting aside displaced ones (kick-off more than 3 days from the matchweek's median kick-off).
 * Round N covers the dates from the day after round N−1's last core day up to round N's last core day; round 1
 * has no lower bound and round 38 no upper bound, so every match belongs to exactly one round.
 */
data class Round(
    val number: Int,
    /** First London date the round covers, or null (round 1: open). */
    val from: LocalDate?,
    /** Last core day (London); null only for a matchweek with no matches yet. */
    val to: LocalDate?,
    /** First and last core kick-off, for "Starts Sat 5 Dec, 12:30" and the "since Tue 1 Dec" label. */
    val firstKickoff: Instant?,
    val lastKickoff: Instant?,
    /** No match of the matchweek is known yet: the round covers no date (but the last round still closes the season). */
    val empty: Boolean = false,
) {
    fun contains(date: LocalDate): Boolean {
        if (empty && number != LeagueRules.MATCHWEEKS) return false
        return (from == null || !date.isBefore(from)) && (to == null || !date.isAfter(to))
    }
}

/** One Matches page: a round, its matches (any matchweek) and pointers for matchweek-N matches played elsewhere. */
data class RoundPage(
    val round: Round,
    /** Matches played on the round's dates, with placeholder kick-offs flagged [Match.tbc]. */
    val matches: List<Match>,
    /** Matches of matchweek N played in another round ("moved to Wed 17 Feb"). */
    val moved: List<Match>,
) {
    val number get() = round.number
    /** First and last kick-off actually on the page (the date range under the title). */
    val first: Instant? get() = matches.minOfOrNull { it.kickoff }
    val last: Instant? get() = matches.maxOfOrNull { it.kickoff }
}

object Rounds {
    private val LONDON = PlMappers.LONDON

    /** Displaced = more than this far from its matchweek's median kick-off (A.2 Round). */
    private val DISPLACED = Duration.ofDays(3)

    fun londonDate(i: Instant): LocalDate = i.atZone(LONDON).toLocalDate()

    /** True when [m] kicks off more than 3 days from its matchweek's median kick-off. */
    fun displaced(m: Match, median: Instant?): Boolean =
        median != null && Duration.between(m.kickoff, median).abs() > DISPLACED

    /** Median kick-off per matchweek. */
    fun medians(all: List<Match>): Map<Int, Instant> =
        all.filter { it.matchweek in 1..LeagueRules.MATCHWEEKS }.groupBy { it.matchweek }.mapValues { (_, ms) ->
            val sorted = ms.map { it.kickoff }.sorted()
            sorted[sorted.size / 2]
        }

    /** The 38 rounds of the season, in order (A.2). */
    fun build(all: List<Match>): List<Round> {
        val medians = medians(all)
        val byWeek = all.groupBy { it.matchweek }
        var previousEnd: LocalDate? = null
        return (1..LeagueRules.MATCHWEEKS).map { n ->
            val core = byWeek[n].orEmpty().filter { !displaced(it, medians[n]) }.sortedBy { it.kickoff }
            val lastCore = core.maxOfOrNull { londonDate(it.kickoff) }
            // Never let a round end before the previous one (a wholly displaced matchweek in odd data).
            val end = listOfNotNull(lastCore, previousEnd).maxOrNull()
            val round = Round(
                number = n,
                from = if (n == 1) null else previousEnd?.plusDays(1),
                to = if (n == LeagueRules.MATCHWEEKS) null else end,
                firstKickoff = core.firstOrNull()?.kickoff,
                lastKickoff = core.lastOrNull()?.kickoff,
                empty = core.isEmpty(),
            )
            previousEnd = end
            round
        }
    }

    /** The round whose dates contain [date] (London), or the nearest one. */
    fun roundOf(date: LocalDate, rounds: List<Round>): Round =
        rounds.firstOrNull { it.contains(date) } ?: if (rounds.firstOrNull()?.to?.let { date.isBefore(it) } == true) rounds.first() else rounds.last()

    /**
     * Placeholder instants (content.md 2.2 Time TBC): per matchweek but 38, its most common kick-off instant while
     * at least 6 of its matches share it.
     */
    fun placeholders(all: List<Match>): Map<Int, Instant> =
        all.filter { it.matchweek in 1 until LeagueRules.MATCHWEEKS && it.state == MatchState.Scheduled }
            .groupBy { it.matchweek }
            .mapNotNull { (n, ms) ->
                val top = ms.groupingBy { it.kickoff }.eachCount().maxByOrNull { it.value } ?: return@mapNotNull null
                if (top.value >= 6) n to top.key else null
            }.toMap()

    /** [all] with every match on its matchweek's placeholder instant flagged `tbc` (rows then read "TBC"). */
    fun withPlaceholders(all: List<Match>): List<Match> {
        val ph = placeholders(all)
        if (ph.isEmpty()) return all
        return all.map { m -> if (!m.tbc && m.state == MatchState.Scheduled && ph[m.matchweek] == m.kickoff) m.copy(tbc = true) else m }
    }

    /** Every page of the Matches tab (content.md 5.1). [all] should already carry placeholder flags. */
    fun pages(all: List<Match>, rounds: List<Round> = build(all)): List<RoundPage> {
        val byRound = all.groupBy { roundOf(londonDate(it.kickoff), rounds).number }
        return rounds.map { r ->
            val here = byRound[r.number].orEmpty().sortedBy { it.kickoff }
            val moved = all.filter { it.matchweek == r.number && !r.contains(londonDate(it.kickoff)) }.sortedBy { it.kickoff }
            RoundPage(r, here, moved)
        }
    }

    /**
     * The default page (content.md 5.1): the round containing today when any PL match is live or due today; else
     * the round of the next unplayed match, unless the last completed round finished under 24 h ago and that next
     * match is more than 24 h away, in which case the completed one. Postponed matches never count as unplayed.
     */
    fun defaultRound(all: List<Match>, rounds: List<Round>, now: Instant): Int {
        if (rounds.isEmpty()) return 1
        val today = londonDate(now)
        val liveOrDueToday = all.any { m ->
            m.isLive || (m.state == MatchState.Scheduled && londonDate(m.kickoff) == today)
        }
        if (liveOrDueToday) return roundOf(today, rounds).number
        val next = all.filter { it.state == MatchState.Scheduled && !it.kickoff.isBefore(now) }.minByOrNull { it.kickoff }
            ?: all.filter { it.state == MatchState.Scheduled }.minByOrNull { it.kickoff }
            ?: return rounds.lastOrNull { r -> r.lastKickoff?.isBefore(now) == true }?.number ?: rounds.last().number
        val nextRound = roundOf(londonDate(next.kickoff), rounds)
        // The last round whose matches have all been played (an estimated end: last kick-off + 2 h).
        val completed = rounds.lastOrNull { r ->
            r.number < nextRound.number && r.lastKickoff != null && r.lastKickoff.plus(FINISH).isBefore(now)
        }
        if (completed != null) {
            val ended = completed.lastKickoff!!.plus(FINISH)
            val recent = Duration.between(ended, now) < Duration.ofHours(24)
            val farOff = Duration.between(now, next.kickoff) > Duration.ofHours(24)
            if (recent && farOff) return completed.number
        }
        return nextRound.number
    }

    /** About how long after kick-off a match is over. */
    private val FINISH = Duration.ofMinutes(115)

    /** The latest round that has started by [now] (its first core kick-off is past), for RoundStart arrows. */
    fun latestStarted(rounds: List<Round>, now: Instant): Round? =
        rounds.lastOrNull { it.firstKickoff != null && !it.firstKickoff.isAfter(now) }
}
