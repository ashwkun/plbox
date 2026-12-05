package com.plbox.app.ui.club

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plbox.app.data.ClassedNews
import com.plbox.app.data.ClubLogic
import com.plbox.app.data.ClubState
import com.plbox.app.data.MatchSheet
import com.plbox.app.model.EventKind
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.Result
import com.plbox.app.model.Side
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.AnimatedScore
import com.plbox.app.ui.components.BallGlyph
import com.plbox.app.ui.components.BellToggle
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.CrestPlate
import com.plbox.app.ui.components.LiveChip
import com.plbox.app.ui.components.RedCardMark
import com.plbox.app.ui.components.StatusChip
import com.plbox.app.ui.nav.LocalAppActions
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.nav.SharedKeys
import com.plbox.app.ui.nav.sharedBounds
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.OnColour
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import java.time.Duration
import java.time.Instant
import com.plbox.app.app
import java.time.temporal.ChronoUnit

/*
 * The Overview's first card per club state (content.md 5.3 row 1, design.md 3.6 "Next match"). Every line is one
 * of the A.6 templates; a line whose fact is not true is absent, never a placeholder.
 */

const val FROM_FOCUS = "club-focus"
const val FROM_NEXT = "club-next"

/**
 * The one card at the top of the Overview: in every state with a match — next, match day,
 * live, result, postponed, abandoned — the app's one match card ([ClubMatchCard], the big game card's skeleton),
 * with the highlights under it after full time; "Season over" without one.
 */
@Composable
fun FocusCard(core: ClubCore, highlights: ClassedNews?, modifier: Modifier = Modifier) {
    val m = core.focus.match ?: return SeasonOverCard(core, modifier)
    Column(modifier.padding(horizontal = Space.screen)) {
        ClubMatchCard(core, m, Modifier.fillMaxWidth(), from = FROM_FOCUS)
        if (core.focus.state.result && highlights != null) {
            Spacer(Modifier.height(8.dp))
            HighlightsTile(highlights, m)
        }
    }
}

/**
 * A club page match as the fixed-size match card: "Matchweek 14" over the day or the state, the clubs' colour
 * halves with "2nd · 26 pts" where the table window knows them, the time or the score in the ink column.
 */
@Composable
fun ClubMatchCard(core: ClubCore, m: Match, modifier: Modifier = Modifier, from: String = FROM_NEXT) {
    // The whole table (League caches it), so the opponent has its "8th · 19 pts" even outside the table window.
    val app = androidx.compose.ui.platform.LocalContext.current.app
    val table = androidx.compose.runtime.produceState<com.plbox.app.model.Table?>(null) { value = runCatching { app.league.table() }.getOrNull() }.value
    val rows = remember(core.view, table) {
        buildMap<String, Pair<Int, Int>> {
            table?.rows?.forEach { put(it.club.id, it.position to it.overall.points) }
            core.view.table.forEach { put(it.line.club.id, it.line.position to it.line.points) }
            core.view.row?.let { put(it.club.id, it.position to it.overall.points) }
        }
    }
    fun cap(id: String) = rows[id]?.let { (p, pts) -> "${Format.ordinal(p)} · $pts pts" }
    com.plbox.app.ui.components.BigGameCard(
        m, Format.matchweek(m.matchweek), cap(m.home.club.id), cap(m.away.club.id), modifier, sharedFrom = from, now = core.now,
    )
}

// ---- Copy (A.6) -----------------------------------------------------------------------------------

object ClubCopy {
    /** "Next · Sun 6 Dec · 16:30 · Arsenal (H)". */
    fun next(m: Match, clubId: String): String {
        val opp = m.opponentOf(clubId).club.shortName
        val time = if (m.tbc) "Time TBC" else Format.time(m.kickoff)
        return "Next · ${Format.shortDate(m.kickoff)} · $time · $opp (${if (m.isHome(clubId)) "H" else "A"})"
    }

