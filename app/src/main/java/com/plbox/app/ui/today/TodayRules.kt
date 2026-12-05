package com.plbox.app.ui.today

import com.plbox.app.model.Half
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.model.Result
import com.plbox.app.model.StandingRow
import com.plbox.app.ui.Format
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * The pure rules behind Today (content.md §2–3, Appendix A.2): match states, rounds, focus matches, the section
 * order, the subtitle and the table values (TableAt, Baseline, AsItStands, Stakes, Swing, TableImpact). Nothing here
 * reads the clock or the network: every function takes `now` and its data, so the replay scenes and the unit tests
 * see exactly what the screen sees.
 */
internal val LONDON: ZoneId = ZoneId.of("Europe/London")

/** A match's state (content.md §2.1). [tier] ranks several followed clubs' cards (§2.4, lower first). */
enum class Phase(val tier: Int) {
    S0(8), S1(7), S2(3), S3(2), S4(1), S5(1), S6(1), S7(4), S8(6), Postponed(5), Abandoned(5), NotPlayed(9);

    val live get() = this == S4 || this == S5 || this == S6
    val preMatch get() = this == S0 || this == S1 || this == S2 || this == S3
    val result get() = this == S7 || this == S8
    val off get() = this == Postponed || this == Abandoned || this == NotPlayed
    /** S2–S7 or S9: the main club's card stays first (§2.4). */
    val matchDay get() = this == S2 || this == S3 || live || this == S7 || this == Postponed || this == Abandoned
}

/** Which sides' line-ups have at least 11 players. */
data class XiOut(val home: Boolean, val away: Boolean) {
    val any get() = home || away
    fun of(m: Match, clubId: String?) = if (clubId == m.away.club.id) away else home
}

internal object TodayRules {

    // ---- States (§2.1–2.3) ---------------------------------------------------------------------

    val half: (Match) -> Half = { m -> m.half ?: if ((m.clockMinutes ?: 0) > 50) Half.Second else Half.First }

    /**
     * The FT moment (§2.3): the end of the last period from MOMENTUM when known, else kick-off + the clock + the
     * half-time break (about 17 minutes with stoppages).
     */
    fun fullTimeAt(m: Match, periodEnd: Instant?): Instant =
        periodEnd ?: m.kickoff.plus(Duration.ofMinutes(((m.clockMinutes ?: 95).coerceAtLeast(90) + 17).toLong()))

    fun phaseOf(m: Match, now: Instant, xi: XiOut?, ftAt: Instant?, zone: ZoneId): Phase = when {
        m.abandoned -> Phase.Abandoned
        m.state == MatchState.Live -> if (half(m) == Half.Second) Phase.S6 else Phase.S4
        m.state == MatchState.HalfTime -> Phase.S5
        m.state == MatchState.Postponed -> Phase.Postponed
        m.state == MatchState.FullTime ->
            if (Duration.between(ftAt ?: fullTimeAt(m, null), now) < Duration.ofHours(3)) Phase.S7 else Phase.S8
        !now.isBefore(m.kickoff.plus(Duration.ofHours(3))) -> Phase.NotPlayed
        xi?.any == true -> Phase.S3
        Format.date(m.kickoff, zone) == Format.date(now, zone) || Duration.between(now, m.kickoff) < Duration.ofHours(12) -> Phase.S2
        Duration.between(now, m.kickoff) <= Duration.ofDays(7) -> Phase.S1
        else -> Phase.S0
    }

    /** S4 Early: first half, clock under 10, no goal or red card yet. */
    fun early(m: Match): Boolean = m.state == MatchState.Live && half(m) == Half.First && (m.clockMinutes ?: 0) < 10 &&
        (m.home.score ?: 0) + (m.away.score ?: 0) == 0 && m.home.redCards + m.away.redCards == 0

    /** S6 Late and close: second half, 80' or later, goal difference at most 1. */
    fun lateAndClose(m: Match): Boolean = m.state == MatchState.Live && half(m) == Half.Second && (m.clockMinutes ?: 0) >= 80 &&
        kotlin.math.abs((m.home.score ?: 0) - (m.away.score ?: 0)) <= 1

