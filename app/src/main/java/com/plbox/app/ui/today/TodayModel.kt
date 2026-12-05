package com.plbox.app.ui.today

import androidx.compose.runtime.Immutable
import com.plbox.app.model.AllTimeH2H
import com.plbox.app.model.Award
import com.plbox.app.model.Club
import com.plbox.app.model.Leader
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.model.NewsItem
import com.plbox.app.model.Result
import java.time.Instant
import java.time.LocalDate

/** Everything Today draws, in order (content.md §3.3). Built off the main thread by [TodayBuilder]. */
@Immutable
data class TodayUi(
    val sections: List<TodaySection>,
    val updatedAt: Instant?,
    /** Main club for the top-bar crest; null with no followed club. */
    val mainClub: Club?,
)

@Immutable
sealed interface TodaySection {
    val key: String
}

// ---- R: the games row ------------------------------------------------------------------------------

/**
 * The games row under Today's top bar (content.md §3.1): the round's matches in kick-off order (the previous
 * round's too while the current one has not started), with [RailNotice]s before the first live or upcoming match.
 * [anchor] is the item the row opens on; [matchweek] is the current round's, for the closing "Matchweek n" card.
 */
@Immutable
data class RailSection(val matchweek: Int, val items: List<RailItem>, val anchor: Int, override val key: String = "R") : TodaySection

@Immutable
sealed interface RailItem { val key: String }

/** A match card: [status] is "FT", "67'", "HT", "Sat 15:00", "Postponed"…; [followed]: a followed club plays. */
@Immutable
data class RailMatch(val match: Match, val status: String, val followed: Boolean) : RailItem {
    override val key: String get() = match.id
    val live: Boolean get() = match.isLive
    /** Called off (S9): drawn at 60 %. */
    val dimmed: Boolean get() = match.state == MatchState.Postponed
}

/** A league-wide notice in the row's card style: "International break" / "Back Sat 21 Nov". */
@Immutable
data class RailNotice(val eyebrow: String, val text: String, override val key: String) : RailItem

// ---- F: focus cards ------------------------------------------------------------------------------

enum class CardForm { Full, Strip, LiveCompact }

/** What the ink strip leads with. */
enum class Lead { None, Time, Score }

enum class Glyph { None, Ball }

@Immutable
data class KeyPlayer(
    val id: String,
    val surname: String,
    /** A count next to the name ("7" goals) or a short reason ("1 goal"). */
    val value: String? = null,
    val glyph: Glyph = Glyph.None,
    /** A caption above the cut-out ("Top performer", "Doubtful 75%"). */
    val caption: String? = null,
    val shirt: Int? = null,
)

@Immutable
data class PanelUi(
    val club: Club,
    /** "11th · 18 pts", "4-3-1-2", scorers "Iwobi 21'". */
    val line: String?,
    /** Oldest first, at most 5; empty hides the pills. */
    val form: List<Result>,
    val player: KeyPlayer?,
    /** Red cards for the score strip's marks. */
    val reds: Int = 0,
    /** From kick-off: one entry per scorer, minutes grouped ("Haaland 23', 61'"), in the order they first scored. */
    val scorers: List<String> = emptyList(),
    /** From kick-off: who was sent off and when ("Barcola 60'"). */
    val sentOff: List<String> = emptyList(),
)

enum class LineKind { Form, Now, Stakes, TeamNews, TheirNews, LineupsDue, Referee, Ban, Next, Last, LastMet, Impact, AsItStands, Momentum, Injury, Performer, Stats, Xi, NotStarting, Opponent, Info, Why, Eyebrow, KeyPlayer }

/** A player's face on a fact line (A2 key-player line): the avatar, and the words that follow it. */
@Immutable
data class Face(val playerId: String, val clubId: String?, val shirt: Int?, val label: String)

