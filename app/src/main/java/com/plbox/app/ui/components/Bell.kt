package com.plbox.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.plbox.app.ui.theme.rememberMorph

/**
 * The bell (design.md 4.2, 1.7): a [size] 40 or 48 dp toggle with a 48 dp touch target.
 * Off: chip fill, `notifications`. On: volt fill, filled `notifications_active`, and the container morphs
 * Circle → Cookie4Sided (fastSpatial) with a ToggleOn/ToggleOff haptic. [onLongClick] opens the screen's menu.
 * The same toggle shape serves Follow (pass [onIcon]/[offIcon] and [label]).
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
) {
    val colors = PlTheme.colors
    val haptics = LocalHapticFeedback.current
    val progress by animateFloatAsState(if (on) 1f else 0f, PlTheme.motion.fastSpatialSpec(), label = "bell")
    val morph = rememberMorph(PlShapes.offPolygon, PlShapes.onPolygon)
    val fill = if (on) colors.volt else colors.chip
    val tint = if (on) colors.onVolt else colors.onSurfaceVariant
    Box(
        modifier
            .size(maxOf(size, 48.dp))
            .semantics {
                role = Role.Switch
                contentDescription = label
                toggleableState = ToggleableState(on)
                stateDescription = if (on) "On" else "Off"
                testTag = "bell"
            }
            .combinedClickable(
                onClick = {
                    haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                    onToggle(!on)
                },
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(size).clip(MorphShape(morph, progress)).background(fill),
            contentAlignment = Alignment.Center,
        ) {
            PlIcon(if (on) onIcon else offIcon, null, size = if (size >= 48.dp) 24.dp else 20.dp, tint = tint)
        }
    }
}