    /**
     * XI changes as card lines: "Unchanged XI"; "1 change: Gray in for Sarr"; from two changes on, a line each for
     * who came in and who dropped out ("3 changes · in: Gray, Gallagher, Porro", "Out: Sarr, Bissouma, Spence").
     */
    fun changes(c: com.plbox.app.data.XiChanges): List<String> {
        val ins = c.ins.joinToString(", ") { it.name.surname }
        val outs = c.outs.joinToString(", ") { it.name.surname }
        return when (c.ins.size) {
            0 -> listOf("Unchanged XI")
            1 -> listOf("1 change: $ins in" + if (outs.isNotEmpty()) " for $outs" else "")
            else -> listOfNotNull("${c.ins.size} changes · in: $ins", outs.takeIf { it.isNotEmpty() }?.let { "Out: $it" })
        }
    }

    /** "Last · L · Leeds 1–0 Spurs": the result letter for perspective, the score home–away (Principle 11). */
    fun last(m: Match, clubId: String): String? {
        val r = m.resultFor(clubId) ?: return null
        return "Last · ${r.letter} · ${m.home.club.shortName} ${score(m)} ${m.away.club.shortName}"
    }

    /** The score home–away, always (Principle 11): "1–0" for Leeds 1–0 Spurs, whichever side we are. */
    fun score(m: Match): String = "${m.home.score ?: 0}${Format.DASH}${m.away.score ?: 0}"

    /** A form or recent-match line: "1–0 · A · L" (score home–away, then our venue and result). */
    fun formLine(m: Match, clubId: String): String =
        listOfNotNull(score(m), if (m.isHome(clubId)) "H" else "A", m.resultFor(clubId)?.letter).joinToString(" · ")

    fun word(r: Result): String = when (r) { Result.Win -> "Win"; Result.Draw -> "Draw"; Result.Loss -> "Defeat" }

    /** S1 date line: "Sun 6 Dec · 16:30 · in 3 days", "Tomorrow · 15:00", days only (never hours). */
    fun when1(m: Match, now: Instant): String {
        // The kick-off time is in the fixture's chip already (design.md 3.6): "Sun 6 Dec · in 3 days", never twice.
        val days = ChronoUnit.DAYS.between(Format.date(now), Format.date(m.kickoff))
        return when {
            days <= 0L -> "Today"
            days == 1L -> "Tomorrow · ${Format.shortDate(m.kickoff)}"
            else -> "${Format.shortDate(m.kickoff)} · in $days days"
        }
    }

    /** S2 countdown: "in 3 h 12 min", "in 42 min", "Kick-off due". */
    fun countdown(m: Match, now: Instant): String {
        val d = Duration.between(now, m.kickoff)
        if (d.isNegative || d.isZero) return "Kick-off due"
        val h = d.toHours()
        val min = d.toMinutesPart()
        return if (h == 0L) "in $min min" else "in $h h $min min"
    }

    /** [side]'s goals in EVENTS, in match order. */
    private fun goals(sheet: MatchSheet?, side: Side): List<MatchEvent> =
        sheet?.events.orEmpty().filter { it.isGoal && it.clubId == side.club.id }.sortedWith(compareBy({ it.half.ordinal }, { it.minute }))

    /** EVENTS has more goals for either side than MATCH's score: MATCH is the older copy. */
    fun eventsAhead(m: Match, sheet: MatchSheet): Boolean =
        goals(sheet, m.home).size > (m.home.score ?: 0) || goals(sheet, m.away).size > (m.away.score ?: 0)