    /** Kick-off due (KO..KO+5 min) and Delayed (later, still PreMatch) per §2.2; null otherwise. */
    fun kickoffStatus(m: Match, now: Instant): String? {
        if (m.state != MatchState.Scheduled || now.isBefore(m.kickoff)) return null
        val late = Duration.between(m.kickoff, now)
        return when {
            late < Duration.ofMinutes(5) -> "Kick-off due"
            late < Duration.ofMinutes(45) -> "Kick-off delayed"
            else -> "Delayed · awaiting update"
        }
    }

    /** The result hold end (§2.4 rule 3): later of 08:00 the morning after FT and the earlier of FT + 24 h and next KO − 24 h. */
    fun holdEnd(ftAt: Instant, nextKickoff: Instant?, zone: ZoneId): Instant {
        val morning = ftAt.atZone(zone).toLocalDate().plusDays(1).atTime(LocalTime.of(8, 0)).atZone(zone).toInstant()
        val dayAfter = ftAt.plus(Duration.ofHours(24))
        val beforeNext = nextKickoff?.minus(Duration.ofHours(24))
        val earlier = if (beforeNext != null && beforeNext.isBefore(dayAfter)) beforeNext else dayAfter
        return if (morning.isAfter(earlier)) morning else earlier
    }

    // ---- Rounds (A.2) ----------------------------------------------------------------------------

    /** A round: [matchweek], its London dates (after [from], up to and including [to]) and the matches in them. */
    data class Round(val matchweek: Int, val from: LocalDate, val to: LocalDate, val matches: List<Match>) {
        fun contains(d: LocalDate) = d.isAfter(from) && !d.isAfter(to)
        val unplayed get() = matches.any { !it.isFinished && it.state != MatchState.Postponed && !it.abandoned }
    }

    fun rounds(all: List<Match>): List<Round> {
        val ends = all.groupBy { it.matchweek }.mapNotNull { (mw, ms) ->
            val sorted = ms.map { it.kickoff }.sorted()
            if (sorted.isEmpty()) return@mapNotNull null
            val median = sorted[sorted.size / 2]
            val core = sorted.filter { Duration.between(it, median).abs() <= Duration.ofDays(3) }
            mw to Format.date(core.max(), LONDON)
        }.sortedBy { it.second }
        val byDate = all.groupBy { Format.date(it.kickoff, LONDON) }
        var prev = LocalDate.MIN
        return ends.map { (mw, end) ->
            val from = prev
            prev = if (end.isAfter(prev)) end else prev
            val ms = byDate.filterKeys { it.isAfter(from) && !it.isAfter(end) }.values.flatten().sortedBy { it.kickoff }
            Round(mw, from, end, ms)
        }
    }

    /** The round containing [date], else the next round with unplayed matches. */
    fun roundFor(rounds: List<Round>, date: LocalDate): Round? =
        rounds.firstOrNull { it.contains(date) } ?: rounds.firstOrNull { it.from >= date || it.to >= date }

    fun nextRound(rounds: List<Round>, date: LocalDate): Round? =
        rounds.firstOrNull { it.unplayed && it.to >= date }

    // ---- League day window (§3.3, §2.3) -----------------------------------------------------------

    /** The window's London date: today's, or yesterday's until 06:00 when yesterday had matches. */
    fun windowDate(all: List<Match>, now: Instant): LocalDate {
        val local = now.atZone(LONDON)
        val today = local.toLocalDate()
        if (local.toLocalTime().isBefore(LocalTime.of(6, 0))) {
            val y = today.minusDays(1)
            if (all.any { Format.date(it.kickoff, LONDON) == y }) return y
        }
        return today
    }

    /**
     * Inside the league-day window: from 2 h before the first kick-off of today's London date until that date's last
     * match has finished, and while [liveRows] (L still has rows).
     */
    fun windowOpen(all: List<Match>, now: Instant, liveRows: Boolean): Boolean {
        if (liveRows) return true
        val date = windowDate(all, now)
        val day = all.filter { Format.date(it.kickoff, LONDON) == date && it.state != MatchState.Postponed }
        if (day.isEmpty()) return false
        val first = day.minOf { it.kickoff }
        return !now.isBefore(first.minus(Duration.ofHours(2))) && day.any { !it.isFinished && !it.abandoned }
    }

    // ---- Tables (A.2) --------------------------------------------------------------------------

