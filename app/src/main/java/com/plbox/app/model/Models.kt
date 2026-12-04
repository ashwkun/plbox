package com.plbox.app.model

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/** A club, keyed by its Premier League (Opta) team id. */
data class Club(
    val id: String,
    val abbr: String,
    val name: String,
    val shortName: String,
    val palette: ClubPalette,
) {
    val badge: String get() = Images.badge(id)
}

/**
 * ARGB colours for a club. [primary] is the kit colour, [onPrimary] text on it, [ring] the second
 * colour. [field] is dark or saturated enough to carry [onField] text in large club-coloured panels.
 */
data class ClubPalette(
    val primary: Long,
    val onPrimary: Long,
    val ring: Long,
    val striped: Boolean = false,
    val field: Long = primary,
    val onField: Long = 0xFFFFFFFF,
    /** Hand-tuned away-panel colour, used when this club is away and its field clashes with the home side's. */
    val clash: Long? = null,
)

enum class MatchState { Scheduled, Live, HalfTime, FullTime, Postponed }

data class Side(
    val club: Club,
    val score: Int?,
    val halfTimeScore: Int?,
    val redCards: Int,
)

data class Match(
    val id: String,
    val matchweek: Int,
    val kickoff: Instant,
    /** Kick-off time not yet confirmed (only the date is known). */
    val tbc: Boolean,
    val state: MatchState,
    /** Elapsed minutes as the feed reports them, including stoppage time. */
    val clockMinutes: Int?,
    val home: Side,
    val away: Side,
    val venue: String?,
    val attendance: Int?,
    /** Which half is being played, while live. */
    val half: Half? = null,
    /**
     * Called off after kick-off (content.md S9 Abandoned). The state stays [MatchState.Postponed] (so every
     * "called off" rule still holds); the score and clock reached are kept.
     */
    val abandoned: Boolean = false,
    /** Play stopped mid-match (content.md "Suspended", a sub-state of S4/S6). The state stays [MatchState.Live]. */
    val suspended: Boolean = false,
) {
    val isLive get() = state == MatchState.Live || state == MatchState.HalfTime
    val isFinished get() = state == MatchState.FullTime
    val isUpcoming get() = state == MatchState.Scheduled
    val hasScore get() = home.score != null && away.score != null && (isLive || isFinished)
    /** Kicked off: live, finished, or abandoned after kick-off. */
    val started get() = isLive || isFinished || abandoned
    /** The score reached by an abandoned match ("1–0" lives on in S9 Abandoned), else null. */
    val abandonedScore: Pair<Int, Int>? get() =
        if (abandoned && home.score != null && away.score != null) home.score to away.score else null
    /** The minute play reached ("67'") when [abandoned] or [suspended]; null otherwise. */
    val stoppedAt: String? get() =
        if (abandoned || suspended) clockMinutes?.let { minuteLabel(half ?: if (it > 45) Half.Second else Half.First, it) } else null

    /** Minute for progress UI, 0..90. */
    val minute: Int get() = when (state) {
        MatchState.FullTime -> 90
        MatchState.HalfTime -> 45
        MatchState.Live -> (clockMinutes ?: 0).coerceIn(0, 90)
        else -> 0
    }

    /** "63'", "45+2'", "HT", "FT", or null before kick-off. */
    val clockLabel: String? get() = when (state) {
        MatchState.HalfTime -> "HT"
        MatchState.FullTime -> "FT"
        MatchState.Live -> clockMinutes?.let { minuteLabel(half ?: if (it > 45) Half.Second else Half.First, it) }
        else -> null
    }

    fun involves(clubId: String) = home.club.id == clubId || away.club.id == clubId
    fun sideOf(clubId: String?): Side? = when (clubId) {
        home.club.id -> home
        away.club.id -> away
        else -> null
    }
    fun opponentOf(clubId: String): Side = if (home.club.id == clubId) away else home
    fun isHome(clubId: String) = home.club.id == clubId

    /** W, D or L for [clubId], once finished. */
    fun resultFor(clubId: String): Result? {
        if (!isFinished) return null
        val mine = sideOf(clubId)?.score ?: return null
        val theirs = opponentOf(clubId).score ?: return null
        return when {
            mine > theirs -> Result.Win
            mine < theirs -> Result.Loss
            else -> Result.Draw
        }
    }
}

enum class Result(val letter: String) { Win("W"), Draw("D"), Loss("L") }

enum class Half { First, Second }

enum class EventKind { Goal, OwnGoal, PenaltyGoal, YellowCard, SecondYellow, RedCard, Substitution }

