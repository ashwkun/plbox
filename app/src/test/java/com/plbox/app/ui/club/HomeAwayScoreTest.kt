package com.plbox.app.ui.club

import com.plbox.app.model.Clubs
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.model.Side
import com.plbox.app.ui.player.PlayerCopy
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

/** B2 / Principle 11: Club Form, the last-result line and Player Recent matches print home–away scores. */
class HomeAwayScoreTest {
    private val spurs = Clubs.get("6", abbr = "TOT")

    private fun ft(home: String, homeAbbr: String, hs: Int, away: String, awayAbbr: String, aws: Int) = Match(
        id = "1", matchweek = 12, kickoff = Instant.parse("2026-11-29T15:00:00Z"), tbc = false, state = MatchState.FullTime,
        clockMinutes = 90,
        home = Side(if (home == "6") spurs else Clubs.get(home, abbr = homeAbbr), hs, null, 0),
        away = Side(if (away == "6") spurs else Clubs.get(away, abbr = awayAbbr), aws, null, 0),
        venue = null, attendance = null,
    )

    @Test fun `scores read home–away whichever side the club is`() {
        val leeds = ft("2", "LEE", 1, "6", "TOT", 0)
        assertEquals("1–0 · A · L", ClubCopy.formLine(leeds, "6"))
        assertEquals("Last · L · Leeds 1–0 Spurs", ClubCopy.last(leeds, "6"))
        val sunderland = ft("56", "SUN", 0, "6", "TOT", 2)
        assertEquals("0–2 · A · W", ClubCopy.formLine(sunderland, "6"))
        assertEquals("0–2", PlayerCopy.score(sunderland))
    }
}
