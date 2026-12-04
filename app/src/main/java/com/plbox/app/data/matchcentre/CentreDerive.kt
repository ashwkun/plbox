package com.plbox.app.data.matchcentre

import com.plbox.app.data.Derive
import com.plbox.app.model.Club
import com.plbox.app.model.EventKind
import com.plbox.app.model.Half
import com.plbox.app.model.Lineup
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.PersonName
import com.plbox.app.model.TeamStat
import com.plbox.app.model.minuteLabel
import java.time.Duration
import java.time.Instant

// ---- Names --------------------------------------------------------------------------------------

/**
 * Player names for one match: line-ups first (both XIs and benches), then MOMENTUM's own names ("A. Robinson"),
 * then whatever the commentary text says. [surname] is the header and Now-line form ("Muniz", "van de Ven").
 */
class MatchNames(lineups: List<Lineup>, momentum: MomentumFacts = MomentumFacts.EMPTY) {
    private val people: Map<String, PersonName> = lineups.flatMap { it.starters + it.bench }.associate { it.ref.id to it.ref.name }
    private val feed: Map<String, String> = buildMap {
        momentum.goals.forEach { g -> g.scorerId?.let { id -> g.scorerName?.let { put(id, it) } }; g.assistId?.let { id -> g.assistName?.let { put(id, it) } } }
        momentum.cards.forEach { c -> c.playerId?.let { id -> c.playerName?.let { put(id, it) } } }
        momentum.subs.forEach { s -> s.onId?.let { id -> s.onName?.let { put(id, it) } }; s.offId?.let { id -> s.offName?.let { put(id, it) } } }
    }

    fun person(id: String?): PersonName? = id?.let(people::get)

    /** Surname form, or null when the id is unknown everywhere. */
    fun surname(id: String?): String? {
        if (id == null) return null
        people[id]?.let { return surname(it) }
        return feed[id]?.let { it.substringAfter(". ", it).trim() }
    }

    /** Full name ("Rodrigo Muniz"), else the feed's ("A. Robinson"). */
    fun full(id: String?): String? = id?.let { people[it]?.display?.takeIf(String::isNotBlank) ?: feed[it] }

    /** Initialled form ("C. Bassey"). */
    fun initialled(id: String?): String? = id?.let { people[it]?.short ?: feed[it] }

    companion object {
        /**
         * The surname a fan would say: the display name minus the first name when it starts with it ("Rodrigo Muniz" →
         * "Muniz", "Jan Paul van Hecke" → "van Hecke"), else the display name whole (single names, "Bruno Fernandes"
         * when the feed's first name differs).
         */
        fun surname(n: PersonName): String {
            val d = n.display.trim()
            val first = n.first.trim()
            if (first.isNotEmpty() && d.startsWith("$first ") && d.length > first.length + 1) return d.substring(first.length + 1).trim()
            if (!d.contains(' ')) return d.ifEmpty { n.last }
            val last = n.last.trim()
            // "Omar Marmoush" with the feed's first name "Omar Khaled Mohamed": the display still ends with the surname.
            if (last.isNotEmpty() && d.endsWith(" $last")) return last
            return d
        }
    }
}

// ---- The Now line and block (A.5) ---------------------------------------------------------------

enum class NowKind { Goal, Red, Yellow, Sub, Chance, Corner, Var, Penalty, Added, Period, Other }

data class NowLine(
    val key: String,
    val minute: String?,
    val text: String,
    val kind: NowKind,
    val clubId: String?,
    /** A goal or red under 2 min old, or a goal the commentary hasn't named yet: held at the top. */
    val pinned: Boolean = false,
    /** A pinned goal's in-app banner ("GOAL · Spurs 1–1", "Spurs equalise · Bergvall 60'"). */
    val goal: NowGoal? = null,
)

/**
 * The Now block's goal banner: the scoring club, the score before and after (home–away, for the digit roll) and
 * the line, worded as the goal notification is (`AlertCopy.phrase`).
 */