    /**
     * One side's scorers: "Marmoush 23', 67' (pen)" per player, in match order, surnames as Today writes them. Never
     * more goals than the side's MATCH score (the header is the truth, Principle 9).
     */
    fun scorers(sheet: MatchSheet?, side: Side): List<String> {
        val events = goals(sheet, side).let { g -> side.score?.let { g.take(it) } ?: g }
        if (events.isEmpty()) return emptyList()
        val byPlayer = LinkedHashMap<String, MutableList<MatchEvent>>()
        events.forEach { byPlayer.getOrPut(it.playerId ?: it.key) { mutableListOf() } += it }
        return byPlayer.map { (id, es) ->
            val name = nameOf(sheet, id)
            val mins = es.joinToString(", ") { e ->
                e.label + when (e.kind) { EventKind.PenaltyGoal -> " (pen)"; EventKind.OwnGoal -> " (og)"; else -> "" }
            }
            "$name $mins"
        }
    }

    /** "Red: Bassey 58'" for each red card of [clubId]. */
    fun reds(sheet: MatchSheet?, clubId: String): List<String> =
        sheet?.events.orEmpty().filter { it.isRed && it.clubId == clubId }.map { "Red: ${nameOf(sheet, it.playerId)} ${it.label}" }

    /** "Off injured: Odobert 34'" (followed side). */
    fun offInjured(sheet: MatchSheet?, clubId: String): String? {
        val offs = sheet?.injuredOff.orEmpty().filter { it.clubId == clubId }
        if (offs.isEmpty()) return null
        return "Off injured: " + offs.joinToString(", ") { o -> "${o.playerId?.let { nameOf(sheet, it) } ?: o.name} ${o.minute}'" }
    }

    fun nameOf(sheet: MatchSheet?, playerId: String?): String {
        val ref = listOfNotNull(sheet?.home, sheet?.away).firstNotNullOfOrNull { it.find(playerId) }?.ref
        return ref?.name?.let(com.plbox.app.ui.today.TodayFacts::brief) ?: "Own goal"
    }

    /** "Top performer: Bergvall · 1 goal · FPL bonus 1 (provisional)" (S7 line 7), or null without FPL. */
    fun topPerformer(t: com.plbox.app.data.matchcentre.TopPerformers?, clubId: String, sheet: MatchSheet?): String? {
        val p = t?.players?.filter { it.clubId == clubId }?.maxWithOrNull(compareBy({ it.bps }, { it.bonus })) ?: return null
        val name = listOfNotNull(sheet?.home, sheet?.away).firstNotNullOfOrNull { it.find(p.playerId) }?.ref?.name
            ?.let(com.plbox.app.ui.today.TodayFacts::brief) ?: com.plbox.app.ui.today.TodayFacts.brief(p.name)
        val bonus = if (p.bonus > 0) "FPL bonus ${p.bonus}" + if (t.provisional) " (provisional)" else "" else null
        return listOfNotNull("Top performer: $name", p.reason.takeIf { it.isNotBlank() }, bonus).joinToString(" · ")
    }
}

// ---- Large fixture row -------------------------------------------------------------------------

/**
 * ScoreLineRow-large (3.6): crest plates 48 with short names titleMedium below, and [centre] (time, score) in
 * between. Crests and centre are shared elements into the Match header.
 */
@Composable
fun BigFixture(match: Match, from: String, modifier: Modifier = Modifier, nameColor: Color = PlTheme.colors.onSurface, centre: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FixtureSide(match, true, from, nameColor, Modifier.weight(1f))
        Box(Modifier.width(124.dp).sharedBounds(SharedKeys.scoreBug(match.id, from)), contentAlignment = Alignment.Center) { centre() }
        FixtureSide(match, false, from, nameColor, Modifier.weight(1f))
    }
}

@Composable
private fun FixtureSide(match: Match, home: Boolean, from: String, color: Color, modifier: Modifier) {
    val side = if (home) match.home else match.away
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        ClubCrest(
            // Dark navy and black badges (Spurs, Newcastle) vanish on the dark card: give them the light plate there.
            side.club, 48.dp, plate = if (PlTheme.colors.isDark && PlTheme.backdrop != com.plbox.app.ui.theme.Backdrop.Colour) CrestPlate.Circle else CrestPlate.Auto,
            reservePlate = true, clickable = false,
            sharedKey = SharedKeys.matchCrest(match.id, home, from),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            side.club.shortName, style = PlTheme.typography.titleMedium, color = color, maxLines = 2, textAlign = TextAlign.Center,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(13.sp, 16.sp, 1.sp),
        )
        if (side.redCards > 0) RedCardMark(side.redCards, Modifier.padding(top = 4.dp))
    }
}

