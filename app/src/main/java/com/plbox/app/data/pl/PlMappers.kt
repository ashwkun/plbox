package com.plbox.app.data.pl

import com.plbox.app.model.Award
import com.plbox.app.model.AwardKind
import com.plbox.app.model.Club
import com.plbox.app.model.ClubForm
import com.plbox.app.model.Clubs
import com.plbox.app.model.Commentary
import com.plbox.app.model.Country
import com.plbox.app.model.EventKind
import com.plbox.app.model.Half
import com.plbox.app.model.HeadToHead
import com.plbox.app.model.Leader
import com.plbox.app.model.Lineup
import com.plbox.app.model.LineupPlayer
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.MatchState
import com.plbox.app.model.MomentumPoint
import com.plbox.app.model.NewsItem
import com.plbox.app.model.NewsKind
import com.plbox.app.model.Official
import com.plbox.app.model.PersonName
import com.plbox.app.model.Player
import com.plbox.app.model.PlayerRef
import com.plbox.app.model.Position
import com.plbox.app.model.Preview
import com.plbox.app.model.Record
import com.plbox.app.model.SeasonForm
import com.plbox.app.model.Side
import com.plbox.app.model.StandingRow
import com.plbox.app.model.StatFormat
import com.plbox.app.model.Table
import com.plbox.app.model.TeamStat
import com.plbox.app.model.Zone
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Turns PL API payloads into the app's model. Pure functions, unit-tested against recorded JSON. */
object PlMappers {

    val LONDON: ZoneId = ZoneId.of("Europe/London")
    private val LOCAL = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    fun club(t: MatchTeamDto): Club = Clubs.get(t.id, t.name, t.shortName, t.abbr)
    fun club(t: TeamRefDto): Club = Clubs.get(t.id, t.name, t.shortName)

    /** Kick-offs are local times in the club's zone (always Europe/London for the PL). */
    fun localInstant(text: String?, zone: String? = null): Instant? {
        val t = text?.trim() ?: return null
        val s = when {
            t.length >= 19 -> t.take(19)
            t.length == 16 -> "$t:00"
            else -> return null
        }
        val z = zone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: LONDON
        return runCatching { LocalDateTime.parse(s, LOCAL).atZone(z).toInstant() }.getOrNull()
    }

    fun state(period: String?, resultType: String?): MatchState {
        val r = resultType.orEmpty().lowercase()
        if ("postpon" in r || "abandon" in r || "cancel" in r) return MatchState.Postponed
        return when (period?.lowercase()) {
            null, "", "prematch", "pre_match", "scheduled" -> MatchState.Scheduled
            "halftime", "half_time" -> MatchState.HalfTime
            "fulltime", "full_time", "postmatch" -> MatchState.FullTime
            "postponed", "abandoned", "cancelled" -> MatchState.Postponed
            // A suspension is a sub-state of a half (content.md 2.2): the match stays live.
            else -> MatchState.Live
        }
    }

    /** content.md S9 Abandoned: `period` or `resultType` says "abandon" (exact strings unverified). */
    fun abandoned(period: String?, resultType: String?): Boolean =
        "abandon" in resultType.orEmpty().lowercase() || "abandon" in period.orEmpty().lowercase()

    /** content.md "Suspended": `period` or `resultType` says "suspend" (exact strings unverified). */
    fun suspended(period: String?, resultType: String?): Boolean =
        "suspend" in resultType.orEmpty().lowercase() || "suspend" in period.orEmpty().lowercase()

    /** "37" -> 37, "45+2" -> 47. */
    fun clock(text: String?): Int? {
        val t = text?.trim()?.removeSuffix("'")?.takeIf { it.isNotEmpty() } ?: return null
        return if ('+' in t) t.split('+').sumOf { it.trim().toIntOrNull() ?: 0 } else t.toIntOrNull()
    }

