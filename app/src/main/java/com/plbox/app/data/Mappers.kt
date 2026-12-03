package com.plbox.app.data

import com.plbox.app.data.espn.CompetitionDto
import com.plbox.app.data.espn.DetailDto
import com.plbox.app.data.espn.EventDto
import com.plbox.app.data.espn.KeyEventDto
import com.plbox.app.data.espn.RosterDto
import com.plbox.app.data.espn.StandingsDto
import com.plbox.app.data.espn.StatDto
import com.plbox.app.data.espn.StatusDto
import com.plbox.app.data.espn.SummaryDto
import com.plbox.app.data.model.EventKind
import com.plbox.app.data.model.Lineup
import com.plbox.app.data.model.LineupPlayer
import com.plbox.app.data.model.Match
import com.plbox.app.data.model.MatchDetail
import com.plbox.app.data.model.MatchEvent
import com.plbox.app.data.model.MatchState
import com.plbox.app.data.model.Side
import com.plbox.app.data.model.StandingRow
import com.plbox.app.data.model.TeamStat
import com.plbox.app.data.model.Zone
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.ceil

/** Turns ESPN wire models into the app's domain models. Pure functions, unit-tested. */
object Mappers {

    fun match(event: EventDto): Match? {
        val comp = event.competitions.firstOrNull() ?: return null
        val status = if (event.status.type.name.isNotEmpty()) event.status else comp.status ?: event.status
        return match(event.id, event.date.ifEmpty { comp.date.orEmpty() }, status, comp)
    }

    private fun match(id: String, date: String, status: StatusDto, comp: CompetitionDto): Match? {
        val homeDto = comp.competitors.firstOrNull { it.homeAway == "home" } ?: return null
        val awayDto = comp.competitors.firstOrNull { it.homeAway == "away" } ?: return null
        val state = state(status)
        val showScore = state != MatchState.Scheduled && state != MatchState.Postponed
        return Match(
            id = id,
            kickoff = parseInstant(date),
            state = state,
            clock = clockLabel(state, status),
            minute = minute(state, status),
            home = Side(Clubs.from(homeDto.team), if (showScore) homeDto.score?.toIntOrNull() ?: 0 else null, homeDto.form),
            away = Side(Clubs.from(awayDto.team), if (showScore) awayDto.score?.toIntOrNull() ?: 0 else null, awayDto.form),
            venue = comp.venue?.fullName,
            events = detailEvents(comp.details),
        )
    }

    fun state(status: StatusDto): MatchState {
        val name = status.type.name.uppercase()
        val off = listOf("POSTPONED", "CANCELED", "CANCELLED", "ABANDONED", "SUSPENDED").any { it in name }
        return when {
            off -> MatchState.Postponed
            status.type.state == "in" && "HALFTIME" in name -> MatchState.HalfTime
            status.type.state == "in" -> MatchState.Live
            status.type.state == "post" || status.type.completed -> MatchState.FullTime
            else -> MatchState.Scheduled
        }
    }

    private fun clockLabel(state: MatchState, status: StatusDto): String? = when (state) {
        MatchState.Scheduled -> null
        MatchState.Live -> status.displayClock?.takeIf { it.isNotBlank() && it != "0'" } ?: "LIVE"
        MatchState.HalfTime -> "HT"
        MatchState.FullTime -> status.type.shortDetail?.takeIf { it.length in 1..4 } ?: "FT"
        MatchState.Postponed -> "PP"
    }

    private fun minute(state: MatchState, status: StatusDto): Int = when (state) {
        MatchState.Scheduled, MatchState.Postponed -> 0
        MatchState.HalfTime -> 45
        MatchState.FullTime -> 90
        MatchState.Live -> ceil(status.clock / 60.0).toInt().coerceIn(1, 90)
    }

