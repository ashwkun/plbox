package com.plbox.app.ui.player

import com.plbox.app.data.Discipline
import com.plbox.app.data.Involvement
import com.plbox.app.data.Role
import com.plbox.app.model.EventKind
import com.plbox.app.model.MatchEvent

/**
 * Player page copy (content.md 5.4, A.6): the "This match" line, the "Recent matches" line and the discipline
 * line. Pure, so the wording is unit-tested.
 */
object PlayerCopy {
    /** A recent match's score, home–away whichever side he played for (Principle 11): "0–1" for Liverpool 0–1 Arsenal. */
    fun score(m: com.plbox.app.model.Match): String = "${m.home.score ?: 0}\u2013${m.away.score ?: 0}"


    private fun minute(e: MatchEvent): String = e.label + if (e.kind == EventKind.PenaltyGoal) " (pen)" else ""

    private fun count(n: Int, one: String, many: String = "${one}s"): String = "$n ${if (n == 1) one else many}"

    /**
     * Block 3. Before kick-off (S3): "Starting v Fulham", "On the bench", "Not in the squad". Live: "On since 62' ·
     * goal 71' · yellow 80'", "Started · goal 23'", "Off 70'". Full time: "90 min · 2 goals", "On 62' · 28 min",
     * "Unused substitute".
     */
    fun thisMatch(inv: Involvement, opponent: String): String {
        val m = inv.match
        if (!m.started) {
            return when (inv.role) {
                Role.Started -> "Starting v $opponent"
                Role.Sub, Role.Unused -> "On the bench v $opponent"
                Role.NotInSquad -> "Not in the squad v $opponent"
            }
        }
        val live = m.isLive
        val parts = mutableListOf<String>()
        when (inv.role) {
            Role.NotInSquad -> return "Not in the squad"
            Role.Unused -> return if (live) "On the bench" else "Unused substitute"
            Role.Started -> when {
                inv.red != null -> parts += "Sent off ${inv.red}"
                inv.offAt != null -> parts += "Off ${inv.offLabel}"
                live -> parts += "Started"
                else -> inv.minutes?.let { parts += "$it min" }
            }
            Role.Sub -> when {
                inv.red != null -> parts += "On ${inv.onLabel} · sent off ${inv.red}"
                inv.offAt != null -> parts += "On ${inv.onLabel} · off ${inv.offLabel}"
                live -> parts += "On since ${inv.onLabel}"
                else -> parts += "On ${inv.onLabel} · ${inv.minutes} min"
            }
        }
        if (inv.role == Role.Started && inv.offAt != null && !live) inv.minutes?.let { parts += "$it min" }
        if (inv.goals.isNotEmpty()) {
            parts += if (live) (if (inv.goals.size == 1) "goal " else "goals ") + inv.goals.joinToString(", ", transform = ::minute)
            else count(inv.goals.size, "goal")
        }
        if (inv.assists > 0) parts += count(inv.assists, "assist")
        if (inv.yellow != null && inv.red == null) parts += "yellow ${inv.yellow}"
        return parts.joinToString(" · ")
    }

    /** Recent matches row line: "Started · 90 min · 1 goal · 1 assist", "Sub · 28 min", "Did not play". */
    fun recent(inv: Involvement): String {
        if (!inv.played) return if (inv.role == Role.Unused) "Did not play · on the bench" else "Did not play"
        val parts = mutableListOf(if (inv.role == Role.Started) "Started" else "Sub")
        inv.minutes?.let { parts += "$it min" }
        if (inv.goals.isNotEmpty()) parts += count(inv.goals.size, "goal")
        if (inv.assists > 0) parts += count(inv.assists, "assist")
        return parts.joinToString(" · ")
    }

    /**
     * Block 6: "4 yellows · one more before Arsenal's 19th match = 1-match ban", "14 yellows · one more = 3-match
     * ban", "2 yellows"; null when there is nothing to say.
     */
    fun yellows(d: Discipline, club: String?): String? {
        if (d.yellows == 0) return null
        val base = count(d.yellows, "yellow")
        if (!d.oneFromBan || d.banLength == null) return base
        val at = d.banAt
        return if (at != null && club != null) "$base · one more before ${possessive(club)} ${ordinal(at)} match = ${d.banLength}-match ban"
        else "$base · one more = ${d.banLength}-match ban"
    }

    /** "1 red card"; null when none. */
    fun reds(d: Discipline): String? = if (d.reds == 0) null else count(d.reds, "red card")

    /**
     * How his goals went in: "1 goal, right-footed", "3 goals, all headed", "5 goals: 3 right-footed, 2 headed".
     * Null without goals or a breakdown.
     */
    fun goalsHow(goals: Int, left: Int, right: Int, headed: Int): String? {
        val kinds = listOf(right to "right-footed", left to "left-footed", headed to "headed").filter { it.first > 0 }.sortedByDescending { it.first }
        if (goals <= 0 || kinds.isEmpty()) return null
        val noun = if (goals == 1) "1 goal" else "$goals goals"
        return when {
            kinds.size == 1 && kinds[0].first == goals -> if (goals == 1) "$noun, ${kinds[0].second}" else "$noun, all ${kinds[0].second}"
            else -> "$noun: " + kinds.joinToString(", ") { (n, w) -> "$n $w" }
        }
    }

    /** "Arsenal's", "Spurs'". */
    /**
     * When FPL's news was added, for the availability banner: "updated 3 h ago" while it is fresh; from 14 days on,
     * "since 22 Oct" (a long injury is current, not stale). The Squad watch row keeps "updated n d ago".
     */
    fun newsAge(at: java.time.Instant?, now: java.time.Instant, zone: java.time.ZoneId = com.plbox.app.ui.Format.zone()): String? {
        at ?: return null
        if (java.time.Duration.between(at, now).toDays() < 14) return com.plbox.app.data.MatchCentre.updatedText(at, now)
        return "since " + com.plbox.app.data.MatchCentre.dayMonth(at.atZone(zone).toLocalDate())
    }

    fun possessive(name: String): String = if (name.endsWith("s")) "$name'" else "$name's"

    private fun ordinal(n: Int): String {
        val suffix = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
        return "$n$suffix"
    }

    /** Season span: "2019–2023", "2024–" while current, "2021" for a spell inside one year. */
    fun span(from: Int?, to: Int?, current: Boolean): String? = when {
        from == null -> to?.toString()
        current -> "$from–"
        to == null || to == from -> "$from"
        else -> "$from–$to"
    }
}
