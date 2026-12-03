package com.plbox.app.ui.club

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.plbox.app.R
import com.plbox.app.ui.ClubData
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.ScoreLineRow
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.theme.Space

/**
 * Club Overview section (design.md 3.6 "Overview"). [data] is null while it loads. Foundation stub: the next
 * match. Owner: the Club builder.
 */
@Composable
fun ClubOverviewSection(data: ClubData?, contentPadding: PaddingValues) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = Space.s, bottom = contentPadding.calculateBottomPadding())) {
        if (data == null) {
            item { Skeleton(Modifier.padding(Space.screen).fillMaxSize()) }
            return@LazyColumn
        }
        val next = data.profile.fixtures.filter { it.isUpcoming || it.isLive }.minByOrNull { it.kickoff }
        if (next != null) {
            item { SectionHeader(if (next.isLive) "Live now" else "Next match", top = Space.s) }
            item { ScoreLineRow(next, Modifier.padding(horizontal = Space.screen), shape = com.plbox.app.ui.theme.groupShape(0, 1), sharedFrom = "club-next") }
        } else {
            item { EmptyState(R.drawable.ic_dashboard, "The overview lands here next.") }
        }
    }
}
