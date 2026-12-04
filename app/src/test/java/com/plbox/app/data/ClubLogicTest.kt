package com.plbox.app.data

import com.plbox.app.data.pl.ManagerRowDto
import com.plbox.app.data.pl.MatchDto
import com.plbox.app.data.pl.Page
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.data.pl.StandingsDto
import com.plbox.app.model.Half
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** Club page derivations (content.md 2.4 focus, A.2 tables) on the recorded MW12–14 fixtures. */
class ClubLogicTest {
    private inline fun <reified T> load(path: String): T =
        PlApi.json.decodeFromString(javaClass.getResource(path)!!.readText())

    private val table by lazy { PlMappers.table(load<StandingsDto>("/pl/standings.json")) }
    private val mw12Table by lazy { PlMappers.table(load<StandingsDto>("/pl/mw12_standings.json")) }
    private val matches: List<Match> by lazy {
        listOf("matchweek12.json", "matchweek13.json", "matchweek14.json")
            .flatMap { load<Page<MatchDto>>("/pl/$it").data.mapNotNull(PlMappers::match) }
    }
    private fun match(id: String) = matches.single { it.id == id }

    /**
     * The recorded weeks plus, per club, enough earlier finished matches (against a phantom side) to make its history
     * as long as STANDINGS' `played`, as SeasonIndex's full season is in the app. TableAt relies on that history.
     */
    private val season: List<Match> by lazy {
        val template = matches.first()
        val phantom = com.plbox.app.model.Clubs.get("999", "Phantom", "Phantom", "PHA")
        matches + table.rows.flatMap { row ->
            val have = matches.count { it.involves(row.club.id) && it.isFinished }
            (0 until (row.overall.played - have).coerceAtLeast(0)).map { i ->
                template.copy(
                    id = "pad-${row.club.id}-$i",
                    kickoff = t("2026-08-01T14:00:00Z").plus(java.time.Duration.ofDays(i.toLong() * 7)),
                    state = MatchState.FullTime,
                    home = template.home.copy(club = row.club, score = 0),
                    away = template.away.copy(club = phantom, score = 0),
                    matchweek = i + 1,
                )
            }
        }
    }
    private fun t(s: String): Instant = Instant.parse(s)

    private val ARS = "3"
    private val SPURS = "6"
    private val FULHAM = "54"
    private val CHELSEA = "8"

    // ---- Focus (2.4) ---------------------------------------------------------------------------

    @Test fun `match day before the line-ups, then line-ups out`() {
        val now = t("2026-12-03T12:00:00Z")
        val f = ClubLogic.focus(matches, SPURS, now)
        assertEquals("2645324", f.match?.id)
        assertEquals(ClubState.MatchDay, f.state)
        // The next match is the one after the focus.
        assertEquals("2645334", f.next?.id)
        val out = ClubLogic.focus(matches, SPURS, now) { it.id == "2645324" }
        assertEquals(ClubState.LineupsOut, out.state)
    }

    @Test fun `live second half outranks everything`() {
        val live = matches.map { if (it.id == "2645324") it.copy(state = MatchState.Live, half = Half.Second) else it }
        val f = ClubLogic.focus(live, FULHAM, t("2026-12-03T21:10:00Z"))
        assertEquals("2645324", f.match?.id)
        assertEquals(ClubState.SecondHalf, f.state)
        assertTrue(f.state.live)
    }

    @Test fun `a result is held until the hold end, then the next match takes over`() {
        // Brentford 1–1 Arsenal kicked off Tue 2 Dec 20:15; FT is estimated at 22:10.
        val justAfter = ClubLogic.focus(matches, ARS, t("2026-12-03T00:30:00Z"))
        assertEquals("2645317", justAfter.match?.id)
        assertEquals(ClubState.JustFinished, justAfter.state)

        val morning = ClubLogic.focus(matches, ARS, t("2026-12-03T09:00:00Z"))
        assertEquals("2645317", morning.match?.id)
        assertEquals(ClubState.Finished, morning.state)

        // Hold end: the later of 08:00 the next morning and the earlier of FT + 24 h and next KO − 24 h.
        val hold = ClubLogic.holdEnd(match("2645317"), match("2645334"))
        assertEquals(t("2026-12-03T22:10:00Z"), hold)

        val after = ClubLogic.focus(matches, ARS, t("2026-12-04T00:00:00Z"))
        assertEquals("2645334", after.match?.id)
        assertEquals(ClubState.Next, after.state)
        assertEquals("2645317", after.last?.id)
    }

    @Test fun `hold end never runs past the day before the next kick-off`() {
        val last = match("2645317")
        val soon = match("2645334").copy(kickoff = t("2026-12-03T19:00:00Z"))
        // Next KO − 24 h (2 Dec 19:00) is before 08:00 on 3 Dec, so the morning wins.
        assertEquals(t("2026-12-03T08:00:00Z"), ClubLogic.holdEnd(last, soon))
    }

