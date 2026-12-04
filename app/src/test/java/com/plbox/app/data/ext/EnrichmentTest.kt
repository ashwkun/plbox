package com.plbox.app.data.ext

import com.plbox.app.data.Replay
import com.plbox.app.data.pl.PlApi
import com.plbox.app.live.AlertFixtures
import com.plbox.app.model.Lineup
import com.plbox.app.model.LineupPlayer
import com.plbox.app.model.MatchState
import com.plbox.app.model.PersonName
import com.plbox.app.model.PlayerRef
import com.plbox.app.model.Position
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** E1–E3 mappers and rules against the recorded samples in `resources/ext/<source>/`. */
class EnrichmentTest {
    private fun text(path: String) = javaClass.getResource("/ext/$path")!!.readText()
    private fun game(name: String): Scores365.GameDto =
        PlApi.json.decodeFromString<Scores365.GameEnvelope>(text("365scores/$name")).game!!

    private val ft = "game_4741972_tot_ful_ft_20261203T2208Z.json"
    private val live15 = "game_4741972_tot_ful_live15min_ratings.json"
    private val match = AlertFixtures.match(state = MatchState.FullTime, home = 1, away = 1, clock = 90)
    private val live = AlertFixtures.match(state = MatchState.Live, home = 0, away = 0, clock = 15)

    private fun ref(id: String, last: String, shirt: Int, club: String) =
        PlayerRef(id, PersonName("X", last, "X $last"), Position.Midfielder, club, shirt = shirt)

    /** Just enough of the PL line-ups to map shirts: Bergvall #15 (sub) and Charles #19 (starter). */
    private val shirts = ShirtMap(
        Lineup("6", "4-3-3", emptyList(), listOf(LineupPlayer(ref("570526", "Bergvall", 15, "6"), false, false, null)), null),
        Lineup("54", "4-2-3-1", listOf(listOf(LineupPlayer(ref("463210", "Charles", 19, "54"), false, true, 6))), emptyList(), null),
    )

    // ---- E1 ratings ---------------------------------------------------------------------------------

    @Test fun `ratings at full time map shirts onto PL ids and star the higher best`() {
        val r = Scores365.ratings(game(ft), match, shirts)!!
        assertTrue(r.final)
        assertEquals("Ratings · 365Scores", r.caption)
        val bergvall = r["570526"]!!
        assertEquals(7.5, bergvall.rating!!, 0.001)
        assertEquals(46, bergvall.cameOn)
        assertTrue(bergvall.best)
        assertEquals("1 goal · 1 tackle won", bergvall.reason)
        val charles = r["463210"]!!
        assertEquals(7.9, charles.rating!!, 0.001)
        assertTrue(charles.reason!!.startsWith("4 key passes"))
        assertEquals(bergvall, r.top(home = true))
        assertEquals(charles, r.top(home = false))
        // The higher of the two hasHighestRanking players gets the star.
        assertTrue(r.isStarred("463210"))
        assertFalse(r.isStarred("570526"))
    }

    @Test fun `empty ratings (-1) are null and unused subs are left out`() {
        val r = Scores365.ratings(game(ft), match, shirts)!!
        val kulusevski = r.players.single { it.name == "Kulusevski" }
        assertNull(kulusevski.rating)
        assertEquals(84, kulusevski.cameOn)
        assertNull(r.players.firstOrNull { it.name == "Dubravka" })
        // Unmapped players keep 365Scores' short name.
        assertTrue(r.players.any { it.name == "Kinsky" && it.plId == null })
    }

    @Test fun `live ratings show from 15 minutes`() {
        val g = game(live15)
        val r = Scores365.ratings(g, live, shirts)!!
        assertFalse(r.final)
        assertEquals("Live ratings · 365Scores", r.caption)
        assertFalse(RatingRules.visible(3, 14.0, listOf(6.5)))
        assertTrue(RatingRules.visible(3, 15.0, listOf(6.5)))
        assertTrue(RatingRules.visible(4, null, listOf(6.5)))
    }

