package com.plbox.app.ui.club

import com.plbox.app.data.Fpl
import com.plbox.app.data.MatchCentre
import com.plbox.app.data.pl.PlApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** The Club page's FPL wiring: Squad watch rows and Squad badges, on the recorded 3 Dec FPL_BOOT (Spurs). */
class ClubAvailabilityTest {
    private val now = Instant.parse("2026-12-03T19:00:00Z")
    private val boot by lazy {
        Fpl.parseBoot(PlApi.json.decodeFromString<Fpl.BootDto>(javaClass.getResource("/ext/fpl/bootstrap-static_trimmed.json")!!.readText()), now)
    }

    @Test fun `no FPL means no block, never a false full squad`() {
        val a = ClubAvailability.of(null, "6", null, emptyList(), now)
        assertFalse(a.reached)
        assertTrue(a.rows.isEmpty())
    }

    @Test fun `Spurs rows are the injured first, then one booking from a ban`() {
        val a = ClubAvailability.of(boot, "6", null, emptyList(), now)
        assertTrue(a.reached)
        val names = a.rows.map { it.ref.name.display }
        assertTrue(names.containsAll(listOf("Sávio", "Tel", "Mudryk", "Odobert", "Xavi")))
        // Van de Ven: 4 yellows with the 1st match next (≤ 19th) is one booking from a ban, listed last.
        val last = a.rows.last()
        assertEquals("Van de Ven", last.ref.name.display)
        assertEquals(MatchCentre.NewsStatus.BanRisk, last.status)
        assertEquals("4 yellows", squadBadge(last))
    }

    @Test fun `badges are short and say when he is back`() {
        val a = ClubAvailability.of(boot, "6", null, emptyList(), now)
        assertEquals("Out · 6 Dec", squadBadge(a.byPlayer.getValue("511499")))
        assertEquals("Out", squadBadge(a.byPlayer.getValue("510281")))
    }
}
