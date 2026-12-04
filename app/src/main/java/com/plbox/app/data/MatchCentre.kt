package com.plbox.app.data

import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.SideStatsDto
import com.plbox.app.model.ClubLeader
import com.plbox.app.model.EventKind
import com.plbox.app.model.Half
import com.plbox.app.model.Leader
import com.plbox.app.model.Lineup
import com.plbox.app.model.LineupPlayer
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.MatchState
import com.plbox.app.model.NewsItem
import com.plbox.app.model.PlayerRef
import com.plbox.app.model.Record
import com.plbox.app.model.StatFormat
import com.plbox.app.model.Table
import com.plbox.app.model.minuteLabel
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Derived values for the Match centre's Stats, Line-ups and Preview sections (content.md 4.3, 4.4, 4.7; A.2
 * LastXI, XIChanges, BanWatch, Stakes). Pure functions over mapped data and FPL, so they are unit-tested; the
 * view-models in `ui/match/MatchSectionModels.kt` load the inputs.
 */
object MatchCentre {
    private val LONDON: ZoneId = ZoneId.of("Europe/London")

    // ---- Stats (content.md 4.7, design.md 3.8 "Stats") ------------------------------------------

    data class StatLine(
        val key: String,
        val label: String,
        val home: Double,
        val away: Double,
        val format: StatFormat = StatFormat.Int,
        val lowerIsBetter: Boolean = false,
    )

    data class StatGroup(val title: String, val lines: List<StatLine>)

    /** MSTATS in the 4.7 order: the xG duel (with xGOT), possession, then grouped rows. */
    data class FullStats(
        val xg: StatLine?,
        val xgot: StatLine?,
        /** Home and away possession, whole percentages summing to 100. */
        val possession: Pair<Int, Int>?,
        val groups: List<StatGroup>,
    ) {
        val isEmpty get() = xg == null && possession == null && groups.all { it.lines.isEmpty() }
    }

    private class Spec(val key: String, val label: String, val lowerIsBetter: Boolean = false, val always: Boolean = false)

    private val attack = listOf(
        Spec("totalScoringAtt", "Shots", always = true),
        Spec("ontargetScoringAtt", "On target"),
        Spec("bigChanceCreated", "Big chances created"),
        Spec("bigChanceMissed", "Big chances missed", lowerIsBetter = true),
        Spec("hitWoodwork", "Hit the woodwork"),
        Spec("penaltyWon", "Penalties won"),
        Spec("wonCorners", "Corners"),
        Spec("touchesInOppBox", "Touches in the opposition box"),
        Spec("totalOffside", "Offsides", lowerIsBetter = true),
    )
    private val defence = listOf(
        Spec("wonTackle", "Tackles won"),
        Spec("interception", "Interceptions"),
        Spec("totalClearance", "Clearances"),
        Spec("saves", "Saves"),
        Spec("errorLeadToGoal", "Errors leading to a goal", lowerIsBetter = true),
        Spec("fkFoulLost", "Fouls", lowerIsBetter = true),
        Spec("totalYelCard", "Yellow cards", lowerIsBetter = true),
        Spec("totalRedCard", "Red cards", lowerIsBetter = true),
    )

