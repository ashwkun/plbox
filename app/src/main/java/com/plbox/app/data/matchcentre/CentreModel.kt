package com.plbox.app.data.matchcentre

import com.plbox.app.model.Half
import com.plbox.app.model.Lineup
import com.plbox.app.model.Match
import com.plbox.app.model.MatchDetail
import com.plbox.app.model.MatchState
import com.plbox.app.model.Official
import com.plbox.app.model.PersonName
import com.plbox.app.model.StatFormat
import com.plbox.app.model.TeamStat
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// The Match centre's screen model (content.md 4.1–4.10): everything the header and the sections show, decided
// here, off the main thread, so composition only lays it out. Pure: built from [CentreInputs] by [CentreBuilder].

/** What the Match centre has loaded at one moment. */
data class CentreInputs(
    val match: Match,
    val detail: MatchDetail?,
    /** COMMENTARY newest first (every page loaded so far). */
    val commentary: List<CommentaryLine> = emptyList(),
    val commentaryMore: Boolean = false,
    val momentum: MomentumFacts? = null,
    val content: ContentFeedDto? = null,
    val tables: CentreTables? = null,
    /** SeasonIndex, overlaid with the freshest copies (empty while it loads). */
    val season: List<Match> = emptyList(),
    val top: TopPerformers? = null,
    /** LastXI starters per club id (A.2), when known. */
    val lastXi: Map<String, Set<String>> = emptyMap(),
    /** True once LastXI has been looked up for both clubs (empty map then means "none"). */
    val lastXiKnown: Boolean = false,
    val followed: Set<String> = emptySet(),
    val main: String? = null,
    /** Matches belled on their own (3.5 rank 1). */
    val belled: Set<String> = emptySet(),
    val now: Instant,
    val zone: ZoneId = ZoneId.systemDefault(),
    /** False until COMMENTARY and MOMENTUM have answered once (or failed): their live slots hold skeletons. */
    val liveLoaded: Boolean = true,
    /** False until the tables have answered once (or failed). */
    val tablesLoaded: Boolean = true,
)

/** One piece of the header's info band. */
data class InfoPart(val kind: InfoKind, val text: String)
enum class InfoKind { Ground, Attendance, Referee }

data class HeaderModel(
    /** "11th · 18 pts" per side, pre-match only (hidden before anyone has played). */
    val positions: Pair<String?, String?>,
    /** S3: the formations that are out ("4-3-1-2"). */
    val formations: Pair<String?, String?>,
    /** "Line-ups out" / "Fulham XI out". */
    val chip: String?,
    val scorers: Pair<List<ScorerLine>, List<ScorerLine>>,
    /** The "+4" board for the half being played, once announced. */
    val added: Int?,
    /** "Back about 21:02" at half-time. */
    val backAbout: String?,
    /** Pre-match: the date is the big line (S0, S1 more than 48 h out). */
    val dateLarge: Boolean,
    /** "in 3 days", "Tomorrow", "in 1 h 5 min", "Kick-off due", "Kick-off delayed", "Delayed · awaiting update". */
    val countdown: String?,
    /** The status chip text when it differs from the state's plain one ("FT · Thu 3 Dec", "Not played"). */
    val status: String?,
    /** "Abandoned after 67' · awaiting a decision", "Postponed · was Thu 3 Dec · 20:00". */
    val banner: String?,
    val info: List<InfoPart>,
    /** The match control: a bell (unfollowed), "Mute this match" (followed) or nothing (S7 onwards). */
    val control: MatchControl,
    /** The header's wavy progress amplitude (design.md D16): momentum-driven while play is on, else 0. */
    val wave: Float = 1f,
)

enum class MatchControl { None, Bell, Mute }

/** A key stat row: [label] and both values, written per [format]. */
data class KeyStat(val key: String, val label: String, val home: Double, val away: Double, val format: StatFormat, val homeText: String, val awayText: String)

data class MomentumBlock(
    val facts: MomentumFacts,
    val caption: String?,
    /** Late and close: "Last 10 min: Spurs 4 attempts, 3 corners · Fulham 1 attempt, 0 corners". */
    val pressure: String?,
    /** Late and close: the last 20 minutes are emphasised. */
    val emphasiseLate: Boolean,
    /** Half-time: the first half only, complete. */
    val firstHalfOnly: Boolean,
    /** The live now-line, or null after FT. */
    val now: Pair<Half, Int>?,
    /** Goals and reds to mark, as moments (own goals on the benefiting side). */
    val goals: List<GoalMoment>,
    val reds: List<CardMoment>,
)

data class AsItStandsBlock(
    /** "As it stands: 9th ▲2", or the Swing string in Late and close. */
    val line: String,
    /** Five rows around the club, or empty when they equal Baseline (Late and close). */
    val rows: List<TableRowView>,
    val highlight: Set<String>,
)

data class HtCard(val stats: List<KeyStat>, val threat: String?, val offInjured: String?)

