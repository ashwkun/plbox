package com.plbox.app.ui.match

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.R
import com.plbox.app.app
import com.plbox.app.data.MatchCentre
import com.plbox.app.model.MatchDetail
import com.plbox.app.model.MatchState
import com.plbox.app.model.StatFormat
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.CountUpNumber
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.StatRow
import com.plbox.app.ui.components.rememberReveal
import com.plbox.app.ui.feedViewModel
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.rememberReducedMotion

/**
 * Stats section (content.md 4.7; design.md 3.8 "Stats"): the xG duel with xG on target, the possession bar, then
 * Attack, Passing and Defence and discipline rows, from MSTATS (re-polled every 60 s while live; values tick to
 * their new numbers). Rows appear by the 4.7 rules (possession and shots always; xG from the first shot; the rest
 * once either side is above 0). At half-time the list is captioned "First half".
 */
@Composable
fun MatchStatsSection(detail: MatchDetail?, contentPadding: PaddingValues) {
    if (detail == null) {
        SectionList(contentPadding) { sectionSkeleton(listOf(176, 112, 300)) }
        return
    }
    val app = LocalContext.current.app
    val m = detail.match
    val vm = feedViewModel(key = "match-stats-${m.id}") { MatchStatsViewModel(app, m.id) }
    val load by vm.stats.state.collectAsStateWithLifecycle()
    val homeId = m.home.club.id
    val awayId = m.away.club.id
    val stats = remember(load.value, detail.events, homeId, awayId) {
        load.value?.let { MatchCentre.fullStats(it, homeId, awayId, detail.events) }
    }
    val colors = PlTheme.colors
    val (homeColor, awayColor) = rememberMatchColors(m)
    // E3: the shot map goes directly after the top rows (xG, possession and the Attack group with shots).
    val shots = LocalMatchExtras.current.shots
    val shotsLoading = LocalMatchExtrasLoading.current
    SectionList(contentPadding) {
        when {
            stats == null && load.loading -> sectionSkeleton(listOf(176, 112, 300))
            stats == null && load.failed -> item(key = "error") { ErrorCard(load.error ?: "Couldn't load the stats", vm::refresh, Modifier.padding(Space.screen)) }
            stats == null || stats.isEmpty -> item(key = "empty") { EmptyState(R.drawable.ic_bar_chart, "Match stats arrive once the match kicks off.") }
            else -> {
                if (m.state == MatchState.HalfTime) item(key = "caption") { ListCaption("First half") }
                stats.xg?.let { xg ->
                    item(key = "xg") {
                        XgDuelCard(detail, xg, stats.xgot, homeColor, awayColor, Modifier.entrance(0))
                    }
                }
                stats.possession?.let { (h, a) ->
                    item(key = "possession") {
                        PossessionCard(h, a, homeColor, awayColor, Modifier.padding(top = Space.cardGap).entrance(1))
                    }
                }
                var row = 0
                val shotsAfter = stats.groups.indexOfFirst { it.title == "Attack" }.coerceAtLeast(0)
                stats.groups.forEachIndexed { gi, g ->
                    val first = row
                    row += g.lines.size
                    item(key = "group-${g.title}") {
                        StatGroupCard(g, homeColor, awayColor, first, Modifier.padding(top = Space.cardGap).entrance(2 + gi))
                    }
                    if (gi == shotsAfter) shotMapItem(m, shots, shotsLoading, homeColor, awayColor, 3 + gi, stats.xg?.let { it.home to it.away })
                }
                item(key = "end") { Spacer(Modifier.height(Space.listEnd)) }
            }
        }
    }
}

private fun formatOf(f: StatFormat): (Double) -> String = when (f) {
    StatFormat.Percent -> Format::percent
    StatFormat.Decimal -> Format::xgMatch
    StatFormat.Int -> { v -> Math.round(v).toInt().toString() }
}