data class NowGoal(
    val clubId: String,
    val club: String,
    val before: Pair<Int, Int>,
    val after: Pair<Int, Int>,
    val line: String,
    /** The scorer (PL id) for the banner's cut-out; null for an own goal or a scorer not yet named. */
    val scorerId: String? = null,
)

object NowLines {
    private val EXCLUDED = setOf("penalty lost", "free kick won", "free kick lost", "offside", "lineup", "start delay", "end delay")
    private val ATTEMPTS = setOf("attempt saved", "miss", "attempt blocked", "post", "goal", "penalty goal", "own goal")

    /**
     * The Now block (content.md 4.5 block 1): the [count] newest meaningful lines of [newestFirst] commentary; a goal or
     * red under 2 min old pinned at the top; "Goal · Fulham · scorer to follow" when MATCH's score is ahead of the
     * commentary's goals.
     */
    fun block(newestFirst: List<CommentaryLine>, match: Match, names: MatchNames, injuredOff: Set<String>, now: Instant, count: Int): List<NowLine> {
        val lines = newestFirst.mapNotNull { short(it, match, names, injuredOff) }.toMutableList()
        val pending = pendingGoal(newestFirst, match)
        val fresh = lines.firstOrNull { it.kind == NowKind.Goal || it.kind == NowKind.Red }?.let { l ->
            val at = newestFirst.firstOrNull { it.key == l.key }?.at
            l.takeIf { at != null && Duration.between(at, now) < Duration.ofMinutes(2) && !at.isAfter(now.plusSeconds(60)) }
        }
        if (fresh != null) {
            lines.remove(fresh)
            val goal = if (fresh.kind == NowKind.Goal) newestFirst.indexOfFirst { it.key == fresh.key }.takeIf { it >= 0 }?.let { i -> goalNote(newestFirst, i, match, names) } else null
            lines.add(0, fresh.copy(pinned = true, goal = goal))
        }
        if (pending != null) lines.add(0, pending)
        return lines.take(count)
    }

    private val GOALS = setOf("goal", "penalty goal", "own goal")

    /** The banner for the goal at [index] of [newestFirst]: the score it made, counted from the commentary. */
    private fun goalNote(newestFirst: List<CommentaryLine>, index: Int, match: Match, names: MatchNames): NowGoal? {
        val c = newestFirst[index]
        val club = clubOf(match, c.team1) ?: return null
        val upTo = newestFirst.drop(index).filter { it.type in GOALS }
        val home = upTo.count { it.team1 == match.home.club.id }
        val away = upTo.count { it.team1 == match.away.club.id }
        val homeScored = club.id == match.home.club.id
        val before = if (homeScored) (home - 1) to away else home to (away - 1)
        val ours = if (homeScored) before to (home to away) else (before.second to before.first) to (away to home)
        val late = match.half == com.plbox.app.model.Half.Second && (c.minuteValue ?: 0) >= 85
        val phrase = com.plbox.app.live.AlertCopy.phrase(club.shortName, ours.first, ours.second, late)
        val who = names.surname(c.player1) ?: nameFromText(c.text)
        val minute = c.minuteLabel.orEmpty()
        val tail = when {
            who == null -> "$minute · scorer to follow"
            c.type == "own goal" -> "own goal, $who $minute"
            c.type == "penalty goal" -> "$who $minute (pen)"
            else -> "$who $minute"
        }
        return NowGoal(club.id, club.shortName, before, home to away, "$phrase · $tail".trim(), scorerId = c.player1?.takeIf { c.type != "own goal" })
    }

