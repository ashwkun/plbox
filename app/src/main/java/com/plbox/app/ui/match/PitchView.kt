package com.plbox.app.ui.match

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plbox.app.data.MatchCentre
import com.plbox.app.model.Club
import com.plbox.app.model.Lineup
import com.plbox.app.model.LineupPlayer
import com.plbox.app.model.Position
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.AutoName
import com.plbox.app.ui.components.AvatarSize
import com.plbox.app.ui.components.BallGlyph
import com.plbox.app.ui.components.CardColour
import com.plbox.app.ui.components.CardGlyph
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.NameFloor
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.PlayerAvatar
import com.plbox.app.ui.components.SubGlyph
import com.plbox.app.ui.theme.OnColour
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import kotlin.math.min
import kotlin.math.roundToInt

/** What a token carries besides the player: live marks, the "new" mark, an FPL availability flag, a ghost (old XI). */
@Immutable
internal data class TokenDecor(
    val marks: MatchCentre.Marks? = null,
    val isNew: Boolean = false,
    val flag: MatchCentre.NewsRow? = null,
    val ghost: Boolean = false,
)

/** One half of the pitch: a club's XI (or a placeholder line when it isn't out). */
@Immutable
internal data class PitchSide(
    val club: Club,
    val lineup: Lineup?,
    val placeholder: String? = null,
    val ghost: Boolean = false,
)

private val TOKEN_W = 76.dp
private val AVATAR = 40.dp
/** The card edge to the goal line (the markings' inset). */
private const val INSET = 12f
/** The goalkeeper's line centre sits at least this far in from the goal line. */
private const val FROM_GOAL = 44f
/** From the last line's centre to the halfway line. */
private const val TO_CENTRE = 56f
/** Extra space after a line whose labels wrap to two lines. */
private const val WRAP_EXTRA = 14f
/** The solo half (last XI) keeps 20 dp under its goal line for the formation tag. */
private const val SOLO_EXTRA = 20f
/** E1: the rating chip's height under a token's name (16 dp chip + 2 dp gap, less the slack a line already has). */
private const val RATING_EXTRA = 14f

/** Line spacing by the number of lines: four lines spread wide, five and six closer. */
internal fun lineStep(lines: Int): Float = when {
    lines <= 4 -> 92f
    lines == 5 -> 78f
    else -> 68f
}

/**
 * Each line's centre from the card edge at its own goal (the goalkeeper first, 44 dp in from the goal line), spaced
 * by the line count with 14 dp more after any line whose labels wrap; and the half's height to the halfway line.
 */
internal fun lineDepths(wrapped: List<Boolean>, extra: Float = 0f): Pair<List<Float>, Float> {
    if (wrapped.isEmpty()) return emptyList<Float>() to (INSET + FROM_GOAL + TO_CENTRE)
    val step = lineStep(wrapped.size) + extra
    val out = ArrayList<Float>(wrapped.size)
    // The extra room also goes in front of the goalkeeper, whose chip would otherwise reach the goal line at the bottom.
    var y = INSET + FROM_GOAL + extra
    wrapped.forEachIndexed { i, w ->
        out += y
        y += (if (i < wrapped.lastIndex) step else 0f) + if (w) WRAP_EXTRA else 0f
    }
    return out to (y + TO_CENTRE)
}

/** The name on the pitch: the surname as the Match centre writes it ("Muniz", "van de Ven", "Williams-Barnett"). */
internal fun pitchName(p: LineupPlayer): String = com.plbox.app.data.matchcentre.MatchNames.surname(p.ref.name)

/** Only a hyphenated or compound name may take a second line; any other ellipsises. */
internal fun mayWrap(name: String): Boolean = '-' in name || ' ' in name.trim()

/**
 * The Pitch card (design.md 3.8 "Line-ups"): radius 28, pitch gradient, 1.5 dp lines at 22 % white and 12 mow
 * bands. With [top] the full pitch: [top] attacks down from the top half, [bottom] attacks up from the bottom half.
 * Without it, one half (a single XI attacking up: the last starting XI before line-ups). Formation tags (crest + "4-3-3")
 * sit at each half's outer corner; tokens are placed by line, evenly across the width, lines spaced by their count
 * and by whether their names wrap. [animatedScope] drives the avatars' shared bounds (the Pitch / List switch).
 */
