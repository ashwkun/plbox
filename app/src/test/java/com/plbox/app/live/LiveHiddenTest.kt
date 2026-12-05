package com.plbox.app.live

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A swiped-away Live Update stays away until something happens; Unpin until the match is opened (content.md 6.5). */
class LiveHiddenTest {
    private val kickedOff = MatchAlertState(flags = setOf("ko"))

    @Test fun `a swipe hides the live score until the next goal, red card or half-time`() {
        val swiped = kickedOff.copy(liveHiddenUntil = kickedOff.liveMark)
        assertTrue(swiped.liveHidden)
        assertFalse(swiped.copy(goals = listOf(GoalRecord(1, "1", 1, 0, second = false, minute = 23))).liveHidden)
        assertFalse(swiped.copy(reds = listOf(RedRecord(home = true, count = 1, clubId = "1", second = false, minute = 30))).liveHidden)
        assertFalse(swiped.copy(flags = swiped.flags + "ht").liveHidden)
    }

    @Test fun `a swipe before kick-off lasts until kick-off`() {
        val pre = MatchAlertState()
        val swiped = pre.copy(liveHiddenUntil = pre.liveMark)
        assertTrue(swiped.liveHidden)
        assertFalse(swiped.copy(flags = setOf("ko")).liveHidden)
    }

    @Test fun `unpin lasts until the match is opened`() {
        val unpinned = kickedOff.copy(liveHiddenUntil = Int.MAX_VALUE)
        assertTrue(unpinned.copy(flags = setOf("ko", "ht")).liveHidden)
        assertFalse(unpinned.copy(liveHiddenUntil = null).liveHidden)
    }
}
