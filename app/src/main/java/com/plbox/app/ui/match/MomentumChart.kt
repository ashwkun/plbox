package com.plbox.app.ui.match

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plbox.app.data.matchcentre.CardMoment
import com.plbox.app.data.matchcentre.GoalMoment
import com.plbox.app.data.matchcentre.MomentumBlock
import com.plbox.app.model.EventKind
import com.plbox.app.model.Half
import com.plbox.app.model.Match
import com.plbox.app.ui.components.BallGlyph
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlMotion
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/** A marker after lane placement: [lane] 0 or 1 in its band; [count] > 1 when collisions merged into it. */
@Immutable
internal data class Placed<T>(val item: T, val x: Float, val lane: Int, val count: Int)

/**
 * Lanes for markers in one band (design.md 3.8): a marker whose centre is within [minGap] of the previous one in
 * its lane moves to the second lane; a third collision merges into the marker it hit, which then carries the count.
 * [xs] must be sorted ascending.
 */
internal fun <T> placeMarkers(items: List<Pair<T, Float>>, minGap: Float): List<Placed<T>> {
    val out = ArrayList<Placed<T>>()
    val lastX = floatArrayOf(Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY)
    val lastIndex = intArrayOf(-1, -1)
    items.forEach { (item, x) ->
        when {
            x - lastX[0] >= minGap -> {
                out += Placed(item, x, 0, 1); lastX[0] = x; lastIndex[0] = out.lastIndex
            }
            x - lastX[1] >= minGap -> {
                out += Placed(item, x, 1, 1); lastX[1] = x; lastIndex[1] = out.lastIndex
            }
            else -> {
                // Merge into whichever lane's marker is nearer.
                val lane = if (abs(x - lastX[0]) <= abs(x - lastX[1])) 0 else 1
                val i = lastIndex[lane]
                out[i] = out[i].copy(count = out[i].count + 1)
            }
        }
    }
    return out
}

/** The match minute axis: two blocks (halves) with a gap, each as long as its half really was. */
internal class MinuteAxis(val first: Int, val second: Int, val firstOnly: Boolean, width: Float, gap: Float) {
    private val total = if (firstOnly) first else first + second
    val slot: Float = (width - if (firstOnly) 0f else gap) / total
    private val secondStart = first * slot + gap
    val firstEnd: Float = first * slot
    val end: Float = if (firstOnly) firstEnd else secondStart + second * slot
    val secondStartX: Float = secondStart

    /** Centre of minute [minute] (elapsed, 1-based) in [half]. */
    fun x(half: Half, minute: Int): Float = when (half) {
        Half.First -> (minute.coerceIn(1, first) - 0.5f) * slot
        Half.Second -> secondStart + ((minute - 45).coerceIn(1, second) - 0.5f) * slot
    }
}