    /** One commentary entry in its short form, or null when it isn't meaningful (A.5). */
    fun short(c: CommentaryLine, match: Match, names: MatchNames, injuredOff: Set<String> = emptySet()): NowLine? {
        val t = c.type
        if (t in EXCLUDED) return null
        val minute = c.minuteLabel
        fun club(id: String?): String? = clubOf(match, id)?.shortName
        fun name(id: String?): String = names.surname(id) ?: nameFromText(c.text) ?: club(c.team1) ?: ""
        fun line(text: String, kind: NowKind, clubId: String? = c.team1) = NowLine(c.key, minute, text, kind, clubId)
        val var_ = t == "contentious referee decisions" || Regex("\\bVAR\\b").containsMatchIn(c.text)
        return when {
            var_ -> line(firstSentence(c.text, 120), NowKind.Var)
            t == "goal" -> line("Goal · ${name(c.player1)}" + club(c.team1)?.let { " ($it)" }.orEmpty(), NowKind.Goal)
            t == "penalty goal" -> line("Goal · ${name(c.player1)}" + club(c.team1)?.let { " ($it)" }.orEmpty() + " (pen)", NowKind.Goal)
            t == "own goal" -> line("Goal · ${name(c.player1)} (og)", NowKind.Goal)
            t == "penalty won" -> line("Penalty to ${club(c.team1) ?: "?"}".removeSuffix(" to ?"), NowKind.Penalty)
            t == "penalty saved" -> line("Penalty saved", NowKind.Penalty)
            t.startsWith("penalty miss") -> line("Penalty missed", NowKind.Penalty)
            t == "red card" || t == "secondyellow card" -> line("${name(c.player1)} sent off", NowKind.Red)
            t == "yellow card" -> line("${name(c.player1)} booked", NowKind.Yellow)
            t == "substitution" -> {
                val injured = c.player2 in injuredOff || c.text.contains("because of an injury", ignoreCase = true)
                val on = names.surname(c.player1) ?: subNames(c.text)?.first
                val off = names.surname(c.player2) ?: subNames(c.text)?.second
                if (on == null || off == null) line(firstSentence(c.text, 60), NowKind.Sub)
                else line("${club(c.team1)?.let { "$it: " }.orEmpty()}$on on, $off off" + if (injured) " (injury)" else "", NowKind.Sub)
            }
            t == "post" -> line("${name(c.player1)} hits the woodwork", NowKind.Chance)
            t == "attempt saved" || t == "miss" || t == "attempt blocked" -> {
                val what = if (c.text.contains("header", ignoreCase = true)) "header" else "shot"
                val end = when (t) {
                    "attempt saved" -> "$what saved"
                    "miss" -> if (what == "header") "header off target" else "off target"
                    else -> "$what blocked"
                }
                line("${name(c.player1)} $end", NowKind.Chance)
            }
            t == "corner" -> {
                val awarded = club(c.team2) ?: Regex("^Corner, ([^.]+)\\.").find(c.text)?.groupValues?.get(1)?.let { textClub(match, it) }
                awarded?.let { NowLine(c.key, minute, "Corner, $it", NowKind.Corner, c.team2) }
            }
            t == "added time" -> Regex("(\\d+) minutes?").find(c.text)?.groupValues?.get(1)?.let { line("+$it added", NowKind.Added) }
            t == "start" || t.startsWith("end ") -> line(firstSentence(c.text, 60).trimEnd('.'), NowKind.Period, null)
            else -> line(firstSentence(c.text, 60), NowKind.Other)
        }
    }

