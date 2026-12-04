package com.plbox.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.rememberReducedMotion

/**
 * Expressive press feedback for tappable cards and panels (design.md 1.7): the element settles to [pressed] scale
 * while held and springs back on release (fastSpatial). Pass the same [interaction] to the element's `clickable`.
 * Static with the animator duration scale at 0.
 */
@Composable
fun Modifier.pressScale(interaction: MutableInteractionSource, pressed: Float = 0.96f): Modifier {
    if (rememberReducedMotion()) return this
    val down by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (down) pressed else 1f, PlTheme.motion.fastSpatialSpec(), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}
