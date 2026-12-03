package com.plbox.app.ui.matches

import androidx.compose.runtime.Composable
import com.plbox.app.R
import com.plbox.app.ui.Format
import com.plbox.app.ui.nav.AlertsAction
import com.plbox.app.ui.nav.LocalShellData
import com.plbox.app.ui.nav.OnReselect
import com.plbox.app.ui.nav.RootScaffold
import com.plbox.app.ui.nav.rememberRootScroll
import com.plbox.app.ui.nav.StubBody
import com.plbox.app.ui.nav.Tab
import com.plbox.app.ui.nav.rootPadding

/**
 * The Matches tab (design.md 3.2), route `matches/{mw?}`.
 *
 * Fixed signature (the shell calls it): [matchweek] is the matchweek to open on, or null for the current one
 * (`LocalShellData.current.value?.matchweek`). Reselect (`OnReselect(Tab.Matches)`) scrolls to the top, then
 * returns to the current matchweek. Owner: the Matches builder.
 */
@Composable
fun MatchesScreen(matchweek: Int?) {
    val scroll = rememberRootScroll()
    OnReselect(Tab.Matches) { scroll.toTop() }
    val current = LocalShellData.current.value?.matchweek
    RootScaffold(
        scroll = scroll,
        title = "Matches",
        subtitle = (matchweek ?: current)?.let(Format::matchweek),
        actions = { AlertsAction() },
    ) { padding ->
        StubBody(R.drawable.ic_sports_soccer, "Every matchweek, with a scrubber, lands here next.", rootPadding(padding), scroll.list)
    }
}
