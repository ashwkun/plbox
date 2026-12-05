package com.plbox.app.live

import com.plbox.app.model.Half
import com.plbox.app.model.Lineup
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.model.minuteLabel
import com.plbox.app.ui.Format
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** The Live Update's phases (content.md 6.4). */
enum class LivePhase { Pre, KickoffDue, Delayed, Early, Live, Suspended, Stoppage, HalfTime }

/**
 * The status chip's words once there is a score, home first like the title, for the forms that draw crests as
 * the chip's icon ([MatchNotifier.live]). A thin space between the parts keeps them inside the chip.
 */
data class ScoreChip(val home: String, val away: String, val score: String) {
    /** Between both clubs' colour crests (the HyperOS island draws the icon in colour and as wide as it is): "3–1". */
    val betweenCrests: String get() = score

    /** Both codes, for the HyperOS island when the crests can't be drawn: "MUN 3–1 COV". */
    val both: String get() = "$home\u2009$score\u2009$away"
}

/** A point on the Live Update's progress bar: a goal in the scorer's colour, or a red card. */
data class LivePoint(val position: Int, val clubId: String, val red: Boolean = false)

/** Everything the pinned live notification shows, worded and measured; [MatchNotifier] only draws it. */
data class LiveUpdateModel(
    val matchId: String,
    val phase: LivePhase,
    val title: String,
    val text: String,
    /** The status chip ("CRY 3–0", 7 characters), or null (Pre: the countdown instead). */
    val chip: String?,
    /** Once there is a score: the chip's words when crests are drawn beside it ([ScoreChip]). */
    val scoreChip: ScoreChip?,
    /** Pre: count down to this instant (`setWhen`, chronometer). */
    val countdownTo: Instant?,
    /** Segment lengths: the first half, then the second, in match minutes. */
    val segments: List<Int>,
    val progress: Int,
    val points: List<LivePoint>,
    /** The ball tracker shows once the match is under way. */
    val tracker: Boolean,
    val homeClub: String,
    val awayClub: String,
    val subText: String,
    val muted: Boolean,
) {
    val max get() = segments.sum()
}

/**
 * Builds the Live Update for one match from the poll's [MatchSnapshot] and the engine's [MatchAlertState]
 * (content.md 6.4), pure. Returns null when the match has no Live Update now (more than 15 min before kick-off,
 * full time, S9, or kick-off + 2 h without a start).
 */
object LiveUpdates {
    const val MAX_POINTS = 4