    /**
     * MSTATS mapped by side or teamId (never by list index: 2645324 lists the away side first). Missing and 0.0
     * are 0. Possession and shots always show, xG once either side has a shot, every other row once either side
     * is above 0. Cards are the larger of MSTATS and EVENTS (MSTATS can lag a booking).
     */
    fun fullStats(sides: List<SideStatsDto>, homeId: String, awayId: String, events: List<MatchEvent> = emptyList()): FullStats {
        val h = (sides.firstOrNull { it.teamId == homeId } ?: sides.firstOrNull { it.side.equals("Home", true) })?.numbers.orEmpty()
        val a = (sides.firstOrNull { it.teamId == awayId } ?: sides.firstOrNull { it.side.equals("Away", true) })?.numbers.orEmpty()
        // Before kick-off MSTATS lists every key at 0.0: nothing to show yet.
        if (h.values.none { it > 0.0 } && a.values.none { it > 0.0 }) return FullStats(null, null, null, emptyList())
        fun v(m: Map<String, Double>, k: String) = m[k] ?: 0.0
        val cards = Derive.withSecondYellows(events)
        fun count(club: String, vararg kinds: EventKind) = cards.count { it.clubId == club && it.kind in kinds && it.playerId != null }.toDouble()
        val eventValues = mapOf(
            "totalYelCard" to (count(homeId, EventKind.YellowCard) to count(awayId, EventKind.YellowCard)),
            "totalRedCard" to (count(homeId, EventKind.RedCard, EventKind.SecondYellow) to count(awayId, EventKind.RedCard, EventKind.SecondYellow)),
        )
        fun line(s: Spec): StatLine? {
            var hv = v(h, s.key)
            var av = v(a, s.key)
            eventValues[s.key]?.let { (eh, ea) -> hv = maxOf(hv, eh); av = maxOf(av, ea) }
            if (!s.always && hv <= 0.0 && av <= 0.0) return null
            return StatLine(s.key, s.label, hv, av, lowerIsBetter = s.lowerIsBetter)
        }
        val shots = v(h, "totalScoringAtt") + v(a, "totalScoringAtt")
        val xg = if (shots > 0) StatLine("expectedGoals", "Expected goals", v(h, "expectedGoals"), v(a, "expectedGoals"), StatFormat.Decimal) else null
        val xgot = StatLine("expectedGoalsOnTarget", "xG on target", v(h, "expectedGoalsOnTarget"), v(a, "expectedGoalsOnTarget"), StatFormat.Decimal)
            .takeIf { xg != null && (it.home > 0 || it.away > 0) }
        val ph = v(h, "possessionPercentage")
        val pa = v(a, "possessionPercentage")
        val possession = if (ph + pa > 0) {
            val home = (100 * ph / (ph + pa)).roundToInt().coerceIn(0, 100)
            home to 100 - home
        } else null
        val passes = buildList {
            val th = v(h, "totalPass")
            val ta = v(a, "totalPass")
            if (th > 0 || ta > 0) {
                add(StatLine("totalPass", "Passes", th, ta))
                val ah = Derive.passAccuracy(v(h, "accuratePass"), th)?.toDouble() ?: 0.0
                val aa = Derive.passAccuracy(v(a, "accuratePass"), ta)?.toDouble() ?: 0.0
                add(StatLine("passAccuracy", "Pass accuracy", ah, aa, StatFormat.Percent))
            }
        }
        val groups = listOf(
            StatGroup("Attack", attack.mapNotNull(::line)),
            StatGroup("Passing", passes),
            StatGroup("Defence and discipline", defence.mapNotNull(::line)),
        ).filter { it.lines.isNotEmpty() }
        return FullStats(xg, xgot, possession, groups)
    }

    // ---- Last starting XI and changes (A.2 LastXI, XIChanges) ------------------------------------

    /** A club's last PL starting XI before this match. */
    data class LastXi(val clubId: String, val match: Match, val lineup: Lineup)

    /** The club's latest finished PL match before [m] (CLUB_FORM is newest first and may already hold [m]). */
    fun lastMatchBefore(form: List<Match>, m: Match): Match? =
        form.filter { it.id != m.id && it.kickoff.isBefore(m.kickoff) && it.isFinished }.maxByOrNull { it.kickoff }

    /** "Last PL starting XI · v Brentford (D 1–1) · 29 Nov · 4-3-3". */
    fun lastXiLabel(x: LastXi): String {
        val m = x.match
        val opp = m.opponentOf(x.clubId).club.shortName
        val result = m.resultFor(x.clubId)?.letter
        val mine = m.sideOf(x.clubId)?.score
        val theirs = m.opponentOf(x.clubId).score
        val score = if (mine != null && theirs != null) "${result ?: ""} $mine–$theirs".trim() else null
        val d = m.kickoff.atZone(ZoneId.systemDefault()).toLocalDate()
        return listOfNotNull(
            "Last PL starting XI",
            "v $opp" + (score?.let { " ($it)" } ?: ""),
            "${d.dayOfMonth} ${d.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.UK)}",
            x.lineup.formation,
        ).joinToString(" · ")
    }

