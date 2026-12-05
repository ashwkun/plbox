package com.plbox.app.live

import com.plbox.app.model.Commentary
import com.plbox.app.model.Lineup
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.MatchPeriod
import com.plbox.app.model.TeamStat
import java.time.Instant

/**
 * The notification layer's plain data (content.md section 6). Everything here is built by pure functions
 * ([AlertCopy], [AlertEngine], [LiveUpdates], [FixtureAlerts]) and turned into Android notifications only by
 * [MatchNotifier], so every word a notification carries is unit-tested without a device.
 */

/** Notification channel ids (content.md 6.1). Ids are kept from 0.1; [NEWS] is new. */
object Channels {
    // _v2: Android fixes a channel's sound at creation, so the channels that sound were re-created
    // with ninety's own alert sound (res/raw/ninety_alert); the old ids are deleted at start-up.
    const val GOALS = "goals_v2"
    const val EVENTS = "events_v2"
    const val PREMATCH = "prematch_v2"
    const val NEWS = "news"
    const val LIVE = "live"
}

/** One posted (or re-posted) notification, fully worded. */
data class AlertSpec(
    /** The notification tag; a re-post with the same tag replaces it (content.md 6.5 corrections). */
    val tag: String,
    val channel: String,
    val title: String,
    /** The collapsed line: meaning first. */
    val text: String,
    /** The expanded BigText, one fact per line (the first usually repeats [text]). Empty: no BigText. */
    val lines: List<String> = emptyList(),
    val subText: String? = null,
    /** The match this belongs to; null for club-level alerts (team news, awards, batched fixtures). */
    val matchId: String? = null,
    /** `plbox://…` opened on tap. */
    val link: String,
    val actions: List<AlertAction> = emptyList(),
    val icon: LargeIcon? = null,
    /** The club whose data colour tints the notification (`setColor`); null → the brand purple. */
    val colourClub: String? = null,
    /** Post without sound or vibration (catch-up, corrections, the news channel). */
    val silent: Boolean = false,
    /** Re-posts of the same tag never alert again. */
    val onlyAlertOnce: Boolean = false,
    /** Sort key within the match group (newest first): when the fact happened. */
    val at: Instant? = null,
    /** Group per match (content.md 6.5). Null keeps it out of any group. */
    val group: String? = matchId?.let { "match:$it" },
    /** The match group's summary notification (InboxStyle), not an alert of its own. */
    val summary: Boolean = false,
) {
    val bigText: String? get() = if (lines.isEmpty()) null else lines.joinToString("\n")
}

/** The large icon: a player's head crop on his club's colour, else the club's crest. */
data class LargeIcon(val clubId: String, val playerId: String? = null)

sealed interface AlertAction {
    val label: String

    /** "Mute until full time" (content.md A.6). */
    data class Mute(val matchId: String) : AlertAction {
        override val label get() = AlertCopy.MUTE
    }

    /** "Unpin" on the Live Update (required by Android for sports). */
    data class Unpin(val matchId: String) : AlertAction {
        override val label get() = "Unpin"
    }

    /** Open a `plbox://` link ("See line-ups"). */
    data class Open(override val label: String, val link: String) : AlertAction

    /** Open a web link ("Watch highlights"). */
    data class Web(override val label: String, val url: String) : AlertAction
}

/** What a poll asks the notifier to do. */
sealed interface AlertOp {
    data class Post(val spec: AlertSpec) : AlertOp
    data class Cancel(val tag: String) : AlertOp
}

/** One COMMENTARY entry with the per-type fields of content.md A.4 (`team1`, `team2`, `player1`). */
data class Call(
    val type: String,
    /** As the feed formats it: "67'", "90'+7'". */
    val time: String?,
    val text: String,
    val team1: String? = null,
    val team2: String? = null,
    val player1: String? = null,
    val at: Instant? = null,
) {
    val kind: String get() = type.trim().lowercase()

    companion object {
        fun of(c: Commentary) = Call(c.type, c.time, c.text, at = c.at)
    }
}

/** A booking or sending-off as MOMENTUM `card[]` reports it (type YC / Y2C / RC, `cardReason`). */
data class CardNote(val playerId: String, val clubId: String, val type: String, val reason: String?, val periodId: Int, val minute: Int)