@Immutable
data class FactLine(
    val kind: LineKind,
    val text: String,
    /** S3 XI: names to emphasise as new starters. */
    val emphasis: List<String> = emptyList(),
    val strong: Boolean = false,
    /** [LineKind.Form]: home and away form, oldest first ("Form · W L W W D Spurs · Fulham …"). */
    val forms: Pair<List<Result>, List<Result>>? = null,
    /** [LineKind.KeyPlayer]: one face (a followed club's top scorer) or one per side (the no-club hero). */
    val faces: List<Face> = emptyList(),
)

@Immutable
data class FocusCardUi(
    val match: Match,
    /** The followed side, or null for the no-club hero. */
    val clubId: String?,
    val phase: Phase,
    val form: CardForm,
    val eyebrow: String?,
    val lead: Lead,
    /** Strip middle column, line 1 (chips are drawn for live/HT/FT states from [phase]). */
    val status: String?,
    /** Strip middle column, line 2. */
    val detail: String?,
    val home: PanelUi,
    val away: PanelUi,
    val lines: List<FactLine>,
    val highlights: HighlightsUi?,
    /** The no-club hero keeps its bell from S0 to S6. */
    val bell: Boolean,
    /** One-line text for the compact strip ("v Arsenal (H) · Sun 6 Dec · 16:30"). */
    val stripText: String,
    /** "As it stands: 9th ▲2" or "11th" on the strip. */
    val stripPosition: String?,
    /** "+4" added time, once announced. */
    val added: String? = null,
    val stopped: Boolean = false,
    /** S1 on a followed club's card: the structured parts the feature + pair layout draws (design.md 3.1). */
    val pre: PreMatchUi? = null,
    /** Live, half-time and full time: the scoreboard's bar and the tiles under it (design.md 3.1 D2). */
    val inMatch: InMatchUi? = null,
)

/** The in-match card's parts (S4–S8, design.md 3.1): the bar under the scoreboard and the facts as tiles. */
@Immutable
data class InMatchUi(
    /** The ink bar under the scoreboard: the Now line, "Back about 21:02", "Win · HT 1–0", "Win · FT yesterday". */
    val bar: String?,
    /** The followed club's result word ("Win", "Draw", "Defeat") leading [bar] at full time. */
    val result: String?,
    /** As it stands (live, half-time) or the table impact (full time). */
    val standing: StandingTile?,
    /** Late and close: where one more goal for either side would put the club. */
    val outcomes: List<Outcome> = emptyList(),
    val momentum: MomentumUi? = null,
    /** Half-time: xG, on target, possession; full time (S7): xG. */
    val stats: List<StatPair> = emptyList(),
    val player: PlayerTileUi? = null,
    val next: NextUi? = null,
)

/** [change] is places gained since Baseline (negative = lost); [headline] "Man City go top"; [caption] "29 pts · as it stands". */
@Immutable
data class StandingTile(val label: String, val headline: String?, val position: Int, val change: Int, val caption: String?)

/** One more goal by [club] would put the followed club [position], [change] places from where it stands. */
@Immutable
data class Outcome(val club: Club, val position: Int, val change: Int)

/** "Man City on top" with the last ten momentum readings: +1 home, −1 away, 0 even. */
@Immutable
data class MomentumUi(val caption: String, val segments: List<Int>)

/** "xG" 1.02 v 2.41; [homeShare] is the home side's share of the bar (0–1). */
@Immutable
data class StatPair(val label: String, val home: String, val away: String, val homeShare: Float)

/** The full-time player tile: "Top performer" / "Top rated" / "Top scorer", the name, "2 goals · FPL bonus 3". */
@Immutable
data class PlayerTileUi(val playerId: String, val clubId: String?, val shirt: Int?, val label: String, val name: String, val detail: String?)

/** The followed club's next match after full time. */
@Immutable
data class NextUi(val matchId: String, val opponent: Club, val home: Boolean, val whenText: String)

/**
 * The before-kick-off card's parts (content.md §3.4; design.md 3.1 "Next for"), for every state before the first
 * whistle — S0, S1, S2, S3, postponed and the no-club "Top match" hero: the ink strip (eyebrow, title, sub line, the
 * volt countdown pill, the bell on the no-club hero), the two club panels (dimmed when postponed) and the facts as
 * ordered [blocks]. No TV channel on this card.
 */