    enum class OutReason(val label: String) { Bench("bench"), Injured("injured"), Suspended("suspended"), Doubtful("doubtful"), NotInSquad("not in squad") }

    data class XiChanges(val ins: List<LineupPlayer>, val outs: List<Pair<LineupPlayer, OutReason>>) {
        val count get() = ins.size
        val inIds: Set<String> get() = ins.mapTo(mutableSetOf()) { it.ref.id }
    }

    /** In = this XI − LastXI; Out = LastXI − this XI with a reason: bench, FPL injured / suspended / doubtful, else not in squad. */
    fun xiChanges(now: Lineup, last: Lineup, boot: Fpl.Boot?): XiChanges {
        val nowIds = now.starters.mapTo(mutableSetOf()) { it.ref.id }
        val lastIds = last.starters.mapTo(mutableSetOf()) { it.ref.id }
        val benchIds = now.bench.mapTo(mutableSetOf()) { it.ref.id }
        val ins = now.starters.filter { it.ref.id !in lastIds }
        val outs = last.starters.filter { it.ref.id !in nowIds }.map { p ->
            val reason = when {
                p.ref.id in benchIds -> OutReason.Bench
                else -> when (boot?.get(p.ref.id)?.takeIf { it.flagged }?.status) {
                    Fpl.Status.Injured, Fpl.Status.NotEligible -> OutReason.Injured
                    Fpl.Status.Suspended -> OutReason.Suspended
                    Fpl.Status.Doubtful -> OutReason.Doubtful
                    else -> OutReason.NotInSquad
                }
            }
            p to reason
        }
        return XiChanges(ins, outs)
    }

    /** "2 changes · In: Gray, Williams-Barnett · Out: Kudus (bench), Odobert (injured)", or "Unchanged". */
    fun changesLine(c: XiChanges): String {
        if (c.count == 0) return "Unchanged"
        val n = if (c.count == 1) "1 change" else "${c.count} changes"
        val ins = c.ins.joinToString(", ") { it.ref.name.surname }
        val outs = c.outs.joinToString(", ") { (p, r) -> "${p.ref.name.surname} (${r.label})" }
        return "$n · In: $ins · Out: $outs"
    }

    // ---- Team news (content.md 4.3 block 1; A.1 filter; A.2 BanWatch) -----------------------------

    enum class NewsStatus { Out, Suspended, Doubtful, BanRisk }

    data class NewsRow(
        val ref: PlayerRef,
        val status: NewsStatus,
        val chance: Int?,
        val reason: String?,
        val back: LocalDate?,
        val until: LocalDate?,
        val unknownReturn: Boolean,
        val updated: Instant?,
    )

    data class TeamNews(val clubId: String, val rows: List<NewsRow>, val full: Boolean)

    /** One booking from a ban: 4 with the next match ≤ 19th, 9 with the next ≤ 32nd, or 14 (A.2 BanWatch). */
    fun oneFromBan(yellows: Int, matchNumber: Int?): Boolean = when (yellows) {
        4 -> matchNumber != null && matchNumber <= 19
        9 -> matchNumber != null && matchNumber <= 32
        14 -> true
        else -> false
    }

    /** A flagged FPL player as a team-news row, or null when FPL has nothing to say. */
    fun newsRow(p: Fpl.Player, now: Instant, squad: Map<String, PlayerRef> = emptyMap(), matchNumber: Int? = null): NewsRow? {
        val ref = squad[p.plId]?.let { it.copy(clubId = it.clubId ?: p.clubId) } ?: p.ref()
        if (!p.flagged) {
            if (!p.departed && oneFromBan(p.yellowCards, matchNumber)) {
                return NewsRow(ref, NewsStatus.BanRisk, null, "${p.yellowCards} bookings", null, null, false, null)
            }
            return null
        }
        val n = Fpl.parseNews(p.news, p.newsAdded, now)
        val status = when (p.status) {
            Fpl.Status.Suspended -> NewsStatus.Suspended
            Fpl.Status.Doubtful -> if ((p.chance ?: n.chance ?: 0) > 0) NewsStatus.Doubtful else NewsStatus.Out
            else -> NewsStatus.Out
        }
        val reason = when {
            p.status == Fpl.Status.NotEligible -> n.reason ?: "Not eligible"
            p.status == Fpl.Status.Unavailable && n.reason?.contains("squad", ignoreCase = true) == true -> "Not in squad"
            else -> n.reason
        }
        return NewsRow(
            ref = ref,
            status = status,
            chance = if (status == NewsStatus.Doubtful) p.chance ?: n.chance else null,
            reason = reason,
            back = n.back,
            until = n.suspendedUntil,
            unknownReturn = n.unknownReturn,
            updated = p.newsAdded,
        )
    }

