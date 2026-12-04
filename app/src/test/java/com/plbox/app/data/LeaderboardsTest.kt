package com.plbox.app.data

import com.plbox.app.data.pl.AwardsDto
import com.plbox.app.data.pl.LeagueMappers
import com.plbox.app.data.pl.LeaderDto
import com.plbox.app.data.pl.Page
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.model.ClubLeader
import com.plbox.app.model.Leader
import com.plbox.app.model.PersonName
import com.plbox.app.model.PlayerRef
import com.plbox.app.model.Position
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

/** Stats tab derivations (design.md 3.4) on recorded CLUB_LB, PLAYER_LB and AWARDS. */
class LeaderboardsTest {

    private inline fun <reified T> load(name: String): T = PlApi.json.decodeFromString(javaClass.getResource("/pl/$name")!!.readText())

    private val clubs: List<ClubLeader> by lazy { LeagueMappers.clubLeaders(load("club_lb.json")) }

    private fun leader(rank: Int, value: Double, stats: Map<String, Double> = emptyMap()) =
        Leader(rank, PlayerRef("p$rank$value", PersonName("A", "B$rank", "A B$rank"), Position.Forward, "6"), value, stats)

    @Test fun `board routes`() {
        assertEquals(Board.Players(PlayerBoard.Goals), Board.parse(null))
        assertEquals(Board.Players(PlayerBoard.Goals), Board.parse("nonsense"))
        assertEquals(Board.Players(PlayerBoard.Assists), Board.parse("assists"))
        assertEquals(Board.Players(PlayerBoard.Assists), Board.parse("goal_assists"))
        assertEquals(Board.Players(PlayerBoard.RedCards), Board.parse("total_red_cards"))
        assertEquals(Board.Players(PlayerBoard.Chances), Board.parse("key_passes_attempt_assists"))
        assertEquals(Board.Clubs(ClubBoard.Goals), Board.parse("clubs"))
        assertEquals(Board.Clubs(ClubBoard.ExpectedGoals), Board.parse("clubs:xg"))
        assertEquals(Board.Clubs(ClubBoard.ExpectedGoals), Board.parse("clubs-xg"))
        assertEquals(Board.Clubs(ClubBoard.Possession), Board.parse("clubs:possessionPercentage"))
        // Round trip.
        (PlayerBoard.entries.map(Board::Players) + ClubBoard.entries.map(Board::Clubs)).forEach { assertEquals(it, Board.parse(it.route)) }
    }

    @Test fun `player board ranks, ties and the podium`() {
        val rows = PlMappers.leaders(load<Page<LeaderDto>>("leaders.json").data, "goals")
        val visible = BoardMath.visible(rows)
        assertEquals("Erling Haaland", visible.first().player.name.display)
        assertTrue(BoardMath.hasPodium(visible))
        val ranks = visible.map { it.rank }
        assertEquals("1", BoardMath.rankLabel(1, ranks))
        // Six players share 3rd on 6 goals.
        val third = visible.filter { it.value == 6.0 }
        assertTrue(third.size > 1)
        assertEquals("=${third.first().rank}", BoardMath.rankLabel(third.first().rank, ranks))
        assertEquals("1 every 105'", BoardMath.secondary(PlayerBoard.Goals, visible.first()))
        assertEquals("13 apps · 1,160'", BoardMath.secondary(PlayerBoard.Shots, visible.first()))
    }

    @Test fun `boards of zeros are empty and need three for a podium`() {
        val rows = listOf(leader(1, 2.0), leader(2, 1.0), leader(3, 0.0), leader(3, 0.0))
        assertEquals(2, BoardMath.visible(rows).size)
        assertFalse(BoardMath.hasPodium(rows))
        assertTrue(BoardMath.visible(listOf(leader(1, 0.0))).isEmpty())
        assertNull(BoardMath.secondary(PlayerBoard.Goals, leader(1, 0.0, mapOf("timePlayed" to 90.0))))
        assertEquals("1 app", BoardMath.secondary(PlayerBoard.Saves, leader(1, 3.0, mapOf("appearances" to 1.0))))
        assertEquals(0.5f, BoardMath.fraction(5.0, 10.0))
        assertEquals(0f, BoardMath.fraction(5.0, 0.0))
    }

