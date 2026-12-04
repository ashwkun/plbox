package com.plbox.app.ui.today

import com.plbox.app.data.Fpl
import com.plbox.app.data.FplBoot
import com.plbox.app.data.FplFixture
import com.plbox.app.data.FplPlayer
import com.plbox.app.data.TaggedItem
import com.plbox.app.data.TeamNewsOrder
import com.plbox.app.data.isDeparture
import com.plbox.app.model.Commentary
import com.plbox.app.model.EventKind
import com.plbox.app.model.Half
import com.plbox.app.model.Lineup
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.MatchPeriod
import com.plbox.app.model.PersonName
import java.time.Duration
import java.time.Instant

/**
 * Today's facts (content.md Appendix A.3–A.6): CONTENT classes, the Now line, team news and BanWatch from FPL,
 * XI changes, top performers and scorer lines. Pure: every input is passed in.
 */
internal object TodayFacts {

    // ---- CONTENT classes (A.3) -------------------------------------------------------------------

    enum class Kind { LiveBlog, Highlights, TeamNews, Postponement, Preview, Report, Reaction, Club, Shell }

    /** The match's "Report" item: created as an empty shell days before kick-off, filled in place after FT. */
    private fun isReportItem(t: TaggedItem, m: Match) =
        m.id in t.item.matchIds && t.item.matchIds.size <= 2 && (t.tagged("Match Report") || t.item.title.trim().equals("Report", ignoreCase = true))

    fun isLiveBlog(t: TaggedItem) = t.item.title.startsWith("LIVE") || t.link?.trimEnd('/')?.endsWith("/blog") == true

    fun isHighlights(t: TaggedItem) = t.tagged("Highlights") || t.tagged("label:Match highlights")

    fun isTeamNews(t: TaggedItem) =
        t.tagged("ClubTeamNews") || t.tagged("franchise:injury-news") || t.item.title.contains("team news", ignoreCase = true)

    /** References [m], at most 2 match references, published 7 days before to 2 days after kick-off. */
    fun matchSpecific(t: TaggedItem, m: Match): Boolean =
        m.id in t.item.matchIds && t.item.matchIds.size <= 2 &&
            !t.item.published.isBefore(m.kickoff.minus(Duration.ofDays(7))) && !t.item.published.isAfter(m.kickoff.plus(Duration.ofDays(2)))

    fun classify(t: TaggedItem, m: Match?, ftAt: Instant?): Kind {
        if (isLiveBlog(t)) return Kind.LiveBlog
        if (m == null) return if (isTeamNews(t)) Kind.TeamNews else Kind.Club
        if (isHighlights(t) && m.id in t.item.matchIds) return Kind.Highlights
        // Dated when the shell was made (25 Nov for a 3 Dec match), so it is judged before the date window:
        // the Report once FT has passed and it has text, otherwise a shell that is never shown.
        if (isReportItem(t, m)) return if (m.isFinished && (t.hasBody || t.item.summary != null)) Kind.Report else Kind.Shell
        if (!matchSpecific(t, m)) return Kind.Club
        val title = t.item.title.lowercase()
        if (isTeamNews(t)) return Kind.TeamNews
        if ("postpon" in title && listOf("not be postponed", "new date", "rearranged", "return after").none { it in title }) return Kind.Postponement
        val report = t.tagged("Match Report") || "report" in title
        if (report && m.isFinished && (t.hasBody || t.item.summary != null)) return Kind.Report
        if (t.item.published.isBefore(m.kickoff)) return Kind.Preview
        if (ftAt != null && !t.item.published.isBefore(ftAt)) return Kind.Reaction
        return if (m.isFinished) Kind.Reaction else Kind.Preview
    }

    /**
     * N (§3.2): the club feed with this match's ranked items first, then the club's other items newest first.
     * [first] is the class order that leads in this state (S1: team news; S8: report, reaction; S9: postponement).
     */
    fun clubNews(items: List<TaggedItem>, m: Match?, ftAt: Instant?, first: List<Kind>, count: Int): List<TaggedItem> {
        val usable = items.filter { val k = classify(it, m, ftAt); k != Kind.LiveBlog && k != Kind.Highlights && k != Kind.Shell }
            .distinctBy { it.item.id }
        val lead = first.flatMap { k -> usable.filter { classify(it, m, ftAt) == k }.sortedByDescending { it.item.published } }
        val rest = usable.filter { it !in lead }.sortedByDescending { it.item.published }
        return (lead + rest).take(count)
    }