    /** One club's line in a derived table. */
    data class Line(val clubId: String, val played: Int, val points: Int, val gf: Int, val ga: Int, val position: Int = 0) {
        val gd get() = gf - ga
    }

    /** Which finished matches STANDINGS already counts, per club (the oldest `played` of its finished matches). */
    private fun counted(rows: List<StandingRow>, all: List<Match>): Set<Pair<String, String>> {
        val out = HashSet<Pair<String, String>>()
        rows.forEach { r ->
            val id = r.club.id
            all.filter { it.isFinished && it.involves(id) }.sortedBy { it.kickoff }.take(r.overall.played).forEach { out += id to it.id }
        }
        return out
    }

    fun rank(lines: Collection<Line>, order: List<String>): List<Line> {
        val index = order.withIndex().associate { it.value to it.index }
        return lines.sortedWith(
            compareByDescending<Line> { it.points }.thenByDescending { it.gd }.thenByDescending { it.gf }
                .thenBy { index[it.clubId] ?: Int.MAX_VALUE },
        ).mapIndexed { i, l -> l.copy(position = i + 1) }
    }

    private fun base(rows: List<StandingRow>) = rows.associate {
        it.club.id to Line(it.club.id, it.overall.played, it.overall.points, it.overall.goalsFor, it.overall.goalsAgainst)
    }.toMutableMap()

    /** TableAt(t): STANDINGS with every counted result of a match that kicked off at or after [t] removed. */
    fun tableAt(rows: List<StandingRow>, all: List<Match>, t: Instant): List<Line> {
        val lines = base(rows)
        val counted = counted(rows, all)
        all.filter { it.isFinished && !it.kickoff.isBefore(t) }.forEach { m ->
            val h = m.home.score ?: return@forEach
            val a = m.away.score ?: return@forEach
            // Remove per side, only where that side's row counts it.
            if ((m.home.club.id to m.id) in counted) lines.applySide(m.home.club.id, h, a, -1)
            if ((m.away.club.id to m.id) in counted) lines.applySide(m.away.club.id, a, h, -1)
        }
        return rank(lines.values, rows.map { it.club.id })
    }

    private fun MutableMap<String, Line>.applySide(id: String, f: Int, a: Int, sign: Int) {
        val l = this[id] ?: return
        val pts = when { f > a -> 3; f == a -> 1; else -> 0 }
        this[id] = l.copy(played = l.played + sign, points = l.points + sign * pts, gf = l.gf + sign * f, ga = l.ga + sign * a)
    }

    /**
     * AsItStands: STANDINGS plus the current score of every live or finished match that STANDINGS doesn't count yet
     * (abandoned matches excluded). [override] replaces one match's score (Stakes, Swing).
     */
    fun asItStands(rows: List<StandingRow>, all: List<Match>, override: Pair<String, Pair<Int, Int>>? = null): List<Line> {
        val lines = base(rows)
        val counted = counted(rows, all)
        all.forEach { m ->
            val o = override?.takeIf { it.first == m.id }?.second
            if (o == null && (!(m.isLive || m.isFinished) || m.abandoned)) return@forEach
            val (h, a) = o ?: ((m.home.score ?: return@forEach) to (m.away.score ?: return@forEach))
            if ((m.home.club.id to m.id) !in counted) lines.applySide(m.home.club.id, h, a, 1)
            if ((m.away.club.id to m.id) !in counted) lines.applySide(m.away.club.id, a, h, 1)
        }
        return rank(lines.values, rows.map { it.club.id })
    }

    /** Baseline: TableAt(first kick-off of the window date), or the plain table when that date has no match. */
    fun baseline(rows: List<StandingRow>, all: List<Match>, now: Instant): List<Line> {
        val date = windowDate(all, now)
        val first = all.filter { Format.date(it.kickoff, LONDON) == date }.minOfOrNull { it.kickoff }
        return if (first == null) asItStands(rows, emptyList()) else tableAt(rows, all, first)
    }

    /** RoundStart: TableAt(first kick-off of the latest round that has started). */
    fun roundStart(rows: List<StandingRow>, all: List<Match>, rounds: List<Round>, now: Instant): Pair<List<Line>, Instant?> {
        val started = rounds.lastOrNull { r -> r.matches.any { !it.kickoff.isAfter(now) } }
        val first = started?.matches?.minOfOrNull { it.kickoff } ?: return asItStands(rows, emptyList()) to null
        return tableAt(rows, all, first) to first
    }

