package com.plbox.app.data.matchcentre

import com.plbox.app.model.Half
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

/** The state machine of content.md 2.1–2.2, per match. Pure. */
object CentreStates {

    /**
     * The match's [Situation] at [now]. [homeXi]/[awayXi] are the starters LINEUPS lists per side; [followed] the
     * followed clubs (with [main] first when both play); [laterKickoff] whether either club has kicked off a later PL
     * match; [inSeason] false for a match outside the current SeasonIndex; [fullTime] the persisted FT moment
     * (MOMENTUM `period[last].end`), else estimated; [placeholder] whether the kick-off is its matchweek's TBC instant.
     */
    fun situation(
        match: Match,
        now: Instant,
        homeXi: Int = 0,
        awayXi: Int = 0,
        followed: Set<String> = emptySet(),
        main: String? = null,
        fullTime: Instant? = null,
        laterKickoff: Boolean = false,
        inSeason: Boolean = true,
        placeholder: Boolean = false,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Situation {
        val home = match.home.club.id
        val away = match.away.club.id
        val followedId = when {
            main != null && (main == home || main == away) -> main
            home in followed -> home
            away in followed -> away
            else -> null
        }
        val followedHome = followedId?.let { it == home }
        val homeOut = homeXi >= 11
        val awayOut = awayXi >= 11
        val sinceKickoff = Duration.between(match.kickoff, now)
        val untilKickoff = Duration.between(now, match.kickoff)
        val ft = if (match.isFinished) fullTime ?: match.kickoff.plus(ESTIMATED_LENGTH) else null
        val base = Situation(
            phase = Phase.Quiet,
            homeXiOut = homeOut,
            awayXiOut = awayOut,
            followedClubId = followedId,
            followedHome = followedHome,
            fullTimeAt = ft,
            otherSeason = !inSeason,
            timeTbc = placeholder || match.tbc,
        )
        val clock = match.clockMinutes ?: 0
        val goals = (match.home.score ?: 0) + (match.away.score ?: 0)
        val reds = match.home.redCards + match.away.redCards
        val second = match.half == Half.Second || (match.half == null && clock > 45)
        return when {
            match.abandoned -> base.copy(phase = Phase.Abandoned)
            match.state == MatchState.Live && !second -> base.copy(phase = Phase.FirstHalf, early = clock < 10 && goals == 0 && reds == 0)
            match.state == MatchState.HalfTime -> base.copy(phase = Phase.HalfTime)
            match.state == MatchState.Live -> {
                val late = clock >= 80
                val diff = abs((match.home.score ?: 0) - (match.away.score ?: 0))
                base.copy(phase = Phase.SecondHalf, late = late, lateAndClose = late && diff <= 1)
            }
            match.state == MatchState.Postponed -> base.copy(phase = Phase.Postponed)
            match.state == MatchState.Scheduled && sinceKickoff >= Duration.ofHours(3) -> base.copy(phase = Phase.NotPlayed)
            match.state == MatchState.FullTime -> {
                val after = Duration.between(ft, now) >= Duration.ofHours(3)
                if (!after) base.copy(phase = Phase.JustFinished)
                else base.copy(phase = Phase.After, archived = !inSeason || laterKickoff || Duration.between(ft, now) >= Duration.ofDays(7))
            }
            else -> {
                val pre = base.copy(
                    within48h = untilKickoff <= Duration.ofHours(48),
                    kickoffDue = !sinceKickoff.isNegative && sinceKickoff < Duration.ofMinutes(5),
                    delayed = sinceKickoff >= Duration.ofMinutes(5),
                    delayedLong = sinceKickoff >= Duration.ofMinutes(45),
                )
                val today = match.kickoff.atZone(zone).toLocalDate() == now.atZone(zone).toLocalDate()
                when {
                    homeOut || awayOut -> pre.copy(phase = Phase.LineupsOut)
                    today || untilKickoff < Duration.ofHours(12) -> pre.copy(phase = Phase.MatchDay)
                    untilKickoff <= Duration.ofDays(7) -> pre.copy(phase = Phase.Next)
                    else -> pre.copy(phase = Phase.Quiet)
                }
            }
        }
    }

    /** Kick-off to the final whistle when MOMENTUM hasn't given the real end: 45 + 15 + 45 + about 10 of stoppage. */
    private val ESTIMATED_LENGTH: Duration = Duration.ofMinutes(115)

    /**
     * The placeholder kick-off of a matchweek (content.md 2.2 Time TBC): the most common instant while at least 6 of
     * its matches share it, matchweek 38 excepted.
     */
    fun placeholder(week: List<Match>): Instant? {
        if (week.isEmpty() || week.first().matchweek == 38) return null
        return week.groupingBy { it.kickoff }.eachCount().maxByOrNull { it.value }?.takeIf { it.value >= 6 }?.key
    }
}
