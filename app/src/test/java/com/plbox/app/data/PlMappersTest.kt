package com.plbox.app.data

import com.plbox.app.data.pl.AwardsDto
import com.plbox.app.data.pl.CommentaryDto
import com.plbox.app.data.pl.ContentPageDto
import com.plbox.app.data.pl.EventsDto
import com.plbox.app.data.pl.LeaderDto
import com.plbox.app.data.pl.LineupsDto
import com.plbox.app.data.pl.MatchDto
import com.plbox.app.data.pl.MomentumDto
import com.plbox.app.data.pl.OfficialsDto
import com.plbox.app.data.pl.Page
import com.plbox.app.data.pl.PersonDto
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.data.pl.PreviewDto
import com.plbox.app.data.pl.SideStatsDto
import com.plbox.app.data.pl.SquadDto
import com.plbox.app.data.pl.StandingsDto
import com.plbox.app.data.pl.TeamFormDto
import com.plbox.app.model.AwardKind
import com.plbox.app.model.EventKind
import com.plbox.app.model.Half
import com.plbox.app.model.MatchState
import com.plbox.app.model.NewsKind
import com.plbox.app.model.Position
import com.plbox.app.model.Zone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.YearMonth

class PlMappersTest {

    private inline fun <reified T> load(name: String): T =
        PlApi.json.decodeFromString(javaClass.getResource("/pl/$name")!!.readText())

    private val hullUnited by lazy { PlMappers.match(load<MatchDto>("match.json"))!! }

    @Test fun `match header`() {
        val m = hullUnited
        assertEquals("2645198", m.id)
        assertEquals(1, m.matchweek)
        // 12:30 BST.
        assertEquals(Instant.parse("2026-08-22T11:30:00Z"), m.kickoff)
        assertEquals(MatchState.FullTime, m.state)
        assertEquals("88", m.home.club.id)
        assertEquals("Hull City", m.home.club.shortName)
        assertEquals(2, m.home.score)
        assertEquals(0, m.away.score)
        assertEquals(2, m.home.halfTimeScore)
        assertEquals(24470, m.attendance)
        assertEquals("MKM Stadium, Hull", m.venue)
        assertEquals(90, m.minute)
    }

    @Test fun `periods map to states`() {
        assertEquals(MatchState.Scheduled, PlMappers.state("PreMatch", null))
        assertEquals(MatchState.Live, PlMappers.state("FirstHalf", null))
        assertEquals(MatchState.HalfTime, PlMappers.state("HalfTime", null))
        assertEquals(MatchState.Live, PlMappers.state("SecondHalf", null))
        assertEquals(MatchState.FullTime, PlMappers.state("FullTime", "NormalResult"))
        assertEquals(MatchState.Postponed, PlMappers.state("PreMatch", "Postponed"))
        assertEquals(47, PlMappers.clock("45+2"))
        assertEquals(63, PlMappers.clock("63'"))
        assertNull(PlMappers.clock(" "))
    }

    @Test fun `scheduled matches have no score`() {
        val week = load<Page<MatchDto>>("matchweek13.json").data.mapNotNull(PlMappers::match)
        assertEquals(10, week.size)
        val spursFulham = week.single { it.id == "2645324" }
        assertEquals(MatchState.Scheduled, spursFulham.state)
        assertNull(spursFulham.home.score)
        assertEquals(Instant.parse("2026-12-03T20:00:00Z"), spursFulham.kickoff)
    }

    @Test fun `an abandoned match keeps its score and the minute play stopped`() {
        val dto = load<Page<MatchDto>>("matchweek13.json").data.single { it.matchId == "2645324" }
        val m = PlMappers.match(dto.copy(
            period = "SecondHalf", clock = "67", resultType = "Abandoned",
            homeTeam = dto.homeTeam.copy(score = 1), awayTeam = dto.awayTeam.copy(score = 0),
        ))!!
        assertEquals(MatchState.Postponed, m.state)
        assertTrue(m.abandoned)
        assertTrue(m.started)
        assertEquals(1 to 0, m.abandonedScore)
        assertEquals("67'", m.stoppedAt)
        assertNull(m.clockLabel)
    }