    /** "Goal · Fulham · scorer to follow" when MATCH's score is ahead of the commentary's goals for a side. */
    fun pendingGoal(commentary: List<CommentaryLine>, match: Match): NowLine? {
        fun count(clubId: String) = commentary.count { it.type in setOf("goal", "penalty goal", "own goal") && it.team1 == clubId }
        val home = (match.home.score ?: 0) - count(match.home.club.id)
        val away = (match.away.score ?: 0) - count(match.away.club.id)
        val side = when {
            home > 0 -> match.home
            away > 0 -> match.away
            else -> return null
        }
        if (commentary.isEmpty()) return null
        val after = (match.home.score ?: 0) to (match.away.score ?: 0)
        val homeScored = side === match.home
        val before = if (homeScored) (after.first - 1) to after.second else after.first to (after.second - 1)
        val ours = if (homeScored) before to after else (before.second to before.first) to (after.second to after.first)
        val late = match.half == com.plbox.app.model.Half.Second && (match.clockMinutes ?: 0) >= 85
        val phrase = com.plbox.app.live.AlertCopy.phrase(side.club.shortName, ours.first, ours.second, late)
        val goal = NowGoal(side.club.id, side.club.shortName, before, after, "$phrase · ${match.clockLabel?.let { "$it · " }.orEmpty()}scorer to follow")
        return NowLine("pending:${match.home.score}-${match.away.score}", match.clockLabel, "Goal · ${side.club.shortName} · scorer to follow", NowKind.Goal, side.club.id, pinned = true, goal = goal)
    }

    /**
     * Pressure (A.2) over the last 10 match minutes: attempts credited to `team1`, corners to `team2` (else the club in
     * the text). "Last 10 min: Spurs 4 attempts, 3 corners · Fulham 1 attempt, 0 corners".
     */
    fun pressure(commentary: List<CommentaryLine>, match: Match): String? {
        val nowMin = commentary.mapNotNull { it.minuteValue }.maxOrNull() ?: return null
        val recent = commentary.filter { (it.minuteValue ?: -100) > nowMin - 10 }
        fun attempts(id: String) = recent.count { it.type in ATTEMPTS && it.team1 == id }
        fun corners(club: Club) = recent.count { c ->
            c.type == "corner" && (c.team2 == club.id || (c.team2 == null && Regex("^Corner, ([^.]+)\\.").find(c.text)?.groupValues?.get(1)?.let { textClub(match, it) } == club.shortName))
        }
        fun side(club: Club): String {
            val a = attempts(club.id)
            val k = corners(club)
            return "${club.shortName} $a ${if (a == 1) "attempt" else "attempts"}, $k ${if (k == 1) "corner" else "corners"}"
        }
        return "Last 10 min: ${side(match.home.club)} · ${side(match.away.club)}"
    }

    fun clubOf(match: Match, id: String?): Club? = when (id) {
        null -> null
        match.home.club.id -> match.home.club
        match.away.club.id -> match.away.club
        else -> null
    }

    /** "Tottenham Hotspur" in commentary text → "Spurs". */
    fun textClub(match: Match, name: String): String? = name.trim().let { n ->
        listOf(match.home.club, match.away.club).firstOrNull { it.name.equals(n, true) || it.shortName.equals(n, true) }?.shortName ?: n
    }

    fun firstSentence(text: String, max: Int): String {
        val s = Regex("^(.+?[.!?])(\\s|$)").find(text.trim())?.groupValues?.get(1) ?: text.trim()
        return if (s.length <= max) s else s.take(max - 1).substringBeforeLast(' ') + "…"
    }

    /** The player named before "(Club)" in the text: "Attempt missed. Sander Berge (Fulham) …" → "Berge". */
    fun nameFromText(text: String): String? {
        val m = Regex("(?:^|[.!] )([\\p{L}'’\\-]+(?: [\\p{L}'’\\-]+){0,3}) \\(").find(text) ?: return null
        return m.groupValues[1].trim().split(' ').last().takeIf { it.isNotEmpty() }
    }

    /** "Substitution, Fulham. Tom Cairney replaces Ryan Sessegnon." → ("Cairney", "Sessegnon"). */
    private fun subNames(text: String): Pair<String, String>? {
        val m = Regex("\\. (.+?) replaces (.+?)(?: because|\\.|$)").find(text) ?: return null
        return m.groupValues[1].trim().split(' ').last() to m.groupValues[2].trim().split(' ').last()
    }
}

// ---- Key events (content.md 4.5 block 5, 4.6 block 3) -----------------------------------------

