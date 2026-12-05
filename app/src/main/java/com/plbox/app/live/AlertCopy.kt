package com.plbox.app.live

import com.plbox.app.model.Club
import com.plbox.app.model.EventKind
import com.plbox.app.model.Half
import com.plbox.app.model.Lineup
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.PersonName
import com.plbox.app.model.minuteLabel
import com.plbox.app.ui.Format
import java.time.Instant
import java.time.ZoneId

/**
 * Every word a notification says (content.md 6.2, 6.3 and the A.6 templates), as pure functions so each one is
 * unit-tested. Short names only ("Spurs", "Palace"), scores home–away with an en dash, minutes "67'" and "90+4'",
 * no exclamation marks. A template is capitalised only when it starts a line.
 */
object AlertCopy {
    const val MUTE = "Mute until full time"
    const val UNPIN = "Unpin"
    const val SEE_LINEUPS = "See line-ups"
    const val WATCH_HIGHLIGHTS = "Watch highlights"
    private const val DASH = Format.DASH
    private const val SEP = " · "

    // ---- Names and scores ------------------------------------------------------------------

    fun name(c: Club): String = c.shortName

    /** "Spurs v Fulham". */
    fun fixture(m: Match): String = "${name(m.home.club)} v ${name(m.away.club)}"

    /** "Spurs 1–1 Fulham", home–away; [home]/[away] override the match's score (a goal's own score line). */
    fun scoreLine(m: Match, home: Int = m.home.score ?: 0, away: Int = m.away.score ?: 0): String =
        "${name(m.home.club)} $home$DASH$away ${name(m.away.club)}"

    /** "1–1". */
    fun score(home: Int, away: Int) = "$home$DASH$away"

    /** "ARS 1–0 CHE 64'" / "LIV 0–0 MCI HT": another live match in a Live Update's subText. */
    fun compact(m: Match): String {
        val clock = m.clockLabel?.let { " $it" }.orEmpty()
        return "${m.home.club.abbr} ${score(m.home.score ?: 0, m.away.score ?: 0)} ${m.away.club.abbr}$clock"
    }

    fun minute(e: MatchEvent): String = minuteLabel(e.half, e.minute)

    /**
     * A player as copy names him: "Marmoush", "van de Ven", "Bruno Fernandes". A two-word known name whose second
     * word starts the legal surname reads as that word ("Rodrigo Muniz", surname "Muniz Carvalho" → "Muniz";
     * "Omar Marmoush" → "Marmoush"); one that doesn't stays whole ("Bruno Fernandes", surname "Borges Fernandes").
     */
    fun player(n: PersonName?): String? {
        if (n == null) return null
        val words = n.display.trim().split(' ').filter { it.isNotEmpty() }
        val surname = n.last.trim().split(' ').firstOrNull()
        if (words.size == 2 && surname != null && words[1].equals(surname, ignoreCase = true)) return words[1]
        return n.surname.takeIf { it.isNotBlank() }
    }

    // ---- Goals -----------------------------------------------------------------------------

    /** content.md 6.3: "late" = second half, minute 85 or later, stoppage included. */
    fun isLate(half: Half, minute: Int) = half == Half.Second && minute >= 85

    /**
     * The goal phrase from the scoring side's view: [before] and [after] are (scorer's goals, opponent's goals).
     * Level → ahead "Spurs lead" / "Spurs go ahead late"; behind by 1 → level "Fulham equalise" (+ " late");
     * ahead → further ahead "Spurs extend the lead"; still behind "Fulham pull one back".
     */
    fun phrase(scorer: String, before: Pair<Int, Int>, after: Pair<Int, Int>, late: Boolean): String {
        val was = before.first - before.second
        val now = after.first - after.second
        return when {
            was == 0 && now > 0 -> if (late) "$scorer go ahead late" else "$scorer lead"
            now == 0 -> if (late) "$scorer equalise late" else "$scorer equalise"
            was > 0 -> "$scorer extend the lead"
            else -> "$scorer pull one back"
        }
    }

