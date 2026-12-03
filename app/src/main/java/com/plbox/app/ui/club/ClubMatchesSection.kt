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
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape

/**
 * Club Matches section (design.md 3.6 "Matches section"). Foundation stub: the season's fixtures as
 * ScoreLineRows (not shared elements: the overview may show the same match). Owner: the Club builder.
 */
@Composable
fun ClubMatchesSection(data: ClubData?, contentPadding: PaddingValues) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = Space.l, bottom = contentPadding.calculateBottomPadding())) {
        if (data == null) {
            item { Skeleton(Modifier.padding(Space.screen).fillMaxSize()) }
            return@LazyColumn
        }
        val fixtures = data.profile.fixtures.sortedBy { it.kickoff }
        if (fixtures.isEmpty()) item { EmptyState(R.drawable.ic_sports_soccer, "Fixtures land here once they are published.") }
        items(fixtures.size, key = { fixtures[it].id }) { i ->
            ScoreLineRow(
                fixtures[i],
                shape = groupShape(i, fixtures.size),
                shared = false,
                modifier = Modifier.padding(horizontal = Space.screen).padding(bottom = Space.groupGap),
            )
        }
    }
}