sealed interface Moment {
    val key: String
    val half: Half
    val minute: Int
    val at: Instant?
    /** Ties at one minute: period starts first, period ends last. */
    val rank: Int
    val label: String get() = minuteLabel(half, minute)
}

data class GoalMoment(
    override val key: String,
    override val half: Half,
    override val minute: Int,
    override val at: Instant?,
    val clubId: String,
    val scorerId: String?,
    val scorer: String,
    val assist: String?,
    val kind: EventKind,
    val homeScore: Int,
    val awayScore: Int,
    val ruledOut: Boolean = false,
    val viaVar: Boolean = false,
) : Moment { override val rank = 1 }

data class CardMoment(
    override val key: String,
    override val half: Half,
    override val minute: Int,
    override val at: Instant?,
    val clubId: String,
    val playerId: String?,
    /** "C. Bassey", or "Fulham bench" for a staff card. */
    val name: String,
    val kind: EventKind,
    val reason: String?,
) : Moment { override val rank = 2 }

data class SubMoment(
    override val key: String,
    override val half: Half,
    override val minute: Int,
    override val at: Instant?,
    val clubId: String,
    val onId: String?,
    val on: String,
    val offId: String?,
    val off: String,
    val injury: Boolean,
    /** MOMENTUM's `subReason` in lower case ("tactical", "injury"), "injury" from the commentary without it. */
    val reason: String? = null,
) : Moment {
    override val rank = 3
    /** §2.3: a second-half change at 45 is a half-time change, "46'". */
    override val label: String get() = if (half == Half.Second && minute <= 45) "46'" else minuteLabel(half, minute)
}

enum class NoteKind { Var, Woodwork, PenaltyWon, PenaltySaved, PenaltyMissed, Added }

data class NoteMoment(
    override val key: String,
    override val half: Half,
    override val minute: Int,
    override val at: Instant?,
    val kind: NoteKind,
    val clubId: String?,
    val text: String,
) : Moment { override val rank = 2 }

enum class PeriodKind { KickOff, HalfTime, FullTime }

data class PeriodMoment(
    override val key: String,
    override val half: Half,
    override val minute: Int,
    override val at: Instant?,
    val kind: PeriodKind,
    /** "Half-time · 0–1", "Full time · 1–1", "Kick-off". */
    val text: String,
) : Moment { override val rank = if (kind == PeriodKind.KickOff) 0 else 9 }

object KeyMoments {

