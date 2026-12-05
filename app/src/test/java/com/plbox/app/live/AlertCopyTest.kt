package com.plbox.app.live

import com.plbox.app.live.AlertFixtures.FULHAM
import com.plbox.app.live.AlertFixtures.LONDON
import com.plbox.app.live.AlertFixtures.SPURS
import com.plbox.app.live.AlertFixtures.goal
import com.plbox.app.live.AlertFixtures.match
import com.plbox.app.live.AlertFixtures.name
import com.plbox.app.model.EventKind
import com.plbox.app.model.Half
import com.plbox.app.model.MatchState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Every template of content.md 6.3 and A.6, word for word. */
class AlertCopyTest {

    @Test fun `score lines use short names, home-away and an en dash`() {
        val m = match(home = 1, away = 1)
        assertEquals("Spurs 1–1 Fulham", AlertCopy.scoreLine(m))
        assertEquals("Spurs 1–0 Fulham", AlertCopy.scoreLine(m, 1, 0))
        assertEquals("Spurs v Fulham", AlertCopy.fixture(m))
        assertEquals("Kick-off · Spurs v Fulham", AlertCopy.kickoffTitle(m))
        assertEquals("Half-time · Spurs 1–1 Fulham", AlertCopy.halfTimeTitle(m))
        assertEquals("Full time · Spurs 1–1 Fulham", AlertCopy.fullTimeTitle(m))
        // Crystal Palace and Nott'm Forest never appear in copy.
        val p = match(homeId = "31", awayId = "17", home = 0, away = 2)
        assertEquals("Palace 0–2 Forest", AlertCopy.scoreLine(p))
    }

    @Test fun `goal phrases follow the table`() {
        assertEquals("Spurs lead", AlertCopy.phrase("Spurs", 0 to 0, 1 to 0, late = false))
        assertEquals("Spurs go ahead late", AlertCopy.phrase("Spurs", 1 to 1, 2 to 1, late = true))
        assertEquals("Fulham equalise", AlertCopy.phrase("Fulham", 0 to 1, 1 to 1, late = false))
        assertEquals("Fulham equalise late", AlertCopy.phrase("Fulham", 1 to 2, 2 to 2, late = true))
        assertEquals("Spurs extend the lead", AlertCopy.phrase("Spurs", 1 to 0, 2 to 0, late = true))
        assertEquals("Fulham pull one back", AlertCopy.phrase("Fulham", 0 to 2, 1 to 2, late = false))
        assertTrue(AlertCopy.isLate(Half.Second, 85))
        assertTrue(AlertCopy.isLate(Half.Second, 94))
        assertFalse(AlertCopy.isLate(Half.Second, 84))
        assertFalse(AlertCopy.isLate(Half.First, 47))
    }

    @Test fun `goal text variants`() {
        assertEquals(
            "Spurs lead · Marmoush 23' · assist Gallagher",
            AlertCopy.goalText("Spurs lead", EventKind.Goal, name("Marmoush"), "23'", name("Gallagher")),
        )
        assertEquals("Spurs lead · Marmoush 23' (pen)", AlertCopy.goalText("Spurs lead", EventKind.PenaltyGoal, name("Marmoush"), "23'"))
        assertEquals("Spurs lead · own goal, Bassey 34'", AlertCopy.goalText("Spurs lead", EventKind.OwnGoal, name("Bassey"), "34'"))
        assertEquals("Spurs lead · 23' · scorer to follow", AlertCopy.goalText("Spurs lead", null, null, "23'"))
        assertEquals("Goal ruled out · Marmoush 23' · VAR", AlertCopy.ruledOut(name("Marmoush"), "23'", true))
        assertEquals("Goal ruled out · Marmoush 23'", AlertCopy.ruledOut(name("Marmoush"), "23'", false))
        assertEquals("Spurs 2–1 Fulham · 2 goals", AlertCopy.goals("Spurs 2–1 Fulham", 2))
    }

