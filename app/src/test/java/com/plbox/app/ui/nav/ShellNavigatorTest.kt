package com.plbox.app.ui.nav

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** ShellNavigator's stack rules on a real NavHost with the shell's routes (stub destinations). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShellNavigatorTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var nav: NavHostController
    private lateinit var navigator: ShellNavigator
    private val reselect = ReselectSignal()
    private var exited = false

    @Before fun setUp() {
        compose.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = TodayRoute) {
                composable<TodayRoute> { Text("today") }
                composable<MatchesRoute> { Text("matches") }
                composable<TableRoute> { Text("table") }
                composable<StatsRoute> { Text("stats") }
                composable<NewsRoute> { Text("news") }
                composable<MatchRoute> { Text("match") }
                composable<ClubRoute> { Text("club") }
                composable<PlayerRoute> { Text("player") }
                composable<AlertsRoute> { Text("alerts") }
                composable<SearchRoute> { Text("search") }
                composable<GalleryRoute> { Text("gallery") }
            }
        }
        compose.runOnIdle { navigator = ShellNavigator(nav, reselect) { exited = true } }
    }

    private fun act(block: ShellNavigator.() -> Unit) {
        compose.runOnIdle { navigator.block() }
        compose.waitForIdle()
    }

    /** The back stack as short labels: "today", "match:m1", "table:10", … */
    private fun stack(): List<String> = compose.runOnIdle {
        nav.currentBackStack.value.mapNotNull { e ->
            val d = e.destination
            when {
                d.tab() == Tab.Table -> "table" + (e.toRoute<TableRoute>().after?.let { ":$it" } ?: "")
                d.tab() == Tab.Matches -> "matches" + (e.toRoute<MatchesRoute>().mw?.let { ":$it" } ?: "")
                d.tab() != null -> d.tab()!!.key
                d.hasRoute<MatchRoute>() -> "match:" + e.toRoute<MatchRoute>().id
                d.hasRoute<ClubRoute>() -> "club:" + e.toRoute<ClubRoute>().teamId
                d.hasRoute<PlayerRoute>() -> "player:" + e.toRoute<PlayerRoute>().playerId
                d.hasRoute<AlertsRoute>() -> "alerts"
                else -> null // the graph itself
            }
        }
    }

    @Test fun `details push onto the current tab and reopening one pops back to it`() {
        act { openMatch("m1", from = "today-week") }
        act { openClub("6") }
        act { openPlayer("p1", hint = PlayerHint("6", 10, "Son")) }
        assertEquals(listOf("today", "match:m1", "club:6", "player:p1"), stack())
        // The match is already on the stack: go back to it rather than push a copy.
        act { openMatch("m1") }
        assertEquals(listOf("today", "match:m1"), stack())
    }

    @Test fun `the owner tab pops to its root`() {
        act { openMatch("m1") }
        act { openClub("6") }
        assertEquals(Tab.Today, navigator.ownerTab())
        act { openTab(Tab.Today) }
        assertEquals(listOf("today"), stack())
        assertEquals(0, reselect.count(Tab.Today))
    }

    @Test fun `reselecting a tab at its root bumps the signal`() {
        act { openTab(Tab.Today) }
        act { openTab(Tab.Today) }
        assertEquals(2, reselect.count(Tab.Today))
        assertEquals(listOf("today"), stack())
    }

    @Test fun `tabs keep their own stacks`() {
        act { openMatch("m1") }
        act { openTab(Tab.Matches) }
        assertEquals(listOf("today", "matches"), stack())
        act { openClub("6") }
        act { openTab(Tab.Today) }
        assertEquals(listOf("today", "match:m1"), stack())
        act { openTab(Tab.Matches) }
        assertEquals(listOf("today", "matches", "club:6"), stack())
        assertEquals(Tab.Matches, navigator.ownerTab())
    }

    @Test fun `openTable with a matchweek from a Table detail replaces the root`() {
        act { openTable(10) }
        assertEquals(listOf("today", "table:10"), stack())
        act { openClub("6") }
        act { openTable(12) }
        assertEquals(listOf("today", "table:12"), stack())
        // From another tab, the time machine opens on the Table tab.
        act { openTab(Tab.Stats) }
        act { openTable(8) }
        assertEquals(listOf("today", "table:8"), stack())
    }

    @Test fun `openMatches with a matchweek from the Matches root replaces it`() {
        act { openTab(Tab.Matches) }
        act { openMatches(13) }
        assertEquals(listOf("today", "matches:13"), stack())
        act { openMatch("m1") }
        act { openTab(Tab.Matches) }
        assertEquals(listOf("today", "matches:13"), stack())
    }

    @Test fun `back pops and exits at the start`() {
        act { openAlerts() }
        act { back() }
        assertEquals(listOf("today"), stack())
        assertFalse(exited)
        act { back() }
        assertTrue(exited)
    }

    @Test fun `a notification opens the match on a fresh Today stack`() {
        act { openTab(Tab.News) }
        act { openClub("6") }
        act { open(DeepLink.OpenMatch("m9", null), synthetic = true) }
        assertEquals(listOf("today", "match:m9"), stack())
    }
}
