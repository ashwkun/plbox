package com.plbox.app.live

import com.plbox.app.data.Alert
import com.plbox.app.data.Fpl
import com.plbox.app.data.MatchCentre
import com.plbox.app.model.EventKind
import com.plbox.app.model.Half
import com.plbox.app.model.Lineup
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.MatchState
import com.plbox.app.model.PersonName
import com.plbox.app.model.PlayerRef
import com.plbox.app.model.minuteLabel
import kotlinx.serialization.Serializable
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** A goal the engine has alerted (or folded in silently), numbered by the match's goal counter. */
@Serializable
data class GoalRecord(
    val n: Int,
    val clubId: String,
    /** The score after this goal, home–away. */
    val home: Int,
    val away: Int,
    val second: Boolean,
    val minute: Int,
    val eventKey: String? = null,
    val playerId: String? = null,
    val scorer: String? = null,
    val assist: String? = null,
    val kind: String? = null,
    val ruledOut: Boolean = false,
    /** Polls in a row this goal's EVENTS entry was missing. */
    val missing: Int = 0,
) {
    val half get() = if (second) Half.Second else Half.First
    val label get() = minuteLabel(half, minute)
    val eventKind get() = kind?.let { k -> EventKind.entries.firstOrNull { it.name == k } }
}

/** A red card counted from MATCH `redCards`, named once EVENTS has it. */
@Serializable
data class RedRecord(
    val home: Boolean,
    val count: Int,
    val clubId: String,
    val second: Boolean,
    val minute: Int,
    val playerId: String? = null,
    val name: String? = null,
    val secondYellow: Boolean = false,
    val eventKey: String? = null,
) {
    val label get() = minuteLabel(if (second) Half.Second else Half.First, minute)
    /** EVENTS showed the rise was a staff card: never alerted, never listed. */
    val staff get() = eventKey != null && playerId == null
}

/** A `penalty won` commentary entry, held one poll before it posts. */
@Serializable
data class PenRecord(
    val n: Int,
    val clubId: String,
    val wonBy: String? = null,
    val minute: String,
    val seenPoll: Int,
    val at: Long? = null,
    val posted: Boolean = false,
    val outcome: String? = null,
)

/** Everything the engine remembers about one match between polls (content.md 6.5 "Keys"), persisted as JSON. */
@Serializable
data class MatchAlertState(
    val attached: Boolean = false,
    val polls: Int = 0,
    val counter: Int = 0,
    val home: Int = 0,
    val away: Int = 0,
    val goals: List<GoalRecord> = emptyList(),
    val reds: List<RedRecord> = emptyList(),
    val pens: List<PenRecord> = emptyList(),
    val calls: Set<String> = emptySet(),
    /** Tags currently in the shade. */
    val posted: Set<String> = emptySet(),
    val flags: Set<String> = emptySet(),
    /** BanWatch PreCount: each followed player's FPL yellows, frozen at S3. */
    val preYellows: Map<String, Int> = emptyMap(),
    val banLines: Map<String, String> = emptyMap(),
    /** The last FT text and lines, for silent rewrites. */
    val ftCopy: String? = null,
    /** The Live Update's tracker never moves backwards. */
    val progress: Int = 0,
    /** The last first-half clock seen, the fallback for the first half's real length. */
    val firstHalfClock: Int = 0,
    /**
     * The Live Update was swiped away when [liveMark] was this: it stays away until something new happens (kick-off,
     * a goal, a red card, half-time). Unpin sets [Int.MAX_VALUE]: away until the match is opened in the app, which
     * clears it.
     */
    val liveHiddenUntil: Int? = null,
) {
    fun has(flag: String) = flag in flags

    /** What has happened that brings a swiped-away Live Update back: kick-off, goals, red cards, half-time. */
    val liveMark: Int get() = goals.size + reds.size + (if (has("ko")) 1 else 0) + (if (has("ht")) 1 else 0)

    val liveHidden: Boolean get() = liveHiddenUntil != null && liveMark <= liveHiddenUntil
}

/**
 * The notification catalogue of content.md 6.3 and the lifecycle of 6.5, as one pure step: the previous
 * [MatchAlertState], this poll's [MatchSnapshot] and the user's [AlertScope] in; the operations to perform and the
 * next state out. [MatchNotifier] only renders; [LiveMatchService] only fetches and stores.
 */
object AlertEngine {
    /** Events older than this when first seen are folded in silently (content.md 6.5 catch-up). */
    const val CATCH_UP_MIN = 10

    class Result(val ops: List<AlertOp>, val state: MatchAlertState)

    fun step(prev: MatchAlertState, snap: MatchSnapshot, scope: AlertScope, zone: ZoneId): Result =
        Step(prev, snap, scope, zone).run()

    /** Which side's view the copy takes: the main club, else a followed club, else none (a belled match). */
    fun focusClub(m: Match, scope: AlertScope): String? = when {
        scope.main != null && m.involves(scope.main) -> scope.main
        m.home.club.id in scope.followed -> m.home.club.id
        m.away.club.id in scope.followed -> m.away.club.id
        else -> null
    }

    /**
     * Is this row on for this match? Followed clubs' matches follow the row; belled matches follow the row only
     * for the rows content.md 6.1 turns on for them (goals, reds, FT, fixture changes, live score).
     */
    fun allowed(row: Alert, m: Match, scope: AlertScope, ft: Boolean = false): Boolean {
        if (!scope.on(row)) return false
        if (focusClub(m, scope) != null) return true
        return when (row) {
            Alert.Goals, Alert.Cards, Alert.Fixtures -> true
            Alert.Results -> ft
            else -> false
        }
    }