data class MatchEvent(
    /** Stable identity, used to de-duplicate alerts. */
    val key: String,
    val kind: EventKind,
    val half: Half,
    /** Minute as the feed counts it: stoppage time runs on past 45 and 90. */
    val minute: Int,
    val clubId: String,
    val playerId: String?,
    /** Assister for goals; for substitutions [playerId] comes on and this player goes off. */
    val otherId: String?,
    /** Filled in from line-ups when known. */
    val player: PersonName? = null,
    val other: PersonName? = null,
) {
    val isGoal get() = kind == EventKind.Goal || kind == EventKind.OwnGoal || kind == EventKind.PenaltyGoal
    val isRed get() = kind == EventKind.RedCard || kind == EventKind.SecondYellow
    val isCard get() = kind == EventKind.YellowCard || isRed

    /** "17'", "45+2'", "90+4'". */
    val label: String get() = minuteLabel(half, minute)
}

/**
 * This match with its clock moved up to [minute] when it reads earlier (A5): MATCH's clock counts whole minutes
 * elapsed, while COMMENTARY and EVENTS stamp the minute in progress, so a header could read 70' beside an event
 * marked 71'. Only while [MatchState.Live], in [half], and not suspended; otherwise unchanged.
 */
fun Match.atLeastMinute(half: Half, minute: Int): Match {
    if (state != MatchState.Live || suspended) return this
    val current = this.half ?: if ((clockMinutes ?: 0) > 45) Half.Second else Half.First
    if (current != half) return this
    val clock = clockMinutes
    return if (clock != null && clock >= minute) this else copy(clockMinutes = minute)
}

fun minuteLabel(half: Half, minute: Int): String = when {
    half == Half.First && minute > 45 -> "45+${minute - 45}'"
    half == Half.Second && minute > 90 -> "90+${minute - 90}'"
    else -> "$minute'"
}

data class PersonName(val first: String, val last: String, val display: String) {
    /** "B. Saka"; single-word names are returned whole. */
    val short: String get() {
        if (first.isBlank() || display.trim().split(' ').size == 1) return display
        if (display != "$first $last") return display
        return "${first.first()}. $last"
    }
    /** Surname for tight spaces ("Saka", "Bruno Fernandes" stays whole). */
    val surname: String get() = if (display != "$first $last" || last.isBlank()) display else last
}

enum class Position(val label: String, val short: String) {
    Goalkeeper("Goalkeeper", "GK"),
    Defender("Defender", "DEF"),
    Midfielder("Midfielder", "MID"),
    Forward("Forward", "FWD"),
    Unknown("", "");

    companion object {
        fun of(s: String?) = when (s?.lowercase()) {
            "goalkeeper" -> Goalkeeper
            "defender" -> Defender
            "midfielder" -> Midfielder
            "forward" -> Forward
            else -> Unknown
        }
    }
}

data class Country(val iso: String, val name: String, val demonym: String?) {
    val flag: String get() = Images.flag(iso)
}

/** Enough to show a player anywhere: name, photo, club. */
data class PlayerRef(
    val id: String,
    val name: PersonName,
    val position: Position,
    val clubId: String?,
    val country: Country? = null,
    val shirt: Int? = null,
) {
    val photo: String get() = Images.player(id)
    val thumb: String get() = Images.playerThumb(id)
}

data class Player(
    val ref: PlayerRef,
    val detailedPosition: String?,
    val birth: LocalDate?,
    val heightCm: Int?,
    val weightKg: Int?,
    val foot: String?,
    val joined: LocalDate?,
    val birthCountry: String?,
    val onLoan: Boolean,
) {
    val id get() = ref.id
    fun age(today: LocalDate): Int? = birth?.let { java.time.Period.between(it, today).years }
}

data class LineupPlayer(
    val ref: PlayerRef,
    val captain: Boolean,
    val starter: Boolean,
    /** Pitch slot for starters (Opta formation place 1–11). */
    val slot: Int?,
)

data class Lineup(
    val clubId: String,
    val formation: String?,
    /** Starters by line, goalkeeper first; each line left to right as the team attacks up the pitch. */
    val lines: List<List<LineupPlayer>>,
    val bench: List<LineupPlayer>,
    val manager: PersonName?,
) {
    val starters get() = lines.flatten()
    fun find(playerId: String?) = (starters + bench).firstOrNull { it.ref.id == playerId }
}

data class TeamStat(val key: String, val label: String, val home: Double, val away: Double, val format: StatFormat = StatFormat.Int)

enum class StatFormat { Int, Percent, Decimal }

