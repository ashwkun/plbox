package com.plbox.app.data

import com.plbox.app.data.pl.MatchDto
import com.plbox.app.data.pl.Page
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.data.pl.RawContentPageDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A.3 news rules on a recorded Spurs club feed (CONTENT text, `SDP_FOOTBALL_TEAM:6`, 3 Dec 2026). */
class NewsLogicTest {
    private inline fun <reified T> load(path: String): T =
        PlApi.json.decodeFromString(javaClass.getResource(path)!!.readText())

    private val raw by lazy { load<RawContentPageDto>("/clubplayer/club_news_6.json").content }
    private val items by lazy { raw.mapNotNull(NewsLogic::read) }
    private val spursFulham by lazy {
        load<Page<MatchDto>>("/pl/matchweek13.json").data.mapNotNull(PlMappers::match).single { it.id == "2645324" }
    }

    @Test fun `every item reads, with tags and hotlinks`() {
        assertEquals(20, raw.size)
        assertEquals(20, items.size)
        assertTrue(items.all { "label:Club News" in it.tags })
        assertTrue(items.all { it.hotlink?.startsWith("https://www.tottenhamhotspur.com/") == true })
    }

    @Test fun `test posts and fan votes are dropped`() {
        val dropped = items.filter(NewsLogic::dropped).map { it.item.title }
        assertEquals(listOf("JR testing", "Vote for your November Goal of the Month"), dropped)
    }

    @Test fun `order de-duplicates titles and keeps the newest`() {
        val ordered = NewsLogic.order(items, null, ClubState.Quiet)
        assertEquals(17, ordered.size)
        val bergvall = ordered.filter { it.item.title.startsWith("Bergvall rescues") }
        assertEquals(1, bergvall.size)
        assertEquals(4783029L, bergvall.single().item.id)
        // Quiet: newest first.
        assertEquals(ordered.sortedByDescending { it.item.published }, ordered)
    }

    @Test fun `team news leads on match day`() {
        val ordered = NewsLogic.order(items, spursFulham, ClubState.MatchDay)
        assertEquals(NewsClass.TeamNews, ordered.first().cls)
        assertEquals("Spurs team news: Latest on Maddison, Bergvall and Tosin", ordered.first().item.title)
        // Items without a match reference are not match-specific: never Preview or Report.
        assertTrue(ordered.none { it.cls == NewsClass.Preview || it.cls == NewsClass.Report })
    }

    @Test fun `a club match report is found by its link and leads after full time`() {
        val ft = spursFulham.copy(state = com.plbox.app.model.MatchState.FullTime)
        val ordered = NewsLogic.order(items, ft, ClubState.Finished)
        val first = ordered.first()
        assertEquals("Bergvall rescues a point against Cottagers", first.item.title)
        assertEquals(NewsClass.Report, first.cls)
        // Before the match is over the same item is just news.
        val bergvall = items.first { it.item.title.startsWith("Bergvall rescues") }
        assertEquals(NewsClass.Other, NewsLogic.classOf(bergvall, spursFulham))
    }

    @Test fun `classification without a focus match`() {
        val teamNews = items.single { it.item.title.startsWith("Spurs team news") }
        assertEquals(NewsClass.TeamNews, NewsLogic.classOf(teamNews, null))
        val other = items.first { it.item.title.startsWith("Heritage") }
        assertEquals(NewsClass.Other, NewsLogic.classOf(other, null))
        assertFalse(NewsLogic.dropped(other))
    }
}