    @Test fun `a suspended match stays live in its half`() {
        val dto = load<Page<MatchDto>>("matchweek13.json").data.single { it.matchId == "2645324" }
        val m = PlMappers.match(dto.copy(
            period = "SecondHalf", clock = "58", resultType = "Suspended",
            homeTeam = dto.homeTeam.copy(score = 1), awayTeam = dto.awayTeam.copy(score = 1),
        ))!!
        assertEquals(MatchState.Live, m.state)
        assertTrue(m.suspended)
        assertEquals(false, m.abandoned)
        assertEquals(Half.Second, m.half)
        assertEquals("58'", m.stoppedAt)
        assertEquals(1, m.home.score)
        // A normal second half is neither.
        val live = PlMappers.match(dto.copy(period = "SecondHalf", clock = "58"))!!
        assertEquals(false, live.suspended)
        assertNull(live.stoppedAt)
        // A plain postponement has no score and is not abandoned.
        val off = PlMappers.match(dto.copy(resultType = "Postponed"))!!
        assertEquals(false, off.abandoned)
        assertNull(off.home.score)
    }

    @Test fun `season page parses`() {
        val page = load<Page<MatchDto>>("season_page0.json")
        assertEquals(100, page.data.mapNotNull(PlMappers::match).size)
        assertNotNull(page.pagination?.next)
    }

    @Test fun `events in order with names from line-ups`() {
        val events = PlMappers.events(load<EventsDto>("events.json"), "88", "1")
        val goals = events.filter { it.isGoal }
        assertEquals(2, goals.size)
        assertTrue(goals.all { it.clubId == "88" })
        assertEquals("146426", goals.first().playerId)
        assertEquals("17'", goals.first().label)
        val card = events.first { it.kind == EventKind.YellowCard }
        assertEquals("1", card.clubId)
        assertEquals(34, card.minute)
        // Sorted by half, then minute.
        assertEquals(events.sortedWith(compareBy({ it.half }, { it.minute })), events)
        val sub = events.first { it.kind == EventKind.Substitution }
        assertNotNull(sub.playerId)
        assertNotNull(sub.otherId)
    }

    @Test fun `stoppage time labels`() {
        assertEquals("45+2'", com.plbox.app.model.minuteLabel(Half.First, 47))
        assertEquals("90+4'", com.plbox.app.model.minuteLabel(Half.Second, 94))
        assertEquals("88'", com.plbox.app.model.minuteLabel(Half.Second, 88))
    }

    @Test fun `line-ups form lines goalkeeper first, left to right`() {
        val dto = load<LineupsDto>("lineups.json")
        val hull = PlMappers.lineup(dto.home!!, "88")!!
        assertEquals("5-4-1", hull.formation)
        assertEquals(listOf(1, 5, 4, 1), hull.lines.map { it.size })
        assertEquals(Position.Goalkeeper, hull.lines.first().single().ref.position)
        assertEquals(11, hull.starters.size)
        assertEquals(9, hull.bench.size)
        // The feed sends the right back (Coyle, #2, captain) first; flipped, he ends the back line.
        val rightBack = hull.lines[1].last()
        assertEquals("193278", rightBack.ref.id)
        assertTrue(rightBack.captain)
        assertEquals(2, rightBack.ref.shirt)
        assertEquals("Jakirovic", hull.manager?.last)
    }

    @Test fun `match stats`() {
        val stats = PlMappers.stats(load<List<SideStatsDto>>("stats.json"), "88")
        val possession = stats.first { it.key == "possessionPercentage" }
        assertEquals(100.0, possession.home + possession.away, 0.5)
        assertTrue(stats.any { it.key == "expectedGoals" })
        val accuracy = stats.first { it.key == "passAccuracy" }
        assertTrue(accuracy.home in 1.0..100.0)
        // Hull were at home: the away side is Man Utd.
        val shots = stats.first { it.key == "totalScoringAtt" }
        assertTrue(shots.home > 0 && shots.away > 0)
    }

    @Test fun `momentum is ordered by half and minute`() {
        val points = PlMappers.momentum(load<MomentumDto>("momentum.json"))
        assertTrue(points.size > 60)
        assertEquals(Half.First, points.first().half)
        assertEquals(Half.Second, points.last().half)
        assertEquals(points.sortedWith(compareBy({ it.half }, { it.minute })), points)
    }

    @Test fun `officials and commentary`() {
        val officials = PlMappers.officials(load<OfficialsDto>("officials.json"))
        assertEquals("Darren England", officials.first { it.role == "Referee" }.name)
        val lines = PlMappers.commentary(load<Page<CommentaryDto>>("commentary.json").data)
        assertTrue(lines.isNotEmpty())
        assertTrue(lines.none { it.text.any { c -> c in '؀'..'ۿ' } })
    }