    fun match(m: MatchDto): Match? {
        val kickoff = localInstant(m.kickoff, m.kickoffTimezoneString) ?: return null
        if (m.matchId.isBlank() || m.homeTeam.id.isBlank() || m.awayTeam.id.isBlank()) return null
        val state = state(m.period, m.resultType)
        val abandoned = abandoned(m.period, m.resultType)
        val started = (state != MatchState.Scheduled && state != MatchState.Postponed) || abandoned
        fun side(t: MatchTeamDto) = Side(
            club = club(t),
            score = if (started) t.score ?: 0 else null,
            halfTimeScore = t.halfTimeScore,
            redCards = t.redCards ?: 0,
        )
        return Match(
            id = m.matchId,
            matchweek = m.matchWeek ?: 0,
            kickoff = kickoff,
            tbc = (m.tbc ?: 0) == 1,
            state = state,
            clockMinutes = if (started) clock(m.clock) else null,
            home = side(m.homeTeam),
            away = side(m.awayTeam),
            venue = m.ground?.takeIf { it.isNotBlank() },
            attendance = m.attendance?.takeIf { it > 0 },
            half = when {
                state != MatchState.Live -> null
                m.period?.contains("second", ignoreCase = true) == true -> Half.Second
                else -> Half.First
            },
            abandoned = abandoned,
            suspended = state == MatchState.Live && suspended(m.period, m.resultType),
        )
    }

    private fun half(period: String?) = if (period?.contains("second", ignoreCase = true) == true) Half.Second else Half.First

    /**
     * Goals, cards and substitutions in match order. The feed lists every goal (own goals included)
     * under the side it counts for.
     */
    fun events(dto: EventsDto, homeId: String, awayId: String): List<MatchEvent> {
        val out = ArrayList<Pair<MatchEvent, String>>()
        fun add(sideId: String, side: SideEventsDto) {
            val clubId = side.id.ifBlank { sideId }
            side.goals.orEmpty().forEach { g ->
                val kind = when (g.goalType?.lowercase()) {
                    "own", "owngoal", "own goal" -> EventKind.OwnGoal
                    "penalty" -> EventKind.PenaltyGoal
                    else -> EventKind.Goal
                }
                val minute = g.time.trim().toIntOrNull() ?: 0
                out += MatchEvent("goal:$clubId:${g.playerId}:$minute", kind, half(g.period), minute, clubId, g.playerId, g.assistPlayerId) to g.timestamp.orEmpty()
            }
            side.cards.orEmpty().forEach { c ->
                val kind = when (c.type?.lowercase()) {
                    "yellow" -> EventKind.YellowCard
                    "secondyellow", "second_yellow", "yellowred" -> EventKind.SecondYellow
                    else -> EventKind.RedCard
                }
                val minute = c.time.trim().toIntOrNull() ?: 0
                out += MatchEvent("${kind.name.lowercase()}:$clubId:${c.playerId}:$minute", kind, half(c.period), minute, clubId, c.playerId, null) to c.timestamp.orEmpty()
            }
            side.subs.orEmpty().forEach { s ->
                val minute = s.time.trim().toIntOrNull() ?: 0
                out += MatchEvent("sub:$clubId:${s.playerOnId}:$minute", EventKind.Substitution, half(s.period), minute, clubId, s.playerOnId, s.playerOffId) to s.timestamp.orEmpty()
            }
        }
        add(homeId, dto.homeTeam)
        add(awayId, dto.awayTeam)
        return out.sortedWith(compareBy({ it.first.half }, { it.first.minute }, { it.second })).map { it.first }
    }

    fun name(first: String?, last: String?, display: String? = null): PersonName {
        val f = first?.trim().orEmpty()
        val l = last?.trim().orEmpty()
        val d = display?.trim()?.takeIf { it.isNotEmpty() } ?: listOf(f, l).filter { it.isNotEmpty() }.joinToString(" ")
        return PersonName(f, l, d)
    }

    private fun country(c: CountryDto?): Country? =
        c?.isoCode?.takeIf { it.isNotBlank() }?.let { Country(it, c.country.orEmpty(), c.demonym) }