    /** Minutes on one timeline (the break counts 15), so an event's age is a subtraction. */
    internal fun timeline(half: Half, minute: Int) = if (half == Half.First) minute else minute + 15

    internal fun nowOnTimeline(m: Match): Int = when (m.state) {
        MatchState.HalfTime -> 52
        MatchState.FullTime -> 120
        MatchState.Live -> timeline(m.half ?: if ((m.clockMinutes ?: 0) > 45) Half.Second else Half.First, m.clockMinutes ?: 0)
        else -> 0
    }

    /** When the match ended: MOMENTUM's second period end, else kick-off + 115 min. */
    fun fullTimeAt(snap: MatchSnapshot): Instant =
        snap.notes?.periods?.filter { it.id == 2 }?.firstNotNullOfOrNull { it.end }
            ?: snap.periods.getOrNull(1)?.end
            ?: snap.match.kickoff.plus(Duration.ofMinutes(115))

    /** Commentary that mentions VAR near the latest goal: "Goal ruled out · … · VAR". */
    internal fun mentionsVar(calls: List<Call>?) = calls.orEmpty().any {
        it.kind == "contentious referee decisions" || it.text.contains("VAR", ignoreCase = false)
    }

    /** The added time announced for a half, from MOMENTUM or the `added time` commentary entry. */
    fun announced(snap: MatchSnapshot, half: Half): Int? {
        val id = if (half == Half.First) 1 else 2
        snap.notes?.periods?.firstOrNull { it.id == id }?.announcedMin?.let { return it }
        snap.periods.firstOrNull { it.id == id }?.injuryMinutes?.let { return it }
        val call = snap.calls.orEmpty().filter { it.kind == "added time" }.firstOrNull { c ->
            val t = c.time.orEmpty()
            if (half == Half.First) t.startsWith("45") else t.startsWith("90")
        } ?: return null
        return Regex("(\\d+) minute").find(call.text)?.groupValues?.get(1)?.toIntOrNull()
    }

    fun names(snap: MatchSnapshot): Map<String, PersonName> =
        listOfNotNull(snap.homeLineup, snap.awayLineup).flatMap { it.starters + it.bench }.associate { it.ref.id to it.ref.name }

    /** The alerts the Match centre already shows while it is on screen. */
    private val ON_SCREEN = listOf("goal:", "red:", "pen:")

    private class Step(prev: MatchAlertState, val snap: MatchSnapshot, val scope: AlertScope, val zone: ZoneId) {
        var s = prev.copy(polls = prev.polls + 1)
        val m = snap.match
        val ops = mutableListOf<AlertOp>()
        val focus = focusClub(m, scope)
        val link = "plbox://match/${m.id}"
        val names = names(snap)
        val now = snap.now
        /** Posts made this poll that would alert; only the last one keeps its sound (content.md 6.5 "Same poll"). */
        val loud = mutableListOf<Int>()
        var firstSight = false

        fun post(spec: AlertSpec, alert: Boolean) {
            // "Mute this match": every row is silenced except Live score; FT still posts, without sound.
            if (scope.muted && !spec.tag.startsWith("ft:")) return
            // The match is on screen (VisibleMatch): its goals, reds and penalties land silently, no heads-up; the
            // screen's own goal banner says it.
            val onScreen = scope.visible && ON_SCREEN.any { spec.tag.startsWith(it) }
            val silent = spec.silent || !alert || scope.muted || onScreen
            ops += AlertOp.Post(spec.copy(silent = silent))
            if (!silent) loud += ops.lastIndex
            if (spec.tag.isNotEmpty()) s = s.copy(posted = s.posted + spec.tag)
        }

        fun cancel(tag: String) {
            if (tag in s.posted) {
                ops += AlertOp.Cancel(tag)
                s = s.copy(posted = s.posted - tag)
            }
        }

        fun flag(f: String) {
            s = s.copy(flags = s.flags + f)
        }

        fun age(half: Half, minute: Int) = nowOnTimeline(m) - timeline(half, minute)

        fun run(): Result {
            firstSight = !s.attached
            val first = firstSight
            s = s.copy(attached = true)
            when {
                m.abandoned -> abandoned()
                m.state == MatchState.Postponed -> postponed()
                else -> {
                    if (first && m.started) attach()
                    lineups()
                    kickoff()
                    reds()
                    penalties()
                    goals()
                    bans()
                    halfTime()
                    fullTime()
                    highlights()
                    summary()
                }
            }
            // Only the last alerting post of this poll keeps its sound.
            loud.dropLast(1).forEach { i ->
                val op = ops[i] as AlertOp.Post
                ops[i] = op.copy(spec = op.spec.copy(silent = true))
            }
            if (m.state == MatchState.Live && m.half != Half.Second) {
                s = s.copy(firstHalfClock = maxOf(s.firstHalfClock, m.clockMinutes ?: 0))
            }
            return Result(ops, s)
        }

        /** First sight of a match already under way: what happened earlier is known, not news. */
        fun attach() {
            if (age(Half.First, 1) > CATCH_UP_MIN) flag("ko")
            if (m.state == MatchState.FullTime || (m.state == MatchState.Live && m.half == Half.Second)) flag("ht")
            if (snap.homeLineup != null || snap.awayLineup != null) flag("xi")
            s = s.copy(calls = s.calls + snap.calls.orEmpty().filter { c -> c.at == null || Duration.between(c.at, now).toMinutes() > CATCH_UP_MIN }.map(::callId))
        }

