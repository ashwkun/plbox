package com.plbox.app.ui.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Pull to refresh for every root list (A27): a [PullToRefreshBox] with the Expressive
 * [PullToRefreshDefaults.LoadingIndicator], [topInset] below the top of the box (under the app bar when the list
 * draws behind it). Bind [onRefresh] to the screen view-model's `refresh()` (a forced fetch of its feeds) and
 * [refreshing] to their `refreshing` flags.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlPullToRefresh(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val pull = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        state = pull,
        modifier = modifier.fillMaxSize().testTag("pull-to-refresh"),
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = pull,
                isRefreshing = refreshing,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = topInset),
            )
        },
    ) {
        // The root top bar sits closest to the list, so it re-expands before the pull starts (see RootScaffold).
        val bar = com.plbox.app.ui.nav.LocalRootBarScroll.current
        if (bar == null) {
            content()
        } else {
            CompositionLocalProvider(com.plbox.app.ui.nav.LocalRootBarScroll provides null) {
                Box(Modifier.fillMaxSize().nestedScroll(bar), content = content)
            }
        }
    }
}
