package com.plbox.app.ui.match

import com.plbox.app.data.matchcentre.CentreFixtures
import com.plbox.app.data.matchcentre.CommentaryLine
import com.plbox.app.model.Half
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Match centre's pure UI rules: marker lanes, the minute axis, the never-yank tab merge and the Key filter. */
class MatchUiLogicTest {

    @Test fun `markers take the second lane on a collision and merge on the third`() {
        val placed = placeMarkers(listOf("a" to 10f, "b" to 20f, "c" to 25f, "d" to 80f), minGap = 22f)
        assertEquals(listOf("a", "b", "d"), placed.map { it.item })
        assertEquals(listOf(0, 1, 0), placed.map { it.lane })
        // "c" collides with both lanes: it merges into the nearer marker ("b", lane 1).
        assertEquals(listOf(1, 2, 1), placed.map { it.count })
        assertTrue(placeMarkers(emptyList<Pair<String, Float>>(), 22f).isEmpty())
        val apart = placeMarkers(listOf(1 to 0f, 2 to 30f, 3 to 60f), 22f)
        assertTrue(apart.all { it.lane == 0 && it.count == 1 })
    }

    @Test fun `the minute axis sizes each half by its real length`() {
        val axis = MinuteAxis(first = 48, second = 50, firstOnly = false, width = 1000f, gap = 20f)
        val slot = 980f / 98
        assertEquals(slot, axis.slot, 0.001f)
        assertEquals(48 * slot, axis.firstEnd, 0.001f)
        assertEquals(axis.firstEnd + 20f, axis.secondStartX, 0.001f)
        assertEquals(1000f, axis.end, 0.01f)
        assertEquals(0.5f * slot, axis.x(Half.First, 1), 0.001f)
        // Second-half minutes count from 46; out-of-range minutes clamp into their half.
        assertEquals(axis.secondStartX + 0.5f * slot, axis.x(Half.Second, 46), 0.001f)
        assertEquals(axis.x(Half.First, 48), axis.x(Half.First, 60), 0.001f)
        assertTrue(axis.x(Half.First, 48) < axis.x(Half.Second, 46))
        val ht = MinuteAxis(first = 47, second = 45, firstOnly = true, width = 470f, gap = 20f)
        assertEquals(10f, ht.slot, 0.001f)
        assertEquals(470f, ht.end, 0.001f)
    }

    @Test fun `tabs never yank`() {
        val pre = listOf("preview", "lineups")
        assertEquals(pre, MatchTabs.merge(null, pre).order)
        // Kick-off: Live goes first, nothing shown disappears while there is room, new tabs are appended.
        val live = MatchTabs.merge(pre, listOf("live", "lineups", "commentary")).order
        assertEquals(listOf("live", "preview", "lineups", "commentary"), live)
        // Stats switch on mid-match: appended, never inserted; Preview, no longer wanted, makes room (four at most).
        val stats = MatchTabs.merge(live, listOf("live", "stats", "lineups", "commentary")).order
        assertEquals(listOf("live", "lineups", "commentary", "stats"), stats)
        // Full time: Summary takes Live's slot.
        val ft = MatchTabs.merge(stats, listOf("summary", "stats", "lineups", "commentary")).order
        assertEquals(listOf("summary", "lineups", "commentary", "stats"), ft)
        // Opened at full time: the state's own order.
        assertEquals(listOf("summary", "stats"), MatchTabs.merge(emptyList(), listOf("summary", "stats")).order)
        // Summary when Live was never shown goes first.
        assertEquals(listOf("summary", "preview"), MatchTabs.merge(listOf("preview"), listOf("summary")).order)
    }

    @Test fun `the Key filter keeps what matters and the page hides the line-up note`() {
        val lines = CentreFixtures.commentaryFt
        fun of(type: String) = lines.first { it.type == type }
        listOf("goal", "yellow card", "substitution", "attempt saved", "added time", "start", "end 1", "end 2", "end 14").forEach {
            assertTrue(it, CommentaryKinds.isKey(of(it)))
        }
        listOf("free kick won", "free kick lost", "corner", "offside", "miss", "attempt blocked").forEach {
            assertFalse(it, CommentaryKinds.isKey(of(it)))
        }
        assertTrue(CommentaryKinds.isKey(CommentaryLine("free kick won", "60'", "VAR Decision: No penalty.", null)))
        assertEquals(2, lines.count(CommentaryKinds::isGoal))
        assertTrue(CommentaryKinds.isPeriod(of("end 14")))
        assertFalse(CommentaryKinds.shown(of("lineup")))
        assertTrue(lines.filterNot { it.type == "lineup" }.all(CommentaryKinds::shown))
    }
}