        // ---- Line-ups ----

        fun lineups() {
            val homeXi = snap.homeLineup?.takeIf { it.starters.size >= 11 }
            val awayXi = snap.awayLineup?.takeIf { it.starters.size >= 11 }
            if (m.started) {
                if (homeXi != null || awayXi != null) flag("xi")
                return
            }
            // BanWatch: PreCount is frozen once the match reaches S3.
            if ((homeXi != null || awayXi != null) && s.preYellows.isEmpty() && snap.fpl != null) {
                val clubs = scope.followed.filter { m.involves(it) }
                s = s.copy(preYellows = snap.fpl.values.filter { it.clubId in clubs }.associate { it.playerId to it.yellows })
            }
            val club = focus ?: return
            if (!allowed(Alert.Lineups, m, scope)) return
            val mine = if (m.isHome(club)) homeXi else awayXi
            val theirs = if (m.isHome(club)) awayXi else homeXi
            val last = if (m.isHome(club)) snap.homeLastXi else snap.awayLastXi
            val theirLast = if (m.isHome(club)) snap.awayLastXi else snap.homeLastXi
            if (mine == null) return
            if (s.has("xi") && (theirs == null || s.has("xi:opp"))) return
            val played = snap.table?.rows?.firstOrNull { it.clubId == club }?.played
            val spec = lineupsSpec(m, club, mine, last, theirs, theirLast, snap.fpl, snap.boot, played, snap.now, snap.squads[club].orEmpty())
            post(spec.copy(onlyAlertOnce = s.has("xi")), alert = !s.has("xi"))
            flag("xi")
            if (theirs != null) flag("xi:opp")
        }

        // ---- Kick-off ----

        fun kickoff() {
            if (!m.started || s.has("ko")) return
            flag("ko")
            // Cancelled at the first goal anyway: a kick-off first seen after a goal never posts.
            val goalsIn = (m.home.score ?: 0) + (m.away.score ?: 0) > 0
            if (!allowed(Alert.Kickoff, m, scope) || m.state != MatchState.Live || s.goals.isNotEmpty() || goalsIn) return
            val club = focus ?: m.home.club.id
            post(
                AlertSpec(
                    tag = "ko:${m.id}", channel = Channels.EVENTS, title = AlertCopy.kickoffTitle(m),
                    text = AlertCopy.kickoffText(m.venue, snap.referee), matchId = m.id, link = "$link?section=live",
                    icon = LargeIcon(club), colourClub = club, at = m.kickoff,
                ),
                alert = age(Half.First, 1) <= CATCH_UP_MIN,
            )
        }

        // ---- Goals ----

        fun goals() {
            val h = m.home.score ?: return
            val a = m.away.score ?: return
            val events = snap.events
            var goals = s.goals
            val varCall = mentionsVar(snap.calls)

            // A side's score went down: its latest alerted goal was ruled out.
            for (home in listOf(true, false)) {
                val was = if (home) s.home else s.away
                val isNow = if (home) h else a
                repeat((was - isNow).coerceAtLeast(0)) {
                    val club = if (home) m.home.club.id else m.away.club.id
                    val g = goals.lastOrNull { it.clubId == club && !it.ruledOut } ?: return@repeat
                    goals = goals.map { if (it.n == g.n) it.copy(ruledOut = true) else it }
                    ruledOut(g.copy(ruledOut = true), varCall)
                }
            }

            // An alerted goal missing from EVENTS for two polls is ruled out too.
            if (events != null) {
                val keys = events.filter { it.isGoal }.map { it.key }.toSet()
                goals = goals.map { g ->
                    if (g.ruledOut || g.eventKey == null) g
                    else if (g.eventKey in keys) g.copy(missing = 0)
                    else g.copy(missing = g.missing + 1)
                }
                goals.filter { !it.ruledOut && it.missing >= 2 }.forEach { g ->
                    val club = g.clubId
                    val listed = events.count { it.isGoal && it.clubId == club }
                    val counted = goals.count { it.clubId == club && !it.ruledOut }
                    if (listed < counted) {
                        goals = goals.map { if (it.n == g.n) it.copy(ruledOut = true) else it }
                        ruledOut(g.copy(ruledOut = true), varCall)
                    }
                }
            }

            // New goals: the score rose. Name them from EVENTS goals no record holds yet.
            val matched = goals.mapNotNull { it.eventKey }.toSet()
            val unmatched = events.orEmpty().filter { it.isGoal && it.key !in matched }
            val fresh = mutableListOf<Pair<String, MatchEvent?>>()
            for (home in listOf(true, false)) {
                val club = if (home) m.home.club.id else m.away.club.id
                val was = if (home) s.home else s.away
                val isNow = if (home) h else a
                val n = (isNow - was).coerceAtLeast(0)
                if (n == 0) continue
                val candidates = unmatched.filter { it.clubId == club }.takeLast(n)
                repeat(n - candidates.size) { fresh += club to null }
                candidates.forEach { fresh += club to it }
            }
            val ordered = fresh.sortedWith(compareBy({ it.second == null }, { it.second?.let { e -> timeline(e.half, e.minute) } ?: 0 }))
            var curH = s.home.coerceAtMost(h)
            var curA = s.away.coerceAtMost(a)
            var counter = s.counter
            val clockHalf = m.half ?: if ((m.clockMinutes ?: 0) > 45) Half.Second else Half.First
            for ((club, e) in ordered) {
                val home = club == m.home.club.id
                val before = curH to curA
                if (home) curH++ else curA++
                counter++
                val half = e?.half ?: clockHalf
                val minute = e?.minute ?: (m.clockMinutes ?: 0)
                val rec = GoalRecord(
                    n = counter, clubId = club, home = curH, away = curA, second = half == Half.Second, minute = minute,
                    eventKey = e?.key, playerId = e?.playerId, scorer = AlertCopy.player(e?.player ?: e?.playerId?.let(names::get)),
                    assist = AlertCopy.player(e?.other ?: e?.otherId?.let(names::get)), kind = e?.kind?.name,
                )
                goals = goals + rec
                // A match first seen at full time posts only its FT notification.
                if (allowed(Alert.Goals, m, scope) && !m.isFinished) {
                    // On first sight a goal EVENTS can't place may be long past: fold it in silently.
                    post(goalSpec(rec, before), alert = age(half, minute) <= CATCH_UP_MIN && !(firstSight && e == null))
                }
            }
            if (ordered.isNotEmpty()) cancel("ko:${m.id}")
            s = s.copy(goals = goals, counter = counter, home = h, away = a)

            // A goal posted before EVENTS named its scorer: fill it in silently under the same tag.
            val held = s.goals.mapNotNull { it.eventKey }.toSet()
            val spare = events.orEmpty().filter { it.isGoal && it.key !in held }.toMutableList()
            s = s.copy(
                goals = s.goals.map { g ->
                    if (g.eventKey != null || g.ruledOut) return@map g
                    val e = spare.firstOrNull { it.clubId == g.clubId } ?: return@map g
                    spare.remove(e)
                    val named = g.copy(
                        eventKey = e.key, playerId = e.playerId, second = e.half == Half.Second, minute = e.minute,
                        scorer = AlertCopy.player(e.player ?: e.playerId?.let(names::get)),
                        assist = AlertCopy.player(e.other ?: e.otherId?.let(names::get)), kind = e.kind.name,
                    )
                    val tag = "goal:${m.id}:${g.n}"
                    if (tag in s.posted) post(goalSpec(named, beforeOf(named)).copy(onlyAlertOnce = true), alert = false)
                    named
                },
            )
        }