    @Test fun `penalties and red cards`() {
        assertEquals("Penalty to Spurs · won by Gallagher · 67'", AlertCopy.penaltyAwarded("Spurs", "Gallagher", "67'"))
        assertEquals("Penalty saved · Kinsky denies Iwobi · 68'", AlertCopy.penaltySaved("Kinsky", "Iwobi", "68'"))
        assertEquals("Penalty missed · Marmoush · 68'", AlertCopy.penaltyMissed("Marmoush", "68'"))
        assertEquals("Penalty overturned · VAR · 67'", AlertCopy.penaltyOverturned("67'"))
        assertEquals("Red card · Fulham down to 10 · 58'", AlertCopy.redCard("Fulham", 1, "58'"))
        assertEquals("Red card · Fulham down to 10 · Bassey 58' (second yellow)", AlertCopy.redCard("Fulham", 1, "58'", name("Bassey"), true))
        assertEquals("Red card · Fulham down to 9 · 81'", AlertCopy.redCard("Fulham", 2, "81'"))
        assertEquals("Red card: Bassey (Fulham) 58'", AlertCopy.redLine(name("Bassey"), "58'", "Fulham"))
        assertEquals("Off injured: Odobert 34'", AlertCopy.offInjured(name("Odobert"), "34'"))
    }

    @Test fun `half-time text names each club, then the stats`() {
        val m = match(state = MatchState.HalfTime, home = 1, away = 1, awayReds = 1)
        val goals = listOf(goal(FULHAM, "Iwobi", 5), goal(SPURS, "Gallagher", 38))
        assertEquals(
            "Spurs: Gallagher 38' · Fulham: Iwobi 5' · xG 0.81–0.64 · on target 3–2 · Fulham down to 10",
            AlertCopy.halfTimeText(m, goals, 0.81 to 0.64, 3 to 2),
        )
        assertEquals("No goals", AlertCopy.halfTimeText(match(state = MatchState.HalfTime), emptyList(), null, null))
        assertEquals("No goals · xG 0.20–0.62 · on target 0–2", AlertCopy.halfTimeText(match(state = MatchState.HalfTime), emptyList(), 0.2025 to 0.6209, 0 to 2))
    }

    @Test fun `scorers group by player in order`() {
        val goals = listOf(goal(SPURS, "Marmoush", 23), goal(SPURS, "Marmoush", 67), goal(SPURS, "Palmer", 90 + 4, kind = EventKind.PenaltyGoal))
        assertEquals("Spurs: Marmoush 23', 67', Palmer 90+4' (pen)", AlertCopy.scorers("Spurs", goals))
        val m = match(state = MatchState.FullTime, home = 2, away = 1)
        assertEquals(
            "Saka 23', Havertz 70' · Palmer 51' (pen)",
            AlertCopy.fullTimeBelled(m, listOf(goal(SPURS, "Saka", 23), goal(SPURS, "Havertz", 70), goal(FULHAM, "Palmer", 51, kind = EventKind.PenaltyGoal))),
        )
    }

    @Test fun `table impact and as it stands`() {
        assertEquals("Up to 7th ▲4 · 21 pts", AlertCopy.tableImpact(7, 11, 21))
        assertEquals("Down to 12th ▼1 · 17 pts", AlertCopy.tableImpact(12, 11, 17))
        assertEquals("Stay 11th · 19 pts", AlertCopy.tableImpact(11, 11, 19))
        assertEquals("Up to 8th ▲3 · as it stands", AlertCopy.tableImpact(8, 11, asItStands = true))
        val win = match(state = MatchState.FullTime, home = 2, away = 1)
        assertEquals("Win · up to 7th ▲4", AlertCopy.fullTimeFollowed(win, SPURS, TableImpact(7, 11, 21, false)))
        assertEquals("Win · up to 8th ▲3 · as it stands", AlertCopy.fullTimeFollowed(win, SPURS, TableImpact(8, 11, 21, true)))
        assertEquals("Defeat · down to 12th ▼1", AlertCopy.fullTimeFollowed(win, FULHAM, TableImpact(12, 11, 17, false)))
        assertEquals("Draw · stay 11th", AlertCopy.fullTimeFollowed(match(state = MatchState.FullTime, home = 1, away = 1), SPURS, TableImpact(11, 11, 19, false)))
        assertEquals("As it stands: Spurs 9th ▲2", AlertCopy.asItStands("Spurs", 9, 11))
        assertEquals("As it stands: Spurs 12th ▼1", AlertCopy.asItStands("Spurs", 12, 11))
    }

