package com.plbox.app.ui.components

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/** Autosize floors for names (design.md 1.3): chosen so real PL names never reach the ellipsis. */
object NameFloor {
    val hero = 16.sp
    val row = 13.sp
    val plate = 11.sp
    val pitch = 10.sp
}

/**
 * A club or player name that steps down 1 sp at a time from [style]'s size to [min] to fit. With [maxLines] above
 * 1 it wraps first (hero names, "Brighton & Hove Albion"). Only if it still does not fit at [min] does it
 * ellipsize, as a last resort that the floors in [NameFloor] are chosen to avoid. Needs a bounded width (a
 * weight, a fixed width or fillMaxWidth).
 */
@Composable
fun AutoName(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    min: TextUnit = NameFloor.row,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = 1,
) {
    val max = style.fontSize.takeIf { it != TextUnit.Unspecified } ?: 16.sp
    Text(
        text = text,
        modifier = modifier,
        color = color,
        style = style,
        fontWeight = fontWeight,
        textAlign = textAlign,
        maxLines = maxLines,
        softWrap = maxLines > 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = if (min > max) max else min, maxFontSize = max, stepSize = 1.sp),
    )
}
