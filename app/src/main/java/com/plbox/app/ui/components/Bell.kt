package com.plbox.app.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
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
 * - On ink ([onInk], read from [LocalPanelFill] by default) the off state is inkRaised with an onInk icon, so the
 *   bell never reads as a light hole in a dark strip; on stays volt.
 * - The toggle is optimistic: it flips at once on tap and follows [on] again whenever the caller's value changes.
 *   The icon cross-fades and, when switched on, rings once (rotate −12° → 0 on a bouncy spring).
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
    onInk: Boolean = LocalPanelFill.current.let { it != null && it == PlTheme.colors.ink },
) {
    val colors = PlTheme.colors
    val haptics = LocalHapticFeedback.current
    // Optimistic: the tap shows at once; a new value from the caller (settings flow) wins again.
    var shown by remember(on) { mutableStateOf(on) }
    val progress = animateFloatAsState(if (shown) 1f else 0f, PlTheme.motion.fastSpatialSpec(), label = "bell")
    val offFill = if (onInk) colors.inkRaised else colors.chip
    val offTint = if (onInk) colors.onInk else colors.onSurfaceVariant
    val fill = animateColorAsState(if (shown) colors.volt else offFill, PlTheme.motion.fastEffectsSpec(), label = "bellFill")
    val ring = remember { Animatable(0f) }
    val reduced = com.plbox.app.ui.theme.rememberReducedMotion()
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(maxOf(size, 48.dp))
            .semantics {
                role = Role.Switch
                contentDescription = label
                toggleableState = ToggleableState(on)
                stateDescription = if (shown) "On" else "Off"
                this.testTag = testTag
            }
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    haptics.performHapticFeedback(if (shown) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                    shown = !shown
                    onToggle(shown)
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
            val iconSpatial = PlTheme.motion.fastSpatialSpec<Float>()
            val iconFade = PlTheme.motion.fastEffectsSpec<Float>()
            androidx.compose.animation.AnimatedContent(
                targetState = shown,
                transitionSpec = {
                    (androidx.compose.animation.scaleIn(iconSpatial, initialScale = 0.8f) + androidx.compose.animation.fadeIn(iconFade)) togetherWith
                        androidx.compose.animation.fadeOut(iconFade)
                },
                label = "bellIcon",
            ) { s ->
                // Each icon keeps its own tint (no per-frame colour recomposition); the swap is the transition.
                PlIcon(
                    if (s) onIcon else offIcon, null, size = if (size >= 48.dp) 24.dp else 20.dp, tint = if (s) colors.onVolt else offTint,
                    modifier = Modifier.graphicsLayer { rotationZ = ring.value },
                )
            }
        }
    }
    // The bell rings once when switched on (from the tap or the caller), never on first composition.
    val first = remember { mutableStateOf(true) }
    LaunchedEffect(shown) {
        if (first.value) { first.value = false; return@LaunchedEffect }
        if (!shown || reduced) { ring.snapTo(0f); return@LaunchedEffect }
        ring.snapTo(-12f)
        ring.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
    }
}

/**
 * The Match centre's bell in the [com.plbox.app.ui.nav.SectionToolbar] FAB slot (design.md 2.3): a 56 dp vibrant
 * floating action button, volt with `notifications_active` when on and inkRaised with `notifications` when off;
 * the shape morphs Circle → Cookie4Sided. Tagged `bell`. Pass it as `fab = { BellFab(on, onToggle) }`.
 *
 * Optimistic like [BellToggle] (A17): the icon and fill change on the tap frame, then [onToggle] persists; a new
 * [on] from the caller wins again. The morph and the fill are read in the layer and draw phases, so the morph never
 * recomposes; the icon swaps with a scale-in and fade.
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
    var shown by remember(on) { mutableStateOf(on) }
    val progress = animateFloatAsState(if (shown) 1f else 0f, PlTheme.motion.fastSpatialSpec(), label = "bellFab")
    val container = animateColorAsState(if (shown) colors.volt else colors.inkRaised, PlTheme.motion.fastEffectsSpec(), label = "bellFabFill")
    val interaction = remember { MutableInteractionSource() }
    val spatial = PlTheme.motion.fastSpatialSpec<Float>()
    val effects = PlTheme.motion.fastEffectsSpec<Float>()
    Box(
        modifier
            .size(56.dp)
            .semantics {
                role = Role.Switch
                contentDescription = label
                toggleableState = ToggleableState(shown)
                stateDescription = if (shown) "On" else "Off"
                testTag = "bell"
            }
            .graphicsLayer {
                shape = MorphShape(toggleMorph, progress.value)
                clip = true
                shadowElevation = 6.dp.toPx()
            }
            .drawBehind { drawRect(container.value) }
            .clickable(interactionSource = interaction, indication = ripple()) {
                haptics.performHapticFeedback(if (shown) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                shown = !shown
                onToggle(shown)
            },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.animation.AnimatedContent(
            targetState = shown,
            transitionSpec = {
                (androidx.compose.animation.scaleIn(spatial, initialScale = 0.8f) + androidx.compose.animation.fadeIn(effects)) togetherWith
                    androidx.compose.animation.fadeOut(effects)
            },
            label = "bellFabIcon",
        ) { s ->
            PlIcon(
                if (s) R.drawable.ic_notifications_active_fill else R.drawable.ic_notifications, null, size = 24.dp,
                tint = if (s) colors.onVolt else colors.onInk,
            )
        }
    }
}
