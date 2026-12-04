package com.plbox.app.ui.match

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.plbox.app.data.ext.Shot
import com.plbox.app.data.ext.ShotMap
import com.plbox.app.data.ext.ShotOutcome
import com.plbox.app.model.Match
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.PlFilterChip
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.components.rememberReveal
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.rememberReducedMotion
import kotlin.math.max
import kotlin.math.sqrt

/** Pitch length ÷ width (105 × 68 m). */
private const val PITCH_ASPECT = 105f / 68f

/** Off target and blocked dots: the side's colour at this alpha (light, dark). */
private const val FAINT = 0.34f
private const val FAINT_DARK = 0.5f

/** The shot map card's height before it loads (header, chips, pitch at 412 dp, legend, caption). */
internal val SHOT_MAP_SKELETON = 412.dp

private enum class Side { All, Home, Away }

/**
 * Shot map (content.md E3; Stats tab S4–S8, directly after the Attack rows): one horizontal pitch, home attacking
 * right and away attacking left, each side in its data colour (A.2 pair on the card). Dot area ∝ xG; goals filled
 * with the ball glyph, on target ringed, off target and blocked faint. Header "Shot map · xG 1.24–0.31" (home–away; the Stats
 * tab's xG when it has one, else the dots' sum),
 * filter chips All / home / away, a tap on a dot shows "Muniz 21' · xG 0.29 · Goal · right foot" in a chip under the
 * pitch; the source caption last. Dots grow in once, staggered by minute.
 */
