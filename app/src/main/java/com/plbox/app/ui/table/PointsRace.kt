package com.plbox.app.ui.table

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plbox.app.model.Club
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.components.rememberReveal
import com.plbox.app.ui.theme.Backdrop
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.LocalBackdrop
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.rememberReducedMotion
import com.plbox.app.ui.theme.Space
import kotlin.math.ceil
import kotlin.math.max

private const val MAX_HIGHLIGHTS = 3
private val ChartHeight = 220.dp
private val YGutter = 28.dp
private val XGutter = 20.dp
private val EndGutter = 30.dp
private val EndCrest = 18.dp
private val CrestGap = 20.dp

/**
 * The points race card (design.md 3.3): cumulative points after each matchweek for all 20 clubs as thin neutral
 * lines, up to three highlighted in their data colours with end crests nudged at least 20 dp apart (a 1 dp leader
 * line when moved), x ticks every 5 matchweeks, y labels at 0 and the rounded maximum. Lines draw in once. A row
 * of crest chips toggles the highlights (the leader and the main club by default). While the time machine is open,
 * [marker] puts a dashed line and dots at that matchweek; the line glides between steps.
 */
@Composable
fun PointsRaceCard(race: Race?, clubs: List<Club>, defaults: List<String>, modifier: Modifier = Modifier, marker: Int? = null) {
    val colors = PlTheme.colors
    val highlights = rememberSaveable(saver = listSaver({ it.toList() }, { mutableStateListOf(*it.toTypedArray()) })) {
        mutableStateListOf(*defaults.distinct().take(MAX_HIGHLIGHTS).toTypedArray())
    }
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.card))
            .background(colors.card)
            .padding(vertical = Space.l)
            .testTag("points-race"),
    ) {
        Text("Points race", style = PlTheme.typography.titleMedium, color = colors.onSurface, modifier = Modifier.padding(horizontal = Space.l))
        Text(
            race?.let { "Points after each of the first ${it.upTo} matchweeks" } ?: "Points after each matchweek",
            style = PlTheme.typography.bodySmall,
            color = colors.caption,
            modifier = Modifier.padding(horizontal = Space.l),
        )
        Spacer(Modifier.height(Space.m))
        if (race == null || race.upTo < 2) {
            Skeleton(Modifier.padding(horizontal = Space.l).fillMaxWidth().height(ChartHeight), RoundedCornerShape(Radii.tile))
        } else {
            Chart(race, clubs, highlights, marker?.takeIf { it in 1..race.upTo }, Modifier.padding(horizontal = Space.l))
        }
        Spacer(Modifier.height(Space.m))
        LazyRow(
            contentPadding = PaddingValues(horizontal = Space.l),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            items(clubs, key = { it.id }) { club ->
                val on = club.id in highlights
                FilterChip(
                    selected = on,
                    onClick = {
                        if (on) {
                            if (highlights.size > 1) highlights.remove(club.id)
                        } else {
                            if (highlights.size >= MAX_HIGHLIGHTS) highlights.removeAt(0)
                            highlights.add(club.id)
                        }
                    },
                    label = { Text(club.abbr, style = PlTheme.typography.labelLarge) },
                    leadingIcon = {
                        // On the ink of a selected chip the crest sits on its light plate (dark badges stay visible).
                        CompositionLocalProvider(LocalBackdrop provides if (on) Backdrop.Colour else Backdrop.Neutral) {
                            ClubCrest(club, 18.dp, clickable = false, contentDescription = null)
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = colors.card,
                        labelColor = colors.onSurface,
                        selectedContainerColor = colors.ink,
                        selectedLabelColor = colors.onInk,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = on,
                        borderColor = colors.outlineVariant,
                        selectedBorderColor = colors.ink,
                    ),
                    modifier = Modifier.semantics { contentDescription = "${club.name}, ${if (on) "highlighted" else "not highlighted"}" },
                )
            }
        }
    }
}

