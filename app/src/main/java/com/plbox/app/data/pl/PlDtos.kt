package com.plbox.app.data.pl

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

// The PL feed is inconsistent about numbers (shirtNum is 9 in one endpoint and "9" in another),
// so a few fields accept either.

object FlexInt : KSerializer<Int> {
    override val descriptor = PrimitiveSerialDescriptor("FlexInt", PrimitiveKind.INT)
    override fun serialize(encoder: Encoder, value: Int) = encoder.encodeInt(value)
    override fun deserialize(decoder: Decoder): Int {
        val p = (decoder as JsonDecoder).decodeJsonElement() as? JsonPrimitive ?: return 0
        val s = p.contentOrNull?.trim().orEmpty()
        return s.toIntOrNull() ?: p.doubleOrNull?.toInt() ?: s.toDoubleOrNull()?.toInt() ?: 0
    }
}

object FlexString : KSerializer<String> {
    override val descriptor = PrimitiveSerialDescriptor("FlexString", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: String) = encoder.encodeString(value)
    override fun deserialize(decoder: Decoder): String {
        val e = (decoder as JsonDecoder).decodeJsonElement()
        return (e as? JsonPrimitive)?.contentOrNull.orEmpty()
    }
}

@Serializable
data class Page<T>(val pagination: Pagination? = null, val data: List<T> = emptyList())

@Serializable
data class Pagination(@SerialName("_next") val next: String? = null)

// ---- Matches -------------------------------------------------------------------------------

@Serializable
data class MatchTeamDto(
    val id: String = "",
    val name: String? = null,
    val shortName: String? = null,
    val abbr: String? = null,
    @Serializable(FlexInt::class) val score: Int? = null,
    @Serializable(FlexInt::class) val halfTimeScore: Int? = null,
    @Serializable(FlexInt::class) val redCards: Int? = null,
)

@Serializable
data class MatchDto(
    val matchId: String = "",
    @Serializable(FlexInt::class) val matchWeek: Int? = null,
    /** Local time at [kickoffTimezoneString], "yyyy-MM-dd HH:mm:ss". */
    val kickoff: String? = null,
    val kickoffTimezoneString: String? = null,
    @Serializable(FlexInt::class) val tbc: Int? = null,
    val period: String? = null,
    @Serializable(FlexString::class) val clock: String? = null,
    val resultType: String? = null,
    val ground: String? = null,
    @Serializable(FlexInt::class) val attendance: Int? = null,
    val homeTeam: MatchTeamDto = MatchTeamDto(),
    val awayTeam: MatchTeamDto = MatchTeamDto(),
)

// ---- Events --------------------------------------------------------------------------------

@Serializable
data class GoalDto(
    val playerId: String? = null,
    val assistPlayerId: String? = null,
    @Serializable(FlexString::class) val time: String = "",
    val period: String? = null,
    val goalType: String? = null,
    val timestamp: String? = null,
)

@Serializable
data class CardDto(
    val playerId: String? = null,
    @Serializable(FlexString::class) val time: String = "",
    val period: String? = null,
    val type: String? = null,
    val timestamp: String? = null,
)

@Serializable
data class SubDto(
    val playerOnId: String? = null,
    val playerOffId: String? = null,
    @Serializable(FlexString::class) val time: String = "",
    val period: String? = null,
    val timestamp: String? = null,
)

@Serializable
data class SideEventsDto(
    val id: String = "",
    val goals: List<GoalDto>? = null,
    val cards: List<CardDto>? = null,
    val subs: List<SubDto>? = null,
)

@Serializable
data class EventsDto(val homeTeam: SideEventsDto = SideEventsDto(), val awayTeam: SideEventsDto = SideEventsDto())

// ---- Line-ups ------------------------------------------------------------------------------

@Serializable
data class LineupPlayerDto(
    val id: String = "",
    val firstName: String? = null,
    val lastName: String? = null,
    val knownName: String? = null,
    @Serializable(FlexInt::class) val shirtNum: Int? = null,
    val position: String? = null,
    val subPosition: String? = null,
    val isCaptain: Boolean? = null,
)

@Serializable
data class FormationDto(
    val formation: String? = null,
    /** Player ids by line, goalkeeper first. */
    val lineup: List<List<String>> = emptyList(),
    val subs: List<String> = emptyList(),
)

@Serializable
data class ManagerDto(val firstName: String? = null, val lastName: String? = null, val id: String? = null, val type: String? = null)

@Serializable
data class TeamLineupDto(
    val teamId: String = "",
    val players: List<LineupPlayerDto> = emptyList(),
    val formation: FormationDto? = null,
    val managers: List<ManagerDto> = emptyList(),
)