    @Test fun `ratings are never read before kick-off or while all are empty`() {
        assertFalse(RatingRules.readable(2))
        assertNull(Scores365.ratings(game("game_4741968_che_liv_pre.json"), match, ShirtMap.Empty))
        assertFalse(RatingRules.visible(3, 30.0, listOf(null, null)))
        assertNull(RatingRules.value(-1.0))
        assertEquals(6.1, RatingRules.value(6.1)!!, 0.0)
    }

    @Test fun `chip bands and one decimal`() {
        assertEquals(RatingBand.DeepGreen, RatingRules.band(8.0))
        assertEquals(RatingBand.Green, RatingRules.band(7.9))
        assertEquals(RatingBand.Green, RatingRules.band(7.0))
        assertEquals(RatingBand.Neutral, RatingRules.band(6.9))
        assertEquals(RatingBand.Neutral, RatingRules.band(6.0))
        assertEquals(RatingBand.Amber, RatingRules.band(5.9))
        assertEquals("7.5", RatingRules.format(7.5))
        assertEquals("8.0", RatingRules.format(8.0))
        assertEquals("6.1", RatingRules.format(6.06))
    }

    @Test fun `rating reason lists the two most telling stats`() {
        assertEquals("1 goal · 3 key passes", RatingRules.reason(mapOf(StatKind.KeyPasses to 3, StatKind.Goals to 1, StatKind.Tackles to 4)))
        assertEquals("4 saves", RatingRules.reason(mapOf(StatKind.Saves to 4, StatKind.Goals to 0)))
        assertEquals("1 key pass · 2 tackles won", RatingRules.reason(mapOf(StatKind.KeyPasses to 1, StatKind.Tackles to 2)))
        assertNull(RatingRules.reason(emptyMap()))
    }

    // ---- E2 UK TV -----------------------------------------------------------------------------------

    @Test fun `365Scores UK channels make Main Event primary, also Premier League`() {
        val ch = Scores365.ukChannels(game(live15))
        assertEquals(4, ch.size)
        val tv = TvRules.listing(ch, AlertFixtures.KICKOFF)!!
        assertEquals("Sky Sports Main Event", tv.primary)
        assertEquals("Sky Sports Premier League", tv.also)
        assertEquals("Sky Sports", tv.broadcaster)
        assertEquals("On Sky Sports Main Event · also Sky Sports Premier League", tv.line)
    }

    @Test fun `red button is never the also and unknown channels show nothing`() {
        val tv = TvRules.listing(listOf("Sky Sports Red Button", "Sky Sports Main Event"), AlertFixtures.KICKOFF)!!
        assertNull(tv.also)
        assertNull(TvRules.listing(listOf("Sky Sports Cricket", "NOW", "Some Channel"), AlertFixtures.KICKOFF))
        assertNull(TvRules.listing(emptyList(), AlertFixtures.KICKOFF))
        assertEquals("TNT Sports", TvRules.broadcaster("TNT Sports 1"))
        assertEquals("Prime Video", TvRules.broadcaster("Amazon Prime Video"))
        assertEquals("BBC", TvRules.broadcaster("BBC One"))
        assertNull(TvRules.broadcaster("Sky Sports F1"))
    }

    @Test fun `15-00 Saturday is a blackout, other Saturday slots are not`() {
        val sat3pm = Instant.parse("2026-12-05T15:00:00Z")
        assertTrue(TvRules.blackout(sat3pm))
        assertNull(TvRules.listing(listOf("Sky Sports Main Event"), sat3pm))
        assertFalse(TvRules.blackout(Instant.parse("2026-12-05T12:30:00Z")))
        // British Summer Time: 15:00 in London is 14:00 UTC.
        assertTrue(TvRules.blackout(Instant.parse("2026-08-22T14:00:00Z")))
    }

