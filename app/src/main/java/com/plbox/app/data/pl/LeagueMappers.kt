package com.plbox.app.data.pl

import com.plbox.app.model.AllTimeH2H
import com.plbox.app.model.ClubLeader
import com.plbox.app.model.Clubs
import com.plbox.app.model.Country
import com.plbox.app.model.FormationPlaces
import com.plbox.app.model.MatchPeriod
import com.plbox.app.model.MomentumInfo
import com.plbox.app.model.PlayerRef
import com.plbox.app.model.Position
import com.plbox.app.model.SeasonStats
import com.plbox.app.model.TimelineEvent
import java.time.Instant

/** Mappers for the payloads in LeagueDtos.kt. Pure; tested in LeagueMappersTest. */
object LeagueMappers {

    /** TEAMS: teach [Clubs] each id's abbr so the curated palette resolves (design.md 0.2.3). */
    fun learnTeams(page: Page<TeamDto>) {
        page.data.forEach { t -> t.abbr?.let { Clubs.learn(t.id, it) } }
    }

    fun clubLeaders(page: Page<ClubLeaderDto>): List<ClubLeader> = page.data.mapNotNull { row ->
        val t = row.teamMetadata
        if (t.id.isBlank()) return@mapNotNull null
        t.abbr?.let { Clubs.learn(t.id, it) }
        ClubLeader(Clubs.get(t.id, t.name, t.shortName, t.abbr), SeasonStats(row.numbers))
    }

    /** H2H oriented so "home" is [homeId]. */
    fun headToHead(d: H2hDto, homeId: String): AllTimeH2H {
        val aHome = d.teamA == homeId
        return AllTimeH2H(
            homeWins = if (aHome) d.teamAWins else d.teamBWins,
            draws = d.draws,
            awayWins = if (aHome) d.teamBWins else d.teamAWins,
            homeGoals = if (aHome) d.teamAGoals else d.teamBGoals,
            awayGoals = if (aHome) d.teamBGoals else d.teamAGoals,
            homeCleanSheets = if (aHome) d.teamACleanSheets else d.teamBCleanSheets,
            awayCleanSheets = if (aHome) d.teamBCleanSheets else d.teamACleanSheets,
            homeHomeWins = if (aHome) d.teamAHomeWins else d.teamBHomeWins,
            awayHomeWins = if (aHome) d.teamBHomeWins else d.teamAHomeWins,
        )
    }

    fun playerBasic(d: PlayerBasicDto, id: String = d.id): PlayerRef = PlayerRef(
        id = id,
        name = PlMappers.name(d.firstName, d.lastName, d.name),
        position = Position.of(d.position),
        clubId = d.currentTeam?.id?.takeIf { it.isNotBlank() },
        country = d.country?.isoCode?.takeIf { it.isNotBlank() }?.let { Country(it, d.country.country.orEmpty(), d.country.demonym) },
    )

    fun timeline(list: List<TimelineDto>): List<TimelineEvent> = list.map { e ->
        TimelineEvent(
            type = e.eventType,
            periodId = e.periodId,
            minutes = e.minutes,
            seconds = e.seconds,
            at = e.isoTimestampUtc?.let { runCatching { Instant.parse(it) }.getOrNull() },
            clubId = e.teamId?.takeIf { it.isNotBlank() },
            playerId = e.playerId?.takeIf { it.isNotBlank() },
        )
    }.sortedWith(compareBy({ it.at ?: Instant.MAX }, { it.periodId }, { it.minutes }, { it.seconds }))

    fun periods(d: MatchDetailsDto?): List<MatchPeriod> = d?.period.orEmpty().mapNotNull { p ->
        val start = p.start?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return@mapNotNull null
        MatchPeriod(
            id = p.id,
            start = start,
            end = p.end?.let { runCatching { Instant.parse(it) }.getOrNull() },
            injuryMinutes = p.announcedInjuryTime?.takeIf { it > 0 }?.let { (it + 59) / 60 },
        )
    }.sortedBy { it.id }

    fun momentum(d: MomentumFullDto): MomentumInfo {
        val live = d.liveData
        val points = PlMappers.momentum(MomentumDto(MomentumLiveDto(live?.predictions.orEmpty())))
        val formations = live?.lineUp.orEmpty().mapNotNull { l ->
            val club = l.opContestantId ?: return@mapNotNull null
            FormationPlaces(
                clubId = club,
                formationUsed = l.formationUsed,
                placeByPlayer = l.player.mapNotNull { p ->
                    val id = p.opPlayerId ?: return@mapNotNull null
                    val place = p.formationPlace?.toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
                    id to place
                }.toMap(),
            )
        }
        return MomentumInfo(points, periods(live?.matchDetails), formations)
    }
}