        fun beforeOf(g: GoalRecord) = if (g.clubId == m.home.club.id) (g.home - 1) to g.away else g.home to (g.away - 1)

        fun goalSpec(g: GoalRecord, before: Pair<Int, Int>): AlertSpec {
            val home = g.clubId == m.home.club.id
            val club = if (home) m.home.club else m.away.club
            val mine = if (home) before.first to before.second else before.second to before.first
            val after = if (home) g.home to g.away else g.away to g.home
            val phrase = AlertCopy.phrase(AlertCopy.name(club), mine, after, AlertCopy.isLate(g.half, g.minute))
            val text = AlertCopy.goalText(
                phrase, g.eventKind, g.scorer?.let { PersonName("", "", it) }, g.label, g.assist?.let { PersonName("", "", it) },
            )
            val stands = standsLine()
            return AlertSpec(
                tag = "goal:${m.id}:${g.n}", channel = Channels.GOALS, title = AlertCopy.scoreLine(m, g.home, g.away),
                text = text, lines = if (stands != null) listOf(text, stands) else emptyList(), matchId = m.id,
                link = "$link?section=live", actions = listOf(AlertAction.Mute(m.id)),
                icon = LargeIcon(club.id, g.playerId.takeIf { g.kind != EventKind.OwnGoal.name }), colourClub = club.id,
            )
        }

        fun ruledOut(g: GoalRecord, varCall: Boolean) {
            val tag = "goal:${m.id}:${g.n}"
            if (!allowed(Alert.Goals, m, scope)) return
            val club = g.clubId
            post(
                AlertSpec(
                    tag = tag, channel = Channels.GOALS, title = AlertCopy.scoreLine(m),
                    text = AlertCopy.ruledOut(g.scorer?.let { PersonName("", "", it) }, g.label, varCall),
                    matchId = m.id, link = "$link?section=live", actions = listOf(AlertAction.Mute(m.id)),
                    icon = LargeIcon(club), colourClub = club,
                ),
                alert = !m.isFinished,
            )
        }

        /** "As it stands: Spurs 9th ▲2" for the followed club, only when it differs from Baseline. */
        fun standsLine(): String? {
            val club = focus ?: return null
            val ctx = context() ?: return null
            val impact = AlertTable.impact(ctx, club, m.id) ?: return null
            if (!impact.moved) return null
            return AlertCopy.asItStands(AlertCopy.name(m.sideOf(club)!!.club), impact.position, impact.baseline)
        }

        /** The table context with this poll's score for this match. */
        fun context(): TableContext? = snap.table?.let { t ->
            t.copy(today = t.today.map { if (it.id == m.id) m else it }.let { l -> if (l.any { it.id == m.id }) l else l + m })
        }

        // ---- Red cards ----