    /**
     * Every key moment in §2.3 order (period, minute, timestamp): goals with assist and running score, cards with
     * MOMENTUM's reason, subs with the injury flag, VAR, woodwork, penalties, added time, and period chips.
     * [ruledOut] goals stay, struck through (§2.3).
     */
    fun of(
        match: Match,
        events: List<MatchEvent>,
        momentum: MomentumFacts,
        commentary: List<CommentaryLine>,
        names: MatchNames,
        phase: Phase,
        ruledOut: List<MatchEvent> = emptyList(),
    ): List<Moment> {
        if (!match.started) return emptyList()
        val periodTwo = momentum.periods.firstOrNull { it.id == 2 }?.start
        val out = ArrayList<Moment>()
        val all = Derive.withSecondYellows(events.sortedWith(compareBy({ it.half }, { it.minute })))
        val goals = (all.filter { it.isGoal }.map { it to false } + ruledOut.map { it to true })
            .sortedWith(compareBy({ it.first.half }, { it.first.minute }))
        var h = 0
        var a = 0
        val varText = commentary.any { it.type == "contentious referee decisions" || Regex("\\bVAR\\b").containsMatchIn(it.text) }
        goals.forEach { (e, out_) ->
            if (!out_) { if (e.clubId == match.home.club.id) h++ else a++ }
            val mg = momentum.goals.firstOrNull { it.scorerId == e.playerId && it.half == e.half && kotlin.math.abs(it.minute - e.minute) <= 1 }
            out += GoalMoment(
                key = e.key + if (out_) ":out" else "",
                half = e.half,
                minute = e.minute,
                at = mg?.at,
                clubId = e.clubId,
                scorerId = e.playerId,
                scorer = e.player?.display?.takeIf(String::isNotBlank) ?: names.full(e.playerId) ?: mg?.scorerName ?: clubOf(match, e.clubId).shortName,
                assist = e.otherId?.let { names.full(it) ?: e.other?.display } ?: mg?.assistName,
                kind = e.kind,
                homeScore = h,
                awayScore = a,
                ruledOut = out_,
                viaVar = out_ && varText,
            )
        }
        all.filter { it.isCard }.forEach { e ->
            val mc = momentum.cards.firstOrNull { it.playerId == e.playerId && it.half == e.half && kotlin.math.abs(it.minute - e.minute) <= 1 }
            out += CardMoment(
                key = e.key, half = e.half, minute = e.minute, at = mc?.at, clubId = e.clubId, playerId = e.playerId,
                name = if (e.playerId == null) "${clubOf(match, e.clubId).shortName} bench" else names.initialled(e.playerId) ?: e.player?.short ?: mc?.playerName ?: "",
                kind = e.kind,
                reason = mc?.reason,
            )
        }
        all.filter { it.kind == EventKind.Substitution }.forEach { e ->
            val ms = momentum.subs.firstOrNull { it.onId == e.playerId }
            val text = commentary.firstOrNull { it.type == "substitution" && it.player1 == e.playerId }?.text.orEmpty()
            out += SubMoment(
                key = e.key, half = e.half, minute = e.minute, at = ms?.at, clubId = e.clubId,
                onId = e.playerId, on = names.initialled(e.playerId) ?: e.player?.short ?: ms?.onName ?: "",
                offId = e.otherId, off = names.initialled(e.otherId) ?: e.other?.short ?: ms?.offName ?: "",
                injury = ms?.injury == true || text.contains("because of an injury", ignoreCase = true),
                reason = ms?.reason?.lowercase()
                    ?: "injury".takeIf { text.contains("because of an injury", ignoreCase = true) },
            )
        }
        commentary.forEach { c ->
            val minute = c.minuteValue ?: return@forEach
            val half = if (periodTwo != null && c.at != null) (if (c.at.isBefore(periodTwo)) Half.First else Half.Second)
            else if (minute > 45 && c.time?.startsWith("45'+") != true) Half.Second else Half.First
            val club = c.team1
            val note = when {
                c.type == "contentious referee decisions" || (Regex("\\bVAR\\b").containsMatchIn(c.text) && c.type !in setOf("goal", "penalty goal", "own goal")) ->
                    NoteKind.Var to NowLines.firstSentence(c.text, 140)
                c.type == "post" -> NoteKind.Woodwork to "${names.surname(c.player1) ?: NowLines.nameFromText(c.text) ?: ""} hits the woodwork".trim()
                c.type == "penalty won" -> NoteKind.PenaltyWon to "Penalty to ${NowLines.clubOf(match, club)?.shortName ?: ""}".trim()
                c.type == "penalty saved" -> NoteKind.PenaltySaved to "Penalty saved · ${names.surname(c.player1) ?: NowLines.nameFromText(c.text) ?: ""}".trimEnd(' ', '·')
                c.type.startsWith("penalty miss") -> NoteKind.PenaltyMissed to "Penalty missed · ${names.surname(c.player1) ?: NowLines.nameFromText(c.text) ?: ""}".trimEnd(' ', '·')
                c.type == "added time" -> Regex("(\\d+) minutes?").find(c.text)?.groupValues?.get(1)?.let { NoteKind.Added to "+$it added" }
                else -> null
            } ?: return@forEach
            out += NoteMoment("note:${c.key}", half, minute, c.at, note.first, if (note.first == NoteKind.Added || note.first == NoteKind.Var) null else club, note.second)
        }
        out += PeriodMoment("period:ko", Half.First, 0, null, PeriodKind.KickOff, "Kick-off")
        val htReached = phase == Phase.HalfTime || phase == Phase.SecondHalf || phase.finished ||
            (phase == Phase.Abandoned && (match.half == Half.Second || (match.clockMinutes ?: 0) > 45))
        if (htReached) {
            val hh = match.home.halfTimeScore ?: if (phase == Phase.HalfTime) match.home.score else null
            val ha = match.away.halfTimeScore ?: if (phase == Phase.HalfTime) match.away.score else null
            val score = if (hh != null && ha != null) " · $hh–$ha" else ""
            out += PeriodMoment("period:ht", Half.First, 999, momentum.firstHalfEnd, PeriodKind.HalfTime, "Half-time$score")
        }
        if (phase.finished) {
            out += PeriodMoment("period:ft", Half.Second, 9999, momentum.fullTime, PeriodKind.FullTime, "Full time · ${match.home.score ?: 0}–${match.away.score ?: 0}")
        }
        return out.sortedWith(compareBy<Moment>({ it.half }, { it.minute }, { it.rank }, { it.at ?: Instant.MIN }))
    }

