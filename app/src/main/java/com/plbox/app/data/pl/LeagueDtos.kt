package com.plbox.app.data.pl

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

// Payloads the redesign added (design.md 0.1). Shapes recorded in app/src/test/resources/pl/.

/** TEAMS: `v1/competitions/8/seasons/2026/teams`. */
@Serializable
data class TeamDto(
    val id: String = "",
    val name: String? = null,
    val shortName: String? = null,
    val abbr: String? = null,
    val stadium: StadiumDto? = null,
)

@Serializable
data class StadiumDto(val name: String? = null, val city: String? = null, @Serializable(FlexInt::class) val capacity: Int? = null)

/** CLUB_LB row: `v2/competitions/8/teams/stats/leaderboard`. */
@Serializable
data class ClubLeaderDto(val teamMetadata: TeamDto = TeamDto(), val stats: Map<String, JsonElement> = emptyMap()) {
    val numbers: Map<String, Double> get() = stats.numbers()
}

/** H2H: `v2/competitions/8/teams/{a}/headtohead/{b}`, all-time Premier League. */
@Serializable
data class H2hDto(
    val teamA: String? = null,
    val teamB: String? = null,
    @Serializable(FlexInt::class) val teamAWins: Int = 0,
    @Serializable(FlexInt::class) val teamBWins: Int = 0,
    @Serializable(FlexInt::class) val draws: Int = 0,
    @Serializable(FlexInt::class) val teamAGoals: Int = 0,
    @Serializable(FlexInt::class) val teamBGoals: Int = 0,
    @Serializable(FlexInt::class) val teamACleanSheets: Int = 0,
    @Serializable(FlexInt::class) val teamBCleanSheets: Int = 0,
    @Serializable(FlexInt::class) val teamAHomeWins: Int = 0,
    @Serializable(FlexInt::class) val teamBHomeWins: Int = 0,
)

/** PLAYER_BASIC: `v1/players/{p}/basic`. */
@Serializable
data class PlayerBasicDto(
    @Serializable(FlexString::class) val id: String = "",
    val name: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val position: String? = null,
    val country: CountryDto? = null,
    val currentTeam: TeamRefDto? = null,
)

/** TIMELINE entry: `v1/matches/{id}/timeline`. */
@Serializable
data class TimelineDto(
    @Serializable(FlexInt::class) val periodId: Int = 0,
    @Serializable(FlexInt::class) val minutes: Int = 0,
    @Serializable(FlexInt::class) val seconds: Int = 0,
    val eventType: String = "",
    val isoTimestampUtc: String? = null,
    val teamId: String? = null,
    val playerId: String? = null,
)

/** MOMENTUM `liveData.matchDetails`. */
@Serializable
data class MatchDetailsDto(
    @Serializable(FlexInt::class) val matchTime: Int? = null,
    @Serializable(FlexInt::class) val periodId: Int? = null,
    val matchStatus: String? = null,
    val period: List<PeriodDto> = emptyList(),
)

@Serializable
data class PeriodDto(
    @Serializable(FlexInt::class) val id: Int = 0,
    val start: String? = null,
    val end: String? = null,
    @Serializable(FlexInt::class) val lengthMin: Int? = null,
    /** Seconds. */
    @Serializable(FlexInt::class) val announcedInjuryTime: Int? = null,
)

/** MOMENTUM `liveData.lineUp[]`: Opta formation places. */
@Serializable
data class MomentumLineupDto(
    val opContestantId: String? = null,
    val formationUsed: String? = null,
    val player: List<MomentumPlayerDto> = emptyList(),
)

@Serializable
data class MomentumPlayerDto(
    val opPlayerId: String? = null,
    @Serializable(FlexInt::class) val shirtNumber: Int? = null,
    val position: String? = null,
    @Serializable(FlexString::class) val formationPlace: String? = null,
)

/** The parts of MOMENTUM beyond the per-minute predictions. */
@Serializable
data class MomentumFullDto(val liveData: MomentumFullLiveDto? = null)

@Serializable
data class MomentumFullLiveDto(
    val matchDetails: MatchDetailsDto? = null,
    val predictions: List<PredictionDto> = emptyList(),
    val lineUp: List<MomentumLineupDto> = emptyList(),
)

/** SeasonIndex's on-disk record of one matchweek. */
@Serializable
data class StoredWeek(val fetchedAt: Long, val matches: List<MatchDto>)

/** PlayerNames' on-disk record of one resolved player. */
@Serializable
data class StoredName(
    val first: String = "",
    val last: String = "",
    val display: String = "",
    val shirt: Int? = null,
    val clubId: String? = null,
    val position: String? = null,
)

@Serializable
data class StoredSquad(val fetchedAt: Long, @SerialName("squad") val squad: SquadDto)