@Composable
internal fun PitchView(
    bottom: PitchSide,
    top: PitchSide?,
    decor: (LineupPlayer) -> TokenDecor,
    modifier: Modifier = Modifier,
    sharedFrom: String? = Origins.LINEUPS,
    shape: Shape = RoundedCornerShape(Radii.card),
    animatedScope: androidx.compose.animation.AnimatedVisibilityScope? = com.plbox.app.ui.nav.LocalNavAnimatedScope.current,
) {
    val colors = PlTheme.colors
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = PlType.pitchName
    val labelW = with(density) { (TOKEN_W - 4.dp).roundToPx() }
    fun wraps(side: PitchSide?): List<Boolean> = side?.lineup?.lines.orEmpty().map { line ->
        line.any { pl ->
            val n = pitchName(pl)
            mayWrap(n) && measurer.measure(n.replace("-", "-\u200B"), style, constraints = Constraints(maxWidth = labelW), maxLines = 2).lineCount > 1
        }
    }
    val bottomWraps = remember(bottom.lineup, labelW) { wraps(bottom) }
    val topWraps = remember(top?.lineup, labelW) { wraps(top) }
    // E1: rating chips under the names take a little more room per line.
    val rated = if (LocalMatchExtras.current.ratings != null) RATING_EXTRA else 0f
    val (bottomDepths, bottomHalf) = remember(bottomWraps, rated) { lineDepths(bottomWraps, rated) }
    val (topDepths, topHalf) = remember(topWraps, rated) { lineDepths(topWraps, rated) }
    val half = if (top != null) maxOf(bottomHalf, topHalf) else bottomHalf
    val height = if (top != null) half * 2 else half + SOLO_EXTRA
    OnColour {
        BoxWithConstraints(
            modifier
                .fillMaxWidth()
                .height(height.dp)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(colors.pitchTop, colors.pitchBottom))),
        ) {
            val w = maxWidth
            Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) { drawPitch(colors.pitchLine, colors.pitchBand, full = top != null) }
            if (top != null) Half(top, attackingUp = false, width = w, total = height, depths = topDepths, wraps = topWraps, half = half, decor = decor, sharedFrom = sharedFrom, animatedScope = animatedScope)
            Half(bottom, attackingUp = true, width = w, total = height, depths = bottomDepths, wraps = bottomWraps, half = half, decor = decor, sharedFrom = sharedFrom, animatedScope = animatedScope)
        }
    }
}

@Composable
private fun Half(
    side: PitchSide,
    attackingUp: Boolean,
    width: Dp,
    total: Float,
    depths: List<Float>,
    wraps: List<Boolean>,
    half: Float,
    decor: (LineupPlayer) -> TokenDecor,
    sharedFrom: String?,
    animatedScope: androidx.compose.animation.AnimatedVisibilityScope?,
) {
    val lineup = side.lineup
    // Formation tag at the half's outer corner.
    val tagY = if (attackingUp) total - 20f - 28f else 18f
    Row(
        Modifier.offset(x = 16.dp, y = tagY.dp).height(28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ClubCrest(side.club, 22.dp, clickable = false)
        lineup?.formation?.let {
            Spacer(Modifier.width(8.dp))
            Text(it, style = PlType.scoreS, color = Color.White)
        }
    }
    if (lineup != null) {
        val lines = lineup.lines
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (side.ghost) 0.42f else 1f }) {
            lines.forEachIndexed { li, line ->
                val d = depths.getOrElse(li) { INSET + FROM_GOAL }
                val cy = if (attackingUp) total - d else d
                // The line drawn just above this one: further up the pitch attacking up, nearer the top goal attacking down.
                val above = if (attackingUp) li + 1 else li - 1
                val newLeft = wraps.getOrElse(above) { false }
                // A line is listed left to right attacking up; a team attacking down is mirrored.
                val ordered = if (attackingUp) line else line.reversed()
                ordered.forEachIndexed { i, p ->
                    val cx = width.value * (i + 0.5f) / ordered.size
                    PlayerToken(
                        p,
                        side.club,
                        decor(p),
                        sharedFrom = if (side.ghost) null else sharedFrom,
                        newLeft = newLeft,
                        animatedScope = animatedScope,
                        modifier = Modifier.offset { IntOffset(((cx - TOKEN_W.value / 2) * density).roundToInt(), ((cy - AVATAR.value / 2) * density).roundToInt()) },
                    )
                }
            }
        }
    }
    if (side.placeholder != null) {
        val cy = if (attackingUp) total - half / 2 else half / 2
        Box(Modifier.fillMaxWidth().offset(y = (cy - 18f).dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(50))
                    .background(PlTheme.colors.scrim.copy(alpha = 0.88f))
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(side.placeholder, style = PlTheme.typography.labelLarge, color = Color.White)
            }
        }
    }
}

