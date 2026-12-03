package com.plbox.app.ui.matches

import com.plbox.app.data.Rounds
import com.plbox.app.data.pl.MatchDto
import com.plbox.app.data.pl.Page
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.model.EventKind
import com.plbox.app.model.Half
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.MatchState
import com.plbox.app.model.PersonName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Matches page logic (content.md 5.1): row order, filters, summary, opening group, sub-lines, goal moments. */
class MatchesLogicTest {
    private inline fun <reified T> load(name: String): T =
        PlApi.json.decodeFromString(javaClass.getResource("/pl/$name")!!.readText())

    private fun week(name: String): List<Match> = load<Page<MatchDto>>(name).data.mapNotNull(PlMappers::match)

    private val live by lazy { week("matchweek12.json") + week("matchweek13_live2.json") + week("matchweek14.json") }
    private val london = ZoneId.of("Europe/London")

    @Test fun `a page groups by day, followed club first within a slot, and counts the round`() {
        val page = Rounds.pages(live)[12]
        val spurs = live.first { it.home.club.abbr == "TOT" }.home.club.id
        val view = PageView.of(page, emptyMap(), setOf(spurs), MatchFilter.All, london)
        assertEquals(listOf("2026-12-01", "2026-12-02", "2026-12-03"), view.groups.map { it.date.toString() })
        assertEquals(10, view.all.size)
        assertEquals(9, view.summary.played)
        assertEquals(1, view.live)
        assertFalse(view.complete)
        // Within the 19:30 slot on 2 Dec, home names in order.
        val slot = view.groups[1].matches.filter { it.kickoff == view.groups[1].matches.first().kickoff }
        assertEquals(slot.map { it.home.club.shortName }.sorted(), slot.map { it.home.club.shortName })
        // Opening position: the live match's day.
        assertEquals(2, view.openingGroup(java.time.LocalDate.of(2026, 12, 3)))
        // Filters.
        assertEquals(1, PageView.of(page, emptyMap(), setOf(spurs), MatchFilter.Mine, london).groups.sumOf { it.matches.size })
        assertEquals(1, PageView.of(page, emptyMap(), emptySet(), MatchFilter.Live, london).groups.single().live)
    }

    @Test fun `fresh copies replace the season's`() {
        val page = Rounds.pages(live)[12]
        val tot = page.matches.first { it.home.club.abbr == "TOT" }
        val fresh = tot.copy(state = MatchState.FullTime, home = tot.home.copy(score = 2))
        val view = PageView.of(page, mapOf(tot.id to fresh), emptySet(), MatchFilter.All, london)
        assertTrue(view.complete)
        assertEquals(10, view.summary.played)
    }

    @Test fun `sub-lines per state`() {
        val m = live.first { it.matchweek == 14 }
        val ko = m.kickoff
        assertEquals("in 2 h", subLineFor(m, ko.minus(Duration.ofHours(2)), watched = true, moment = null))
        assertNull(subLineFor(m, ko.minus(Duration.ofHours(2)), watched = false, moment = null))
        assertNull(subLineFor(m, ko.minus(Duration.ofHours(7)), watched = true, moment = null))
        assertEquals("Kick-off due", subLineFor(m, ko.plus(Duration.ofMinutes(2)), watched = true, moment = null))
        assertEquals("Delayed", subLineFor(m, ko.plus(Duration.ofMinutes(6)), watched = false, moment = null))
        assertEquals("New date TBC", subLineFor(m.copy(state = MatchState.Postponed), ko, watched = true, moment = null))
        assertNull(subLineFor(m.copy(tbc = true), ko.minus(Duration.ofHours(1)), watched = true, moment = null))
    }

    @Test fun `a goal shows on the row for three minutes of match time`() {
        val m = live.first { it.isLive }
        val goal = MatchEvent("g", EventKind.Goal, Half.Second, 68, m.home.club.id, "1", null, player = PersonName("Dominic", "Solanke", "Dominic Solanke"))
        assertEquals("Goal · Solanke 68'", RoundsViewModel.moment(m.copy(clockMinutes = 70, half = Half.Second), listOf(goal)))
        assertNull(RoundsViewModel.moment(m.copy(clockMinutes = 72, half = Half.Second), listOf(goal)))
        val red = goal.copy(key = "r", kind = EventKind.RedCard, minute = 69)
        assertEquals("Red card · Solanke 69'", RoundsViewModel.moment(m.copy(clockMinutes = 70, half = Half.Second), listOf(goal, red)))
    }

    @Test fun `date range under the title`() {
        val pages = Rounds.pages(live)
        assertEquals("Tue 1 – Thu 3 Dec", dateRange(pages[12], london))
        assertEquals("Sat 5 – Sun 6 Dec", dateRange(pages[13], london))
        assertEquals(Instant.parse("2026-12-05T12:30:00Z"), pages[13].first)
    }
}