    fun build(
        snap: MatchSnapshot,
        state: MatchAlertState,
        focusClub: String?,
        others: List<Match>,
        muted: Boolean,
        zone: ZoneId,
    ): LiveUpdateModel? {
        // The clock moved on to the newest minute COMMENTARY or EVENTS already show (the Match centre's own rule).
        val m = com.plbox.app.data.matchcentre.CentreClock.bump(
            snap.match,
            snap.calls.orEmpty().mapNotNull { com.plbox.app.data.matchcentre.CentreClock.parse(it.time) } + snap.events.orEmpty().map { it.half to it.minute },
        )
        val now = snap.now
        if (m.abandoned || m.state == MatchState.Postponed || m.state == MatchState.FullTime) return null
        val ko = m.kickoff
        val phase = phase(m, now) ?: return null
        val koTime = Format.time(ko, zone)
        val goals = state.goals.filter { !it.ruledOut }
        val reds = state.reds.filter { !it.staff }

        // The bar: the first half is 45 + announced added time, growing with the clock; at HT and after it is
        // fixed at the first half's real length. The second half grows the same way.
        val inFirst = m.state == MatchState.Live && m.half != Half.Second
        val firstAnnounced = 45 + (AlertEngine.announced(snap, Half.First) ?: 0)
        val firstReal = snap.notes?.periods?.firstOrNull { it.id == 1 }?.lengthMin
            ?: snap.periods.firstOrNull()?.let { p -> p.end?.let { e -> Duration.between(p.start, e).toMinutes().toInt() } }
        val first = when {
            m.state == MatchState.Scheduled -> 45
            inFirst -> maxOf(firstAnnounced, m.clockMinutes ?: 0)
            else -> firstReal ?: maxOf(firstAnnounced, state.firstHalfClock)
        }
        val secondClock = if (m.half == Half.Second) m.clockMinutes ?: 45 else 45
        val second = maxOf(45 + (AlertEngine.announced(snap, Half.Second) ?: 0), secondClock - 45)
        fun position(half: Half, minute: Int) = if (half == Half.First) minute.coerceIn(0, first) else first + (minute - 45).coerceIn(0, second)
        val raw = when {
            m.state == MatchState.HalfTime -> first
            m.state == MatchState.Live && m.half == Half.Second -> position(Half.Second, m.clockMinutes ?: 45)
            m.state == MatchState.Live -> position(Half.First, m.clockMinutes ?: 0)
            else -> 0
        }
        val progress = maxOf(raw, if (m.state == MatchState.Scheduled) 0 else state.progress).coerceAtMost(first + second)
        val points = (
            goals.map { g -> (AlertEngine.timeline(g.half, g.minute) to LivePoint(position(g.half, g.minute), g.clubId)) } +
                reds.map { r -> (AlertEngine.timeline(if (r.second) Half.Second else Half.First, r.minute) to LivePoint(position(if (r.second) Half.Second else Half.First, r.minute), r.clubId, red = true)) }
            ).sortedBy { it.first }.takeLast(MAX_POINTS).map { it.second }

        val score = AlertCopy.score(m.home.score ?: 0, m.away.score ?: 0)
        // The bar can't say what a marker is (Android draws every point as the same square), so
        // the events are words: every goal and red card in order ("Caicedo 17' · Barcola sent off 60'").
        val latest = events(m, goals, reds) ?: latest(m, goals, reds)
        val clock = m.clockLabel ?: "${m.minute}'"
        val text = when (phase) {
            LivePhase.Pre -> preText(snap, focusClub, koTime)
            LivePhase.KickoffDue -> "Kick-off due"
            LivePhase.Delayed -> if (Duration.between(ko, now) >= Duration.ofMinutes(45)) "Delayed · awaiting update" else "Kick-off delayed"
            LivePhase.Early -> "$clock · kicked off ${Format.time(kickedOff(snap), zone)}"
            LivePhase.Live -> "$clock · " + (latest ?: "kicked off ${Format.time(kickedOff(snap), zone)}")
            LivePhase.Stoppage -> {
                val half = m.half ?: Half.Second
                val board = AlertEngine.announced(snap, half)?.let { " (+$it)" }.orEmpty()
                "$clock$board" + (latest?.let { " · $it" }.orEmpty())
            }
            LivePhase.Suspended -> "Play stopped ${m.stoppedAt ?: clock}" + (latest?.let { " · $it" }.orEmpty())
            LivePhase.HalfTime -> "Half-time · back about ${Format.time(backAt(snap, first), zone)}"
        }
        val title = when (phase) {
            LivePhase.Pre, LivePhase.KickoffDue, LivePhase.Delayed -> AlertCopy.fixture(m)
            else -> AlertCopy.scoreLine(m)
        }
        // The chip names whose score it is: the focus club's code with the score from its side ("CRY 3–0"), else
        // the home club's ("AVL 0–3"). Android shows a chip's text only when all of it fits in 74 dp, about seven
        // characters, so both codes ("AVL 0–3 CRY", about 92 dp) would leave a stock chip with no text at all.
        // [scoreChip] carries the forms used when the notifier draws crests as the chip's icon.
        val homeSide = focusClub == null || m.sideOf(focusClub) != m.away
        // A thin space keeps "CRY 3–0" narrow enough for the chip to show whole.
        val sideScore = if (homeSide) "${m.home.club.abbr}\u2009$score"
        else "${m.away.club.abbr}\u2009${AlertCopy.score(m.away.score ?: 0, m.home.score ?: 0)}"
        val chip = when (phase) {
            LivePhase.Pre, LivePhase.KickoffDue -> null
            LivePhase.Delayed -> "Delay"
            else -> sideScore
        }
        val scoreChip = if (chip == sideScore) ScoreChip(m.home.club.abbr, m.away.club.abbr, score) else null
        return LiveUpdateModel(
            matchId = m.id, phase = phase, title = title, text = text, chip = chip, scoreChip = scoreChip,
            countdownTo = if (phase == LivePhase.Pre) ko else null,
            segments = listOf(first.coerceAtLeast(45), second.coerceAtLeast(45)), progress = progress, points = points,
            tracker = m.started, homeClub = m.home.club.id, awayClub = m.away.club.id,
            subText = subText(snap, focusClub, others), muted = muted,
        )
    }

