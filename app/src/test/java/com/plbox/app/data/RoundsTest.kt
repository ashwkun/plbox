package com.plbox.app.data

import com.plbox.app.data.pl.ContentPageDto
import com.plbox.app.data.pl.MatchDto
import com.plbox.app.data.pl.Page
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** Rounds, placeholders and the default Matches page (content.md 5.1, A.2) on matchweeks 12–14. */
class RoundsTest {
    private inline fun <reified T> load(name: String): T =
        PlApi.json.decodeFromString(javaClass.getResource("/pl/$name")!!.readText())

    private fun week(name: String): List<Match> = load<Page<MatchDto>>(name).data.mapNotNull(PlMappers::match)

    private val pre by lazy { week("matchweek12.json") + week("matchweek13.json") + week("matchweek14.json") }
    private val live by lazy { week("matchweek12.json") + week("matchweek13_live2.json") + week("matchweek14.json") }
    private val ft by lazy { week("matchweek12.json") + week("matchweek13_ft.json") + week("matchweek14.json") }

    private fun d(s: String) = LocalDate.parse(s)

    @Test fun `rounds cover the dates between core days`() {
        val rounds = Rounds.build(pre)
        assertEquals(38, rounds.size)
        val r12 = rounds[11]
        val r13 = rounds[12]
        val r14 = rounds[13]
        assertEquals(d("2026-11-29"), r12.to)
        assertEquals(d("2026-11-30"), r13.from)
        assertEquals(d("2026-12-03"), r13.to)
        assertEquals(d("2026-12-04"), r14.from)
        assertEquals(d("2026-12-06"), r14.to)
        assertEquals(Instant.parse("2026-12-01T20:00:00Z"), r13.firstKickoff)
        assertNull(rounds[0].from)
        assertNull(rounds[37].to)
        assertTrue(r13.contains(d("2026-12-02")))
        assertFalse(r13.contains(d("2026-12-04")))
    }

    @Test fun `every match is on exactly one page and a displaced one points back`() {
        // Move one matchweek-13 match a week later (rearranged into round 14's dates).
        val moved = pre.first { it.matchweek == 13 && it.state == MatchState.FullTime }
        val later = moved.copy(kickoff = Instant.parse("2026-12-06T14:00:00Z"), state = MatchState.Scheduled)
        val all = pre.map { if (it.id == moved.id) later else it }
        val pages = Rounds.pages(all)
        assertEquals(all.size, pages.sumOf { it.matches.size })
        val p13 = pages[12]
        val p14 = pages[13]
        assertFalse(p13.matches.any { it.id == moved.id })
        assertTrue(p14.matches.any { it.id == moved.id })
        assertEquals(listOf(moved.id), p13.moved.map { it.id })
        // Round 13 keeps its dates: the moved match is displaced (more than 3 days from the median).
        assertEquals(d("2026-12-03"), Rounds.build(all)[12].to)
    }

    @Test fun `placeholder kick-offs are flagged TBC for any matchweek but 38`() {
        val base = pre.filter { it.matchweek == 14 }
        val instant = Instant.parse("2027-02-20T15:00:00Z")
        val week24 = base.mapIndexed { i, m -> m.copy(id = "x$i", matchweek = 24, kickoff = if (i < 7) instant else instant.plus(Duration.ofHours(i.toLong()))) }
        val week38 = base.map { m -> m.copy(id = "y${m.id}", matchweek = 38, kickoff = Instant.parse("2027-05-23T15:00:00Z")) }
        val flagged = Rounds.withPlaceholders(pre + week24 + week38)
        assertEquals(7, flagged.count { it.matchweek == 24 && it.tbc })
        assertEquals(0, flagged.count { it.matchweek == 38 && it.tbc })
        assertEquals(0, flagged.count { it.matchweek == 14 && it.tbc })
        // Five on one instant is no placeholder.
        val five = base.mapIndexed { i, m -> m.copy(id = "z$i", matchweek = 25, kickoff = if (i < 5) instant else instant.plus(Duration.ofDays(1))) }
        assertTrue(Rounds.withPlaceholders(five).none { it.tbc })
    }

    @Test fun `default page follows live, completed and next rounds`() {
        val rounds = Rounds.build(live)
        // A match live today: the round containing today.
        assertEquals(13, Rounds.defaultRound(live, rounds, Instant.parse("2026-12-03T21:29:11Z")))
        val done = Rounds.build(ft)
        // The morning after: round 13 finished under 24 h ago and the next match (Sat 12:30) is over 24 h away.
        assertEquals(13, Rounds.defaultRound(ft, done, Instant.parse("2026-12-04T09:00:00Z")))
        // Saturday morning: the next match is under 24 h away.
        assertEquals(14, Rounds.defaultRound(ft, done, Instant.parse("2026-12-05T08:00:00Z")))
        // A match due later today counts as "due today".
        assertEquals(13, Rounds.defaultRound(pre, Rounds.build(pre), Instant.parse("2026-12-03T09:30:00Z")))
    }

    @Test fun `latest started round`() {
        val rounds = Rounds.build(pre)
        assertEquals(13, Rounds.latestStarted(rounds, Instant.parse("2026-12-03T09:30:00Z"))!!.number)
        assertEquals(12, Rounds.latestStarted(rounds, Instant.parse("2026-12-01T19:59:00Z"))!!.number)
    }

    @Test fun `highlights reduce to referenced match ids`() {
        val ids = Highlights.ids(load<ContentPageDto>("highlights.json"))
        assertEquals(setOf("2645317", "2645318", "2645321"), ids)
    }
}
