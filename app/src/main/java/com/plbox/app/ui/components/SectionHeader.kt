package com.plbox.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Space

/**
 * The one section header (design.md 4.4): 48 dp, titleLarge, an optional bodySmall [subtitle], and an optional
 * trailing primary TextButton with a chevron. It carries the section rhythm itself — [top] 32 dp above and 12 dp
 * below — and the 16 dp screen margin, so every header looks identical. Pass `top = 0.dp` only for the first
 * section under a top bar.
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    top: Dp = Space.sectionAbove,
) {
    val colors = PlTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .padding(top = top, bottom = Space.sectionBelow, start = Space.screen, end = if (action != null) Space.xs else Space.screen)
            .heightIn(min = Space.sectionHeaderHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        Column(Modifier.weight(1f).semantics { heading() }) {
            Text(title, style = PlTheme.typography.titleLarge, color = colors.onSurface)
            if (subtitle != null) Text(subtitle, style = PlTheme.typography.bodySmall, color = colors.caption)
        }
        if (action != null && onAction != null) {
            TextButton(onClick = onAction, contentPadding = PaddingValues(start = 12.dp, end = 4.dp), modifier = Modifier.heightIn(min = 48.dp)) {
                Text(action, style = PlTheme.typography.labelLarge, color = colors.primary)
                PlIcon(PlIcons.chevronRight, null, size = 20.dp, tint = colors.primary)
            }
        }
    }
}
