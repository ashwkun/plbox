package com.plbox.app.data.espn

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

// Wire models for ESPN's public soccer endpoints (league "eng.1").
// Every field has a default: the feed is undocumented and fields come and go.

@Serializable
data class ScoreboardDto(
    val events: List<EventDto> = emptyList(),
    val leagues: List<LeagueDto> = emptyList(),
)

@Serializable
data class LeagueDto(
    val calendar: List<JsonElement> = emptyList(),
)

@Serializable
data class EventDto(
    val id: String,
    val date: String = "",
    val name: String? = null,
    val status: StatusDto = StatusDto(),
    val competitions: List<CompetitionDto> = emptyList(),
)

@Serializable
data class StatusDto(
    val clock: Double = 0.0,
    val displayClock: String? = null,
    val period: Int = 0,
    val type: StatusTypeDto = StatusTypeDto(),
)

@Serializable
data class StatusTypeDto(
    val name: String = "",
    val state: String = "pre",
    val completed: Boolean = false,
    val detail: String? = null,
    val shortDetail: String? = null,
    val description: String? = null,
)

@Serializable
data class CompetitionDto(
    val id: String? = null,
    val date: String? = null,
    val competitors: List<CompetitorDto> = emptyList(),
    val venue: VenueDto? = null,
    val details: List<DetailDto> = emptyList(),
    val status: StatusDto? = null,
)

@Serializable
data class CompetitorDto(
    val id: String,
    val homeAway: String = "home",
    val score: String? = null,
    val winner: Boolean? = null,
    val form: String? = null,
    val team: TeamDto,
)

@Serializable
data class TeamDto(
    val id: String,
    val abbreviation: String? = null,
    val displayName: String? = null,
    val shortDisplayName: String? = null,
    val name: String? = null,
    val color: String? = null,
    val alternateColor: String? = null,
    val logo: String? = null,
    val logos: List<LogoDto> = emptyList(),
)

@Serializable
data class LogoDto(val href: String = "", val rel: List<String> = emptyList())

@Serializable
data class VenueDto(val fullName: String? = null)

@Serializable
data class DetailDto(
    val type: TypeDto = TypeDto(),
    val clock: ClockDto = ClockDto(),
    val team: RefDto? = null,
    val scoringPlay: Boolean = false,
    val redCard: Boolean = false,
    val yellowCard: Boolean = false,
    val penaltyKick: Boolean = false,
    val ownGoal: Boolean = false,
    val athletesInvolved: List<AthleteDto> = emptyList(),
)

@Serializable
data class TypeDto(val id: String? = null, val text: String? = null, val type: String? = null)

@Serializable
data class ClockDto(val value: Double = 0.0, val displayValue: String? = null)

@Serializable
data class RefDto(val id: String? = null, val displayName: String? = null)

@Serializable
data class AthleteDto(
    val id: String? = null,
    val displayName: String? = null,
    val shortName: String? = null,
    val lastName: String? = null,
    val jersey: String? = null,
)

// ---- Match summary ----

@Serializable
data class SummaryDto(
    val header: HeaderDto? = null,
    val keyEvents: List<KeyEventDto> = emptyList(),
    val boxscore: BoxscoreDto? = null,
    val rosters: List<RosterDto> = emptyList(),
    val gameInfo: GameInfoDto? = null,
)

@Serializable
data class HeaderDto(val id: String? = null, val competitions: List<CompetitionDto> = emptyList())

@Serializable
data class KeyEventDto(
    val id: String? = null,
    val type: TypeDto = TypeDto(),
    val text: String? = null,
    val shortText: String? = null,
    val period: PeriodDto? = null,
    val clock: ClockDto = ClockDto(),
    val scoringPlay: Boolean = false,
    val team: RefDto? = null,
    val participants: List<ParticipantDto> = emptyList(),
)

@Serializable
data class PeriodDto(val number: Int = 0)

@Serializable
data class ParticipantDto(val athlete: AthleteDto? = null)

@Serializable
data class BoxscoreDto(val teams: List<BoxTeamDto> = emptyList())

@Serializable
data class BoxTeamDto(val team: TeamDto, val statistics: List<StatDto> = emptyList())

@Serializable
data class StatDto(
    val name: String = "",
    val displayValue: String? = null,
    val value: Double? = null,
)

@Serializable
data class RosterDto(
    val homeAway: String? = null,
    val team: TeamDto? = null,
    val formation: String? = null,
    val roster: List<RosterPlayerDto> = emptyList(),
)

@Serializable
data class RosterPlayerDto(
    val starter: Boolean = false,
    val jersey: String? = null,
    val athlete: AthleteDto = AthleteDto(),
    val position: PositionDto? = null,
    // Usually a boolean, but typed loosely so an object here can't break parsing.
    val subbedIn: JsonElement? = null,
    val subbedOut: JsonElement? = null,
    val formationPlace: String? = null,
)

@Serializable
data class PositionDto(val abbreviation: String? = null, val displayName: String? = null)

@Serializable
data class GameInfoDto(val venue: VenueDto? = null, val attendance: Int? = null)

// ---- Standings ----

@Serializable
data class StandingsDto(val children: List<StandingsGroupDto> = emptyList())

@Serializable
data class StandingsGroupDto(val name: String? = null, val standings: StandingsTableDto = StandingsTableDto())

@Serializable
data class StandingsTableDto(val entries: List<StandingEntryDto> = emptyList())

@Serializable
data class StandingEntryDto(
    val team: TeamDto,
    val stats: List<StatDto> = emptyList(),
    val note: NoteDto? = null,
)

@Serializable
data class NoteDto(val color: String? = null, val description: String? = null, val rank: Int? = null)
