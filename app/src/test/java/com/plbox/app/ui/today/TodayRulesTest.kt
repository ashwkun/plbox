package com.plbox.app.ui.today

import com.plbox.app.data.pl.MatchDto
import com.plbox.app.data.pl.Page
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.data.pl.StandingsDto
import com.plbox.app.model.Clubs
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.model.StandingRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/**
 * Today's rules (content.md §2–3, Appendix A.2) against the recorded Spurs v Fulham night (Thu 3 Dec, MW 13):
 * before kick-off Spurs were 11th on 18 points; the 1–1 took them to 8th.
 */
class TodayRulesTest {
    private inline fun <reified T> load(name: String): T =
        PlApi.json.decodeFromString(javaClass.getResource("/today/$name")!!.readText())

    private fun rows(scene: String): List<StandingRow> = PlMappers.table(load<StandingsDto>("$scene-standings.json")).rows
    private fun week(scene: String): List<Match> = load<Page<MatchDto>>("$scene-mw13.json").data.mapNotNull(PlMappers::match)
    private fun now(scene: String): Instant = Instant.parse(javaClass.getResource("/today/$scene-now.txt")!!.readText().trim())

    /**
     * MW 13 plus twelve old finished matches per club against a club outside the league, so STANDINGS' `played`
     * counts the old ones first (A.2: counted = the oldest `played` finished matches) and MW 13 as it was then.
     */
    private fun season(scene: String): List<Match> {
        val mw = week(scene)
        val t = mw.first()
        val nobody = Clubs.get("9999", "Nobody", "Nobody", "NOB")
        val old = Instant.parse("2026-08-15T14:00:00Z")
        val dummies = Clubs.current.flatMap { c ->
            (0 until 12).map { i ->
                t.copy(
                    id = "old-${c.id}-$i", matchweek = i + 1, kickoff = old.plusSeconds(i * 7 * 86_400L), state = MatchState.FullTime,
                    home = t.home.copy(club = c, score = 0, redCards = 0), away = t.away.copy(club = nobody, score = 0, redCards = 0),
                )
            }
        }
        return dummies + mw
    }

    private fun spursMatch(scene: String) = week(scene).single { it.id == MATCH }

    @Test fun `phases through the recorded night`() {
        fun phase(scene: String, xi: XiOut?): Phase {
            val m = spursMatch(scene)
            return TodayRules.phaseOf(m, now(scene), xi, null, LONDON)
        }
        assertEquals(Phase.S2, phase("pre-early", XiOut(home = false, away = false)))
        assertEquals(Phase.S3, phase("pre", XiOut(home = true, away = true)))
        assertEquals(Phase.S4, phase("live1", null))
        assertEquals(Phase.S5, phase("ht", null))
        assertEquals(Phase.S6, phase("live2", null))
        assertEquals(Phase.S7, phase("ft", null))
        // Three hours after the whistle the result is the morning-after card.
        val ft = spursMatch("ft")
        assertEquals(Phase.S8, TodayRules.phaseOf(ft, Instant.parse("2026-12-04T08:30:00Z"), null, Instant.parse("2026-12-03T21:52:31Z"), LONDON))
    }

    @Test fun `live2 at 70 minutes is not late and close yet`() {
        val m = spursMatch("live2")
        assertEquals(false, TodayRules.lateAndClose(m))
        assertEquals(false, TodayRules.early(m))
        assertEquals(false, TodayRules.early(spursMatch("live1")))
    }

    @Test fun `stakes before kick-off are the last match of the round so carry no qualifier`() {
        val all = season("pre")
        val s = TodayRules.stakes(rows("pre"), all, spursMatch("pre"), SPURS, week("pre"), now("pre"))
        assertEquals("Win → 7th · Draw → 8th · Defeat → 11th", s)
    }

