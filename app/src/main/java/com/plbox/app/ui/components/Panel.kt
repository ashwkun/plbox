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
    val stroke = stroke && ClubColors.needsStroke(fill, surface)
    Box(
        modifier
            .clip(shape)
            .background(fill)
            .then(if (stripes) Modifier.stripes(onFill) else Modifier)
            .then(if (stroke) Modifier.border(1.dp, onFill.copy(alpha = PanelDefaults.STROKE_ALPHA), shape) else Modifier),
    ) {
        if (watermark != null) CrestWatermark(watermark, onFill, Modifier.align(Alignment.BottomEnd))
        CompositionLocalProvider(
            LocalContentColor provides onFill,
            LocalBackdrop provides Backdrop.Colour,
            LocalPanelFill provides fill,
        ) { content() }
    }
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
 * The lower-third name plate (design.md 4.1): a 34 dp Pill in the scrim colour at 88 % (near-black in both
 * themes, so it never reads as purple on a club panel), a 3 dp [ring] bar inset 6 dp at the leading edge,
 * [text] in labelLarge white (autosize 15 → 11), an optional [value] in scoreS volt and a trailing [glyph].
 * Overlap it 24–28 dp onto a cut-out's shoulders.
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
    val pill = RoundedCornerShape(50)
    Row(
        modifier
            .height(34.dp)
            .clip(pill)
            .background(colors.scrim.copy(alpha = 0.88f))
            .drawBehind {
                val inset = 6.dp.toPx()
                val w = 3.dp.toPx()
                drawRoundRect(ring, topLeft = Offset(inset, inset), size = Size(w, size.height - inset * 2), cornerRadius = CornerRadius(w / 2))
            }
            .padding(start = 16.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AutoName(
            text,
            modifier = Modifier.weight(1f, fill = false),
            style = PlTheme.typography.labelLarge,
            min = 11.sp,
            color = Color.White,
        )
        if (value != null) Text(value, style = PlType.scoreS, color = colors.volt)
        if (glyph != null) glyph()
    }
}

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
