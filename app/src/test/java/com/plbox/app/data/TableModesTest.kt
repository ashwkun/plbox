package com.plbox.app.data

import com.plbox.app.data.pl.MatchDto
import com.plbox.app.data.pl.Page
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.data.pl.StandingsDto
import com.plbox.app.model.Match
import com.plbox.app.model.Table
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/**
 * Table modes (content.md 5.2, A.2) against recorded payloads: STANDINGS before Spurs v Fulham (3 Dec, both on
 * 12 played) and after it, MW_STANDINGS(12), and matchweeks 12–13 (pre-match, live at 70', full time).
 */
class TableModesTest {
    private inline fun <reified T> load(name: String): T =
        PlApi.json.decodeFromString(javaClass.getResource("/pl/$name")!!.readText())

    private fun table(name: String): Table = PlMappers.table(load<StandingsDto>(name)).let { it.copy(rows = TableModes.rank(it.rows)) }
    private fun week(name: String): List<Match> = load<Page<MatchDto>>(name).data.mapNotNull(PlMappers::match)

    private val standings by lazy { table("standings.json") }
    private val standingsFt by lazy { table("standings_ft.json") }
    private val mw12Table by lazy { table("mw12_standings.json") }
    private val pre by lazy { week("matchweek12.json") + week("matchweek13.json") + week("matchweek14.json") }
    private val live by lazy { week("matchweek12.json") + week("matchweek13_live2.json") + week("matchweek14.json") }
    private val ft by lazy { week("matchweek12.json") + week("matchweek13_ft.json") + week("matchweek14.json") }

    private fun Table.row(abbr: String) = rows.single { it.club.abbr == abbr }

    @Test fun `day window runs from the first kick-off until 06 00 next morning`() {
        // 3 Dec: Spurs v Fulham at 20:00 is the day's only match.
        val evening = TableModes.dayWindow(Instant.parse("2026-12-03T21:29:11Z"), live)!!
        assertEquals(LocalDate.of(2026, 12, 3), evening.date)
        assertEquals(Instant.parse("2026-12-03T20:00:00Z"), evening.firstKickoff)
        assertEquals(Instant.parse("2026-12-04T06:00:00Z"), evening.end)
        // After midnight the window's date is still 3 Dec.
        assertEquals(LocalDate.of(2026, 12, 3), TableModes.dayWindow(Instant.parse("2026-12-04T01:00:00Z"), ft)!!.date)
        // 09:30 on 3 Dec: 2 Dec's window closed at 06:00 and today's opens at 20:00.
        assertNull(TableModes.dayWindow(Instant.parse("2026-12-03T09:30:00Z"), pre))
        assertNull(TableModes.dayWindow(Instant.parse("2026-12-04T06:00:00Z"), ft))
    }

    @Test fun `window status counts live and to-play matches of the window's date`() {
        val w = TableModes.dayWindow(Instant.parse("2026-12-03T21:29:11Z"), live)!!
        val s = TableModes.status(w, live)
        assertEquals(1, s.live)
        assertEquals(0, s.toPlay)
        assertFalse(s.final)
        assertTrue(TableModes.status(w, ft).final)
    }

    @Test fun `counted takes each club's first played FullTime matches`() {
        val counted = TableModes.counted(standings, live)
        val tot = standings.row("TOT").club.id
        val cov = standings.row("COV").club.id
        // Spurs v Fulham is live: not FullTime, so Spurs' counted set is MW12 only (of the fixtures held).
        assertEquals(1, counted[tot]!!.size)
        // Coventry played MW12 and MW13 (1 Dec), both counted by STANDINGS on 13 played.
        assertEquals(2, counted[cov]!!.size)
    }