        fun reds() {
            var reds = s.reds
            val cardEvents = snap.events.orEmpty().filter { it.isRed }
            for (home in listOf(true, false)) {
                val side = if (home) m.home else m.away
                val had = reds.count { it.home == home }
                for (count in (had + 1)..side.redCards) {
                    val e = cardEvents.firstOrNull { it.clubId == side.club.id && it.key !in reds.mapNotNull { r -> r.eventKey } }
                    val half = e?.half ?: m.half ?: Half.First
                    val rec = RedRecord(
                        home = home, count = count, clubId = side.club.id, second = half == Half.Second,
                        minute = e?.minute ?: (m.clockMinutes ?: 0), playerId = e?.playerId,
                        name = AlertCopy.player(e?.player ?: e?.playerId?.let(names::get)),
                        secondYellow = e?.kind == EventKind.SecondYellow, eventKey = e?.key,
                    )
                    reds = reds + rec
                    if (allowed(Alert.Cards, m, scope) && !m.isFinished && e?.let { it.playerId == null } != true) {
                        post(redSpec(rec), alert = age(half, rec.minute) <= CATCH_UP_MIN)
                    }
                }
            }
            // Fill names in silently; a staff card (no player) is cancelled silently.
            reds = reds.map { r ->
                if (r.eventKey != null) return@map r
                val e = cardEvents.firstOrNull { it.clubId == r.clubId && it.key !in reds.mapNotNull { x -> x.eventKey } } ?: return@map r
                val tag = "red:${m.id}:${if (r.home) "home" else "away"}:${r.count}"
                if (e.playerId == null) {
                    cancel(tag)
                    return@map r.copy(eventKey = e.key)
                }
                val named = r.copy(
                    eventKey = e.key, playerId = e.playerId, name = AlertCopy.player(e.player ?: names[e.playerId]),
                    secondYellow = e.kind == EventKind.SecondYellow, second = e.half == Half.Second, minute = e.minute,
                )
                if (tag in s.posted) post(redSpec(named).copy(onlyAlertOnce = true), alert = false)
                named
            }
            s = s.copy(reds = reds)
        }

        fun redSpec(r: RedRecord): AlertSpec {
            val side = if (r.home) m.home else m.away
            return AlertSpec(
                tag = "red:${m.id}:${if (r.home) "home" else "away"}:${r.count}", channel = Channels.GOALS, title = AlertCopy.scoreLine(m),
                text = AlertCopy.redCard(AlertCopy.name(side.club), r.count, r.label, r.name?.let { PersonName("", "", it) }, r.secondYellow),
                matchId = m.id, link = "$link?section=live", actions = listOf(AlertAction.Mute(m.id)),
                icon = LargeIcon(side.club.id, r.playerId), colourClub = side.club.id,
            )
        }

        // ---- Penalties ----

        fun penalties() {
            val calls = snap.calls ?: return
            var pens = s.pens
            var seen = s.calls
            val ordered = calls.sortedWith(compareBy({ it.at }, { timelineOf(it.time) }))
            val overturn = ordered.filter { it.kind == "contentious referee decisions" && Regex("No Penalty", RegexOption.IGNORE_CASE).containsMatchIn(it.text) }
            for (c in ordered) {
                val id = callId(c)
                if (id in seen) continue
                when {
                    c.kind == "penalty won" -> {
                        val club = clubOf(c) ?: continue
                        val n = (pens.maxOfOrNull { it.n } ?: 0) + 1
                        pens = pens + PenRecord(n, club, wonBy(c), minuteOf(c.time), s.polls, c.at?.toEpochMilli())
                    }
                    c.kind == "penalty goal" -> pens.lastOrNull { it.outcome == null }?.let { p ->
                        pens = pens.map { if (it.n == p.n) it.copy(outcome = "goal") else it }
                        cancel(penTag(p))
                    }
                    c.kind == "penalty saved" || c.kind.startsWith("penalty miss") -> pens.lastOrNull { it.outcome == null }?.let { p ->
                        val saved = c.kind == "penalty saved"
                        pens = pens.map { if (it.n == p.n) it.copy(outcome = if (saved) "saved" else "missed") else it }
                        if (p.posted && allowed(Alert.Penalties, m, scope)) {
                            val taker = c.player1?.let(names::get)?.let(AlertCopy::player) ?: takerFromText(c.text)
                            val text = if (saved) AlertCopy.penaltySaved(keeperAgainst(p.clubId), taker, minuteOf(c.time))
                            else AlertCopy.penaltyMissed(taker, minuteOf(c.time))
                            post(penSpec(p, text), alert = true)
                        }
                    }
                }
                seen = seen + id
            }
            // Post held penalties one poll later, unless VAR has already said no.
            pens = pens.map { p ->
                if (p.outcome != null) return@map p
                val wonAt = p.at?.let(Instant::ofEpochMilli)
                val undone = overturn.any { o -> wonAt == null || o.at == null || Duration.between(wonAt, o.at).let { !it.isNegative && it.toMinutes() < 3 } }
                when {
                    undone && p.posted -> {
                        if (allowed(Alert.Penalties, m, scope)) post(penSpec(p, AlertCopy.penaltyOverturned(p.minute)), alert = true)
                        p.copy(outcome = "overturned")
                    }
                    undone -> p.copy(outcome = "overturned")
                    !p.posted && s.polls > p.seenPoll -> {
                        val fresh = wonAt == null || Duration.between(wonAt, now).toMinutes() <= CATCH_UP_MIN
                        if (allowed(Alert.Penalties, m, scope) && !m.isFinished) {
                            val club = m.sideOf(p.clubId)!!.club
                            post(penSpec(p, AlertCopy.penaltyAwarded(AlertCopy.name(club), p.wonBy, p.minute)), alert = fresh)
                        }
                        p.copy(posted = true)
                    }
                    else -> p
                }
            }
            s = s.copy(pens = pens, calls = seen)
        }

        fun penTag(p: PenRecord) = "pen:${m.id}:${p.n}"

