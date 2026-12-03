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
        assertNull(Replay.key("https://footballapi.pulselive.com/content/premierleague/text/EN/".toHttpUrl()))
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
}
