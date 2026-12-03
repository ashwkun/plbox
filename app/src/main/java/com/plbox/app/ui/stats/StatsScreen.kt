package com.plbox.app.ui.stats

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import com.plbox.app.R
import com.plbox.app.ui.nav.AlertsAction
import com.plbox.app.ui.nav.OnReselect
import com.plbox.app.ui.nav.RootScaffold
import com.plbox.app.ui.nav.SearchAction
import com.plbox.app.ui.nav.StubBody
import com.plbox.app.ui.nav.Tab
import com.plbox.app.ui.nav.rootPadding

/**
 * The Stats tab (design.md 3.4), route `stats/{board?}`.
 *
 * Fixed signature (the shell calls it): [board] selects a board — a player sort key (`goals`, `goal_assists`,
 * `clean_sheets`, `yellow_cards`, `total_red_cards`) or `clubs:<key>` — or null for the default. Actions:
 * Search, then Alerts (right to left: Alerts is outermost). Owner: the Stats builder.
 */
@Composable
fun StatsScreen(board: String?) {
    val list = rememberLazyListState()
    OnReselect(Tab.Stats) { list.animateScrollToItem(0) }
    RootScaffold(title = "Stats", actions = { SearchAction(); AlertsAction() }) { padding ->
        StubBody(R.drawable.ic_leaderboard, "Player and club leaderboards land here next.", rootPadding(padding), list)
    }
}