    @Test fun `LiveScore lists UK channels for a match from the season list`() {
        val env = PlApi.json.decodeFromString<LiveScoreTv.StageEnvelope>(text("livescore/date_soccer_20261205_epl.json"))
        val events = env.stages.flatMap { it.events }
        val cheLiv = AlertFixtures.match(state = MatchState.Scheduled, homeId = "8", awayId = "14", kickoff = Instant.parse("2026-12-05T12:30:00Z"), id = "x")
        val e = LiveScoreTv.find(events, cheLiv)!!
        assertEquals(listOf("TNT Sports 1"), LiveScoreTv.ukChannels(e))
        val tv = TvRules.listing(LiveScoreTv.ukChannels(e), cheLiv.kickoff)!!
        assertEquals("TNT Sports 1", tv.primary)
        assertEquals("TNT Sports", tv.broadcaster)
        // The scoreboard sample for Spurs v Fulham parses the same way.
        val sb = PlApi.json.decodeFromString<LiveScoreTv.EventDto>(text("livescore/scoreboard_1793668_tot_ful_pre.json"))
        assertEquals(listOf("Sky Sports Premier League"), LiveScoreTv.ukChannels(sb))
    }

    @Test fun `TV is dropped from full time on`() {
        assertTrue(MatchEnrich.tvShown(live))
        assertFalse(MatchEnrich.tvShown(match))
        assertFalse(MatchEnrich.tvShown(AlertFixtures.match(state = MatchState.Postponed)))
    }

    // ---- E3 shot map --------------------------------------------------------------------------------

    @Test fun `365Scores shots map sides, outcomes and xG`() {
        val map = Scores365.shots(game(ft), match, shirts)!!
        assertEquals("Shots · 365Scores", map.caption)
        assertEquals(21, map.shots.size)
        assertEquals(0.44, map.xg(true), 0.006)
        assertEquals(0.83, map.xg(false), 0.006)
        val goals = map.shots.filter { it.outcome == ShotOutcome.Goal }
        assertEquals(2, goals.size)
        val muniz = goals.first()
        assertFalse(muniz.home)
        assertEquals("21'", muniz.minute)
        assertEquals("Muniz 21' · xG 0.29 · Goal · right foot", map.describe(muniz))
        // Toward the goal Fulham attack: near the far end.
        assertTrue(muniz.x > 0.8f)
        val bergvall = goals.last()
        assertTrue(bergvall.home)
        assertEquals("570526", bergvall.plId)
        assertEquals("Bergvall", bergvall.name)
        // Sorted by match time.
        assertEquals(map.shots.sortedBy { it.order }, map.shots)
    }

    @Test fun `no shot means no shot map`() {
        assertNull(Scores365.shots(game("game_4741968_che_liv_pre.json"), match, ShirtMap.Empty))
    }

    @Test fun `added time minutes`() {
        assertEquals("45+2'" to 45.02, ShotRules.minute("45 + 2'"))
        assertEquals("45+2'" to 45.02, ShotRules.minute("45'+2'"))
        assertEquals("21'" to 21.0, ShotRules.minute("21'"))
        assertNull(ShotRules.minute(""))
        assertEquals("right foot", ShotRules.body("Right Foot"))
        assertEquals("header", ShotRules.body("Header"))
    }

    @Test fun `365Scores outcome ids`() {
        assertEquals(ShotOutcome.Goal, Scores365.outcome(Scores365.OutcomeDto(0, "Goal")))
        assertEquals(ShotOutcome.OffTarget, Scores365.outcome(Scores365.OutcomeDto(1, "Missed")))
        assertEquals(ShotOutcome.OnTarget, Scores365.outcome(Scores365.OutcomeDto(2, "Saved")))
        assertEquals(ShotOutcome.OffTarget, Scores365.outcome(Scores365.OutcomeDto(3, "Woodwork")))
        assertEquals(ShotOutcome.Blocked, Scores365.outcome(Scores365.OutcomeDto(4, "Blocked")))
    }