    @Test fun `postponed and far-off matches`() {
        val m = match("2645334")
        assertEquals(ClubState.Quiet, ClubLogic.stateOf(m, t("2026-11-20T12:00:00Z")))
        assertEquals(ClubState.Next, ClubLogic.stateOf(m, t("2026-12-01T12:00:00Z")))
        assertEquals(ClubState.Off, ClubLogic.stateOf(m.copy(state = MatchState.Postponed), t("2026-12-01T12:00:00Z")))
    }

    // ---- Tables (A.2) ----------------------------------------------------------------------------

    @Test fun `TableAt the first MW13 kick-off is the MW12 table`() {
        val at = ClubLogic.tableAt(table, season, t("2026-12-01T20:00:00Z"))
        mw12Table.rows.forEach { row ->
            val line = at.single { it.club.id == row.club.id }
            assertEquals(row.club.shortName, row.overall.points, line.points)
            assertEquals(row.club.shortName, row.overall.goalsFor - row.overall.goalsAgainst, line.goalDifference)
            assertEquals(row.club.shortName, row.overall.played, line.played)
        }
    }

    @Test fun `as it stands adds a live score that STANDINGS hasn't counted`() {
        val live = season.map {
            if (it.id == "2645324") it.copy(state = MatchState.Live, home = it.home.copy(score = 2), away = it.away.copy(score = 1)) else it
        }
        val now = ClubLogic.asItStands(table, live)
        val spursBefore = table.rows.single { it.club.id == SPURS }.overall
        val fulhamBefore = table.rows.single { it.club.id == FULHAM }.overall
        val spurs = now.single { it.club.id == SPURS }
        val fulham = now.single { it.club.id == FULHAM }
        assertEquals(spursBefore.points + 3, spurs.points)
        assertEquals(spursBefore.played + 1, spurs.played)
        assertEquals(fulhamBefore.points, fulham.points)
        assertEquals(fulhamBefore.goalsAgainst + 2, fulham.goalsAgainst)
        // Ranked 1..20 with no gaps.
        assertEquals((1..20).toList(), now.map { it.position })
        // With the score not live yet, nothing changes.
        assertEquals(ClubLogic.lines(table).map { it.points }.sorted(), ClubLogic.asItStands(table, season).map { it.points }.sorted())
    }

    @Test fun `table impact of a finished day`() {
        val now = t("2026-12-03T09:00:00Z")
        val i = ClubLogic.impact(table, season, match("2645318"), CHELSEA, now)!!
        val row = table.rows.single { it.club.id == CHELSEA }
        assertEquals(row.position, i.after)
        assertEquals(row.overall.points, i.points)
        assertTrue("Chelsea won and climbed", i.before > i.after)
        assertFalse(i.asItStands)
        assertTrue(i.dayEnded)
        assertEquals(LocalDate.of(2026, 12, 2), i.date)
        val text = ClubLogic.impactText(i) { "Tue 2 Dec" }
        assertTrue(text, text.startsWith("After Tue 2 Dec: up to ${ClubLogic.ordinal(i.after)} ▲${i.before - i.after} · ${i.points} pts"))
    }

    @Test fun `impact copy`() {
        val d = LocalDate.of(2026, 12, 3)
        assertEquals("Up to 7th ▲4 · 21 pts · as it stands", ClubLogic.impactText(TableImpact(11, 7, 21, asItStands = true, dayEnded = false, date = d)) { "Thu 3 Dec" })
        assertEquals("After Thu 3 Dec: down to 12th ▼3 · 15 pts", ClubLogic.impactText(TableImpact(9, 12, 15, asItStands = false, dayEnded = true, date = d)) { "Thu 3 Dec" })
        assertEquals("Stay 1st · 30 pts", ClubLogic.impactText(TableImpact(1, 1, 30, asItStands = false, dayEnded = false, date = d)) { "Thu 3 Dec" })
        assertEquals("As it stands: 9th ▲2", ClubLogic.asItStandsText(9, 11))
        assertEquals("As it stands: 12th ▼1", ClubLogic.asItStandsText(12, 11))
        assertNull(ClubLogic.asItStandsText(11, 11))
    }

    @Test fun `stakes before Spurs v Fulham`() {
        val s = ClubLogic.stakes(table, season, match("2645324"), SPURS, t("2026-12-03T12:00:00Z"))
        assertNotNull(s)
        s!!
        assertTrue(s.win <= s.draw && s.draw <= s.defeat)
        assertTrue(s.win < s.defeat)
        // Every other MW13 match is finished: no qualifier.
        assertNull(s.qualifier)
        assertEquals(
            "Win → ${ClubLogic.ordinal(s.win)} · Draw → ${ClubLogic.ordinal(s.draw)} · Defeat → ${ClubLogic.ordinal(s.defeat)}",
            ClubLogic.stakesText(s),
        )
        assertEquals("Win → 7th · Draw → 9th · Defeat → 12th · before today's other games", ClubLogic.stakesText(Stakes(7, 9, 12, "before today's other games")))
    }