    @Test fun `TableAt the round's first kick-off is the table after matchweek 12`() {
        val at = TableModes.tableAt(Instant.parse("2026-12-01T20:00:00Z"), standings, live)
        for (r in mw12Table.rows) {
            val mine = at.row(r.club.abbr)
            assertEquals(r.club.abbr, r.overall.points, mine.overall.points)
            assertEquals(r.club.abbr, r.overall.played, mine.overall.played)
            assertEquals(r.club.abbr, r.overall.goalDifference, mine.overall.goalDifference)
            assertEquals(r.club.abbr, r.overall.goalsFor, mine.overall.goalsFor)
            assertEquals(r.club.abbr, r.home.played + r.away.played, mine.home.played + mine.away.played)
        }
        assertEquals(8, at.row("TOT").position)
        assertEquals(16, at.row("COV").position)
    }

    @Test fun `as it stands adds the live score and arrows compare with Baseline`() {
        val w = TableModes.dayWindow(Instant.parse("2026-12-03T21:29:11Z"), live)!!
        val baseline = TableModes.baseline(standings, live, w)
        val now = TableModes.asItStands(standings, live, w)
        assertEquals(11, baseline.row("TOT").position)
        assertEquals(18, baseline.row("TOT").overall.points)
        // 1–1 at 70': a point each.
        assertEquals(8, now.row("TOT").position)
        assertEquals(19, now.row("TOT").overall.points)
        assertEquals(13, now.row("TOT").overall.played)
        assertEquals(1, now.row("TOT").home.drawn - standings.row("TOT").home.drawn)
        assertEquals(16, now.row("FUL").position)
        assertEquals(12, now.row("FUL").overall.points)
        assertEquals(1, now.row("FUL").away.played - standings.row("FUL").away.played)
    }

    @Test fun `once STANDINGS counts the result nothing is added twice and Baseline takes it out`() {
        val w = TableModes.dayWindow(Instant.parse("2026-12-03T22:01:53Z"), ft)!!
        val now = TableModes.asItStands(standingsFt, ft, w)
        assertEquals(19, now.row("TOT").overall.points)
        assertEquals(8, now.row("TOT").position)
        val baseline = TableModes.baseline(standingsFt, ft, w)
        assertEquals(18, baseline.row("TOT").overall.points)
        assertEquals(11, baseline.row("TOT").position)
        assertEquals(11, baseline.row("FUL").overall.points)
    }

    @Test fun `RoundStart is TableAt the latest started round's first kick-off`() {
        val rounds = Rounds.build(pre)
        val (table, at) = TableModes.roundStart(standings, pre, rounds, Instant.parse("2026-12-03T09:30:00Z"))!!
        assertEquals(Instant.parse("2026-12-01T20:00:00Z"), at)
        // Spurs: 8th after matchweek 12, 11th in STANDINGS that morning, so the arrow reads ▼3.
        assertEquals(8, table.row("TOT").position)
        assertEquals(-3, table.row("TOT").position - standings.row("TOT").position)
    }

    @Test fun `ranking breaks ties on goal difference then goals for and marks full ties`() {
        val ranked = TableModes.rank(standings.rows)
        assertEquals(standings.rows.map { it.club.id }, ranked.map { it.club.id })
        val labels = TableModes.positionLabels(ranked)
        assertTrue(labels.values.none { it.startsWith("=") } || labels.values.count { it.startsWith("=") } >= 2)
        // Two rows equal on points, GD and goals for share "=n".
        val a = ranked[5]
        val twin = ranked[6].copy(overall = a.overall.copy(position = 7))
        val tied = TableModes.positionLabels(ranked.take(5) + a + twin + ranked.drop(7))
        assertEquals("=6", tied[a.club.id])
        assertEquals("=6", tied[twin.club.id])
    }

    @Test fun `splits are detected and pre-season tables have none played`() {
        assertTrue(TableModes.hasSplits(standings))
        assertTrue(TableModes.hasSplits(mw12Table))
        val zero = standings.copy(rows = standings.rows.map { r ->
            r.copy(overall = r.overall.copy(played = 0, won = 0, drawn = 0, lost = 0, points = 0), home = r.home.copy(played = 0), away = r.away.copy(played = 0))
        })
        assertTrue(TableModes.preSeason(zero))
        assertFalse(TableModes.preSeason(standings))
        assertNotNull(TableModes.positionLabels(zero.rows))
    }
}