    @Test fun `club goals, joint first`() {
        val rows = BoardMath.clubRows(clubs, ClubBoard.Goals)
        assertEquals(20, rows.size)
        assertEquals(listOf("BHA", "MCI", "BRE"), rows.take(3).map { it.club.abbr })
        assertEquals(listOf(1, 1, 3), rows.take(3).map { it.rank })
        assertTrue(rows[0].tied && rows[1].tied)
        assertFalse(rows[2].tied)
        assertEquals(17.8, BoardMath.leagueAverage(clubs, ClubBoard.Goals)!!, 0.001)
    }

    @Test fun `fewest conceded sorts ascending and its bar is best over value`() {
        val rows = BoardMath.clubRows(clubs, ClubBoard.FewestConceded)
        assertEquals(listOf("ARS", "BHA"), rows.take(2).map { it.club.abbr })
        assertEquals(listOf(1, 1, 3, 3), rows.take(4).map { it.rank })
        assertEquals(1f, BoardMath.clubFraction(ClubBoard.FewestConceded, 10.0, 10.0))
        assertEquals(0.5f, BoardMath.clubFraction(ClubBoard.FewestConceded, 20.0, 10.0))
        assertEquals(0.5f, BoardMath.clubFraction(ClubBoard.Goals, 13.0, 26.0))
    }

    @Test fun `percent and decimal boards format and tie on what they print`() {
        assertEquals("62.4%", ClubBoard.Possession.format(62.4))
        assertEquals("88.0%", ClubBoard.PassAccuracy.format(88.04))
        assertEquals("24.5", ClubBoard.ExpectedGoals.format(24.5044))
        assertEquals("26", ClubBoard.Goals.format(26.0))
        val possession = BoardMath.clubRows(clubs, ClubBoard.Possession)
        assertEquals("TOT", possession.first().club.abbr)
        val xg = BoardMath.clubRows(clubs, ClubBoard.ExpectedGoals)
        assertEquals(listOf("BHA", "LIV", "BOU"), xg.take(3).map { it.club.abbr })
        // Liverpool 24.44 and Bournemouth 24.37 both print "24.4": joint second.
        assertEquals(listOf(1, 2, 2), xg.take(3).map { it.rank })
        assertTrue(ClubBoard.Goals.finishing && ClubBoard.ExpectedGoals.finishing && !ClubBoard.Shots.finishing)
    }

    @Test fun `finishing, goals against xG, best finishers first`() {
        val rows = BoardMath.finishing(clubs)
        assertEquals(20, rows.size)
        assertEquals("CHE", rows.first().club.abbr)
        assertEquals(6.36, rows.first().diff, 0.01)
        assertEquals("SUN", rows.last().club.abbr)
        assertTrue(rows.zipWithNext().all { (a, b) -> a.diff >= b.diff })
    }

    @Test fun `awards grouped by month with goal and save of the month`() {
        val months = BoardMath.awards(load<AwardsDto>("awards.json"))
        assertEquals(listOf(YearMonth.of(2026, 10), YearMonth.of(2026, 9), YearMonth.of(2026, 8)), months.map { it.month })
        val october = months.first()
        assertEquals("Nicolas Jackson", october.player.name.display)
        assertEquals("Roberto De Zerbi", october.manager?.name?.display)
        assertEquals("6", october.manager?.clubId)
        assertEquals("Diego Gómez", october.goal?.name?.display)
        assertEquals("Mike Penders", october.save?.name?.display)
        assertEquals(Position.Goalkeeper, october.save?.position)
        // Goal and Save of the Month winners are never shown as Player of the Month.
        assertEquals("Pascal Groß", months[1].player.name.display)
        assertEquals("João Pedro", months[2].player.name.display)
    }
}
