package com.plbox.app.ui.table

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import com.plbox.app.R
import com.plbox.app.ui.nav.AlertsAction
import com.plbox.app.ui.nav.OnReselect
import com.plbox.app.ui.nav.RootScaffold
import com.plbox.app.ui.nav.StubBody
import com.plbox.app.ui.nav.Tab
import com.plbox.app.ui.nav.rootPadding

/**
 * The Table tab (design.md 3.3), route `table?after={mw}`.
 *
 * Fixed signature (the shell calls it): [after] opens the time machine on the table as it stood after that
 * matchweek (`League.standingsAfter`), null for the live table. Owner: the Table builder.
 */
@Composable
fun TableScreen(after: Int?) {
    val list = rememberLazyListState()
    OnReselect(Tab.Table) { list.animateScrollToItem(0) }
    RootScaffold(title = "Table", subtitle = after?.let { "After matchweek $it" }, actions = { AlertsAction() }) { padding ->
        StubBody(R.drawable.ic_format_list_numbered, "The live table and its time machine land here next.", rootPadding(padding), list)
    }
}