    fun pos(table: List<Line>, clubId: String): Int? = table.firstOrNull { it.clubId == clubId }?.position

    /** Arrow text: "▲4", "▼1", or "" when unchanged. */
    fun arrow(now: Int, before: Int?): String = when {
        before == null || before == now -> ""
        before > now -> "▲${before - now}"
        else -> "▼${now - before}"
    }

    /** "As it stands: 9th ▲2" when the position differs from Baseline, else null. */
    fun asItStandsLine(now: List<Line>, baseline: List<Line>, clubId: String): String? {
        val p = pos(now, clubId) ?: return null
        val b = pos(baseline, clubId) ?: return null
        if (p == b) return null
        return "As it stands: ${Format.ordinal(p)} ${arrow(p, b)}"
    }

    /** [asItStandsLine] as parts: the position and its change from Baseline (up is positive); null when unchanged. */
    fun asItStandsParts(now: List<Line>, baseline: List<Line>, clubId: String): Pair<Int, Int>? {
        val p = pos(now, clubId) ?: return null
        val b = pos(baseline, clubId) ?: return null
        return if (p == b) null else p to (b - p)
    }

    /**
     * [swing] as parts: (position as it stands, its change from Baseline) and each clause as (the scoring club's id,
     * the position that goal would give); null when no clause is left.
     */
    fun swingParts(rows: List<StandingRow>, all: List<Match>, live: Match, clubId: String, baseline: List<Line>): Pair<Pair<Int, Int>, List<Pair<String, Int>>>? {
        val now = asItStands(rows, all)
        val p = pos(now, clubId) ?: return null
        val b = pos(baseline, clubId)
        val home = live.isHome(clubId)
        val us = (if (home) live.home.score else live.away.score) ?: 0
        val them = (if (home) live.away.score else live.home.score) ?: 0
        fun with(u: Int, t: Int): Int? = pos(asItStands(rows, all, live.id to (if (home) u to t else t to u)), clubId)
        val clauses = buildList {
            if (us <= them) with(us + 1, them)?.takeIf { it != p }?.let { add(clubId to it) }
            if (us >= them) with(us, them + 1)?.takeIf { it != p }?.let { add(live.opponentOf(clubId).club.id to it) }
        }
        if (clauses.isEmpty()) return null
        return (p to (if (b == null) 0 else b - p)) to clauses
    }

    /** [tableImpact] as parts: [qualifier] is "as it stands" while the day is open, "after Thu 3 Dec" once it ended. */
    data class Impact(val position: Int, val change: Int, val points: Int, val qualifier: String?)

    fun tableImpactParts(after: List<Line>, baseline: List<Line>, clubId: String, dayOpen: Boolean, dayEnded: LocalDate?): Impact? {
        val line = after.firstOrNull { it.clubId == clubId } ?: return null
        val b = pos(baseline, clubId) ?: return null
        val q = when { dayOpen -> "as it stands"; dayEnded != null -> "after ${Format.shortDate(dayEnded)}"; else -> null }
        return Impact(line.position, b - line.position, line.points, q)
    }

    /** Stakes (A.2) as parts: the position after a win, a draw and a defeat (from the club's side) and the qualifier. */
    data class Stakes(val win: Int, val draw: Int, val defeat: Int, val qualifier: String?)

    fun stakesParts(rows: List<StandingRow>, all: List<Match>, focus: Match, clubId: String, roundMatches: List<Match>, now: Instant): Stakes? {
        val home = focus.isHome(clubId)
        fun at(us: Int, them: Int) = pos(asItStands(rows, all, focus.id to (if (home) us to them else them to us)), clubId)
        val win = at(1, 0) ?: return null
        val draw = at(0, 0) ?: return null
        val loss = at(0, 1) ?: return null
        if (win == draw && draw == loss) return null
        val day = Format.date(focus.kickoff, LONDON)
        val others = roundMatches.filter { it.id != focus.id && it.state != MatchState.Postponed }
        val qualifier = when {
            others.any { Format.date(it.kickoff, LONDON) == day && !it.kickoff.isBefore(focus.kickoff) && it.isUpcoming } ->
                "before today's other games"
            others.any { it.isLive } && others.none { it.isUpcoming && !it.kickoff.isBefore(focus.kickoff) } -> "if other results stand"
            others.none { it.isUpcoming || it.isLive } -> null
            else -> "on today's table"
        }
        return Stakes(win, draw, loss, qualifier)
    }

