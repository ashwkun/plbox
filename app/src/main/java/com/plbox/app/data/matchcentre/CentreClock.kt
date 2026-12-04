package com.plbox.app.data.matchcentre

import com.plbox.app.model.Half
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState

/**
 * The live clock never trails what the page already shows. MATCH's `clock` lags COMMENTARY and EVENTS by up to a
 * minute ("70'" in the pill above a "71'" substitution), so the newest minute of the current half among the Now
 * rows, the key events and the scorers moves it on. Only while live, in the same half, and never while play is
 * stopped (a suspended match keeps the minute it stopped at).
 */
object CentreClock {
    /** "71'" → (Second, 71); "45+2'" → (First, 47); "90'+3'" → (Second, 93). A base of 45 or less is the first half. */
    fun parse(label: String?): Pair<Half, Int>? {
        val parts = label.orEmpty().replace("'", "").split('+').map { it.trim() }
        val base = parts.firstOrNull()?.toIntOrNull() ?: return null
        val extra = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return (if (base <= 45) Half.First else Half.Second) to base + extra
    }

    /** [m] with its clock moved on to the newest of [seen] in the half being played, when that is later. */
    fun bump(m: Match, seen: Iterable<Pair<Half, Int>>): Match {
        if (m.state != MatchState.Live || m.suspended || m.abandoned) return m
        val clock = m.clockMinutes ?: return m
        val half = m.half ?: if (clock > 45) Half.Second else Half.First
        val newest = seen.filter { it.first == half }.maxOfOrNull { it.second } ?: return m
        return if (newest > clock) m.copy(clockMinutes = newest, half = half) else m
    }
}