    /** M (§3.2): match-specific items only, at most 2, in [order]. */
    fun matchReading(items: List<TaggedItem>, m: Match, ftAt: Instant?, order: List<Kind>): List<TaggedItem> =
        order.flatMap { k ->
            items.filter { val c = classify(it, m, ftAt); c == k && (c == Kind.Report || matchSpecific(it, m)) }.sortedByDescending { it.item.published }
        }
            .distinctBy { it.item.id }.take(2)

    /** Highlights per match id from the league-wide feed (and match feeds), newest first. */
    fun highlights(items: List<TaggedItem>): Map<String, TaggedItem> =
        items.filter { isHighlights(it) }.sortedByDescending { it.item.published }
            .flatMap { t -> t.item.matchIds.take(2).map { it to t } }.distinctBy { it.first }.toMap()

    // ---- Scorers ---------------------------------------------------------------------------------

    /** "Marmoush 23', 67' (pen)" for one side's goals; "(og)" for own goals credited to this side. */
    fun scorers(events: List<MatchEvent>, clubId: String): String? =
        scorerEntries(events, clubId).joinToString(", ").ifEmpty { null }

    /** One entry per scorer and goal kind, in order of first goal: "Marmoush 23', 67'", "Bassey 45+2' (og)". */
    fun scorerEntries(events: List<MatchEvent>, clubId: String): List<String> {
        val goals = events.filter { it.isGoal && it.clubId == clubId }.sortedWith(compareBy({ it.half }, { it.minute }))
        return goals.groupBy { it.playerId to it.kind }.entries
            .sortedBy { e -> e.value.minOf { it.half.ordinal * 1000 + it.minute } }
            .map { (key, gs) ->
                val name = gs.first().player?.brief ?: "Goal"
                val mins = gs.joinToString(", ") { it.label }
                name + " " + mins + when (key.second) { EventKind.PenaltyGoal -> " (pen)"; EventKind.OwnGoal -> " (og)"; else -> "" }
            }
    }

    /**
     * The longest prefix of [entries] that fits, as one line (A10): goals comma-joined, a red after " · ", and
     * " +n" for the rest, so a name is never cut. [fits] measures a candidate line.
     */
    fun fitEntries(entries: List<String>, fits: (String) -> Boolean): String {
        fun line(k: Int): String = buildString {
            entries.take(k).forEachIndexed { i, e ->
                if (i > 0) append(if (e.startsWith("Red:")) " · " else ", ")
                append(e)
            }
            if (k < entries.size) append(if (k == 0) "+" else " +").append(entries.size - k)
        }
        for (k in entries.size downTo 1) {
            val l = line(k)
            if (fits(l)) return l
        }
        return entries.firstOrNull()?.let { if (entries.size == 1) it else line(1) } ?: ""
    }

    /** "Red: Bassey 58'" lines for one side. */
    fun reds(events: List<MatchEvent>, clubId: String): List<String> =
        events.filter { it.isRed && it.clubId == clubId }.map { "Red: ${it.player?.brief ?: "Player"} ${it.label}" }

    // ---- The Now line (A.5, §3.4 S4/S6) ---------------------------------------------------------------

    /** When a match minute happened on the wall clock: the period's start plus the elapsed minutes. */
    fun wallTime(half: Half, minute: Int, periods: List<MatchPeriod>, kickoff: Instant): Instant {
        val start = periods.firstOrNull { it.id == if (half == Half.First) 1 else 2 }?.start
            ?: kickoff.plus(Duration.ofMinutes(if (half == Half.First) 0 else 62))
        val offset = (minute - if (half == Half.First) 1 else 46).coerceAtLeast(0)
        return start.plus(Duration.ofMinutes(offset.toLong())).plusSeconds(30)
    }

    data class Moment(val text: String, val at: Instant)

