package com.plbox.app.data

import com.plbox.app.data.pl.AwardsDto
import com.plbox.app.data.pl.PersonDto
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.model.Club
import com.plbox.app.model.ClubLeader
import com.plbox.app.model.Leader
import com.plbox.app.model.PersonName
import com.plbox.app.model.Position
import java.time.Duration
import java.time.YearMonth
import java.util.Locale
import java.util.WeakHashMap
import kotlin.math.roundToInt

/**
 * Player boards (design.md 3.4). The five spec chips plus four extra PLAYER_LB sorts verified to return ranked rows
 * with their stat (curl, 3 Dec): chances created, shots, saves and tackles. `expected_goals` and `expected_assists`
 * return rows without the stat, so there is no xG player board.
 *
 * [key] is the route form (`stats/assists`); [sort] the API `_sort`; [stat] the key in each row's `stats`.
 */
enum class PlayerBoard(val key: String, val sort: String, val stat: String, val chip: String, val unit: String, val unitOne: String, val empty: String) {
    Goals("goals", "goals", "goals", "Goals", "goals", "goal", "No goals yet this season"),
    Assists("assists", "goal_assists", "goalAssists", "Assists", "assists", "assist", "No assists yet this season"),
    Chances("chances", "key_passes_attempt_assists", "keyPassesAttemptAssists", "Chances created", "chances", "chance", "No chances created yet this season"),
    Shots("shots", "total_shots", "totalShots", "Shots", "shots", "shot", "No shots yet this season"),
    CleanSheets("clean_sheets", "clean_sheets", "cleanSheets", "Clean sheets", "clean sheets", "clean sheet", "No clean sheets yet this season"),
    Saves("saves", "saves_made", "savesMade", "Saves", "saves", "save", "No saves yet this season"),
    Tackles("tackles", "total_tackles", "totalTackles", "Tackles", "tackles", "tackle", "No tackles yet this season"),
    YellowCards("yellow_cards", "yellow_cards", "yellowCards", "Yellow cards", "yellows", "yellow", "No yellow cards yet this season"),
    RedCards("red_cards", "total_red_cards", "totalRedCards", "Red cards", "reds", "red", "No red cards yet this season");

    fun unitFor(n: Double) = if (n.roundToInt() == 1) unitOne else unit
}

/** Club boards (design.md 3.4 Clubs), sorted on the client from one CLUB_LB call. */
enum class ClubBoard(val key: String, val stat: String, val chip: String, val ascending: Boolean, val decimals: Int, val percent: Boolean, val unit: String) {
    Goals("goals", "goals", "Goals", false, 0, false, "goals"),
    ExpectedGoals("xg", "expectedGoals", "xG", false, 1, false, "xG"),
    Shots("shots", "totalShots", "Shots", false, 0, false, "shots"),
    Possession("possession", "possessionPercentage", "Possession", false, 1, true, "possession"),
    PassAccuracy("pass_accuracy", "passingAccuracy", "Pass accuracy", false, 1, true, "pass accuracy"),
    CleanSheets("clean_sheets", "cleanSheets", "Clean sheets", false, 0, false, "clean sheets"),
    FewestConceded("conceded", "goalsConceded", "Fewest conceded", true, 0, false, "conceded"),
    FromBehind("from_behind", "pointsGainedFromLosingPositions", "Points from behind", false, 0, false, "points");

    fun format(v: Double): String = when {
        percent -> String.format(Locale.UK, "%.1f%%", v)
        decimals > 0 -> String.format(Locale.UK, "%.${decimals}f", v)
        else -> v.roundToInt().toString()
    }

    /** The Finishing card shows under Goals and xG only. */
    val finishing: Boolean get() = this == Goals || this == ExpectedGoals
}

/** The selected board, parsed from and written to the `stats/{board}` route. */
sealed interface Board {
    val route: String

    data class Players(val board: PlayerBoard) : Board {
        override val route get() = board.key
    }

    data class Clubs(val board: ClubBoard) : Board {
        override val route get() = "clubs:${board.key}"
    }

