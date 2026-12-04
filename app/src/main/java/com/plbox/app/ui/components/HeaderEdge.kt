package com.plbox.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii

/**
 * Dark separation for an immersive club-colour header (quality bar 28): when [fill] is too close to the page
 * surface ([ClubColors.needsStroke]), a 1 dp onField 14 % edge along the bottom curve (corners [Radii.hero]).
 * Call it in the header's background lambda, after the panel. The header is full-bleed, so only the bottom edge
 * and its two corners are drawn: the top and the sides of the border are clipped away.
 */
@Composable
fun BoxScope.HeaderBottomEdge(fill: Color, onFill: Color) {
    if (!ClubColors.needsStroke(fill, PlTheme.colors.surface)) return
    val shape = RoundedCornerShape(bottomStart = Radii.hero, bottomEnd = Radii.hero)
    Box(
        Modifier
            .matchParentSize()
            .drawWithContent {
                clipRect(top = size.height - Radii.hero.toPx() - 1.dp.toPx()) { this@drawWithContent.drawContent() }
            }
            .border(1.dp, onFill.copy(alpha = PanelDefaults.STROKE_ALPHA), shape),
    )
}
