package com.plbox.app.data

import com.plbox.app.data.pl.MatchDto
import com.plbox.app.data.pl.Page
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.data.pl.RawContentPageDto
import com.plbox.app.model.MatchState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

/**
 * A.3 on the recorded Club news of Spurs v Fulham (the replay's shared snapshot): the Line-up article class, one
 * story told by two feeds collapsing into one, and highlights never reading older than the final whistle.
 */
class ClubNewsClassTest {
    private fun common(file: String): String =
        listOf("src/debug/assets/replay/common", "app/src/debug/assets/replay/common").map { File(it, file) }.first { it.exists() }.readText()

    private fun feed(file: String): List<TaggedNews> =
        PlApi.json.decodeFromString<RawContentPageDto>(common(file)).content.mapNotNull(NewsLogic::read)

    private val club by lazy { feed("content_text_EN@pageSize=30&page=0&references=SDP_FOOTBALL_TEAM-6.json") }
    private val match by lazy { feed("content_text_EN@pageSize=30&references=SDP_FOOTBALL_MATCH-2645324.json") }
    private val all by lazy { club + match }

    private val spursFulham by lazy {
        PlApi.json.decodeFromString<Page<MatchDto>>(javaClass.getResource("/pl/matchweek13.json")!!.readText())
            .data.mapNotNull(PlMappers::match).single { it.id == "2645324" }
    }

    @Test fun `the line-up article published with the line-ups is a Line-up article, not a Preview`() {
        val article = match.single { it.item.id == 4782785L }
        assertEquals(NewsClass.LineupArticle, NewsLogic.classOf(article, spursFulham))
        // With the line-ups' own instant (COMMENTARY's "lineup" entry at 18:55:10) too.
        assertEquals(NewsClass.LineupArticle, NewsLogic.classOf(article, spursFulham, Instant.parse("2026-12-03T18:55:10Z")))
        // A match-specific item from the morning stays a Preview.
        val ordered = NewsLogic.order(all, spursFulham, ClubState.LineupsOut, Instant.parse("2026-12-03T19:00:00Z"))
        assertEquals(NewsClass.LineupArticle, ordered.single { it.item.id == 4782785L }.cls)
        // Ranks with team news on match day.
        assertTrue(ordered.take(3).any { it.item.id == 4782785L })
    }

    @Test fun `one story from two feeds collapses into the classed one`() {
        val ft = spursFulham.copy(state = MatchState.FullTime)
        val ordered = NewsLogic.order(all, ft, ClubState.JustFinished, Instant.parse("2026-12-03T22:01:53Z"))
        val zerbi = ordered.filter { "Maddison" in it.item.title && "Zerbi" in it.item.title }
        assertEquals(listOf(4782796L), zerbi.map { it.item.id })
        // Two Player of the Matchweek items a day apart are two stories.
        assertEquals(
            setOf(4777770L, 4777988L),
            ordered.filter { "Player of the Matchweek" in it.item.title }.map { it.item.id }.toSet(),
        )
    }

    @Test fun `name tokens skip the first word, clubs and the competition`() {
        assertEquals(setOf("Zerbi", "James", "Maddison"), NewsLogic.nameTokens("De Zerbi on James Maddison absence"))
        assertEquals(setOf("Zerbi", "Maddison"), NewsLogic.nameTokens("De Zerbi on why Maddison missed out against Fulham"))
        assertEquals(setOf("Maddison"), NewsLogic.nameTokens("Tottenham Hotspur's Maddison voted Player of the Matchweek"))
    }

    @Test fun `highlights read from the final whistle, never before it`() {
        val ft = spursFulham.copy(state = MatchState.FullTime)
        val whistle = Instant.parse("2026-12-03T21:52:31Z")
        val ordered = NewsLogic.order(all, ft, ClubState.JustFinished, Instant.parse("2026-12-03T22:01:53Z"), fullTime = whistle)
        val first = ordered.first()
        assertEquals(NewsClass.Highlights, first.cls)
        assertEquals(whistle, first.ageFrom)
        // Other classes keep their own date.
        ordered.filter { it.cls != NewsClass.Highlights && it.cls != NewsClass.Report }.forEach { assertEquals(it.item.published, it.ageFrom) }
    }
}
