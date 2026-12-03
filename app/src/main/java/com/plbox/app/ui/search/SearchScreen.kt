package com.plbox.app.ui.search

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.plbox.app.R
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.StubBody
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Space

/**
 * Search (design.md 3.5), route `search`: clubs and the 20 squads (SQUAD × 20, D14). A standard top bar with a
 * back button tagged `back`.
 *
 * Fixed signature (the shell calls it): no arguments. Owner: the Search builder.
 */
@Composable
fun SearchScreen() {
    val nav = LocalNavigator.current
    val colors = PlTheme.colors
    Scaffold(
        containerColor = colors.surface,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("Search") },
                navigationIcon = {
                    IconButton(onClick = nav::back, modifier = Modifier.testTag("back")) { PlIcon(PlIcons.back, "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surface),
            )
        },
    ) { padding ->
        StubBody(R.drawable.ic_search, "Search clubs and players here next.", PaddingValues(top = padding.calculateTopPadding(), bottom = Space.listEnd))
    }
}