    /**
     * The goal line: "Spurs lead · Marmoush 23' · assist Gallagher", "· Marmoush 23' (pen)",
     * "· own goal, Bassey 34'", or "· 23' · scorer to follow" before EVENTS names him.
     */
    fun goalText(phrase: String, kind: EventKind?, scorer: PersonName?, minute: String, assist: PersonName? = null): String {
        val who = player(scorer)
        val tail = when {
            who == null -> "$minute · scorer to follow"
            kind == EventKind.OwnGoal -> "own goal, $who $minute"
            kind == EventKind.PenaltyGoal -> "$who $minute (pen)"
            player(assist) != null -> "$who $minute · assist ${player(assist)}"
            else -> "$who $minute"
        }
        return phrase + SEP + tail
    }

    /** "Goal ruled out · Marmoush 23'" (+ " · VAR"); without a name "Goal ruled out · 23'". */
    fun ruledOut(scorer: PersonName?, minute: String, var_: Boolean): String =
        "Goal ruled out · " + (player(scorer)?.let { "$it $minute" } ?: minute) + if (var_) " · VAR" else ""

    /** The group summary's combined line for several goals in one poll: "Spurs 2–1 Fulham · 2 goals". */
    fun goals(scoreLine: String, n: Int) = "$scoreLine · $n goals"

    // ---- Penalties and cards ---------------------------------------------------------------

    fun penaltyAwarded(club: String, wonBy: String?, minute: String) =
        "Penalty to $club" + (wonBy?.let { " · won by $it" }.orEmpty()) + " · $minute"

    fun penaltySaved(keeper: String?, taker: String?, minute: String) = when {
        keeper != null && taker != null -> "Penalty saved · $keeper denies $taker · $minute"
        taker != null -> "Penalty saved · $taker · $minute"
        else -> "Penalty saved · $minute"
    }

    fun penaltyMissed(taker: String?, minute: String) = "Penalty missed · " + (taker?.let { "$it · " }.orEmpty()) + minute

    fun penaltyOverturned(minute: String) = "Penalty overturned · VAR · $minute"

    /**
     * "Red card · Fulham down to 10 · 58'", then once EVENTS names him "Red card · Fulham down to 10 · Bassey 58'
     * (second yellow)". [reds] is the side's red-card count after this one.
     */
    fun redCard(club: String, reds: Int, minute: String, player: PersonName? = null, secondYellow: Boolean = false): String {
        val who = player(player)?.let { "$it $minute" + if (secondYellow) " (second yellow)" else "" } ?: minute
        return "Red card · $club down to ${11 - reds} · $who"
    }

    /** "Red card: Bassey (Fulham) 58'" — the club named, so a reader knows which side is down a man. */
    fun redLine(player: PersonName?, minute: String, club: String) = "Red card: " + (player(player)?.let { "$it ($club) $minute" } ?: "$club $minute")

    /** "Off injured: Odobert 34'". */
    fun offInjured(player: PersonName?, minute: String) = "Off injured: " + (player(player)?.let { "$it $minute" } ?: minute)

    // ---- Kick-off, half-time, full time ----------------------------------------------------

    fun kickoffTitle(m: Match) = "Kick-off · ${fixture(m)}"

    /** "Tottenham Hotspur Stadium · Ref Paul Tierney" (the ground without its town). */
    fun kickoffText(venue: String?, referee: String?): String =
        listOfNotNull(Format.ground(venue), referee?.takeIf { it.isNotBlank() }?.let { "Ref $it" })
            .joinToString(SEP).ifEmpty { "Under way" }

    fun halfTimeTitle(m: Match) = "Half-time · ${scoreLine(m)}"

    /** "Spurs: Marmoush 23', 67'"; own goals read "(og)", penalties "(pen)". */
    fun scorers(club: String, goals: List<MatchEvent>): String = "$club: " + scorerList(goals)

