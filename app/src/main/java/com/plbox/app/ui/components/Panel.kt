package com.plbox.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.RowScope
import com.plbox.app.model.Club
import com.plbox.app.model.ClubPalette
import com.plbox.app.model.PersonName
import com.plbox.app.ui.theme.Backdrop
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.LocalBackdrop
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii

/** The fill of the club or ink panel content sits on (null on neutral surfaces). Read by halos. */
val LocalPanelFill = staticCompositionLocalOf<Color?> { null }

object PanelDefaults {
    /** Stripes only on panels at least this tall (1.2). */
    val STRIPES_MIN_HEIGHT = 160.dp
    val STRIPE_WIDTH = 16.dp
    val STRIPE_PITCH = 32.dp
    const val STRIPE_ALPHA = 0.07f
    /** Stripes fade out at 65 % of the panel height. */
    const val STRIPE_FADE_AT = 0.65f
    const val STROKE_ALPHA = 0.14f
}

/**
 * A club-colour panel (design.md 1.2, 4.1): [fill] (the field, or the away side's clash colour from
 * `ClubColors.panels`) with [onFill] as `LocalContentColor`, the Colour backdrop (crests get the white
 * Cookie9Sided plate) and [LocalPanelFill] for halos.
 *
 * - Striped clubs get 16 dp onField-7 % bands every 32 dp when the panel is ≥ 160 dp tall, fading out by 65 %.
 * - Panels below 1.5:1 against the page (Spurs, Newcastle, Fulham in dark) get a 1 dp onField-14 % stroke, unless
 *   [stroke] is false: full-bleed headers (Match halves, Club and Player headers) pass false, since the stroke
 *   would draw seams down the middle and along the screen edges.
 * - [watermark]: the club-header crest watermark (280 dp, onField 8 %, −8°, bleeding off the bottom-right).
 */
@Composable
fun ClubPanel(
    palette: ClubPalette,
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
    fill: Color = Color(palette.field),
    onFill: Color = ClubColors.onPanel(palette, fill),
    stripes: Boolean = palette.striped,
    watermark: Club? = null,
    stroke: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val surface = PlTheme.colors.surface
    val dark = PlTheme.colors.isDark
    // A near-black panel on the dark page takes the club's light kit colour (ClubColors.lift), with matching text.
    val shown = androidx.compose.runtime.remember(palette, fill, surface, dark) { ClubColors.lift(palette, fill, surface, dark) }
    val on = if (shown != fill) ClubColors.onPanel(palette, shown) else onFill
    val stroke = stroke && ClubColors.needsStroke(shown, surface)
    Box(
        modifier
            .clip(shape)
            .background(shown)
            .then(if (stripes) Modifier.stripes(on) else Modifier)
            .then(if (stroke) Modifier.border(1.dp, on.copy(alpha = PanelDefaults.STROKE_ALPHA), shape) else Modifier),
    ) {
        if (watermark != null) CrestWatermark(watermark, on, Modifier.align(Alignment.BottomEnd))
        CompositionLocalProvider(
            LocalContentColor provides on,
            LocalBackdrop provides Backdrop.Colour,
            LocalPanelFill provides shown,
        ) { content() }
    }
}

/** [fill] as a panel draws it on this page: lifted to the club's light kit colour when near-black on dark ([ClubColors.lift]). */
@Composable
fun liftedFill(palette: ClubPalette, fill: Color): Color {
    val surface = PlTheme.colors.surface
    val dark = PlTheme.colors.isDark
    return androidx.compose.runtime.remember(palette, fill, surface, dark) { ClubColors.lift(palette, fill, surface, dark) }
}

/** An ink panel (score bugs, live cards, strips, toolbars): onInk content, Colour backdrop. */
@Composable
fun InkPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
    fill: Color = PlTheme.colors.ink,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = PlTheme.colors
    Box(modifier.clip(shape).background(fill)) {
        CompositionLocalProvider(
            LocalContentColor provides colors.onInk,
            LocalBackdrop provides Backdrop.Colour,
            LocalPanelFill provides fill,
        ) { content() }
    }
}

private fun Modifier.stripes(onFill: Color): Modifier = drawBehind {
    if (size.height < PanelDefaults.STRIPES_MIN_HEIGHT.toPx()) return@drawBehind
    val w = PanelDefaults.STRIPE_WIDTH.toPx()
    val pitch = PanelDefaults.STRIPE_PITCH.toPx()
    val brush = Brush.verticalGradient(
        colors = listOf(onFill.copy(alpha = PanelDefaults.STRIPE_ALPHA), onFill.copy(alpha = 0f)),
        startY = 0f,
        endY = size.height * PanelDefaults.STRIPE_FADE_AT,
    )
    var x = pitch - w
    while (x < size.width) {
        drawRect(brush, topLeft = Offset(x, 0f), size = Size(w, size.height * PanelDefaults.STRIPE_FADE_AT))
        x += pitch
    }
}

/**
 * The lower-third name plate (design.md 4.1): a 34 dp plate in the scrim colour (near-black in both themes, so it
 * never reads as purple on a club panel), opaque (A2: kit print, stripes and halos never show through) with a 1 dp
 * onInk-10 % stroke. The leading edge is square-ish (4 dp) and carries the [ring] bar flush and full height (4 dp
 * wide); the trailing end is a pill. A ring colour below 3:1 against the plate (navy, black, claret) is replaced by
 * white. [text] in labelLarge white (autosize 15 → 11), an optional [value] in scoreS volt and a trailing [glyph],
 * 10 dp in from the ends and 6 dp apart. Never an ellipsis: when the name and the value don't fit on one line with
 * the name at 11 sp, the value drops to a second line under the name (the plate grows); a name that doesn't fit
 * alone at 11 sp wraps. Overlap it 24–28 dp onto a cut-out's shoulders.
 */
