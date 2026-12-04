package com.plbox.app.data

import com.plbox.app.data.pl.PlApi
import com.plbox.app.model.StoryBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** CONTENT `body` HTML → reader blocks (content.md 5.5, design.md 3.9). */
class StoryHtmlTest {

    private fun fixture(name: String): StoryDto =
        PlApi.json.decodeFromString(javaClass.getResource("/ext/plcontent/$name")!!.readText())

    private inline fun <reified T : StoryBlock> List<StoryBlock>.of(): List<T> = filterIsInstance<T>()

    @Test fun `ten key questions, headings, match cards, standings, no page furniture`() {
        val blocks = StoryHtml.parse(fixture("text_4777333_body_with_widgets.json").body)
        val headings = blocks.of<StoryBlock.Heading>()
        assertEquals(10, headings.size)
        assertEquals("Will history repeat for Pochettino against his bogey club Newcastle?", headings.first().text)
        // One match card per question, straight after its heading.
        val cards = blocks.of<StoryBlock.MatchCard>()
        assertEquals(10, cards.size)
        assertEquals("2645323", cards.first().matchId)
        val firstHeading = blocks.indexOf(headings.first())
        assertTrue(blocks[firstHeading + 1] is StoryBlock.MatchCard)
        assertEquals(listOf("Premier League top six", "Premier League bottom six"), blocks.of<StoryBlock.Standings>().map { it.title })
        // The contents list at the top is a list, not a paragraph of dashes.
        val toc = blocks.of<StoryBlock.Bullets>().first()
        assertEquals(10, toc.items.size)
        // Scripts, styles and "Back to top" links never reach the reader.
        val text = blocks.of<StoryBlock.Paragraph>().joinToString("\n") { it.text.text }
        assertFalse(text.contains("window."))
        assertFalse(text.contains("Back to top", ignoreCase = true))
        assertTrue(blocks.of<StoryBlock.Paragraph>().all { it.text.text.isNotBlank() })
        assertTrue(text.startsWith("Football writer Alex Keble analyses"))
    }

    @Test fun `inline styles and links become spans`() {
        val blocks = StoryHtml.parse(
            "<p>Spurs drew with <strong>Fulham</strong> &amp; <em>stay</em> 9th, says " +
                "<a href=\"https://www.premierleague.com/en/clubs/6/tottenham-hotspur\">Spurs</a>.</p>",
        )
        val p = blocks.single() as StoryBlock.Paragraph
        assertEquals("Spurs drew with Fulham & stay 9th, says Spurs.", p.text.text)
        val bold = p.text.spans.single { it.bold }
        assertEquals("Fulham", p.text.text.substring(bold.start, bold.end))
        val italic = p.text.spans.single { it.italic }
        assertEquals("stay", p.text.text.substring(italic.start, italic.end))
        val link = p.text.spans.single { it.link != null }
        assertEquals("Spurs", p.text.text.substring(link.start, link.end))
        assertEquals(StoryLink.Club("6"), StoryLink.of(link.link!!))
    }

    @Test fun `link spans hug their words`() {
        val p = StoryHtml.parse("<p>Regardless of how <a href=\"https://www.premierleague.com/en/clubs/4\">Newcastle United </a>are doing</p>").single() as StoryBlock.Paragraph
        assertEquals("Regardless of how Newcastle United are doing", p.text.text)
        val link = p.text.spans.single()
        assertEquals("Newcastle United", p.text.text.substring(link.start, link.end))
    }

    @Test fun `entities, whitespace and line breaks`() {
        val p = StoryHtml.parse("<p>Kick-off&nbsp;20:00 &#8211; it&#8217;s   on<br>Line two</p>").single() as StoryBlock.Paragraph
        assertEquals("Kick-off 20:00 – it’s on\nLine two", p.text.text)
    }

    @Test fun `dash lines become bullets, lists stay lists`() {
        val dashed = StoryHtml.parse("<p>- Saka<br>- Rice<br>- Saliba</p>").single() as StoryBlock.Bullets
        assertEquals(listOf("Saka", "Rice", "Saliba"), dashed.items.map { it.text })
        val ol = StoryHtml.parse("<ol><li>One<li>Two</ol>").single() as StoryBlock.Bullets
        assertTrue(ol.ordered)
        assertEquals(listOf("One", "Two"), ol.items.map { it.text })
    }

