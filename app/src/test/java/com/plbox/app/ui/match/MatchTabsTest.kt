package com.plbox.app.ui.match

import org.junit.Assert.assertEquals
import org.junit.Test

/** [MatchTabs.merge]'s "new" tabs (content.md 4.2): what a merge brought in, marked until first opened. */
class MatchTabsTest {
    @Test fun `a merge names the tabs it brought in`() {
        val pre = listOf("preview", "lineups", "table")
        // The first merge brings nothing "new".
        assertEquals(emptySet<String>(), MatchTabs.merge(null, pre).added)
        val kickOff = MatchTabs.merge(pre, listOf("live", "lineups", "commentary", "table"), previous = pre)
        assertEquals(listOf("live", "preview", "lineups", "table", "commentary"), kickOff.order)
        assertEquals(setOf("live", "commentary"), kickOff.added)
        // The same wanted list again: nothing new.
        assertEquals(emptySet<String>(), MatchTabs.merge(kickOff.order, listOf("live", "lineups", "commentary", "table"), listOf("live", "lineups", "commentary", "table")).added)
        // Full time: Summary takes Live's slot and is the new default.
        val ft = MatchTabs.merge(kickOff.order, listOf("summary", "lineups", "commentary", "table"), listOf("live", "lineups", "commentary", "table"))
        assertEquals(setOf("summary"), ft.added)
    }
}