    /** The meaning of the latest goal or red card ("Fulham lead · 21'"), with when it happened. */
    fun latestMoment(m: Match, events: List<MatchEvent>, periods: List<MatchPeriod>): Moment? {
        val key = events.filter { it.isGoal || it.isRed }.sortedWith(compareBy({ it.half }, { it.minute })).lastOrNull() ?: return null
        val at = wallTime(key.half, key.minute, periods, m.kickoff)
        val side = if (key.clubId == m.home.club.id) m.home.club else m.away.club
        if (key.isRed) {
            val reds = events.count { it.isRed && it.clubId == key.clubId && (it.half < key.half || it.half == key.half && it.minute <= key.minute) }
            return Moment("${side.shortName} down to ${11 - reds} · ${key.label}", at)
        }
        val upTo = events.filter { it.isGoal && (it.half < key.half || it.half == key.half && it.minute <= key.minute) }
        val h = upTo.count { it.clubId == m.home.club.id }
        val a = upTo.count { it.clubId == m.away.club.id }
        val ours = if (key.clubId == m.home.club.id) h else a
        val theirs = if (key.clubId == m.home.club.id) a else h
        val late = key.half == Half.Second && key.minute >= 85
        // The goal notification's own phrase (one template per fact, A.6): "Spurs extend the lead · 67'".
        val phrase = com.plbox.app.live.AlertCopy.phrase(side.shortName, ours - 1 to theirs, ours to theirs, late)
        return Moment("$phrase · ${key.label}", at)
    }

    private val nameInText = Regex("""([\p{L}][\p{L}'’.\- ]*?) \(([^)]+)\)""")

    /**
     * The short name lists use (content.md: "Kinsky; Porro, van Hecke, van de Ven (c)"): a one-word known name
     * whole ("Richarlison"), else the family name ("Marmoush" for "Omar Marmoush", "van Hecke").
     */
    fun brief(n: PersonName): String {
        val display = n.display.trim()
        return when {
            display.isNotEmpty() && ' ' !in display -> display
            n.last.isNotBlank() && (display.isEmpty() || display == "${n.first} ${n.last}".trim() || display.endsWith(n.last)) -> n.last.trim()
            display.isNotEmpty() -> surname(display)
            else -> n.last.ifBlank { n.first }
        }
    }

    /** "Jan Paul van Hecke" → "van Hecke"; "Omar Marmoush" → "Marmoush". */
    fun surname(full: String): String {
        val parts = full.trim().split(' ').filter { it.isNotBlank() }
        if (parts.size <= 1) return full.trim()
        val particle = parts.indexOfFirst { it in setOf("van", "de", "da", "dos", "der", "den", "el", "di", "le", "la", "ten") }
        return if (particle in 1 until parts.size - 1) parts.drop(particle).joinToString(" ") else parts.last()
    }

    private fun clubShort(name: String, m: Match): String = when {
        name.equals(m.home.club.name, true) || name.equals(m.home.club.shortName, true) -> m.home.club.shortName
        name.equals(m.away.club.name, true) || name.equals(m.away.club.shortName, true) -> m.away.club.shortName
        else -> name
    }

    /** "90'+7'" → "90+7'". */
    fun minute(time: String?): String? = time?.trim()?.takeIf { it.isNotEmpty() }?.replace("'+", "+")

    /** A.5 short form for one commentary entry, or null when the type is not meaningful (here). */
    fun shortForm(c: Commentary, m: Match, corners: Boolean): String? {
        val type = c.type?.lowercase()?.trim() ?: return null
        val text = c.text.trim()
        val who = nameInText.find(text)
        val player = who?.groupValues?.get(1)?.let(::surname)
        val club = who?.groupValues?.get(2)?.let { clubShort(it, m) }
        fun first() = text.substringBefore(". ").trimEnd('.').let { if (it.length > 60) it.take(59).trimEnd() + "…" else it }
        return when {
            type == "goal" || type == "own goal" || type == "penalty goal" ->
                "Goal · ${player ?: club ?: ""}${club?.let { " ($it)" }.orEmpty()}" + when (type) { "own goal" -> " (og)"; "penalty goal" -> " (pen)"; else -> "" }
            type == "penalty won" -> club?.let { "Penalty to $it" } ?: first()
            type == "penalty saved" -> "Penalty saved"
            type.startsWith("penalty miss") -> "Penalty missed"
            type == "red card" || type == "secondyellow card" -> player?.let { "$it sent off" } ?: first()
            type == "yellow card" -> player?.let { "$it booked" } ?: first()
            type == "substitution" -> Regex("""Substitution, (.+?)\. (.+?) replaces (.+?)\.""").find(text)?.let { r ->
                val injury = "injury" in text.lowercase()
                // "… replaces Wilson Odobert because of an injury." names the player before the reason.
                val off = r.groupValues[3].substringBefore(" because").trim()
                "${clubShort(r.groupValues[1], m)}: ${surname(r.groupValues[2])} on, ${surname(off)} off" + if (injury) " (injury)" else ""
            } ?: first()
            type == "post" -> player?.let { "$it hits the woodwork" } ?: first()
            type == "attempt saved" || type == "miss" || type == "attempt blocked" -> player?.let {
                val what = if ("header" in text.lowercase()) "header" else "shot"
                when (type) { "attempt saved" -> "$it $what saved"; "miss" -> "$it off target"; else -> "$it $what blocked" }
            } ?: first()
            type == "corner" -> if (!corners) null else Regex("""Corner, ([^.]+)\.""").find(text)?.let { "Corner, ${clubShort(it.groupValues[1], m)}" }
            type == "added time" -> Regex("""(\d+) minutes?""").find(text)?.let { "+${it.groupValues[1]} added" }
            type == "contentious referee decisions" || "VAR" in text -> text.substringBefore(". ").let { if (it.endsWith(".")) it else "$it." }
            type in setOf("penalty lost", "free kick won", "free kick lost", "offside", "lineup", "start delay", "end delay", "start", "end 1", "end 2", "end 14") -> null
            type.startsWith("end") || type.startsWith("start") -> null
            else -> first()
        }
    }