    /** Stakes (A.2): three positions with the focus match at 1–0, 0–0, 0–1 from the club's side, and the qualifier. */
    fun stakes(rows: List<StandingRow>, all: List<Match>, focus: Match, clubId: String, roundMatches: List<Match>, now: Instant): String? =
        stakesParts(rows, all, focus, clubId, roundMatches, now)?.let { s ->
            listOfNotNull(
                "Win → ${Format.ordinal(s.win)} · Draw → ${Format.ordinal(s.draw)} · Defeat → ${Format.ordinal(s.defeat)}",
                s.qualifier,
            ).joinToString(" · ")
        }

    /** Swing (A.2), for S6 Late and close: one string, or null when no clause is left. */
    fun swing(rows: List<StandingRow>, all: List<Match>, live: Match, clubId: String, baseline: List<Line>, ourName: String, theirName: String): String? {
        val now = asItStands(rows, all)
        val p = pos(now, clubId) ?: return null
        val b = pos(baseline, clubId)
        val home = live.isHome(clubId)
        val us = (if (home) live.home.score else live.away.score) ?: 0
        val them = (if (home) live.away.score else live.home.score) ?: 0
        fun with(u: Int, t: Int): Int? = pos(asItStands(rows, all, live.id to (if (home) u to t else t to u)), clubId)
        val clauses = buildList {
            if (us <= them) with(us + 1, them)?.takeIf { it != p }?.let { add("$ourName goal → ${Format.ordinal(it)}") }
            if (us >= them) with(us, them + 1)?.takeIf { it != p }?.let { add("$theirName goal → ${Format.ordinal(it)}") }
        }
        if (clauses.isEmpty()) return null
        val head = "As it stands: ${Format.ordinal(p)}" + arrow(p, b).let { if (it.isEmpty()) "" else " $it" }
        return (listOf(head) + clauses).joinToString(" · ")
    }

    /**
     * TableImpact (A.2, A.6): "Up to 7th ▲4 · 21 pts" / "Down to 12th ▼1 · 17 pts" / "Stay 11th · 19 pts", with
     * " · as it stands" while the day still has matches, or "After Thu 3 Dec: up to …" once that day has ended.
     */
    fun tableImpact(after: List<Line>, baseline: List<Line>, clubId: String, dayOpen: Boolean, dayEnded: LocalDate?): String? {
        val line = after.firstOrNull { it.clubId == clubId } ?: return null
        val p = line.position
        val b = pos(baseline, clubId) ?: return null
        val core = when {
            p < b -> "up to ${Format.ordinal(p)} ${arrow(p, b)}"
            p > b -> "down to ${Format.ordinal(p)} ${arrow(p, b)}"
            else -> "stay ${Format.ordinal(p)}"
        } + " · ${line.points} pts"
        return when {
            dayOpen -> core.replaceFirstChar { it.uppercase() } + " · as it stands"
            dayEnded != null -> "After ${Format.shortDate(dayEnded)}: $core"
            else -> core.replaceFirstChar { it.uppercase() }
        }
    }

    // ---- Copy (A.6) ------------------------------------------------------------------------------

