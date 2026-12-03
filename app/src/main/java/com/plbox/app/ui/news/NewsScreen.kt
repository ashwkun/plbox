package com.plbox.app.ui.news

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
 * The News tab (design.md 3.9), route `news`. Stories open in the Story sheet (D7), not a route.
 *
 * Fixed signature (the shell calls it): no arguments. Owner: the News builder.
 */
@Composable
fun NewsScreen() {
    val list = rememberLazyListState()
    OnReselect(Tab.News) { list.animateScrollToItem(0) }
    RootScaffold(title = "News", actions = { AlertsAction() }) { padding ->
        StubBody(R.drawable.ic_newspaper, "Stories and videos land here next.", rootPadding(padding), list)
    }
}
