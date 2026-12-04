package com.plbox.app.data

import com.plbox.app.data.pl.PlApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** FPL_BOOT and FPL_FIX parsing on the recorded 3 Dec 2026 responses (sources.md 1a). */
class FplTest {
    private inline fun <reified T> load(name: String): T =
        PlApi.json.decodeFromString(javaClass.getResource("/ext/fpl/$name")!!.readText())

    private val now = Instant.parse("2026-12-03T19:00:00Z")
    private val boot by lazy { Fpl.parseBoot(load<Fpl.BootDto>("bootstrap-static_trimmed.json"), now) }

    @Test fun `players are keyed by PL ids (element code, team code)`() {
        val muniz = boot["244042"]
        assertNotNull(muniz)
        assertEquals("54", muniz!!.clubId)
        assertEquals("Muniz", muniz.name.display)
        assertEquals(13, boot.currentEvent)
        assertTrue(12 in boot.checkedEvents)
        assertFalse(13 in boot.checkedEvents)
    }

    @Test fun `status filter keeps injuries and drops transfers and loans`() {
        val savio = boot["510281"]!!
        assertEquals(Fpl.Status.Injured, savio.status)
        assertTrue(savio.flagged)
        val mcNally = boot["505079"]!! // "Has joined York City on loan for the rest of the season"
        assertFalse(mcNally.flagged)
        assertTrue(mcNally.departed)
        assertTrue(boot["547686"]!!.departed) // De Fougerolles, lower-case "has joined … on loan"
        assertTrue(Fpl.isTransfer("Has joined Leeds permanently"))
        assertFalse(Fpl.isTransfer("Not included in squad."))
    }

    @Test fun `penalty takers are penalties_order 1`() {
        assertEquals("154566", boot.penaltyTaker("6")?.plId) // Solanke
        assertEquals("244042", boot.penaltyTaker("54")?.plId) // Muniz
    }

    @Test fun `news lines parse into reason, chance and dates`() {
        val added = Instant.parse("2026-11-07T18:30:09Z")
        val tel = Fpl.parseNews("Ankle injury - Expected back 6 Dec", added, now)
        assertEquals("Ankle", tel.reason)
        assertEquals(LocalDate.of(2026, 12, 6), tel.back)
        assertFalse(tel.unknownReturn)

        val savio = Fpl.parseNews("Hamstring injury - Unknown return date", added, now)
        assertEquals("Hamstring", savio.reason)
        assertTrue(savio.unknownReturn)

        val doubt = Fpl.parseNews("Unspecified injury - 75% chance of playing", added, now)
        assertEquals("Injury", doubt.reason)
        assertEquals(75, doubt.chance)

        val ban = Fpl.parseNews("Suspended until 14 Dec", Instant.parse("2026-12-02T21:30:06Z"), now)
        assertNull(ban.reason)
        assertEquals(LocalDate.of(2026, 12, 14), ban.suspendedUntil)

        // No year in the feed: the next 16 Jan after the news was added.
        val bobb = Fpl.parseNews("Groin injury - Expected back 16 Jan", Instant.parse("2026-11-28T23:00:06Z"), now)
        assertEquals(LocalDate.of(2027, 1, 16), bobb.back)

        assertEquals("Not included in squad", Fpl.parseNews("Not included in squad.", added, now).reason)
    }

    @Test fun `bonus for the match maps FPL elements back to PL players`() {
        val fixtures = load<List<Fpl.FixtureDto>>("fixtures_event13_fulltime-provisional_20261203T2158Z.json")
        val bonus = Fpl.bonusOf(fixtures, "2645324", boot)!!
        assertEquals(3, bonus.byPlayer["244042"]) // Muniz
        assertEquals(2, bonus.byPlayer["169528"]) // Robinson
        assertEquals(1, bonus.byPlayer["463210"]) // Charles
        assertEquals(1, bonus.byPlayer["570526"]) // Bergvall
        assertEquals(24, bonus.bps["570526"])
        // Provisional: gameweek 13 is current, not data-checked, and the fixture isn't finished.
        assertFalse(bonus.final)
        assertNull(Fpl.bonusOf(fixtures, "1", boot))
    }
}
