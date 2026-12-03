package com.plbox.app.data

import com.plbox.app.data.pl.CommentaryDto
import com.plbox.app.data.pl.EventsDto
import com.plbox.app.data.pl.LeagueMappers
import com.plbox.app.data.pl.MatchDto
import com.plbox.app.data.pl.MomentumFullDto
import com.plbox.app.data.pl.Page
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.data.pl.PreviewDto
import com.plbox.app.data.pl.StandingsDto
import com.plbox.app.model.Clubs
import com.plbox.app.model.EventKind
import com.plbox.app.model.Half
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.MatchPeriod
import com.plbox.app.model.MatchState
import com.plbox.app.model.PositionChange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class DeriveTest {
    private inline fun <reified T> load(name: String): T =
        PlApi.json.decodeFromString(javaClass.getResource("/pl/$name")!!.readText())

    private val now by lazy { PlMappers.table(load<StandingsDto>("standings.json")) }
    private val before by lazy { PlMappers.table(load<StandingsDto>("mw12_standings.json")) }
    private fun id(abbr: String) = Clubs.current.single { it.abbr == abbr }.id

    @Test fun `table movement compares with the previous matchweek`() {
        assertEquals(13, now.matchweek)
        assertEquals(12, before.matchweek)
        val moves = Derive.movement(now, before)
        assertEquals(20, moves.size)
        assertEquals(0, moves[id("ARS")])
        assertEquals(3, moves[id("CHE")])
        assertEquals(-3, moves[id("TOT")])
        assertEquals(2, moves[id("COV")])
        assertEquals(-1, moves[id("BHA")])
        val table = Derive.withMovement(now, before)
        assertEquals(3, table.rows.single { it.club.abbr == "NEW" }.movement)
    }

    @Test fun `no Europa zone`() {
        assertTrue(now.rows.none { it.zone.name.contains("Europa") || it.zone.name.contains("Conference") })
        assertEquals(4, now.rows.count { it.zone.name == "ChampionsLeague" })
        assertEquals(3, now.rows.count { it.zone.name == "Relegation" })
    }

    @Test fun `big game is the unplayed match with the lowest position sum`() {
        val week = load<Page<MatchDto>>("matchweek14.json").data.mapNotNull(PlMappers::match)
        val big = Derive.bigGame(week, now)!!
        assertEquals("2645327", big.match.id) // Brentford (6th) v Man City (2nd)
        assertEquals(6, big.homePosition)
        assertEquals(2, big.awayPosition)
        assertTrue(big.bothTopEight)
        // Excluding the hero's match moves on to the next one.
        assertEquals("2645328", Derive.bigGame(week, now, exclude = setOf("2645327"))!!.match.id)
        assertNull(Derive.bigGame(week, null))
    }

    @Test fun `xG per game`() {
        assertEquals(1.5, Derive.xgPerGame(19.5, 13)!!, 1e-9)
        assertNull(Derive.xgPerGame(19.5, 0))
        assertNull(Derive.xgPerGame(null, 13))
    }

    @Test fun `previous meetings exclude the match itself`() {
        val preview = PlMappers.preview(load<PreviewDto>("preview.json"), "6")
        val first = preview.previousMeetings.first()
        // The feed lists the match itself once it is played: simulate that.
        val withSelf = preview.copy(previousMeetings = listOf(first.copy(id = "2645324")) + preview.previousMeetings)
        val meetings = Derive.previousMeetings(withSelf, "2645324")
        assertTrue(meetings.none { it.id == "2645324" })
        assertEquals(5, meetings.size)
        assertEquals(meetings.sortedByDescending { it.kickoff }, meetings)
        assertEquals(2, Derive.previousMeetings(withSelf, "2645324", max = 2).size)
    }

    private fun card(kind: EventKind, player: String, minute: Int, half: Half = Half.Second) =
        MatchEvent("${kind.name.lowercase()}:6:$player:$minute", kind, half, minute, "6", player, null)

    @Test fun `second yellows are derived`() {
        val events = listOf(
            card(EventKind.YellowCard, "1", 20, Half.First),
            card(EventKind.YellowCard, "2", 30, Half.First),
            card(EventKind.YellowCard, "1", 70),
            card(EventKind.RedCard, "1", 70),
            card(EventKind.RedCard, "2", 80),
        )
        val out = Derive.withSecondYellows(events)
        assertEquals(listOf(EventKind.YellowCard, EventKind.YellowCard, EventKind.SecondYellow, EventKind.RedCard), out.map { it.kind })
        // Player 2's red after one earlier yellow is a straight red.
        assertEquals("2", out.last().playerId)
        // The feed's own second-yellow kind swallows the paired red too.
        val feed = Derive.withSecondYellows(listOf(card(EventKind.YellowCard, "3", 10), card(EventKind.RedCard, "3", 55), card(EventKind.SecondYellow, "3", 55)))
        assertEquals(listOf(EventKind.YellowCard, EventKind.SecondYellow), feed.map { it.kind })
        // The recorded match has no second yellows.
        val real = PlMappers.events(load<EventsDto>("events.json"), "88", "1")
        assertEquals(real.filter { it.isCard }.map { it.kind }, Derive.withSecondYellows(real).filter { it.isCard }.map { it.kind })
    }

    @Test fun `commentary minute comes from the period starts`() {
        val info = LeagueMappers.momentum(load<MomentumFullDto>("momentum.json"))
        assertEquals(2, info.periods.size)
        assertEquals(Instant.parse("2026-08-22T11:30:07Z"), info.periods[0].start)
        assertEquals(2, info.periods[0].injuryMinutes)
        val entries = PlMappers.commentary(load<Page<CommentaryDto>>("commentary.json").data)
        var checked = 0
        entries.forEach { c ->
            val feed = c.time?.takeIf { t -> t.any(Char::isDigit) } ?: return@forEach
            assertEquals(c.text, feed, Derive.commentaryMinute(c.at, info.periods))
            checked++
        }
        assertTrue(checked > 10)
        // Before kick-off: no minute (the row shows the clock time).
        assertNull(Derive.commentaryMinute(entries.first().at, info.periods))
    }

    @Test fun `commentary minute formats stoppage time`() {
        val p1 = MatchPeriod(1, Instant.parse("2026-12-03T20:00:00Z"), Instant.parse("2026-12-03T20:48:00Z"), 3)
        val p2 = MatchPeriod(2, Instant.parse("2026-12-03T21:03:00Z"), null, null)
        val ps = listOf(p1, p2)
        assertEquals("1'", Derive.commentaryMinute(Instant.parse("2026-12-03T20:00:10Z"), ps))
        assertEquals("45'", Derive.commentaryMinute(Instant.parse("2026-12-03T20:44:59Z"), ps))
        assertEquals("45+2'", Derive.commentaryMinute(Instant.parse("2026-12-03T20:46:30Z"), ps))
        assertNull(Derive.commentaryMinute(Instant.parse("2026-12-03T20:55:00Z"), ps)) // the break
        assertEquals("46'", Derive.commentaryMinute(Instant.parse("2026-12-03T21:03:20Z"), ps))
        assertEquals("90+4'", Derive.commentaryMinute(Instant.parse("2026-12-03T21:51:30Z"), ps))
    }

    @Test fun `matchweek summary`() {
        val week = load<Page<MatchDto>>("matchweek12.json").data.mapNotNull(PlMappers::match)
        val s = Derive.summary(12, week)
        assertEquals(10, s.played)
        assertEquals(0, s.toCome)
        assertEquals(week.sumOf { it.home.score!! + it.away.score!! }, s.goals)
        assertEquals(week.sumOf { it.home.redCards + it.away.redCards }, s.redCards)
        val margin = week.maxOf { kotlin.math.abs(it.home.score!! - it.away.score!!) }
        assertEquals(margin, kotlin.math.abs(s.biggestWin!!.home.score!! - s.biggestWin!!.away.score!!))
        assertTrue(s.first!! <= s.last!!)
        val mw13 = Derive.summary(13, load<Page<MatchDto>>("matchweek13.json").data.mapNotNull(PlMappers::match))
        assertEquals(1, mw13.toCome)
        assertEquals(9, mw13.played)
    }

    @Test fun `position change after full time`() {
        val atKickoff = before.rows.single { it.club.abbr == "CHE" }
        val after = now.rows.single { it.club.abbr == "CHE" }
        assertEquals(PositionChange.Up(8, 3), Derive.positionChange(atKickoff, after))
        // Nothing until `played` goes up.
        assertNull(Derive.positionChange(atKickoff, atKickoff))
        val eve = Derive.positionChange(before.rows.single { it.club.abbr == "EVE" }, now.rows.single { it.club.abbr == "EVE" })
        assertTrue(eve is PositionChange.Down)
        // Spurs had not played their matchweek 13 match yet: no change to report.
        assertNull(Derive.positionChange(before.rows.single { it.club.abbr == "TOT" }, now.rows.single { it.club.abbr == "TOT" }))
    }

    @Test fun `club ranks share ties and average over twenty`() {
        val rows = LeagueMappers.clubLeaders(load("club_lb.json"))
        assertEquals(20, rows.size)
        val goals = Derive.ranks(rows, "goals")
        assertEquals(1, goals[rows.maxBy { it["goals"]!! }.club.id])
        val conceded = Derive.ranks(rows, "goalsConceded", ascending = true)
        assertEquals(1, conceded[rows.minBy { it["goalsConceded"]!! }.club.id])
        val avg = Derive.leagueAverage(rows, "goals")!!
        assertEquals(rows.sumOf { it["goals"]!! } / 20, avg, 1e-9)
        assertEquals(86, Derive.minutesPer(1032.0, 12.0))
        assertNull(Derive.minutesPer(900.0, 0.0))
        assertEquals(88, Derive.passAccuracy(440.0, 500.0))
        assertFalse(rows.any { it.club.palette == Clubs.FALLBACK })
    }

    @Test fun `gap to leader`() {
        assertEquals(0, Derive.gapToLeader(now, id("ARS")))
        val leader = now.rows.first().overall.points
        assertEquals(leader - now.rows.single { it.club.abbr == "TOT" }.overall.points, Derive.gapToLeader(now, id("TOT")))
    }

    @Test fun `states in the fixtures`() {
        val mw13 = load<Page<MatchDto>>("matchweek13.json").data.mapNotNull(PlMappers::match)
        assertEquals(MatchState.Scheduled, mw13.single { it.id == "2645324" }.state)
    }
}
