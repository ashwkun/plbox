package com.plbox.app.data.model

import java.time.Instant

data class Club(
    val id: String,
    val abbr: String,
    val name: String,
    val shortName: String,
    val logoUrl: String?,
    val palette: ClubPalette,
)

/** ARGB colours for a club: [primary] fill, [onPrimary] text on it, [ring] second colour, [striped] ring. */
data class ClubPalette(
    val primary: Long,
    val onPrimary: Long,
    val ring: Long,
    val striped: Boolean = false,
    /** A colour dark or saturated enough to carry white text, for hero blocks. */
    val field: Long = primary,
    val onField: Long = 0xFFFFFFFF,
)

enum class MatchState { Scheduled, Live, HalfTime, FullTime, Postponed }

data class Side(
    val club: Club,
    val score: Int?,
    val form: String?,
)

data class Match(
    val id: String,
    val kickoff: Instant,
    val state: MatchState,
    /** e.g. "83'", "45'+2'", "HT", "FT". */
    val clock: String?,
    /** Elapsed minutes for progress UI, capped at 90. */
    val minute: Int,
    val home: Side,
    val away: Side,
    val venue: String?,
    val events: List<MatchEvent>,
) {
    val isLive get() = state == MatchState.Live || state == MatchState.HalfTime
    val isFinished get() = state == MatchState.FullTime
    fun involves(clubId: String) = home.club.id == clubId || away.club.id == clubId
    fun sideOf(clubId: String?): Side? = when (clubId) {
        home.club.id -> home
        away.club.id -> away
        else -> null
    }
}

enum class EventKind { Goal, OwnGoal, PenaltyGoal, YellowCard, RedCard, Substitution, HalfTime, FullTime, Kickoff }

data class MatchEvent(
    /** Stable identity used to de-duplicate alerts. */
    val key: String,
    val kind: EventKind,
    val minuteLabel: String,
    val minute: Int,
    val clubId: String?,
    val player: String?,
    /** Assister for goals, player off for substitutions. */
    val secondary: String?,
    val description: String?,
) {
    val isGoal get() = kind == EventKind.Goal || kind == EventKind.OwnGoal || kind == EventKind.PenaltyGoal
}

data class TeamStat(val label: String, val home: Double, val away: Double, val suffix: String = "")

data class LineupPlayer(
    val name: String,
    val shortName: String,
    val number: String,
    val position: String,
    val starter: Boolean,
    val subbedOut: Boolean,
    val subbedIn: Boolean,
)

data class Lineup(val clubId: String, val formation: String?, val players: List<LineupPlayer>) {
    val starters get() = players.filter { it.starter }
    val bench get() = players.filter { !it.starter }
}

data class MatchDetail(
    val match: Match,
    val keyEvents: List<MatchEvent>,
    val stats: List<TeamStat>,
    val homeLineup: Lineup?,
    val awayLineup: Lineup?,
    val attendance: Int?,
)

enum class Zone { ChampionsLeague, EuropaLeague, ConferenceLeague, Relegation, None }

data class StandingRow(
    val rank: Int,
    val club: Club,
    val played: Int,
    val won: Int,
    val drawn: Int,
    val lost: Int,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val points: Int,
    val zone: Zone,
    val zoneLabel: String?,
) {
    val goalDifference get() = goalsFor - goalsAgainst
}

/** "Enzo Fernández" -> "E. Fernández"; "Kevin De Bruyne" -> "K. De Bruyne"; single names unchanged. */
fun shortPlayer(name: String): String {
    val parts = name.trim().split(Regex("\\s+"))
    if (parts.size < 2) return name.trim()
    return "${parts.first().first()}. ${parts.drop(1).joinToString(" ")}"
}