    fun phase(m: Match, now: Instant): LivePhase? {
        val ko = m.kickoff
        return when (m.state) {
            MatchState.Scheduled -> when {
                now.isBefore(ko.minus(Duration.ofMinutes(15))) -> null
                now.isBefore(ko) -> LivePhase.Pre
                now.isBefore(ko.plus(Duration.ofMinutes(5))) -> LivePhase.KickoffDue
                now.isBefore(ko.plus(Duration.ofHours(2))) -> LivePhase.Delayed
                else -> null
            }
            MatchState.HalfTime -> LivePhase.HalfTime
            MatchState.Live -> {
                val c = m.clockMinutes ?: 0
                val half = m.half ?: if (c > 45) Half.Second else Half.First
                when {
                    m.suspended -> LivePhase.Suspended
                    half == Half.First && c > 45 || half == Half.Second && c > 90 -> LivePhase.Stoppage
                    half == Half.First && c < 10 && (m.home.score ?: 0) + (m.away.score ?: 0) == 0 && m.home.redCards + m.away.redCards == 0 -> LivePhase.Early
                    else -> LivePhase.Live
                }
            }
            else -> null
        }
    }

    /** "Marmoush 23'", "Bassey sent off 58'", "Spurs goal 23'" before EVENTS names him; "· Fulham 10 men" appended. */
    /** The match's goals and red cards in order, the latest [MAX_EVENTS]: "Caicedo 17' · Barcola sent off 60'". */
    fun events(m: Match, goals: List<GoalRecord>, reds: List<RedRecord>): String? {
        val all = goals.map { g ->
            AlertEngine.timeline(g.half, g.minute) * 10 + g.n to ((g.scorer ?: "${AlertCopy.name(m.sideOf(g.clubId)!!.club)} goal") + " " + g.label)
        } + reds.map { r ->
            AlertEngine.timeline(if (r.second) Half.Second else Half.First, r.minute) * 10 to run {
                val club = AlertCopy.name(m.sideOf(r.clubId)!!.club)
                (r.name?.let { "$club's $it sent off" } ?: "$club red card") + " " + r.label
            }
        }
        if (all.isEmpty()) return null
        return all.sortedBy { it.first }.takeLast(MAX_EVENTS).joinToString(" · ") { it.second }
    }

    private const val MAX_EVENTS = 3

    fun latest(m: Match, goals: List<GoalRecord>, reds: List<RedRecord>): String? {
        val lastGoal = goals.maxByOrNull { AlertEngine.timeline(it.half, it.minute) * 10 + it.n }
        val lastRed = reds.maxByOrNull { AlertEngine.timeline(if (it.second) Half.Second else Half.First, it.minute) }
        val goalAt = lastGoal?.let { AlertEngine.timeline(it.half, it.minute) } ?: -1
        val redAt = lastRed?.let { AlertEngine.timeline(if (it.second) Half.Second else Half.First, it.minute) } ?: -1
        val head = when {
            lastRed != null && redAt > goalAt -> (lastRed.name?.let { "$it sent off" } ?: "${AlertCopy.name(m.sideOf(lastRed.clubId)!!.club)} red card") + " " + lastRed.label
            lastGoal != null -> (lastGoal.scorer ?: "${AlertCopy.name(m.sideOf(lastGoal.clubId)!!.club)} goal") + " " + lastGoal.label
            else -> return null
        }
        val shortHanded = listOf(m.home, m.away).filter { it.redCards > 0 }.filterNot { s -> lastRed != null && redAt > goalAt && s.club.id == lastRed.clubId && s.redCards == 1 }
        return head + shortHanded.joinToString("") { " · ${AlertCopy.name(it.club)} ${11 - it.redCards} men" }
    }

