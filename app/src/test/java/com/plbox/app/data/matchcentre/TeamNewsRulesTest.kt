package com.plbox.app.data.matchcentre

import com.plbox.app.data.Fpl
import com.plbox.app.data.MatchCentre
import com.plbox.app.model.PersonName
import com.plbox.app.model.Position
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

/** B17: Preview team news and the Club Squad watch word team news as the Today card does. */
class TeamNewsRulesTest {
    private val now = Instant.parse("2026-12-01T12:00:00Z")

    private fun p(id: String, last: String, status: String, news: String = "", minutes: Int = 0, chance: Int? = null, yellows: Int = 0) = Fpl.Player(
        plId = id, fplId = id.toInt(), clubId = "6", name = PersonName("", last, last), position = Position.Defender,
        status = Fpl.Status.of(status), chance = chance, news = news, newsAdded = now.minusSeconds(3600), goals = 0, assists = 0,
        yellowCards = yellows, redCards = 0, starts = 0, minutes = minutes, penaltiesOrder = null, expectedGoals = null,
    )

    private fun boot(vararg ps: Fpl.Player) = Fpl.Boot(ps.associateBy { it.plId }, 13, emptySet(), now, ps.associate { it.fplId to it.plId })

    @Test fun `departed players are dropped, Out goes by minutes, the ban group comes last`() {
        val b = boot(
            p("1", "Kulusevski", "i", "Knee injury - Expected back 01 Jan", minutes = 300),
            p("2", "Maddison", "i", "Knee injury - Unknown return date", minutes = 900),
            p("3", "Reguilón", "u", "Contract terminated by mutual consent"),
            p("4", "Sarr", "u", "Has joined Crystal Palace on loan"),
            p("5", "Released", "u", "Released by the club"),
            p("6", "Odobert", "i", "Hamstring injury - Expected back 20 Dec", minutes = 600),
            p("7", "van de Ven", "a", minutes = 1100, yellows = 4),
            p("8", "Dragusin", "d", "Thigh injury - 75% chance of playing", minutes = 100, chance = 75),
        )
        val news = TeamNewsRules.arrange(MatchCentre.teamNews("6", b, full = true, now = now, matchNumber = 14), b)
        assertEquals(listOf("Maddison", "Odobert", "Kulusevski", "Dragusin", "van de Ven"), news.rows.map { it.ref.name.last })
        val (rest, ban) = TeamNewsRules.split(news.rows)
        assertEquals(listOf("van de Ven"), ban.map { it.ref.name.last })
        assertEquals(4, rest.size)
    }
}