/** XgDuel (design.md 3.8): both xG values at the ends, an 8 dp split bar, the goals under each end. */
@Composable
private fun XgDuelCard(
    detail: MatchDetail,
    xg: MatchCentre.StatLine,
    xgot: MatchCentre.StatLine?,
    homeColor: Color,
    awayColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = PlTheme.colors
    val m = detail.match
    fun goals(n: Int?) = when (n) {
        null -> null
        1 -> "1 goal"
        else -> "$n goals"
    }
    DetailCard(modifier) {
        Text(
            "Expected goals",
            style = PlTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ClubCrest(m.home.club, 28.dp)
            Spacer(Modifier.width(10.dp))
            CountUpNumber(
                xg.home,
                style = PlType.scoreXL,
                color = if (xg.home >= xg.away) colors.onSurface else colors.onSurfaceVariant,
                format = Format::xgMatch,
            )
            Spacer(Modifier.weight(1f))
            CountUpNumber(
                xg.away,
                style = PlType.scoreXL,
                color = if (xg.away >= xg.home) colors.onSurface else colors.onSurfaceVariant,
                format = Format::xgMatch,
                textAlign = TextAlign.End,
            )
            Spacer(Modifier.width(10.dp))
            ClubCrest(m.away.club, 28.dp)
        }
        Spacer(Modifier.height(8.dp))
        SplitBar(xg.home, xg.away, homeColor, awayColor, Modifier.fillMaxWidth().height(8.dp))
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            goals(m.home.score)?.let { Text(it, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
            Spacer(Modifier.weight(1f))
            goals(m.away.score)?.let { Text(it, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
        }
        if (xgot != null) {
            Spacer(Modifier.height(4.dp))
            StatRow(
                label = xgot.label,
                home = animatedValue(xgot.home),
                away = animatedValue(xgot.away),
                homeColor = homeColor,
                awayColor = awayColor,
                format = Format::xgMatch,
                index = 1,
            )
        }
    }
}

/** An 8 dp bar split ∝ the two values, 2 dp gap; grows from the centre on first reveal, glides on updates. */
@Composable
private fun SplitBar(home: Double, away: Double, homeColor: Color, awayColor: Color, modifier: Modifier = Modifier) {
    val total = home + away
    val target = if (total <= 0) 0.5f else (home / total).toFloat()
    val reveal = rememberReveal()
    val reduced = rememberReducedMotion()
    val spec = PlTheme.motion.defaultSpatialSpec<Float>()
    val split = remember { Animatable(target) }
    LaunchedEffect(target) { if (reduced) split.snapTo(target) else split.animateTo(target, spec) }
    Canvas(modifier.clearAndSetSemantics { }) {
        val gap = 2.dp.toPx()
        val r = CornerRadius(size.height / 2)
        val f = split.value.coerceIn(0f, 1f)
        val p = reveal.value
        val mid = size.width * f
        val hw = (mid - gap / 2).coerceAtLeast(0f)
        val aw = (size.width - mid - gap / 2).coerceAtLeast(0f)
        drawRoundRect(homeColor, Offset(mid - gap / 2 - hw * p, 0f), Size(hw * p, size.height), r)
        drawRoundRect(awayColor, Offset(mid + gap / 2, 0f), Size(aw * p, size.height), r)
    }
}

/**
 * PossessionBar (design.md 3.8): a 44 dp pill split by possession in the data colours, "58%" in scoreS inside each
 * segment in white or ink (whichever contrasts more), each segment at least 64 dp.
 */
@Composable
private fun PossessionCard(home: Int, away: Int, homeColor: Color, awayColor: Color, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    DetailCard(modifier) {
        Text(
            "Possession",
            style = PlTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        val reduced = rememberReducedMotion()
        val spec = PlTheme.motion.defaultSpatialSpec<Float>()
        val f = home / 100f
        val split = remember { Animatable(if (reduced) f else 0.5f) }
        LaunchedEffect(f) { if (reduced) split.snapTo(f) else split.animateTo(f, spec) }
        Box(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(50))
                .clearAndSetSemantics { contentDescription = "Possession $home–$away" },
        ) {
            val min = 64.dp
            Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
                val gap = 2.dp.toPx()
                val lo = min.toPx()
                val x = (size.width * split.value.coerceIn(0f, 1f)).coerceIn(lo, size.width - lo)
                drawRect(homeColor, Offset.Zero, Size(x - gap / 2, size.height))
                drawRect(awayColor, Offset(x + gap / 2, 0f), Size(size.width - x - gap / 2, size.height))
            }
            Row(Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                CountUpNumber(home.toDouble(), style = PlType.scoreS, color = ClubColors.bestOn(homeColor), format = { "${Math.round(it)}%" })
                Spacer(Modifier.weight(1f))
                CountUpNumber(away.toDouble(), style = PlType.scoreS, color = ClubColors.bestOn(awayColor), format = { "${Math.round(it)}%" })
            }
        }
    }
}

/** A grouped card of StatRows with a titleSmall header (Attack, Passing, Defence and discipline). */
@Composable
private fun StatGroupCard(g: MatchCentre.StatGroup, homeColor: Color, awayColor: Color, firstIndex: Int, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    DetailCard(modifier, padding = 0.dp) {
        Text(
            g.title,
            style = PlTheme.typography.titleSmall,
            color = colors.onSurface,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
        )
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            g.lines.forEachIndexed { i, l ->
                StatRow(
                    label = l.label,
                    home = animatedValue(l.home),
                    away = animatedValue(l.away),
                    homeColor = homeColor,
                    awayColor = awayColor,
                    format = formatOf(l.format),
                    index = firstIndex + i,
                    lowerIsBetter = l.lowerIsBetter,
                )
            }
        }
    }
}
