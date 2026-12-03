package com.plbox.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plbox.app.ui.Format
import com.plbox.app.ui.theme.PlMotion
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.rememberReducedMotion
import java.time.Instant

/**
 * The skeleton pulse alpha (1 → 0.55 → 1 over 1 s), as a State to read in the draw phase. The shell provides one
 * shared phase ([LocalSkeletonPhase]) so every skeleton on screen pulses together and nothing recomposes; outside
 * the shell each call runs its own. Static (1) with reduced motion.
 */
@Composable
fun skeletonAlpha(): State<Float> {
    LocalSkeletonPhase.current?.let { return it }
    return rememberSkeletonPhase()
}

/** One skeleton pulse; the shell provides it as [LocalSkeletonPhase]. */
@Composable
fun rememberSkeletonPhase(): State<Float> {
    if (rememberReducedMotion()) return remember { mutableFloatStateOf(1f) }
    return rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 1f,
        targetValue = PlMotion.SKELETON_MIN_ALPHA,
        animationSpec = infiniteRepeatable(tween(PlMotion.SKELETON_LOOP_MS / 2, easing = LinearEasing), RepeatMode.Reverse),
        label = "alpha",
    )
}

/** The shared skeleton phase (see [skeletonAlpha]); null outside the shell. */
val LocalSkeletonPhase = staticCompositionLocalOf<State<Float>?> { null }

/** Apply the skeleton pulse to any placeholder (read in the layer phase). */
@Composable
fun Modifier.skeletonPulse(): Modifier {
    val a = skeletonAlpha()
    return graphicsLayer { alpha = a.value }
}

/**
 * A loading block at its **final** size and shape (design.md 4.4): a well-colour fill with an alpha pulse.
 * Build skeletons from the real layout's dimensions so nothing shifts more than 8 dp when data lands.
 */
@Composable
fun Skeleton(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(Radii.smallTile)) {
    Box(modifier.skeletonPulse().clip(shape).background(PlTheme.colors.well))
}

/** A text-line skeleton: [width] wide, the height of a line of body text. */
@Composable
fun SkeletonLine(width: Dp, modifier: Modifier = Modifier, height: Dp = 14.dp) {
    Skeleton(modifier.size(width, height), RoundedCornerShape(50))
}

/**
 * The 56 dp inline error (design.md 4.4): errorContainer with an error icon, one sentence, and a tonal Retry in
 * the error tones. Show it with any cached data still on screen (a [StaleBanner] says how old it is).
 */
@Composable
fun ErrorCard(message: String, onRetry: (() -> Unit)?, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(Radii.tile))
            .background(colors.errorContainer)
            .padding(start = 16.dp, end = 4.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlIcon(PlIcons.error, null, size = 20.dp, tint = colors.onErrorContainer)
        Spacer(Modifier.width(12.dp))
        Text(message, style = PlTheme.typography.bodyMedium, color = colors.onErrorContainer, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
        if (onRetry != null) {
            FilledTonalButton(
                onClick = onRetry,
                modifier = Modifier.padding(end = 8.dp).heightIn(min = 40.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = colors.onErrorContainer.copy(alpha = 0.12f),
                    contentColor = colors.onErrorContainer,
                ),
            ) {
                Text("Retry", style = PlTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * "Nothing here yet" (design.md 4.4): a 96 dp Cookie12Sided backplate with an icon, one sentence naming what
 * comes next (with a date where one exists), and an optional tonal action.
 */
@Composable
fun EmptyState(
    icon: Int,
    text: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = PlTheme.colors
    Column(
        modifier.fillMaxWidth().padding(vertical = Space.xxl, horizontal = Space.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.l),
    ) {
        Box(Modifier.size(96.dp).background(colors.well, PlTheme.shapes.nothingHere), contentAlignment = Alignment.Center) {
            PlIcon(icon, null, size = 40.dp, tint = colors.onSurfaceVariant)
        }
        Text(text, style = PlTheme.typography.bodyLarge, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            FilledTonalButton(
                onClick = onAction,
                modifier = Modifier.heightIn(min = 40.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer),
            ) {
                Text(actionLabel, style = PlTheme.typography.labelLarge)
            }
        }
    }
}

/** "Offline · showing 14:02" (design.md 4.4): a chip Pill under the top bar while cached data is on screen. */
@Composable
fun StaleBanner(updatedAt: Instant?, modifier: Modifier = Modifier, offline: Boolean = true) {
    val colors = PlTheme.colors
    val text = buildString {
        append(if (offline) "Offline" else "Couldn't refresh")
        if (updatedAt != null) append(" · showing ").append(Format.time(updatedAt))
    }
    Row(
        modifier
            .height(32.dp)
            .clip(RoundedCornerShape(50))
            .background(colors.chip)
            .padding(horizontal = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PlIcon(PlIcons.offline, null, size = 16.dp, tint = colors.onSurfaceVariant)
        Text(text, style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant)
    }
}
