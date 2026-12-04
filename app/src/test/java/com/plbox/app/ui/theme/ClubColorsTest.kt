package com.plbox.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.plbox.app.model.Clubs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClubColorsTest {
    private fun club(abbr: String) = Clubs.current.single { it.abbr == abbr }
    private fun hex(c: Color) = "#%06X".format(c.toArgb() and 0xFFFFFF)

    private val lightCard = LightPlColors.card
    private val darkCard = DarkPlColors.card

    @Test fun `delta E matches the spec's measurements`() {
        fun de(a: String, b: String) = ClubColors.deltaE76(Color(club(a).palette.field), Color(club(b).palette.field))
        assertEquals(23.0, de("ARS", "LIV"), 0.2)
        assertEquals(19.5, de("CHE", "EVE"), 0.2)
        assertEquals(1.7, de("CRY", "LEE"), 0.2)
        assertEquals(7.9, de("EVE", "IPS"), 0.2)
        assertEquals(17.3, de("TOT", "LEE"), 0.2)
        assertEquals(12.4, de("BHA", "CHE"), 0.2)
    }

    @Test fun `clash rule darkens the away side by 45 percent`() {
        // Liverpool v Man Utd: Man Utd away becomes #78170F (white text 10.9:1).
        val (home, away) = ClubColors.panels(club("LIV").palette, club("MUN").palette)
        assertEquals("#C8102E", hex(home))
        assertEquals("#78170F", hex(away))
        assertEquals(10.9, ClubColors.contrast(Color.White, away), 0.1)
    }

    @Test fun `clash rule lightens an almost black away side`() {
        // Fulham v Newcastle: Newcastle away becomes #4C4C4C, ΔE 25.5.
        val (home, away) = ClubColors.panels(club("FUL").palette, club("NEW").palette)
        assertEquals("#4C4C4C", hex(away))
        assertEquals(25.5, ClubColors.deltaE76(home, away), 0.2)
    }

    @Test fun `no clash leaves both fields alone`() {
        val (home, away) = ClubColors.panels(club("ARS").palette, club("CHE").palette)
        assertEquals("#DB0007", hex(home))
        assertEquals("#034694", hex(away))
    }

    @Test fun `every pairing of the 20 clubs is at least 25 apart after the rule`() {
        for (h in Clubs.current) for (a in Clubs.current) {
            if (h.id == a.id) continue
            val (hp, ap) = ClubColors.panels(h.palette, a.palette)
            assertTrue("${h.abbr} v ${a.abbr}: ${hex(hp)} ${hex(ap)}", ClubColors.deltaE76(hp, ap) >= 25.0)
            // Text stays legible on the resolved away panel.
            assertTrue("${a.abbr} away text", ClubColors.contrast(ClubColors.onPanel(a.palette, ap), ap) >= 4.5)
        }
    }

    @Test fun `data colour reaches 3 to 1 on light cards`() {
        for (abbr in listOf("COV", "HUL", "MCI")) {
            val p = club(abbr).palette
            assertTrue("$abbr starts below 3:1", ClubColors.contrast(Color(p.primary), lightCard) < 3.0)
            val c = ClubColors.dataColor(p, lightCard, dark = false)
            assertTrue("$abbr ${hex(c)}", ClubColors.contrast(c, lightCard) >= 3.0)
            // Darkened, not replaced: the hue family survives.
            assertTrue(ClubColors.lab(c)[0] < ClubColors.lab(Color(p.primary))[0])
        }
        // Arsenal already passes and is untouched.
        assertEquals("#DB0007", hex(ClubColors.dataColor(club("ARS").palette, lightCard, dark = false)))
    }

    @Test fun `data colour lightens dark kits on dark cards`() {
        val expected = mapOf("AVL" to 1.3, "CHE" to 1.8, "CRY" to 1.8, "EVE" to 1.5, "IPS" to 1.9, "LEE" to 1.7, "TOT" to 1.1, "FUL" to 1.1, "NEW" to 1.1)
        for ((abbr, before) in expected) {
            val p = club(abbr).palette
            val startColour = if (abbr in setOf("TOT", "LEE", "FUL")) Color(p.field) else Color(p.primary)
            assertEquals("$abbr before", before, ClubColors.contrast(startColour, darkCard), 0.06)
            val c = ClubColors.dataColor(p, darkCard, dark = true)
            assertTrue("$abbr ${hex(c)}", ClubColors.contrast(c, darkCard) >= 3.0)
        }
    }

    @Test fun `data pair falls back to the ring then onSurfaceVariant`() {
        val fallback = LightPlColors.onSurfaceVariant
        // Arsenal v Liverpool: both reds are within 25, Liverpool's ring (yellow, darkened) separates them.
        val (h, a) = ClubColors.dataPair(club("ARS").palette, club("LIV").palette, lightCard, false, fallback)
        assertTrue(ClubColors.deltaE76(h, a) >= 25.0)
        assertTrue(ClubColors.contrast(a, lightCard) >= 3.0)
        // Every pairing ends up separable or on the fallback.
        for (x in Clubs.current) for (y in Clubs.current) {
            if (x.id == y.id) continue
            for ((surface, dark) in listOf(lightCard to false, darkCard to true)) {
                val (p, q) = ClubColors.dataPair(x.palette, y.palette, surface, dark, fallback)
                assertTrue("${x.abbr} v ${y.abbr}", ClubColors.deltaE76(p, q) >= 25.0 || q == fallback)
            }
        }
    }

    @Test fun `data pair separates navy from black and claret from blue`() {
        // Spurs navy v Fulham black, Villa claret v Chelsea blue: ΔE 25 alone passes these, but in a bar chart
        // they read as one colour, so the pair also needs a lightness or contrast gap.
        for ((h, a) in listOf("TOT" to "FUL", "FUL" to "TOT", "AVL" to "CHE", "CHE" to "AVL")) {
            for ((surface, dark, fallback) in listOf(
                Triple(lightCard, false, LightPlColors.onSurfaceVariant),
                Triple(darkCard, true, DarkPlColors.onSurfaceVariant),
            )) {
                val (p, q) = ClubColors.dataPair(club(h).palette, club(a).palette, surface, dark, fallback)
                val label = "$h v $a ${if (dark) "dark" else "light"}: ${hex(p)} ${hex(q)}"
                assertTrue(label, ClubColors.distinct(p, q))
                assertTrue(label, ClubColors.contrast(q, surface) >= 3.0 || q == fallback)
            }
        }
        // The raw kit colours fail the rule.
        assertFalse(ClubColors.distinct(Color(club("TOT").palette.field), Color(club("FUL").palette.field)))
    }

    @Test fun `Fulham away to Spurs takes its claret, never grey or white`() {
        for ((surface, dark, fallback) in listOf(
            Triple(lightCard, false, LightPlColors.onSurfaceVariant),
            Triple(darkCard, true, DarkPlColors.onSurfaceVariant),
        )) {
            val (p, q) = ClubColors.dataPair(club("TOT").palette, club("FUL").palette, surface, dark, fallback)
            val label = "TOT v FUL ${if (dark) "dark" else "light"}: ${hex(p)} ${hex(q)}"
            assertEquals(label, ClubColors.adjust(Color(0xFF7A0E1E), surface, dark), q)
            assertTrue(label, ClubColors.distinct(p, q))
            assertTrue(label, ClubColors.chroma(q) >= ClubColors.MIN_CHROMA)
            assertTrue(label, q != Color(0xFF919191) && q != Color.White)
        }
    }

    /** A9: StatRow draws both sides in full data colour, so every data-pair colour is a 3:1 chart mark on its card. */
    @Test fun `every data pair colour reaches 3 to 1 on its card in both themes`() {
        for (x in Clubs.current) for (y in Clubs.current) {
            if (x.id == y.id) continue
            for ((surface, dark, fallback) in listOf(
                Triple(lightCard, false, LightPlColors.onSurfaceVariant),
                Triple(darkCard, true, DarkPlColors.onSurfaceVariant),
            )) {
                val (p, q) = ClubColors.dataPair(x.palette, y.palette, surface, dark, fallback)
                for (c in listOf(p, q)) {
                    val k = ClubColors.contrast(c, surface)
                    assertTrue("${x.abbr} v ${y.abbr} ${if (dark) "dark" else "light"} ${hex(c)} $k", k >= 2.995)
                }
            }
        }
    }

    @Test fun `every data pair is distinct or on the fallback`() {
        for (x in Clubs.current) for (y in Clubs.current) {
            if (x.id == y.id) continue
            for ((surface, dark, fallback) in listOf(
                Triple(lightCard, false, LightPlColors.onSurfaceVariant),
                Triple(darkCard, true, DarkPlColors.onSurfaceVariant),
            )) {
                val (p, q) = ClubColors.dataPair(x.palette, y.palette, surface, dark, fallback)
                assertTrue("${x.abbr} v ${y.abbr} ${hex(p)} ${hex(q)}", ClubColors.distinct(p, q) || q == fallback)
            }
        }
    }

    @Test fun `dark separation stroke for Spurs, Newcastle and Fulham only`() {
        val stroked = Clubs.current.filter { ClubColors.needsStroke(Color(it.palette.field), DarkPlColors.surface) }.map { it.abbr }.toSet()
        assertEquals(setOf("TOT", "NEW", "FUL"), stroked)
        assertFalse(Clubs.current.any { ClubColors.needsStroke(Color(it.palette.field), LightPlColors.surface) })
    }

    @Test fun `status bar icons`() {
        assertTrue(ClubColors.lightStatusIcons(Color(club("TOT").palette.field)))
        assertTrue(ClubColors.lightStatusIcons(Color(club("MCI").palette.field)))
        assertFalse(ClubColors.lightStatusIcons(Color.White))
    }

    @Test fun `lab round trip`() {
        for (c in listOf(Color(0xFF5A2BD6), Color(0xFFD8FF45), Color(0xFF131118), Color.White, Color.Black)) {
            assertEquals(hex(c), hex(ClubColors.fromLab(ClubColors.lab(c))))
        }
    }

    @Test fun `theme contrast figures from 1_1`() {
        assertEquals(9.1, ClubColors.contrast(LightPlColors.onSurfaceVariant, LightPlColors.card), 0.1)
        assertEquals(5.2, ClubColors.contrast(LightPlColors.caption, LightPlColors.card), 0.1)
        assertEquals(14.4, ClubColors.contrast(LightPlColors.onVolt, LightPlColors.volt), 0.2)
        assertEquals(16.3, ClubColors.contrast(LightPlColors.volt, LightPlColors.ink), 0.2)
        assertTrue(ClubColors.contrast(DarkPlColors.caption, DarkPlColors.well) >= 4.5)
    }
}