        fun penSpec(p: PenRecord, text: String) = AlertSpec(
            tag = penTag(p), channel = Channels.GOALS, title = AlertCopy.scoreLine(m), text = text, matchId = m.id,
            link = "$link?section=live", actions = listOf(AlertAction.Mute(m.id)), icon = LargeIcon(p.clubId), colourClub = p.clubId,
        )

        fun clubOf(c: Call): String? = c.team1?.takeIf { m.involves(it) } ?: listOf(m.home.club, m.away.club).firstOrNull { club ->
            c.text.contains(club.name, ignoreCase = true) || c.text.contains(club.shortName, ignoreCase = true)
        }?.id

        fun wonBy(c: Call): String? = c.player1?.let(names::get)?.let(AlertCopy::player)
            ?: Regex("\\. (.+?) draws a foul").find(c.text)?.groupValues?.get(1)?.trim()?.split(' ')?.last()

        fun takerFromText(text: String): String? = Regex("[.!] ([^.!(]+?) \\(").find(text)?.groupValues?.get(1)?.trim()?.split(' ')?.last()

        fun keeperAgainst(clubId: String): String? {
            val l: Lineup? = if (clubId == m.home.club.id) snap.awayLineup else snap.homeLineup
            return AlertCopy.player(l?.lines?.firstOrNull()?.firstOrNull()?.ref?.name)
        }

        // ---- Bans (BanWatch) ----

        fun bans() {
            if (s.preYellows.isEmpty() || !m.started) return
            val events = snap.events ?: return
            val sentOff = events.filter { it.kind == EventKind.SecondYellow }.mapNotNull { it.playerId }.toSet()
            for ((player, pre) in s.preYellows) {
                if (player in sentOff) continue
                val booked = events.filter { it.kind == EventKind.YellowCard && it.playerId == player }
                if (booked.isEmpty()) continue
                val live = pre + booked.size
                val club = booked.first().clubId
                val number = snap.clubMatchNumber[club] ?: 19
                val threshold = when {
                    number <= 19 && pre < 5 -> 5
                    number <= 32 && pre < 10 -> 10
                    else -> 15
                }
                if (pre >= threshold || live < threshold || "ban:$player" in s.flags) continue
                flag("ban:$player")
                val matches = threshold / 5
                val name = AlertCopy.player(names[player] ?: booked.first().player) ?: snap.fpl?.get(player)?.name ?: continue
                val next = snap.next[club]?.opponentOf(club)?.club?.let(AlertCopy::name)
                s = s.copy(banLines = s.banLines + (player to AlertCopy.banLine(name, matches, next, threshold)))
                if (!allowed(Alert.TeamNews, m, scope)) continue
                post(
                    AlertSpec(
                        tag = "ban:$player", channel = Channels.NEWS, title = AlertCopy.banTitle(name, matches, next),
                        text = AlertCopy.banText(threshold, matches, AlertCopy.minute(booked.last())), matchId = m.id,
                        link = "plbox://player/$player", icon = LargeIcon(club, player), colourClub = club, silent = true,
                    ),
                    alert = false,
                )
            }
        }

        // ---- Half-time ----

        fun halfTime() {
            if (m.state != MatchState.HalfTime || s.has("ht")) return
            flag("ht")
            cancel("ko:${m.id}")
            if (!allowed(Alert.Results, m, scope)) return
            val goals = goalEvents()
            val xg = stat("expectedGoals")
            val shots = stat("ontargetScoringAtt")?.let { it.first.toInt() to it.second.toInt() }
            val text = AlertCopy.halfTimeText(m, goals, xg, shots)
            val lines = listOfNotNull(text, standsLine()) + injuries(Half.First)
            val htAt = snap.notes?.periods?.firstOrNull { it.id == 1 }?.end
            val fresh = htAt == null || Duration.between(htAt, now).toMinutes() <= CATCH_UP_MIN
            post(
                AlertSpec(
                    tag = "ht:${m.id}", channel = Channels.EVENTS, title = AlertCopy.halfTimeTitle(m), text = text,
                    lines = if (lines.size > 1) lines else emptyList(), matchId = m.id, link = "$link?section=live",
                    icon = LargeIcon(focus ?: m.home.club.id), colourClub = focus,
                ),
                alert = fresh,
            )
        }

        fun stat(key: String): Pair<Double, Double>? = snap.stats?.firstOrNull { it.key == key }?.let { it.home to it.away }

        /** EVENTS goals that stand, in order, with names. */
        fun goalEvents(): List<MatchEvent> {
            val out = s.goals.filter { !it.ruledOut }.map { g ->
                MatchEvent(
                    g.eventKey ?: "goal:${g.n}", g.eventKind ?: EventKind.Goal, g.half, g.minute, g.clubId, g.playerId, null,
                    player = g.scorer?.let { PersonName("", "", it) },
                )
            }
            return out.sortedBy { timeline(it.half, it.minute) }
        }

        /** "Off injured: Odobert 34'" for the followed side (MOMENTUM `subReason`). */
        fun injuries(upTo: Half?): List<String> {
            val club = focus ?: return emptyList()
            return snap.notes?.subs.orEmpty()
                .filter { it.clubId == club && it.reason.equals("Injury", true) && (upTo == null || it.periodId == 1) }
                .map { sub -> AlertCopy.offInjured(names[sub.offId], minuteLabel(if (sub.periodId == 1) Half.First else Half.Second, sub.minute)) }
        }

        // ---- Full time ----

