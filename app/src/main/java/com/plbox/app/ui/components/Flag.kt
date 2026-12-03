package com.plbox.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plbox.app.model.Images
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii

/** Flag widths (design.md 1.6): 18 × 12 in rows, 24 × 16 in headers. */
object FlagSize {
    val Row = 18.dp
    val Header = 24.dp
}

/**
 * A country flag (FLAG SVG) at 3:2, [width] wide, with 2 dp corners and a 0.5 dp onSurface-12 % outline so
 * white flags read. [iso] is lower-cased (`gb-eng`); unknown or failing codes fall back to `globe.svg`.
 */
@Composable
fun Flag(iso: String?, modifier: Modifier = Modifier, width: Dp = FlagSize.Row, contentDescription: String? = null) {
    val shape = RoundedCornerShape(Radii.flag)
    val colors = PlTheme.colors
    val main = rememberImage(iso?.takeIf { it.isNotBlank() }?.let(Images::flag) ?: Images.GLOBE, ImageSpecs.FLAG_W_PX, ImageSpecs.FLAG_H_PX)
    val state by main.loadState()
    val globe = rememberImage(if (state.failed) Images.GLOBE else null, ImageSpecs.FLAG_W_PX, ImageSpecs.FLAG_H_PX)
    Box(
        modifier
            .size(width, width * 2f / 3f)
            .clip(shape)
            .background(colors.well)
            .border(0.5.dp, colors.onSurface.copy(alpha = 0.12f), shape)
            .clearAndSetSemantics { if (contentDescription != null) this.contentDescription = contentDescription },
    ) {
        Image(if (state.failed) globe else main, null, contentScale = ContentScale.Crop, modifier = Modifier.size(width, width * 2f / 3f))
    }
}
