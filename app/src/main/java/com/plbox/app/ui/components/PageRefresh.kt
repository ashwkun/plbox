package com.plbox.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Pull to refresh for a detail page (Match, Club, Player): the app's one pull to refresh ([PlPullToRefresh], the
 * M3 Expressive loading indicator), shown under the status bar and the header's top row, over a page whose sections
 * scroll inside [content]. [onRefresh] reloads the page's feeds with force (FeedViewModel.refresh); [refreshing]
 * while any of them is in flight.
 */
@Composable
fun PageRefreshBox(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    PlPullToRefresh(refreshing, onRefresh, modifier, topInset = statusTop + 64.dp) {
        Box(Modifier.fillMaxSize(), content = content)
    }
}