// ---- S0 / S1: Next match ---------------------------------------------------------------------------

/**
 * Next match card (3.6): eyebrow "Next match · Matchweek 15", the large fixture with the time, the S1 date line,
 * the all-time H2H bar and the bell; [bridging] adds "Last · W 2–1 v Fulham" (S0 always, S1 under 72 h).
 */
@Composable
fun NextMatchCard(core: ClubCore, m: Match, modifier: Modifier = Modifier, bridging: Boolean = false, extras: ClubExtras? = LocalClubExtras.current) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val settings = LocalSettings.current
    val actions = LocalAppActions.current
    PageCard(modifier.testTag("match-row"), onClick = { nav.openMatch(m.id, from = FROM_NEXT) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow("Next match · ${Format.matchweek(m.matchweek)}", Modifier.weight(1f))
            // A followed club's match already gets every alert (content.md 4.1): it offers "Mute this match", not a bell.
            if (settings.followsEither(m)) MuteControl(m)
            else BellToggle(on = settings.alertsOn(m), onToggle = { actions.setMatchAlerts(m, it) }, size = 40.dp)
        }
        Spacer(Modifier.height(8.dp))
        BigFixture(m, FROM_NEXT) {
            Box(Modifier.clip(RoundedCornerShape(Radii.smallTile)).background(colors.well).padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text(if (m.tbc) "TBC" else Format.time(m.kickoff), style = PlType.scoreS, color = colors.onSurface)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(ClubCopy.when1(m, core.now), style = PlTheme.typography.bodyMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        val h2h = extras?.h2h?.takeIf { extras.h2hFor == m.id && it.meetings > 0 }
        if (h2h != null) {
            Spacer(Modifier.height(16.dp))
            val (hc, ac) = ClubColors.dataPair(m.home.club.palette, m.away.club.palette, colors.card, colors.isDark, colors.onSurfaceVariant)
            H2hBar(h2h.homeWins, h2h.draws, h2h.awayWins, hc, ac)
            Spacer(Modifier.height(4.dp))
            Text("All-time Premier League · ${h2h.meetings} meetings", style = PlTheme.typography.labelSmall, color = colors.caption, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        val last = core.focus.last
        if (bridging && last != null) {
            val showLast = core.focus.state == ClubState.Quiet ||
                Duration.between(ClubLogic.ftAt(last), core.now) < Duration.ofHours(72)
            val r = last.resultFor(core.club.id)
            if (showLast && r != null) {
                Spacer(Modifier.height(12.dp))
                val words = "${last.home.club.shortName} ${ClubCopy.score(last)} ${last.away.club.shortName}"
                BridgeLine(
                    words, tag = "match-row",
                    lead = {
                        Text("Last", style = PlTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                        com.plbox.app.ui.components.FormPills(listOf(r), size = 16.dp)
                    },
                    description = ClubCopy.last(last, core.club.id),
                ) { nav.openMatch(last.id, from = FROM_FOCUS) }
            }
        }
    }
}

/**
 * "Mute this match" for a followed club's match, "Muted · Undo" once set (content.md 4.1, the match header's control):
 * a text button, 48 dp tall, never a bell.
 */
@Composable
fun MuteControl(m: Match, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val settings = LocalSettings.current
    val actions = LocalAppActions.current
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val muted = !settings.alertsOn(m)
    Row(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(50))
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = if (muted) "Undo mute" else "Mute this match") {
                haptics.performHapticFeedback(if (muted) androidx.compose.ui.hapticfeedback.HapticFeedbackType.ToggleOn else androidx.compose.ui.hapticfeedback.HapticFeedbackType.ToggleOff)
                actions.setMatchAlerts(m, muted)
            }
            .testTag("bell")
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val fade = PlTheme.motion.fastEffectsSpec<Float>()
        AnimatedContent(muted, transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) }, label = "mute") { on ->
            if (on) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Muted ·", style = PlTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                    Text("Undo", style = PlTheme.typography.labelLarge, color = colors.primary)
                }
            } else {
                Text("Mute this match", style = PlTheme.typography.labelLarge, color = colors.primary)
            }
        }
    }
}