data class ImpactLine(val clubId: String, val headline: String?, val impact: String)

data class WhatItMeans(
    val lines: List<ImpactLine>,
    /** Mini table title: "As it stands · 1 live", "Final for today", "After Thu 3 Dec". */
    val title: String,
    val rows: List<TableRowView>,
    val highlight: Set<String>,
    /** "Next · Sun 6 Dec · 16:30 · Arsenal (H)" (followed, not archived). */
    val next: String?,
)

data class MatchInfo(
    val ground: String?,
    val attendance: Int?,
    val referee: String?,
    val var_: String?,
    val assistants: List<String>,
    val fourth: String?,
    val managers: Pair<PersonName?, PersonName?>,
    val kickoff: Instant,
) {
    val isEmpty: Boolean get() = ground == null && attendance == null && referee == null && var_ == null && managers.first == null && managers.second == null
}

enum class LiveLayout { Live, HalfTime }
enum class SummaryLayout { Fresh, Archived, OtherSeason, Abandoned }

data class LiveModel(
    val layout: LiveLayout,
    val now: List<NowLine>,
    val xi: List<XiText>,
    val momentum: MomentumBlock?,
    val asItStands: AsItStandsBlock?,
    /** Newest first. */
    val moments: List<Moment>,
    val keyStats: List<KeyStat>?,
    val ht: HtCard?,
    /**
     * The 4.5 slots still waiting on their source ([LiveSlot]): the list keeps each slot in its place with a
     * final-size skeleton, so a late block never lands above what the reader is looking at.
     */
    val pending: Set<LiveSlot> = emptySet(),
)

/** The live list's slots that load on their own (content.md 4.5 order). */
enum class LiveSlot { Now, Momentum, AsItStands, KeyStats }

data class SummaryModel(
    val layout: SummaryLayout,
    val highlights: ContentItem?,
    val whatItMeans: WhatItMeans?,
    /** Chronological. */
    val moments: List<Moment>,
    val top: TopPerformers?,
    val momentum: MomentumBlock?,
    val keyStats: List<KeyStat>?,
    val reading: List<ContentItem>,
    val info: MatchInfo,
    val banner: String?,
)

data class TableTabModel(
    val view: TableView,
    /** The toggle's other view ("Before today" in a window, "Now" for a past day), with both labels. */
    val alt: TableView?,
    val labels: Pair<String, String>?,
    val stakes: String?,
    val highlight: Set<String>,
)

data class InfoTabModel(
    val status: String,
    val was: String,
    val why: ContentItem?,
    val next: Match?,
)

data class CentreModel(
    val match: Match,
    val situation: Situation,
    val names: MatchNames,
    /** Section keys in state order (content.md 4.2); the first is the default. */
    val tabs: List<String>,
    val header: HeaderModel,
    val live: LiveModel?,
    val summary: SummaryModel?,
    val table: TableTabModel?,
    val info: InfoTabModel?,
    val commentary: List<CommentaryLine>,
    val commentaryMore: Boolean,
    /** The live blog link (S4–S6 only). */
    val liveBlog: ContentItem?,
    /** The club whose view this is: the followed club playing, else null. */
    val focusClubId: String?,
    /** Other live matches (4.5 block 7, S7 block 8), ranked per 3.5, at most 5. */
    val elsewhere: List<ElsewhereRow> = emptyList(),
    /** Followed clubs' other live matches: the strip under the header (4.1), never in [elsewhere]. */
    val otherFollowed: List<Match> = emptyList(),
    /** Built with MATCH detail (line-ups, events): the tabs and default are final. */
    val detailLoaded: Boolean = false,
    /** Ground, attendance (from S7), officials and managers in every state: the Info tab's card (content.md E5). */
    val matchInfo: MatchInfo? = null,
)

/** An Elsewhere row: the match and its tag ("Affects you"), if any. */
data class ElsewhereRow(val match: Match, val tag: String?)

object CentreBuilder {

    const val LIVE = "live"
    const val SUMMARY = "summary"
    const val STATS = "stats"
    const val LINEUPS = "lineups"
    const val COMMENTARY = "commentary"
    const val PREVIEW = "preview"
    const val INFO = "info"