    @Test fun `preview head to head follows the home side`() {
        // Spurs (6) host Arsenal (3).
        val p = PlMappers.preview(load<PreviewDto>("preview.json"), homeId = "6")
        val h2h = p.headToHead!!
        assertEquals(15, h2h.homeWins)
        assertEquals(29, h2h.awayWins)
        assertEquals(24, h2h.draws)
        assertEquals(1, p.away!!.position)
        assertTrue(p.previousMeetings.isNotEmpty())
        assertTrue(p.previousMeetings.zipWithNext().all { (a, b) -> a.kickoff >= b.kickoff })
    }

    @Test fun `table with zones and form`() {
        val forms = load<List<TeamFormDto>>("teamform.json").map(PlMappers::clubForm).associateBy { it.clubId }
        val table = PlMappers.table(load<StandingsDto>("standings.json"), forms)
        assertEquals(20, table.rows.size)
        assertEquals(13, table.matchweek)
        val top = table.rows.first()
        assertEquals("3", top.club.id)
        assertEquals(30, top.overall.points)
        assertEquals(Zone.ChampionsLeague, top.zone)
        assertEquals(Zone.Relegation, table.rows.last().zone)
        assertEquals(5, top.form.size)
        assertNotNull(top.next)
        assertEquals(top.overall.points, top.overall.won * 3 + top.overall.drawn)
    }

    @Test fun `squad players`() {
        val squad = load<SquadDto>("squad.json").players.map { PlMappers.player(it, clubId = "3") }
        assertTrue(squad.size > 20)
        val raya = squad.first { it.id == "154561" }
        assertEquals("David Raya", raya.ref.name.display)
        assertEquals(1, raya.ref.shirt)
        assertEquals(Position.Goalkeeper, raya.ref.position)
        assertEquals("ES", raya.ref.country?.iso)
        assertEquals("3", raya.ref.clubId)
        assertNotNull(raya.birth)
    }

    @Test fun `player profile`() {
        val dto = load<List<PersonDto>>("player.json").first()
        val haaland = PlMappers.player(dto, "223094")
        assertEquals("223094", haaland.id)
        assertEquals("Haaland", haaland.ref.name.last)
        assertEquals("43", haaland.ref.clubId)
        assertEquals("Striker", haaland.detailedPosition)
        assertEquals(194, haaland.heightCm)
        assertEquals(9, haaland.ref.shirt)
    }

    @Test fun `leaders share ranks on ties`() {
        val leaders = PlMappers.leaders(load<Page<LeaderDto>>("leaders.json").data, "goals")
        assertEquals(10, leaders.size)
        assertEquals("223094", leaders.first().player.id)
        assertEquals(1, leaders.first().rank)
        leaders.zipWithNext().forEach { (a, b) ->
            assertTrue(a.value >= b.value)
            if (a.value == b.value) assertEquals(a.rank, b.rank) else assertTrue(b.rank > a.rank)
        }
    }

    @Test fun `awards newest first`() {
        val awards = PlMappers.awards(load<AwardsDto>("awards.json"))
        assertTrue(awards.isNotEmpty())
        assertEquals(awards.sortedByDescending { it.month }.map { it.month }, awards.map { it.month })
        val august = awards.first { it.kind == AwardKind.PlayerOfTheMonth && it.month == YearMonth.of(2026, 8) }
        assertEquals("João Pedro", august.name.display)
        assertEquals("8", august.clubId)
        assertNotNull(august.photo)
        assertNull(awards.first { it.kind == AwardKind.ManagerOfTheMonth }.photo)
    }

    @Test fun `news items link to the PL site`() {
        val news = load<ContentPageDto>("news.json").content.mapNotNull(PlMappers::news)
        assertTrue(news.isNotEmpty())
        val first = news.first()
        assertEquals(NewsKind.Article, first.kind)
        assertTrue(first.url.startsWith("https://www.premierleague.com/en/news/${first.id}"))
        assertTrue(first.image!!.startsWith("https://resources.premierleague.pulselive.com/"))
        assertTrue('?' !in first.image!!)
        val video = load<ContentPageDto>("video.json").content.mapNotNull(PlMappers::news).first()
        assertEquals(NewsKind.Video, video.kind)
        assertTrue(video.url.contains("/en/video/"))
        assertNotNull(video.durationSeconds)
    }

    @Test fun `current matchweek`() {
        val week13 = load<Page<MatchDto>>("matchweek13.json").data.mapNotNull(PlMappers::match)
        val league = League(PlApi(okhttp3.OkHttpClient()))
        // Midweek round in progress (Spurs v Fulham still to come): matchweek 13.
        assertEquals(13, league.currentMatchweek(week13, Instant.parse("2026-12-03T12:00:00Z")))
    }
}
