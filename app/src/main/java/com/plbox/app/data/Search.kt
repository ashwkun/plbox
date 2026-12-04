package com.plbox.app.data

import android.content.Context
import com.plbox.app.model.Club
import com.plbox.app.model.Player
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.text.Normalizer
import java.util.Locale

/** A player in the search index with their club. */
data class SearchPlayer(val player: Player, val club: Club)

/** What a query found: clubs first, then players (design.md 3.5). */
data class SearchResults(val query: String, val clubs: List<Club>, val players: List<SearchPlayer>) {
    val isEmpty: Boolean get() = clubs.isEmpty() && players.isEmpty()
}

/**
 * The local search index (design.md 3.5): the 20 clubs (TEAMS) and every squad player (SQUAD × 20). Matching is
 * diacritics-insensitive on name, display and short name; exact matches rank first, then name starts, then word
 * starts, then anywhere (two characters or more). Players are found the way people type them (A26): an exact name,
 * then a surname that starts with the query ("sal" → Saliba, Salia), then a first name that does, each tier by
 * FPL minutes this season ([minutes], PL id → minutes), most first, so the regular starter leads. Word and
 * anywhere matches only show when nothing starts with the query (no "Marmoush" for "sal").
 */
class SearchIndex(val clubs: List<Club>, val players: List<SearchPlayer>, private val minutes: Map<String, Int> = emptyMap()) {

    /** The same index with FPL minutes for the player tie-break. */
    fun withMinutes(minutes: Map<String, Int>): SearchIndex = SearchIndex(clubs, players, minutes)

    private val clubKeys = clubs.map { c -> c to listOf(c.name, c.shortName, c.abbr).map(::fold).distinct() }

    /** Folded once: the surname (or the one-word display name), the display name and the full name. */
    private class PlayerKeys(val player: SearchPlayer, val surname: String, val names: List<String>)

    private val playerKeys = players.map { p ->
        val n = p.player.ref.name
        val display = fold(n.display)
        PlayerKeys(p, surnameKey(display, fold(n.last)), listOf(display, fold("${n.first} ${n.last}")).filter { it.isNotEmpty() }.distinct())
    }

    fun query(raw: String, maxPlayers: Int = 50): SearchResults {
        val q = fold(raw)
        if (q.isEmpty()) return SearchResults(raw, emptyList(), emptyList())
        val c = clubKeys.mapNotNull { (club, keys) -> score(keys, q)?.let { club to it } }
            .sortedWith(compareBy({ it.second }, { it.first.name })).map { it.first }
        val scored = playerKeys.mapNotNull { k -> playerScore(k.surname, k.names, q)?.let { k to it } }
        // Fuzzy (word or anywhere) matches only when no name starts with the query.
        val prefix = scored.any { it.second <= PREFIX }
        val p = scored.filter { !prefix || it.second <= PREFIX }
            .sortedWith(compareBy({ it.second }, { -(minutes[it.first.player.player.id] ?: 0) }, { it.first.surname }, { it.first.names.first() }))
            .map { it.first.player }.distinctBy { it.player.id }.take(maxPlayers)
        return SearchResults(raw, c, p)
    }

