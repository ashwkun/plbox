package com.plbox.app.data

import com.plbox.app.model.BigGame
import com.plbox.app.model.ClubLeader
import com.plbox.app.model.Commentary
import com.plbox.app.model.EventKind
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.MatchPeriod
import com.plbox.app.model.MatchState
import com.plbox.app.model.MatchweekSummary
import com.plbox.app.model.PositionChange
import com.plbox.app.model.Preview
import com.plbox.app.model.StandingRow
import com.plbox.app.model.Table
import java.time.Duration
import java.time.Instant
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The derived values of design.md 0.3, computed and never typed in. Pure functions, unit-tested in
 * DeriveTest against recorded payloads.
 */
object Derive {

    // ---- Table ------------------------------------------------------------------------------

    /** Position after the previous matchweek minus position now, per club id. Positive = up. */
    fun movement(now: Table, before: Table): Map<String, Int> {
        val prev = before.rows.associate { it.club.id to it.position }
        return now.rows.mapNotNull { r -> prev[r.club.id]?.let { r.club.id to (it - r.position) } }.toMap()
    }

    /** [now] with each row's previousPosition taken from [before] (so StandingRow.movement works). */
    fun withMovement(now: Table, before: Table?): Table {
        if (before == null) return now
        val prev = before.rows.associate { it.club.id to it.position }
        return now.copy(rows = now.rows.map { it.copy(previousPosition = prev[it.club.id]) })
    }

    /** Points behind the leader (0 for the leader). */
    fun gapToLeader(table: Table, clubId: String): Int? {
        val leader = table.rows.minByOrNull { it.position } ?: return null
        val row = table.rows.firstOrNull { it.club.id == clubId } ?: return null
        return leader.overall.points - row.overall.points
    }

    /**
     * A followed club's table move after full time: compare the STANDINGS row cached at kick-off
     * with the current one, once `played` has gone up. Null until then.
     */
    fun positionChange(atKickoff: StandingRow?, now: StandingRow?): PositionChange? {
        if (atKickoff == null || now == null) return null
        if (now.overall.played <= atKickoff.overall.played) return null
        val d = atKickoff.position - now.position
        return when {
            d > 0 -> PositionChange.Up(now.position, d)
            d < 0 -> PositionChange.Down(now.position, -d)
            else -> PositionChange.Stay(now.position)
        }
    }

    // ---- Clubs and players ------------------------------------------------------------------

    /** Ranks among clubs by [key] with ties sharing a place (1, 2, 2, 4). [ascending] for "fewest". */
    fun ranks(rows: List<ClubLeader>, key: String, ascending: Boolean = false): Map<String, Int> {
        val sorted = rows.sortedBy { (it[key] ?: 0.0) * if (ascending) 1 else -1 }
        var rank = 0
        var last: Double? = null
        return sorted.mapIndexed { i, r ->
            val v = r[key] ?: 0.0
            if (v != last) rank = i + 1
            last = v
            r.club.id to rank
        }.toMap()
    }

    /** Mean of [key] over the rows (design.md 3.4 "League average"). */
    fun leagueAverage(rows: List<ClubLeader>, key: String): Double? =
        rows.mapNotNull { it[key] }.takeIf { it.isNotEmpty() }?.average()

    /** "1 every 86'": minutes per goal, or null without goals. */
    fun minutesPer(minutes: Double?, count: Double?): Int? {
        if (minutes == null || count == null || count <= 0) return null
        return (minutes / count).roundToInt()
    }

    /** Pass accuracy as an integer percentage: accuratePass ÷ totalPass. */
    fun passAccuracy(accurate: Double?, total: Double?): Int? {
        if (accurate == null || total == null || total <= 0) return null
        return (100 * accurate / total).roundToInt()
    }

    /** xG per game: seasonPerformance xG ÷ STANDINGS played. */
    fun xgPerGame(xg: Double?, played: Int?): Double? {
        if (xg == null || played == null || played <= 0) return null
        return xg / played
    }

    // ---- Matches ----------------------------------------------------------------------------

    /**
     * This matchweek's Big game: the unplayed match (excluding [exclude], e.g. the hero's) with the
     * lowest sum of STANDINGS positions. Check [BigGame.bothTopEight] before showing the card.
     */
    fun bigGame(matches: List<Match>, table: Table?, exclude: Set<String> = emptySet()): BigGame? {
        val pos = table?.rows?.associate { it.club.id to it.position } ?: return null
        return matches.asSequence()
            .filter { it.state == MatchState.Scheduled && it.id !in exclude }
            .mapNotNull { m ->
                val h = pos[m.home.club.id] ?: return@mapNotNull null
                val a = pos[m.away.club.id] ?: return@mapNotNull null
                BigGame(m, h, a)
            }
            .minWithOrNull(compareBy<BigGame>({ it.homePosition + it.awayPosition }, { minOf(it.homePosition, it.awayPosition) }, { it.match.kickoff }))
    }