@Composable
internal fun ShotMapCard(
    m: Match,
    map: ShotMap,
    homeColor: Color,
    awayColor: Color,
    modifier: Modifier = Modifier,
    xg: Pair<Double, Double>? = null,
) {
    val colors = PlTheme.colors
    var side by rememberSaveable(m.id) { mutableStateOf(Side.All) }
    var selectedKey by rememberSaveable(m.id) { mutableStateOf<String?>(null) }
    val shown = remember(map, side) {
        map.shots.filter { side == Side.All || (side == Side.Home) == it.home }
    }
    val selected = shown.firstOrNull { key(it) == selectedKey }
    DetailCard(modifier) {
        Text(
            buildAnnotatedString {
                append("Shot map")
                withStyle(SpanStyle(color = colors.onSurfaceVariant)) {
                    // The Stats tab's own xG when it has one, so the page never shows two totals for the same thing.
                    val (h, a) = xg ?: (map.xg(true) to map.xg(false))
                    append(" · xG ${Format.xgMatch(h)}–${Format.xgMatch(a)}")
                }
            },
            style = PlTheme.typography.titleSmall,
            color = colors.onSurface,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlFilterChip(side == Side.All, { side = Side.All; selectedKey = null }, "All")
            PlFilterChip(
                side == Side.Home, { side = Side.Home; selectedKey = null }, m.home.club.shortName,
                leading = { ClubCrest(m.home.club, 18.dp, clickable = false, contentDescription = null) },
            )
            PlFilterChip(
                side == Side.Away, { side = Side.Away; selectedKey = null }, m.away.club.shortName,
                leading = { ClubCrest(m.away.club, 18.dp, clickable = false, contentDescription = null) },
            )
        }
        Spacer(Modifier.height(12.dp))
        ShotPitch(
            m, map.shots, shown, selected, homeColor, awayColor,
            onTap = { s -> selectedKey = if (s == null || key(s) == selectedKey) null else key(s) },
        )
        AnimatedVisibility(
            visible = selected != null,
            enter = expandVertically(PlTheme.motion.defaultSpatialSpec()) + fadeIn(PlTheme.motion.defaultEffectsSpec()),
            exit = shrinkVertically(PlTheme.motion.defaultSpatialSpec()) + fadeOut(PlTheme.motion.fastEffectsSpec()),
        ) {
            val last = remember { mutableStateOf<Shot?>(null) }
            if (selected != null) last.value = selected
            last.value?.let { s -> ShotChip(map.describe(s), if (s.home) homeColor else awayColor, Modifier.padding(top = 12.dp)) }
        }
        Spacer(Modifier.height(12.dp))
        Legend(colors.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Text(map.caption, style = PlTheme.typography.labelSmall, color = colors.caption)
    }
}

/**
 * The Stats list's shot map slot: the card once either side has a shot, a final-size skeleton while the enrichments'
 * first load is in flight after kick-off, else nothing (content.md E3: hidden until the first shot).
 */
internal fun androidx.compose.foundation.lazy.LazyListScope.shotMapItem(
    m: Match,
    map: ShotMap?,
    loading: Boolean,
    homeColor: Color,
    awayColor: Color,
    entrance: Int,
    xg: Pair<Double, Double>? = null,
) {
    if (map == null && !(loading && m.started)) return
    item(key = "shotmap") {
        val mod = Modifier.padding(top = Space.cardGap)
        if (map != null) ShotMapCard(m, map, homeColor, awayColor, mod.entrance(entrance), xg) else ShotMapSkeleton(mod)
    }
}

/** A final-size placeholder for the shot map while the enrichments load (only once the match has started). */
@Composable
internal fun ShotMapSkeleton(modifier: Modifier = Modifier) {
    Skeleton(modifier.padding(horizontal = Space.screen).fillMaxWidth().height(SHOT_MAP_SKELETON), RoundedCornerShape(Radii.card))
}

private fun key(s: Shot) = "${if (s.home) "h" else "a"}:${s.minute}:${s.name}:${s.x}:${s.y}"

/** Where [s] sits on a pitch of [w] × [h]: home attacks right, away left (a 180° turn). */
private fun place(s: Shot, w: Float, h: Float): Offset =
    if (s.home) Offset(s.x * w, s.y * h) else Offset((1f - s.x) * w, (1f - s.y) * h)

@Composable
private fun ShotPitch(
    m: Match,
    all: List<Shot>,
    shown: List<Shot>,
    selected: Shot?,
    homeColor: Color,
    awayColor: Color,
    onTap: (Shot?) -> Unit,
) {
    val colors = PlTheme.colors
    val reduced = rememberReducedMotion()
    val reveal = rememberReveal(key = "shotmap:${m.id}")
    val ball = rememberVectorPainter(androidx.compose.ui.graphics.vector.ImageVector.vectorResource(PlIcons.ball))
    // Stagger by minute over the whole match's shots, so filtering never replays or reorders the entrance.
    val order = remember(all) { all.withIndex().associate { (i, s) -> key(s) to i } }
    val n = max(all.size, 1)
    val homeOn = ClubColors.bestOn(homeColor)
    val awayOn = ClubColors.bestOn(awayColor)
    val described = "Shot map: ${all.count { it.home }} shots for ${m.home.club.shortName}, ${all.count { !it.home }} for ${m.away.club.shortName}"
    // Faint dots need a little more weight on the dark well to stay readable.
    val faint = if (colors.isDark) FAINT_DARK else FAINT
    Canvas(
        Modifier
            .fillMaxWidth()
            .aspectRatio(PITCH_ASPECT)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.well)
            .semantics { contentDescription = described }
            .pointerInput(shown) {
                detectTapGestures { at ->
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val hit = shown.minByOrNull { (place(it, w, h) - at).getDistance() }
                        ?.takeIf { (place(it, w, h) - at).getDistance() <= radius(it, density) + 14.dp.toPx() }
                    onTap(hit)
                }
            },
    ) {
        drawPitchLines(colors.outlineVariant)
        val p = if (reduced) 1f else reveal.value
        val layers = listOf(ShotOutcome.OffTarget, ShotOutcome.Blocked, ShotOutcome.OnTarget, ShotOutcome.Goal)
        for (layer in layers) for (s in shown) {
            if (s.outcome != layer) continue
            val i = order[key(s)] ?: 0
            val start = 0.6f * i / n
            val t = ((p - start) / 0.4f).coerceIn(0f, 1f)
            if (t <= 0f) continue
            val c = if (s.home) homeColor else awayColor
            val at = place(s, size.width, size.height)
            val r = radius(s, density) * t
            val dim = selected != null && selected != s
            val a = if (dim) 0.35f else 1f
            when (s.outcome) {
                ShotOutcome.Goal -> {
                    drawCircle(c.copy(alpha = a), r, at)
                    val g = r * 1.35f
                    translate(at.x - g / 2, at.y - g / 2) {
                        with(ball) { draw(Size(g, g), alpha = a, colorFilter = ColorFilter.tint(if (s.home) homeOn else awayOn)) }
                    }
                }
                ShotOutcome.OnTarget -> {
                    drawCircle(c.copy(alpha = 0.22f * a), r, at)
                    drawCircle(c.copy(alpha = a), r - 1.dp.toPx(), at, style = Stroke(2.dp.toPx()))
                }
                ShotOutcome.OffTarget, ShotOutcome.Blocked -> drawCircle(c.copy(alpha = faint * a), r, at)
            }
            if (s == selected) drawCircle(colors.onSurface, r + 3.dp.toPx(), at, style = Stroke(2.dp.toPx()))
        }
    }
}