@Immutable
data class PreMatchUi(
    /** "International break", "Postponed", "Top-four clash · 2nd v 3rd"; volt over the title. */
    val eyebrow: String?,
    /** "Sun 6 Dec · 01:30", "Today · 01:30", "Kick-off 01:30", "Was Sun 6 Dec · 01:30". */
    val title: String,
    /** "Sunderland (H)", the ground, "4-3-3 v 4-1-4-1", "New date to be confirmed". */
    val sub: String?,
    /** The volt pill: "in 2 days", "in 8 h 23 min", "Kick-off due". */
    val countdown: String?,
    val dimmed: Boolean = false,
    val blocks: List<PreBlock> = emptyList(),
)

/** One fact block of the before-kick-off card, drawn in order on the card surface, 8 dp apart. */
@Immutable
sealed interface PreBlock {
    /** Both clubs' last five, mirrored under their panels, "Last 5" between. */
    data class Form(val home: List<Result>, val away: List<Result>) : PreBlock
    /** The followed club's top scorer as the wide feature tile. */
    data class Scorer(val tile: ScorerTile) : PreBlock
    /** The no-club hero: each side's top scorer, compact, side by side. */
    data class Scorers(val home: ScorerTile?, val away: ScorerTile?) : PreBlock
    /** Two tiles side by side (one stretches when alone). */
    data class Pair(val first: PreTile, val second: PreTile?) : PreBlock
    /** Where a win, a draw and a defeat leave the club; [qualifier] "on today's table". */
    data class Stakes(val win: Int, val draw: Int, val defeat: Int, val qualifier: String?) : PreBlock
    /** A club's team news row (→ Preview, team news): "No absences" with a check, else the absences. */
    data class News(val club: Club, val text: String, val clear: Boolean) : PreBlock
    /** A starting XI: "Man City XI", "2 changes", the eleven with new starters marked. */
    data class Xi(val club: Club, val head: String, val changes: String?, val text: String, val emphasis: List<String>) : PreBlock
    /** Line-ups out: one row, "Man City XI" and "2 changes", that opens the Line-ups tab. */
    data class XiSummary(val club: Club, val head: String, val changes: String?) : PreBlock
    /** One plain row with a crest or an icon: not starting, the opponent's XI, why it is off, a ban warning. */
    data class Row(val club: Club?, val kind: LineKind?, val text: String) : PreBlock
}

/** A tile in a [PreBlock.Pair]. */
@Immutable
sealed interface PreTile {
    data class Score(val result: MiniResult) : PreTile
    /** Label over a value, an optional caption under it: "Referee / Jarred Gillett", "Gap to the top / 4 behind 1st / Arsenal 27". */
    data class Info(val label: String, val value: String, val caption: String? = null) : PreTile
    data object FirstMeeting : PreTile
}

/** The followed club's top scorer: [mark] is "Doubtful 75%" or "Out" when FPL flags him. */
@Immutable
data class ScorerTile(val playerId: String, val clubId: String, val shirt: Int?, val surname: String, val goals: Int, val mark: String?)

/** A past result drawn as crest, score, crest: [label] "Last met" / "Reverse fixture" / "Last game", [caption] "May 2026" / "Wed 3 Dec". */
@Immutable
data class MiniResult(
    val home: Club,
    val away: Club,
    val homeScore: Int,
    val awayScore: Int,
    val label: String,
    val caption: String,
    /** The followed club's result, for "Won" / "Drew" / "Lost" on the last-game tile. */
    val result: Result? = null,
)

@Immutable
data class HighlightsUi(val title: String, val url: String, val image: String?)

@Immutable
data class FocusSection(
    val cards: List<FocusCardUi>,
    /** S9 one-line rows under the card ("Thu v Fulham postponed · new date TBC"). */
    val offRows: List<String>,
    val chooseClub: Boolean,
    override val key: String = "F",
) : TodaySection

// ---- O: other followed clubs ------------------------------------------------------------------------

