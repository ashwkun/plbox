package com.plbox.app.ui.nav

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.theme.Space

/**
 * Body of a screen or section stub: one EmptyState saying what will live here. Screen builders replace it.
 * Scrollable, so the detail header still collapses over it.
 */
@Composable
fun StubBody(icon: Int, text: String, contentPadding: PaddingValues, state: LazyListState = rememberLazyListState()) {
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = contentPadding) {
        item { EmptyState(icon, text, Modifier.fillParentMaxHeight(0.6f)) }
    }
}

/** Root-screen padding: the top bar's padding plus the bottom bar and the list end gap. */
@Composable
fun rootPadding(scaffold: PaddingValues): PaddingValues =
    PaddingValues(top = scaffold.calculateTopPadding(), bottom = LocalBottomBarPadding.current + Space.listEnd)
