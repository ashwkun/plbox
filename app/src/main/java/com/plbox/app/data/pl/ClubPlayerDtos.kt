package com.plbox.app.data.pl

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/*
 * Shapes the Club and Player pages read that the foundation DTOs don't carry (verified against the live API on
 * 3 Dec 2026 with the `Origin: https://www.premierleague.com` header; fixtures under app/src/test/resources/clubplayer).
 */

/** PLAYER(p) `id`: one profile per competition and season, e.g. `{competitionId: "8", seasonId: "2026"}`. */
@Serializable
data class ProfileIdDto(val competitionId: String? = null, val seasonId: String? = null, val playerId: String? = null)

/** The `id` part of a PLAYER(p) profile; the rest decodes as [PersonDto]. */
@Serializable
data class ProfileKeyDto(val id: ProfileIdDto? = null)

/** MANAGERS row: `v1/competitions/8/seasons/{s}/managers`. `activelyManaging` is the team id of a current spell. */
@Serializable
data class ManagerRowDto(
    val id: String = "",
    val name: NameDto? = null,
    val activelyManaging: String? = null,
    val teamManaged: TeamRefDto? = null,
    val country: CountryDto? = null,
    val dates: DatesDto? = null,
    val type: String? = null,
)

/** CONTENT item extras: tags and body (ContentDto carries the rest). */
@Serializable
data class ContentExtrasDto(
    val id: Long = 0,
    val tags: List<TagDto> = emptyList(),
    val body: String? = null,
)

@Serializable
data class TagDto(val id: Long? = null, val label: String? = null)

/** A CONTENT page left raw so each item can be read as both [ContentDto] and [ContentExtrasDto]. */
@Serializable
data class RawContentPageDto(val content: List<JsonObject> = emptyList())

// ---- CAREER(p) ---------------------------------------------------------------------------------

@Serializable
data class CareerDto(val person: List<CareerPersonDto> = emptyList())

@Serializable
data class CareerPersonDto(
    val dateOfBirth: String? = null,
    val placeOfBirth: String? = null,
    val height: String? = null,
    val foot: String? = null,
    val nationality: String? = null,
    val membership: List<MembershipDto> = emptyList(),
)

@Serializable
data class MembershipDto(
    /** The PL team id for PL clubs ("3" Arsenal); an Opta id for others. */
    val opContestantId: String? = null,
    /** "club" or "national". */
    val contestantType: String? = null,
    val contestantName: String? = null,
    val contestantShortName: String? = null,
    val contestantOptaSymId: String? = null,
    val active: String? = null,
    /** "2018-07-01Z". */
    val startDate: String? = null,
    val endDate: String? = null,
    val role: String? = null,
    /** "men" (senior) or "youth". */
    val type: String? = null,
    val transferType: String? = null,
    val stat: List<CareerStatDto> = emptyList(),
)

@Serializable
data class CareerStatDto(
    val competitionName: String? = null,
    val opCompetitionId: String? = null,
    val tournamentCalendarName: String? = null,
    @Serializable(FlexInt::class) val goals: Int? = null,
    @Serializable(FlexInt::class) val assists: Int? = null,
    @Serializable(FlexInt::class) val appearances: Int? = null,
    @Serializable(FlexInt::class) val minutesPlayed: Int? = null,
    @Serializable(FlexInt::class) val shirtNumber: Int? = null,
    /** "Domestic league", "Domestic cup", "International cup", "Domestic super cup". */
    val competitionFormat: String? = null,
    val isFriendly: String? = null,
)

// ---- MOMENTUM reasons ----------------------------------------------------------------------------

/** MOMENTUM(id) read for what the foundation's DTO skips: sub and card reasons, managers (`teamOfficial`). */
@Serializable
data class MomentumReasonsDto(val liveData: MomentumReasonsLiveDto? = null)

@Serializable
data class MomentumReasonsLiveDto(
    val substitute: List<MomentumSubDto> = emptyList(),
    val card: List<MomentumCardDto> = emptyList(),
    val lineUp: List<MomentumTeamDto> = emptyList(),
)

@Serializable
data class MomentumSubDto(
    val opContestantId: String? = null,
    @Serializable(FlexInt::class) val periodId: Int? = null,
    @Serializable(FlexInt::class) val timeMin: Int? = null,
    val opPlayerOnId: String? = null,
    val playerOnName: String? = null,
    val opPlayerOffId: String? = null,
    val playerOffName: String? = null,
    /** "Tactical", "Injury". */
    val subReason: String? = null,
)

@Serializable
data class MomentumCardDto(
    val opContestantId: String? = null,
    @Serializable(FlexInt::class) val timeMin: Int? = null,
    /** "YC", "Y2C", "RC". */
    val type: String? = null,
    val opPlayerId: String? = null,
    val playerName: String? = null,
    /** "Foul", "Time wasting", "Violent Conduct"… */
    val cardReason: String? = null,
)

@Serializable
data class MomentumTeamDto(val opContestantId: String? = null, val formationUsed: String? = null, val teamOfficial: List<MomentumOfficialDto> = emptyList())

@Serializable
data class MomentumOfficialDto(
    val opId: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val shortFirstName: String? = null,
    val shortLastName: String? = null,
    val type: String? = null,
)
