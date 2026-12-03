package com.plbox.app.model

import java.time.Instant

/** League constants (design.md 0.3). There is no Europa zone: 5th place depends on cup results. */
object LeagueRules {
    const val MATCHWEEKS = 38
    const val CLUBS = 20
    val championsLeague = 1..4
    val relegation = 18..20

    fun zoneOf(position: Int): Zone = when (position) {
        in championsLeague -> Zone.ChampionsLeague
        in relegation -> Zone.Relegation
        else -> Zone.None
    }
}

/** One CLUB_LB row: a club and its season stats map (goals, expectedGoals, totalShots…). */
data class ClubLeader(val club: Club, val stats: SeasonStats) {
    operator fun get(key: String): Double? = stats[key]
}

/** H2H(a, b) from the home side's perspective (design.md 0.1). All-time Premier League. */
data class AllTimeH2H(
    val homeWins: Int,
    val draws: Int,
    val awayWins: Int,
    val homeGoals: Int,
    val awayGoals: Int,
    val homeCleanSheets: Int,
    val awayCleanSheets: Int,
    val homeHomeWins: Int,
    val awayHomeWins: Int,
) {
    val meetings get() = homeWins + draws + awayWins
}

/** A period of play from MOMENTUM `matchDetails.period[]`. */
data class MatchPeriod(
    /** 1 = first half, 2 = second half (3/4 extra time). */
    val id: Int,
    val start: Instant,
    val end: Instant?,
    /** Announced stoppage time, in whole minutes, once known. */
    val injuryMinutes: Int?,
)

/** Opta formation places from MOMENTUM `lineUp[]`. */
data class FormationPlaces(val clubId: String, val formationUsed: String?, val placeByPlayer: Map<String, Int>)

/** MOMENTUM, all of it the UI reads. */
data class MomentumInfo(
    val points: List<MomentumPoint>,
    /** Home and Away probabilities per minute (value = home − away is [points]). */
    val periods: List<MatchPeriod>,
    val formations: List<FormationPlaces>,
)

/** One TIMELINE entry. */
data class TimelineEvent(
    val type: String,
    val periodId: Int,
    /** Elapsed match minutes as the feed counts them (0-based). */
    val minutes: Int,
    val seconds: Int,
    val at: Instant?,
    val clubId: String?,
    val playerId: String?,
)

/** What a matchweek amounts to, from MATCHES (design.md 0.3). */
data class MatchweekSummary(
    val matchweek: Int,
    val first: Instant?,
    val last: Instant?,
    val played: Int,
    val live: Int,
    val toCome: Int,
    val goals: Int,
    /** The finished match with the largest margin (then most goals). */
    val biggestWin: Match?,
    val redCards: Int,
) {
    val goalsPerGame: Double get() = if (played == 0) 0.0 else goals.toDouble() / played
}

/** The Big game pick: lowest sum of positions among unplayed matches. */
data class BigGame(val match: Match, val homePosition: Int, val awayPosition: Int) {
    /** BigGameCard is only shown when both clubs are in the top 8. */
    val bothTopEight get() = homePosition <= 8 && awayPosition <= 8
}

/** A followed club's table move after full time. */
sealed interface PositionChange {
    val position: Int
    data class Up(override val position: Int, val by: Int) : PositionChange
    data class Down(override val position: Int, val by: Int) : PositionChange
    data class Stay(override val position: Int) : PositionChange
}