@Serializable
data class LineupsDto(
    @SerialName("home_team") val home: TeamLineupDto? = null,
    @SerialName("away_team") val away: TeamLineupDto? = null,
)

// ---- Match stats, momentum, officials, commentary, preview ----------------------------------

@Serializable
data class SideStatsDto(val side: String = "", val teamId: String = "", val stats: Map<String, JsonElement> = emptyMap()) {
    val numbers: Map<String, Double> get() = stats.numbers()
}

/** Stats maps are mostly numbers, with the odd object (e.g. fastestPlayer) mixed in. */
fun Map<String, JsonElement>.numbers(): Map<String, Double> =
    mapNotNull { (k, v) -> (v as? JsonPrimitive)?.doubleOrNull?.let { k to it } }.toMap()

@Serializable
data class MomentumDto(val liveData: MomentumLiveDto? = null)

@Serializable
data class MomentumLiveDto(val predictions: List<PredictionDto> = emptyList())

@Serializable
data class PredictionDto(
    val type: String? = null,
    @Serializable(FlexInt::class) val timeMin: Int = 0,
    @Serializable(FlexInt::class) val periodId: Int = 0,
    val prediction: List<ProbabilityDto> = emptyList(),
)

@Serializable
data class ProbabilityDto(val type: String? = null, @Serializable(FlexString::class) val probability: String = "")

@Serializable
data class OfficialsDto(val matchOfficials: List<OfficialDto> = emptyList())

@Serializable
data class OfficialDto(val official: OfficialNameDto? = null, val type: String? = null)

@Serializable
data class OfficialNameDto(val name: String? = null, val firstName: String? = null, val lastName: String? = null)

@Serializable
data class CommentaryDto(
    val comment: String = "",
    val type: String? = null,
    @Serializable(FlexString::class) val time: String? = null,
    val timestamp: String? = null,
)

@Serializable
data class PreviewTeamDto(@Serializable(FlexInt::class) val score: Int? = null, val team: MatchTeamDto = MatchTeamDto())

@Serializable
data class PreviewMatchDto(
    val matchId: String = "",
    val kickoff: String? = null,
    val kickoffTimezoneString: String? = null,
    val ground: String? = null,
    val homeTeam: PreviewTeamDto = PreviewTeamDto(),
    val awayTeam: PreviewTeamDto = PreviewTeamDto(),
)

@Serializable
data class HeadToHeadDto(
    val teamA: String? = null,
    val teamB: String? = null,
    @Serializable(FlexInt::class) val teamAWins: Int = 0,
    @Serializable(FlexInt::class) val teamBWins: Int = 0,
    @Serializable(FlexInt::class) val draws: Int = 0,
    @Serializable(FlexInt::class) val teamAGoals: Int = 0,
    @Serializable(FlexInt::class) val teamBGoals: Int = 0,
)

@Serializable
data class SeasonPerformanceDto(
    @SerialName("team_id") val teamId: String? = null,
    @Serializable(FlexInt::class) val position: Int = 0,
    @Serializable(FlexInt::class) val points: Int = 0,
    @Serializable(FlexInt::class) val played: Int = 0,
    @Serializable(FlexInt::class) val won: Int = 0,
    @Serializable(FlexInt::class) val drawn: Int = 0,
    @Serializable(FlexInt::class) val lost: Int = 0,
    @Serializable(FlexInt::class) val goalsFor: Int = 0,
    @Serializable(FlexInt::class) val goalsAgainst: Int = 0,
    val cleanSheets: Double? = null,
    val expectedGoals: Double? = null,
)

@Serializable
data class PerformancePairDto(val homeTeam: SeasonPerformanceDto? = null, val awayTeam: SeasonPerformanceDto? = null)

@Serializable
data class PreviewDto(
    val previousMeetings: List<PreviewMatchDto> = emptyList(),
    val headToHead: HeadToHeadDto? = null,
    val seasonPerformance: PerformancePairDto? = null,
)

// ---- Table and form ------------------------------------------------------------------------

@Serializable
data class RecordDto(
    @Serializable(FlexInt::class) val played: Int = 0,
    @Serializable(FlexInt::class) val won: Int = 0,
    @Serializable(FlexInt::class) val drawn: Int = 0,
    @Serializable(FlexInt::class) val lost: Int = 0,
    @Serializable(FlexInt::class) val goalsFor: Int = 0,
    @Serializable(FlexInt::class) val goalsAgainst: Int = 0,
    @Serializable(FlexInt::class) val points: Int = 0,
    @Serializable(FlexInt::class) val position: Int = 0,
    @Serializable(FlexInt::class) val startingPosition: Int? = null,
)

