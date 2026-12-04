package com.plbox.app.data.matchcentre

import com.plbox.app.model.Club
import com.plbox.app.model.Half
import com.plbox.app.model.Match
import com.plbox.app.model.MatchPeriod
import com.plbox.app.model.Official
import com.plbox.app.model.PersonName
import com.plbox.app.model.Result
import java.time.Instant
import java.time.LocalDate

// The Match centre's own model (content.md §2, §4, Appendix A). Pure data: built by CentreMappers and the
// Centre* derivations, read by ui/match.

// ---- States (content.md 2.1–2.2) -------------------------------------------------------------

/** The match state of content.md 2.1. Every match is in exactly one. */
enum class Phase {
    /** S0: kick-off more than 7 days away. */
    Quiet,
    /** S1: within 7 days, not yet match day. */
    Next,
    /** S2: match day (today's local date or < 12 h), no XI out yet. */
    MatchDay,
    /** S3: at least one XI out. */
    LineupsOut,
    /** S4. */
    FirstHalf,
    /** S5. */
    HalfTime,
    /** S6. */
    SecondHalf,
    /** S7: FT under 3 h ago. */
    JustFinished,
    /** S8. */
    After,
    /** S9 Postponed. */
    Postponed,
    /** S9 Not played: still PreMatch at kick-off + 3 h. */
    NotPlayed,
    /** S9 Abandoned. */
    Abandoned;

    val live get() = this == FirstHalf || this == HalfTime || this == SecondHalf
    val finished get() = this == JustFinished || this == After
    val preMatch get() = this == Quiet || this == Next || this == MatchDay || this == LineupsOut
    val calledOff get() = this == Postponed || this == NotPlayed
}

/** A match's state plus the sub-states the Match centre reads (content.md 2.2). */
data class Situation(
    val phase: Phase,
    /** S4 Early: FirstHalf, clock < 10, no goal or red yet. */
    val early: Boolean = false,
    /** S6 Late: SecondHalf, clock ≥ 80. */
    val late: Boolean = false,
    /** S6 Late and close: Late with |goal difference| ≤ 1. */
    val lateAndClose: Boolean = false,
    /** S8 Archived: either club has kicked off a later PL match, or FT was 7 days ago or more. */
    val archived: Boolean = false,
    /** Not in the current SeasonIndex (opened from Previous meetings). */
    val otherSeason: Boolean = false,
    /** Kick-off within 48 h (the header's time-large form). */
    val within48h: Boolean = false,
    /** Kick-off passed, still PreMatch, under 5 min. */
    val kickoffDue: Boolean = false,
    /** Kick-off passed by 5 min or more, still PreMatch. */
    val delayed: Boolean = false,
    /** Delayed by 45 min or more ("Delayed · awaiting update"). */
    val delayedLong: Boolean = false,
    /** Kick-off on a placeholder instant (Time TBC). */
    val timeTbc: Boolean = false,
    val homeXiOut: Boolean = false,
    val awayXiOut: Boolean = false,
    /** The followed club playing (the main club when both are followed), or null for a neutral match. */
    val followedClubId: String? = null,
    /** Whether [followedClubId] is the home side (null for a neutral match). */
    val followedHome: Boolean? = null,
    /** When the match ended (MOMENTUM period end; else an estimate). */
    val fullTimeAt: Instant? = null,
) {
    /** S3 proper: the followed side's XI is out (either side's for a neutral match). Before that, S3 Partial. */
    val xiNews: Boolean get() = phase == Phase.LineupsOut && when (followedHome) {
        null -> homeXiOut || awayXiOut
        true -> homeXiOut
        false -> awayXiOut
    }
    val partial: Boolean get() = phase == Phase.LineupsOut && homeXiOut != awayXiOut
}

// ---- COMMENTARY (A.4) -------------------------------------------------------------------------

data class CommentaryLine(
    /** Lower-cased type: "goal", "corner", "end 1", … */
    val type: String,
    /** The feed's formatted minute ("45'+2'"), or null for period lines. */
    val time: String?,
    val text: String,
    val at: Instant?,
    val team1: String? = null,
    val team2: String? = null,
    val player1: String? = null,
    val player2: String? = null,
) {
    /** Stable identity across polls. */
    val key: String get() = "${at?.epochSecond ?: 0}:$type:${text.hashCode()}"

    /** "45+2'" from "45'+2'"; null for period lines. */
    val minuteLabel: String? get() = time?.trim()?.takeIf { t -> t.any(Char::isDigit) }?.replace("'+", "+")

    /** Elapsed match minute (45'+2' → 47), or null. */
    val minuteValue: Int? get() {
        val t = time?.trim()?.takeIf { it.any(Char::isDigit) } ?: return null
        val parts = t.replace("'", "").split('+').mapNotNull { it.trim().toIntOrNull() }
        return parts.sum().takeIf { parts.isNotEmpty() }
    }
}

// ---- MOMENTUM extras --------------------------------------------------------------------------

/** One MOMENTUM prediction minute with both sides' threat, for threat share and the chart. */
data class ThreatPoint(val half: Half, val minute: Int, val home: Float, val away: Float) {
    val combined: Float get() = home - away
}

data class MomentumGoal(
    val clubId: String,
    val half: Half,
    val minute: Int,
    val scorerId: String?,
    val scorerName: String?,
    val assistId: String?,
    val assistName: String?,
    /** "G", "PG", "OG". */
    val type: String?,
    val at: Instant?,
)