    /**
     * Team news for [clubId]. [full] when this match is the club's next PL match (FPL's percentages describe
     * the next gameweek); otherwise "Current availability": Out and Suspended only. Order: out, suspended,
     * doubtful (least likely first), then one booking from a ban.
     */
    fun teamNews(clubId: String, boot: Fpl.Boot, full: Boolean, now: Instant, squad: Map<String, PlayerRef> = emptyMap(), matchNumber: Int? = null): TeamNews {
        val rows = boot.club(clubId).mapNotNull { newsRow(it, now, squad, if (full) matchNumber else null) }
            .filter { full || it.status == NewsStatus.Out || it.status == NewsStatus.Suspended }
            .sortedWith(compareBy<NewsRow> { it.status.ordinal }.thenBy { it.chance ?: 0 }.thenByDescending { it.updated })
        return TeamNews(clubId, rows, full)
    }

    /** "Out", "Doubtful 75%", "Suspended until 13 Dec", "One booking from a ban". */
    fun statusText(r: NewsRow): String = when (r.status) {
        NewsStatus.Out -> "Out"
        NewsStatus.Doubtful -> r.chance?.let { "Doubtful $it%" } ?: "Doubtful"
        NewsStatus.Suspended -> r.until?.let { "Suspended until ${dayMonth(it)}" } ?: "Suspended"
        NewsStatus.BanRisk -> "One booking from a ban"
    }

    /** "Knee · back 6 Dec", "Hamstring · no return date", "Not in squad". */
    fun detailText(r: NewsRow): String? = when (r.status) {
        NewsStatus.BanRisk -> r.reason
        NewsStatus.Suspended -> null
        else -> listOfNotNull(
            r.reason,
            r.back?.let { "back ${dayMonth(it)}" } ?: if (r.unknownReturn) "no return date" else null,
        ).joinToString(" · ").ifBlank { null }
    }

    /** "updated 2 d ago". */
    fun updatedText(at: Instant?, now: Instant): String? {
        at ?: return null
        val mins = Duration.between(at, now).toMinutes().coerceAtLeast(0)
        return when {
            mins < 60 -> "updated ${mins.coerceAtLeast(1)} min ago"
            mins < 24 * 60 -> "updated ${mins / 60} h ago"
            else -> "updated ${mins / (24 * 60)} d ago"
        }
    }

    fun dayMonth(d: LocalDate): String = "${d.dayOfMonth} ${d.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.UK)}"

    /**
     * Is [m] the club's next PL match (so FPL's next-gameweek status and percentages apply to it)? [next] is the
     * club's next match from TEAMFORM: it is [m], or a later match, or unknown (then: within 7 days).
     */
    fun isNextMatch(m: Match, next: Match?, now: Instant): Boolean = when {
        next == null -> Duration.between(now, m.kickoff) < Duration.ofDays(7)
        next.id == m.id -> true
        else -> !next.kickoff.isBefore(m.kickoff)
    }

    // ---- Not in squad, also unavailable (content.md 4.4) -----------------------------------------

    data class Missing(val ref: PlayerRef, val reason: String)