/**
 * PlayerToken (design.md 3.8): a 40 dp avatar with a 2 dp ring; around that avatar box, the shirt badge
 * bottom-left, the captain Gem top-left, event badges stacked top-right (offset 4, -4), the sub-off minute
 * bottom-right; then the surname (pitchName white; two lines only for a hyphenated or compound name, else an
 * ellipsis). "NEW" moves to the top-left when the line above has a two-line name. Tap → Player.
 */
@Composable
private fun PlayerToken(
    p: LineupPlayer,
    club: Club,
    decor: TokenDecor,
    sharedFrom: String?,
    newLeft: Boolean,
    animatedScope: androidx.compose.animation.AnimatedVisibilityScope?,
    modifier: Modifier = Modifier,
) {
    val colors = PlTheme.colors
    val ringRaw = Color(club.palette.ring)
    val ring = if (club.palette.ring == club.palette.field) Color.White else ringRaw
    val out = decor.flag?.status == MatchCentre.NewsStatus.Out || decor.flag?.status == MatchCentre.NewsStatus.Suspended
    val m = decor.marks
    val name = pitchName(p)
    Column(modifier.width(TOKEN_W), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(AVATAR)) {
            Box(Modifier.graphicsLayer { alpha = if (out || m?.off != null) 0.6f else 1f }) {
                androidx.compose.runtime.CompositionLocalProvider(com.plbox.app.ui.nav.LocalNavAnimatedScope provides animatedScope) {
                    PlayerAvatar(
                        p.ref.id,
                        AvatarSize.L,
                        club.palette,
                        modifier = Modifier.border(2.dp, if (decor.isNew) colors.volt else ring, CircleShape),
                        shirt = p.ref.shirt,
                        name = p.ref.name,
                        sharedFrom = sharedFrom,
                        clubId = club.id,
                    )
                }
            }
            if (p.captain) {
                Box(
                    Modifier.align(Alignment.TopStart).offset(x = (-10).dp, y = (-2).dp).size(16.dp).clip(PlTheme.shapes.captain).background(colors.volt),
                    contentAlignment = Alignment.Center,
                ) { Text("C", style = BadgeText, color = colors.onVolt) }
            }
            if (decor.isNew && newLeft) {
                NewBadge(Modifier.align(Alignment.TopStart).offset(x = (-20).dp, y = (-4).dp))
            }
            p.ref.shirt?.let { n ->
                Box(
                    Modifier.align(Alignment.BottomStart).offset(x = (-10).dp, y = 2.dp).size(18.dp).clip(CircleShape).background(colors.ink),
                    contentAlignment = Alignment.Center,
                ) { Text("$n", style = BadgeText, color = Color.White) }
            }
            // Event badges stack on the avatar box's top-right corner, overlapping the ring by 2 dp (never over the face).
            Column(
                Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-2).dp).wrapContentSize(Alignment.TopStart, unbounded = true),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                TopBadges(decor, newHere = !newLeft)
            }
            // A starter who went off: "↓46'" (loss arrow, the minute), the bench's "↑46'" turned round.
            m?.off?.let { minute ->
                Box(
                    Modifier.align(Alignment.BottomEnd).offset(x = 18.dp, y = 2.dp).wrapContentSize(unbounded = true).height(16.dp)
                        .clip(RoundedCornerShape(50)).background(colors.ink).padding(horizontal = 4.dp)
                        .clearAndSetSemantics { contentDescription = "Off $minute" },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        androidx.compose.ui.text.buildAnnotatedString {
                            withStyle(androidx.compose.ui.text.SpanStyle(color = colors.loss)) { append("↓") }
                            append(minute)
                        },
                        style = BadgeText.copy(fontSize = 10.sp),
                        color = Color.White,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            // A double-barrelled name breaks after its hyphen, never mid-word ("Williams-" / "Barnett").
            name.replace("-", "-\u200B"),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            style = PlType.pitchName,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = if (mayWrap(name)) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!decor.ghost) RatingChipFor(p.ref.id, Modifier.padding(top = 2.dp), onPitch = true)
    }
}

