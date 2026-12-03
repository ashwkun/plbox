package com.plbox.app.ui.match

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.plbox.app.R
import com.plbox.app.model.MatchDetail
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape

/**
 * Commentary section (design.md 3.8 "Commentary", COMMENTARY). Foundation stub: entries newest first with the
 * feed's time in a 52 dp column. The builder derives minutes with `Derive.commentaryMinute` and adds paging and
 * the "N new" pill. Owner: the Match builder.
 */
@Composable
fun MatchCommentarySection(detail: MatchDetail?, contentPadding: PaddingValues) {
    val colors = PlTheme.colors
    SectionList(contentPadding) {
        if (detail == null) {
            sectionSkeleton(listOf(52, 52, 52, 52))
            return@SectionList
        }
        val entries = detail.commentary
        if (entries.isEmpty()) {
            item { EmptyState(R.drawable.ic_chat, "Commentary starts at kick-off.") }
            return@SectionList
        }
        items(entries.size) { i ->
            val c = entries[i]
            Row(
                Modifier
                    .padding(horizontal = Space.screen, vertical = 1.dp)
                    .fillMaxWidth()
                    .clip(groupShape(i, entries.size))
                    .background(colors.card)
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(c.time.orEmpty(), style = PlType.scoreXS, color = colors.caption, modifier = Modifier.width(52.dp))
                Text(c.text, style = PlTheme.typography.bodyMedium, color = colors.onSurface, modifier = Modifier.weight(1f))
            }
        }
    }
}
