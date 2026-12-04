package com.plbox.app.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

/** Breakdown percentages round, never truncate. */
class PlayerPercentTest {
    @Test fun `27 of 37 reads 73 percent`() {
        assertEquals("73%", percent(27, 37))
        assertEquals("50%", percent(1, 2))
        assertEquals("100%", percent(37, 37))
    }
}
