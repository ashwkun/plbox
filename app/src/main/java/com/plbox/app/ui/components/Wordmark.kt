package com.plbox.app.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.plbox.app.ui.theme.BrandFamily
import com.plbox.app.ui.theme.PlTheme
import kotlin.math.tan

/**
 * The ninety wordmark: "ninety" in Archivo SemiExpanded ExtraBold Italic (tracking −0.03 em, onSurface) followed by
 * a minute mark, the way football writes 90′. The mark is a parallelogram 0.1 em wide and 0.3 em tall, slanted
 * 16° to match the italic, 0.05 em after the word, its foot 0.42 em above the baseline; volt on dark, primary on
 * light (volt is never text on a light surface). [size] defaults to 1.1 × the surrounding text size, so in a root
 * top bar it shrinks with the title as the bar collapses. TalkBack reads it as the heading "Ninety".
 */
@Composable
fun NinetyWordmark(modifier: Modifier = Modifier, size: TextUnit = TextUnit.Unspecified) {
    val colors = PlTheme.colors
    val around = LocalTextStyle.current.fontSize
    val fontSize = when {
        size.isSpecified -> size
        around.isSpecified -> around * 1.1f
        else -> 30.sp
    }
    val mark = if (colors.isDark) colors.volt else colors.primary
    val em = with(LocalDensity.current) { fontSize.toPx() }
    // Room after the word for the gap, the mark and its slant.
    val room = with(LocalDensity.current) { (em * (0.05f + 0.1f + 0.3f * SLANT + 0.02f)).toDp() }
    var wordWidth by remember { mutableFloatStateOf(0f) }
    var baseline by remember { mutableFloatStateOf(0f) }
    Text(
        text = "ninety",
        style = TextStyle(
            fontFamily = BrandFamily,
            fontWeight = FontWeight.ExtraBold,
            fontStyle = FontStyle.Italic,
            fontSize = fontSize,
            lineHeight = fontSize,
            letterSpacing = (-0.03).em,
            color = colors.onSurface,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        ),
        maxLines = 1,
        softWrap = false,
        onTextLayout = { layout ->
            wordWidth = layout.size.width.toFloat()
            baseline = layout.firstBaseline
        },
        modifier = modifier
            .testTag("wordmark")
            .clearAndSetSemantics {
                contentDescription = "Ninety"
                heading()
            }
            .drawWithContent {
                drawContent()
                if (wordWidth <= 0f) return@drawWithContent
                val left = wordWidth + 0.05f * em
                val foot = baseline - 0.42f * em
                val height = 0.3f * em
                val width = 0.1f * em
                val lean = height * SLANT
                val path = Path().apply {
                    moveTo(left, foot)
                    lineTo(left + width, foot)
                    lineTo(left + width + lean, foot - height)
                    lineTo(left + lean, foot - height)
                    close()
                }
                drawPath(path, mark)
            }
            .padding(end = room),
    )
}

/** tan 16°: the minute mark's slant, matching the italic. */
private val SLANT = tan(Math.toRadians(16.0)).toFloat()