    @Test fun `headings, quotes, pictures and tables`() {
        val blocks = StoryHtml.parse(
            """
            <h3>Talking points</h3>
            <blockquote><p>We lacked a little bit of cleanness.</p><cite>Iraola</cite></blockquote>
            <figure><img src="https://resources.premierleague.pulselive.com/photo/a.jpg?width=600" alt="x"><figcaption>Saka celebrates</figcaption></figure>
            <img src="https://example.com/spacer.gif">
            <table><tr><th>Club</th><th>Pts</th></tr><tr><td>Arsenal</td><td>30</td></tr></table>
            """.trimIndent(),
        )
        assertEquals("Talking points", (blocks[0] as StoryBlock.Heading).text)
        val quote = blocks[1] as StoryBlock.Quote
        assertTrue(quote.text.text.startsWith("We lacked"))
        val pic = blocks[2] as StoryBlock.Picture
        assertEquals("https://resources.premierleague.pulselive.com/photo/a.jpg", pic.url)
        assertEquals("Saka celebrates", pic.caption)
        val grid = blocks[3] as StoryBlock.Grid
        assertEquals(listOf("Club", "Pts"), grid.header)
        assertEquals(listOf(listOf("Arsenal", "30")), grid.rows)
        assertEquals(4, blocks.size)
    }

    @Test fun `embeds become cards`() {
        val blocks = StoryHtml.parse(
            """
            <div data-widget="match-card" data-match-reference="2645324"></div>
            <div data-widget="article/related" data-article-reference="4771610"></div>
            <div data-widget="embedded-video-player" data-video-id="4777974"></div>
            <blockquote class="twitter-tweet"><p>What a goal! pic.twitter.com/abc</p>&mdash; Premier League (@premierleague) <a href="https://twitter.com/premierleague/status/123">December 3</a></blockquote>
            <iframe src="https://www.youtube.com/embed/dQw4w9WgXcQ"></iframe>
            <div data-widget="unknown-thing"></div>
            """.trimIndent(),
        )
        assertEquals("2645324", (blocks[0] as StoryBlock.MatchCard).matchId)
        assertEquals(4771610L, (blocks[1] as StoryBlock.Article).id)
        assertEquals(4777974L, (blocks[2] as StoryBlock.Video).id)
        val tweet = blocks[3] as StoryBlock.Social
        assertEquals("X", tweet.network)
        assertEquals("https://x.com/premierleague/status/123", tweet.url)
        assertFalse(tweet.text.orEmpty().contains("pic.twitter.com"))
        assertEquals("YouTube", (blocks[4] as StoryBlock.Social).network)
        assertEquals(5, blocks.size)
    }

    @Test fun `empty and missing bodies`() {
        assertTrue(StoryHtml.parse(null).isEmpty())
        assertTrue(StoryHtml.parse("<p> </p><script>x()</script><!-- c -->").isEmpty())
    }

    @Test fun `premierleague links route in the app`() {
        assertEquals(StoryLink.Match("2645322"), StoryLink.of("https://www.premierleague.com/en/match/2645322/manchester-city-vs-leeds-united/overview"))
        assertEquals(StoryLink.News(4771610), StoryLink.of("https://www.premierleague.com/en/news/4771610#EVELIV"))
        assertEquals(StoryLink.Video(4777974), StoryLink.of("https://www.premierleague.com/video/4777974"))
        assertEquals(StoryLink.Player("223340"), StoryLink.of("https://www.premierleague.com/en/players/223340/bukayo-saka/overview"))
        assertEquals(StoryLink.Table, StoryLink.of("https://www.premierleague.com/en/tables"))
        assertEquals(StoryLink.Web("https://www.bbc.co.uk/sport"), StoryLink.of("https://www.bbc.co.uk/sport"))
        assertNull((StoryLink.of("https://www.premierleague.com/en/clubs") as? StoryLink.Club))
    }
}