/**
 * MomentumChart card (design.md 3.8): the match so far as threat bars (home up, away down) in the clubs' data
 * colours, halves as separate blocks sized by their real length, ball goal markers and red-card markers in each side's
 * band with tooltips, axis labels 0' · HT · 90', and a live now-line. Never labelled win probability.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MomentumCard(match: Match, block: MomentumBlock, names: (String?) -> String?, modifier: Modifier = Modifier, added: Int? = null) {
    val colors = PlTheme.colors
    val (homeColor, awayColor) = rememberMatchColors(match)
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Radii.card)).background(colors.card).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (block.firstHalfOnly) "First half" else "Momentum", style = PlTheme.typography.titleMedium, color = colors.onSurface, modifier = Modifier.weight(1f))
            if (added != null && block.emphasiseLate) {
                Box(Modifier.height(24.dp).clip(RoundedCornerShape(50)).background(colors.chip).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                    Text("+$added", style = PlType.scoreXS, color = colors.onSurface)
                }
            }
            Legend(match.home.club, homeColor)
            Legend(match.away.club, awayColor)
        }
        Spacer(Modifier.height(12.dp))
        MomentumPlot(match, block, homeColor, awayColor, names)
        if (block.caption != null || block.pressure != null) {
            Spacer(Modifier.height(12.dp))
            block.caption?.let { Text(it, style = PlTheme.typography.bodyMedium, color = colors.onSurface) }
            block.pressure?.let { Text(it, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
        }
    }
}

@Composable
private fun Legend(club: com.plbox.app.model.Club, color: Color) {
    val colors = PlTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(color))
        ClubCrest(club, 16.dp, clickable = false, contentDescription = null)
        Text(club.abbr, style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant)
    }
}

private val BAND = 24.dp
private val BAND_TWO_LANES = 44.dp
private val BARS = 64.dp
private val AXIS = 20.dp
private val HALF_GAP = 6.dp
private val MARKER = 22.dp
private val MARKER_GAP = 20.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MomentumPlot(match: Match, block: MomentumBlock, homeColor: Color, awayColor: Color, names: (String?) -> String?) {
    val colors = PlTheme.colors
    val facts = block.facts
    val points = facts.threat
    val reduced = rememberReducedMotion()
    // First reveal only: bars grow from the axis with a 4 ms stagger, on slowEffects, once the page is in view and
    // with the block's own entrance step (no earlier, off-screen; no later, after a settle).
    var revealed by rememberSaveable(match.id, block.firstHalfOnly) { mutableStateOf(reduced) }
    val reveal = remember(match.id, block.firstHalfOnly) { Animatable(if (revealed) 1f else 0f) }
    val revealSpec = PlTheme.motion.slowEffectsSpec<Float>()
    val active = androidx.compose.runtime.rememberUpdatedState(com.plbox.app.ui.components.LocalPageActive.current)
    val order = LocalEntranceOrder.current
    val scale = com.plbox.app.ui.theme.motionScale()
    LaunchedEffect(match.id, block.firstHalfOnly) {
        if (revealed) return@LaunchedEffect
        com.plbox.app.ui.components.awaitActive(active)
        com.plbox.app.ui.components.frameDelay(((order ?: 0) * com.plbox.app.ui.components.ENTRANCE_STEP_MS * scale).toLong())
        reveal.animateTo(1f, revealSpec)
        revealed = true
    }
    // Later polls: the newest bars grow from the axis (defaultSpatial) instead of appearing at full height.
    var settled by remember(match.id, block.firstHalfOnly) { mutableIntStateOf(points.size) }
    val newGrow = remember(match.id, block.firstHalfOnly, points.size) { Animatable(if (points.size > settled) 0f else 1f) }
    val growSpec = PlTheme.motion.defaultSpatialSpec<Float>()
    LaunchedEffect(newGrow) {
        if (newGrow.value < 1f && !reduced) newGrow.animateTo(1f, growSpec) else newGrow.snapTo(1f)
        settled = points.size
    }
    val first = remember(facts) {
        facts.lengths[1] ?: max(45, max(points.filter { it.half == Half.First }.maxOfOrNull { it.minute } ?: 45, block.goals.filter { it.half == Half.First }.maxOfOrNull { it.minute } ?: 45))
    }
    val second = remember(facts) {
        facts.lengths[2] ?: max(45, (points.filter { it.half == Half.Second }.maxOfOrNull { it.minute } ?: 90) - 45)
    }
    val homeMarkers = remember(block) {
        block.goals.filter { it.clubId == match.home.club.id }.map { Marker.Goal(it) } + block.reds.filter { it.clubId == match.home.club.id }.map { Marker.Red(it) }
    }
    val awayMarkers = remember(block) {
        block.goals.filter { it.clubId != match.home.club.id }.map { Marker.Goal(it) } + block.reds.filter { it.clubId != match.home.club.id }.map { Marker.Red(it) }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val widthPx = constraints.maxWidth.toFloat()
        val density = androidx.compose.ui.platform.LocalDensity.current
        val gapPx = with(density) { HALF_GAP.toPx() }
        val axis = remember(widthPx, first, second, block.firstHalfOnly) { MinuteAxis(first, second, block.firstHalfOnly, widthPx, gapPx) }
        val minGap = with(density) { MARKER_GAP.toPx() }
        val homePlaced = remember(axis, homeMarkers) { placeMarkers(homeMarkers.map { it to axis.x(it.half, it.minute) }.sortedBy { it.second }, minGap) }
        val awayPlaced = remember(axis, awayMarkers) { placeMarkers(awayMarkers.map { it to axis.x(it.half, it.minute) }.sortedBy { it.second }, minGap) }
        val homeBand = if (homePlaced.any { it.lane == 1 }) BAND_TWO_LANES else BAND
        val awayBand = if (awayPlaced.any { it.lane == 1 }) BAND_TWO_LANES else BAND
        val peak = remember(points) { points.maxOfOrNull { abs(it.combined) }?.takeIf { it > 0f } ?: 1f }
        // The y-scale eases to a new peak (slowEffects) rather than every bar jumping when one outgrows it.
        val maxAbs by animateFloatAsState(peak, PlTheme.motion.slowEffectsSpec(), label = "momentum-peak")
        val lateFrom = remember(points, block.emphasiseLate) {
            if (!block.emphasiseLate) null else points.lastOrNull()?.let { last -> (if (last.half == Half.Second) last.minute else 90) - 20 }
        }
        val live = colors.live
        val axisColor = colors.outlineVariant
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(homeBand + BARS * 2 + awayBand)) {
                Canvas(Modifier.fillMaxWidth().height(homeBand + BARS * 2 + awayBand).semantics { contentDescription = momentumDescription(match, block) }) {
                    val top = homeBand.toPx()
                    val mid = top + BARS.toPx()
                    val barMax = BARS.toPx() - 2.dp.toPx()
                    val barW = axis.slot * 0.7f
                    val r = CornerRadius(barW / 2, barW / 2)
                    // Centre axis per half block.
                    drawRect(axisColor, Offset(0f, mid - 0.5.dp.toPx()), Size(axis.firstEnd, 1.dp.toPx()))
                    if (!block.firstHalfOnly) drawRect(axisColor, Offset(axis.secondStartX, mid - 0.5.dp.toPx()), Size(axis.end - axis.secondStartX, 1.dp.toPx()))
                    val n = points.size.coerceAtLeast(1)
                    val stagger = minOf(PlMotion.MOMENTUM_STAGGER_MS.toFloat(), (PlMotion.MOMENTUM_MAX_MS - 200f) / n)
                    val t = reveal.value * PlMotion.MOMENTUM_MAX_MS
                    points.forEachIndexed { i, p ->
                        val grow = ((t - i * stagger) / 200f).coerceIn(0f, 1f) * (if (i >= settled) newGrow.value else 1f)
                        if (grow <= 0f) return@forEachIndexed
                        val v = p.combined
                        val h = (abs(v) / maxAbs * barMax * grow).coerceAtLeast(if (v != 0f) 2.dp.toPx() * grow else 0f)
                        if (h <= 0f) return@forEachIndexed
                        val cx = axis.x(p.half, p.minute)
                        val minuteAbs = if (p.half == Half.Second) p.minute else p.minute
                        val dim = lateFrom != null && (p.half == Half.First || minuteAbs < lateFrom)
                        val c = (if (v > 0) homeColor else awayColor).let { if (dim) it.copy(alpha = 0.4f) else it }
                        if (v > 0) drawRoundRect(c, Offset(cx - barW / 2, mid - h), Size(barW, h), r)
                        else drawRoundRect(c, Offset(cx - barW / 2, mid), Size(barW, h), r)
                    }
                    // The live now-line: 2 dp live red with a 6 dp dot; nothing is drawn after it.
                    block.now?.let { (half, minute) ->
                        if (block.firstHalfOnly && half == Half.Second) return@let
                        val x = when (half) {
                            Half.First -> minute.coerceAtMost(first) * axis.slot
                            Half.Second -> axis.secondStartX + (minute - 45).coerceIn(0, second) * axis.slot
                        }
                        drawRect(live, Offset(x - 1.dp.toPx(), top - 4.dp.toPx()), Size(2.dp.toPx(), BARS.toPx() * 2 + 8.dp.toPx()))
                        drawCircle(live, 3.dp.toPx(), Offset(x, top - 4.dp.toPx()))
                    }
                }
                // Markers: home in the top band, away in the bottom band.
                homePlaced.forEach { pl -> MarkerView(pl, homeColor, top = true, bandHeight = homeBand, offsetTop = 0.dp, names = names) }
                awayPlaced.forEach { pl -> MarkerView(pl, awayColor, top = false, bandHeight = awayBand, offsetTop = homeBand + BARS * 2, names = names) }
            }
            // Axis labels: 0' · HT · 90' (HT alone at the right end in the first-half view).
            Box(Modifier.fillMaxWidth().height(AXIS)) {
                val labelStyle = PlTheme.typography.labelSmall
                Text("0'", style = labelStyle, color = colors.caption, modifier = Modifier.align(Alignment.BottomStart))
                if (block.firstHalfOnly) {
                    Text("HT", style = labelStyle, color = colors.caption, modifier = Modifier.align(Alignment.BottomEnd))
                } else {
                    val htX = with(density) { ((axis.firstEnd + axis.secondStartX) / 2).toDp() }
                    Text("HT", style = labelStyle, color = colors.caption, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.BottomStart).offset(x = htX - 10.dp).width(20.dp))
                    Text("90'", style = labelStyle, color = colors.caption, modifier = Modifier.align(Alignment.BottomEnd))
                }
            }
        }
    }
}

private sealed interface Marker {
    val half: Half
    val minute: Int
    data class Goal(val g: GoalMoment) : Marker { override val half = g.half; override val minute = g.minute }
    data class Red(val c: CardMoment) : Marker { override val half = c.half; override val minute = c.minute }
}

/** A goal (a ball in the side's data colour on a card ring) or red card (8 × 11) with a PlainTooltip on tap. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MarkerView(p: Placed<Marker>, color: Color, top: Boolean, bandHeight: Dp, offsetTop: Dp, names: (String?) -> String?) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val x = with(density) { p.x.toDp() }
    val laneY = if (top) {
        // Lane 0 sits next to the bars; lane 1 above it.
        bandHeight - BAND + (BAND - MARKER) / 2 - if (p.lane == 1) 20.dp else 0.dp
    } else {
        (BAND - MARKER) / 2 + if (p.lane == 1) 20.dp else 0.dp
    }
    val text = when (val m = p.item) {
        is Marker.Goal -> buildString {
            append(names(m.g.scorerId) ?: m.g.scorer)
            append(" ${m.g.label}")
            when (m.g.kind) {
                EventKind.PenaltyGoal -> append(" (pen)")
                EventKind.OwnGoal -> append(" (og)")
                else -> {}
            }
            m.g.assist?.let { append(" · assist ${it.substringAfterLast(' ')}") }
            if (p.count > 1) append(" · +${p.count - 1} more")
        }
        is Marker.Red -> "${names(m.c.playerId) ?: m.c.name} ${m.c.label} · ${if (m.c.kind == EventKind.SecondYellow) "Second yellow" else "Red card"}" +
            (m.c.reason?.let { " · $it" } ?: "")
    }
    val state = rememberTooltipState()
    val scope = rememberCoroutineScope()
    Box(Modifier.offset(x = x - 16.dp, y = offsetTop + laneY + MARKER / 2 - 16.dp)) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
            tooltip = { PlainTooltip { Text(text) } },
            state = state,
        ) {
            Box(
                Modifier
                    .size(32.dp)
                    .clickable(role = Role.Button, onClickLabel = "Show details") { scope.launch { state.show() } }
                    .semantics { contentDescription = text },
                contentAlignment = Alignment.Center,
            ) {
                when (p.item) {
                    // The ball itself in the side's data colour on a card ring (the ring keeps it clear of bars and
                    // the now-line). design.md's 18 dp SoftBurst rendered as a cog at chart size in every round.
                    is Marker.Goal -> Box(
                        Modifier.size(MARKER + 2.dp).background(PlTheme.colors.card, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (p.count > 1) {
                            Box(Modifier.size(MARKER - 2.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
                                Text("${p.count}", style = PlType.score2XS, color = ClubColors.bestOn(color))
                            }
                        } else {
                            BallGlyph(size = MARKER - 2.dp, tint = color, contentDescription = null)
                        }
                    }
                    is Marker.Red -> Box(Modifier.size(8.dp, 11.dp).clip(RoundedCornerShape(2.dp)).background(PlTheme.colors.redCard))
                }
            }
        }
    }
}

private fun momentumDescription(match: Match, block: MomentumBlock): String {
    val goals = block.goals.joinToString(", ") { "${it.scorer} ${it.label}" }
    return "Momentum chart, ${match.home.club.shortName} above, ${match.away.club.shortName} below" +
        (if (goals.isNotEmpty()) ". Goals: $goals" else "") + (block.caption?.let { ". $it" } ?: "")
}
