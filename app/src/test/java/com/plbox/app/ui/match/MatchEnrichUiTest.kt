package com.plbox.app.ui.match

import com.plbox.app.data.ext.PlayerRating
import com.plbox.app.data.ext.Ratings
import com.plbox.app.data.ext.SOURCE_365
import com.plbox.app.data.ext.TvListing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Match centre's E1/E2 layout rules that don't need a device. */
class MatchEnrichUiTest {
    @Test fun `rated pitch gives every line and the goalkeeper the chip's room`() {
        val (plain, plainHalf) = lineDepths(listOf(false, false, false, false))
        val (rated, ratedHalf) = lineDepths(listOf(false, false, false, false), extra = 14f)
        // Goalkeeper 14 dp further in, each of the three gaps 14 dp wider: 4 × 14 on the half.
        assertEquals(plain[0] + 14f, rated[0], 0f)
        assertEquals(plain[3] + 4 * 14f, rated[3], 0f)
        assertEquals(plainHalf + 4 * 14f, ratedHalf, 0f)
    }

    @Test fun `Top rated needs a rated player on either side`() {
        fun r(home: Boolean, rating: Double?) = PlayerRating(home, 1, "1", "A", rating, true, null, false, null)
        assertTrue(Ratings(final = true, players = listOf(r(true, 7.0)), source = SOURCE_365).hasTopRated())
        assertFalse(Ratings(final = true, players = listOf(r(true, null)), source = SOURCE_365).hasTopRated())
    }

    @Test fun `Preview TV row reads as one line for accessibility`() {
        assertEquals("On Sky Sports Main Event · also Sky Sports Premier League", TvListing("Sky Sports Main Event", "Sky Sports Premier League", "Sky Sports").line)
        assertEquals("On TNT Sports 1", TvListing("TNT Sports 1", null, "TNT Sports").line)
    }
}