    @Test fun `as it stands follows the live score`() {
        // 0–0 at 20' (the round list before Muniz's goal): a point already lifts Spurs to 8th.
        val r1 = rows("live1")
        val a1 = season("live1")
        val base1 = TodayRules.tableAt(r1, a1, spursMatch("live1").kickoff)
        assertEquals(11, TodayRules.pos(base1, SPURS))
        assertEquals("As it stands: 8th ▲3", TodayRules.asItStandsLine(TodayRules.asItStands(r1, a1), base1, SPURS))
        // 0–1: they stay 11th, so the line is hidden (Principle 5).
        val behind = a1.map { if (it.id == MATCH) it.copy(away = it.away.copy(score = 1)) else it }
        assertNull(TodayRules.asItStandsLine(TodayRules.asItStands(r1, behind), base1, SPURS))
        // 1–1 at 70': a point takes them to 8th.
        val r2 = rows("live2")
        val a2 = season("live2")
        val base2 = TodayRules.tableAt(r2, a2, spursMatch("live2").kickoff)
        assertEquals("As it stands: 8th ▲3", TodayRules.asItStandsLine(TodayRules.asItStands(r2, a2), base2, SPURS))
    }

    @Test fun `swing names what one more goal would do`() {
        val r = rows("live2")
        val all = season("live2")
        val base = TodayRules.tableAt(r, all, spursMatch("live2").kickoff)
        val s = TodayRules.swing(r, all, spursMatch("live2"), SPURS, base, "Spurs", "Fulham")
        assertEquals("As it stands: 8th ▲3 · Spurs goal → 7th · Fulham goal → 11th", s)
    }

    @Test fun `table impact at full time and the morning after`() {
        // The FT standings already count the 1–1 (Spurs 13 played, 19 pts): TableAt(kick-off) takes it back out.
        val r = rows("ft")
        val all = season("ft")
        val base = TodayRules.tableAt(r, all, spursMatch("ft").kickoff)
        val after = TodayRules.asItStands(r, all)
        assertEquals(11, TodayRules.pos(base, SPURS))
        assertEquals(8, TodayRules.pos(after, SPURS))
        assertEquals("Up to 8th ▲3 · 19 pts", TodayRules.tableImpact(after, base, SPURS, dayOpen = false, dayEnded = null))
        assertEquals("Up to 8th ▲3 · 19 pts · as it stands", TodayRules.tableImpact(after, base, SPURS, dayOpen = true, dayEnded = null))
        assertEquals(
            "After Thu 3 Dec: up to 8th ▲3 · 19 pts",
            TodayRules.tableImpact(after, base, SPURS, dayOpen = false, dayEnded = LocalDate.of(2026, 12, 3)),
        )
        // Fulham: 17th → 16th.
        assertEquals("Up to 16th ▲1 · 12 pts", TodayRules.tableImpact(after, base, FULHAM, dayOpen = false, dayEnded = null))
        // Arsenal didn't play: their line never claims a move.
        assertEquals("Stay 1st · 30 pts", TodayRules.tableImpact(after, base, ARSENAL, dayOpen = false, dayEnded = null))
    }

    @Test fun `hold end is the later of next morning and the earlier of FT plus 24 h and next kick-off minus 24 h`() {
        val ft = Instant.parse("2026-12-03T21:55:00Z")
        // Next match Sun 16:30: FT + 24 h (Fri 21:55) comes first.
        assertEquals(Instant.parse("2026-12-04T21:55:00Z"), TodayRules.holdEnd(ft, Instant.parse("2026-12-06T16:30:00Z"), LONDON))
        // Next match Sat 12:30: next kick-off − 24 h (Fri 12:30).
        assertEquals(Instant.parse("2026-12-04T12:30:00Z"), TodayRules.holdEnd(ft, Instant.parse("2026-12-05T12:30:00Z"), LONDON))
        // Next match Fri 19:45: never before 08:00 the morning after.
        assertEquals(Instant.parse("2026-12-04T08:00:00Z"), TodayRules.holdEnd(ft, Instant.parse("2026-12-04T19:45:00Z"), LONDON))
    }

    @Test fun `kick-off status and countdowns`() {
        val m = spursMatch("pre")
        val ko = m.kickoff
        assertNull(TodayRules.kickoffStatus(m, ko.minusSeconds(60)))
        assertEquals("Kick-off due", TodayRules.kickoffStatus(m, ko.plusSeconds(120)))
        assertEquals("Kick-off delayed", TodayRules.kickoffStatus(m, ko.plusSeconds(20 * 60)))
        assertEquals("Delayed · awaiting update", TodayRules.kickoffStatus(m, ko.plusSeconds(50 * 60)))
        assertEquals("in 3 h 12 min", TodayRules.countdown(ko, ko.minusSeconds(3 * 3600 + 12 * 60)))
        assertEquals("in 42 min", TodayRules.countdown(ko, ko.minusSeconds(42 * 60)))
    }