@Serializable
data class StandingEntryDto(
    val team: MatchTeamDto = MatchTeamDto(),
    val overall: RecordDto = RecordDto(),
    val home: RecordDto = RecordDto(),
    val away: RecordDto = RecordDto(),
)

@Serializable
data class StandingsTableDto(val entries: List<StandingEntryDto> = emptyList())

@Serializable
data class StandingsDto(@Serializable(FlexInt::class) val matchweek: Int = 0, val tables: List<StandingsTableDto> = emptyList())

@Serializable
data class TeamFormDto(
    val id: String = "",
    val name: String? = null,
    val shortName: String? = null,
    val abbr: String? = null,
    val form: List<MatchDto> = emptyList(),
    val next: MatchDto? = null,
)

// ---- People --------------------------------------------------------------------------------

@Serializable
data class CountryDto(val isoCode: String? = null, val country: String? = null, val demonym: String? = null)

@Serializable
data class NameDto(val first: String? = null, val last: String? = null, val display: String? = null)

@Serializable
data class DatesDto(val birth: String? = null, val joinedClub: String? = null)

@Serializable
data class TeamRefDto(val id: String = "", val name: String? = null, val shortName: String? = null, @Serializable(FlexInt::class) val loan: Int? = null)

@Serializable
data class ExtendedPositionDto(val realPosition: String? = null, val realPositionSide: String? = null)

/** A player as squads, profiles and awards describe them. */
@Serializable
data class PersonDto(
    @Serializable(FlexString::class) val id: String = "",
    val name: NameDto? = null,
    val country: CountryDto? = null,
    val countryOfBirth: String? = null,
    @Serializable(FlexInt::class) val shirtNum: Int? = null,
    val position: String? = null,
    val extendedPosition: ExtendedPositionDto? = null,
    val preferredFoot: String? = null,
    @Serializable(FlexInt::class) val height: Int? = null,
    @Serializable(FlexInt::class) val weight: Int? = null,
    val dates: DatesDto? = null,
    @Serializable(FlexInt::class) val loan: Int? = null,
    val team: TeamRefDto? = null,
    val currentTeam: TeamRefDto? = null,
    val date: String? = null,
    val type: String? = null,
    val role: String? = null,
)

@Serializable
data class PersonIdDto(val playerId: String? = null)

@Serializable
data class SquadDto(val team: TeamRefDto? = null, val players: List<PersonDto> = emptyList())

/** The short player shape leaderboards and stats use. */
@Serializable
data class PlayerMetaDto(
    val id: String = "",
    val name: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val position: String? = null,
    val country: CountryDto? = null,
    val currentTeam: TeamRefDto? = null,
)

@Serializable
data class LeaderDto(val playerMetadata: PlayerMetaDto = PlayerMetaDto(), val stats: Map<String, JsonElement> = emptyMap()) {
    val numbers: Map<String, Double> get() = stats.numbers()
}

@Serializable
data class StatsDto(val stats: Map<String, JsonElement> = emptyMap()) {
    val numbers: Map<String, Double> get() = stats.numbers()
}

@Serializable
data class AwardsDto(
    @SerialName("player_awards") val players: List<PersonDto> = emptyList(),
    @SerialName("manager_awards") val managers: List<PersonDto> = emptyList(),
)

@Serializable
data class PlayerMatchesDto(
    val currentAndPreviousMatches: List<MatchDto> = emptyList(),
    val upcomingMatches: List<MatchDto> = emptyList(),
)

// ---- Content -------------------------------------------------------------------------------

@Serializable
data class ContentPageDto(val content: List<ContentDto> = emptyList())

@Serializable
data class ContentDto(
    val id: Long = 0,
    val type: String? = null,
    val title: String = "",
    val description: String? = null,
    val summary: String? = null,
    val date: String? = null,
    val titleUrlSegment: String? = null,
    val hotlinkUrl: String? = null,
    @Serializable(FlexInt::class) val duration: Int? = null,
    val imageUrl: String? = null,
    val onDemandUrl: String? = null,
    val thumbnailUrl: String? = null,
    val leadMedia: LeadMediaDto? = null,
    val references: List<ReferenceDto> = emptyList(),
    /** Videos: `{"mediaKindStreamingUrl": …}` (E6); any shape tolerated. */
    val additionalInfo: kotlinx.serialization.json.JsonElement? = null,
)

@Serializable
data class LeadMediaDto(val imageUrl: String? = null, val onDemandUrl: String? = null, val type: String? = null)

@Serializable
data class ReferenceDto(val type: String? = null, val sid: String? = null)

@Serializable
data class GameweekDto(@Serializable(FlexInt::class) val matchweek: Int = 0)