@Composable
fun LowerThirdPlate(
    text: String,
    ring: Color,
    modifier: Modifier = Modifier,
    value: String? = null,
    glyph: (@Composable () -> Unit)? = null,
) {
    val colors = PlTheme.colors
    val plate = RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 17.dp, bottomEnd = 17.dp)
    val bg = colors.scrim
    val bar = if (com.plbox.app.ui.theme.ClubColors.contrast(ring, bg) < 3.0) Color.White else ring
    val nameStyle = PlTheme.typography.labelLarge
    val valueStyle = PlType.scoreS
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier
            .heightIn(min = 34.dp)
            .clip(plate)
            .background(bg)
            .border(1.dp, colors.onInk.copy(alpha = 0.10f), plate)
            .drawBehind {
                drawRect(bar, topLeft = Offset.Zero, size = Size(4.dp.toPx(), size.height))
            }
            .padding(horizontal = PLATE_PAD),
        contentAlignment = Alignment.CenterStart,
    ) {
        // Does the name fit beside the value (and glyph) at the 11 sp floor? Measured once per text and width.
        val avail = constraints.maxWidth
        val gap = with(androidx.compose.ui.platform.LocalDensity.current) { PLATE_GAP.roundToPx() }
        val glyphW = if (glyph != null) with(androidx.compose.ui.platform.LocalDensity.current) { (PLATE_GLYPH + PLATE_GAP).roundToPx() } else 0
        val nameMin = androidx.compose.runtime.remember(text, nameStyle) {
            measurer.measure(text, nameStyle.copy(fontSize = PLATE_MIN), maxLines = 1, softWrap = false).size.width
        }
        val valueW = androidx.compose.runtime.remember(value, valueStyle) {
            value?.let { measurer.measure(it, valueStyle, maxLines = 1, softWrap = false).size.width + gap } ?: 0
        }
        val oneLine = !constraints.hasBoundedWidth || nameMin + valueW + glyphW <= avail
        val nameFits = !constraints.hasBoundedWidth || nameMin + glyphW <= avail
        if (oneLine) {
            Row(
                Modifier.heightIn(min = 34.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PLATE_GAP),
            ) {
                AutoName(text, modifier = Modifier.weight(1f, fill = false), style = nameStyle, min = PLATE_MIN, color = Color.White)
                if (value != null) Text(value, style = valueStyle, color = colors.volt, maxLines = 1, softWrap = false)
                if (glyph != null) glyph()
            }
        } else {
            Column(Modifier.padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PLATE_GAP)) {
                    AutoName(
                        text, modifier = Modifier.weight(1f, fill = false), style = nameStyle, min = PLATE_MIN, color = Color.White,
                        maxLines = if (nameFits) 1 else 2,
                    )
                    if (glyph != null) glyph()
                }
                if (value != null) Text(value, style = valueStyle, color = colors.volt, maxLines = 1, softWrap = false)
            }
        }
    }
}

private val PLATE_PAD = 10.dp
private val PLATE_GAP = 6.dp
private val PLATE_GLYPH = 16.dp
private val PLATE_MIN = 11.sp

/**
 * ClubPanel + Arch halo + bottom-flush cut-out (design.md 4.1), with an optional top-left [label]
 * (labelMedium), a top-right [value] (scoreXL, or scoreL when [size] is below XL) with a [unit]
 * (labelSmall), and the player's surname on a [LowerThirdPlate].
 *
 * The panel takes its height from [modifier] (e.g. `Modifier.size(120.dp, 188.dp)`); the cut-out is
 * reserved at [size] and sits on the bottom edge.
 */
@Composable
fun PlayerCutoutPanel(
    playerId: String?,
    name: PersonName?,
    palette: ClubPalette,
    modifier: Modifier = Modifier,
    size: CutoutSize = CutoutSize.L,
    shirt: Int? = null,
    shape: Shape = RoundedCornerShape(Radii.groupOuter),
    fill: Color = Color(palette.field),
    label: String? = null,
    value: String? = null,
    unit: String? = null,
    plateText: String? = name?.surname,
    plateValue: String? = null,
    clickable: Boolean = true,
    sharedFrom: String? = null,
    clubId: String? = null,
) {
    ClubPanel(palette, modifier, shape = shape, fill = fill) {
        PlayerCutout(
            playerId = playerId,
            size = size,
            name = name,
            shirt = shirt,
            sharedFrom = sharedFrom,
            clickable = clickable,
            clubId = clubId,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
        if (label != null) {
            Text(
                label,
                style = PlTheme.typography.labelMedium,
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
            )
        }
        if (value != null) {
            Column(Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 12.dp), horizontalAlignment = Alignment.End) {
                Text(value, style = if (size == CutoutSize.XL) PlType.scoreXL else PlType.scoreL)
                if (unit != null) Text(unit, style = PlTheme.typography.labelSmall, modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (plateText != null) {
            LowerThirdPlate(
                plateText,
                ring = Color(palette.ring),
                value = plateValue,
                modifier = Modifier.align(Alignment.BottomCenter).padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
            )
        }
    }
}
