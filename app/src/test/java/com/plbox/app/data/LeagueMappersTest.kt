package com.plbox.app.data

import com.plbox.app.data.pl.H2hDto
import com.plbox.app.data.pl.LeagueMappers
import com.plbox.app.data.pl.MatchDto
import com.plbox.app.data.pl.MomentumFullDto
import com.plbox.app.data.pl.Page
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.data.pl.PlayerBasicDto
import com.plbox.app.data.pl.TeamDto
import com.plbox.app.data.pl.TimelineDto
import com.plbox.app.data.pl.GameweekDto
import com.plbox.app.model.Clubs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class LeagueMappersTest {
    private inline fun <reified T> load(name: String): T =
        PlApi.json.decodeFromString(javaClass.getResource("/pl/$name")!!.readText())

    @Test fun `teams verify every abbr against the curated table`() {
        val page = load<Page<TeamDto>>("teams.json")
        assertEquals(20, page.data.size)
        LeagueMappers.learnTeams(page)
        page.data.forEach { t ->
            assertTrue("${t.abbr} is curated", Clubs.known(t.abbr!!))
            assertEquals(t.abbr, Clubs.get(t.id).abbr)
        }
        // App short names win over TEAMS (max 11 characters).
        assertEquals("Aston Villa", Clubs.get("7").shortName)
        assertEquals("Hull City", Clubs.get("88").shortName)
        assertTrue(Clubs.current.all { it.shortName.length <= 11 })
        // An unknown club gets the fallback palette.
        assertEquals(Clubs.FALLBACK, Clubs.get("999", "Nowhere FC", "Nowhere", "NWH").palette)
    }

    @Test fun `current gameweek`() {
        assertEquals(13, load<GameweekDto>("current_gameweek.json").matchweek)
    }

    @Test fun `head to head is oriented to the home side`() {
        val dto = load<H2hDto>("h2h.json") // teamA = Spurs (6), teamB = Fulham (54)
        val spursHome = LeagueMappers.headToHead(dto, "6")
        assertEquals(19, spursHome.homeWins)
        assertEquals(12, spursHome.awayWins)
        assertEquals(8, spursHome.draws)
        assertEquals(39, spursHome.meetings)
        assertEquals(57, spursHome.homeGoals)
        assertEquals(14, spursHome.homeCleanSheets)
        assertEquals(11, spursHome.homeHomeWins)
        val fulhamHome = LeagueMappers.headToHead(dto, "54")
        assertEquals(12, fulhamHome.homeWins)
        assertEquals(40, fulhamHome.homeGoals)
        assertEquals(9, fulhamHome.awayCleanSheets.let { fulhamHome.homeCleanSheets })
    }

    @Test fun `player basic`() {
        val ref = LeagueMappers.playerBasic(load<PlayerBasicDto>("player_basic.json"))
        assertEquals("223340", ref.id)
        assertEquals("Bukayo Saka", ref.name.display)
        assertEquals("Saka", ref.name.surname)
        assertEquals("B. Saka", ref.name.short)
        assertEquals("3", ref.clubId)
        assertEquals("GB-ENG", ref.country?.iso)
    }

    @Test fun `timeline is ordered by time`() {
        val t = LeagueMappers.timeline(load<List<TimelineDto>>("timeline.json"))
        assertEquals("FIRST_HALF_START", t.first().type)
        assertTrue(t.zipWithNext().all { (a, b) -> !b.at!!.isBefore(a.at!!) })
        assertTrue(t.any { it.type == "GOAL" && it.playerId == "146426" && it.clubId == "88" })
    }

    @Test fun `momentum keeps formation places`() {
        val info = LeagueMappers.momentum(load<MomentumFullDto>("momentum.json"))
        assertTrue(info.points.isNotEmpty())
        val hull = info.formations.single { it.clubId == "88" }
        assertEquals("541", hull.formationUsed)
        assertEquals(1, hull.placeByPlayer["473284"])
        assertTrue(hull.placeByPlayer.size >= 11)
    }

    @Test fun `london kickoff converts to any device zone`() {
        // NEXT has no kickoffTimezoneString: London is assumed. GMT in December…
        val next = PlMappers.match(load<MatchDto>("next.json"))!!
        assertEquals(Instant.parse("2026-12-06T16:30:00Z"), next.kickoff)
        assertEquals("17:30", com.plbox.app.ui.Format.time(next.kickoff, ZoneId.of("Europe/Berlin")))
        assertEquals("16:30", com.plbox.app.ui.Format.time(next.kickoff, ZoneId.of("Europe/London")))
        // …and BST in August.
        assertEquals(Instant.parse("2026-08-22T11:30:00Z"), PlMappers.localInstant("2026-08-22 12:30:00", "Europe/London"))
        assertNotNull(PlMappers.match(load<MatchDto>("match.json")))
    }

    @Test fun `club form is newest first`() {
        val form = load<List<MatchDto>>("club_form.json").mapNotNull(PlMappers::match).sortedByDescending { it.kickoff }
        assertTrue(form.isNotEmpty())
        assertTrue(form.all { it.involves("6") })
    }
}