    /**
     * S3+: players who started the previous PL match or started at least half of the club's PL matches (FPL
     * `starts` ÷ STANDINGS played), in neither the XI nor the bench, with the FPL reason or "no reason given".
     */
    fun notInSquad(lineup: Lineup, last: Lineup?, boot: Fpl.Boot?, played: Int?, now: Instant, squad: Map<String, PlayerRef> = emptyMap()): List<Missing> {
        val inSquad = (lineup.starters + lineup.bench).mapTo(mutableSetOf()) { it.ref.id }
        val regulars = LinkedHashMap<String, PlayerRef>()
        last?.starters?.forEach { regulars[it.ref.id] = it.ref }
        if (boot != null && played != null && played > 0) {
            boot.club(lineup.clubId).filter { !it.departed && it.starts * 2 >= played }.sortedByDescending { it.starts }
                .forEach { p -> regulars.putIfAbsent(p.plId, squad[p.plId] ?: p.ref()) }
        }
        return regulars.values.filter { it.id !in inSquad }.mapNotNull { ref ->
            val p = boot?.get(ref.id)
            if (p != null && (p.departed || p.clubId != lineup.clubId)) return@mapNotNull null
            val reason = p?.let { newsRow(it, now, squad) }?.takeIf { it.status != NewsStatus.BanRisk }?.let { r ->
                listOfNotNull(statusText(r).takeIf { r.status != NewsStatus.Out }, detailText(r)).joinToString(" · ").ifBlank { null }
            } ?: "no reason given"
            Missing(ref, reason)
        }
    }

    /** Pre-match "Also unavailable": FPL-flagged squad players who are not in the last XI. */
    fun alsoUnavailable(clubId: String, last: Lineup?, boot: Fpl.Boot, full: Boolean, now: Instant, squad: Map<String, PlayerRef> = emptyMap()): List<NewsRow> {
        val xi = last?.starters?.mapTo(mutableSetOf()) { it.ref.id }.orEmpty()
        return teamNews(clubId, boot, full, now, squad).rows.filter { it.ref.id !in xi && it.status != NewsStatus.BanRisk }
    }

    // ---- Live marks on the pitch (content.md 4.4 S4–S8) ------------------------------------------

    data class Marks(
        val goals: Int = 0,
        val ownGoals: Int = 0,
        val assists: Int = 0,
        val yellow: Boolean = false,
        val red: Boolean = false,
        val secondYellow: Boolean = false,
        /** "62'" when subbed off / on. */
        val off: String? = null,
        val on: String? = null,
        val bonus: Int? = null,
    )

    /** "46'" for a second-half change at minute 45 (a half-time change), else the §2.3 label. */
    fun subMinute(e: MatchEvent): String = subMinute(e.half, e.minute)

    /** [subMinute] for a change known by its half and minute (a COMMENTARY substitution after "end 1"). */
    fun subMinute(half: Half, minute: Int): String =
        if (half == Half.Second && minute <= 45) "46'" else minuteLabel(half, minute)

    fun marks(events: List<MatchEvent>, bonus: Map<String, Int> = emptyMap()): Map<String, Marks> {
        val out = HashMap<String, Marks>()
        fun edit(id: String?, f: (Marks) -> Marks) { if (id != null) out[id] = f(out[id] ?: Marks()) }
        Derive.withSecondYellows(events).forEach { e ->
            when (e.kind) {
                EventKind.Goal, EventKind.PenaltyGoal -> { edit(e.playerId) { it.copy(goals = it.goals + 1) }; edit(e.otherId) { it.copy(assists = it.assists + 1) } }
                EventKind.OwnGoal -> edit(e.playerId) { it.copy(ownGoals = it.ownGoals + 1) }
                EventKind.YellowCard -> edit(e.playerId) { it.copy(yellow = true) }
                EventKind.SecondYellow -> edit(e.playerId) { it.copy(yellow = true, secondYellow = true, red = true) }
                EventKind.RedCard -> edit(e.playerId) { it.copy(red = true) }
                EventKind.Substitution -> { edit(e.playerId) { it.copy(on = subMinute(e)) }; edit(e.otherId) { it.copy(off = subMinute(e)) } }
            }
        }
        bonus.forEach { (id, b) -> edit(id) { it.copy(bonus = b) } }
        return out
    }

    // ---- Table, stakes, venue form (content.md 4.3 blocks 2 and 5; A.2 Stakes) --------------------