    /** "Marmoush 23', 67' · Gallagher 80'" grouped by scorer, in the order they first scored. */
    fun scorerList(goals: List<MatchEvent>): String =
        goals.groupBy { it.playerId ?: it.key }.values.joinToString(", ") { gs ->
            val who = player(gs.first().player) ?: "Goal"
            who + " " + gs.joinToString(", ") { g ->
                minute(g) + when (g.kind) {
                    EventKind.PenaltyGoal -> " (pen)"
                    EventKind.OwnGoal -> " (og)"
                    else -> ""
                }
            }
        }

    /**
     * "Spurs: Gallagher 38' · Fulham: Iwobi 5' · xG 0.81–0.64 · on target 3–2" (+ " · Fulham down to 10").
     * Without goals "No goals", then the stats when they arrived.
     */
    fun halfTimeText(m: Match, goals: List<MatchEvent>, xg: Pair<Double, Double>?, onTarget: Pair<Int, Int>?): String {
        val parts = mutableListOf<String>()
        for (side in listOf(m.home, m.away)) {
            val gs = goals.filter { it.clubId == side.club.id }
            if (gs.isNotEmpty()) parts += scorers(name(side.club), gs)
        }
        if (parts.isEmpty()) parts += "No goals"
        xg?.let { parts += "xG ${"%.2f".format(java.util.Locale.UK, it.first)}$DASH${"%.2f".format(java.util.Locale.UK, it.second)}" }
        onTarget?.let { parts += "on target ${it.first}$DASH${it.second}" }
        for (side in listOf(m.home, m.away)) if (side.redCards > 0) parts += "${name(side.club)} down to ${11 - side.redCards}"
        return parts.joinToString(SEP)
    }

    fun fullTimeTitle(m: Match) = "Full time · ${scoreLine(m)}"

    /** The result word: "Win", "Draw", "Defeat". */
    fun resultWord(m: Match, clubId: String): String {
        val mine = m.sideOf(clubId)?.score ?: 0
        val theirs = m.opponentOf(clubId).score ?: 0
        return when {
            mine > theirs -> "Win"
            mine < theirs -> "Defeat"
            else -> "Draw"
        }
    }

    /** "▲2", "▼1", or "" when unchanged. */
    fun arrow(position: Int, baseline: Int): String = when {
        position < baseline -> "▲${baseline - position}"
        position > baseline -> "▼${position - baseline}"
        else -> ""
    }

    /**
     * TableImpact (A.2, A.6): "Up to 7th ▲4", "Down to 12th ▼1", "Stay 11th" (+ " · 21 pts", + " · as it stands").
     * Lower-case when it doesn't start the line ("Win · up to 7th ▲4").
     */
    fun tableImpact(position: Int, baseline: Int, points: Int? = null, asItStands: Boolean = false, capital: Boolean = true): String {
        val core = when {
            position < baseline -> "up to ${Format.ordinal(position)} ${arrow(position, baseline)}"
            position > baseline -> "down to ${Format.ordinal(position)} ${arrow(position, baseline)}"
            else -> "stay ${Format.ordinal(position)}"
        }
        val text = core + (points?.let { " · $it pts" }.orEmpty()) + if (asItStands) " · as it stands" else ""
        return if (capital) text.replaceFirstChar { it.uppercase() } else text
    }

    /** FT text for a followed club: "Win · up to 7th ▲4" (+ " · as it stands"); without a table, the word alone. */
    fun fullTimeFollowed(m: Match, clubId: String, impact: TableImpact?): String =
        resultWord(m, clubId) + (impact?.let { SEP + tableImpact(it.position, it.baseline, asItStands = it.provisional, capital = false) }.orEmpty())

    /** FT text for a belled match: the scorers, home then away: "Saka 23', Havertz 70' · Palmer 51' (pen)". */
    fun fullTimeBelled(m: Match, goals: List<MatchEvent>): String {
        val sides = listOf(m.home, m.away).map { s -> goals.filter { it.clubId == s.club.id } }.filter { it.isNotEmpty() }
        return if (sides.isEmpty()) "No goals" else sides.joinToString(SEP) { scorerList(it) }
    }

