package com.plbox.app.ui.match

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.app
import com.plbox.app.model.Match
import com.plbox.app.model.MatchDetail
import com.plbox.app.model.MatchState
import com.plbox.app.model.Side
import com.plbox.app.ui.Format
import com.plbox.app.ui.MatchViewModel
import com.plbox.app.ui.components.AutoName
import com.plbox.app.ui.components.BallGlyph
import com.plbox.app.ui.components.BellFab
import com.plbox.app.ui.components.CardColour
import com.plbox.app.ui.components.CardGlyph
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ClubPanel
import com.plbox.app.ui.components.CrestPlate
import com.plbox.app.ui.components.InkPanel
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.ScoreBlock
import com.plbox.app.ui.components.rememberGoalMoment
import com.plbox.app.ui.feedViewModel
import com.plbox.app.ui.nav.DetailScaffold
import com.plbox.app.ui.nav.FloatingBackButton
import com.plbox.app.ui.nav.ImmersiveHeader
import com.plbox.app.ui.nav.LocalAppActions
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.nav.LocalShellData
import com.plbox.app.ui.nav.MatchCompactBar
import com.plbox.app.ui.nav.Sections
import com.plbox.app.ui.nav.SharedKeys
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.TintedToward
import com.plbox.app.ui.theme.groupShape

/**
 * Match centre (design.md 3.8), route `match/{id}?section=`.
 *
 * Fixed signature (the shell calls it): [matchId] is the PL match id; [section] is a section key from
 * `Sections.forMatch` (`live`, `summary`, `stats`, `lineups`, `commentary`, `preview`) or null for the state's
 * default. The shell updates [section] when a notification re-opens the same match. [from] is the shared-element
 * origin the match was opened from (null for deep links): build the header's shared keys with it.
 *
 * Foundation version: real header (split panels, crest plates, ScoreBlock, event lines, info band), compact bar,
 * section toolbar with the bell FAB, and simple section pages. The Match builder owns this package.
 */
@Composable
fun MatchScreen(matchId: String, section: String?, from: String? = null) {
    val app = LocalContext.current.app
    val vm = feedViewModel(key = matchId) { MatchViewModel(app, matchId) }
    val load by vm.detail.state.collectAsStateWithLifecycle()
    val tableLoad by vm.table.state.collectAsStateWithLifecycle()
    val shellWeek = LocalShellData.current.value?.week
    val detail = load.value
    val match = detail?.match ?: vm.cached ?: shellWeek?.firstOrNull { it.id == matchId }
    if (match == null) {
        MatchBlank(failed = load.failed, error = load.error, onRetry = vm::refresh)
        return
    }
    val settings = LocalSettings.current
    val actions = LocalAppActions.current
    val (homeFill, awayFill) = ClubColors.panels(match.home.club, match.away.club)
    val lightIcons = (ClubColors.luminance(homeFill) + ClubColors.luminance(awayFill)) / 2 < 0.5
    // Before kick-off the header shows PREVIEW's season positions; from kick-off, the live STANDINGS rows.
    val standings: Pair<Standing?, Standing?> = if (match.started) {
        val rows = tableLoad.value?.rows.orEmpty()
        rows.firstOrNull { it.club.id == match.home.club.id }?.let { Standing(it.position, it.overall.points) } to
            rows.firstOrNull { it.club.id == match.away.club.id }?.let { Standing(it.position, it.overall.points) }
    } else {
        detail?.preview?.home?.let { Standing(it.position, it.points) } to detail?.preview?.away?.let { Standing(it.position, it.points) }
    }
    TintedToward(homeFill) {
        DetailScaffold(
            sections = Sections.forMatch(match),
            section = section,
            header = { MatchHeader(match, detail, homeFill, awayFill, standings, from) },
            compactBarFill = PlTheme.colors.ink,
            compactBar = { MatchCompactBar(match) },
            headerLuminanceLight = lightIcons,
            fab = if (match.state == MatchState.Scheduled || match.isLive) {
                { BellFab(on = settings.alertsOn(match), onToggle = { actions.setMatchAlerts(match, it) }) }
            } else null,
        ) { s, padding ->
            when (s.key) {
                Sections.live.key, Sections.summary.key -> MatchLiveSection(detail, padding)
                Sections.stats.key -> MatchStatsSection(detail, padding)
                Sections.lineups.key -> MatchLineupsSection(detail, padding)
                Sections.commentary.key -> MatchCommentarySection(detail, padding)
                else -> MatchPreviewSection(detail, padding)
            }
        }
    }
}

/** A side's league position and points for the header line. */
private data class Standing(val position: Int, val points: Int)

/**
 * Nothing to draw yet (a deep link to a match no list has loaded): a final-size header skeleton under the status
 * bar, then an error card if the load failed.
 */
@Composable
private fun MatchBlank(failed: Boolean, error: String?, onRetry: () -> Unit) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(Modifier.fillMaxSize().background(PlTheme.colors.surface)) {
        Column(Modifier.fillMaxWidth()) {
            Skeleton(Modifier.fillMaxWidth().height(top + 280.dp), RoundedCornerShape(bottomStart = Radii.hero, bottomEnd = Radii.hero))
            if (failed) {
                ErrorCard(error ?: "Couldn't load this match", onRetry, Modifier.padding(Space.screen))
            } else {
                Column(Modifier.padding(Space.screen), verticalArrangement = Arrangement.spacedBy(Space.groupGap)) {
                    repeat(4) { i -> Skeleton(Modifier.fillMaxWidth().height(56.dp), groupShape(i, 4)) }
                }
            }
        }
        FloatingBackButton(onColour = false, modifier = Modifier.padding(top = top + 8.dp, start = 8.dp))
    }
}