    fun lineup(dto: TeamLineupDto, clubId: String): Lineup? {
        if (dto.players.isEmpty()) return null
        val byId = dto.players.associateBy { it.id }
        val captainId = dto.players.firstOrNull { it.isCaptain == true }?.id
        fun ref(p: LineupPlayerDto) = PlayerRef(
            id = p.id,
            name = name(p.firstName, p.lastName, p.knownName),
            position = Position.of(p.position),
            clubId = clubId,
            shirt = p.shirtNum,
        )
        val grid = dto.formation?.lineup.orEmpty()
        var slot = 0
        val lines = grid.map { line ->
            // The feed lists each line from the right flank to the left; flip it so screens can
            // lay a line out left to right with the team attacking up the page.
            line.mapNotNull { id -> byId[id] }.map { p -> LineupPlayer(ref(p), p.id == captainId, starter = true, slot = ++slot) }.reversed()
        }.filter { it.isNotEmpty() }
        val startIds = grid.flatten().toSet()
        val subIds = dto.formation?.subs.orEmpty()
        val bench = (subIds.mapNotNull { byId[it] } + dto.players.filter { it.id !in startIds && it.id !in subIds })
            .distinctBy { it.id }
            .map { p -> LineupPlayer(ref(p), p.id == captainId, starter = false, slot = null) }
        val manager = dto.managers.firstOrNull()?.let { name(it.firstName, it.lastName) }
        return Lineup(clubId, dto.formation?.formation, lines, bench, manager)
    }

    private data class StatSpec(val key: String, val label: String, val format: StatFormat = StatFormat.Int)

    private val statSpecs = listOf(
        StatSpec("possessionPercentage", "Possession", StatFormat.Percent),
        StatSpec("expectedGoals", "Expected goals", StatFormat.Decimal),
        StatSpec("totalScoringAtt", "Shots"),
        StatSpec("ontargetScoringAtt", "Shots on target"),
        StatSpec("bigChanceCreated", "Big chances"),
        StatSpec("touchesInOppBox", "Touches in the box"),
        StatSpec("totalPass", "Passes"),
        StatSpec("passAccuracy", "Pass accuracy", StatFormat.Percent),
        StatSpec("wonCorners", "Corners"),
        StatSpec("totalTackle", "Tackles"),
        StatSpec("interception", "Interceptions"),
        StatSpec("saves", "Saves"),
        StatSpec("fkFoulLost", "Fouls"),
        StatSpec("totalOffside", "Offsides"),
        StatSpec("totalYelCard", "Yellow cards"),
        StatSpec("totalRedCard", "Red cards"),
    )

    fun stats(sides: List<SideStatsDto>, homeId: String): List<TeamStat> {
        val home = sides.firstOrNull { it.teamId == homeId } ?: sides.firstOrNull { it.side.equals("Home", true) } ?: return emptyList()
        val away = sides.firstOrNull { it !== home } ?: return emptyList()
        fun derived(s: Map<String, Double>) = s + ("passAccuracy" to run {
            val total = s["totalPass"] ?: 0.0
            if (total > 0) 100.0 * (s["accuratePass"] ?: 0.0) / total else -1.0
        })
        val h = derived(home.numbers)
        val a = derived(away.numbers)
        return statSpecs.mapNotNull { spec ->
            val hv = h[spec.key]
            val av = a[spec.key]
            when {
                hv == null && av == null -> null
                (hv ?: 0.0) < 0 || (av ?: 0.0) < 0 -> null
                // Cards and offsides are noise when neither side has any.
                spec.key in setOf("totalRedCard", "totalYelCard", "totalOffside", "saves") && (hv ?: 0.0) == 0.0 && (av ?: 0.0) == 0.0 -> null
                else -> TeamStat(spec.key, spec.label, hv ?: 0.0, av ?: 0.0, spec.format)
            }
        }
    }

    fun momentum(dto: MomentumDto): List<MomentumPoint> =
        dto.liveData?.predictions.orEmpty()
            .filter { it.type.equals("Momentum", true) }
            .mapNotNull { p ->
                val combined = p.prediction.firstOrNull { it.type.equals("Combined", true) }?.probability?.toFloatOrNull()
                    ?: run {
                        val h = p.prediction.firstOrNull { it.type.equals("Home", true) }?.probability?.toFloatOrNull() ?: return@mapNotNull null
                        val a = p.prediction.firstOrNull { it.type.equals("Away", true) }?.probability?.toFloatOrNull() ?: return@mapNotNull null
                        h - a
                    }
                MomentumPoint(if (p.periodId >= 2) Half.Second else Half.First, p.timeMin, combined)
            }
            .distinctBy { it.half to it.minute }
            .sortedWith(compareBy({ it.half }, { it.minute }))