    private val TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.UK)
    private val SHORT = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)
    private val KEY_STATS = listOf("expectedGoals", "totalScoringAtt", "bigChanceCreated", "possessionPercentage", "wonCorners")
    private val HT_STATS = listOf("expectedGoals", "totalScoringAtt", "possessionPercentage", "wonCorners")

    fun build(input: CentreInputs): CentreModel {
        val d = input.detail
        val events = d?.events.orEmpty()
        val mom = input.momentum ?: MomentumFacts.EMPTY
        val names = MatchNames(listOfNotNull(d?.homeLineup, d?.awayLineup), mom)
        // MATCH's clock trails COMMENTARY and EVENTS: the newest minute of this half among the Now rows, the key
        // events and the scorers moves it on, for the header pill, the compact bar, the chips and the Live Update.
        val i = clockBumped(input, names, events, mom)
        val m = i.match
        val inSeason = i.season.isEmpty() || i.season.any { it.id == m.id }
        val later = i.season.any { o ->
            o.id != m.id && o.started && o.kickoff.isAfter(m.kickoff) && (o.involves(m.home.club.id) || o.involves(m.away.club.id))
        }
        val week = i.season.filter { it.matchweek == m.matchweek }
        val situation = CentreStates.situation(
            match = m,
            now = i.now,
            homeXi = d?.homeLineup?.starters?.size ?: 0,
            awayXi = d?.awayLineup?.starters?.size ?: 0,
            followed = i.followed,
            main = i.main,
            fullTime = mom.fullTime,
            laterKickoff = later,
            inSeason = inSeason,
            placeholder = CentreStates.placeholder(week) == m.kickoff,
            zone = i.zone,
        )
        val phase = situation.phase
        val commentaryNewest = i.commentary
        val injuredOff = mom.subs.filter { it.injury }.mapNotNullTo(HashSet()) { it.offId }

        // Content, classified against this match's moments.
        val lineupsAt = commentaryNewest.lastOrNull { it.type == "lineup" }?.at
        val content = i.content?.let { CentreMappers.content(it, m.id, m.kickoff, situation.fullTimeAt, lineupsAt, i.now) }.orEmpty()
        val highlights = content.filter { it.cls == ContentClass.Highlights }.maxByOrNull { it.published }
        val reading = content.filter { it.cls == ContentClass.Report }.sortedByDescending { it.published } +
            content.filter { it.cls == ContentClass.Reaction }.sortedByDescending { it.published }
        val liveBlog = if (phase.live) content.firstOrNull { it.cls == ContentClass.LiveBlog } else null

        val focus = situation.followedClubId
        val stats = d?.stats.orEmpty()
        val statsOn = CentreDerive.statsTriggered(stats)
        val moments = KeyMoments.of(m, events, mom, commentaryNewest, names, phase)
        val tabs = tabs(situation, statsOn, i)
        val header = header(i, situation, names, mom)
        val info = matchInfo(i, mom)

        val live = if (phase.live) liveModel(i, situation, names, mom, moments, stats, statsOn, injuredOff) else null
        val summary = if (phase.finished || phase == Phase.Abandoned) {
            summaryModel(i, situation, mom, moments, stats, highlights, reading, info)
        } else null
        val table = if (situation.otherSeason || phase == Phase.Abandoned) null else tableTab(i, situation)
        val infoTab = if (phase.calledOff) infoTab(i, situation, content) else null
        val (elsewhere, otherFollowed) = elsewhere(i, phase)

        return CentreModel(
            match = m,
            situation = situation,
            names = names,
            tabs = tabs,
            header = header,
            live = live,
            summary = summary,
            table = table,
            info = infoTab,
            commentary = commentaryNewest,
            commentaryMore = i.commentaryMore,
            liveBlog = liveBlog,
            focusClubId = focus,
            elsewhere = elsewhere,
            otherFollowed = otherFollowed,
            detailLoaded = d != null,
            matchInfo = info,
        )
    }

    // ---- Elsewhere and the other followed match strip (4.1, 4.5 block 7, 3.5) --------------------------

    /**
     * Other live matches, ranked per 3.5 inside each kick-off slot (slots in kick-off order, never re-sorted on
     * goals): belled, AffectsYou, the race lines (3rd–6th, 16th–19th), then kick-off and home name. Followed clubs'
     * matches go to the strip instead. Live layouts and S7 only (4.6: block 8 is gone in S8).
     */
    fun elsewhere(i: CentreInputs, phase: Phase): Pair<List<ElsewhereRow>, List<Match>> {
        if (!(phase.live || phase == Phase.JustFinished)) return emptyList<ElsewhereRow>() to emptyList()
        val m = i.match
        val live = i.season.filter { it.id != m.id && it.isLive }
        if (live.isEmpty()) return emptyList<ElsewhereRow>() to emptyList()
        val followed = live.filter { o -> i.followed.any(o::involves) }.sortedWith(compareBy<Match>({ it.kickoff }, { it.home.club.name }))
        val others = live.filterNot { o -> i.followed.any(o::involves) }
        val t = i.tables
        val day = CentreTables.londonDate(m.kickoff)
        val base = t?.baseline(day).orEmpty()
        val race = base.filter { it.position in 3..6 || it.position in 16..19 }.mapTo(HashSet()) { it.club.id }
        val affects = others.filter { o -> t != null && i.main != null && !o.involves(i.main) && affectsYou(i, t, i.main, day, o) }.mapTo(HashSet()) { it.id }
        fun rank(o: Match) = when {
            o.id in i.belled -> 1
            o.id in affects -> 2
            race.contains(o.home.club.id) || race.contains(o.away.club.id) -> 3
            else -> 4
        }
        val rows = others
            .sortedWith(compareBy<Match>({ it.kickoff }, ::rank, { it.home.club.name }))
            .take(5)
            .map { ElsewhereRow(it, if (it.id in affects && it.id !in i.belled) "Affects you" else null) }
        return rows to followed
    }

    // ---- Tabs (4.2) -------------------------------------------------------------------------------

    fun tabs(s: Situation, statsOn: Boolean, i: CentreInputs): List<String> {
        val noLastXi = i.lastXiKnown && i.lastXi.isEmpty()
        // At most four sections in every state: the table is a block of the main tab (Table, As it stands,
        // What it means, each linking to the Table screen), and the venue and officials close the main tab.
        val pre = buildList {
            add(PREVIEW)
            if (!noLastXi) add(LINEUPS)
        }
        return when {
            s.phase == Phase.Abandoned -> listOfNotNull(SUMMARY, STATS.takeIf { statsOn }, LINEUPS, COMMENTARY)
            s.phase.calledOff -> listOf(INFO)
            s.phase == Phase.LineupsOut && s.xiNews -> listOf(LINEUPS, PREVIEW)
            s.phase == Phase.LineupsOut -> listOf(PREVIEW, LINEUPS)
            s.phase.preMatch -> pre
            s.phase.live -> listOfNotNull(LIVE, STATS.takeIf { statsOn }, LINEUPS, COMMENTARY)
            else -> listOfNotNull(SUMMARY, STATS.takeIf { statsOn }, LINEUPS, COMMENTARY)
        }
    }

    // ---- Header (4.1) -----------------------------------------------------------------------------

    private fun clockBumped(i: CentreInputs, names: MatchNames, events: List<com.plbox.app.model.MatchEvent>, mom: MomentumFacts): CentreInputs {
        val m = i.match
        if (m.state != com.plbox.app.model.MatchState.Live || m.suspended) return i
        val injuredOff = mom.subs.filter { it.injury }.mapNotNullTo(HashSet()) { it.offId }
        val now = NowLines.block(i.commentary, m, names, injuredOff, i.now, 5).filterNot { it.key.startsWith("pending:") }
        val seen = now.mapNotNull { CentreClock.parse(it.minute) } + events.map { it.half to it.minute } +
            mom.subs.map { it.half to it.minute }
        val bumped = CentreClock.bump(m, seen)
        return if (bumped === m) i else i.copy(match = bumped)
    }

    private fun header(i: CentreInputs, s: Situation, names: MatchNames, mom: MomentumFacts): HeaderModel {
        val m = i.match
        val d = i.detail
        val phase = s.phase
        val positions: Pair<String?, String?> = if (phase.preMatch && i.tables?.beforeSeason == false) {
            val rows = i.tables.asItStands()
            fun of(id: String) = rows.firstOrNull { it.club.id == id }?.takeIf { it.played > 0 }
                ?.let { "${CentreTables.ordinal(it.position)} · ${it.points} pts" }
            of(m.home.club.id) to of(m.away.club.id)
        } else null to null
        val formations: Pair<String?, String?> = if (phase == Phase.LineupsOut) {
            d?.homeLineup?.takeIf { s.homeXiOut }?.formation?.let(::dashed) to d?.awayLineup?.takeIf { s.awayXiOut }?.formation?.let(::dashed)
        } else null to null
        val chip = when {
            phase != Phase.LineupsOut -> null
            s.homeXiOut && s.awayXiOut -> "Line-ups out"
            s.homeXiOut -> "${m.home.club.shortName} XI out"
            else -> "${m.away.club.shortName} XI out"
        }
        val scorers = if (m.started) CentreDerive.scorerLines(m, d?.events.orEmpty(), names) else emptyList<ScorerLine>() to emptyList()
        val added = if (phase == Phase.FirstHalf || phase == Phase.SecondHalf) addedTime(i, phase, mom) else null
        val backAbout = if (phase == Phase.HalfTime) mom.firstHalfEnd?.plus(Duration.ofMinutes(15))?.let { "Back about ${TIME.format(it.atZone(i.zone))}" } else null
        val until = Duration.between(i.now, m.kickoff)
        val dateLarge = phase.preMatch && !s.within48h && !s.timeTbc
        val countdown = when {
            !phase.preMatch && !phase.calledOff -> null
            phase.calledOff -> null
            s.timeTbc -> null
            s.delayedLong -> "Delayed · awaiting update"
            s.delayed -> "Kick-off delayed"
            s.kickoffDue -> "Kick-off due"
            phase == Phase.MatchDay || phase == Phase.LineupsOut -> "in " + hoursMinutes(until)
            else -> relativeDays(m.kickoff, i.now, i.zone)
        }
        val status = when {
            phase.finished && (s.archived || s.otherSeason) -> "FT · ${SHORT.format(m.kickoff.atZone(i.zone))}"
            phase == Phase.NotPlayed -> "Not played"
            else -> null
        }
        val banner = when (phase) {
            Phase.Abandoned -> "Abandoned" + (m.stoppedAt?.let { " after $it" } ?: "") + " · awaiting a decision"
            Phase.Postponed -> "Was ${SHORT.format(m.kickoff.atZone(i.zone))} · ${TIME.format(m.kickoff.atZone(i.zone))} · new date to be confirmed"
            Phase.NotPlayed -> "Not played · awaiting update"
            else -> null
        }
        val info = buildList {
            groundOf(m)?.let { add(InfoPart(InfoKind.Ground, it)) }
            val attendance = (m.attendance ?: mom.attendance)?.takeIf { it > 0 && phase.finished }
            attendance?.let { add(InfoPart(InfoKind.Attendance, thousands(it))) }
            referee(i, mom)?.let { add(InfoPart(InfoKind.Referee, it)) }
        }
        val control = when {
            phase.finished || phase.calledOff || phase == Phase.Abandoned -> MatchControl.None
            s.followedClubId != null -> MatchControl.Mute
            else -> MatchControl.Bell
        }
        val wave = if (s.phase == Phase.FirstHalf || s.phase == Phase.SecondHalf) CentreDerive.waveAmplitude(mom.threat) else 0f
        return HeaderModel(positions, formations, chip, scorers, added, backAbout, dateLarge, countdown, status, banner, info, control, wave)
    }

    /** "+N" for the half being played: COMMENTARY's announcement in that half, else MOMENTUM's. */
    fun addedTime(i: CentreInputs, phase: Phase, mom: MomentumFacts): Int? {
        val second = phase == Phase.SecondHalf
        val fromText = i.commentary.firstOrNull { c ->
            c.type == "added time" && (c.minuteValue ?: 0).let { if (second) it > 60 else it in 1..60 }
        }?.let { c -> Regex("(\\d+) minutes?").find(c.text)?.groupValues?.get(1)?.toIntOrNull() }
        return fromText ?: mom.announced(if (second) 2 else 1)
    }

    /** "1 h 5 min", "42 min" (minutes only under an hour). */
    fun hoursMinutes(d: Duration): String {
        val mins = d.toMinutes().coerceAtLeast(0)
        return if (mins < 60) "$mins min" else "${mins / 60} h ${mins % 60} min"
    }

    /** "Tomorrow", "in 3 days" (the S1 card rule). */
    fun relativeDays(kickoff: Instant, now: Instant, zone: ZoneId): String {
        val days = java.time.temporal.ChronoUnit.DAYS.between(now.atZone(zone).toLocalDate(), kickoff.atZone(zone).toLocalDate())
        return when {
            days <= 0 -> "in " + hoursMinutes(Duration.between(now, kickoff))
            days == 1L -> "Tomorrow"
            else -> "in $days days"
        }
    }

    // ---- Live (4.5) -------------------------------------------------------------------------------

    private fun liveModel(
        i: CentreInputs,
        s: Situation,
        names: MatchNames,
        mom: MomentumFacts,
        moments: List<Moment>,
        stats: List<TeamStat>,
        statsOn: Boolean,
        injuredOff: Set<String>,
    ): LiveModel {
        val m = i.match
        val ht = s.phase == Phase.HalfTime
        val early = s.early
        val nowCount = if (s.lateAndClose) 5 else 3
        val now = if (ht) emptyList() else NowLines.block(i.commentary, m, names, injuredOff, i.now, nowCount)
        val xi = if (!ht && s.phase == Phase.FirstHalf && (m.clockMinutes ?: 0) <= 15) {
            listOfNotNull(
                CentreDerive.xiText(i.detail?.homeLineup, i.lastXi[m.home.club.id]),
                CentreDerive.xiText(i.detail?.awayLineup, i.lastXi[m.away.club.id]),
            )
        } else emptyList()
        val momentum = if (!early && mom.threat.size >= 5) momentumBlock(i, s, mom, moments, firstHalfOnly = ht) else null
        val asItStands = asItStands(i, s)
        val keyStats = if (!ht && !early && statsOn) keyStats(stats, KEY_STATS) else null
        val htCard = if (ht) {
            HtCard(
                stats = keyStats(stats, HT_STATS).orEmpty(),
                threat = CentreDerive.threatShare(mom.threat, Half.First, m),
                offInjured = CentreDerive.offInjured(mom.subs, names),
            )
        } else null
        return LiveModel(
            layout = if (ht) LiveLayout.HalfTime else LiveLayout.Live,
            now = now,
            xi = xi,
            momentum = momentum,
            asItStands = asItStands,
            moments = moments.asReversed().toList(),
            keyStats = keyStats,
            ht = htCard,
            pending = buildSet {
                if (!i.liveLoaded && !ht) {
                    add(LiveSlot.Now)
                    if (!early) add(LiveSlot.Momentum)
                }
                if (!i.tablesLoaded && (s.followedClubId != null || i.main != null)) add(LiveSlot.AsItStands)
                if (i.detail == null && !ht && !early) add(LiveSlot.KeyStats)
            },
        )
    }

    private fun momentumBlock(i: CentreInputs, s: Situation, mom: MomentumFacts, moments: List<Moment>, firstHalfOnly: Boolean): MomentumBlock {
        val m = i.match
        val threat = if (firstHalfOnly) mom.threat.filter { it.half == Half.First } else mom.threat
        val nowLine = when (s.phase) {
            Phase.FirstHalf -> Half.First to (m.clockMinutes ?: threat.lastOrNull()?.minute ?: 0)
            Phase.SecondHalf -> Half.Second to (m.clockMinutes ?: threat.lastOrNull()?.minute ?: 45)
            else -> null
        }
        return MomentumBlock(
            facts = mom.copy(threat = threat),
            caption = if (s.phase.live) CentreDerive.momentumCaption(threat, m) else null,
            pressure = if (s.lateAndClose) NowLines.pressure(i.commentary, m) else null,
            emphasiseLate = s.lateAndClose,
            firstHalfOnly = firstHalfOnly,
            now = nowLine,
            goals = moments.filterIsInstance<GoalMoment>().filter { !it.ruledOut && (!firstHalfOnly || it.half == Half.First) },
            reds = moments.filterIsInstance<CardMoment>().filter { it.kind != com.plbox.app.model.EventKind.YellowCard && (!firstHalfOnly || it.half == Half.First) },
        )
    }

    /** As it stands (4.5 block 4): followed club playing, or AffectsYou; rows only when they differ from Baseline. */
    private fun asItStands(i: CentreInputs, s: Situation): AsItStandsBlock? {
        val t = i.tables ?: return null
        val m = i.match
        if (t.beforeSeason) return null
        val day = CentreTables.londonDate(m.kickoff)
        val clubId = s.followedClubId ?: i.main?.takeIf { affectsYou(i, t, it, day) } ?: return null
        val table = t.asItStands()
        val base = t.baseline(day).associate { it.club.id to it.position }
        val idx = table.indexOfFirst { it.club.id == clubId }.takeIf { it >= 0 } ?: return null
        val from = (idx - 2).coerceIn(0, (table.size - 5).coerceAtLeast(0))
        val window = table.subList(from, (from + 5).coerceAtMost(table.size))
        val differs = window.any { base[it.club.id] != it.position }
        val (pos, moved) = t.standing(clubId, day) ?: return null
        val swing = if (s.lateAndClose && m.involves(clubId)) t.swing(clubId, m, day) else null
        if (!differs && swing == null) return null
        val playing = listOfNotNull(m.takeIf { it.isLive }) + i.season.filter { it.isLive && !it.abandoned }
        val rows = if (differs) window.map { line ->
            TableRowView(line, base[line.club.id]?.let { it - line.position }, playing.firstOrNull { it.involves(line.club.id) })
        } else emptyList()
        val line = swing ?: CentreTables.asItStandsText(pos, moved)
        val highlight = setOf(m.home.club.id, m.away.club.id) + clubId
        return AsItStandsBlock(line, rows, highlight)
    }

    /** AffectsYou (A.2): a club within ±3 places of the main club at Baseline, or the main club's next opponent. */
    private fun affectsYou(i: CentreInputs, t: CentreTables, main: String, day: LocalDate, m: Match = i.match): Boolean {
        val base = t.baseline(day)
        val mine = base.firstOrNull { it.club.id == main }?.position ?: return false
        val near = base.filter { kotlin.math.abs(it.position - mine) <= 3 }.mapTo(HashSet()) { it.club.id }
        if (m.home.club.id in near || m.away.club.id in near) return true
        val next = i.season.filter { it.involves(main) && it.isUpcoming && it.kickoff.isAfter(i.now) }.minByOrNull { it.kickoff }
        val opponent = next?.let { if (it.home.club.id == main) it.away.club.id else it.home.club.id }
        return opponent != null && m.involves(opponent)
    }

    fun keyStats(stats: List<TeamStat>, keys: List<String>): List<KeyStat>? {
        if (stats.isEmpty()) return null
        val byKey = stats.associateBy { it.key }
        val shotsOn = byKey["ontargetScoringAtt"]
        val rows = keys.mapNotNull { k ->
            val s = byKey[k] ?: if (k == "possessionPercentage" || k == "totalScoringAtt") TeamStat(k, label(k), 0.0, 0.0, if (k == "possessionPercentage") StatFormat.Percent else StatFormat.Int) else null
            s ?: return@mapNotNull null
            if (k == "expectedGoals" && (byKey["totalScoringAtt"]?.let { it.home + it.away } ?: 0.0) <= 0.0) return@mapNotNull null
            if (k == "bigChanceCreated" && s.home + s.away <= 0.0) return@mapNotNull null
            if (k == "wonCorners" && s.home + s.away <= 0.0) return@mapNotNull null
            fun text(v: Double, on: Double?) = when (s.format) {
                StatFormat.Percent -> "${kotlin.math.round(v).toInt()}%"
                StatFormat.Decimal -> String.format(Locale.UK, "%.2f", v)
                StatFormat.Int -> v.toInt().toString() + (on?.let { " (${it.toInt()})" } ?: "")
            }
            val onH = if (k == "totalScoringAtt") shotsOn?.home ?: 0.0 else null
            val onA = if (k == "totalScoringAtt") shotsOn?.away ?: 0.0 else null
            KeyStat(k, label(k), s.home, s.away, s.format, text(s.home, onH), text(s.away, onA))
        }
        return rows.takeIf { it.isNotEmpty() }
    }

    private fun label(k: String) = when (k) {
        "expectedGoals" -> "xG"
        "totalScoringAtt" -> "Shots (on target)"
        "bigChanceCreated" -> "Big chances"
        "possessionPercentage" -> "Possession"
        "wonCorners" -> "Corners"
        else -> k
    }

    // ---- Summary (4.6) ----------------------------------------------------------------------------

    private fun summaryModel(
        i: CentreInputs,
        s: Situation,
        mom: MomentumFacts,
        moments: List<Moment>,
        stats: List<TeamStat>,
        highlights: ContentItem?,
        reading: List<ContentItem>,
        info: MatchInfo,
    ): SummaryModel {
        val layout = when {
            s.phase == Phase.Abandoned -> SummaryLayout.Abandoned
            s.otherSeason -> SummaryLayout.OtherSeason
            s.archived -> SummaryLayout.Archived
            else -> SummaryLayout.Fresh
        }
        val abandoned = layout == SummaryLayout.Abandoned
        val other = layout == SummaryLayout.OtherSeason
        return SummaryModel(
            layout = layout,
            highlights = highlights.takeIf { !abandoned },
            whatItMeans = if (abandoned || other) null else whatItMeans(i, s),
            moments = moments,
            top = i.top.takeIf { !abandoned && !other },
            momentum = if (mom.threat.size >= 5) momentumBlock(i, s, mom, moments, firstHalfOnly = false) else null,
            keyStats = keyStats(stats, KEY_STATS),
            reading = if (abandoned || other) emptyList() else reading.take(3),
            info = info,
            banner = if (abandoned) "Abandoned" + (i.match.stoppedAt?.let { " after $it" } ?: "") + " · awaiting a decision" else null,
        )
    }

    private fun whatItMeans(i: CentreInputs, s: Situation): WhatItMeans? {
        val t = i.tables ?: return null
        val m = i.match
        if (t.beforeSeason) return null
        val day = CentreTables.londonDate(m.kickoff)
        val focus = s.followedClubId
        val clubs = focus?.let { listOf(it) } ?: listOf(m.home.club.id, m.away.club.id)
        val lines = clubs.mapNotNull { id ->
            val impact = t.impact(id, m, i.now) ?: return@mapNotNull null
            val club = if (id == m.home.club.id) m.home.club else m.away.club
            if (focus != null) ImpactLine(id, CentreTables.headline(m, id), CentreTables.impactText(impact))
            else ImpactLine(id, null, "${club.shortName} · ${CentreTables.impactText(impact, capitalise = false)}")
        }
        if (lines.isEmpty()) return null
        // S8 from the day's last FT (and Archived): DayTable. Otherwise the Table screen's day-window mode.
        val view = if (s.phase == Phase.After && t.dayOver(day)) t.afterDay(day)
        else t.current(i.now).takeIf { it.mode == TableMode.AsItStands || it.mode == TableMode.FinalForDay } ?: t.afterDay(day)
        val centre = focus ?: m.home.club.id
        val rows = view.rows
        val idx = rows.indexOfFirst { it.line.club.id == centre }.coerceAtLeast(0)
        val from = (idx - 2).coerceIn(0, (rows.size - 5).coerceAtLeast(0))
        val window = if (focus != null) rows.subList(from, (from + 5).coerceAtMost(rows.size)) else neutralRows(rows, m)
        val next = if (focus != null && !s.archived) nextLine(i, focus) else null
        return WhatItMeans(lines, view.title, window, setOf(m.home.club.id, m.away.club.id), next)
    }

    /** Neutral match: the rows from the higher club to the lower one, at most 7, else each club with a neighbour. */
    private fun neutralRows(rows: List<TableRowView>, m: Match): List<TableRowView> {
        val a = rows.indexOfFirst { it.line.club.id == m.home.club.id }
        val b = rows.indexOfFirst { it.line.club.id == m.away.club.id }
        if (a < 0 || b < 0) return emptyList()
        val lo = minOf(a, b)
        val hi = maxOf(a, b)
        if (hi - lo <= 6) {
            val from = (lo - 1).coerceAtLeast(0)
            return rows.subList(from, (hi + 2).coerceAtMost(rows.size))
        }
        return (rows.subList((lo - 1).coerceAtLeast(0), (lo + 2).coerceAtMost(rows.size)) +
            rows.subList((hi - 1).coerceAtLeast(0), (hi + 2).coerceAtMost(rows.size))).distinctBy { it.line.club.id }
    }

    /** "Next · Sun 6 Dec · 16:30 · Arsenal (H)". */
    fun nextLine(i: CentreInputs, clubId: String): String? {
        val next = i.season.filter { it.involves(clubId) && it.kickoff.isAfter(i.match.kickoff) && it.id != i.match.id && it.state != MatchState.Postponed }
            .minByOrNull { it.kickoff } ?: return null
        val home = next.home.club.id == clubId
        val opponent = if (home) next.away.club else next.home.club
        val z = next.kickoff.atZone(i.zone)
        val time = if (next.tbc) "TBC" else TIME.format(z)
        return "Next · ${SHORT.format(z)} · $time · ${opponent.shortName} (${if (home) "H" else "A"})"
    }

    // ---- Table (4.9) and Info (4.10) -------------------------------------------------------------

    private fun tableTab(i: CentreInputs, s: Situation): TableTabModel? {
        val t = i.tables ?: return null
        val m = i.match
        val day = CentreTables.londonDate(m.kickoff)
        val highlight = setOf(m.home.club.id, m.away.club.id)
        val stakes = if (s.followedClubId != null && (s.phase == Phase.MatchDay || s.phase == Phase.LineupsOut)) {
            t.stakes(s.followedClubId, m, i.now)?.text
        } else null
        val pastDay = s.phase.finished && t.dayOver(day) && t.windowDate(i.now) != day
        if (pastDay) {
            return TableTabModel(t.afterDay(day), t.current(i.now), "After ${CentreTables.shortDate(day)}" to "Now", null, highlight)
        }
        val view = t.current(i.now)
        val alt = if (view.mode == TableMode.AsItStands || view.mode == TableMode.FinalForDay) t.current(i.now, beforeToday = true) else null
        val labels = alt?.let { (if (view.mode == TableMode.AsItStands) "Live" else "Final") to "Before today" }
        return TableTabModel(view, alt, labels, stakes, highlight)
    }

    private fun infoTab(i: CentreInputs, s: Situation, content: List<ContentItem>): InfoTabModel {
        val m = i.match
        val z = m.kickoff.atZone(i.zone)
        val focus = s.followedClubId ?: m.home.club.id
        val next = i.season.filter { it.involves(focus) && it.id != m.id && it.kickoff.isAfter(i.now) && it.state != MatchState.Postponed }
            .minByOrNull { it.kickoff }
        return InfoTabModel(
            status = if (s.phase == Phase.NotPlayed) "Not played · awaiting update" else "Postponed",
            was = "Was ${SHORT.format(z)} · ${TIME.format(z)}",
            why = content.firstOrNull { it.cls == ContentClass.Postponement },
            next = next,
        )
    }

    // ---- Match info --------------------------------------------------------------------------------

    private fun matchInfo(i: CentreInputs, mom: MomentumFacts): MatchInfo {
        val m = i.match
        val officials: List<Official> = (i.detail?.officials.orEmpty() + mom.officials).distinctBy { it.role.lowercase() + it.name }
        fun role(vararg r: String) = officials.firstOrNull { o -> r.any { o.role.equals(it, true) } }?.name
        return MatchInfo(
            ground = groundOf(m),
            attendance = (m.attendance ?: mom.attendance)?.takeIf { it > 0 && m.isFinished },
            referee = role("Referee", "Main"),
            var_ = role("VAR", "Video Assistant Referee"),
            assistants = officials.filter { it.role.startsWith("Assistant Referee", true) || it.role.startsWith("Lineman", true) }.map { it.name }.distinct(),
            fourth = role("Fourth official", "Fourth Official"),
            managers = i.detail?.homeLineup?.manager to i.detail?.awayLineup?.manager,
            kickoff = m.kickoff,
        )
    }

    private fun referee(i: CentreInputs, mom: MomentumFacts): String? = i.detail?.referee
        ?: mom.officials.firstOrNull { it.role == "Referee" }?.name

    private fun groundOf(m: Match): String? = m.venue?.substringBefore(',')?.trim()?.takeIf { it.isNotEmpty() }

    private fun thousands(n: Int): String = java.text.NumberFormat.getIntegerInstance(Locale.UK).format(n)

    /** "4-3-1-2" from LINEUPS' "4312". */
    fun dashed(formation: String): String =
        if (formation.contains('-') || formation.any { !it.isDigit() }) formation else formation.toCharArray().joinToString("-")

    /** A side's LastXI starters for [lineup]'s club, for change marks. */
    fun starters(lineup: Lineup?): Set<String> = lineup?.starters?.mapTo(HashSet()) { it.ref.id }.orEmpty()
}