        fun fullTime() {
            if (m.state != MatchState.FullTime) return
            val ftAt = fullTimeAt(snap)
            val age = Duration.between(ftAt, now)
            val first = !s.has("ft")
            if (first) {
                flag("ft")
                // FT is the only notification left for the match.
                s.posted.filter { t -> listOf("lineups:", "ko:", "goal:", "pen:", "red:", "ht:", "ban:").any { t.startsWith(it) } }
                    .forEach(::cancel)
                if (age >= Duration.ofHours(3)) {
                    flag("final")
                    return
                }
            }
            if (!allowed(Alert.Results, m, scope, ft = true)) return
            if (!first && "ft:${m.id}" !in s.posted) return
            if (s.has("final") && !first) return
            val spec = ftSpec()
            val copy = spec.text + "\n" + spec.lines.joinToString("\n")
            if (!first && copy == s.ftCopy) return
            val impact = focus?.let { c -> context()?.let { AlertTable.impact(it, c, m.id) } }
            if (impact?.provisional != true) flag("final")
            s = s.copy(ftCopy = copy)
            if (first) {
                post(spec, alert = !scope.muted && age.toMinutes() < CATCH_UP_MIN)
            } else {
                post(spec.copy(onlyAlertOnce = true), alert = false)
            }
        }

        fun ftSpec(): AlertSpec {
            val goals = goalEvents()
            val club = focus
            val impact = club?.let { c -> context()?.let { AlertTable.impact(it, c, m.id) } }
            val text = if (club != null) AlertCopy.fullTimeFollowed(m, club, impact) else AlertCopy.fullTimeBelled(m, goals)
            val lines = mutableListOf<String>()
            // The expanded text replaces the collapsed one, so it opens with the result for your club; for a belled
            // match the scorers lines below already are the summary, so it is not repeated.
            if (club != null) {
                lines += AlertCopy.resultWord(m, club) +
                    (impact?.let { " · " + AlertCopy.tableImpact(it.position, it.baseline, it.points, it.provisional, capital = false) }.orEmpty())
            }
            for (side in listOf(m.home, m.away)) {
                val gs = goals.filter { it.clubId == side.club.id }
                if (gs.isNotEmpty()) lines += AlertCopy.scorers(AlertCopy.name(side.club), gs)
            }
            s.reds.filter { !it.staff }.forEach { r ->
                lines += AlertCopy.redLine(r.name?.let { PersonName("", "", it) }, r.label, AlertCopy.name(if (r.clubId == m.home.club.id) m.home.club else m.away.club))
            }
            lines += s.banLines.values
            s.reds.filter { r -> r.clubId == club && r.name != null }.forEach { r ->
                val note = snap.notes?.cards?.firstOrNull { it.playerId == r.playerId }
                lines += AlertCopy.redBanLine(r.name!!, note?.type ?: if (r.secondYellow) "Y2C" else null, note?.reason)
            }
            lines += injuries(null)
            club?.let { c -> snap.next[c]?.let { lines += AlertCopy.nextLine(it, c, zone) } }
            val hl = snap.highlights?.takeIf { s.has("hl") || allowed(Alert.Highlights, m, scope) }
            val winner = when {
                (m.home.score ?: 0) > (m.away.score ?: 0) -> m.home.club.id
                (m.away.score ?: 0) > (m.home.score ?: 0) -> m.away.club.id
                else -> club ?: m.home.club.id
            }
            return AlertSpec(
                tag = "ft:${m.id}", channel = Channels.EVENTS, title = AlertCopy.fullTimeTitle(m),
                text = text + if (hl != null) AlertCopy.HIGHLIGHTS_READY else "",
                lines = if (lines.size > 1 || (club == null && lines.isNotEmpty())) lines else emptyList(), matchId = m.id, link = "$link?section=summary",
                actions = listOfNotNull(hl?.let { AlertAction.Web(AlertCopy.WATCH_HIGHLIGHTS, it) }),
                icon = LargeIcon(winner), colourClub = club ?: winner, group = "match:${m.id}",
            )
        }

        // ---- Highlights ----

        fun highlights() {
            val url = snap.highlights ?: return
            if (s.has("hl") || !m.isFinished || !allowed(Alert.Highlights, m, scope)) return
            flag("hl")
            if ("ft:${m.id}" in s.posted) {
                post(ftSpec().copy(onlyAlertOnce = true), alert = false)
            } else {
                post(
                    AlertSpec(
                        tag = "hl:${m.id}", channel = Channels.NEWS, title = AlertCopy.highlightsTitle(m), text = AlertCopy.HIGHLIGHTS_TEXT,
                        matchId = m.id, link = url, icon = LargeIcon(focus ?: m.home.club.id), colourClub = focus, silent = true,
                    ),
                    alert = false,
                )
            }
        }

        // ---- S9 ----

        fun postponed() {
            if (s.has("off")) return
            flag("off")
            s.posted.filter { it != "off:${m.id}" }.forEach(::cancel)
            if (!allowed(Alert.Fixtures, m, scope)) return
            post(
                AlertSpec(
                    tag = "off:${m.id}", channel = Channels.PREMATCH, title = AlertCopy.postponedTitle(m),
                    text = AlertCopy.postponedText(m.kickoff, null, zone), matchId = m.id, link = "$link?section=info",
                    icon = LargeIcon(focus ?: m.home.club.id), colourClub = focus,
                ),
                alert = true,
            )
        }

        fun abandoned() {
            if (s.has("off")) return
            flag("off")
            s.posted.filter { it != "off:${m.id}" }.forEach(::cancel)
            if (!allowed(Alert.Fixtures, m, scope)) return
            post(
                AlertSpec(
                    tag = "off:${m.id}", channel = Channels.EVENTS, title = AlertCopy.abandonedTitle(m),
                    text = AlertCopy.abandonedText(m.stoppedAt), matchId = m.id, link = "$link?section=summary",
                    icon = LargeIcon(focus ?: m.home.club.id), colourClub = focus,
                ),
                alert = true,
            )
        }

