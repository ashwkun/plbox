package com.plbox.app.data

/**
 * The one ordering of team news (content.md §3.4 S1 line 4, §4.3 Preview): groups Out → Suspended → Doubtful → One
 * booking from a ban, each only when non-empty, and within a group the most-used players first (FPL `minutes`,
 * most first). Today's card line, Squad watch and the Match centre's Preview all list players in this order.
 */
object TeamNewsOrder {
    enum class Group(val label: String) { Out("Out"), Suspended("Suspended"), Doubtful("Doubtful"), OneBooking("One booking from a ban") }

    /** [players] grouped by [group] (null: not listed) in group order, each group sorted by [minutes], most first. */
    fun <T> groups(players: Iterable<T>, group: (T) -> Group?, minutes: (T) -> Int): List<Pair<Group, List<T>>> {
        val by = players.mapNotNull { p -> group(p)?.let { it to p } }.groupBy({ it.first }, { it.second })
        return Group.entries.mapNotNull { g -> by[g]?.sortedByDescending(minutes)?.takeIf { it.isNotEmpty() }?.let { g to it } }
    }
}

/**
 * FPL `news` that means the player has left the squad (transfer, loan, release, retirement), so he is never listed
 * as absent (content.md A.1 status filter): "has departed the club as a free agent.", "Has joined Bologna on loan",
 * "Contract terminated by mutual consent".
 */
private val DEPARTURE = Regex(
    "departed|free agent|released|contract (terminated|expired)|mutual consent|retired|has joined|joined|loan|permanently|left the club",
    RegexOption.IGNORE_CASE,
)

/** True when FPL [news] says the player has left the club (A.1): such `u` players are never shown as out. */
fun Fpl.Companion.isDeparture(news: String): Boolean = DEPARTURE.containsMatchIn(news)