    companion object {
        val Default: Board = Players(PlayerBoard.Goals)

        /** `goals`, `goal_assists` or `assists`, `total_red_cards` or `red_cards`, `clubs:<key or stat>` (or `clubs-…`); else Goals. */
        fun parse(route: String?): Board {
            val r = route?.trim()?.lowercase(Locale.ROOT).orEmpty()
            if (r.isEmpty()) return Default
            if (r == "clubs") return Clubs(ClubBoard.Goals)
            if (r.startsWith("clubs:") || r.startsWith("clubs-")) {
                val k = r.drop(6)
                return Clubs(ClubBoard.entries.firstOrNull { it.key == k || it.stat.lowercase(Locale.ROOT) == k } ?: ClubBoard.Goals)
            }
            return PlayerBoard.entries.firstOrNull { it.key == r || it.sort == r || it.stat.lowercase(Locale.ROOT) == r }?.let(::Players) ?: Default
        }
    }
}

/** One person on an award card (design.md 3.4 Player of the Month). */
data class AwardWinner(val id: String, val name: PersonName, val clubId: String?, val shirt: Int?, val position: Position)

/** One month of awards: Player of the Month, and the same month's manager, goal and save awards when given. */
data class MonthAwards(val month: YearMonth, val player: AwardWinner, val manager: AwardWinner?, val goal: AwardWinner?, val save: AwardWinner?)

/** A club board row. */
data class ClubRow(val rank: Int, val tied: Boolean, val club: Club, val value: Double)

/** A Finishing card row: goals minus xG. */
data class FinishingRow(val club: Club, val goals: Double, val xg: Double) {
    val diff: Double get() = goals - xg
}

/** Pure derivations for the Stats tab (unit-tested). */
object BoardMath {

    /** Rows with a value above 0 (a board of zeros is empty, not a list of 25 noughts). */
    fun visible(rows: List<Leader>): List<Leader> = rows.filter { it.value > 0.0 }

    /** The Podium shows only when at least three players have a value above 0. */
    fun hasPodium(rows: List<Leader>): Boolean = rows.count { it.value > 0.0 } >= 3

    /** "=2" when [rank] is shared on the board, else "2". */
    fun rankLabel(rank: Int, ranks: List<Int>): String = if (ranks.count { it == rank } > 1) "=$rank" else "$rank"

    /** Goals: "1 every 86'" (timePlayed ÷ goals). Every other board: "13 apps · 1,160'". */
    fun secondary(board: PlayerBoard, l: Leader): String? {
        val minutes = l.stats["timePlayed"]
        if (board == PlayerBoard.Goals) {
            if (minutes == null || l.value <= 0.0) return null
            return "1 every ${(minutes / l.value).roundToInt()}'"
        }
        val apps = l.stats["appearances"] ?: l.stats["gamesPlayed"] ?: return null
        val a = apps.roundToInt()
        val head = if (a == 1) "1 app" else "$a apps"
        return if (minutes == null) head else "$head · ${thousands(minutes.roundToInt())}'"
    }

    /** StatBar width: value ÷ leader value, 0..1. */
    fun fraction(value: Double, top: Double): Float = if (top <= 0.0) 0f else (value / top).toFloat().coerceIn(0f, 1f)

    /** Club rows sorted for [board] (ascending for Fewest conceded), ties sharing a rank; clubs without the stat left out. */
    fun clubRows(clubs: List<ClubLeader>, board: ClubBoard): List<ClubRow> {
        val withValue = clubs.mapNotNull { c -> c[board.stat]?.let { c.club to it } }
        val sorted = if (board.ascending) withValue.sortedWith(compareBy({ it.second }, { it.first.name }))
        else withValue.sortedWith(compareByDescending<Pair<Club, Double>> { it.second }.thenBy { it.first.name })
        var rank = 0
        var last: Double? = null
        val ranked = sorted.mapIndexed { i, (club, v) ->
            if (last == null || !same(v, last!!, board)) rank = i + 1
            last = v
            Triple(rank, club, v)
        }
        return ranked.map { (r, club, v) -> ClubRow(r, ranked.count { it.first == r } > 1, club, v) }
    }

    /** Values that print the same are tied (24.01 and 24.04 xG both read "24.0"). */
    private fun same(a: Double, b: Double, board: ClubBoard) = board.format(a) == board.format(b)

