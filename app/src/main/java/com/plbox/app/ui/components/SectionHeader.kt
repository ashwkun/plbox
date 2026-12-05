package com.plbox.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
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
 * The one section header (design.md 4.4): titleLarge on the 16 dp margin, 48 dp tall, 32 dp above
 * ([top]) and 12 dp below. A header that leads somewhere carries a chevron right after its title and the whole
 * header is the button ("Table ›", "News ›"): the title names the destination, so there is never a second label.
 * No line under the title — context belongs in the section's own components. [subtitle] and [action] are ignored
 * (kept for call sites); [onAction] makes the header a link. Pass `top = 0.dp` only for the first section.
 */
@Suppress("UNUSED_PARAMETER")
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
    Box(modifier.fillMaxWidth().padding(top = top, bottom = Space.sectionBelow)) {
        Row(
            Modifier
                .padding(horizontal = Space.screen - 8.dp)
                .heightIn(min = Space.sectionHeaderHeight)
                .clip(RoundedCornerShape(50))
                .then(
                    if (onAction != null) Modifier.clickable(role = Role.Button, onClickLabel = "Open $title", onClick = onAction)
                    else Modifier,
                )
                .padding(start = 8.dp, end = if (onAction != null) 4.dp else 8.dp)
                .semantics { heading() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = PlTheme.typography.titleLarge, color = colors.onSurface, maxLines = 1)
            if (onAction != null) {
                Spacer(Modifier.width(2.dp))
                PlIcon(PlIcons.chevronRight, null, size = 24.dp, tint = colors.onSurfaceVariant)
            }
        }
    }
}