    data class Stakes(val win: Int, val draw: Int, val loss: Int, val qualifier: String?) {
        val allEqual get() = win == draw && draw == loss
    }

    /** Positions after applying one result (home goals, away goals) to [table], ranked by points, GD, goals for. */
    fun positionsWith(table: Table, m: Match, homeGoals: Int, awayGoals: Int): Map<String, Int> {
        val hId = m.home.club.id
        val aId = m.away.club.id
        data class R(val id: String, val pts: Int, val gd: Int, val gf: Int, val was: Int)
        val rows = table.rows.map { row ->
            val o = row.overall
            when (row.club.id) {
                hId -> R(hId, o.points + points(homeGoals, awayGoals), o.goalDifference + homeGoals - awayGoals, o.goalsFor + homeGoals, row.position)
                aId -> R(aId, o.points + points(awayGoals, homeGoals), o.goalDifference + awayGoals - homeGoals, o.goalsFor + awayGoals, row.position)
                else -> R(row.club.id, o.points, o.goalDifference, o.goalsFor, row.position)
            }
        }
        return rows.sortedWith(compareByDescending<R> { it.pts }.thenByDescending { it.gd }.thenByDescending { it.gf }.thenBy { it.was })
            .mapIndexed { i, r -> r.id to i + 1 }.toMap()
    }

    private fun points(f: Int, a: Int) = when {
        f > a -> 3
        f == a -> 1
        else -> 0
    }

    /**
     * Stakes for [clubId]: AsItStands (STANDINGS) with this match 1–0, 0–0, 0–1 from the club's side, and the A.2
     * qualifier from the rest of the round. Null when the club isn't in the table or the match has started.
     */
    fun stakes(table: Table, m: Match, clubId: String, round: List<Match>, now: Instant): Stakes? {
        if (m.started || table.rows.none { it.club.id == clubId }) return null
        val home = m.isHome(clubId)
        fun pos(us: Int, them: Int): Int? = positionsWith(table, m, if (home) us else them, if (home) them else us)[clubId]
        val win = pos(1, 0) ?: return null
        val draw = pos(0, 0) ?: return null
        val loss = pos(0, 1) ?: return null
        val others = round.filter { it.id != m.id }
        val today = m.kickoff.atZone(LONDON).toLocalDate()
        val qualifier = when {
            others.any { it.isUpcoming && !it.kickoff.isBefore(m.kickoff) && it.kickoff.atZone(LONDON).toLocalDate() == today } -> "before today's other games"
            others.any { it.isLive } -> "if other results stand"
            others.none { it.isUpcoming || it.isLive } -> null
            else -> "on today's table"
        }
        return Stakes(win, draw, loss, qualifier)
    }

    /** "Win → 7th · Draw → 9th · Defeat → 12th" (+ " · qualifier"). */
    fun stakesLine(s: Stakes, ordinal: (Int) -> String): String =
        "Win → ${ordinal(s.win)} · Draw → ${ordinal(s.draw)} · Defeat → ${ordinal(s.loss)}" + (s.qualifier?.let { " · $it" } ?: "")

    data class RankedLine(
        val label: String,
        val home: Double,
        val away: Double,
        val homeRank: Int?,
        val awayRank: Int?,
        val format: StatFormat = StatFormat.Int,
        val lowerIsBetter: Boolean = false,
    )

    /** Block 5: the home side's home record vs the away side's away record, then season lines with league ranks. */
    data class VenueForm(val home: Record, val away: Record, val season: List<RankedLine>)

