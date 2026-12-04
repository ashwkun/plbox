package com.plbox.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.plbox.app.R
import com.plbox.app.ui.theme.PlTheme

/** One option of a [SegmentedButtonRow]. [leading] draws before the label (e.g. the Live dot), given selection. */
class Segment(
    val label: String,
    val tag: String,
    val enabled: Boolean = true,
    val disabledHint: String? = null,
    /** False hides the option (it shrinks out, the neighbours' connected shapes follow); e.g. "Live" with none live. */
    val visible: Boolean = true,
    val leading: (@Composable (selected: Boolean) -> Unit)? = null,
)

/**
 * The one mode switch (A21): a connected Material 3 Expressive ButtonGroup of 40 dp [ToggleButton]s with the
 * built-in press-width and shape morphs. Selected: ink / onInk; unselected: chip / onSurface; disabled options keep
 * the chip fill with a dimmed label and show [Segment.disabledHint] as a tooltip. With [fill] every option takes an
 * equal share of the row (full-width rows: Table's Overall | Home | Away, Stats' Players | Clubs).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SegmentedButtonRow(
    segments: List<Segment>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    fill: Boolean = false,
) {
    val colors = PlTheme.colors
    val toggles = ToggleButtonDefaults.colors(
        containerColor = colors.chip,
        contentColor = colors.onSurface,
        checkedContainerColor = colors.ink,
        checkedContentColor = colors.onInk,
        disabledContainerColor = colors.chip,
        disabledContentColor = colors.onSurfaceVariant.copy(alpha = 0.6f),
    )
    Row(
        modifier.then(if (fill) Modifier.fillMaxWidth() else Modifier),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val shown = segments.indices.filter { segments[it].visible }
        segments.forEachIndexed { i, s ->
            val on = i == selected
            val at = shown.indexOf(i)
            val button: @Composable RowScope.() -> Unit = {
                ToggleButton(
                    checked = on,
                    onCheckedChange = { if (!on) onSelect(i) },
                    enabled = s.enabled,
                    shapes = when {
                        at <= 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        at == shown.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    colors = toggles,
                    modifier = (if (fill) Modifier.weight(1f) else Modifier)
                        .height(40.dp)
                        .semantics { role = Role.RadioButton }
                        .testTag(s.tag),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                ) {
                    s.leading?.let { it(on); Spacer(Modifier.width(6.dp)) }
                    Text(s.label, style = PlTheme.typography.labelLarge, maxLines = 1)
                }
            }
            if (!s.enabled && s.disabledHint != null) {
                Row(if (fill) Modifier.weight(1f) else Modifier) {
                    TooltipBox(
                        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                        tooltip = { PlainTooltip { Text(s.disabledHint) } },
                        state = rememberTooltipState(),
                    ) { Row { button() } }
                }
            } else if (!fill) {
                AnimatedVisibility(
                    visible = s.visible,
                    enter = expandHorizontally(PlTheme.motion.defaultSpatialSpec()) + fadeIn(PlTheme.motion.defaultEffectsSpec()),
                    exit = shrinkHorizontally(PlTheme.motion.fastSpatialSpec()) + fadeOut(PlTheme.motion.fastEffectsSpec()),
                ) { Row { button() } }
            } else if (s.visible) button()
        }
    }
}

/**
 * The one filter chip (A21): a 32 dp Material 3 FilterChip. Selected: primaryContainer with a leading check (then
 * [leading], e.g. a crest); unselected: an outline on the surface with [leading] only.
 */
@Composable
fun PlFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
) {
    val colors = PlTheme.colors
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = PlTheme.typography.labelLarge, maxLines = 1) },
        leadingIcon = if (selected || leading != null) {
            {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (selected) PlIcon(R.drawable.ic_check, null, size = 18.dp, tint = colors.onPrimaryContainer)
                    leading?.invoke()
                }
            }
        } else null,
        modifier = modifier.height(32.dp),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = colors.surface,
            labelColor = colors.onSurfaceVariant,
            selectedContainerColor = colors.primaryContainer,
            selectedLabelColor = colors.onPrimaryContainer,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = colors.outlineVariant,
            selectedBorderColor = colors.primaryContainer,
        ),
    )
}