    fun parseInstant(raw: String): Instant = runCatching {
        OffsetDateTime.parse(raw, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant()
    }.recoverCatching { Instant.parse(raw) }.getOrDefault(Instant.EPOCH)

    /** "45'+2'" -> 45 + 2; "83'" -> 83. */
    fun parseMinute(label: String?): Int {
        if (label.isNullOrBlank()) return 0
        val parts = label.replace("'", "").split("+")
        return parts.sumOf { it.trim().toIntOrNull() ?: 0 }
    }

    // ---- Events ----

    /** Goals and cards from a scoreboard competition (all the scoreboard carries). */
    fun detailEvents(details: List<DetailDto>): List<MatchEvent> {
        val occurrences = HashMap<String, Int>()
        return details.mapNotNull { d ->
            val kind = when {
                d.scoringPlay && d.ownGoal -> EventKind.OwnGoal
                d.scoringPlay && d.penaltyKick -> EventKind.PenaltyGoal
                d.scoringPlay -> EventKind.Goal
                d.redCard -> EventKind.RedCard
                d.yellowCard -> EventKind.YellowCard
                else -> return@mapNotNull null
            }
            val athlete = d.athletesInvolved.firstOrNull()
            val clubId = d.team?.id
            val who = athlete?.id ?: athlete?.displayName ?: d.clock.displayValue
            val base = "$kind:$clubId:$who"
            val n = occurrences.merge(base, 1, Int::plus)!!
            MatchEvent(
                key = "$base:$n",
                kind = kind,
                minuteLabel = d.clock.displayValue ?: "",
                minute = parseMinute(d.clock.displayValue),
                clubId = clubId,
                player = athlete?.displayName,
                secondary = d.athletesInvolved.getOrNull(1)?.displayName,
                description = d.type.text,
            )
        }
    }

    /** The full timeline from a match summary, including subs and period markers. */
    fun keyEvents(events: List<KeyEventDto>): List<MatchEvent> {
        val occurrences = HashMap<String, Int>()
        return events.mapNotNull { e ->
            val t = e.type.type.orEmpty().lowercase()
            val text = e.type.text.orEmpty().lowercase()
            val kind = when {
                "own" in t && e.scoringPlay -> EventKind.OwnGoal
                "penalty" in t && e.scoringPlay -> EventKind.PenaltyGoal
                e.scoringPlay || t.startsWith("goal") -> EventKind.Goal
                t == "red-card" || "red card" in text || "second yellow" in text -> EventKind.RedCard
                t == "yellow-card" -> EventKind.YellowCard
                t == "substitution" -> EventKind.Substitution
                t == "halftime" -> EventKind.HalfTime
                t == "end-regular-time" || t == "full-time" || t == "end-of-match" -> EventKind.FullTime
                t == "kickoff" -> EventKind.Kickoff
                else -> return@mapNotNull null
            }
            val first = e.participants.getOrNull(0)?.athlete
            val second = e.participants.getOrNull(1)?.athlete
            val clubId = e.team?.id
            val who = first?.id ?: first?.displayName ?: e.clock.displayValue
            val base = "$kind:$clubId:$who"
            val n = occurrences.merge(base, 1, Int::plus)!!
            val label = when (kind) {
                EventKind.Kickoff -> "KO"
                EventKind.HalfTime -> "HT"
                EventKind.FullTime -> "FT"
                else -> e.clock.displayValue.orEmpty()
            }
            MatchEvent(
                key = "$base:$n",
                kind = kind,
                minuteLabel = label,
                minute = if (kind == EventKind.Kickoff) 0 else parseMinute(e.clock.displayValue),
                clubId = clubId,
                player = first?.displayName,
                secondary = second?.displayName,
                description = e.type.text,
            )
        }
    }

    // ---- Summary ----

    fun detail(summary: SummaryDto, fallback: Match? = null): MatchDetail? {
        val comp = summary.header?.competitions?.firstOrNull()
        val headerMatch = comp?.let {
            val status = it.status ?: StatusDto()
            match(summary.header.id ?: fallback?.id.orEmpty(), it.date.orEmpty(), status, it)
        }
        val base = headerMatch ?: fallback ?: return null
        val keyEvents = keyEvents(summary.keyEvents)
        val match = base.copy(
            venue = base.venue ?: summary.gameInfo?.venue?.fullName,
            // Header has no details; derive goals and cards from the timeline instead.
            events = base.events.ifEmpty { keyEvents.filter { it.isGoal || it.kind == EventKind.YellowCard || it.kind == EventKind.RedCard } },
        )
        return MatchDetail(
            match = match,
            keyEvents = keyEvents,
            stats = stats(summary, match.home.club.id, match.away.club.id),
            homeLineup = lineup(summary.rosters.firstOrNull { it.homeAway == "home" }),
            awayLineup = lineup(summary.rosters.firstOrNull { it.homeAway == "away" }),
            attendance = summary.gameInfo?.attendance?.takeIf { it > 0 },
        )
    }

    private fun List<StatDto>.num(name: String): Double? =
        firstOrNull { it.name == name }?.let { it.value ?: it.displayValue?.replace("%", "")?.toDoubleOrNull() }

    fun stats(summary: SummaryDto, homeId: String, awayId: String): List<TeamStat> {
        val teams = summary.boxscore?.teams ?: return emptyList()
        val h = teams.firstOrNull { it.team.id == homeId }?.statistics ?: teams.getOrNull(0)?.statistics ?: return emptyList()
        val a = teams.firstOrNull { it.team.id == awayId }?.statistics ?: teams.getOrNull(1)?.statistics ?: return emptyList()
        fun pct(s: List<StatDto>) = s.num("accuratePasses")?.let { acc -> s.num("totalPasses")?.takeIf { it > 0 }?.let { 100.0 * acc / it } }
        val rows = listOf(
            Triple("Possession", h.num("possessionPct") to a.num("possessionPct"), "%"),
            Triple("Shots", h.num("totalShots") to a.num("totalShots"), ""),
            Triple("Shots on target", h.num("shotsOnTarget") to a.num("shotsOnTarget"), ""),
            Triple("Corners", h.num("wonCorners") to a.num("wonCorners"), ""),
            Triple("Passes", h.num("totalPasses") to a.num("totalPasses"), ""),
            Triple("Pass accuracy", pct(h) to pct(a), "%"),
            Triple("Tackles", h.num("totalTackles") to a.num("totalTackles"), ""),
            Triple("Saves", h.num("saves") to a.num("saves"), ""),
            Triple("Fouls", h.num("foulsCommitted") to a.num("foulsCommitted"), ""),
            Triple("Offsides", h.num("offsides") to a.num("offsides"), ""),
            Triple("Yellow cards", h.num("yellowCards") to a.num("yellowCards"), ""),
            Triple("Red cards", h.num("redCards") to a.num("redCards"), ""),
        )
        return rows.mapNotNull { (label, pair, suffix) ->
            val (hv, av) = pair
            if (hv == null || av == null) null else TeamStat(label, hv, av, suffix)
        }.filterNot { it.label == "Red cards" && it.home == 0.0 && it.away == 0.0 }
    }

    private fun flag(element: kotlinx.serialization.json.JsonElement?): Boolean =
        (element as? JsonPrimitive)?.booleanOrNull ?: (element != null && element !is JsonPrimitive)

    fun lineup(roster: RosterDto?): Lineup? {
        if (roster == null || roster.roster.isEmpty()) return null
        val clubId = roster.team?.id ?: return null
        val players = roster.roster.map { p ->
            LineupPlayer(
                name = p.athlete.displayName.orEmpty(),
                shortName = p.athlete.lastName?.takeIf { it.isNotBlank() } ?: p.athlete.shortName ?: p.athlete.displayName.orEmpty(),
                number = p.jersey ?: p.athlete.jersey.orEmpty(),
                position = p.position?.abbreviation.orEmpty(),
                starter = p.starter,
                subbedOut = flag(p.subbedOut),
                subbedIn = flag(p.subbedIn),
            )
        }
        return Lineup(clubId, roster.formation, players)
    }

    /**
     * Arranges starters into rows from goalkeeper forward, each row ordered
     * left to right, using the formation (e.g. "4-2-3-1") for row sizes.
     */
    fun pitchRows(lineup: Lineup): List<List<LineupPlayer>> {
        val starters = lineup.starters
        if (starters.isEmpty()) return emptyList()
        val sorted = starters.sortedWith(compareBy({ lineRank(it.position) }, { lateral(it.position) }))
        val sizes = lineup.formation?.split("-")?.mapNotNull { it.trim().toIntOrNull() }.orEmpty()
        val gk = sorted.first()
        val outfield = sorted.drop(1)
        if (sizes.sum() != outfield.size) {
            return listOf(listOf(gk)) + outfield.groupBy { lineRank(it.position) }.toSortedMap().values.toList()
        }
        val rows = mutableListOf(listOf(gk))
        var i = 0
        for (size in sizes) {
            rows += outfield.subList(i, i + size).sortedBy { lateral(it.position) }
            i += size
        }
        return rows
    }

    private fun lineRank(pos: String): Int {
        val p = pos.uppercase()
        return when {
            p == "G" || p == "GK" -> 0
            p in setOf("LB", "RB", "LWB", "RWB", "SW") || p.startsWith("CD") || p.startsWith("CB") || p == "D" -> 1
            p == "DM" || p.startsWith("DM") -> 2
            p in setOf("LM", "RM", "M") || p.startsWith("CM") -> 2
            p.startsWith("AM") || p in setOf("LW", "RW") -> 3
            p in setOf("F", "CF", "ST", "FW") || p.startsWith("CF") || p.startsWith("ST") -> 4
            else -> 2
        }
    }

    private fun lateral(pos: String): Int {
        val p = pos.uppercase()
        return when {
            p.endsWith("-L") -> -1
            p.endsWith("-R") -> 1
            p.startsWith("L") -> -2
            p.startsWith("R") -> 2
            else -> 0
        }
    }

    // ---- Standings ----

    fun standings(dto: StandingsDto): List<StandingRow> {
        val entries = dto.children.firstOrNull()?.standings?.entries.orEmpty()
        return entries.mapIndexed { index, e ->
            fun stat(name: String) = e.stats.num(name)?.toInt() ?: 0
            val description = e.note?.description
            StandingRow(
                rank = stat("rank").takeIf { it > 0 } ?: (index + 1),
                club = Clubs.from(e.team),
                played = stat("gamesPlayed"),
                won = stat("wins"),
                drawn = stat("ties"),
                lost = stat("losses"),
                goalsFor = stat("pointsFor"),
                goalsAgainst = stat("pointsAgainst"),
                points = stat("points"),
                zone = zone(description),
                zoneLabel = description,
            )
        }.sortedBy { it.rank }
    }

    private fun zone(description: String?): Zone {
        val d = description?.lowercase() ?: return Zone.None
        return when {
            "champions" in d -> Zone.ChampionsLeague
            "conference" in d -> Zone.ConferenceLeague
            "europa" in d -> Zone.EuropaLeague
            "relegation" in d -> Zone.Relegation
            else -> Zone.None
        }
    }
}