    @Test fun `ESPN plays fall back with the same orientation`() {
        val plays = PlApi.json.decodeFromString<EspnShots.PlaysDto>(text("espn/core_plays_401879322_page1_trimmed.json")).items
        val hulMun = AlertFixtures.match(state = MatchState.FullTime, homeId = "88", awayId = "1", id = "y")
        val map = EspnShots.map(plays, hulMun, ShirtMap.Empty)!!
        assertEquals("Shots · ESPN", map.caption)
        val goals = map.shots.filter { it.outcome == ShotOutcome.Goal }
        assertEquals(2, goals.size)
        assertTrue(goals.all { it.home })
        assertEquals("Ajayi", goals.first().name)
        assertEquals("17'", goals.first().minute)
        assertEquals(0.806, goals.first().xg!!, 0.0001)
        assertTrue(goals.all { it.x > 0.9f })
        assertEquals("header", goals.last().body)
        // Goal kicks and assists are not shots.
        assertTrue(map.shots.none { it.xg == null })
        val mbeumo = map.shots.first()
        assertFalse(mbeumo.home)
        assertEquals(ShotOutcome.OnTarget, mbeumo.outcome)
        assertEquals("right foot", mbeumo.body)
        assertEquals(ShotOutcome.Blocked, map.shots.first { it.minute == "45+2'" }.outcome)
    }

    @Test fun `ESPN scoreboard finds the event by clubs`() {
        val board = PlApi.json.decodeFromString<EspnShots.BoardDto>(text("espn/scoreboard_20261203.json"))
        val e = board.events.single()
        assertEquals("401878749", e.id)
        val cs = e.competitions.single().competitors
        assertEquals(EspnShots.CLUBS["6"], cs.single { it.homeAway == "home" }.team.id)
        assertEquals(EspnShots.CLUBS["54"], cs.single { it.homeAway == "away" }.team.id)
    }

    // ---- Ids ------------------------------------------------------------------------------------------

    @Test fun `365Scores games list finds the match by its clubs`() {
        val list = PlApi.json.decodeFromString<Scores365.GamesDto>(text("365scores/games_20261203-05_comp7.json")).games
        assertEquals(4741972L, Scores365.findGame(list, Scores365.CLUBS["6"]!!, Scores365.CLUBS["54"]!!))
        assertEquals(4741968L, Scores365.findGame(list, Scores365.CLUBS["8"]!!, Scores365.CLUBS["14"]!!))
        assertNull(Scores365.findGame(list, Scores365.CLUBS["6"]!!, Scores365.CLUBS["3"]!!))
        assertEquals(20, Scores365.CLUBS.size)
        assertEquals(20, LiveScoreTv.CLUBS.size)
        assertEquals(20, EspnShots.CLUBS.size)
    }

    @Test fun `replay keys for the enrichment hosts`() {
        assertEquals(
            "365_game@gameId=4741972",
            Replay.key("https://webws.365scores.com/web/game/?appTypeId=5&langId=1&timezoneName=UTC&userCountryId=166&gameId=4741972".toHttpUrl()),
        )
        assertEquals(
            "365_games@startDate=03-12-2026&endDate=03-12-2026",
            Replay.key("https://webws.365scores.com/web/games/?appTypeId=5&competitions=7&startDate=03/12/2026&endDate=03/12/2026".toHttpUrl()),
        )
        assertEquals(
            "livescore_stage_soccer_england_premier-league_0",
            Replay.key("https://prod-public-api.livescore.com/v1/api/app/stage/soccer/england/premier-league/0?locale=en&MD=1".toHttpUrl()),
        )
        assertEquals(
            "espn_scoreboard@dates=20261203",
            Replay.key("https://site.api.espn.com/apis/site/v2/sports/soccer/eng.1/scoreboard?dates=20261203".toHttpUrl()),
        )
        assertEquals(
            "espn_plays_401878749@page=2",
            Replay.key("https://sports.core.api.espn.com/v2/sports/soccer/leagues/eng.1/events/401878749/competitions/401878749/plays?limit=1000&page=2".toHttpUrl()),
        )
        assertTrue(Replay.optional("365_game@gameId=1"))
        assertFalse(Replay.optional("v2_matches_2645324"))
    }

    @Test fun `players map by side and shirt`() {
        assertEquals("570526", shirts[true, 15]?.id)
        assertNull(shirts[false, 15])
        assertNotNull(shirts[false, 19])
    }
}
