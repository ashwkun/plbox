package com.plbox.app.data

import com.plbox.app.data.pl.CareerDto
import com.plbox.app.data.pl.PersonDto
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.data.pl.ProfileKeyDto
import com.plbox.app.model.Club
import com.plbox.app.model.EventKind
import com.plbox.app.model.Lineup
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.PersonName
import com.plbox.app.model.Player
import com.plbox.app.model.SeasonStats
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject
import java.time.Duration

/*
 * Player page data (content.md 5.4, design.md 3.7). PLAYER(p) lists one profile per competition and season in no
 * useful order (Saka's first is the 2018 FA Cup one, shirt 77), so the profile is picked by its `id` here.
 */

/** The player as the Player page shows him: his current PL profile, club and squad entry. */
data class PlayerCore(
    val player: Player,
    /** His Premier League club this season; null when his latest PL profile is from an earlier season. */
    val club: Club?,
    /** The season of the profile used (e.g. 2026). */
    val season: Int?,
)

/** A finished (or live) match's line-ups and events: what "Recent matches" and "This match" read. */
data class MatchSheet(
    val match: Match,
    val home: Lineup?,
    val away: Lineup?,
    val events: List<MatchEvent>,
    /** Finished long enough ago to keep forever. */
    val final: Boolean,
    /** Players taken off injured (MOMENTUM `subReason` "Injury"), in match order. */
    val injuredOff: List<OffInjured> = emptyList(),
    /** Each side's manager (MOMENTUM `teamOfficial`), by club id. */
    val managers: Map<String, PersonName> = emptyMap(),
) {
    fun lineupOf(clubId: String): Lineup? = if (match.home.club.id == clubId) home else away
}

/** "Off injured: Odobert 34'" (A.6). */
data class OffInjured(val clubId: String, val playerId: String?, val name: String, val minute: Int)

enum class Role { Started, Sub, Unused, NotInSquad }

/** What one player did in one match (LINEUPS + EVENTS). */
data class Involvement(
    val match: Match,
    val role: Role,
    val onAt: Int?,
    val offAt: Int?,
    val minutes: Int?,
    val goals: List<MatchEvent>,
    val assists: Int,
    /** Minute labels ("42'", "90+6'"). */
    val yellow: String?,
    val red: String?,
    /** "64'" when he came on; "64'" when he went off (substituted or sent off). */
    val onLabel: String? = null,
    val offLabel: String? = null,
) {
    val played get() = role == Role.Started || (role == Role.Sub && onAt != null)
}

/** One CAREER row (3.7): a senior club or national-team spell. */
data class CareerRow(
    /** PL team id when the club is in the Premier League now (BADGE and tap); else null. */
    val clubId: String?,
    val name: String,
    val national: Boolean,
    val competition: String?,
    val from: Int?,
    /** Null while current. */
    val to: Int?,
    val apps: Int?,
    val goals: Int?,
    val loan: Boolean,
    val current: Boolean,
)

/** The discipline line (5.4 block 6). */
data class Discipline(val yellows: Int, val reds: Int, val oneFromBan: Boolean, val banAt: Int?, val banLength: Int?)

object PlayerLogic {

    /** The PL profile of the latest season; else the latest profile of any competition. */
    fun pickProfile(profiles: List<JsonObject>): JsonObject? {
        fun key(o: JsonObject) = runCatching { PlApi.json.decodeFromJsonElement(ProfileKeyDto.serializer(), o).id }.getOrNull()
        val keyed = profiles.map { it to key(it) }
        return keyed.filter { it.second?.competitionId == "8" }.maxByOrNull { it.second?.seasonId?.toIntOrNull() ?: 0 }?.first
            ?: keyed.maxByOrNull { it.second?.seasonId?.toIntOrNull() ?: 0 }?.first
    }

    fun seasonOf(profile: JsonObject): Int? =
        runCatching { PlApi.json.decodeFromJsonElement(ProfileKeyDto.serializer(), profile).id?.seasonId?.toIntOrNull() }.getOrNull()

    fun isPl(profile: JsonObject): Boolean =
        runCatching { PlApi.json.decodeFromJsonElement(ProfileKeyDto.serializer(), profile).id?.competitionId == "8" }.getOrDefault(false)

    /** Full-time minute for minute arithmetic (stoppage time isn't in EVENTS minutes). */
    private const val FULL = 90