        // ---- Group summary ----

        fun summary() {
            val tag = "group:${m.id}"
            val members = s.posted.filter { it != tag && !it.startsWith("ban:") }
            if (m.isFinished || members.size < 2) {
                cancel(tag)
                return
            }
            val newGoals = ops.count { it is AlertOp.Post && it.spec.tag.startsWith("goal:") && !it.spec.onlyAlertOnce }
            val text = if (newGoals >= 2) AlertCopy.goals(AlertCopy.scoreLine(m), newGoals) else AlertCopy.groupSummary(m)
            if (ops.none { it is AlertOp.Post && it.spec.tag != tag } && tag in s.posted) return
            ops += AlertOp.Post(
                AlertSpec(
                    tag = tag, channel = Channels.GOALS, title = AlertCopy.scoreLine(m), text = text, matchId = m.id,
                    link = "$link?section=live", colourClub = focus, silent = true, onlyAlertOnce = true, summary = true,
                ),
            )
            s = s.copy(posted = s.posted + tag)
        }
    }

    /** A commentary entry's identity across polls. */
    fun callId(c: Call) = "${c.kind}|${c.time}|${c.text.hashCode()}"

    internal fun timelineOf(time: String?): Int {
        val t = time.orEmpty().replace("'", "")
        val parts = t.split('+').mapNotNull { it.trim().toIntOrNull() }
        val base = parts.firstOrNull() ?: return 0
        val half = if (base <= 45) Half.First else Half.Second
        return timeline(half, base + (parts.getOrNull(1) ?: 0))
    }

    /** "67'" / "45+2'" from the feed's "67'" / "45'+2'". */
    fun minuteOf(time: String?): String {
        val parts = time.orEmpty().replace("'", "").split('+').mapNotNull { it.trim().toIntOrNull() }
        val base = parts.firstOrNull() ?: return ""
        return if (parts.size > 1) "$base+${parts[1]}'" else "$base'"
    }

    /** The line-ups alert (content.md 6.3): XIChanges against LastXI, the XI as text, the opponent appended. */
    fun lineupsSpec(
        m: Match, club: String, mine: Lineup, last: Lineup?, theirs: Lineup?, theirLast: Lineup?, fpl: Map<String, FplNote>?,
        boot: Fpl.Boot? = null, played: Int? = null, now: Instant = m.kickoff, squad: Map<String, PlayerRef> = emptyMap(),
    ): AlertSpec {
        val name = AlertCopy.name(m.sideOf(club)!!.club)
        // The followed club's regulars in neither the XI nor the bench: the Line-ups section's own rule (content.md 4.4).
        val missing = MatchCentre.notInSquad(mine, last, boot, played, now, squad).map { it.ref }
        val missingIds = missing.map { it.id }.toSet()
        val ins = last?.let { l -> mine.starters.filter { p -> l.starters.none { it.ref.id == p.ref.id } } }
        // A LastXI starter who is "not in squad" is told once, on the Not in squad line, not again under Out.
        val outs = last?.let { l -> l.starters.filter { p -> mine.starters.none { it.ref.id == p.ref.id } } }
            ?.map { p -> p to outReason(p.ref.id, mine, fpl) }
            ?.filterNot { (p, why) -> why == "not in squad" && p.ref.id in missingIds }
        val text = if (ins == null || outs == null) {
            AlertCopy.formationLine(mine)
        } else {
            AlertCopy.changesText(
                ins.map { AlertCopy.player(it.ref.name) ?: it.ref.name.display },
                outs.map { (p, why) -> (AlertCopy.player(p.ref.name) ?: p.ref.name.display) to why },
            )
        }
        val lines = mutableListOf(text)
        if (ins != null) lines += AlertCopy.formationLine(mine)
        if (missing.isNotEmpty()) lines += AlertCopy.notInSquad(missing.map { AlertCopy.player(it.name) ?: it.name.display })
        if (theirs != null) {
            val opp = m.opponentOf(club).club
            val theirIns = theirLast?.let { l -> theirs.starters.filter { p -> l.starters.none { it.ref.id == p.ref.id } }.map { AlertCopy.player(it.ref.name) ?: it.ref.name.display } }
            lines += AlertCopy.opponentXi(AlertCopy.name(opp), theirs.formation, theirIns)
        }
        return AlertSpec(
            tag = "lineups:${m.id}", channel = Channels.PREMATCH, title = AlertCopy.lineupsTitle(name, ins?.size),
            text = text, lines = if (lines.size > 1) lines else emptyList(), matchId = m.id,
            link = "plbox://match/${m.id}?section=lineups",
            actions = listOf(AlertAction.Open(AlertCopy.SEE_LINEUPS, "plbox://match/${m.id}?section=lineups")),
            icon = LargeIcon(club), colourClub = club, at = m.kickoff,
        )
    }

    /** Why a LastXI starter is out: "bench", "injured", "suspended", "doubtful", else "not in squad". */
    fun outReason(playerId: String, xi: Lineup, fpl: Map<String, FplNote>?): String {
        if (xi.bench.any { it.ref.id == playerId }) return "bench"
        return when (fpl?.get(playerId)?.status) {
            "i" -> "injured"
            "s" -> "suspended"
            "d" -> "doubtful"
            else -> "not in squad"
        }
    }
}