    /** "League average 1.4": the mean over the clubs that have the stat, per match for counting stats. */
    fun leagueAverage(clubs: List<ClubLeader>, board: ClubBoard): Double? {
        val values = clubs.mapNotNull { it[board.stat] }
        if (values.isEmpty()) return null
        return values.average()
    }

    /** StatBar width for a club row: value ÷ best, or best ÷ value when lower is better. */
    fun clubFraction(board: ClubBoard, value: Double, best: Double): Float = when {
        board.ascending -> if (value <= 0.0) 1f else (best / value).toFloat().coerceIn(0f, 1f)
        best <= 0.0 -> 0f
        else -> (value / best).toFloat().coerceIn(0f, 1f)
    }

    /** Goals against xG for every club with both, best finishers first. */
    fun finishing(clubs: List<ClubLeader>): List<FinishingRow> =
        clubs.mapNotNull { c ->
            val g = c["goals"] ?: return@mapNotNull null
            val x = c["expectedGoals"] ?: return@mapNotNull null
            FinishingRow(c.club, g, x)
        }.sortedWith(compareByDescending<FinishingRow> { it.diff }.thenBy { it.club.name })

    /** AWARDS grouped by month, newest first; months without a Player of the Month are left out. */
    fun awards(dto: AwardsDto): List<MonthAwards> {
        fun month(p: PersonDto): YearMonth? = p.date?.let { d ->
            runCatching { d.split('-').let { YearMonth.of(it[0].toInt(), it[1].toInt()) } }.getOrNull()
        }
        fun winner(p: PersonDto) = AwardWinner(
            id = p.id,
            name = PlMappers.name(p.name?.first, p.name?.last, p.name?.display),
            clubId = p.currentTeam?.id ?: p.team?.id,
            shirt = p.shirtNum?.takeIf { it > 0 },
            position = Position.of(p.position),
        )
        val players = dto.players.mapNotNull { p -> month(p)?.let { it to p } }
        val managers = dto.managers.mapNotNull { p -> month(p)?.let { it to p } }
        fun ofType(m: YearMonth, type: String) = players.firstOrNull { it.first == m && it.second.type.equals(type, true) }?.second?.let(::winner)
        // Untyped player awards are Player of the Month (older payloads).
        fun potm(m: YearMonth) = players.firstOrNull { it.first == m && (it.second.type == null || it.second.type.equals("POTM", true)) }?.second?.let(::winner)
        return players.map { it.first }.distinct().sortedDescending().mapNotNull { m ->
            val p = potm(m) ?: return@mapNotNull null
            MonthAwards(m, p, managers.firstOrNull { it.first == m }?.second?.let(::winner), ofType(m, "GOTM"), ofType(m, "SOTM"))
        }
    }

    private fun thousands(n: Int): String = java.text.NumberFormat.getIntegerInstance(Locale.UK).format(n)
}

// ---- League access ------------------------------------------------------------------------------------------------

private class Boards(league: League) {
    val players = TtlCache<Pair<PlayerBoard, Int>, List<Leader>>(league.clock) { Duration.ofMinutes(30) }
    val awards = TtlCache<Unit, List<MonthAwards>>(league.clock) { Duration.ofHours(6) }
}

private val boardCaches = WeakHashMap<League, Boards>()
private val League.boards: Boards get() = synchronized(boardCaches) { boardCaches.getOrPut(this) { Boards(this) } }

/** PLAYER_LB for [board], [limit] rows, ranked with ties (1, 2, 2, 4). Cached 30 min (it does not move during matches). */
suspend fun League.playerBoard(board: PlayerBoard, limit: Int = 25, force: Boolean = false): List<Leader> =
    boards.players.get(board to limit, force) { PlMappers.leaders(api.leaders(board.sort, limit).data, board.stat) }

/** AWARDS by month with the award type kept (player_awards mixes POTM, GOTM and SOTM). */
suspend fun League.monthAwards(force: Boolean = false): List<MonthAwards> =
    boards.awards.get(Unit, force) { BoardMath.awards(api.awards()) }