@Composable
private fun Chart(race: Race, clubs: List<Club>, highlights: List<String>, marker: Int?, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val measurer = rememberTextMeasurer()
    val reveal by rememberReveal(key = "race-${race.upTo}")
    // The time machine's matchweek, gliding between steps (a cut with reduced motion).
    val reduced = rememberReducedMotion()
    val markerAt = remember { Animatable((marker ?: race.upTo).toFloat()) }
    val spec = PlTheme.motion.defaultSpatialSpec<Float>()
    LaunchedEffect(marker) {
        val target = (marker ?: return@LaunchedEffect).toFloat()
        if (reduced) markerAt.snapTo(target) else markerAt.animateTo(target, spec)
    }
    val axisStyle = PlType.score2XS.copy(color = colors.caption)
    val yMax = max(10, ceil(race.max / 10.0).toInt() * 10)
    val byId = remember(clubs) { clubs.associateBy { it.id } }
    val lineColors = highlights.associateWith { id ->
        byId[id]?.let { ClubColors.dataColor(it.palette, colors.card, colors.isDark) } ?: colors.onSurface
    }
    val summary = highlights.mapNotNull { id -> byId[id]?.let { c -> "${c.shortName} ${race.points[id]?.lastOrNull() ?: 0}" } }.joinToString(", ")
    BoxWithConstraints(modifier.fillMaxWidth().height(ChartHeight).semantics { contentDescription = "Points race: $summary" }) {
        val w = maxWidth
        val plotLeft = YGutter
        val plotRight = w - EndGutter
        val plotTop = 8.dp
        val plotBottom = ChartHeight - XGutter
        fun x(i: Int): Dp = plotLeft + (plotRight - plotLeft) * (i.toFloat() / (race.upTo - 1))
        fun y(points: Int): Dp = plotBottom - (plotBottom - plotTop) * (points.toFloat() / yMax)

        Canvas(Modifier.fillMaxSize()) {
            val px = { d: Dp -> d.toPx() }
            // Baseline and the top gridline.
            drawLine(colors.outlineVariant, Offset(px(plotLeft), px(plotBottom)), Offset(px(plotRight), px(plotBottom)), 1.dp.toPx())
            drawLine(colors.outlineVariant.copy(alpha = 0.5f), Offset(px(plotLeft), px(plotTop)), Offset(px(plotRight), px(plotTop)), 1.dp.toPx())
            fun path(points: List<Int>): Path {
                val upTo = (points.size - 1) * reveal
                val full = upTo.toInt()
                return Path().apply {
                    points.forEachIndexed { i, p ->
                        if (i > full + 1) return@forEachIndexed
                        var xx = px(x(i))
                        var yy = px(y(p))
                        if (i == full + 1) {
                            val f = upTo - full
                            val x0 = px(x(i - 1))
                            val y0 = px(y(points[i - 1]))
                            xx = x0 + (xx - x0) * f
                            yy = y0 + (yy - y0) * f
                        }
                        if (i == 0) moveTo(xx, yy) else lineTo(xx, yy)
                    }
                }
            }
            race.points.forEach { (id, pts) ->
                if (id !in highlights) drawPath(path(pts), colors.outlineVariant, style = Stroke(1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            highlights.forEach { id ->
                val pts = race.points[id] ?: return@forEach
                drawPath(path(pts), lineColors[id] ?: colors.onSurface, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            // Axes: y at 0 and the max; x every 5 matchweeks.
            val zero = measurer.measure("0", axisStyle)
            drawText(zero, topLeft = Offset(px(plotLeft) - zero.size.width - 6.dp.toPx(), px(plotBottom) - zero.size.height / 2f))
            val top = measurer.measure("$yMax", axisStyle)
            drawText(top, topLeft = Offset(px(plotLeft) - top.size.width - 6.dp.toPx(), px(plotTop) - top.size.height / 2f))
            for (mw in 5..race.upTo step 5) {
                val t = measurer.measure("MW $mw", axisStyle)
                val cx = px(x(mw - 1))
                drawLine(colors.outlineVariant, Offset(cx, px(plotBottom)), Offset(cx, px(plotBottom) + 4.dp.toPx()), 1.dp.toPx())
                drawText(t, topLeft = Offset(cx - t.size.width / 2f, px(plotBottom) + 5.dp.toPx()))
            }
            if (marker != null && reveal >= 0.999f) {
                val at = markerAt.value.coerceIn(1f, race.upTo.toFloat())
                val i0 = (at.toInt() - 1).coerceIn(0, race.upTo - 1)
                val f = at - 1 - i0
                val mx = px(plotLeft) + (px(plotRight) - px(plotLeft)) * ((at - 1) / (race.upTo - 1))
                drawLine(
                    colors.onSurface.copy(alpha = 0.55f),
                    Offset(mx, px(plotTop)),
                    Offset(mx, px(plotBottom)),
                    1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                )
                highlights.forEach { id ->
                    val pts = race.points[id] ?: return@forEach
                    val a = pts.getOrNull(i0) ?: return@forEach
                    val b = pts.getOrNull(i0 + 1) ?: a
                    val yy = px(y(0)) + (px(y(a)) - px(y(0))) * (1 - f) + (px(y(b)) - px(y(0))) * f
                    drawCircle(colors.card, 5.dp.toPx(), Offset(mx, yy))
                    drawCircle(lineColors[id] ?: colors.onSurface, 3.5.dp.toPx(), Offset(mx, yy))
                }
            }
        }

        // End crests, nudged at least CrestGap apart, with a 1 dp leader line when moved.
        if (reveal >= 0.999f) {
            val ends = highlights.mapNotNull { id -> race.points[id]?.lastOrNull()?.let { id to y(it) } }.sortedBy { it.second }
            val placed = ArrayList<Pair<String, Dp>>()
            ends.forEach { (id, yy) ->
                val prev = placed.lastOrNull()?.second
                placed += id to if (prev != null && yy - prev < CrestGap) prev + CrestGap else yy
            }
            // Keep the stack inside the plot: shift up if the last crest falls below the baseline.
            val overflow = (placed.lastOrNull()?.second ?: 0.dp) - plotBottom
            val final = if (overflow > 0.dp) placed.map { (id, yy) -> id to yy - overflow } else placed
            val endX = x(race.upTo - 1)
            Canvas(Modifier.fillMaxSize()) {
                final.forEach { (id, yy) ->
                    val actual = ends.first { it.first == id }.second
                    if ((yy - actual).value != 0f) {
                        drawLine(lineColors[id] ?: colors.onSurface, Offset(endX.toPx(), actual.toPx()), Offset((endX + 8.dp).toPx(), yy.toPx()), 1.dp.toPx())
                    }
                }
            }
            final.forEach { (id, yy) ->
                val club = byId[id] ?: return@forEach
                Box(Modifier.offset(x = endX + 8.dp, y = yy - EndCrest / 2)) {
                    ClubCrest(club, EndCrest, clickable = false, contentDescription = null)
                }
            }
        }
    }
}
