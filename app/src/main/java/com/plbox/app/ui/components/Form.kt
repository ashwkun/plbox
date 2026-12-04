package com.plbox.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import com.plbox.app.ui.theme.LightPlColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plbox.app.model.Result
import com.plbox.app.ui.theme.PlColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType

fun PlColors.result(r: Result): Color = when (r) {
    Result.Win -> win
    Result.Draw -> draw
    Result.Loss -> loss
}

/**
 * Form pills (design.md 4.2, D12): up to 5 rounded squares (4 dp corners) of [size] 16/18/20 (16 is the floor),
 * 3 dp apart, in win/draw/loss with the letter in score2XS 12 sp onResult, optically centred (line height trimmed),
 * oldest → newest left to right. The newest carries a 1.5 dp ring drawn **outside** the pill with a 1.5 dp gap:
 * onSurfaceVariant on neutral surfaces, the panel's content colour at 70 % on club panels and ink.
 * Inside a club panel the light result palette (win #1A7A42, draw #6E6878, loss #A8123A, white letters) is used in
 * both themes, so the pastel dark-theme fills never sit on a saturated club colour.
 * [results] must be ordered oldest first.
 */
@Composable
fun FormPills(results: List<Result>, modifier: Modifier = Modifier, size: Dp = 16.dp) {
    val colors = PlTheme.colors
    val fill = LocalPanelFill.current
    val onPanel = fill != null
    val clubPanel = fill != null && fill != colors.ink && fill != colors.inkRaised
    val palette = if (clubPanel) LightPlColors else colors
    val ring = if (onPanel) LocalContentColor.current.copy(alpha = 0.7f) else colors.onSurfaceVariant
    val shown = results.takeLast(5)
    val side = size.coerceAtLeast(16.dp)
    val letter = PlType.score2XS.copy(
        fontSize = 12.sp,
        lineHeight = 12.sp,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
        textAlign = TextAlign.Center,
    )
    Row(
        modifier
            .padding(horizontal = FormDefaults.RING_OUTSET)
            .clearAndSetSemantics {
                contentDescription = if (shown.isEmpty()) "No form yet" else "Form, oldest first: " + shown.joinToString(" ") { it.letter }
            },
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        shown.forEachIndexed { i, r ->
            val c = palette.result(r)
            val newest = i == shown.lastIndex
            Box(
                Modifier
                    .then(if (newest && shown.size > 1) Modifier.padding(start = FormDefaults.RING_OUTSET) else Modifier)
                    .size(side)
                    .then(
                        if (newest) Modifier.drawBehind {
                            val s = 1.5.dp.toPx()
                            val o = 1.5.dp.toPx() + s / 2
                            drawRoundRect(
                                ring,
                                topLeft = Offset(-o, -o),
                                size = Size(this.size.width + 2 * o, this.size.height + 2 * o),
                                cornerRadius = CornerRadius(4.dp.toPx() + o),
                                style = Stroke(s),
                            )
                        } else Modifier,
                    )
                    .background(c, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(r.letter, style = letter, color = palette.onResult, maxLines = 1, softWrap = false)
            }
        }
    }
}

object FormDefaults {
    /** The newest pill's ring sits 1.5 dp outside it and is 1.5 dp wide: space reserved beside it. */
    val RING_OUTSET = 3.dp
}
