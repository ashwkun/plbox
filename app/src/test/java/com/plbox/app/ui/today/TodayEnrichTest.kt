package com.plbox.app.ui.today

import com.plbox.app.data.ext.MatchExtras
import com.plbox.app.data.ext.PlayerRating
import com.plbox.app.data.ext.TvListing
import com.plbox.app.live.AlertFixtures
import com.plbox.app.model.MatchState
import com.plbox.app.ui.matches.withTv
import org.junit.Assert.assertEquals
import org.junit.Test

/** Today's and Matches' copy for the optional enrichments (content.md "Fourth update" E1, E2). */
class TodayEnrichTest {
    private val sky = TvListing("Sky Sports Main Event", "Sky Sports Premier League", "Sky Sports")
    private val bergvall = PlayerRating(true, 15, "570526", "Bergvall", 7.5, false, 46, true, "1 goal · 1 tackle won")

    @Test fun `S1-S3 status gets the primary channel on its own line, or stays as it was`() {
        assertEquals("in 10 h 29 min\nSky Sports Main Event", TodayEnrich.withTv("in 10 h 29 min", MatchExtras(null, sky, null)))
        assertEquals("Sky Sports Main Event", TodayEnrich.withTv(null, MatchExtras(null, sky, null)))
        assertEquals("in 5 min", TodayEnrich.withTv("in 5 min", MatchExtras.None))
        assertEquals("in 5 min", TodayEnrich.withTv("in 5 min", null))
    }

    @Test fun `S7 top rated line and plate caption name the source, never player of the match`() {
        assertEquals("Top rated: Bergvall 7.5 · 365Scores", TodayEnrich.topRatedLine(bergvall))
        assertEquals("Top rated 7.5\n365Scores", TodayEnrich.topRatedCaption(bergvall))
    }

    @Test fun `Matches rows add the broadcaster for unplayed matches only`() {
        val upcoming = AlertFixtures.match(state = MatchState.Scheduled, home = null, away = null, clock = null, half = null)
        val tv = mapOf(upcoming.id to sky)
        assertEquals("in 2 h · Sky Sports", withTv("in 2 h", upcoming, tv))
        assertEquals("Sky Sports", withTv(null, upcoming, tv))
        assertEquals("in 2 h", withTv("in 2 h", upcoming, emptyMap()))
        val played = AlertFixtures.match(state = MatchState.FullTime, home = 1, away = 1, clock = 90)
        assertEquals("FT", withTv("FT", played, tv))
    }
}