/** A bridging line (A.6) in a well, tappable. */
@Composable
fun BridgeLine(
    text: String,
    tag: String? = null,
    /** Leading content before [text] ("Last" and a 16 dp result pill), 8 dp apart. */
    lead: (@Composable () -> Unit)? = null,
    /** The whole line read as one (the pill is a graphic): "Last · D · Brentford 1–1 Arsenal". */
    description: String? = null,
    onClick: () -> Unit,
) {
    val colors = PlTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.smallTile))
            .background(colors.well)
            .clickable(onClick = onClick)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .then(if (description != null) Modifier.clearAndSetSemantics { contentDescription = description } else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        lead?.invoke()
        Text(text, style = PlTheme.typography.labelLarge, color = colors.onSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        com.plbox.app.ui.components.PlIcon(com.plbox.app.ui.components.PlIcons.chevronRight, null, size = 18.dp, tint = colors.caption)
    }
}

// ---- S2 / S3: Match day --------------------------------------------------------------------------

@Composable
private fun MatchDayCard(core: ClubCore, m: Match, modifier: Modifier) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val clubId = core.club.id
    val xiOut = core.focus.state == ClubState.LineupsOut
    PageCard(modifier.testTag("match-row"), onClick = { nav.openMatch(m.id, section = if (xiOut) "lineups" else null, from = FROM_FOCUS) }) {
        Eyebrow("Match day · ${Format.matchweek(m.matchweek)}", color = colors.primary)
        Spacer(Modifier.height(8.dp))
        BigFixture(m, FROM_FOCUS) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (m.tbc) "TBC" else Format.time(m.kickoff), style = PlType.scoreL, color = colors.onSurface)
                Text(ClubCopy.countdown(m, core.now), style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        Format.ground(m.venue)?.let { CardLine(it, Modifier.fillMaxWidth().align(Alignment.CenterHorizontally)) }
        if (!xiOut) {
            CardLine("Line-ups due about ${Format.time(m.kickoff.minus(Duration.ofMinutes(65)))}")
        } else {
            val mine = core.sheet?.lineupOf(clubId)
            if (mine != null) {
                Spacer(Modifier.height(8.dp))
                CardLine("${core.club.shortName} XI" + (mine.formation?.let { " · ${formation(it)}" } ?: ""), strong = true)
                Text(
                    mine.lines.joinToString("; ") { line -> line.joinToString(", ") { p -> p.ref.name.surname + if (p.captain) " (c)" else "" } },
                    style = PlTheme.typography.bodyMedium, color = colors.onSurface,
                )
                core.changes?.let { c ->
                    Spacer(Modifier.height(6.dp))
                    ClubCopy.changes(c).forEach { CardLine(it) }
                    Spacer(Modifier.height(6.dp))
                }
                val bench = mine.bench.take(4).joinToString(", ") { it.ref.name.surname }
                if (bench.isNotEmpty()) CardLine("On the bench: $bench" + if (mine.bench.size > 4) " +${mine.bench.size - 4}" else "")
                val opp = core.sheet.lineupOf(m.opponentOf(clubId).club.id)
                CardLine(if (opp == null) "${m.opponentOf(clubId).club.shortName} XI not out yet" else "${m.opponentOf(clubId).club.shortName} ${opp.formation?.let(::formation) ?: ""}".trim())
            }
        }
        core.view.stakes?.let {
            Spacer(Modifier.height(8.dp))
            CardLine(it, strong = true)
        }
    }
}