data class MomentumCard(
    val clubId: String,
    val half: Half,
    val minute: Int,
    val playerId: String?,
    val playerName: String?,
    /** "YC", "Y2C", "RC". */
    val type: String?,
    val reason: String?,
    val at: Instant?,
)

data class MomentumSub(
    val clubId: String,
    val half: Half,
    val minute: Int,
    val onId: String?,
    val onName: String?,
    val offId: String?,
    val offName: String?,
    /** "Injury", "Tactical". */
    val reason: String?,
    val at: Instant?,
) {
    val injury: Boolean get() = reason.equals("Injury", ignoreCase = true)
}

/** Everything the Match centre reads from MOMENTUM. */
data class MomentumFacts(
    val threat: List<ThreatPoint>,
    val periods: List<MatchPeriod>,
    /** Real half lengths in minutes by period id (`lengthMin`), once a half has ended. */
    val lengths: Map<Int, Int>,
    val goals: List<MomentumGoal>,
    val cards: List<MomentumCard>,
    val subs: List<MomentumSub>,
    /** All six officials, VAR included. */
    val officials: List<Official>,
    val attendance: Int?,
) {
    val firstHalfEnd: Instant? get() = periods.firstOrNull { it.id == 1 }?.end
    val fullTime: Instant? get() = periods.filter { it.id >= 2 }.maxByOrNull { it.id }?.end
    /** The announced added time of the period being played, or of [periodId]. */
    fun announced(periodId: Int): Int? = periods.firstOrNull { it.id == periodId }?.injuryMinutes

    companion object {
        val EMPTY = MomentumFacts(emptyList(), emptyList(), emptyMap(), emptyList(), emptyList(), emptyList(), emptyList(), null)
    }
}

// ---- CONTENT (A.3) ----------------------------------------------------------------------------

enum class ContentClass { LiveBlog, Highlights, TeamNews, LineupArticle, Postponement, Preview, Report, Reaction }

data class ContentItem(
    val id: Long,
    val cls: ContentClass,
    val title: String,
    val summary: String?,
    val url: String,
    val image: String?,
    val published: Instant,
)

// ---- FPL (A.1, A.2 TopPerformers) -------------------------------------------------------------

data class TopPerformer(
    /** PL player id (FPL `code`). */
    val playerId: String,
    val name: PersonName,
    val clubId: String,
    val bps: Int,
    val bonus: Int,
    /** "1 goal", "6 saves, clean sheet", "14 defensive actions", "30 BPS". */
    val reason: String,
    /** 1-based BPS rank; players level on BPS share it ([tied], shown "=3"). */
    val rank: Int = 1,
    val tied: Boolean = false,
)

data class TopPerformers(val players: List<TopPerformer>, val provisional: Boolean)

// ---- Tables (A.2) -----------------------------------------------------------------------------

/** One club's line in a derived table. [position] is shared by clubs equal on points, GD and goals for. */
data class TableLine(
    val club: Club,
    val position: Int,
    /** Another club shares [position] (shown "="). */
    val tied: Boolean,
    val played: Int,
    val won: Int,
    val drawn: Int,
    val lost: Int,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val points: Int,
    val form: List<Result> = emptyList(),
) {
    val goalDifference: Int get() = goalsFor - goalsAgainst
}

/** A table row as shown: the line, its movement against the comparison table, and the live match if any. */
data class TableRowView(
    val line: TableLine,
    /** Places moved against the comparison (positive = up), or null without one. */
    val movement: Int?,
    /** The club's match being played now (rows show "1–0 67'" in place of form). */
    val live: Match? = null,
)

/** The mode a table is in at a moment (content.md 5.2, 4.9). */
enum class TableMode {
    /** Inside a day window: AsItStands against Baseline. */
    AsItStands,
    /** A day window's matches all finished ("Final for today"). */
    FinalForDay,
    /** Outside a day window: STANDINGS against RoundStart. */
    Official,
    /** DayTable(d): the table at the end of a past match day. */
    AfterDay,
    /** No club has played yet. */
    BeforeSeason,
}

data class TableView(
    val mode: TableMode,
    /** "As it stands · 1 live", "Final for today", "After Thu 3 Dec", "Before the season". */
    val title: String,
    /** "▲▼ since Tue 1 Dec" outside a window; null otherwise. */
    val subtitle: String?,
    val rows: List<TableRowView>,
)

/** Stakes (A.2): positions after a 1–0 win, a 0–0 draw and a 0–1 defeat, and the qualifier (null for none). */
data class Stakes(val win: Int, val draw: Int, val loss: Int, val qualifier: String?) {
    /** "Win → 8th · Draw → 10th · Defeat → 11th · before today's other games". */
    val text: String get() = listOfNotNull(
        "Win → ${CentreTables.ordinal(win)}",
        "Draw → ${CentreTables.ordinal(draw)}",
        "Defeat → ${CentreTables.ordinal(loss)}",
        qualifier,
    ).joinToString(" · ")
}

/** TableImpact (A.2, A.6) for one club after full time. */
data class TableImpact(
    val clubId: String,
    val position: Int,
    val baseline: Int,
    val points: Int,
    /** Other matches of that London day are live or still to play. */
    val asItStands: Boolean,
    /** The match day has ended: dated "After Thu 3 Dec: …". */
    val day: LocalDate?,
    /** Nobody had played before that day (the season's first): a position, no movement. */
    val firstDay: Boolean = false,
) {
    val moved: Int get() = baseline - position
}