    fun officials(dto: OfficialsDto): List<Official> = dto.matchOfficials.mapNotNull { o ->
        val name = o.official?.name ?: listOfNotNull(o.official?.firstName, o.official?.lastName).joinToString(" ").takeIf { it.isNotBlank() }
        name?.let { Official(o.type?.replace("#", " ")?.trim() ?: "", it) }
    }

    fun commentary(items: List<CommentaryDto>): List<Commentary> = items.mapNotNull { c ->
        val text = c.comment.trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        Commentary(
            type = c.type.orEmpty(),
            time = c.time?.trim()?.takeIf { it.isNotEmpty() },
            text = text,
            at = localInstant(c.timestamp),
        )
    }

    fun preview(dto: PreviewDto, homeId: String): Preview {
        val meetings = dto.previousMeetings.mapNotNull { p ->
            val kickoff = localInstant(p.kickoff, p.kickoffTimezoneString) ?: return@mapNotNull null
            fun side(t: PreviewTeamDto) = Side(club(t.team), t.score, null, 0)
            Match(p.matchId, 0, kickoff, false, MatchState.FullTime, null, side(p.homeTeam), side(p.awayTeam), p.ground, null)
        }.sortedByDescending { it.kickoff }
        val h2h = dto.headToHead?.let { h ->
            val aIsHome = h.teamA == homeId
            HeadToHead(
                homeWins = if (aIsHome) h.teamAWins else h.teamBWins,
                draws = h.draws,
                awayWins = if (aIsHome) h.teamBWins else h.teamAWins,
                homeGoals = if (aIsHome) h.teamAGoals else h.teamBGoals,
                awayGoals = if (aIsHome) h.teamBGoals else h.teamAGoals,
            )
        }
        fun form(p: SeasonPerformanceDto?) = p?.takeIf { it.played > 0 }?.let {
            SeasonForm(it.position, it.points, it.played, it.won, it.drawn, it.lost, it.goalsFor, it.goalsAgainst, it.cleanSheets?.toInt(), it.expectedGoals)
        }
        return Preview(meetings, h2h, form(dto.seasonPerformance?.homeTeam), form(dto.seasonPerformance?.awayTeam))
    }

    private fun record(r: RecordDto) = Record(r.played, r.won, r.drawn, r.lost, r.goalsFor, r.goalsAgainst, r.points, r.position)

    /**
     * Champions League places and relegation (design.md D10: no Europa zone, since 5th place's
     * European spot depends on cup results the API doesn't give).
     */
    fun zone(position: Int, size: Int = 20): Zone = when {
        position in 1..4 -> Zone.ChampionsLeague
        position > size - 3 -> Zone.Relegation
        else -> Zone.None
    }

    fun table(dto: StandingsDto, forms: Map<String, ClubForm> = emptyMap()): Table {
        val entries = dto.tables.firstOrNull()?.entries.orEmpty()
        val rows = entries.map { e ->
            val club = club(e.team)
            val form = forms[club.id]
            StandingRow(
                position = e.overall.position,
                club = club,
                overall = record(e.overall),
                home = record(e.home),
                away = record(e.away),
                // `startingPosition` is undocumented (design.md 0.3); movement comes from
                // MW_STANDINGS(N−1) via Derive.withMovement.
                previousPosition = null,
                zone = zone(e.overall.position, entries.size.coerceAtLeast(20)),
                form = form?.recent.orEmpty().mapNotNull { it.resultFor(club.id) },
                next = form?.next,
            )
        }.sortedBy { it.position }
        return Table(dto.matchweek, rows)
    }

    /** Recent results come newest first; keep the last five, oldest first. */
    fun clubForm(dto: TeamFormDto): ClubForm = ClubForm(
        clubId = dto.id,
        recent = dto.form.mapNotNull(::match).filter { it.isFinished }.sortedBy { it.kickoff }.takeLast(5),
        next = dto.next?.let(::match),
    )

    fun playerRef(p: PersonDto, id: String = p.id): PlayerRef = PlayerRef(
        id = id,
        name = name(p.name?.first, p.name?.last, p.name?.display),
        position = Position.of(p.position),
        clubId = (p.currentTeam ?: p.team)?.id?.takeIf { it.isNotBlank() },
        country = country(p.country),
        shirt = p.shirtNum,
    )