    fun involvement(sheet: MatchSheet, playerId: String, clubId: String, now: Int? = null): Involvement {
        val lineup = sheet.lineupOf(clubId)
        val mine = sheet.events.filter { it.clubId == clubId }
        val subOn = mine.firstOrNull { it.kind == EventKind.Substitution && it.playerId == playerId }
        val subOff = mine.firstOrNull { it.kind == EventKind.Substitution && it.otherId == playerId }
        val red = sheet.events.firstOrNull { it.isRed && it.playerId == playerId }
        val yellow = sheet.events.firstOrNull { it.kind == EventKind.YellowCard && it.playerId == playerId }
        val goals = sheet.events.filter { it.playerId == playerId && (it.kind == EventKind.Goal || it.kind == EventKind.PenaltyGoal) }
        val assists = sheet.events.count { it.isGoal && it.kind != EventKind.OwnGoal && it.otherId == playerId }
        val entry = lineup?.find(playerId)
        val end = now ?: FULL
        val role = when {
            entry == null -> Role.NotInSquad
            entry.starter -> Role.Started
            subOn != null -> Role.Sub
            else -> Role.Unused
        }
        val onAt = when (role) { Role.Started -> 0; Role.Sub -> subOn?.minute; else -> null }
        val off = listOfNotNull(subOff, red).minByOrNull { it.minute }
        val offAt = off?.minute
        val minutes = onAt?.let { on -> ((offAt ?: end) - on).coerceAtLeast(1) }
        return Involvement(
            sheet.match, role, onAt, offAt, minutes, goals, assists, yellow?.label, red?.label,
            onLabel = if (role == Role.Sub) subOn?.label else null,
            offLabel = off?.label,
        )
    }

    /** CAREER → senior club spells then national teams, newest first (3.7). */
    fun career(dto: CareerDto, plIds: Set<String>): List<CareerRow> {
        val person = dto.person.firstOrNull() ?: return emptyList()
        return person.membership
            .filter { it.type == "men" && (it.role == null || it.role == "player") }
            .map { m ->
                val national = m.contestantType == "national"
                val stats = m.stat.filter { it.isFriendly != "yes" || national }
                val league = if (national) stats else stats.filter { it.competitionFormat == "Domestic league" }
                val competition = if (national) "Internationals"
                // Up to two leagues, most appearances first ("Championship, Premier League" for a promoted club).
                else league.filter { it.competitionName != null }.groupBy { it.competitionName!! }
                    .map { (name, s) -> name to s.sumOf { it.appearances ?: 0 } }
                    .sortedByDescending { it.second }.take(2).joinToString(", ") { it.first }.ifBlank { null }
                CareerRow(
                    clubId = m.opContestantId?.takeIf { !national && it in plIds },
                    name = (m.contestantShortName ?: m.contestantName).orEmpty().ifBlank { m.contestantName.orEmpty() },
                    national = national,
                    competition = competition,
                    from = m.startDate?.take(4)?.toIntOrNull(),
                    to = if (m.active == "yes") null else m.endDate?.take(4)?.toIntOrNull(),
                    apps = league.takeIf { it.isNotEmpty() }?.sumOf { it.appearances ?: 0 },
                    goals = league.takeIf { it.isNotEmpty() }?.sumOf { it.goals ?: 0 },
                    loan = m.transferType.equals("Loan", ignoreCase = true),
                    current = m.active == "yes",
                )
            }
            .filter { it.name.isNotBlank() }
            .let { rows ->
                // A spell with no league numbers next to another spell at the same club is a transfer stub (Raya's
                // "Brentford 2024" when his loan became permanent): drop it.
                rows.filterNot { r -> r.apps == null && !r.current && rows.any { o -> o !== r && o.name == r.name && o.national == r.national } }
            }
            .sortedWith(compareBy<CareerRow> { it.national }.thenByDescending { it.current }.thenByDescending { it.from ?: 0 })
    }

    /**
     * Discipline (5.4 block 6, A.2 BanWatch thresholds): yellows, reds and whether one more booking means a ban.
     * [clubPlayed] is the club's PL matches played; the next is number clubPlayed + 1.
     */
    fun discipline(stats: SeasonStats, clubPlayed: Int): Discipline? {
        val y = stats.int("yellowCards")
        val r = stats.int("totalRedCards")
        if (y == 0 && r == 0) return null
        val next = clubPlayed + 1
        val (oneFrom, at, len) = when {
            y == 4 && next <= 19 -> Triple(true, 19, 1)
            y == 9 && next <= 32 -> Triple(true, 32, 2)
            y == 14 -> Triple(true, null, 3)
            else -> Triple(false, null, null)
        }
        return Discipline(y, r, oneFrom, at, len)
    }

