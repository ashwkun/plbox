package com.plbox.app.ui.table

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.plbox.app.data.pl.MatchDto
import com.plbox.app.data.pl.Page
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.model.Half
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.ui.theme.PlTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A1: the Table's live chip reads the score home–away (Principle 11) on both playing clubs' rows; only the trailing
 * "v FUL" / "at TOT" caption says which side the row's club is on.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlayingChipTest {
    @get:Rule val compose = createComposeRule()

    private val live2: Match by lazy {
        PlApi.json.decodeFromString<Page<MatchDto>>(javaClass.getResource("/pl/matchweek13_live2.json")!!.readText())
            .data.mapNotNull(PlMappers::match).first { it.home.club.abbr == "TOT" && it.away.club.abbr == "FUL" }
    }

    /** live1 as recorded: Fulham lead at Spurs, 22 minutes played. */
    private val live1: Match by lazy {
        live2.copy(
            state = MatchState.Live, clockMinutes = 22, half = Half.First,
            home = live2.home.copy(score = 0), away = live2.away.copy(score = 1),
        )
    }

    @Test fun `chip text is home–away on either club's row`() {
        assertEquals("0–1 22'", playingChipText(live1))
        assertEquals("1–1 70'", playingChipText(live2.copy(clockMinutes = 70, half = Half.Second)))
        assertEquals("1–1 HT", playingChipText(live2.copy(state = MatchState.HalfTime)))
        assertEquals("0–1 Stopped 22'", playingChipText(live1.copy(suspended = true)))
    }

    @Test fun `the away club's row reads the home–away score and 'at TOT'`() {
        val fulham = live1.away.club.id
        compose.setContent { PlTheme(dark = false) { PlayingChip(live1, fulham) } }
        compose.onNodeWithText("0–1 22'").assertExists()
        compose.onNodeWithText("1–0 22'").assertDoesNotExist()
        compose.onNodeWithText("at TOT").assertExists()
    }

    @Test fun `the home club's row reads the same score and 'v FUL'`() {
        val spurs = live1.home.club.id
        compose.setContent { PlTheme(dark = true) { PlayingChip(live1, spurs, followed = true) } }
        compose.onNodeWithText("0–1 22'").assertExists()
        compose.onNodeWithText("v FUL").assertExists()
    }
}
