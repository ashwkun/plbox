package com.plbox.app.data.matchcentre

import android.content.Context
import com.plbox.app.model.Lineup
import com.plbox.app.model.LineupPlayer
import com.plbox.app.model.Match

/**
 * The XI and shape a club started with, for the S4–S8 pitch (content.md 4.4). MATCH's line-ups follow the game:
 * once a side changes shape, its formation and slots are the current ones, with the starters still listed (so a
 * right-back subbed off at half-time can sit in a forward's slot). The pitch shows the start instead: the shape
 * first seen before kick-off ([FirstXiStore]); without one, the starters in MATCH's current slots. A substitute is
 * never drawn on the pitch: he is listed under Substitutes, and the starter he replaced carries an off badge.
 */
object StartingXi {
    /** A shape as first seen: the formation and the starters' ids by line (goalkeeper first, left to right). */
    data class Shape(val formation: String?, val lines: List<List<String>>)

    fun shapeOf(l: Lineup) = Shape(l.formation, l.lines.map { line -> line.map { it.ref.id } })

    fun encode(s: Shape): String = (s.formation ?: "") + "|" + s.lines.joinToString(";") { it.joinToString(",") }

    fun decode(v: String?): Shape? {
        if (v.isNullOrBlank() || '|' !in v) return null
        val formation = v.substringBefore('|').ifBlank { null }
        val lines = v.substringAfter('|').split(';').map { line -> line.split(',').filter { it.isNotBlank() } }.filter { it.isNotEmpty() }
        return Shape(formation, lines).takeIf { lines.sumOf { it.size } == 11 }
    }

    /**
     * The pitch line-up: [first] rebuilt from [current]'s starters when it holds every one of them; otherwise
     * [current]'s slots with the starters MATCH lists in them (never a substitute). The formation label is the first
     * shape's, else MOMENTUM's `formationUsed` for the club ([momentumFormation], "433" → "4-3-3"), else MATCH's.
     */
    fun resolve(current: Lineup, first: Shape?, momentumFormation: String? = null): Lineup {
        if (first != null) {
            val starters = current.starters.associateBy { it.ref.id }
            val lines = first.lines.map { line -> line.map { id -> starters[id] } }
            if (lines.all { line -> line.all { it != null } }) {
                @Suppress("UNCHECKED_CAST")
                return current.copy(
                    formation = first.formation ?: formationLabel(momentumFormation) ?: current.formation,
                    lines = lines as List<List<LineupPlayer>>,
                )
            }
        }
        return current.copy(formation = formationLabel(momentumFormation) ?: current.formation)
    }

    /** Opta's "433" / "4231" as the app writes a formation ("4-3-3", "4-2-3-1"); a dashed one stays as it is. */
    fun formationLabel(opta: String?): String? {
        val f = opta?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if ('-' in f) return f
        if (!f.all { it.isDigit() }) return null
        return f.toCharArray().joinToString("-")
    }
}

/**
 * The first shape each club was seen in, per match (on disk, so it survives the app being closed between the
 * line-ups and kick-off). Noted before kick-off and in the first 5 minutes only: later, MATCH may already show a
 * changed shape, and the pitch falls back to the starters in MATCH's current slots ([StartingXi.resolve]).
 */
class FirstXiStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("first_xi", Context.MODE_PRIVATE)

    fun get(matchId: String, clubId: String): StartingXi.Shape? = StartingXi.decode(prefs.getString("$matchId:$clubId", null))

    fun note(m: Match, lineup: Lineup?) {
        if (lineup == null || lineup.starters.size != 11) return
        val key = "${m.id}:${lineup.clubId}"
        if (prefs.contains(key)) return
        val early = !m.started || (m.half == com.plbox.app.model.Half.First && (m.clockMinutes ?: 0) <= 5)
        if (!early) return
        val e = prefs.edit()
        // A season's worth is plenty: start over rather than grow without end.
        if (prefs.all.size > 400) e.clear()
        e.putString(key, StartingXi.encode(StartingXi.shapeOf(lineup))).apply()
    }
}