/** "4231" → "4-2-3-1". */
fun formation(f: String): String = if ('-' in f) f else f.toCharArray().joinToString("-")

// ---- S4–S6: Live ------------------------------------------------------------------------------------

@Composable
private fun LiveCard(core: ClubCore, m: Match, modifier: Modifier) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val sheet = core.sheet
    Column(
        modifier
            .padding(horizontal = Space.screen)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.card))
            .background(colors.ink)
            .clickable { nav.openMatch(m.id, section = "live", from = FROM_FOCUS) }
            .testTag("match-row")
            .padding(16.dp),
    ) {
        OnColour {
            CompositionLocalProvider(LocalContentColor provides colors.onInk) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Eyebrow(Format.matchweek(m.matchweek), Modifier.weight(1f), color = colors.onInkVariant)
                    if (core.focus.state == ClubState.HalfTime) StatusChip("Half-time", textColor = colors.volt) else LiveChip(m.clockLabel)
                }
                Spacer(Modifier.height(8.dp))
                BigFixture(m, FROM_FOCUS, nameColor = colors.onInk) {
                    AnimatedScore(m.home.score ?: 0, m.away.score ?: 0, PlType.scoreXL, color = colors.onInk)
                }
                val homeScorers = ClubCopy.scorers(sheet, m.home)
                val awayScorers = ClubCopy.scorers(sheet, m.away)
                if (homeScorers.isNotEmpty() || awayScorers.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth()) {
                        ScorerColumn(homeScorers, Alignment.Start, Modifier.weight(1f))
                        Spacer(Modifier.width(16.dp))
                        ScorerColumn(awayScorers, Alignment.End, Modifier.weight(1f))
                    }
                }
                val reds = ClubCopy.reds(sheet, m.home.club.id) + ClubCopy.reds(sheet, m.away.club.id)
                reds.forEach { Text(it, style = PlTheme.typography.bodySmall, color = colors.onInkVariant) }
                // The Now line (§5.3 S4–S6 row 1), Today's own A.5 line: "Fulham lead · 21'"; at half-time
                // "Half-time · back about 21:02".
                core.nowLine?.let { line ->
                    Spacer(Modifier.height(8.dp))
                    val enter = PlTheme.motion.defaultEffectsSpec<Float>()
                    val exit = PlTheme.motion.fastEffectsSpec<Float>()
                    androidx.compose.animation.AnimatedContent(
                        targetState = line,
                        transitionSpec = {
                            (androidx.compose.animation.fadeIn(enter) togetherWith androidx.compose.animation.fadeOut(exit))
                                .using(androidx.compose.animation.SizeTransform(clip = false))
                        },
                        label = "club-now",
                    ) { text ->
                        Text(text, style = PlTheme.typography.bodyMedium, color = colors.onInk, maxLines = 2)
                    }
                }
                if (core.focus.state == ClubState.HalfTime) ClubCopy.offInjured(sheet, core.club.id)?.let { Text(it, style = PlTheme.typography.bodyMedium, color = colors.onInk) }
                core.view.asItStands?.let {
                    Spacer(Modifier.height(10.dp))
                    // On ink: the arrow in the bright win/loss (A31), the rest volt.
                    Text(arrowed(it, onInk = true), style = PlTheme.typography.titleSmall, color = colors.volt)
                }
            }
        }
    }
}

@Composable
private fun ScorerColumn(lines: List<String>, align: Alignment.Horizontal, modifier: Modifier) {
    Column(modifier, horizontalAlignment = align, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        lines.forEach { line ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BallGlyph(size = 12.dp, contentDescription = null)
                Text(line, style = PlTheme.typography.bodySmall, fontWeight = FontWeight.Medium, maxLines = 2)
            }
        }
    }
}

