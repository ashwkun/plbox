package com.plbox.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.graphics.shapes.Morph
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plbox.app.R
import com.plbox.app.ui.theme.MorphShape
import com.plbox.app.ui.theme.PlShapes
import com.plbox.app.ui.theme.PlTheme

/** Circle → Cookie4Sided, built once for every toggle. */
private val toggleMorph by lazy { Morph(PlShapes.offPolygon, PlShapes.onPolygon) }

/**
 * The bell (design.md 4.2, 1.7): a [size] 40 or 48 dp toggle with a 48 dp touch target, tagged `bell`.
 * Off: chip fill, `notifications`. On: volt fill, filled `notifications_active`; the container morphs
 * Circle → Cookie4Sided (fastSpatial, drawn in the layer phase), the fill cross-fades (fastEffects), and a
 * ToggleOn/ToggleOff haptic plays. The ripple is clipped to the shape. [onLongClick] opens the screen's menu.
 * The same toggle shape serves Follow (pass [onIcon]/[offIcon] and [label], and a different [testTag]).
 *
 * For a match, read `on` from `LocalSettings.current.alertsOn(match)` and call
 * `LocalAppActions.current.setMatchAlerts(match, it)`, so a followed club's match mutes rather than double-bells.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BellToggle(
    on: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    label: String = "Alerts for this match",
    onIcon: Int = R.drawable.ic_notifications_active_fill,
    offIcon: Int = R.drawable.ic_notifications,
    onLongClick: (() -> Unit)? = null,
    testTag: String = "bell",
) {
    val colors = PlTheme.colors
    val haptics = LocalHapticFeedback.current
    val progress = animateFloatAsState(if (on) 1f else 0f, PlTheme.motion.fastSpatialSpec(), label = "bell")
    val fill = animateColorAsState(if (on) colors.volt else colors.chip, PlTheme.motion.fastEffectsSpec(), label = "bellFill")
    val tint by animateColorAsState(if (on) colors.onVolt else colors.onSurfaceVariant, PlTheme.motion.fastEffectsSpec(), label = "bellTint")
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(maxOf(size, 48.dp))
            .semantics {
                role = Role.Switch
                contentDescription = label
                toggleableState = ToggleableState(on)
                stateDescription = if (on) "On" else "Off"
                this.testTag = testTag
            }
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                    onToggle(!on)
                },
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(size)
                .graphicsLayer {
                    shape = MorphShape(toggleMorph, progress.value)
                    clip = true
                }
                .drawBehind { drawRect(fill.value) }
                .indication(interaction, ripple()),
            contentAlignment = Alignment.Center,
        ) {
            PlIcon(if (on) onIcon else offIcon, null, size = if (size >= 48.dp) 24.dp else 20.dp, tint = tint)
        }
    }
}

/**
 * The Match centre's bell in the [com.plbox.app.ui.nav.SectionToolbar] FAB slot (design.md 2.3): a 56 dp vibrant
 * floating action button, volt with `notifications_active` when on and inkRaised with `notifications` when off;
 * the shape morphs Circle → Cookie4Sided. Tagged `bell`. Pass it as `fab = { BellFab(on, onToggle) }`.
 */
@Composable
fun BellFab(
    on: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Alerts for this match",
) {
    val colors = PlTheme.colors
    val haptics = LocalHapticFeedback.current
    val progress by animateFloatAsState(if (on) 1f else 0f, PlTheme.motion.fastSpatialSpec(), label = "bellFab")
    val container by animateColorAsState(if (on) colors.volt else colors.inkRaised, PlTheme.motion.fastEffectsSpec(), label = "bellFabFill")
    val content by animateColorAsState(if (on) colors.onVolt else colors.onInk, PlTheme.motion.fastEffectsSpec(), label = "bellFabTint")
    FloatingToolbarDefaults.VibrantFloatingActionButton(
        onClick = {
            haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
            onToggle(!on)
        },
        modifier = modifier.semantics {
            contentDescription = label
            toggleableState = ToggleableState(on)
            stateDescription = if (on) "On" else "Off"
            testTag = "bell"
        },
        shape = MorphShape(toggleMorph, progress),
        containerColor = container,
        contentColor = content,
    ) {
        PlIcon(if (on) R.drawable.ic_notifications_active_fill else R.drawable.ic_notifications, null, size = 24.dp, tint = content)
    }
}