    /**
     * The card's Now line: the latest goal's or red card's meaning for 2 minutes after it, then the latest meaningful
     * commentary line newer than it ("41' · Marmoush shot saved"). Corners count only in Late and close.
     */
    fun nowLine(m: Match, events: List<MatchEvent>, commentary: List<Commentary>, periods: List<MatchPeriod>, now: Instant, lateClose: Boolean): String? {
        val moment = latestMoment(m, events, periods)
        if (moment != null && fresh(moment, now)) return moment.text
        val c = nowEntry(m, events, commentary, periods, now, lateClose) ?: return null
        val s = shortForm(c, m, lateClose) ?: return null
        return minute(c.time)?.let { "$it · $s" } ?: s
    }

    private fun fresh(moment: Moment, now: Instant) =
        Duration.between(moment.at, now) < Duration.ofMinutes(2) && !moment.at.isAfter(now.plusSeconds(60))

    /** The commentary entry the Now line shows, or null when it shows the latest goal or red card (or nothing). */
    fun nowEntry(m: Match, events: List<MatchEvent>, commentary: List<Commentary>, periods: List<MatchPeriod>, now: Instant, lateClose: Boolean): Commentary? {
        val moment = latestMoment(m, events, periods)
        if (moment != null && fresh(moment, now)) return null
        val after = moment?.at ?: Instant.MIN
        return commentary.filter { it.at != null && it.at.isAfter(after) && !it.at.isAfter(now) }
            .sortedByDescending { it.at }
            .firstOrNull { shortForm(it, m, lateClose) != null }
    }

    /** A commentary stamp as half and feed minute: "71'" → (Second, 71); "45'+2'" → (First, 47); "90'+3'" → (Second, 93). */
    fun minuteOf(time: String?): Pair<com.plbox.app.model.Half, Int>? {
        val r = Regex("""(\d+)'?\s*(?:\+\s*(\d+))?""").find(time ?: return null) ?: return null
        val base = r.groupValues[1].toInt()
        val extra = r.groupValues[2].toIntOrNull() ?: 0
        return (if (base <= 45) com.plbox.app.model.Half.First else com.plbox.app.model.Half.Second) to base + extra
    }

    // ---- Team news, BanWatch (A.1, A.2) ----------------------------------------------------------------

    /** FPL status filter (A.1): show i, d, s, n; u only when the news isn't a departure (Fpl.isDeparture). */
    fun absent(p: FplPlayer): Boolean = when (p.status) {
        "i", "d", "s", "n" -> !(p.status == "n" && Fpl.isDeparture(p.news))
        "u" -> p.news.isNotBlank() && !Fpl.isDeparture(p.news)
        else -> false
    }

    data class TeamNews(val out: List<FplPlayer>, val suspended: List<FplPlayer>, val doubtful: List<FplPlayer>, val oneFromBan: List<FplPlayer>)

    /** The ban threshold the club's next PL match falls under: 4 (≤ 19th), 9 (≤ 32nd), 14. */
    fun warningAt(nextMatchNumber: Int): Int = when { nextMatchNumber <= 19 -> 4; nextMatchNumber <= 32 -> 9; else -> 14 }