    /** Folded after FT (4.6 block 3): yellows, non-injury subs, woodwork and added time sit under "Show all". */
    fun folded(m: Moment): Boolean = when (m) {
        is CardMoment -> m.kind == EventKind.YellowCard
        is SubMoment -> !m.injury
        is NoteMoment -> m.kind == NoteKind.Woodwork || m.kind == NoteKind.Added
        else -> false
    }

    private fun clubOf(match: Match, id: String) = if (id == match.home.club.id) match.home.club else match.away.club
}

// ---- Match-level derivations ----------------------------------------------------------------------

object CentreDerive {

    /** The Stats tab's trigger (4.2): the first non-zero shots, corners, fouls or xG (missing and 0.0 count as 0). */
    fun statsTriggered(stats: List<TeamStat>): Boolean =
        stats.any { it.key in setOf("totalScoringAtt", "wonCorners", "fkFoulLost", "expectedGoals") && (it.home > 0.0 || it.away > 0.0) }

    /**
     * The Momentum rule (A.2): "{Club} on top · last 10 min" when the sign of the last 10 entries favoured that club
     * at least 7 times. Never before 10 entries.
     */
    fun momentumCaption(points: List<ThreatPoint>, match: Match): String? {
        if (points.size < 10) return null
        val last = points.takeLast(10)
        val home = last.count { it.combined > 0f }
        val away = last.count { it.combined < 0f }
        return when {
            home >= 7 -> "${match.home.club.shortName} on top · last 10 min"
            away >= 7 -> "${match.away.club.shortName} on top · last 10 min"
            else -> null
        }
    }

    /**
     * The header wave's amplitude (design.md 342): lerp(0.25, 1, mean |Home − Away| over the last 5 minutes ÷ the
     * match maximum). 1 when MOMENTUM has nothing yet, so the wave never looks stalled for want of data.
     */
    fun waveAmplitude(points: List<ThreatPoint>): Float {
        if (points.isEmpty()) return 1f
        val max = points.maxOf { kotlin.math.abs(it.combined) }
        if (max <= 0f) return 0.25f
        val last = points.takeLast(5)
        val mean = last.map { kotlin.math.abs(it.combined) }.average().toFloat()
        return 0.25f + 0.75f * (mean / max).coerceIn(0f, 1f)
    }

    /** Threat share (A.2) over [half]: "Spurs 62% of the threat", naming the side with the larger share. */
    fun threatShare(points: List<ThreatPoint>, half: Half, match: Match): String? {
        val p = points.filter { it.half == half }
        val h = p.sumOf { it.home.toDouble() }
        val a = p.sumOf { it.away.toDouble() }
        if (h + a <= 0.0) return null
        val share = h / (h + a)
        val (club, pct) = if (share >= 0.5) match.home.club to share else match.away.club to 1 - share
        return "${club.shortName} ${kotlin.math.round(pct * 100).toInt()}% of the threat"
    }

