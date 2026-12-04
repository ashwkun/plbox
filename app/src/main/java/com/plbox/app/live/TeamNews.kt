package com.plbox.app.live

import com.plbox.app.model.Club
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/**
 * The team-news digest (content.md 6.3): the main club's FPL statuses or news that changed since the last digest,
 * at most one a day — 18:00 local on a day without a match for the club, kick-off − 3 h on match day — suppressed
 * from kick-off − 75 min until full time. Pure; [TeamNewsWorker] runs it.
 */
object TeamNews {
    /** What the last digest saw for one player. */
    data class Seen(val status: String, val chance: Int?, val news: String) {
        fun key() = "$status|${chance ?: ""}|$news"

        companion object {
            fun of(n: FplNote) = Seen(n.status, n.chance, n.news.trim())
            fun parse(key: String): Seen? = key.split('|', limit = 3).takeIf { it.size == 3 }?.let { (s, c, n) -> Seen(s, c.toIntOrNull(), n) }
        }
    }

    private val DIGEST_TIME: LocalTime = LocalTime.of(18, 0)
    private val MATCH_DAY_LEAD: Duration = Duration.ofHours(3)
    private val QUIET_FROM: Duration = Duration.ofMinutes(75)

    /** FPL statuses that are team news; `u` (left the club, on loan) is not. */
    private fun absent(status: String) = status == "i" || status == "s" || status == "d" || status == "n"

    /**
     * The digest's lines for [clubId], in the S1 order: back in contention, then out, suspended, doubtful. Only
     * players whose status or news changed since [prev]; with no [prev] at all (the first run) nothing: that run
     * only records the baseline.
     */
    fun lines(prev: Map<String, Seen>?, now: Map<String, FplNote>, clubId: String): List<String> {
        if (prev == null) return emptyList()
        val club = now.values.filter { it.clubId == clubId }
        val back = mutableListOf<String>()
        val out = mutableListOf<String>()
        val banned = mutableListOf<String>()
        val doubtful = mutableListOf<String>()
        for (p in club) {
            val before = prev[p.playerId]
            val seen = Seen.of(p)
            if (before == seen) continue
            when {
                p.status == "a" && before != null && absent(before.status) -> back += "${p.name} back in contention"
                p.status == "i" || p.status == "n" -> out += "${p.name} out" + detail(p.news)?.let { " ($it)" }.orEmpty()
                p.status == "s" -> banned += suspended(p)
                p.status == "d" -> doubtful += "${p.name} doubtful" + listOfNotNull(detail(p.news), p.chance?.let { "$it%" })
                    .joinToString(", ").takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()
            }
        }
        return back + out + banned + doubtful
    }

    /** "Ankle injury - Unknown return date" → "ankle, return unknown"; "Hip injury - Expected back 12 Dec" → "hip, back 12 Dec". */
    fun detail(news: String): String? {
        val parts = news.split(" - ").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val what = parts[0].removeSuffix(".").replace(Regex(" injury$", RegexOption.IGNORE_CASE), "").lowercase()
            .takeUnless { it == "unspecified" || it.contains("chance of playing") }
        val whenBack = parts.getOrNull(1)?.let { s ->
            when {
                s.startsWith("Unknown return", ignoreCase = true) -> "return unknown"
                s.startsWith("Expected back", ignoreCase = true) -> "back " + s.substringAfter("back").trim()
                else -> null
            }
        }
        return listOfNotNull(what, whenBack).joinToString(", ").ifEmpty { null }
    }

    /** "van de Ven suspended until 13 Dec" from FPL's "Suspended until 13 Dec", else "van de Ven suspended". */
    private fun suspended(p: FplNote): String {
        val until = Regex("until (\\d{1,2} \\w{3})", RegexOption.IGNORE_CASE).find(p.news)?.groupValues?.get(1)
        return "${p.name} suspended" + (until?.let { " until $it" } ?: "")
    }

    /**
     * The next digest time after [now]: for each of the next eight local days, kick-off − 3 h when the club plays
     * that day ([matches]: the club's matches, postponed ones ignored), else 18:00.
     */
    fun nextSlot(now: Instant, zone: ZoneId, matches: List<Match>): Instant? {
        val playing = matches.filter { it.state != MatchState.Postponed && !it.abandoned && !it.tbc }
        val today = now.atZone(zone).toLocalDate()
        for (d in 0L..7L) {
            val day = today.plusDays(d)
            val match = playing.firstOrNull { it.kickoff.atZone(zone).toLocalDate() == day }
            val slot = match?.kickoff?.minus(MATCH_DAY_LEAD) ?: day.atTime(DIGEST_TIME).atZone(zone).toInstant()
            if (slot.isAfter(now)) return slot
        }
        return null
    }

    /** True from kick-off − 75 min until full time of any of [matches]. */
    fun quiet(now: Instant, matches: List<Match>): Boolean = matches.any { m ->
        m.isLive || m.state == MatchState.Scheduled && !now.isBefore(m.kickoff.minus(QUIET_FROM)) && now.isBefore(m.kickoff.plus(Duration.ofHours(3)))
    }

    /** The digest notification: "Spurs team news" / "Tel back in contention · Mudryk out (ankle, return unknown)". */
    fun spec(club: Club, lines: List<String>, next: Match?, now: Instant): AlertSpec {
        val soon = next != null && Duration.between(now, next.kickoff) <= Duration.ofDays(7)
        return AlertSpec(
            tag = "tn:${club.id}",
            channel = Channels.NEWS,
            title = "${AlertCopy.name(club)} team news",
            text = lines.joinToString(" · "),
            lines = if (lines.size > 1) lines else emptyList(),
            link = if (soon) "plbox://match/${next!!.id}?section=preview" else "plbox://club/${club.id}",
            icon = LargeIcon(club.id),
            colourClub = club.id,
            silent = true,
            group = null,
        )
    }
}
