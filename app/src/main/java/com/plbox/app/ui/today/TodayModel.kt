package com.plbox.app.ui.today

import androidx.compose.runtime.Immutable
import com.plbox.app.model.AllTimeH2H
import com.plbox.app.model.Award
import com.plbox.app.model.Club
import com.plbox.app.model.Leader
import com.plbox.app.model.Match
import com.plbox.app.model.NewsItem
import com.plbox.app.model.Result
import java.time.Instant
import java.time.LocalDate

/** Everything Today draws, in order (content.md §3.3). Built off the main thread by [TodayBuilder]. */
@Immutable
data class TodayUi(
    val subtitle: String,
    val sections: List<TodaySection>,
    val updatedAt: Instant?,
    /** Main club for the top-bar crest; null with no followed club. */
    val mainClub: Club?,
)

@Immutable
sealed interface TodaySection {
    val key: String
}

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
data class OtherRow(val club: Club, val text: String, val matchId: String?)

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