    companion object {
        /** [playerScore] up to here is a prefix match (exact, surname, first or display name). */
        private const val PREFIX = 2
        private val MARKS = Regex("\\p{Mn}+")
        private val NON_ALNUM = Regex("[^a-z0-9]+")
        private val SPECIAL = mapOf('ø' to "o", 'æ' to "ae", 'œ' to "oe", 'ß' to "ss", 'ł' to "l", 'đ' to "d", 'ı' to "i", 'ð' to "d", 'þ' to "th")

        /** Lower case, accents and special letters folded to ASCII ("Ødegaard" → "odegaard"), punctuation to spaces. */
        fun fold(s: String): String {
            val lower = s.lowercase(Locale.ROOT)
            val sb = StringBuilder(lower.length)
            for (ch in lower) sb.append(SPECIAL[ch] ?: ch)
            val stripped = MARKS.replace(Normalizer.normalize(sb, Normalizer.Form.NFD), "")
            return NON_ALNUM.replace(stripped, " ").trim()
        }

        /** 0 exact, 1 starts the name, 2 every query word starts a word, 3 anywhere (≥ 2 characters); null no match. */
        internal fun score(keys: List<String>, q: String): Int? {
            var best: Int? = null
            val qWords = q.split(' ')
            for (k in keys) {
                val s = when {
                    k == q -> 0
                    k.startsWith(q) -> 1
                    qWords.all { w -> k.split(' ').any { it.startsWith(w) } } -> 2
                    q.length >= 2 && k.contains(q) -> 3
                    else -> null
                }
                if (s != null && (best == null || s < best)) best = s
            }
            return best
        }

        /**
         * The surname people see, from folded names: a one-word display name ("savio"); the official last name when
         * the display name ends with it ("bukayo saka"); else the display name after its first word, so a long
         * official name never outranks what is shown ("matheus cunha", last "santos carneiro da cunha" → "cunha").
         */
        internal fun surnameKey(display: String, last: String): String = when {
            ' ' !in display -> display
            last.isNotEmpty() && display.endsWith(last) -> last
            else -> display.substringAfter(' ')
        }

        /**
         * A player's rank for [q]: 0 exact (surname, display or full name), 1 the surname starts with it, 2 the
         * display or full name starts with it, 3 every query word starts a word, 4 anywhere (≥ 2 characters).
         */
        internal fun playerScore(surname: String, names: List<String>, q: String): Int? = when {
            surname == q || q in names -> 0
            surname.startsWith(q) -> 1
            else -> score(names + surname, q)?.let { it + 1 }
        }
    }
}

/** The search index: TEAMS and the 20 squads (cached a day on disk by [PlayerNames]); squads that fail are skipped. */
suspend fun League.searchIndex(force: Boolean = false): SearchIndex = coroutineScope {
    val clubs = teams(force)
    val squads = clubs.map { c -> async { runCatching { squad(c.id, force) }.getOrDefault(emptyList()).map { SearchPlayer(it, c) } } }.awaitAll()
    if (squads.all { it.isEmpty() }) throw java.io.IOException("Squads unavailable")
    SearchIndex(clubs.sortedBy { it.name }, squads.flatten())
}

/** A recent search: the club or player that was opened from Search. */
data class RecentSearch(val kind: Kind, val id: String, val label: String, val clubId: String?) {
    enum class Kind { Club, Player }

    fun encode(): String = listOf(if (kind == Kind.Club) "c" else "p", id, label.replace('|', ' '), clubId.orEmpty()).joinToString("|")

    companion object {
        fun decode(s: String): RecentSearch? {
            val p = s.split('|')
            if (p.size < 3 || p[1].isBlank() || p[2].isBlank()) return null
            val kind = when (p[0]) { "c" -> Kind.Club; "p" -> Kind.Player; else -> return null }
            return RecentSearch(kind, p[1], p[2], p.getOrNull(3)?.takeIf { it.isNotBlank() })
        }

        /** [entry] first, without repeats, at most [max]. */
        fun push(list: List<RecentSearch>, entry: RecentSearch, max: Int = 8): List<RecentSearch> =
            (listOf(entry) + list.filterNot { it.kind == entry.kind && it.id == entry.id }).take(max)
    }
}

/** Recent searches, stored locally (design.md 3.5: last 8). */
class RecentSearches(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("search", Context.MODE_PRIVATE)

    fun read(): List<RecentSearch> =
        prefs.getString(KEY, null).orEmpty().split('\n').mapNotNull { if (it.isBlank()) null else RecentSearch.decode(it) }

    fun add(entry: RecentSearch): List<RecentSearch> {
        val next = RecentSearch.push(read(), entry)
        prefs.edit().putString(KEY, next.joinToString("\n") { it.encode() }).apply()
        return next
    }

    fun clear() {
        prefs.edit().remove(KEY).apply()
    }

    private companion object {
        const val KEY = "recent"
    }
}
