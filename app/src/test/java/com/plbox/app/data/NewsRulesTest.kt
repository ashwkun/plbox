package com.plbox.app.data

import com.plbox.app.data.pl.PlApi
import com.plbox.app.model.Story
import com.plbox.app.model.StoryKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** CONTENT lists (recorded 2026-12-03, trimmed) through [NewsRules]: mapping, the A.3 drop rules, dedupe, merge. */
class NewsRulesTest {

    private val now = Instant.parse("2026-12-03T22:10:00Z")

    private fun page(name: String): List<StoryDto> =
        PlApi.json.decodeFromString<StoryPageDto>(javaClass.getResource("/news/$name")!!.readText()).content

    private fun stories(name: String) = page(name).mapNotNull(NewsRules::story)

    private fun story(
        id: Long,
        title: String = "Story $id",
        at: String = "2026-12-01T12:00:00Z",
        tags: List<String> = emptyList(),
        hotlink: String? = null,
        summary: String? = "A summary",
    ) = Story(
        id, StoryKind.Article, title, summary, Instant.parse(at), "https://img/$id.jpg", null, null, null,
        "https://www.premierleague.com/en/news/$id", hotlink, null, emptyList(), emptyList(), emptyList(), tags,
    )

    @Test fun `club items are links to the club site, PL items with a body are articles`() {
        val club = stories("club_tot_page0.json")
        val external = club.first { it.id == 4782784L }
        assertEquals(StoryKind.Link, external.kind)
        assertEquals("tottenhamhotspur.com", external.linkHost)
        assertEquals(listOf("6"), external.clubIds)
        val pl = club.first { it.id == 4778011L }
        assertEquals(StoryKind.Article, pl.kind)
        assertTrue(pl.hasBody)
        assertEquals("https://www.premierleague.com/en/news/4778011", pl.webUrl)
    }

    @Test fun `club feed drops tests, votes and repeats, newest first`() {
        val clean = NewsRules.clean(stories("club_tot_page0.json"), now)
        val titles = clean.map { it.title }
        assertFalse("JR testing" in titles)
        assertFalse(titles.any { it.startsWith("Vote for") })
        // 4783029 and 4783026 carry the same title: the newer one stays.
        assertEquals(1, titles.count { it == "Bergvall rescues a point against Cottagers" })
        assertTrue(clean.any { it.id == 4783029L })
        assertFalse(clean.any { it.id == 4783026L })
        assertEquals(clean.sortedByDescending { it.published }, clean)
    }

    @Test fun `news feed drops app duplicates and the live blog, keeps pointers`() {
        val clean = NewsRules.clean(stories("label_news_page0.json"), now)
        assertTrue(clean.none { it.hotlink?.startsWith("plapp:") == true })
        assertTrue(clean.none { it.hotlink?.endsWith("/blog") == true })
        // "Man City v Leeds: Team news …" survives once, as the https pointer to the match page.
        val teaser = clean.single { it.title.startsWith("Man City v Leeds: Team news") }
        assertEquals(4778269L, teaser.id)
        assertEquals(StoryLink.Match("2645322"), StoryLink.of(teaser.hotlink!!))
        assertEquals(clean.map { it.id }.toSet().size, clean.size)
    }

    @Test fun `videos keep running time and drop fantasy`() {
        val clean = NewsRules.clean(stories("video_page0.json"), now)
        assertTrue(clean.all { it.kind == StoryKind.Video })
        assertTrue(clean.none { s -> s.tags.any { it.equals("series:fantasy", true) } })
        val v = clean.first { it.id == 4777974L }
        assertEquals(161, v.durationSeconds)
        assertEquals("https://www.premierleague.com/en/video/4777974", v.webUrl)
        assertNotNull(v.image)
    }

    @Test fun `items from the future are held back (replays)`() {
        val early = Instant.parse("2026-12-03T12:00:00Z")
        val clean = NewsRules.clean(stories("club_tot_page0.json"), early)
        assertTrue(clean.all { !it.published.isAfter(early.plusSeconds(60)) })
        assertFalse(clean.any { it.id == 4783029L })
    }