    /** The club's team news in the one order of [TeamNewsOrder]: Out → Suspended → Doubtful → One booking, by minutes. */
    fun teamNews(fpl: FplBoot, clubId: String, nextMatchNumber: Int): TeamNews {
        val warn = warningAt(nextMatchNumber)
        val groups = TeamNewsOrder.groups(fpl.players.filter { it.clubId == clubId }, { p ->
            when {
                absent(p) && p.status == "s" -> TeamNewsOrder.Group.Suspended
                absent(p) && p.status == "d" && (p.chance ?: 0) > 0 -> TeamNewsOrder.Group.Doubtful
                absent(p) -> TeamNewsOrder.Group.Out
                p.yellows == warn && p.status == "a" -> TeamNewsOrder.Group.OneBooking
                else -> null
            }
        }, { it.minutes }).toMap()
        return TeamNews(
            out = groups[TeamNewsOrder.Group.Out].orEmpty(),
            suspended = groups[TeamNewsOrder.Group.Suspended].orEmpty(),
            doubtful = groups[TeamNewsOrder.Group.Doubtful].orEmpty(),
            oneFromBan = groups[TeamNewsOrder.Group.OneBooking].orEmpty(),
        )
    }

    /**
     * The name Today prints for an FPL player: his PL name ([names], FPL `code` = PL id) in the [brief] form
     * ("van de Ven", never FPL's web_name "Van de Ven"); without one, FPL's second name when it ends with the web
     * name ("van de Ven"), else the web name.
     */
    fun nameOf(p: FplPlayer, names: Map<String, PersonName> = emptyMap()): String {
        names[p.plId]?.let { n -> brief(n).takeIf { it.isNotBlank() }?.let { return it } }
        val web = p.name.trim()
        val second = p.second.trim()
        if (second.length >= web.length && web.isNotEmpty() && second.endsWith(web, ignoreCase = true)) return second.substring(second.length - web.length)
        return web
    }

    private fun names(ps: List<FplPlayer>, names: Map<String, PersonName>, max: Int = 3, chance: Boolean = false): String {
        val shown = ps.take(max).joinToString(", ") { p -> nameOf(p, names) + if (chance && p.chance != null) " ${p.chance}%" else "" }
        return if (ps.size > max) "$shown +${ps.size - max}" else shown
    }

    /**
     * "Out: Sávio, Xavi, Odobert +1 · Suspended: van de Ven · Doubtful: Tel 75%" (S1 line); [ban] adds the S2 group
     * "One booking from a ban: van de Ven". Only the line's first character is ever capitalised (A.6).
     */
    fun teamNewsLine(n: TeamNews, ban: Boolean, outAndSuspendedOnly: Boolean = false, names: Map<String, PersonName> = emptyMap()): String {
        val groups = buildList {
            if (n.out.isNotEmpty()) add("Out: ${names(n.out, names)}")
            if (n.suspended.isNotEmpty()) add("Suspended: ${names(n.suspended, names)}")
            if (!outAndSuspendedOnly && n.doubtful.isNotEmpty()) add("Doubtful: ${names(n.doubtful, names, chance = true)}")
            if (ban && !outAndSuspendedOnly && n.oneFromBan.isNotEmpty()) add("One booking from a ban: ${names(n.oneFromBan, names)}")
        }
        return if (groups.isEmpty()) "No reported absences" else groups.joinToString(" · ")
    }

    /**
     * Yellow-card bans from a finished match (A.2 BanWatch): a followed player booked in [events] whose FPL count
     * has reached 5, 10 or 15 by the right match number. "Ban: van de Ven misses Arsenal · 5th booking".
     */
    fun banLines(events: List<MatchEvent>, clubId: String, fpl: FplBoot?, matchNumber: Int, next: Match?, reds: List<MatchEvent>): List<String> {
        val out = ArrayList<String>()
        reds.filter { it.clubId == clubId }.forEach { r ->
            val name = r.player?.brief ?: return@forEach
            val p = r.playerId?.let { fpl?.byPl?.get(it) }
            out += if (p?.status == "s" && p.news.isNotBlank()) "Ban: ${p.news}" else when (r.kind) {
                EventKind.SecondYellow -> "Ban: $name misses the next match · second yellow"
                else -> "Ban: $name · sent off · ban to be confirmed"
            }
        }
        if (fpl == null) return out
        val thresholds = mapOf(5 to 19, 10 to 32, 15 to 38)
        events.filter { it.kind == EventKind.YellowCard && it.clubId == clubId && it.playerId != null }.forEach { e ->
            val p = fpl.byPl[e.playerId] ?: return@forEach
            val limit = thresholds[p.yellows] ?: return@forEach
            if (matchNumber > limit) return@forEach
            val name = e.player?.brief ?: p.name
            if (p.status == "s" && p.news.isNotBlank()) out += "Ban: ${p.news}"
            else out += "Ban: $name misses ${next?.opponentOf(clubId)?.club?.shortName ?: "the next match"} · ${com.plbox.app.ui.Format.ordinal(p.yellows)} booking"
        }
        return out.distinct()
    }