// ---- S7 / S8: Result ------------------------------------------------------------------------------

@Composable
private fun ResultCard(core: ClubCore, m: Match, highlights: ClassedNews?, modifier: Modifier) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val clubId = core.club.id
    val sheet = core.sheet
    val r = m.resultFor(clubId)
    PageCard(modifier.testTag("match-row"), onClick = { nav.openMatch(m.id, from = FROM_FOCUS) }) {
        if (highlights != null) {
            HighlightsTile(highlights, m)
            Spacer(Modifier.height(12.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow("Full time · ${Format.matchweek(m.matchweek)}", Modifier.weight(1f))
            if (r != null) ResultWord(r)
        }
        Spacer(Modifier.height(8.dp))
        BigFixture(m, FROM_FOCUS) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Format.score(m) ?: "", style = PlType.scoreXL, color = colors.onSurface)
                Format.halfTime(m)?.let { Text(it, style = PlTheme.typography.labelSmall, color = colors.caption) }
            }
        }
        val homeScorers = ClubCopy.scorers(sheet, m.home)
        val awayScorers = ClubCopy.scorers(sheet, m.away)
        if (homeScorers.isNotEmpty() || awayScorers.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            CompositionLocalProvider(LocalContentColor provides colors.onSurfaceVariant) {
                Row(Modifier.fillMaxWidth()) {
                    ScorerColumn(homeScorers, Alignment.Start, Modifier.weight(1f))
                    Spacer(Modifier.width(16.dp))
                    ScorerColumn(awayScorers, Alignment.End, Modifier.weight(1f))
                }
            }
        }
        val top = LocalClubTop.current?.takeIf { it.matchId == m.id }?.top
        val lines = buildList {
            ClubCopy.reds(sheet, clubId).forEach { add(it to false) }
            core.view.impact?.let { add(it to true) }
            ClubCopy.topPerformer(top, clubId, sheet)?.let { add(it to false) }
            ClubCopy.offInjured(sheet, clubId)?.let { add(it to false) }
        }
        if (lines.isNotEmpty()) Spacer(Modifier.height(12.dp))
        lines.forEach { (text, strong) ->
            Text(
                arrowed(text),
                style = if (strong) PlTheme.typography.titleSmall else PlTheme.typography.bodyMedium,
                color = if (strong) colors.onSurface else colors.onSurfaceVariant,
            )
        }
    }
}

/** ▲n / ▼n in a line in the win / loss colours (never live red); [onInk] uses the dark-theme pair, made for ink. */
@Composable
fun arrowed(text: String, onInk: Boolean = false): androidx.compose.ui.text.AnnotatedString {
    val colors = PlTheme.colors
    return if (onInk) {
        com.plbox.app.ui.components.impactAnnotated(text, com.plbox.app.ui.theme.DarkPlColors.win, com.plbox.app.ui.theme.DarkPlColors.loss)
    } else {
        com.plbox.app.ui.components.impactAnnotated(text, colors.win, colors.loss)
    }
}

/** FPL top performers of the shown result (5.3 row 1), for the result card deep in the list. */
val LocalClubTop = androidx.compose.runtime.staticCompositionLocalOf<ClubTop?> { null }

@Composable
private fun ResultWord(r: Result) {
    val colors = PlTheme.colors
    val bg = when (r) { Result.Win -> colors.win; Result.Draw -> colors.draw; Result.Loss -> colors.loss }
    Box(Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 12.dp, vertical = 4.dp)) {
        Text(ClubCopy.word(r), style = PlTheme.typography.labelLarge, color = colors.onResult)
    }
}

/**
 * The compact highlights tile: the shared one (a 112 × 63 centre-band thumbnail, radius 16, with the play medallion,
 * "Highlights" titleSmall and "Spurs 1–1 Fulham" bodySmall beside it), on ink inside the result card. No title over
 * the photo; volt only on the play icon.
 */