    @Test fun `always-drop rules`() {
        assertTrue(NewsRules.dropped(story(1, title = " ")))
        assertTrue(NewsRules.dropped(story(2, hotlink = "plapp://match/1")))
        assertTrue(NewsRules.dropped(story(3, title = "Download the official app")))
        assertTrue(NewsRules.dropped(story(4, title = "Win tickets to the final")))
        assertTrue(NewsRules.dropped(story(5, tags = listOf("series:fantasy"))))
        assertTrue(NewsRules.dropped(story(6, title = "Vote for your Goal of the Month")))
        assertTrue(NewsRules.dropped(story(7, title = "LIVE: Spurs v Fulham")))
        assertTrue(NewsRules.dropped(story(8, hotlink = "https://www.premierleague.com/en/matchweek/2026_13/blog")))
        assertTrue(NewsRules.dropped(story(9, title = "test")))
        assertTrue(NewsRules.dropped(story(10, summary = null).copy(image = null)))
        assertFalse(NewsRules.dropped(story(11, title = "Live and kicking: Spurs' revival")))
        assertFalse(NewsRules.dropped(story(12, title = "Testing times for Spurs as Arsenal arrive")))
    }

    @Test fun `bodies with no text are shells`() {
        assertFalse(NewsRules.hasText("<p> </p><script>var a = 'a long script that is not text at all';</script>"))
        assertTrue(NewsRules.hasText("<p>Spurs came from behind to draw with Fulham on Wednesday night.</p>"))
    }

    @Test fun `merge keeps only what is complete across both feeds`() {
        val news = FeedPages(listOf(story(1, at = "2026-12-03T10:00:00Z"), story(2, at = "2026-12-01T10:00:00Z")), exhausted = false)
        val features = FeedPages(listOf(story(3, at = "2026-12-02T10:00:00Z"), story(4, at = "2026-11-20T10:00:00Z")), exhausted = false)
        // Horizon: the newer of the two oldest items (2026-12-01); story 4 waits for News' next page.
        assertEquals(listOf(1L, 3L, 2L), NewsRules.merge(listOf(news, features), now).map { it.id })
        // When Features has no more pages, its tail is complete only down to News' oldest.
        assertEquals(listOf(1L, 3L, 2L), NewsRules.merge(listOf(news, features.copy(exhausted = true)), now).map { it.id })
        // Both exhausted: everything.
        assertEquals(listOf(1L, 3L, 2L, 4L), NewsRules.merge(listOf(news.copy(exhausted = true), features.copy(exhausted = true)), now).map { it.id })
    }

    @Test fun `your clubs takes the newest four across clubs without repeats`() {
        val spurs = listOf(story(1, at = "2026-12-03T10:00:00Z"), story(2, at = "2026-12-01T10:00:00Z"), story(5, title = "Same", at = "2026-11-30T10:00:00Z"))
        val arsenal = listOf(story(3, at = "2026-12-02T10:00:00Z"), story(4, at = "2026-11-29T10:00:00Z"), story(6, title = "Same", at = "2026-11-30T09:00:00Z"))
        assertEquals(listOf(1L, 3L, 2L, 5L), NewsRules.yourClubs(listOf(spurs, arsenal), now).map { it.id })
    }

    @Test fun `undated items are skipped`() {
        assertNull(NewsRules.story(StoryDto(id = 1, title = "No date")))
    }

    @Test fun `match items read as the match they are about (A7)`() {
        assertEquals("Highlights · Spurs 1–1 Fulham", NewsPresent.cleanTitle("WATCH HIGHLIGHTS: Spurs 1-1 Fulham"))
        assertEquals("Spurs v Fulham: Five things", NewsPresent.cleanTitle("Spurs v Fulham: Five things"))
        assertEquals(NewsPresent.MatchKind.Highlights, NewsPresent.matchKind("WATCH HIGHLIGHTS: Spurs 1-1 Fulham", emptyList(), listOf("2645324")))
        assertEquals(NewsPresent.MatchKind.Report, NewsPresent.matchKind("Report", emptyList(), listOf("2645324")))
        // A round-up of three matches is about none of them.
        assertNull(NewsPresent.matchKind("Report", listOf("Match Report"), listOf("1", "2", "3")))
        assertNull(NewsPresent.matchKind("Report", emptyList(), emptyList()))
        assertEquals(3, NewsPresent.words("<p>One <b>two</b></p><script>var x = 1;</script><p>three</p>"))
        assertEquals(0, NewsPresent.words("<p> </p>"))
    }
}
