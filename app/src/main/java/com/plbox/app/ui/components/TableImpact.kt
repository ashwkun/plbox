package com.plbox.app.ui.components

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.plbox.app.ui.theme.DarkPlColors
import com.plbox.app.ui.theme.PlTheme

private val ARROW = Regex("[▲▼]\\s?\\d+")

/**
 * The colours a table-impact arrow takes where it is drawn: the theme's win/loss on neutral surfaces, the
 * bright (dark-theme) win/loss on ink, and none on a club panel (the panel's own content colour reads best there).
 */
@Composable
fun impactColors(): Pair<Color, Color>? {
    val colors = PlTheme.colors
    val fill = LocalPanelFill.current
    return when {
        fill == null -> colors.win to colors.loss
        fill == colors.ink || fill == colors.inkRaised -> DarkPlColors.win to DarkPlColors.loss
        else -> null
    }
}

/** [text] with each "▲n" in the win colour and "▼n" in the loss colour (no change: no arrow, no colour). */
fun impactAnnotated(text: String, win: Color?, loss: Color?): AnnotatedString = buildAnnotatedString {
    var at = 0
    for (hit in ARROW.findAll(text)) {
        append(text.substring(at, hit.range.first))
        val c = if (hit.value.startsWith("▲")) win else loss
        if (c != null) withStyle(SpanStyle(color = c)) { append(hit.value) } else append(hit.value)
        at = hit.range.last + 1
    }
    append(text.substring(at))
}

/**
 * Table-impact text (A31): wherever a TableImpact or "As it stands" line renders ("Up to 8th ▲3 · 19 pts",
 * "As it stands: 8th ▲3", "▼1"), ▲ moves read in the win colour and ▼ moves in the loss colour; the rest of the
 * line keeps [color].
 */
@Composable
fun TableImpactText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    maxLines: Int = Int.MAX_VALUE,
    textAlign: TextAlign? = null,
) {
    val pair = impactColors()
    Text(
        impactAnnotated(text, pair?.first, pair?.second),
        modifier = modifier,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = textAlign,
    )
}