    @Test fun `club-centred window clamps at the ends`() {
        val lines = ClubLogic.lines(table)
        assertEquals((1..5).toList(), ClubLogic.around(lines, ARS).map { it.position })
        val last = lines.maxBy { it.position }
        assertEquals((16..20).toList(), ClubLogic.around(lines, last.club.id).map { it.position })
        val mid = lines.single { it.position == 10 }
        assertEquals((8..12).toList(), ClubLogic.around(lines, mid.club.id).map { it.position })
        assertTrue(ClubLogic.around(lines, "nope").isEmpty())
    }

    @Test fun `form is oldest first and results only`() {
        val form = ClubLogic.form(matches, ARS)
        assertEquals(listOf("2645305", "2645317"), form.map { it.id })
        assertEquals(2, ClubLogic.results(matches, ARS).size)
    }

    @Test fun `day window rolls over at 06 00 London`() {
        assertEquals(LocalDate.of(2026, 12, 2), ClubLogic.windowDate(matches, t("2026-12-03T05:00:00Z")))
        assertEquals(LocalDate.of(2026, 12, 3), ClubLogic.windowDate(matches, t("2026-12-03T07:00:00Z")))
        assertTrue(ClubLogic.dayOver(matches, LocalDate.of(2026, 12, 2)))
        assertFalse(ClubLogic.dayOver(matches, LocalDate.of(2026, 12, 3)))
    }

    @Test fun ordinals() {
        assertEquals(
            listOf("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st", "22nd", "23rd", "101st", "111th"),
            listOf(1, 2, 3, 4, 11, 12, 13, 21, 22, 23, 101, 111).map(ClubLogic::ordinal),
        )
    }

    // ---- Placeholder kick-offs (2.2 Time TBC) ----------------------------------------------------------

    @Test fun `a matchweek with six or more matches on one instant is on a placeholder`() {
        val base = season.first { it.isFinished }
        val slot = t("2027-03-20T15:00:00Z")
        fun mw(n: Int, onSlot: Int, rest: Int) = (0 until onSlot).map { i -> base.copy(id = "$n-p$i", matchweek = n, kickoff = slot, state = MatchState.Scheduled) } +
            (0 until rest).map { i -> base.copy(id = "$n-r$i", matchweek = n, kickoff = slot.plusSeconds(3600L * (i + 1)), state = MatchState.Scheduled) }
        val ids = ClubLogic.placeholders(mw(30, 10, 0) + mw(20, 5, 5) + mw(25, 6, 4) + mw(38, 10, 0))
        assertEquals(10 + 6, ids.size)
        assertTrue("30-p0" in ids && "25-p5" in ids)
        assertFalse("25-r0" in ids)
        // Five on one instant is a confirmed slate; matchweek 38 always kicks off together.
        assertFalse("20-p0" in ids)
        assertFalse("38-p0" in ids)
    }

    // ---- XI changes (S3) -----------------------------------------------------------------------------

    @Test fun `XI changes against the previous match`() {
        val l = load<com.plbox.app.data.pl.LineupsDto>("/pl/lineups.json")
        val now = PlMappers.lineup(l.home!!, "88")!!
        assertEquals(ClubLogic.xiChanges(now, now), XiChanges(emptyList(), emptyList()))
        assertEquals(listOf("Unchanged XI"), com.plbox.app.ui.club.ClubCopy.changes(ClubLogic.xiChanges(now, now)))
        // The previous XI had two bench players in place of the last two starters.
        val dropped = now.starters.takeLast(2)
        val swapped = now.bench.take(2)
        val before = now.copy(lines = now.lines.map { line -> line.map { p -> if (p in dropped) swapped[dropped.indexOf(p)] else p } })
        val c = ClubLogic.xiChanges(now, before)
        assertEquals(dropped.map { it.ref.id }, c.ins.map { it.id })
        assertEquals(swapped.map { it.ref.id }, c.outs.map { it.id })
        val copy = com.plbox.app.ui.club.ClubCopy.changes(c)
        assertEquals(
            listOf(
                "2 changes · in: ${dropped[0].ref.name.surname}, ${dropped[1].ref.name.surname}",
                "Out: ${swapped[0].ref.name.surname}, ${swapped[1].ref.name.surname}",
            ),
            copy,
        )
        val one = ClubLogic.xiChanges(now, now.copy(lines = now.lines.map { line -> line.map { p -> if (p == dropped[1]) swapped[1] else p } }))
        assertEquals(listOf("1 change: ${dropped[1].ref.name.surname} in for ${swapped[1].ref.name.surname}"), com.plbox.app.ui.club.ClubCopy.changes(one))
    }

    // ---- Managers ---------------------------------------------------------------------------------

    @Test fun `manager is the actively managing spell`() {
        val rows = load<Page<ManagerRowDto>>("/ext/pl-managers/managers_season2026.json").data
        val m = ClubLogic.manager(rows, SPURS)!!
        assertEquals("De Zerbi", m.name.last)
        assertEquals("Roberto", m.name.first)
        assertEquals(LocalDate.of(2026, 3, 31), m.since)
        assertEquals("Italian", m.country?.demonym)
        assertNull(ClubLogic.manager(rows, "nope"))
        // Every current club has one.
        com.plbox.app.model.Clubs.current.forEach { c -> assertNotNull(c.shortName, ClubLogic.manager(rows, c.id)) }
    }
}