    /** "Off injured: Odobert 34'" for the injury substitutions so far (A.6), or null. */
    fun offInjured(subs: List<MomentumSub>, names: MatchNames): String? {
        val injured = subs.filter { it.injury }
        if (injured.isEmpty()) return null
        return "Off injured: " + injured.joinToString(", ") { s ->
            val minute = if (s.half == Half.Second && s.minute <= 45) "46'" else minuteLabel(s.half, s.minute)
            "${names.surname(s.offId) ?: s.offName?.substringAfter(". ") ?: ""} $minute".trim()
        }
    }

    /**
     * Header lines per side (4.1): goals by player ("Muniz 21'", "(pen)", "(og)"; own goals under the benefiting
     * side, as EVENTS lists them), then red cards ("Bassey 58'"). Returns (home, away); each line flags a red.
     */
    fun scorerLines(match: Match, events: List<MatchEvent>, names: MatchNames): Pair<List<ScorerLine>, List<ScorerLine>> {
        fun side(clubId: String): List<ScorerLine> {
            val es = Derive.withSecondYellows(events).filter { it.clubId == clubId }
            val goals = es.filter { it.isGoal }.sortedWith(compareBy({ it.half }, { it.minute }))
                .groupBy { it.playerId to it.kind.takeIf { k -> k == EventKind.OwnGoal } }
                .map { (_, gs) ->
                    val g = gs.first()
                    val who = names.surname(g.playerId) ?: g.player?.let(MatchNames::surname)
                    val minutes = gs.joinToString(", ") { e ->
                        e.label + when (e.kind) { EventKind.PenaltyGoal -> " (pen)"; EventKind.OwnGoal -> " (og)"; else -> "" }
                    }
                    ScorerLine(
                        listOfNotNull(who, minutes).joinToString(" "), red = false, first = gs.first().half to gs.first().minute,
                        key = "goal:$clubId:${g.playerId ?: who}:${if (g.kind == EventKind.OwnGoal) "og" else ""}", name = who, minutes = minutes,
                    )
                }
            val reds = es.filter { it.isRed }.map { e ->
                val who = names.surname(e.playerId) ?: e.player?.let(MatchNames::surname)
                ScorerLine(
                    listOfNotNull(who, e.label).joinToString(" "), red = true, first = e.half to e.minute,
                    key = "red:$clubId:${e.playerId ?: who}", name = who, minutes = e.label,
                )
            }
            return goals + reds
        }
        return side(match.home.club.id) to side(match.away.club.id)
    }

    /**
     * Starting XIs as text (4.5 block 2): per side, the formation and surnames by line, goalkeeper first, with the
     * starters who weren't in [lastXi] marked new.
     */
    fun xiText(lineup: Lineup?, lastXi: Set<String>?): XiText? {
        val l = lineup ?: return null
        if (l.starters.size < 11) return null
        val lines = l.lines.map { line -> line.map { p -> XiName(MatchNames.surname(p.ref.name), p.ref.id, lastXi != null && p.ref.id !in lastXi) } }
        return XiText(l.clubId, l.formation, lines, lastXi?.let { prev -> l.starters.count { it.ref.id !in prev } })
    }
}

/**
 * One header line: [text] whole ("Muniz 21', 34'"), or [name] and [minutes] apart so a second goal animates only
 * the minutes. [key] is the player and side (stable as his minutes grow).
 */
data class ScorerLine(
    val text: String,
    val red: Boolean,
    val first: Pair<Half, Int>,
    val key: String = text,
    val name: String? = null,
    val minutes: String? = null,
)

data class XiName(val surname: String, val playerId: String, val new: Boolean)

data class XiText(val clubId: String, val formation: String?, val lines: List<List<XiName>>, val changes: Int?)