@Composable
private fun NewBadge(modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Box(modifier.clip(RoundedCornerShape(50)).background(colors.volt).padding(horizontal = 4.dp)) {
        Text("NEW", style = BadgeText.copy(fontSize = 9.sp, lineHeight = 14.sp), color = colors.onVolt)
    }
}

@Composable
private fun TopBadges(d: TokenDecor, newHere: Boolean) {
    val colors = PlTheme.colors
    val m = d.marks
    if (m != null) {
        if (m.goals > 0) Burst(Color.White, if (m.goals > 1) "×${m.goals}" else null) { BallGlyph(size = 13.dp, tint = colors.ink) }
        if (m.ownGoals > 0) Burst(colors.loss, "og") { BallGlyph(size = 13.dp, tint = Color.White, contentDescription = "Own goal") }
        if (m.assists > 0) Disc(colors.onInk) { PlIcon(PlIcons.boot, "Assist", size = 10.dp, tint = colors.ink) }
        when {
            m.secondYellow -> CardGlyph(CardColour.SecondYellow, height = 12.dp)
            m.red -> CardGlyph(CardColour.Red, height = 12.dp)
            m.yellow -> CardGlyph(CardColour.Yellow, height = 12.dp)
        }
        m.bonus?.let { b -> Disc(colors.volt) { Text("$b", style = BadgeText, color = colors.onVolt) } }
    }
    if (d.isNew && newHere) NewBadge()
    d.flag?.let { f ->
        when (f.status) {
            MatchCentre.NewsStatus.Suspended -> CardGlyph(CardColour.Red, height = 12.dp, contentDescription = "Suspended")
            MatchCentre.NewsStatus.Doubtful -> Pill(colors.yellowCard, f.chance?.let { "$it%" } ?: "?")
            MatchCentre.NewsStatus.Out -> Pill(colors.loss, "OUT")
            MatchCentre.NewsStatus.BanRisk -> Unit
        }
    }
}

