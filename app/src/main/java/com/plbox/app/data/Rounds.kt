package com.plbox.app.data

import com.plbox.app.data.model.Match
import com.plbox.app.data.model.StandingRow
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * ESPN has no matchweek field, so rounds are rebuilt from the season's match
 * days: consecutive days (allowing one empty day) belong to the same round.
 */
data class Round(val days: List<LocalDate>) {
    val first: LocalDate get() = days.first()
    val last: LocalDate get() = days.last()

    fun label(): String {
        val dm = DateTimeFormatter.ofPattern("d MMM", Locale.UK)
        return when {
            first == last -> first.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK))
            first.month == last.month -> "${first.dayOfMonth}–${last.format(dm)}"
            else -> "${first.format(dm)} – ${last.format(dm)}"
        }
    }
}

object Rounds {
    fun cluster(matchDays: List<LocalDate>): List<Round> {
        if (matchDays.isEmpty()) return emptyList()
        val sorted = matchDays.distinct().sorted()
        val out = mutableListOf<MutableList<LocalDate>>(mutableListOf(sorted.first()))
        for (d in sorted.drop(1)) {
            if (d.toEpochDay() - out.last().last().toEpochDay() <= 2) out.last() += d else out += mutableListOf(d)
        }
        return out.map { Round(it) }
    }

    /** The round that's on now, or the next one to come. */
    fun currentIndex(rounds: List<Round>, today: LocalDate): Int {
        val i = rounds.indexOfFirst { !it.last.isBefore(today) }
        return if (i == -1) rounds.lastIndex else i
    }

    private val derbies = mapOf(
        setOf("359", "367") to "North London derby",
        setOf("364", "368") to "Merseyside derby",
        setOf("360", "382") to "Manchester derby",
        setOf("361", "366") to "Tyne–Wear derby",
        setOf("331", "384") to "M23 derby",
        setOf("364", "360") to "North-West derby",
        setOf("363", "370") to "West London derby",
        setOf("363", "337") to "West London derby",
        setOf("370", "337") to "West London derby",
        setOf("363", "367") to "London derby",
        setOf("359", "363") to "London derby",
        setOf("357", "306") to "Yorkshire derby",
        setOf("362", "388") to "Midlands derby",
    )

    fun derby(m: Match): String? = derbies[setOf(m.home.club.id, m.away.club.id)]

    /** Pick the round's headline fixture: a derby, else the two highest-placed sides. */
    fun bigGame(matches: List<Match>, table: List<StandingRow>): Pair<Match, String>? {
        if (matches.isEmpty()) return null
        val rank = table.associate { it.club.id to it.rank }
        fun r(id: String) = rank[id] ?: 21
        val best = matches.minByOrNull { r(it.home.club.id) + r(it.away.club.id) - if (derby(it) != null) 8 else 0 } ?: return null
        val caption = derby(best) ?: if (rank.isNotEmpty()) "${ordinal(r(best.home.club.id))} v ${ordinal(r(best.away.club.id))}" else "Big game"
        return best to caption
    }

    fun ordinal(n: Int): String {
        val suffix = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
        return "$n$suffix"
    }
}