/** A substitution as MOMENTUM `substitute[]` reports it, with `subReason` ("Injury", "Tactical"). */
data class SubNote(val offId: String, val onId: String?, val clubId: String, val reason: String?, val periodId: Int, val minute: Int)

/** MOMENTUM beyond the per-minute bars: real half lengths, announced added time, card and sub reasons. */
data class MatchNotes(
    val periods: List<PeriodNote> = emptyList(),
    val cards: List<CardNote> = emptyList(),
    val subs: List<SubNote> = emptyList(),
)

/** MOMENTUM `matchDetails.period[]`: `lengthMin` and `announcedInjuryTime` (seconds → minutes). */
data class PeriodNote(val id: Int, val start: Instant?, val end: Instant?, val lengthMin: Int?, val announcedMin: Int?)

/** One STANDINGS row, enough for TableAt / AsItStands / Baseline (content.md A.2). */
data class TableLine(val clubId: String, val played: Int, val points: Int, val goalsFor: Int, val goalsAgainst: Int, val name: String = clubId)

/**
 * The table inputs for "As it stands" and TableImpact: STANDINGS, the day window's matches (the current-round
 * poll, §7.2) and which of their finished results STANDINGS already counts.
 */
data class TableContext(
    val rows: List<TableLine>,
    val today: List<Match>,
    val counted: Set<String>,
)

/** A followed player's FPL status, for BanWatch and the team-news digest (content.md A.1). */
data class FplNote(
    val playerId: String,
    val clubId: String,
    val name: String,
    val status: String,
    val chance: Int?,
    val news: String,
    val yellows: Int,
)

/**
 * Everything one poll knows about a watched match. Null fields were not fetched (or failed) this poll; the
 * engine then leaves what depends on them alone.
 */
data class MatchSnapshot(
    val match: Match,
    val now: Instant,
    /** EVENTS with names filled in; null when the call failed (then no goal can be named this poll). */
    val events: List<MatchEvent>? = null,
    val homeLineup: Lineup? = null,
    val awayLineup: Lineup? = null,
    /** Each side's last starting XI (CLUB_FORM `form[0]` → LINEUPS), for XIChanges. */
    val homeLastXi: Lineup? = null,
    val awayLastXi: Lineup? = null,
    /** The opponents those last XIs played, for "Same XI as v Sunderland". */
    val homeLastOpponent: String? = null,
    val awayLastOpponent: String? = null,
    /** Newest-first or oldest-first COMMENTARY; order doesn't matter, [Call.at] and [Call.time] are read. */
    val calls: List<Call>? = null,
    val stats: List<TeamStat>? = null,
    val notes: MatchNotes? = null,
    val periods: List<MatchPeriod> = emptyList(),
    val referee: String? = null,
    val table: TableContext? = null,
    /** Each club's next PL match after this one (ban alerts, the FT "Next ·" line). */
    val next: Map<String, Match> = emptyMap(),
    /** How many PL matches each club has played including this one (ban thresholds). */
    val clubMatchNumber: Map<String, Int> = emptyMap(),
    /** FPL statuses of both squads, by PL player id; null when FPL is down. */
    val fpl: Map<String, FplNote>? = null,
    /** FPL_BOOT (starts, departures, news) for "Not in squad" ([com.plbox.app.data.MatchCentre.notInSquad]); null when FPL is down. */
    val boot: com.plbox.app.data.Fpl.Boot? = null,
    /** PL squad refs of the followed sides, by club id then player id (names for FPL-only regulars). */
    val squads: Map<String, Map<String, com.plbox.app.model.PlayerRef>> = emptyMap(),
    /** A highlights item for this match: its link. */
    val highlights: String? = null,
)

/** The user's settings as the engine needs them for one match. */
data class AlertScope(
    val followed: Set<String>,
    val main: String?,
    val belled: Boolean,
    /** "Mute this match" / "Mute until full time": every row silenced except Live score; FT posts silently. */
    val muted: Boolean,
    val rows: Map<com.plbox.app.data.Alert, Boolean>,
    /** The Match centre is showing this match ([VisibleMatch]): goals, reds and penalties post silently. */
    val visible: Boolean = false,
) {
    fun on(row: com.plbox.app.data.Alert): Boolean = rows[row] ?: row.default
}