/** The immersive match header (3.8): split club panels, three fixed columns, info band. */
@Composable
private fun MatchHeader(
    match: Match,
    detail: MatchDetail?,
    homeFill: Color,
    awayFill: Color,
    standings: Pair<Standing?, Standing?>,
    from: String?,
) {
    val colors = PlTheme.colors
    val moment = rememberGoalMoment(match, armed = match.isLive)
    ImmersiveHeader(
        background = {
            Row(Modifier.fillMaxSize()) {
                ClubPanel(match.home.club.palette, Modifier.weight(1f).fillMaxSize(), fill = homeFill, stroke = false) {}
                ClubPanel(match.away.club.palette, Modifier.weight(1f).fillMaxSize(), fill = awayFill, stroke = false) {}
            }
        },
    ) {
        Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) {
            InkPanel(Modifier.height(28.dp), shape = RoundedCornerShape(50)) {
                Text(
                    "${Format.matchweek(match.matchweek)} · ${Format.shortDate(match.kickoff)}",
                    style = PlTheme.typography.labelMedium,
                    color = colors.onInk,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 12.dp),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.Top) {
            SideColumn(match, match.home, home = true, detail, homeFill, moment.homeGoals, standings.first, from)
            ScoreBlock(match, moment = moment, sharedFrom = from)
            SideColumn(match, match.away, home = false, detail, awayFill, moment.awayGoals, standings.second, from)
        }
        Spacer(Modifier.height(16.dp))
        InfoBand(match, detail)
    }
}

@Composable
private fun SideColumn(
    match: Match,
    side: Side,
    home: Boolean,
    detail: MatchDetail?,
    fill: Color,
    celebrate: Int,
    standing: Standing?,
    from: String?,
) {
    val on = ClubColors.onPanel(side.club.palette, fill)
    Column(Modifier.width(128.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        ClubCrest(
            side.club, 56.dp, plate = CrestPlate.Club, reservePlate = true,
            sharedKey = SharedKeys.matchCrest(match.id, home, from), celebrate = celebrate,
            sharedFrom = "match-header",
        )
        Spacer(Modifier.height(8.dp))
        Text(
            side.club.shortName,
            style = PlTheme.typography.titleMedium,
            color = on,
            textAlign = TextAlign.Center,
            maxLines = 2,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(14.sp, 18.sp, 1.sp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        )
        if (standing != null && standing.position > 0) {
            Spacer(Modifier.height(4.dp))
            Text(
                "${Format.ordinal(standing.position)} · ${standing.points} pts",
                style = PlTheme.typography.labelMedium,
                color = on.copy(alpha = 0.8f),
            )
        }
        val lines = eventLines(detail, side)
        if (lines.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            lines.take(4).forEach { (red, text) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (red) CardGlyph(CardColour.Red, height = 11.dp) else BallGlyph(size = 12.dp, tint = on, contentDescription = null)
                    Text(text, style = PlTheme.typography.bodySmall, color = on, maxLines = 1)
                }
            }
            if (lines.size > 4) Text("+${lines.size - 4} more", style = PlTheme.typography.bodySmall, color = on.copy(alpha = 0.8f))
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** One line per player: goals ("Saka 23', 67'", "(pen)", "(og)") then red cards. Unknown names show minutes only. */
private fun eventLines(detail: MatchDetail?, side: Side): List<Pair<Boolean, String>> {
    val events = detail?.events.orEmpty().filter { it.clubId == side.club.id }
    val goals = events.filter { it.isGoal }.groupBy { it.playerId }.map { (_, es) ->
        val name = es.first().player?.surname
        val minutes = es.joinToString(", ") { e ->
            e.label + when (e.kind) {
                com.plbox.app.model.EventKind.PenaltyGoal -> " (pen)"
                com.plbox.app.model.EventKind.OwnGoal -> " (og)"
                else -> ""
            }
        }
        false to listOfNotNull(name, minutes).joinToString(" ")
    }
    val reds = events.filter { it.isRed }.map { e -> true to listOfNotNull(e.player?.surname, e.label).joinToString(" ") }
    return goals + reds
}

@Composable
private fun InfoBand(match: Match, detail: MatchDetail?) {
    val colors = PlTheme.colors
    val parts = buildList {
        Format.ground(match.venue)?.let { add(PlIcons.stadium to it) }
        match.attendance?.takeIf { it > 0 }?.let { add(com.plbox.app.R.drawable.ic_groups to Format.thousands(it)) }
        detail?.referee?.let { add(PlIcons.referee to it) }
    }
    InkPanel(Modifier.fillMaxWidth().height(44.dp)) {
        Row(
            Modifier.align(Alignment.Center).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            parts.forEachIndexed { i, (icon, text) ->
                if (i > 0) Text("·", style = PlTheme.typography.labelMedium, color = colors.onInkVariant)
                PlIcon(icon, null, size = 16.dp, tint = colors.onInkVariant)
                Text(text, style = PlTheme.typography.labelMedium, color = colors.onInkVariant, maxLines = 1)
            }
        }
    }
}

