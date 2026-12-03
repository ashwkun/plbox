package com.plbox.app.ui.match

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.plbox.app.R
import com.plbox.app.data.Derive
import com.plbox.app.model.MatchDetail
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.ScoreLineRow
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape

/**
 * Preview section (design.md 3.8 "Preview", PREVIEW). Foundation stub: previous meetings (this match excluded)
 * as [ScoreLineRow]s. Owner: the Match builder.
 */
@Composable
fun MatchPreviewSection(detail: MatchDetail?, contentPadding: PaddingValues) {
    SectionList(contentPadding) {
        if (detail == null) {
            sectionSkeleton(listOf(64, 64, 64))
            return@SectionList
        }
        val meetings = Derive.previousMeetings(detail.preview, detail.match.id)
        if (meetings.isEmpty()) {
            item { EmptyState(R.drawable.ic_history, "These clubs haven't met in the Premier League before.") }
            return@SectionList
        }
        item { SectionHeader("Previous meetings", top = Space.s) }
        items(meetings.size, key = { meetings[it].id }) { i ->
            ScoreLineRow(
                meetings[i],
                shape = groupShape(i, meetings.size),
                shared = false,
                modifier = Modifier.padding(horizontal = Space.screen).padding(bottom = Space.groupGap),
            )
        }
    }
}
