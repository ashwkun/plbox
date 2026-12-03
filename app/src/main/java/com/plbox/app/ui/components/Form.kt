package com.plbox.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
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
 * Form pills (design.md 4.2, D12): up to 5 rounded squares (5 dp corners) of [size] 14/16/18/20, 3 dp apart, in
 * win/draw/loss with the letter in score2XS 12 sp onResult, oldest → newest left to right. The newest carries a
 * 1.5 dp ring in `LocalContentColor` (onSurface on neutral, onPanel on club colour) drawn inside its footprint.
 * [results] must be ordered oldest first.
 */
@Composable
fun FormPills(results: List<Result>, modifier: Modifier = Modifier, size: Dp = 16.dp) {
    val colors = PlTheme.colors
    val ring = LocalContentColor.current
    val shown = results.takeLast(5)
    Row(
        modifier.clearAndSetSemantics {
            contentDescription = if (shown.isEmpty()) "No form yet" else "Form, oldest first: " + shown.joinToString(" ") { it.letter }
        },
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        shown.forEachIndexed { i, r ->
            val c = colors.result(r)
            val newest = i == shown.lastIndex
            Box(
                Modifier
                    .size(size)
                    .background(c, PlTheme.shapes.result)
                    .then(
                        if (newest) Modifier.drawWithContent {
                            drawContent()
                            val s = 1.5.dp.toPx()
                            val o = 0.75.dp.toPx()
                            drawRoundRect(
                                ring,
                                topLeft = Offset(o, o),
                                size = Size(this.size.width - 2 * o, this.size.height - 2 * o),
                                cornerRadius = CornerRadius(5.dp.toPx() - o),
                                style = Stroke(s),
                            )
                        } else Modifier,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(r.letter, style = PlType.score2XS.copy(fontSize = 12.sp), color = colors.onResult, maxLines = 1, softWrap = false)
            }
        }
    }
}