    /** Date range, counts, goals, biggest win and red cards of one matchweek. */
    fun summary(matchweek: Int, matches: List<Match>): MatchweekSummary {
        val ms = matches.filter { it.state != MatchState.Postponed }
        val done = ms.filter { it.isFinished }
        val goals = done.sumOf { (it.home.score ?: 0) + (it.away.score ?: 0) }
        val biggest = done.maxWithOrNull(
            compareBy<Match>({ abs((it.home.score ?: 0) - (it.away.score ?: 0)) }, { (it.home.score ?: 0) + (it.away.score ?: 0) }),
        )?.takeIf { it.home.score != it.away.score }
        return MatchweekSummary(
            matchweek = matchweek,
            first = ms.minOfOrNull { it.kickoff },
            last = ms.maxOfOrNull { it.kickoff },
            played = done.size,
            live = ms.count { it.isLive },
            toCome = ms.count { it.isUpcoming },
            goals = goals,
            biggestWin = biggest,
            redCards = ms.filter { it.isFinished || it.isLive }.sumOf { it.home.redCards + it.away.redCards },
        )
    }

    /** PREVIEW.previousMeetings with this match excluded (the feed includes it), newest first. */
    fun previousMeetings(preview: Preview?, matchId: String, max: Int = 5): List<Match> =
        preview?.previousMeetings.orEmpty().filter { it.id != matchId }.sortedByDescending { it.kickoff }.take(max)

    /**
     * Cards with second yellows derived: a player's second yellow becomes [EventKind.SecondYellow],
     * and a red shown to that player in the same minute (the consequence) is dropped. A red later
     * than a single earlier yellow stays a straight red.
     */
    fun withSecondYellows(events: List<MatchEvent>): List<MatchEvent> {
        val yellows = HashMap<String, Int>()
        val secondAt = HashMap<String, Pair<Int, Int>>() // player → (half ordinal, minute)
        val out = ArrayList<MatchEvent>(events.size)
        for (e in events) {
            val p = e.playerId
            when {
                p != null && e.kind == EventKind.YellowCard -> {
                    val n = (yellows[p] ?: 0) + 1
                    yellows[p] = n
                    if (n >= 2) {
                        secondAt[p] = e.half.ordinal to e.minute
                        out += e.copy(kind = EventKind.SecondYellow, key = e.key.replaceFirst("yellowcard", "secondyellow"))
                    } else {
                        out += e
                    }
                }
                p != null && e.kind == EventKind.SecondYellow -> {
                    secondAt[p] = e.half.ordinal to e.minute
                    out += e
                }
                p != null && e.kind == EventKind.RedCard && secondAt[p]?.let { abs(it.second - e.minute) <= 1 && it.first == e.half.ordinal } == true -> Unit
                else -> out += e
            }
        }
        // A red listed before the second yellow in the same minute.
        return out.filterNot { e ->
            val p = e.playerId ?: return@filterNot false
            e.kind == EventKind.RedCard && out.any { it.playerId == p && it.kind == EventKind.SecondYellow && it.half == e.half && abs(it.minute - e.minute) <= 1 }
        }
    }

    // ---- Commentary -------------------------------------------------------------------------

    /**
     * The match minute of a commentary entry: its timestamp minus the start of the period it falls
     * in (MOMENTUM matchDetails.period[]). "67'", "45+2'", "90+4'". Null before kick-off, during
     * the break and after full time: show the local clock time there instead.
     */
    fun commentaryMinute(at: Instant?, periods: List<MatchPeriod>): String? {
        if (at == null) return null
        val p = periods.lastOrNull { !at.isBefore(it.start) } ?: return null
        if (p.end != null && at.isAfter(p.end.plusSeconds(30))) return null
        val minute = Duration.between(p.start, at).seconds / 60 + 1
        val base = when (p.id) {
            1 -> 0
            2 -> 45
            3 -> 90
            4 -> 105
            else -> return null
        }
        val length = if (p.id <= 2) 45 else 15
        return if (minute > length) "${base + length}+${minute - length}'" else "${base + minute}'"
    }

    /** [commentaryMinute] for an entry, falling back to the feed's own `time`. */
    fun commentaryMinute(c: Commentary, periods: List<MatchPeriod>): String? =
        commentaryMinute(c.at, periods) ?: c.time?.takeIf { it.isNotBlank() && it.any(Char::isDigit) }
}
