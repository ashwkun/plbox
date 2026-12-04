package com.plbox.app.data

import androidx.test.core.app.ApplicationProvider
import com.plbox.app.PlboxApp
import com.plbox.app.model.AppClock
import com.plbox.app.model.MatchState
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReplayTest {
    private val app get() = ApplicationProvider.getApplicationContext<PlboxApp>()

    @After fun tearDown() {
        app.replay(null)
    }

    @Test fun `keys name the call`() {
        val base = "https://sdp-prem-prod.premier-league-prod.pulselive.com/api"
        assertEquals("v2_matches_2645324", Replay.key("$base/v2/matches/2645324".toHttpUrl()))
        assertEquals("v2_matches@matchweek=13", Replay.key("$base/v2/matches?competition=8&season=2026&matchweek=13&_limit=20".toHttpUrl()))
        assertEquals("v2_matches_2645324_commentary", Replay.key("$base/v2/matches/2645324/commentary?lang=en&_limit=60".toHttpUrl()))
        // Leaderboards keep their size; paged calls their cursor.
        assertEquals(
            "v3_competitions_8_seasons_2026_players_stats_leaderboard@_sort=goals&_limit=20",
            Replay.key("$base/v3/competitions/8/seasons/2026/players/stats/leaderboard?_sort=goals:desc&_limit=20".toHttpUrl()),
        )
        assertEquals("v2_matches@_next=abc", Replay.key("$base/v2/matches?competition=8&_limit=100&_next=abc".toHttpUrl()))
        // CONTENT, FPL and the site config are replayed too; images and web pages never are.
        val content = "https://footballapi.pulselive.com/content/premierleague"
        assertEquals("content_text_EN@pageSize=30&tagNames=News", Replay.key("$content/text/EN/?pageSize=30&tagNames=News".toHttpUrl()))
        assertEquals(
            "content_text_EN@pageSize=30&references=SDP_FOOTBALL_MATCH-2645324",
            Replay.key("$content/text/EN/?pageSize=30&references=SDP_FOOTBALL_MATCH:2645324".toHttpUrl()),
        )
        assertEquals("content_video_EN_4512345", Replay.key("$content/video/EN/4512345".toHttpUrl()))
        assertEquals("fpl_bootstrap-static", Replay.key("https://fantasy.premierleague.com/api/bootstrap-static/".toHttpUrl()))
        assertEquals("fpl_fixtures@event=13", Replay.key("https://fantasy.premierleague.com/api/fixtures/?event=13".toHttpUrl()))
        assertEquals(
            "config_current-gameweek",
            Replay.key("https://resources.premierleague.com/premierleague25/config/current-gameweek.json".toHttpUrl()),
        )
        assertNull(Replay.key("https://resources.premierleague.com/premierleague25/badges/t6.png".toHttpUrl()))
        assertNull(Replay.key("https://www.premierleague.com/en/news/123".toHttpUrl()))
    }

    @Test fun `stepping back in time forgets alert state, stepping forward keeps it`() {
        val store = com.plbox.app.live.AlertStore(app)
        assertTrue(app.replay("live2"))
        store.put("2645324", com.plbox.app.live.MatchAlertState(attached = true, home = 1, away = 1))
        assertTrue(app.replay("live2"))
        assertTrue("same scene again keeps it", store.get("2645324").attached)
        assertTrue(app.replay("ft"))
        assertTrue("forward keeps it", store.get("2645324").attached)
        assertTrue(app.replay("goal-before"))
        assertFalse("back in time forgets it", store.get("2645324").attached)
    }

    @Test fun `the shared snapshot is not a scene`() {
        assertFalse(app.replay(Replay.COMMON))
        assertFalse(Replay.COMMON in app.replay.scenes())
    }

    @Test fun `scenes fall back to the shared snapshot and strict mode never reaches the network`() = runBlocking {
        assertTrue(app.replay("pre"))
        app.replay.strict = true
        try {
            // FPL is in no scene folder: the frozen snapshot answers it.
            val http = app.http
            val ok = http.newCall(okhttp3.Request.Builder().url("https://fantasy.premierleague.com/api/bootstrap-static/").build()).execute()
            assertEquals(200, ok.code); ok.close()
            val miss = http.newCall(okhttp3.Request.Builder().url("https://fantasy.premierleague.com/api/no-such-call/").build()).execute()
            assertEquals(504, miss.code); miss.close()
            assertTrue(app.replay.misses.any { it.startsWith("fpl_no-such-call") })
        } finally {
            app.replay.strict = false
        }
    }

    @Test fun `scenes ship in debug builds`() {
        assertTrue(app.replay("pre") && app.replay("pre-early"))
        assertFalse(app.replay("no-such-scene"))
    }

    @Test fun `a scene sets the clock and serves its match`() = runBlocking {
        assertTrue(app.replay("pre"))
        assertTrue(Duration.between(AppClock.now(), Instant.parse("2026-12-03T19:54:29Z")).abs() < Duration.ofMinutes(1))
        val detail = app.league.detail("2645324")
        assertEquals(MatchState.Scheduled, detail.match.state)
        assertNotNull(detail.homeLineup)
        app.replay("pre-early")
        assertNull(app.league.detail("2645324").homeLineup)
    }

    @Test fun `next-morning is the ft payloads with the clock at 07 00 (A30)`() = runBlocking {
        assertTrue(app.replay("next-morning"))
        assertTrue(Duration.between(AppClock.now(), Instant.parse("2026-12-04T07:00:00Z")).abs() < Duration.ofMinutes(1))
        app.replay.strict = true
        try {
            // Served from its base scene, ft: the match is over.
            val detail = app.league.detail("2645324")
            assertEquals(MatchState.FullTime, detail.match.state)
            assertTrue(app.replay.misses.toString(), app.replay.misses.isEmpty())
        } finally {
            app.replay.strict = false
        }
    }

    @Test fun `before kick-off the head-to-head is the preview's, without tonight's draw (A30)`() = runBlocking {
        for (scene in listOf("pre-early", "pre")) {
            assertTrue(app.replay(scene))
            val h2h = app.league.headToHead("6", "54")
            assertEquals(scene, 8, h2h.draws)
        }
        assertTrue(app.replay("ft"))
        assertEquals(9, app.league.headToHead("6", "54").draws)
    }
}