    private val dayMonth = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)

    fun resultWord(r: Result): String = when (r) { Result.Win -> "Win"; Result.Draw -> "Draw"; Result.Loss -> "Defeat" }

    /** "Arsenal (H)" from [clubId]'s side. */
    fun opponent(m: Match, clubId: String): String = "${m.opponentOf(clubId).club.shortName} (${if (m.isHome(clubId)) "H" else "A"})"

    /** "Sun 6 Dec · 16:30", or the Time TBC form. */
    fun when_(m: Match, zone: ZoneId): String =
        if (m.tbc) "Provisionally ${dayMonth.format(m.kickoff.atZone(zone))} · time TBC"
        else "${dayMonth.format(m.kickoff.atZone(zone))} · ${Format.time(m.kickoff, zone)}"

    /** "Next · Sun 6 Dec · 16:30 · Arsenal (H)". */
    fun nextLine(m: Match, clubId: String, zone: ZoneId): String = "Next · ${when_(m, zone)} · ${opponent(m, clubId)}"

    /** "W 2–1 v Fulham" (the club's goals first). */
    fun lastShort(m: Match, clubId: String): String? {
        val r = m.resultFor(clubId) ?: return null
        val us = m.sideOf(clubId)?.score ?: return null
        val them = m.opponentOf(clubId).score ?: return null
        return "Last · ${r.letter} $us${Format.DASH}$them v ${m.opponentOf(clubId).club.shortName}"
    }

    /** Whole days to kick-off on the local calendar. */
    fun daysTo(ko: Instant, now: Instant, zone: ZoneId): Long = ChronoUnit.DAYS.between(Format.date(now, zone), Format.date(ko, zone))

    /** S1 date line: "Sun 6 Dec · 16:30 · in 3 days" or "Tomorrow · 15:00". */
    fun s1When(m: Match, now: Instant, zone: ZoneId): String {
        if (m.tbc) return when_(m, zone)
        val days = daysTo(m.kickoff, now, zone)
        return if (days <= 1L) "Tomorrow · ${Format.time(m.kickoff, zone)}" else "${when_(m, zone)} · in $days days"
    }

    /** "in 3 h 12 min", "in 42 min" (S2, S3). */
    fun countdown(ko: Instant, now: Instant): String {
        val mins = Duration.between(now, ko).toMinutes().coerceAtLeast(0)
        return if (mins < 60) "in $mins min" else "in ${mins / 60} h ${mins % 60} min"
    }

    /** "in 12 days" (S0, days only). */
    fun inDays(ko: Instant, now: Instant, zone: ZoneId): String {
        val d = daysTo(ko, now, zone)
        return when { d <= 0L -> "today"; d == 1L -> "tomorrow"; else -> "in $d days" }
    }

    /** The relative FT day for S8: "FT today", "FT yesterday", "FT Sun", then the date. */
    fun ftDay(ko: Instant, now: Instant, zone: ZoneId): String {
        val d = ChronoUnit.DAYS.between(Format.date(ko, zone), Format.date(now, zone))
        return when {
            d <= 0L -> "FT today"
            d == 1L -> "FT yesterday"
            d < 7L -> "FT ${ko.atZone(zone).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.UK)}"
            else -> "FT ${Format.shortDate(ko, zone)}"
        }
    }

    // ---- Section order (§3.3) ----------------------------------------------------------------------

    /** Section codes (§3.2). */
    enum class Sec { F, O, B, Y, L, A, D, C, T, N, M, W, P, G }

    fun order(phase: Phase?, window: Boolean, closeSeason: Boolean): List<Sec> {
        val s = Sec.entries.associateBy { it.name }
        fun of(v: String) = v.split(' ').map { s.getValue(it) }
        // Today keeps only what it adds — your club's card (F), your other clubs (O), today's
        // big games (B, this matchweek's), today's matches (Y, only when there are any), the table as it stands (A) or the table (T), and
        // news (N, or M before your match). The games row lists the rest of the round; Player of the Month and the
        // scorers live in Table.
        return when {
            closeSeason || phase == null -> of("F O B Y N T")
            phase == Phase.S0 -> of("F O B Y N W T")
            phase == Phase.S1 -> if (window) of("F O B Y A N T") else of("F O B Y N T")
            phase == Phase.S2 || phase == Phase.S3 || phase == Phase.S7 -> of("F O B Y A M T")
            phase.live -> of("F O B Y A N")
            else -> if (window) of("F O B Y A N T") else of("F O B Y N T")
        }
    }

    // ---- International break (§2.2) -------------------------------------------------------------------

    /** International break (§2.2): today between two consecutive PL match dates at least 12 days apart. */
    fun breakUntil(all: List<Match>, today: LocalDate): LocalDate? {
        val dates = all.map { Format.date(it.kickoff, LONDON) }.distinct().sorted()
        val before = dates.lastOrNull { !it.isAfter(today) } ?: return null
        val after = dates.firstOrNull { it.isAfter(today) } ?: return null
        if (before == today) return null
        return if (ChronoUnit.DAYS.between(before, after) >= 12) after else null
    }
}
