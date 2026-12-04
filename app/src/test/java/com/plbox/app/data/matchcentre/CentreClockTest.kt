package com.plbox.app.data.matchcentre

import com.plbox.app.live.AlertFixtures
import com.plbox.app.model.Half
import com.plbox.app.model.MatchState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** The live clock moved on to the newest minute the page shows (live2: MATCH "70", a 71' substitution). */
class CentreClockTest {
    private fun live(clock: Int, half: Half) = AlertFixtures.match(state = MatchState.Live, clock = clock, half = half)

    @Test fun `parse reads both halves and added time`() {
        assertEquals(Half.Second to 71, CentreClock.parse("71'"))
        assertEquals(Half.First to 47, CentreClock.parse("45+2'"))
        assertEquals(Half.Second to 97, CentreClock.parse("90'+7'"))
        assertEquals(null, CentreClock.parse(" "))
    }

    @Test fun `a newer minute of the same half moves the clock on`() {
        val m = live(70, Half.Second)
        assertEquals("71'", CentreClock.bump(m, listOf(Half.Second to 71, Half.First to 21)).clockLabel)
        // live1: nothing newer than MATCH's 22'.
        val first = live(22, Half.First)
        assertSame(first, CentreClock.bump(first, listOf(Half.First to 21, Half.First to 22)))
    }

    @Test fun `first-half added time never moves the second half, nor a stopped match`() {
        val early = live(46, Half.Second)
        assertSame(early, CentreClock.bump(early, listOf(Half.First to 49)))
        val stopped = live(70, Half.Second).copy(suspended = true)
        assertSame(stopped, CentreClock.bump(stopped, listOf(Half.Second to 75)))
    }
}