@Immutable
data class OtherRow(val club: Club, val text: String, val matchId: String?, val match: Match? = null)

/** B: this matchweek's big games (components/BigGame.kt rule), live first, then by kick-off; three at most. */
@Immutable
data class BigGamesSection(val items: List<BigGameItem>, override val key: String = "B") : TodaySection

@Immutable
data class BigGameItem(val match: Match, val label: String, val homeCaption: String?, val awayCaption: String?)

/** Y: every match on today's date (device zone), kick-off order, without those already on the screen. */
@Immutable
data class TodayMatchesSection(val matches: List<Match>, override val key: String = "Y") : TodaySection

@Immutable
data class OtherClubsSection(val rows: List<OtherRow>, override val key: String = "O") : TodaySection

// ---- L: live now --------------------------------------------------------------------------------------

@Immutable
data class MatchRowUi(
    val match: Match,
    val tag: String? = null,
    val subLine: String? = null,
    /** One entry per scorer ("Marmoush 23', 67'"), then reds ("Red: Bassey 58'"); the row fits them as '+n' (A10). */
    val homeScorers: List<String> = emptyList(),
    val awayScorers: List<String> = emptyList(),
    val highlights: String? = null,
    val belled: Boolean = false,
)

@Immutable
data class LiveSection(val rows: List<MatchRowUi>, val more: Int, override val key: String = "L") : TodaySection

// ---- A / T: tables -------------------------------------------------------------------------------------

@Immutable
data class TableRowUi(
    val position: Int,
    val club: Club,
    /** "▲2", "▼1" or "". */
    val arrow: String,
    val played: Int,
    val gd: Int,
    val points: Int,
    val form: List<Result>,
    /** "1–0 67'" for a club playing now. */
    val live: String?,
    val followed: Boolean,
)

@Immutable
data class TableSection(
    val title: String,
    val caption: String?,
    val leader: TableRowUi?,
    val rows: List<TableRowUi>,
    val asItStands: Boolean,
    override val key: String,
) : TodaySection

// ---- D: results ------------------------------------------------------------------------------------------

@Immutable
data class DayGroup(val date: LocalDate, val label: String, val rows: List<MatchRowUi>)

@Immutable
data class ResultsSection(val subtitle: String?, val groups: List<DayGroup>, override val key: String = "D") : TodaySection

// ---- C: coming up -----------------------------------------------------------------------------------------

@Immutable
data class BigGameUi(
    val match: Match,
    val homePosition: Int,
    val awayPosition: Int,
    val homePoints: Int,
    val awayPoints: Int,
    val homeForm: List<Result>,
    val awayForm: List<Result>,
    val h2h: AllTimeH2H?,
)

@Immutable
data class ComingSection(
    val title: String,
    val big: BigGameUi?,
    val groups: List<DayGroup>,
    /** "This matchweek · 9 matches", collapsed until tapped. */
    val collapsedLabel: String?,
    val collapsed: List<DayGroup>,
    val matchweek: Int?,
    override val key: String = "C",
) : TodaySection

// ---- N / M: reading ---------------------------------------------------------------------------------------

@Immutable
data class NewsSection(
    val title: String,
    val items: List<NewsItem>,
    val more: Boolean,
    override val key: String,
    /** The matches its items are about, for the no-photo fallback tile (A7). */
    val matches: Map<String, Match> = emptyMap(),
) : TodaySection

// ---- W: squad watch ------------------------------------------------------------------------------------------

@Immutable
data class SquadRow(val playerId: String, val name: String, val group: String, val detail: String, val updated: String?)

@Immutable
data class SquadSection(val club: Club, val rows: List<SquadRow>, override val key: String = "W") : TodaySection

// ---- P / G -------------------------------------------------------------------------------------------------

@Immutable
data class AwardSection(val award: Award, val manager: Award?, override val key: String = "P") : TodaySection

@Immutable
data class BootSection(val top: List<Leader>, val ours: Leader?, override val key: String = "G") : TodaySection

@Immutable
data class FooterSection(val text: String, override val key: String = "footer") : TodaySection