    /** Pre text: "Kick-off 20:00 · 4-3-1-2, 2 changes" once the followed XI is out, else "Kick-off 20:00 · ground". */
    fun preText(snap: MatchSnapshot, focusClub: String?, koTime: String): String {
        val m = snap.match
        val ground = "Kick-off $koTime" + (Format.ground(m.venue)?.let { " · $it" }.orEmpty())
        fun xi(l: Lineup?) = l?.takeIf { it.starters.size >= 11 }
        if (focusClub != null) {
            val mine = xi(if (m.isHome(focusClub)) snap.homeLineup else snap.awayLineup) ?: return ground
            val last = if (m.isHome(focusClub)) snap.homeLastXi else snap.awayLastXi
            val changes = last?.let { l -> mine.starters.count { p -> l.starters.none { it.ref.id == p.ref.id } } }
            val f = AlertCopy.formation(mine.formation)
            val change = when (changes) {
                null -> null
                0 -> "unchanged"
                1 -> "1 change"
                else -> "$changes changes"
            }
            return "Kick-off $koTime · " + listOfNotNull(f, change).joinToString(", ").ifEmpty { "line-ups out" }
        }
        val h = xi(snap.homeLineup)?.formation?.let(AlertCopy::formation)
        val a = xi(snap.awayLineup)?.formation?.let(AlertCopy::formation)
        return if (h != null && a != null) "Kick-off $koTime · $h v $a" else ground
    }

    /** Other watched live matches (max 2), else "As it stands: Spurs 9th ▲2" when it differs, else "Matchweek 13". */
    fun subText(snap: MatchSnapshot, focusClub: String?, others: List<Match>): String {
        if (others.isNotEmpty()) return others.take(2).joinToString(" · ") { AlertCopy.compact(it) }
        val m = snap.match
        if (focusClub != null && m.started) {
            val ctx = snap.table?.let { t -> t.copy(today = t.today.filter { it.id != m.id } + m) }
            val impact = ctx?.let { AlertTable.impact(it, focusClub, m.id) }
            if (impact != null && impact.moved) return AlertCopy.asItStands(AlertCopy.name(m.sideOf(focusClub)!!.club), impact.position, impact.baseline)
        }
        return "Matchweek ${m.matchweek}"
    }

    private fun kickedOff(snap: MatchSnapshot): Instant =
        snap.notes?.periods?.firstOrNull { it.id == 1 }?.start ?: snap.periods.firstOrNull()?.start ?: snap.match.kickoff

    /** The second half's restart, about 15 min after the first half ended. */
    private fun backAt(snap: MatchSnapshot, firstLength: Int): Instant {
        val end = snap.notes?.periods?.firstOrNull { it.id == 1 }?.end ?: snap.periods.firstOrNull()?.end
            ?: kickedOff(snap).plus(Duration.ofMinutes(firstLength.toLong()))
        return end.plus(Duration.ofMinutes(15))
    }

    /** The minute label of a timeline position, for previews ("67'"). */
    fun label(half: Half, minute: Int) = minuteLabel(half, minute)

    /**
     * The Alerts screen's NotificationPreview (design.md 3.10): the Live Update for a real match, from MATCH and
     * EVENTS alone. A match more than 15 min away reads as it will in its Pre phase, with the kick-off time in
     * the chip; nothing is invented.
     */
    fun preview(
        m: Match,
        events: List<com.plbox.app.model.MatchEvent>,
        now: Instant,
        zone: ZoneId,
        focusClub: String?,
        periods: List<com.plbox.app.model.MatchPeriod> = emptyList(),
    ): LiveUpdateModel {
        val goals = events.filter { it.isGoal }.mapIndexed { i, e ->
            GoalRecord(i + 1, e.clubId, 0, 0, e.half == Half.Second, e.minute, e.key, e.playerId, AlertCopy.player(e.player), kind = e.kind.name)
        }
        val reds = events.filter { it.isRed }.mapIndexed { i, e ->
            RedRecord(e.clubId == m.home.club.id, i + 1, e.clubId, e.half == Half.Second, e.minute, e.playerId, AlertCopy.player(e.player), e.kind == com.plbox.app.model.EventKind.SecondYellow, e.key)
        }
        val snap = MatchSnapshot(m, now, periods = periods)
        build(snap, MatchAlertState(goals = goals, reds = reds), focusClub, emptyList(), muted = false, zone)?.let { return it }
        val time = Format.time(m.kickoff, zone)
        return LiveUpdateModel(
            matchId = m.id, phase = LivePhase.Pre, title = AlertCopy.fixture(m), text = preText(snap, focusClub, time),
            chip = if (m.tbc) null else time, scoreChip = null, countdownTo = m.kickoff, segments = listOf(45, 45), progress = 0, points = emptyList(),
            tracker = false, homeClub = m.home.club.id, awayClub = m.away.club.id, subText = "Matchweek ${m.matchweek}", muted = false,
        )
    }
}