/** Positive [value] means the home side was on top, negative the away side. */
data class MomentumPoint(val half: Half, val minute: Int, val value: Float)

data class Official(val role: String, val name: String)

data class Commentary(val type: String, val time: String?, val text: String, val at: Instant?)

data class HeadToHead(
    val homeWins: Int,
    val draws: Int,
    val awayWins: Int,
    val homeGoals: Int,
    val awayGoals: Int,
)

data class SeasonForm(
    val position: Int,
    val points: Int,
    val played: Int,
    val won: Int,
    val drawn: Int,
    val lost: Int,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val cleanSheets: Int?,
    val expectedGoals: Double?,
)

data class Preview(
    val previousMeetings: List<Match>,
    val headToHead: HeadToHead?,
    val home: SeasonForm?,
    val away: SeasonForm?,
)

data class MatchDetail(
    val match: Match,
    val events: List<MatchEvent>,
    val homeLineup: Lineup?,
    val awayLineup: Lineup?,
    val stats: List<TeamStat>,
    val momentum: List<MomentumPoint>,
    val officials: List<Official>,
    val preview: Preview?,
    val commentary: List<Commentary>,
) {
    fun lineupOf(clubId: String) = if (match.home.club.id == clubId) homeLineup else awayLineup
    val referee get() = officials.firstOrNull { it.role.equals("Referee", ignoreCase = true) || it.role == "Main" }?.name
}

data class Record(
    val played: Int,
    val won: Int,
    val drawn: Int,
    val lost: Int,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val points: Int,
    val position: Int,
) {
    val goalDifference get() = goalsFor - goalsAgainst
}

enum class Zone(val label: String) {
    ChampionsLeague("Champions League"),
    EuropaLeague("Europa League"),
    ConferenceLeague("Conference League"),
    Relegation("Relegation"),
    None(""),
}

data class StandingRow(
    val position: Int,
    val club: Club,
    val overall: Record,
    val home: Record,
    val away: Record,
    /** Position before the latest matchweek, for movement arrows. */
    val previousPosition: Int?,
    val zone: Zone,
    /** Most recent last. */
    val form: List<Result> = emptyList(),
    val next: Match? = null,
) {
    val movement: Int get() = previousPosition?.let { it - position } ?: 0
}

data class Table(val matchweek: Int, val rows: List<StandingRow>)

data class ClubForm(val clubId: String, val recent: List<Match>, val next: Match?)

/** One row of a player leaderboard. */
data class Leader(val rank: Int, val player: PlayerRef, val value: Double, val stats: Map<String, Double>)

enum class LeaderStat(val sort: String, val key: String, val title: String, val unit: String) {
    Goals("goals", "goals", "Goals", "goals"),
    Assists("goal_assists", "goalAssists", "Assists", "assists"),
    CleanSheets("clean_sheets", "cleanSheets", "Clean sheets", "clean sheets"),
    ExpectedGoals("expected_goals", "expectedGoals", "Expected goals", "xG"),
    Saves("saves_made", "savesMade", "Saves", "saves"),
    YellowCards("yellow_cards", "yellowCards", "Yellow cards", "yellows"),
}

enum class AwardKind { PlayerOfTheMonth, ManagerOfTheMonth }

data class Award(
    val kind: AwardKind,
    val month: YearMonth,
    val personId: String,
    val name: PersonName,
    val clubId: String?,
    val position: Position,
) {
    /** Managers have no PL cut-out photo. */
    val photo: String? get() = if (kind == AwardKind.PlayerOfTheMonth) Images.player(personId) else null
}

data class SeasonStats(val values: Map<String, Double>) {
    operator fun get(key: String): Double? = values[key]
    fun int(key: String): Int = (values[key] ?: 0.0).toInt()
}

data class ClubProfile(
    val club: Club,
    val squad: List<Player>,
    val stats: SeasonStats?,
    val fixtures: List<Match>,
)

data class PlayerProfile(
    val player: Player,
    val club: Club?,
    val stats: SeasonStats?,
    val matches: List<Match>,
)

enum class NewsKind { Article, Video }

data class NewsItem(
    val id: Long,
    val kind: NewsKind,
    val title: String,
    val summary: String?,
    val published: Instant,
    /** Base image URL; size it with [Images.sized]. */
    val image: String?,
    val url: String,
    val durationSeconds: Int?,
    val clubIds: List<String>,
    val matchIds: List<String>,
    /** A video's HLS master (`additionalInfo.mediaKindStreamingUrl`): it plays in-app (content.md E6). */
    val streamUrl: String? = null,
)