    /** "As it stands: Spurs 9th ▲2" (notifications add the club; shown only when it differs from Baseline). */
    fun asItStands(club: String, position: Int, baseline: Int) =
        "As it stands: $club ${Format.ordinal(position)} ${arrow(position, baseline)}".trimEnd()

    /** "Next · Sun 6 Dec · 16:30 · Arsenal (H)". */
    fun nextLine(next: Match, clubId: String, zone: ZoneId): String {
        val opp = next.opponentOf(clubId).club
        val time = if (next.tbc) "" else SEP + Format.time(next.kickoff, zone)
        return "Next · ${Format.shortDate(next.kickoff, zone)}$time · ${name(opp)} (${if (next.isHome(clubId)) "H" else "A"})"
    }

    // ---- Bans ------------------------------------------------------------------------------

    private val counts = mapOf(1 to "one", 2 to "two", 3 to "three")

    /** The ban alert's title: "van de Ven will miss Arsenal" / "… will miss the next two PL matches". */
    fun banTitle(player: String, matches: Int, nextOpponent: String?): String =
        if (matches == 1 && nextOpponent != null) "$player will miss $nextOpponent"
        else "$player will miss the next ${if (matches == 1) "PL match" else "${counts[matches] ?: matches} PL matches"}"

    /** "5th Premier League booking · one-match ban · 71'". */
    fun banText(bookings: Int, matches: Int, minute: String): String =
        "${Format.ordinal(bookings)} Premier League booking · ${counts[matches] ?: matches}-match ban · $minute"

    /** "Ban: van de Ven misses Arsenal · 5th booking" (A.6). */
    fun banLine(player: String, matches: Int, nextOpponent: String?, bookings: Int): String {
        val what = if (matches == 1 && nextOpponent != null) "misses $nextOpponent" else "misses the next ${counts[matches] ?: matches} PL matches"
        return "Ban: $player $what · ${Format.ordinal(bookings)} booking"
    }

    /**
     * A red card's ban (A.2 Derived suspension): second yellow → "Ban: Bassey misses the next match · second
     * yellow"; "Violent Conduct" / "Serious Foul" → "Ban: Disasi · straight red (serious foul play) · usually 3
     * matches"; anything else → "Ban: X · sent off · ban to be confirmed". Never names the opponent.
     */
    fun redBanLine(player: String, type: String?, reason: String?): String {
        val r = reason.orEmpty().lowercase()
        return when {
            type.equals("Y2C", true) || r.contains("y2c") || r.contains("second yellow") -> "Ban: $player misses the next match · second yellow"
            r.contains("violent") -> "Ban: $player · straight red (violent conduct) · usually 3 matches"
            r.contains("serious foul") -> "Ban: $player · straight red (serious foul play) · usually 3 matches"
            else -> "Ban: $player · sent off · ban to be confirmed"
        }
    }

    // ---- Line-ups --------------------------------------------------------------------------

    /** "Spurs XI · 2 changes" / "Spurs XI · unchanged" / "Spurs XI" (no LastXI). */
    fun lineupsTitle(club: String, changes: Int?): String = when (changes) {
        null -> "$club XI"
        0 -> "$club XI · unchanged"
        1 -> "$club XI · 1 change"
        else -> "$club XI · $changes changes"
    }

    /** "4-3-1-2" from "4312" or "4-3-1-2". */
    fun formation(f: String?): String? = f?.trim()?.takeIf { it.isNotEmpty() }?.let { s ->
        if (s.contains('-')) s else s.toCharArray().joinToString("-")
    }

    /**
     * "4-3-1-2: Kinsky; Porro, van Hecke, van de Ven (c), Udogie; …": goalkeeper first, line by line, each line
     * read the way team sheets list it, right to left (right-back first).
     */
    fun formationLine(l: Lineup): String {
        val lines = l.lines.joinToString("; ") { line ->
            line.reversed().joinToString(", ") { p -> (player(p.ref.name) ?: p.ref.name.display) + if (p.captain) " (c)" else "" }
        }
        return formation(l.formation)?.let { "$it: $lines" } ?: lines
    }