@Composable
private fun Burst(fill: Color, extra: String?, content: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (extra != null) Text(extra, style = BadgeText.copy(fontSize = 10.sp), color = Color.White, modifier = Modifier.padding(end = 1.dp))
        Box(Modifier.size(16.dp).clip(CircleShape).background(fill), contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
private fun Disc(fill: Color, content: @Composable () -> Unit) {
    Box(Modifier.size(15.dp).clip(CircleShape).background(fill), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun Pill(fill: Color, text: String) {
    Box(Modifier.height(15.dp).clip(RoundedCornerShape(50)).background(fill).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
        Text(text, style = BadgeText.copy(fontSize = 9.sp, lineHeight = 15.sp), color = com.plbox.app.ui.theme.ClubColors.bestOn(fill))
    }
}

/** Pitch markings (proportions of a 68 × 105 m pitch, scaled by width so circles stay round). */
private fun DrawScope.drawPitch(line: Color, band: Color, full: Boolean) {
    val inset = 12.dp.toPx()
    val field = Rect(inset, inset, size.width - inset, size.height - inset)
    val bands = 12
    val bh = size.height / bands
    for (i in 0 until bands step 2) drawRect(band, Offset(0f, i * bh), Size(size.width, bh))
    val s = Stroke(1.5.dp.toPx())
    val u = field.width / 68f
    if (full) {
        drawRect(line, field.topLeft, field.size, style = s)
        val cy = field.center.y
        drawLine(line, Offset(field.left, cy), Offset(field.right, cy), s.width)
        drawCircle(line, 9.15f * u, Offset(field.center.x, cy), style = s)
        drawCircle(line, 2.dp.toPx(), Offset(field.center.x, cy))
        goalEnd(line, s, field, u, top = true)
        goalEnd(line, s, field, u, top = false)
    } else {
        // One half: the halfway line on top (with the centre circle's lower half), the goal at the bottom.
        drawLine(line, Offset(field.left, field.top), Offset(field.right, field.top), s.width)
        drawLine(line, Offset(field.left, field.top), Offset(field.left, field.bottom), s.width)
        drawLine(line, Offset(field.right, field.top), Offset(field.right, field.bottom), s.width)
        drawLine(line, Offset(field.left, field.bottom), Offset(field.right, field.bottom), s.width)
        val r = 9.15f * u
        drawArc(line, 0f, 180f, false, Offset(field.center.x - r, field.top - r), Size(2 * r, 2 * r), style = s)
        goalEnd(line, s, field, u, top = false)
    }
}

private fun DrawScope.goalEnd(line: Color, s: Stroke, field: Rect, u: Float, top: Boolean) {
    val cx = field.center.x
    val dir = if (top) 1f else -1f
    val goalLine = if (top) field.top else field.bottom
    fun box(w: Float, d: Float) {
        val y0 = if (top) goalLine else goalLine - d * u
        drawRect(line, Offset(cx - w * u / 2, y0), Size(w * u, d * u), style = s)
    }
    box(40.32f, 16.5f)
    box(18.32f, 5.5f)
    val spot = Offset(cx, goalLine + dir * 11f * u)
    drawCircle(line, 1.5.dp.toPx(), spot)
    // The arc outside the penalty area.
    val r = 9.15f * u
    val edge = goalLine + dir * 16.5f * u
    clipRect(top = if (top) edge else 0f, bottom = if (top) size.height else edge) {
        drawCircle(line, r, spot, style = s)
    }
}

/**
 * Bench (design.md 3.8): a column per club, header crest 20 + "Substitutes", 52 dp rows with avatar 32, shirt
 * number, initialled name and "↑ 62'" in the win colour when used; used subs first (content.md 4.4 S4–S6).
 */
@Composable
internal fun BenchColumn(
    club: Club,
    players: List<LineupPlayer>,
    marks: Map<String, MatchCentre.Marks>,
    title: String,
    modifier: Modifier = Modifier,
) {
    val colors = PlTheme.colors
    val ordered = players.sortedBy { if (marks[it.ref.id]?.on != null) 0 else 1 }
    Column(modifier) {
        Row(Modifier.height(32.dp), verticalAlignment = Alignment.CenterVertically) {
            ClubCrest(club, 20.dp)
            Spacer(Modifier.width(8.dp))
            Text(title, style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        }
        ordered.forEach { p -> PlayerListRow(p, club, marks[p.ref.id], sharedFrom = Origins.LINEUPS) }
    }
}

/**
 * A 52 dp player row for the bench and List mode: avatar 32 (no shirt number in it: the number has its own
 * column), the number, then the name in the pitch's surname form ("Palacios", "Manuel Ángel").
 */
@Composable
internal fun PlayerListRow(p: LineupPlayer, club: Club, m: MatchCentre.Marks?, modifier: Modifier = Modifier, sharedFrom: String? = Origins.LINEUPS) {
    val colors = PlTheme.colors
    Row(modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        BenchAvatar(p, club, sharedFrom)
        Spacer(Modifier.width(8.dp))
        Text(
            p.ref.shirt?.toString() ?: "",
            style = PlType.scoreXS,
            color = colors.caption,
            textAlign = TextAlign.End,
            modifier = Modifier.width(22.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            AutoName(
                pitchName(p) + if (p.captain) " (c)" else "",
                style = PlTheme.typography.bodyMedium,
                min = 12.sp,
                color = colors.onSurface,
                maxLines = 2,
            )
            // Second line: the substitution minute, then the match marks (the name keeps the full width).
            val line = listOfNotNull(m?.on?.let { "↑$it" }, m?.off?.let { "↓$it" }).joinToString("  ")
            val marked = m != null && (m.goals + m.ownGoals + m.assists > 0 || m.yellow || m.red || m.secondYellow || m.bonus != null)
            // E1: the rating chip ends the second line, so it never takes width from the name.
            val rated = LocalMatchExtras.current.ratings?.get(p.ref.id) != null
            if (line.isNotEmpty() || marked || rated) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (line.isNotEmpty()) {
                        Text(line, style = PlTheme.typography.labelSmall, color = if (m?.on != null) colors.win else colors.loss)
                    }
                    if (marked) InlineMarks(m!!, Modifier.padding(start = if (line.isNotEmpty()) 6.dp else 0.dp))
                    if (rated) RatingChipFor(p.ref.id, Modifier.padding(start = if (line.isNotEmpty() || marked) 6.dp else 0.dp))
                }
            }
        }
    }
}

@Composable
private fun InlineMarks(m: MatchCentre.Marks, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Row(modifier.height(18.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(m.goals) { BallGlyph(size = 14.dp, tint = colors.onSurface) }
        if (m.ownGoals > 0) BallGlyph(size = 14.dp, tint = colors.loss, contentDescription = "Own goal")
        if (m.assists > 0) PlIcon(PlIcons.boot, "Assist", size = 14.dp, tint = colors.onSurfaceVariant)
        when {
            m.secondYellow -> CardGlyph(CardColour.SecondYellow, height = 12.dp)
            m.red -> CardGlyph(CardColour.Red, height = 12.dp)
            m.yellow -> CardGlyph(CardColour.Yellow, height = 12.dp)
        }
        m.bonus?.let { b ->
            Box(Modifier.size(16.dp).clip(CircleShape).background(colors.volt), contentAlignment = Alignment.Center) {
                Text("$b", style = BadgeText, color = colors.onVolt)
            }
        }
    }
}

/** List mode: one column per club, starters grouped by position, then the substitutes. */
@Composable
internal fun LineupColumn(club: Club, lineup: Lineup, marks: Map<String, MatchCentre.Marks>, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Column(modifier) {
        Row(Modifier.height(32.dp), verticalAlignment = Alignment.CenterVertically) {
            ClubCrest(club, 20.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                listOfNotNull(club.shortName, lineup.formation).joinToString(" · "),
                style = PlTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
        }
        val groups = lineup.starters.groupBy { it.ref.position }
        listOf(Position.Goalkeeper, Position.Defender, Position.Midfielder, Position.Forward, Position.Unknown).forEach { pos ->
            val ps = groups[pos].orEmpty()
            if (ps.isEmpty()) return@forEach
            Text(
                when (pos) {
                    Position.Goalkeeper -> "Goalkeeper"
                    Position.Defender -> "Defenders"
                    Position.Midfielder -> "Midfielders"
                    Position.Forward -> "Forwards"
                    Position.Unknown -> "Starters"
                },
                style = PlTheme.typography.labelSmall,
                color = colors.caption,
                modifier = Modifier.padding(top = 8.dp),
            )
            ps.forEach { PlayerListRow(it, club, marks[it.ref.id], sharedFrom = Origins.LINEUPS) }
        }
        if (lineup.bench.isNotEmpty()) {
            Text("Substitutes", style = PlTheme.typography.labelSmall, color = colors.caption, modifier = Modifier.padding(top = 8.dp))
            lineup.bench.sortedBy { if (marks[it.ref.id]?.on != null) 0 else 1 }.forEach { PlayerListRow(it, club, marks[it.ref.id], sharedFrom = Origins.LINEUPS) }
        }
    }
}

/**
 * The 32 dp avatar of a bench or List-mode row (B17): the head crop; when neither IMG_CUTOUT nor IMG_40 loads, a
 * person silhouette on the club field, never initials and never the shirt number (the row has its own number column).
 * Stands in for the components PlayerFace silhouette fallback.
 */
@Composable
private fun BenchAvatar(p: LineupPlayer, club: Club, sharedFrom: String?) {
    val onField = Color(club.palette.onField)
    // The same requests as the avatar's own (one memory-cache key per url and size), so nothing loads twice.
    val main = com.plbox.app.ui.components.rememberImage(
        com.plbox.app.model.Images.player(p.ref.id),
        com.plbox.app.ui.components.ImageSpecs.CUTOUT_W_PX,
        com.plbox.app.ui.components.ImageSpecs.CUTOUT_H_PX,
        com.plbox.app.ui.components.ImageSpecs.CUTOUT_CROSSFADE_MS,
    )
    val mainState = main.state.collectAsState().value
    Box(contentAlignment = Alignment.Center) {
        PlayerAvatar(
            p.ref.id, AvatarSize.M, club.palette, shirt = null, name = null, sharedFrom = sharedFrom, clubId = club.id,
            contentDescription = com.plbox.app.ui.Format.full(p.ref.name),
        )
        if (mainState is coil3.compose.AsyncImagePainter.State.Error) {
            val thumb = com.plbox.app.ui.components.rememberImage(
                com.plbox.app.model.Images.playerThumb(p.ref.id),
                com.plbox.app.ui.components.ImageSpecs.THUMB_PX,
                com.plbox.app.ui.components.ImageSpecs.THUMB_PX,
            )
            val thumbState = thumb.state.collectAsState().value
            if (thumbState is coil3.compose.AsyncImagePainter.State.Error) {
                PlIcon(PlIcons.person, null, Modifier.padding(top = 4.dp), size = 26.dp, tint = onField.copy(alpha = 0.6f))
            }
        }
    }
}