    /** "van de Ven is one booking from a ban" for each player one caution short (S1 line 5). */
    fun banWarnings(n: TeamNews, names: Map<String, PersonName> = emptyMap()): List<String> =
        n.oneFromBan.map { "${nameOf(it, names)} is one booking from a ban".replaceFirstChar { c -> c.uppercaseChar() } }

    // ---- XI changes (A.2) ---------------------------------------------------------------------------------

    data class XiChanges(val ins: List<String>, val outs: List<Pair<String, String>>, val count: Int?)

    /**
     * In = this XI − LastXI; Out = LastXI − this XI with a reason (bench, injured, suspended, doubtful, not in
     * squad). Names as the Line-ups tab prints them ([PersonName.surname]: "Mateus Fernandes"). Outs lead with the
     * headline absences (A19): [headline] (the club's top scorer, the last XI's captain) first, then not in squad /
     * injured / suspended / doubtful, then bench, in LastXI order within each group.
     */
    fun xiChanges(xi: Lineup, last: Lineup?, fpl: FplBoot?, headline: Set<String> = emptySet()): XiChanges {
        if (last == null) return XiChanges(emptyList(), emptyList(), null)
        val now = xi.starters.map { it.ref.id }.toSet()
        val before = last.starters.map { it.ref.id }.toSet()
        val bench = xi.bench.map { it.ref.id }.toSet()
        val ins = xi.starters.filter { it.ref.id !in before }.map { it.ref.name.surname }
        val captain = last.starters.firstOrNull { it.captain }?.ref?.id
        val lead = headline + listOfNotNull(captain)
        val outs = last.starters.filter { it.ref.id !in now }.map { p ->
            val reason = when {
                p.ref.id in bench -> "bench"
                else -> when (fpl?.byPl?.get(p.ref.id)?.status) { "i" -> "injured"; "s" -> "suspended"; "d" -> "doubtful"; else -> "not in squad" }
            }
            Triple(p.ref.id, p.ref.name.surname, reason)
        }.sortedBy { (id, _, reason) -> if (id in lead) 0 else if (reason != "bench") 1 else 2 }
            .map { (_, name, reason) -> name to reason }
        return XiChanges(ins, outs, ins.size)
    }

    /** "Kinsky; Porro, van Hecke, van de Ven (c), Udogie; …", GK first, each line right to left as the feed lists it. */
    fun xiText(xi: Lineup): String = xi.lines.joinToString("; ") { line ->
        line.reversed().joinToString(", ") { it.ref.name.surname + if (it.captain) " (c)" else "" }
    }

    // ---- Top performer (A.2) ----------------------------------------------------------------------------

    data class Performer(val plId: String, val name: String, val reason: String, val bonus: Int?)

    fun topPerformer(fix: FplFixture, fpl: FplBoot, clubId: String, cleanSheet: Boolean): Performer? {
        val best = fix.bps.entries.filter { fpl.byFpl[it.key]?.clubId == clubId }.maxByOrNull { it.value } ?: return null
        val p = fpl.byFpl[best.key] ?: return null
        val g = fix.goals[best.key] ?: 0
        val a = fix.assists[best.key] ?: 0
        val s = fix.saves[best.key] ?: 0
        val reason = when {
            g > 0 -> if (g == 1) "1 goal" else "$g goals"
            a > 0 -> if (a == 1) "1 assist" else "$a assists"
            (fix.penaltiesSaved[best.key] ?: 0) > 0 -> "penalty saved"
            s > 0 && cleanSheet -> "$s saves, clean sheet"
            (fix.defensive[best.key] ?: 0) > 0 -> "${fix.defensive[best.key]} defensive contributions"
            else -> "${best.value} BPS"
        }
        return Performer(p.plId, p.name, reason, fix.bonus[best.key])
    }
}

/** [TodayFacts.brief]: the name Today's lists and plates use. */
internal val PersonName.brief: String get() = TodayFacts.brief(this)