    /** Minutes per goal (or per clean sheet), hidden under 270 minutes (5.4). */
    fun minutesPer(minutes: Int, count: Int): Int? = if (minutes < 270 || count <= 0) null else minutes / count

    /** Rank chips are for standing out: "6th in the Golden Boot race" yes, "80th" no. */
    const val RANK_CHIP_MAX = 20

    fun rankWorthAChip(rank: Int): Boolean = rank in 1..RANK_CHIP_MAX
}

// ---- Fetching -------------------------------------------------------------------------------------

/** The player's current profile (PL, latest season), club and squad entry (joined date, loan). */
suspend fun League.playerCore(id: String, force: Boolean = false): PlayerCore = pages.profiles.get(id, force) {
    val raw = api.playerProfiles(id)
    val chosen = PlayerLogic.pickProfile(raw) ?: error("No player $id")
    val dto = PlApi.json.decodeFromJsonElement(PersonDto.serializer(), chosen)
    val season = PlayerLogic.seasonOf(chosen)
    val current = PlayerLogic.isPl(chosen) && season == api.season
    val teamId = (dto.currentTeam ?: dto.team)?.id
    val club = if (current) plClub(teamId) else null
    val base = PlMappers.player(dto, id, club?.id)
    val entry = club?.let { c -> runCatching { squad(c.id) }.getOrNull()?.firstOrNull { it.id == id } }
    val player = if (entry == null) base else base.copy(
        joined = entry.joined ?: base.joined,
        onLoan = entry.onLoan || base.onLoan,
        ref = base.ref.copy(shirt = base.ref.shirt ?: entry.ref.shirt, country = base.ref.country ?: entry.ref.country),
    )
    PlayerCore(player.copy(ref = player.ref.copy(clubId = club?.id ?: player.ref.clubId)), club, season)
}

/** PSTATS for this season, or null (no minutes, or the feed is down). */
suspend fun League.playerSeason(id: String): SeasonStats? =
    runCatching { api.playerStats(id) }.getOrNull()?.numbers?.takeIf { it.isNotEmpty() }?.let(::SeasonStats)

/** LINEUPS + EVENTS of [m]; kept forever once the match has been over for an hour. */
suspend fun League.sheet(m: Match, force: Boolean = false): MatchSheet = pages.sheets.get(m.id, force) {
    coroutineScope {
        val lineups = async { runCatching { api.lineups(m.id) }.getOrNull() }
        val events = async {
            if (m.started) runCatching { PlMappers.events(api.events(m.id), m.home.club.id, m.away.club.id) }.getOrNull().orEmpty() else emptyList()
        }
        val reasons = async { if (m.started) runCatching { api.momentumReasons(m.id) }.getOrNull() else null }
        val l = lineups.await()
        val live = reasons.await()?.liveData
        MatchSheet(
            match = m,
            home = l?.home?.let { PlMappers.lineup(it, m.home.club.id) },
            away = l?.away?.let { PlMappers.lineup(it, m.away.club.id) },
            events = events.await(),
            final = m.isFinished && Duration.between(ClubLogic.ftAt(m), clock()) > Duration.ofHours(1),
            injuredOff = live?.substitute.orEmpty().filter { it.subReason.equals("Injury", ignoreCase = true) }.map {
                OffInjured(it.opContestantId.orEmpty(), it.opPlayerOffId, it.playerOffName.orEmpty(), it.timeMin ?: 0)
            },
            managers = live?.lineUp.orEmpty().mapNotNull { t ->
                val o = t.teamOfficial.firstOrNull { it.type.equals("manager", ignoreCase = true) } ?: return@mapNotNull null
                val id = t.opContestantId ?: return@mapNotNull null
                id to PlMappers.name(o.shortFirstName ?: o.firstName, o.shortLastName ?: o.lastName)
            }.toMap(),
        )
    }
}

/** CAREER mapped (3.7); empty when the feed has nothing. */
suspend fun League.careerRows(id: String, force: Boolean = false): List<CareerRow> = pages.careers.get(id, force) {
    val json = career(id, force)
    val dto = PlApi.json.decodeFromJsonElement(CareerDto.serializer(), json)
    PlayerLogic.career(dto, com.plbox.app.model.Clubs.current.map { it.id }.toSet())
}