    private fun date(s: String?): LocalDate? = s?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    fun player(p: PersonDto, id: String = p.id, clubId: String? = null): Player {
        val ref = playerRef(p, id).let { if (clubId != null && it.clubId == null) it.copy(clubId = clubId) else it }
        return Player(
            ref = ref,
            detailedPosition = p.extendedPosition?.realPosition,
            birth = date(p.dates?.birth),
            heightCm = p.height?.takeIf { it > 0 },
            weightKg = p.weight?.takeIf { it > 0 },
            foot = p.preferredFoot,
            joined = date(p.dates?.joinedClub),
            birthCountry = p.countryOfBirth,
            onLoan = (p.loan ?: (p.currentTeam ?: p.team)?.loan ?: 0) == 1,
        )
    }

    fun leader(dto: LeaderDto, rank: Int, key: String): Leader {
        val m = dto.playerMetadata
        val ref = PlayerRef(
            id = m.id,
            name = name(m.firstName, m.lastName, m.name),
            position = Position.of(m.position),
            clubId = m.currentTeam?.id,
            country = country(m.country),
        )
        val stats = dto.numbers
        return Leader(rank, ref, stats[key] ?: 0.0, stats)
    }

    /** Ranks with ties sharing a place: 1, 2, 2, 4. */
    fun leaders(list: List<LeaderDto>, key: String): List<Leader> {
        var rank = 0
        var last: Double? = null
        return list.mapIndexed { i, dto ->
            val v = dto.numbers[key] ?: 0.0
            if (v != last) rank = i + 1
            last = v
            leader(dto, rank, key)
        }
    }

    fun awards(dto: AwardsDto): List<Award> {
        fun map(p: PersonDto, kind: AwardKind): Award? {
            val month = p.date?.let { d -> runCatching { YearMonth.parse(d.split('-').let { "${it[0]}-${it[1].padStart(2, '0')}" }) }.getOrNull() } ?: return null
            return Award(
                kind = kind,
                month = month,
                personId = p.id,
                name = name(p.name?.first, p.name?.last, p.name?.display),
                clubId = p.currentTeam?.id,
                position = Position.of(p.position),
            )
        }
        // player_awards mixes Player, Goal and Save of the Month: only POTM (or untyped, older payloads) is a player award here.
        val potm = dto.players.filter { it.type == null || it.type.equals("POTM", ignoreCase = true) }
        return (potm.mapNotNull { map(it, AwardKind.PlayerOfTheMonth) } + dto.managers.mapNotNull { map(it, AwardKind.ManagerOfTheMonth) })
            .sortedWith(compareByDescending<Award> { it.month }.thenBy { it.kind })
    }

    fun news(dto: ContentDto): NewsItem? {
        val published = dto.date?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
        val video = dto.type.equals("video", true)
        val image = dto.leadMedia?.onDemandUrl ?: dto.leadMedia?.imageUrl ?: dto.onDemandUrl ?: dto.imageUrl
        val section = if (video) "video" else "news"
        return NewsItem(
            id = dto.id,
            kind = if (video) NewsKind.Video else NewsKind.Article,
            title = com.plbox.app.data.NewsPresent.cleanTitle(dto.title.trim()),
            summary = (dto.summary ?: dto.description)?.trim()?.takeIf { it.isNotEmpty() },
            published = published,
            image = image?.substringBefore('?'),
            url = dto.hotlinkUrl?.takeIf { it.startsWith("http") }
                ?: "https://www.premierleague.com/en/$section/${dto.id}${dto.titleUrlSegment?.let { "/$it" }.orEmpty()}",
            durationSeconds = if (video) dto.duration else null,
            clubIds = dto.references.filter { it.type == "SDP_FOOTBALL_TEAM" }.mapNotNull { it.sid },
            matchIds = dto.references.filter { it.type == "SDP_FOOTBALL_MATCH" }.mapNotNull { it.sid },
            streamUrl = if (video) com.plbox.app.data.ext.VideoRules.streamOf(dto.additionalInfo) else null,
        )
    }
}