@Composable
private fun HighlightsTile(n: ClassedNews, m: Match) {
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    com.plbox.app.ui.components.HighlightsTile(
        n.item.image, com.plbox.app.ui.components.highlightsSubtitle(m),
        onClick = { runCatching { uri.openUri(n.item.url) } },
        onInk = true,
        shape = RoundedCornerShape(12.dp),
    )
}

// ---- S9 -------------------------------------------------------------------------------------------

@Composable
private fun OffCard(core: ClubCore, m: Match, modifier: Modifier) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    PageCard(modifier.testTag("match-row"), onClick = { nav.openMatch(m.id, from = FROM_FOCUS) }) {
        Eyebrow(Format.matchweek(m.matchweek))
        Spacer(Modifier.height(8.dp))
        BigFixture(m, FROM_FOCUS) {
            StatusChip(if (m.abandoned) "Abandoned" else if (m.state == com.plbox.app.model.MatchState.Postponed) "Postponed" else "Not played")
        }
        Spacer(Modifier.height(12.dp))
        val text = when {
            m.abandoned -> "Abandoned after ${m.stoppedAt ?: "${m.minute}'"} · awaiting a decision"
            m.state == com.plbox.app.model.MatchState.Postponed -> "Was ${Format.shortDate(m.kickoff)} · ${Format.time(m.kickoff)} · new date to be confirmed"
            else -> "${Format.shortDate(m.kickoff)} · not played · awaiting update"
        }
        CardLine(text, strong = true)
    }
}

/** An S9 match in its window that isn't the focus: one line under the card (2.4). */
@Composable
fun OffRow(core: ClubCore, m: Match, modifier: Modifier = Modifier) {
    val nav = LocalNavigator.current
    val day = m.kickoff.atZone(Format.zone()).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.UK)
    val opp = m.opponentOf(core.club.id).club.shortName
    val text = when {
        m.abandoned -> "$day v $opp abandoned · awaiting a decision"
        m.state == com.plbox.app.model.MatchState.Postponed -> "$day v $opp postponed · new date TBC"
        else -> "$day v $opp · not played · awaiting update"
    }
    Box(modifier.padding(horizontal = Space.screen)) { BridgeLine(text, tag = "match-row") { nav.openMatch(m.id, from = FROM_FOCUS) } }
}

// ---- Close season ---------------------------------------------------------------------------------

@Composable
private fun SeasonOverCard(core: ClubCore, modifier: Modifier) {
    val row = core.view.row
    PageCard(modifier.testTag("season-over-card")) {
        Eyebrow("Season over")
        Spacer(Modifier.height(4.dp))
        Text(
            if (row != null) "Finished ${Format.ordinal(row.position)} · ${row.overall.points} pts" else "Season over",
            style = PlTheme.typography.headlineSmall, color = PlTheme.colors.onSurface, modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(4.dp))
        CardLine("New season fixtures to come")
    }
}

/** Extras for cards deep in the list without threading them through every call. */
val LocalClubExtras = androidx.compose.runtime.staticCompositionLocalOf<ClubExtras?> { null }

/** Animated swap of a card when the club's state changes (a match kicks off, ends). */
@Composable
fun FocusSwitch(core: ClubCore, highlights: ClassedNews?, modifier: Modifier = Modifier) {
    val spec = PlTheme.motion.defaultEffectsSpec<Float>()
    AnimatedContent(
        targetState = core,
        modifier = modifier,
        contentKey = { c -> "${c.focus.match?.id}:${c.focus.state.live}:${c.focus.state.result}:${c.focus.state.matchDay}:${c.focus.state == ClubState.Off}" },
        transitionSpec = { fadeIn(spec) togetherWith fadeOut(spec) },
        label = "focus",
    ) { c -> FocusCard(c, highlights) }
}
