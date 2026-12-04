package com.plbox.app.data

import com.plbox.app.data.pl.PlApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Today's extra sources: CONTENT filtering (content.md A.3 "Always drop") and the FPL mappings (A.1). */
class TodaySourcesTest {
    private inline fun <reified T> load(name: String): T =
        PlApi.json.decodeFromString(javaClass.getResource("/today/$name")!!.readText())

    private val page = load<TaggedPageDto>("content-2645324.json").content
    private fun titled(t: String) = page.single { it.title.startsWith(t) }

    @Test fun `award votes, games, giveaways and app promotions are dropped`() {
        listOf(
            "Choose your Coca-Cola Save of the Month", "Select your Guinness Goal of the Month", "SCORE PREDICTOR",
            "Play Coca-Cola Top Three", "Download the Official Fulham FC app", "Win the chance",
        ).forEach { assertTrue(it, TodaySources.dropped(titled(it))) }
    }

    @Test fun `reports, club news and features are kept with their tags`() {
        listOf("Report", "De Zerbi on why Maddison", "Spurs team news", "Ten KEY questions", "Premier League injury news")
            .forEach { assertFalse(it, TodaySources.dropped(titled(it))) }
        val news = TodaySources.mapTagged(titled("Spurs team news"))!!
        assertTrue(news.tagged("label:club news"))
        assertEquals("Spurs team news: Latest on Maddison, Bergvall and Tosin", news.item.title)
        assertTrue(news.link!!.startsWith("https://www.tottenhamhotspur.com/"))
        assertNull(TodaySources.mapTagged(titled("Download the Official Fulham FC app")))
    }

    @Test fun `a body of only markup is no body`() {
        val shell = """<link rel="stylesheet" href="https://x/app-article.css">

<script src="https://x/app-external.js"></script>
<script type="text/javascript">window.RESOURCE_VERSION = "1";</script>"""
        assertEquals("", TodaySources.bodyText(shell))
        assertEquals("Lucas Bergvall salvaged a point.", TodaySources.bodyText("$shell\n<p>Lucas Bergvall <b>salvaged</b> a point.</p>"))
        assertEquals("", TodaySources.bodyText(null))
    }

    @Test fun `FPL players map to PL ids and club codes`() {
        val boot = TodaySources.mapBoot(load("fpl-boot.json"))
        assertEquals(13, boot.currentEvent)
        val marmoush = boot.byFpl.getValue(101)
        assertEquals("223094", marmoush.plId)
        assertEquals("6", marmoush.clubId)
        assertEquals(9, marmoush.goals)
        assertNull(marmoush.newsAdded)
        // No team_code: the club comes from the teams table.
        val odobert = boot.byPl.getValue("441190")
        assertEquals("6", odobert.clubId)
        assertEquals("Hamstring injury - Expected back 19 Dec", odobert.news)
        assertEquals(Instant.parse("2026-11-30T10:15:00Z"), odobert.newsAdded)
        assertEquals(0, odobert.chance)
        // A quoted chance still reads as a number.
        assertEquals(75, boot.byPl.getValue("244042").chance)
        assertEquals("54", boot.byPl.getValue("244042").clubId)
    }

    @Test fun `FPL fixture stats are keyed by element across both sides`() {
        val fix = TodaySources.mapFixture(load("fpl-fixture.json"))
        assertEquals("2645324", fix.matchId)
        assertEquals(13, fix.event)
        assertFalse(fix.finished)
        assertEquals(mapOf(104 to 27, 106 to 20, 103 to 31, 105 to 28), fix.bps)
        assertEquals(mapOf(104 to 1, 103 to 1), fix.goals)
        assertEquals(mapOf(104 to 1, 103 to 3, 105 to 2), fix.bonus)
        assertEquals(mapOf(107 to 11), fix.defensive)
        assertEquals(emptyMap<Int, Int>(), fix.penaltiesSaved)
    }
}