/** Dot radius: area ∝ xG (at least 4 dp to stay tappable to the eye; goals at least 9 dp to hold the ball). */
private fun radius(s: Shot, density: Float): Float {
    val r = 16f * sqrt((s.xg ?: 0.03).coerceIn(0.0, 1.0)).toFloat()
    return max(r, if (s.outcome == ShotOutcome.Goal) 9f else 4f) * density
}

/** Pitch markings (105 × 68 m) in [line]: touchlines, halfway line and circle, both boxes, six-yard boxes, spots. */
private fun DrawScope.drawPitchLines(line: Color) {
    val w = size.width
    val h = size.height
    val sx = w / 105f
    val sy = h / 68f
    val stroke = Stroke(1.5.dp.toPx())
    val inset = stroke.width / 2
    drawRoundRect(line, Offset(inset, inset), Size(w - 2 * inset, h - 2 * inset), CornerRadius(12.dp.toPx()), style = stroke)
    drawLine(line, Offset(w / 2, 0f), Offset(w / 2, h), stroke.width)
    drawCircle(line, 9.15f * sx, Offset(w / 2, h / 2), style = stroke)
    drawCircle(line, 2.dp.toPx(), Offset(w / 2, h / 2))
    for (left in listOf(true, false)) {
        fun box(depth: Float, width: Float) {
            val top = (68f - width) / 2 * sy
            val x = if (left) 0f else w - depth * sx
            drawRect(line, Offset(x, top), Size(depth * sx, width * sy), style = stroke)
        }
        box(16.5f, 40.32f)
        box(5.5f, 18.32f)
        val spot = if (left) 11f * sx else w - 11f * sx
        drawCircle(line, 2.dp.toPx(), Offset(spot, h / 2))
    }
}

/** The tapped shot: a chip with its side's colour dot. */
@Composable
private fun ShotChip(text: String, color: Color, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Row(
        modifier
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(50))
            .background(colors.chip)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(text, style = PlTheme.typography.labelLarge, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** How to read the dots: goal (filled with the ball), on target (ringed), off target or blocked (faint); size = xG. */
@Composable
private fun Legend(color: Color) {
    val ink = PlTheme.colors.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically) {
        LegendDot { r, at -> drawCircle(ink, r, at) }
        LegendText("Goal", color)
        Spacer(Modifier.width(12.dp))
        LegendDot { r, at ->
            drawCircle(ink.copy(alpha = 0.22f), r, at)
            drawCircle(ink, r - 1.dp.toPx(), at, style = Stroke(2.dp.toPx()))
        }
        LegendText("On target", color)
        Spacer(Modifier.width(12.dp))
        val faint = if (PlTheme.colors.isDark) FAINT_DARK else FAINT
        LegendDot { r, at -> drawCircle(ink.copy(alpha = faint), r, at) }
        LegendText("Off target or blocked", color)
        Spacer(Modifier.weight(1f))
        Text("Size = xG", style = PlTheme.typography.labelSmall, color = color)
    }
}

@Composable
private fun LegendDot(draw: DrawScope.(Float, Offset) -> Unit) {
    Canvas(Modifier.size(12.dp)) { draw(size.minDimension / 2, center) }
}

@Composable
private fun LegendText(text: String, color: Color) {
    Spacer(Modifier.width(4.dp))
    Text(text, style = PlTheme.typography.labelSmall, color = color, maxLines = 1)
}
