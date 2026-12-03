package com.plbox.app.ui.nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeepLinkTest {
    @Test fun tabs() {
        assertEquals(DeepLink.OpenTab(Tab.Today), DeepLink.parse("plbox://tab/today"))
        assertEquals(DeepLink.OpenTab(Tab.Matches), DeepLink.parse("plbox://tab/matches"))
        assertEquals(DeepLink.OpenTab(Tab.Table), DeepLink.parse("plbox://tab/table"))
        assertEquals(DeepLink.OpenTab(Tab.Stats), DeepLink.parse("plbox://tab/stats"))
        assertEquals(DeepLink.OpenTab(Tab.News), DeepLink.parse("plbox://tab/news"))
        assertEquals(DeepLink.OpenTab(Tab.Today), DeepLink.parse("plbox://today"))
        assertNull(DeepLink.parse("plbox://tab/fixtures"))
    }

    @Test fun details() {
        assertEquals(DeepLink.OpenMatch("2645324", null), DeepLink.parse("plbox://match/2645324"))
        assertEquals(DeepLink.OpenMatch("2645324", "lineups"), DeepLink.parse("plbox://match/2645324?section=lineups"))
        assertEquals(DeepLink.OpenClub("6", null), DeepLink.parse("plbox://club/6"))
        assertEquals(DeepLink.OpenClub("6", "squad"), DeepLink.parse("plbox://club/6?section=squad"))
        assertEquals(DeepLink.OpenPlayer("223340"), DeepLink.parse("plbox://player/223340"))
        assertEquals(DeepLink.OpenAlerts, DeepLink.parse("plbox://alerts"))
        assertEquals(DeepLink.OpenSearch, DeepLink.parse("plbox://search"))
        assertNull(DeepLink.parse("plbox://match"))
    }

    @Test fun arguments() {
        assertEquals(DeepLink.OpenTable(12), DeepLink.parse("plbox://table?after=12"))
        assertEquals(DeepLink.OpenTab(Tab.Table), DeepLink.parse("plbox://table"))
        assertEquals(DeepLink.OpenMatches(13), DeepLink.parse("plbox://matches/13"))
        assertEquals(DeepLink.OpenStats("assists"), DeepLink.parse("plbox://stats/assists"))
    }

    @Test fun debugAndJunk() {
        assertEquals(DeepLink.Debug("follow", "6"), DeepLink.parse("plbox://debug/follow/6"))
        assertEquals(DeepLink.Debug("testgoal", null), DeepLink.parse("plbox://debug/testgoal"))
        assertEquals(DeepLink.Debug("replay", "pre"), DeepLink.parse("plbox://debug/replay/pre"))
        assertNull(DeepLink.parse("https://www.premierleague.com/match/1"))
        assertNull(DeepLink.parse(""))
        assertNull(DeepLink.parse("plbox://nowhere"))
    }
}
