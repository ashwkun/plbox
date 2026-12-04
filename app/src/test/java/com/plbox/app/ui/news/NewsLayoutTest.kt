package com.plbox.app.ui.news

import com.plbox.app.data.StoryLink
import com.plbox.app.model.NewsItem
import com.plbox.app.model.NewsKind
import com.plbox.app.model.Story
import com.plbox.app.model.StoryKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** The News list plan (design.md 3.9) and the pointer items that open something else. */
class NewsLayoutTest {

    private fun story(id: Long, image: Boolean = true, hotlink: String? = null, body: String? = null, kind: StoryKind = StoryKind.Article) = Story(
        id, kind, "Story $id", "Summary", Instant.parse("2026-12-01T12:00:00Z"), if (image) "https://img/$id.jpg" else null,
        null, null, null, "https://www.premierleague.com/en/news/$id", hotlink, body, emptyList(), emptyList(), emptyList(), emptyList(),
    )

    private fun describe(slots: List<NewsSlot>) = slots.map {
        when (it) {
            is NewsSlot.Hero -> "H${it.story.id}"
            is NewsSlot.Row -> "R${it.story.id}(${it.index}/${it.count})"
            is NewsSlot.Card -> "C${it.story.id}"
            NewsSlot.Videos -> "V"
        }
    }

    @Test fun `hero, then row row card, with the video strip after the third item`() {
        val items = (1L..8L).map { story(it) }
        assertEquals(
            listOf("H1", "R2(0/2)", "R3(1/2)", "V", "C4", "R5(0/2)", "R6(1/2)", "C7", "R8(0/1)"),
            describe(NewsLayout.plan(items, videoStrip = true)),
        )
        assertEquals(
            listOf("H1", "R2(0/2)", "R3(1/2)", "C4", "R5(0/2)", "R6(1/2)", "C7", "R8(0/1)"),
            describe(NewsLayout.plan(items, videoStrip = false)),
        )
    }

    @Test fun `the hero is the first item with a photo, and photo-less cards become rows`() {
        val items = listOf(story(1, image = false), story(2), story(3), story(4, image = false), story(5))
        assertEquals(
            listOf("H2", "R1(0/4)", "R3(1/4)", "R4(2/4)", "R5(3/4)"),
            describe(NewsLayout.plan(items, videoStrip = false)),
        )
    }

    @Test fun `no photos at all, one grouped list`() {
        val items = (1L..3L).map { story(it, image = false) }
        assertEquals(listOf("R1(0/3)", "R2(1/3)", "R3(2/3)"), describe(NewsLayout.plan(items, videoStrip = true)))
        assertTrue(NewsLayout.plan(emptyList(), videoStrip = true).isEmpty())
    }

    @Test fun `slot keys are unique and stable`() {
        val slots = NewsLayout.plan((1L..12L).map { story(it) }, videoStrip = true)
        assertEquals(slots.size, slots.map { it.key }.toSet().size)
    }

    @Test fun `pointers open what they point to`() {
        val teaser = story(4778269, hotlink = "https://www.premierleague.com/en/match/2645322/manchester-city-vs-leeds-united/overview")
        assertEquals(StoryLink.Match("2645322"), teaser.pointer())
        val predicted = story(4771875, hotlink = "https://www.premierleague.com/en/news/4771610#EVELIV")
        assertEquals(StoryLink.News(4771610), predicted.pointer())
        // A story's own page, a club site, or a story with a body are not pointers.
        assertNull(story(5, hotlink = "https://www.premierleague.com/en/news/5/some-title").pointer())
        assertNull(story(6, hotlink = "https://www.tottenhamhotspur.com/news/1").pointer())
        assertNull(story(7, hotlink = "https://www.premierleague.com/en/match/1", body = "<p>x</p>").pointer())
    }

    @Test fun `list items preview as stories`() {
        val item = NewsItem(
            9, NewsKind.Video, "Best goals", null, Instant.parse("2026-12-01T12:00:00Z"), null,
            "https://www.premierleague.com/en/video/9/best-goals", 126, listOf("6"), emptyList(),
        )
        val s = item.toPreview()
        assertEquals(StoryKind.Video, s.kind)
        assertEquals("https://www.premierleague.com/en/video/9", s.webUrl)
        assertNull(s.pointer())
        assertEquals(126, s.durationSeconds)
    }
}
