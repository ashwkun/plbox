package com.plbox.app.data

import com.plbox.app.data.espn.EspnApi
import com.plbox.app.data.espn.ScoreboardDto
import com.plbox.app.data.espn.StandingsDto
import com.plbox.app.data.espn.SummaryDto
import com.plbox.app.data.model.EventKind
import com.plbox.app.data.model.MatchState
import com.plbox.app.data.model.Zone
import com.plbox.app.data.model.shortPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class MappersTest {

    private fun text(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()
    private inline fun <reified T> load(name: String): T = EspnApi.json.decodeFromString(text(name))

    @Test
    fun `finished scoreboard maps scores, state and events`() {
        val board = load<ScoreboardDto>("scoreboard_20261202.json")
        val matches = board.events.mapNotNull(Mappers::match)
        assertEquals(board.events.size, matches.size)

        val che = matches.first { it.id == "401879222" }
        assertEquals(MatchState.FullTime, che.state)
        assertEquals("363", che.home.club.id)
        assertEquals(2, che.home.score)
        assertEquals(1, che.away.score)
        assertEquals("Chelsea", che.home.club.shortName)
        assertEquals(Instant.parse("2026-12-02T19:30:00Z"), che.kickoff)
        assertEquals("FT", che.clock)
        assertEquals(90, che.minute)
        val goals = che.events.filter { it.isGoal }
        assertEquals(3, goals.size)
        assertTrue(che.events.any { it.kind == EventKind.YellowCard })

        val hul = matches.first { it.id == "401879220" }
        val pen = hul.events.first { it.kind == EventKind.PenaltyGoal }
        assertEquals("306", pen.clubId)
        assertEquals("45'+10'", pen.minuteLabel)
        assertEquals(55, pen.minute)
    }

    @Test
    fun `event keys are unique and stable`() {
        val board = load<ScoreboardDto>("scoreboard_20261202.json")
        for (m in board.events.mapNotNull(Mappers::match)) {
            val keys = m.events.map { it.key }
            assertEquals(keys.size, keys.toSet().size)
        }
        val again = load<ScoreboardDto>("scoreboard_20261202.json").events.mapNotNull(Mappers::match)
        assertEquals(
            board.events.mapNotNull(Mappers::match).flatMap { m -> m.events.map { it.key } },
            again.flatMap { m -> m.events.map { it.key } },
        )
    }

    @Test
    fun `scheduled matches have no score and keep the season calendar`() {
        val board = load<ScoreboardDto>("scoreboard_20261205.json")
        val m = Mappers.match(board.events.first())!!
        assertEquals(MatchState.Scheduled, m.state)
        assertNull(m.home.score)
        assertNull(m.clock)
        assertEquals(0, m.minute)
        assertTrue(board.leagues.first().calendar.size > 30)
    }

    @Test
    fun `summary maps timeline, stats and line-ups`() {
        val detail = Mappers.detail(load<SummaryDto>("summary_ars_mnc.json"))!!
        assertEquals(MatchState.FullTime, detail.match.state)
        assertEquals("359", detail.match.home.club.id)

        val goals = detail.keyEvents.filter { it.isGoal }
        assertEquals(listOf("Erling Haaland", "Kai Havertz", "Enzo Fernández", "Jurriën Timber"), goals.map { it.player })
        assertEquals("Josko Gvardiol", goals.first().secondary)
        assertEquals(EventKind.Kickoff, detail.keyEvents.first().kind)
        assertTrue(detail.keyEvents.any { it.kind == EventKind.HalfTime && it.minuteLabel == "HT" })
        val sub = detail.keyEvents.first { it.kind == EventKind.Substitution }
        assertEquals("Piero Hincapié", sub.player)
        assertEquals("Riccardo Calafiori", sub.secondary)

        val possession = detail.stats.first { it.label == "Possession" }
        assertEquals(55.8, possession.home, 0.01)
        assertEquals(44.2, possession.away, 0.01)
        assertTrue(detail.stats.none { it.label == "Red cards" })

        val home = detail.homeLineup!!
        assertEquals("4-2-3-1", home.formation)
        assertEquals(11, home.starters.size)
        assertTrue(home.players.first { it.shortName == "Calafiori" }.subbedOut)
        assertTrue(home.players.first { it.shortName == "Hincapié" }.subbedIn)
        assertEquals(60243, detail.attendance)
    }

    @Test
    fun `pitch rows follow the formation, left to right`() {
        val detail = Mappers.detail(load<SummaryDto>("summary_ars_mnc.json"))!!
        val rows = Mappers.pitchRows(detail.homeLineup!!)
        assertEquals(listOf(1, 4, 2, 3, 1), rows.map { it.size })
        assertEquals("G", rows[0][0].position)
        assertEquals(listOf("LB", "CD-L", "CD-R", "RB"), rows[1].map { it.position })
        assertEquals(listOf("LM", "RM"), rows[2].map { it.position })
        assertEquals(listOf("AM-L", "AM", "AM-R"), rows[3].map { it.position })
        assertEquals("F", rows[4][0].position)
    }

    @Test
    fun `standings map zones and goal difference`() {
        val rows = Mappers.standings(load<StandingsDto>("standings.json"))
        assertEquals(20, rows.size)
        val top = rows.first()
        assertEquals(1, top.rank)
        assertEquals("359", top.club.id)
        assertEquals(30, top.points)
        assertEquals(13, top.played)
        assertEquals(10, top.goalDifference)
        assertEquals(Zone.ChampionsLeague, top.zone)
        assertEquals(Zone.EuropaLeague, rows[4].zone)
        assertEquals(Zone.Relegation, rows.last().zone)
        assertEquals(Zone.None, rows[10].zone)
    }

    @Test
    fun `helpers`() {
        assertEquals(47, Mappers.parseMinute("45'+2'"))
        assertEquals(83, Mappers.parseMinute("83'"))
        assertEquals("E. Fernández", shortPlayer("Enzo Fernández"))
        assertEquals("K. De Bruyne", shortPlayer("Kevin De Bruyne"))
        assertEquals("Vitinha", shortPlayer("Vitinha"))
        assertNotNull(Mappers.parseInstant("2026-12-05T12:30Z"))
    }
}