    @Test fun `copy templates`() {
        val m = spursMatch("ft")
        assertEquals("Fulham (H)", TodayRules.opponent(m, SPURS))
        assertEquals("Spurs (A)", TodayRules.opponent(m, FULHAM))
        assertEquals("Last · D 1–1 v Fulham", TodayRules.lastShort(m, SPURS))
        assertEquals("FT today", TodayRules.ftDay(m.kickoff, now("ft"), LONDON))
        assertEquals("FT yesterday", TodayRules.ftDay(m.kickoff, Instant.parse("2026-12-04T09:00:00Z"), LONDON))
        assertEquals("FT Thu", TodayRules.ftDay(m.kickoff, Instant.parse("2026-12-06T09:00:00Z"), LONDON))
        assertEquals("Next · Thu 3 Dec · 20:00 · Fulham (H)", TodayRules.nextLine(spursMatch("pre"), SPURS, LONDON))
    }

    @Test fun `section order per state`() {
        fun o(p: Phase?, window: Boolean = false, close: Boolean = false) = TodayRules.order(p, window, close).joinToString(" ")
        assertEquals("F O D N W T P G C", o(Phase.S0))
        assertEquals("F O L A C D N W T P G", o(Phase.S0, window = true))
        assertEquals("F O D N T C G P", o(Phase.S1))
        assertEquals("F O L A C D T N G P", o(Phase.S1, window = true))
        assertEquals("F O L A C D T M", o(Phase.S2))
        assertEquals("F O L A C D T", o(Phase.S3))
        assertEquals("F O L A D C", o(Phase.S4))
        assertEquals("F O L A D C", o(Phase.S5))
        assertEquals("F O L A T D C M", o(Phase.S7))
        assertEquals("F O D N T C P G", o(Phase.S8))
        assertEquals("F O L A C D N T P G", o(Phase.S8, window = true))
        assertEquals("F O L A N T D C G P", o(Phase.Postponed))
        assertEquals("F O N T G P", o(Phase.S0, close = true))
    }

    @Test fun `subtitle picks the first row that applies`() {
        val thu = LocalDate.of(2026, 12, 3)
        assertEquals("Thursday 3 December · Matchweek 13", TodayRules.subtitle(thu, 0, 13, null, null, false))
        assertEquals("Thursday 3 December · 1 live", TodayRules.subtitle(thu, 1, 13, null, null, false))
        assertEquals("Spurs v Fulham off · 6 live", TodayRules.subtitle(thu, 6, 13, "Spurs v Fulham off", null, false))
        assertEquals("Spurs v Fulham postponed", TodayRules.subtitle(thu, 0, 13, "Spurs v Fulham postponed", null, false))
        assertEquals("No Premier League until Sat 21 Nov", TodayRules.subtitle(thu, 0, 13, null, LocalDate.of(2026, 11, 21), false))
        assertEquals("Season over", TodayRules.subtitle(thu, 0, null, null, null, true))
    }

    @Test fun `league-day window opens two hours before the first kick-off and closes at the last whistle`() {
        val pre = week("pre")
        assertEquals(false, TodayRules.windowOpen(week("pre-early"), now("pre-early"), liveRows = false))
        assertEquals(true, TodayRules.windowOpen(pre, now("pre"), liveRows = false))
        assertEquals(true, TodayRules.windowOpen(week("live2"), now("live2"), liveRows = false))
        assertEquals(false, TodayRules.windowOpen(week("ft"), now("ft"), liveRows = false))
        assertEquals(true, TodayRules.windowOpen(week("ft"), now("ft"), liveRows = true))
    }

    @Test fun `rounds group the matchweek's core days`() {
        val rounds = TodayRules.rounds(week("pre"))
        assertEquals(1, rounds.size)
        assertEquals(13, rounds.single().matchweek)
        assertEquals(13, TodayRules.roundFor(rounds, LocalDate.of(2026, 12, 3))?.matchweek)
    }

    private companion object {
        const val MATCH = "2645324"
        const val SPURS = "6"
        const val FULHAM = "54"
        const val ARSENAL = "3"
    }
}