    @Test fun `next line, bans and line-ups`() {
        val next = match(state = MatchState.Scheduled, homeId = SPURS, awayId = "3", kickoff = Instant.parse("2026-12-06T16:30:00Z"), home = null, away = null)
        assertEquals("Next · Sun 6 Dec · 16:30 · Arsenal (H)", AlertCopy.nextLine(next, SPURS, LONDON))
        assertEquals("van de Ven will miss Arsenal", AlertCopy.banTitle("van de Ven", 1, "Arsenal"))
        assertEquals("van de Ven will miss the next two PL matches", AlertCopy.banTitle("van de Ven", 2, "Arsenal"))
        assertEquals("5th Premier League booking · one-match ban · 71'", AlertCopy.banText(5, 1, "71'"))
        assertEquals("Ban: van de Ven misses Arsenal · 5th booking", AlertCopy.banLine("van de Ven", 1, "Arsenal", 5))
        assertEquals("Ban: Bassey misses the next match · second yellow", AlertCopy.redBanLine("Bassey", "Y2C", "Foul"))
        assertEquals("Ban: Disasi · straight red (serious foul play) · usually 3 matches", AlertCopy.redBanLine("Disasi", "RC", "Serious Foul"))
        assertEquals("Ban: Konaté · straight red (violent conduct) · usually 3 matches", AlertCopy.redBanLine("Konaté", "RC", "Violent Conduct"))
        assertEquals("Ban: Konaté · sent off · ban to be confirmed", AlertCopy.redBanLine("Konaté", "RC", "Denial of goal scoring opportunity"))
        assertEquals("Spurs XI · 2 changes", AlertCopy.lineupsTitle("Spurs", 2))
        assertEquals("Spurs XI · unchanged", AlertCopy.lineupsTitle("Spurs", 0))
        assertEquals("Spurs XI", AlertCopy.lineupsTitle("Spurs", null))
        assertEquals("4-3-1-2", AlertCopy.formation("4312"))
        assertEquals(
            "In: Gray, Williams-Barnett · Out: Kudus (bench), Odobert (injured)",
            AlertCopy.changesText(listOf("Gray", "Williams-Barnett"), listOf("Kudus" to "bench", "Odobert" to "injured")),
        )
        assertEquals("Fulham 4-2-3-1 · 1 change: Iwobi in", AlertCopy.opponentXi("Fulham", "4231", listOf("Iwobi")))
        assertEquals("Not in squad: Richarlison", AlertCopy.notInSquad(listOf("Richarlison")))
    }

    @Test fun `fixture changes`() {
        val m = match(state = MatchState.Scheduled, homeId = "88", awayId = SPURS, home = null, away = null)
        assertEquals("Kick-off moved · Hull City v Spurs", AlertCopy.kickoffMovedTitle(m))
        assertEquals(
            "Now Mon 14 Dec · 20:00 (was Sat 12 Dec · 15:00)",
            AlertCopy.kickoffMovedText(Instant.parse("2026-12-14T20:00:00Z"), Instant.parse("2026-12-12T15:00:00Z"), LONDON),
        )
        assertEquals("Was Thu 3 Dec · 20:00 · new date to be confirmed", AlertCopy.postponedText(AlertFixtures.KICKOFF, null, LONDON))
        assertEquals(
            "Was Thu 3 Dec · 20:00 · now listed for Wed 13 Jan · 19:30",
            AlertCopy.postponedText(AlertFixtures.KICKOFF, Instant.parse("2027-01-13T19:30:00Z"), LONDON),
        )
        assertEquals("Abandoned after 67' · awaiting a decision", AlertCopy.abandonedText("67'"))
        assertEquals("3 Spurs fixtures confirmed", AlertCopy.timeConfirmedBatch("Spurs", 3))
    }

    @Test fun `no copy carries an exclamation mark or a hyphen score`() {
        val samples = listOf(
            AlertCopy.goalText(AlertCopy.phrase("Spurs", 0 to 0, 1 to 0, false), EventKind.Goal, name("Marmoush"), "23'"),
            AlertCopy.halfTimeText(match(home = 1, away = 0), listOf(goal(SPURS, "Marmoush", 23)), 1.0 to 0.5, 2 to 1),
            AlertCopy.groupSummary(match(home = 2, away = 1, clock = 78, half = Half.Second)),
        )
        samples.forEach { assertFalse(it, it.contains('!')) }
        assertEquals("Spurs 2–1 Fulham · 78'", samples[2])
    }
}