    fun venueForm(m: Match, table: Table?, preview: com.plbox.app.model.Preview?, leaders: List<ClubLeader>): VenueForm? {
        val h = table?.rows?.firstOrNull { it.club.id == m.home.club.id } ?: return null
        val a = table.rows.firstOrNull { it.club.id == m.away.club.id } ?: return null
        if (h.overall.played < 3 || a.overall.played < 3) return null
        val hId = h.club.id
        val aId = a.club.id
        val gf = Derive.ranks(leaders, "goals")
        val ga = Derive.ranks(leaders, "goalsConceded", ascending = true)
        val xg = Derive.ranks(leaders, "expectedGoals")
        val cs = Derive.ranks(leaders, "cleanSheets")
        fun lb(id: String, k: String) = leaders.firstOrNull { it.club.id == id }?.get(k)
        val season = buildList {
            val hx = preview?.home?.expectedGoals ?: lb(hId, "expectedGoals")
            val ax = preview?.away?.expectedGoals ?: lb(aId, "expectedGoals")
            if (hx != null && ax != null) add(RankedLine("xG", hx, ax, xg[hId], xg[aId], StatFormat.Decimal))
            add(RankedLine("Goals for", h.overall.goalsFor.toDouble(), a.overall.goalsFor.toDouble(), gf[hId], gf[aId]))
            add(RankedLine("Goals against", h.overall.goalsAgainst.toDouble(), a.overall.goalsAgainst.toDouble(), ga[hId], ga[aId], lowerIsBetter = true))
            val hc = preview?.home?.cleanSheets?.toDouble() ?: lb(hId, "cleanSheets")
            val ac = preview?.away?.cleanSheets?.toDouble() ?: lb(aId, "cleanSheets")
            if (hc != null && ac != null) add(RankedLine("Clean sheets", hc, ac, cs[hId], cs[aId]))
        }
        return VenueForm(h.home, a.away, season)
    }

    // ---- Key players (content.md 4.3 block 6; A.2 ClubLeaders) -----------------------------------

    data class KeyMan(val ref: PlayerRef, val value: Int, val xg: Double? = null)

    /** The club's leader in a PLAYER_LB page (its rows are the source of count and rank), null on 0. */
    fun leaderOf(rows: List<Leader>, clubId: String): KeyMan? =
        rows.firstOrNull { it.player.clubId == clubId }?.takeIf { it.value >= 1.0 }?.let { KeyMan(it.player, it.value.roundToInt()) }

    /** FPL fallback when PLAYER_LB is unreachable: the club's top FPL `goals_scored` / `assists`. */
    fun fplLeaderOf(boot: Fpl.Boot, clubId: String, goals: Boolean): KeyMan? =
        boot.club(clubId).filter { !it.departed }.maxByOrNull { if (goals) it.goals else it.assists }
            ?.let { p -> KeyMan(p.ref(), if (goals) p.goals else p.assists, p.expectedGoals.takeIf { goals }) }
            ?.takeIf { it.value >= 1 }

    // ---- Reading (content.md 4.3 block 9; A.3) ---------------------------------------------------

    /**
     * Team-news then preview items for a match, newest first within each, at most [max]. Drops the live blog, the
     * empty "Report" shell, promotions and items outside the match window or naming more than 2 matches.
     */
    fun reading(items: List<NewsItem>, m: Match, max: Int = 3, now: Instant? = null): List<NewsItem> {
        val from = m.kickoff.minus(Duration.ofDays(7))
        fun drop(n: NewsItem): Boolean {
            val t = n.title.trim()
            return t.isBlank() || t.startsWith("LIVE", ignoreCase = false) || n.url.trimEnd('/').endsWith("/blog") ||
                t.equals("Report", ignoreCase = true) || t.startsWith("Download") || t.startsWith("Win ") ||
                t.startsWith("Vote") || n.matchIds.size > 2
        }
        val specific = items.filter {
            m.id in it.matchIds && !drop(it) && !it.published.isBefore(from) && it.published.isBefore(m.kickoff) &&
                (now == null || !it.published.isAfter(now))
        }
        val teamNews = specific.filter { it.title.contains("team news", ignoreCase = true) || it.title.contains("line-up", ignoreCase = true) }
        val previews = specific - teamNews.toSet()
        return (teamNews.sortedByDescending { it.published } + previews.sortedByDescending { it.published }).distinctBy { it.id }.take(max)
    }

    /** A previous meeting in this season: "Reverse fixture". */
    fun isThisSeason(meeting: Match): Boolean =
        !meeting.kickoff.isBefore(LocalDate.of(PlApi.SEASON, 7, 1).atStartOfDay(LONDON).toInstant())
}