    /** XIChanges (A.2) worded: "In: Gray, Williams-Barnett · Out: Kudus (bench), Odobert (injured)". */
    fun changesText(ins: List<String>, outs: List<Pair<String, String>>): String = when {
        ins.isEmpty() && outs.isEmpty() -> "Same XI as last time"
        else -> listOfNotNull(
            ins.takeIf { it.isNotEmpty() }?.let { "In: " + it.joinToString(", ") },
            outs.takeIf { it.isNotEmpty() }?.let { o -> "Out: " + o.joinToString(", ") { (n, why) -> "$n ($why)" } },
        ).joinToString(SEP)
    }

    /** The opponent's XI appended to the BigText: "Fulham 4-2-3-1 · 1 change: Iwobi in". */
    fun opponentXi(club: String, formation: String?, ins: List<String>?): String {
        val head = listOfNotNull(club, formation(formation)).joinToString(" ")
        return when {
            ins == null -> head
            ins.isEmpty() -> "$head · unchanged"
            ins.size == 1 -> "$head · 1 change: ${ins[0]} in"
            else -> "$head · ${ins.size} changes: ${ins.joinToString(", ")} in"
        }
    }

    fun notInSquad(names: List<String>) = "Not in squad: " + names.joinToString(", ")

    // ---- Fixture changes -------------------------------------------------------------------

    /** "Sun 6 Dec · 16:30" (the time dropped while TBC). */
    fun when_(at: Instant, tbc: Boolean, zone: ZoneId) = Format.shortDate(at, zone) + if (tbc) "" else SEP + Format.time(at, zone)

    fun kickoffMovedTitle(m: Match) = "Kick-off moved · ${fixture(m)}"

    /** "Now Mon 14 Dec · 20:00 (was Sat 12 Dec · 15:00)". */
    fun kickoffMovedText(now: Instant, was: Instant, zone: ZoneId) = "Now ${when_(now, false, zone)} (was ${when_(was, false, zone)})"

    fun timeConfirmedTitle(m: Match) = "Time confirmed · ${fixture(m)}"

    /** "3 Spurs fixtures confirmed". */
    fun timeConfirmedBatch(club: String, n: Int) = "$n $club fixtures confirmed"

    fun postponedTitle(m: Match) = "Postponed · ${fixture(m)}"

    /** "Was Thu 3 Dec · 20:00 · new date to be confirmed" / "… · now listed for Wed 13 Jan · 19:30". */
    fun postponedText(was: Instant, now: Instant?, zone: ZoneId) =
        "Was ${when_(was, false, zone)} · " + (now?.let { "now listed for ${when_(it, false, zone)}" } ?: "new date to be confirmed")

    fun rearrangedTitle(m: Match) = "Rearranged · ${fixture(m)}"

    fun replayTitle(m: Match) = "Replay · ${fixture(m)}"

    fun abandonedTitle(m: Match) = "Abandoned · ${scoreLine(m)}"

    /** "Abandoned after 67' · awaiting a decision". */
    fun abandonedText(minute: String?) = "Abandoned" + (minute?.let { " after $it" }.orEmpty()) + " · awaiting a decision"

    fun resultStandsTitle(m: Match) = "Result stands · ${scoreLine(m)}"

    // ---- News channel ----------------------------------------------------------------------

    fun highlightsTitle(m: Match) = "Highlights · ${scoreLine(m)}"

    const val HIGHLIGHTS_TEXT = "Tap to watch"
    const val HIGHLIGHTS_READY = " · Highlights ready"

    fun teamNewsTitle(club: String) = "$club team news"

    fun awardTitle(kind: String, person: String) = "$kind · $person"

    /** "Spurs · November". */
    fun awardText(club: String, month: String) = "$club · $month"

    // ---- Groups ----------------------------------------------------------------------------

    /** The group summary: "Spurs 2–1 Fulham · 78'" (HT/FT while those hold). */
    fun groupSummary(m: Match): String = scoreLine(m) + (m.clockLabel?.let { " · $it" }.orEmpty())
}
