package com.plbox.app.ui.table

import com.plbox.app.data.Split
import com.plbox.app.data.TableModes
import com.plbox.app.data.pl.MatchDto
import com.plbox.app.data.pl.Page
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.data.pl.StandingsDto
import com.plbox.app.model.Match
import com.plbox.app.model.Result
import com.plbox.app.model.Table
import com.plbox.app.model.Zone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Table rows as drawn (design.md 3.3): order per split, arrows, zones, gap, form for the time machine, next fixture. */
class TableViewsTest {
    private inline fun <reified T> load(name: String): T =
        PlApi.json.decodeFromString(javaClass.getResource("/pl/$name")!!.readText())

    private fun table(name: String): Table = PlMappers.table(load<StandingsDto>(name)).let { it.copy(rows = TableModes.rank(it.rows)) }
    private fun week(name: String): List<Match> = load<Page<MatchDto>>(name).data.mapNotNull(PlMappers::match)

    private val ft by lazy { week("matchweek12.json") + week("matchweek13_ft.json") + week("matchweek14.json") }
    private val standingsFt by lazy { table("standings_ft.json") }
    private val mw12 by lazy { table("mw12_standings.json") }
    private val now = Instant.parse("2026-12-04T09:00:00Z")

    @Test fun `race chips stay unique when the main club leads the table`() {
        val clubs = standingsFt.rows.map { it.club }
        val leader = clubs.first().id
        assertEquals(listOf(leader), raceDefaults(clubs, leader))
        val chips = raceChips(clubs, raceDefaults(clubs, leader))
        assertEquals(clubs.size, chips.size)
        assertEquals(chips.size, chips.map { it.id }.toSet().size)
        assertEquals(leader, chips.first().id)
        // A different main club comes second, right after the leader.
        val other = clubs[7].id
        assertEquals(listOf(leader, other), raceChips(clubs, raceDefaults(clubs, other)).take(2).map { it.id })
    }

    @Test fun `time machine form is the last results up to the matchweek`() {
        val tot = ft.first { it.home.club.abbr == "TOT" }.home.club.id
        val after12 = TableViews.formAfter(ft, 12)
        val after13 = TableViews.formAfter(ft, 13)
        assertEquals(1, after12[tot]!!.size)
        assertEquals(2, after13[tot]!!.size)
        // Spurs v Fulham finished level on the 3rd.
        assertEquals(Result.Draw, after13[tot]!!.last())
        assertTrue(after13.values.all { it.size <= 5 })
    }

    @Test fun `official view orders by split, labels arrows and gaps, and finds the next fixture`() {
        val view = TableViews.build(TableMode.Official, Split.Overall, standingsFt, mw12, "since Tue 1 Dec", standingsFt, ft, emptyMap(), now)
        assertEquals((1..20).toList(), view.lines.map { it.position })
        val spurs = view.lines.single { it.club.abbr == "TOT" }
        assertEquals(8, spurs.position)
        // 8th after matchweek 12 too.
        assertEquals(0, spurs.movement)
        assertEquals(Zone.ChampionsLeague, view.lines.first().zone)
        assertEquals(Zone.Relegation, view.lines.last().zone)
        assertTrue(view.lines.first().gap <= 0)
        assertEquals(view.lines.first().overall.points - spurs.overall.points, spurs.gap)
        assertEquals("ARS", spurs.next!!.opponentOf(spurs.club.id).club.abbr)

        val home = TableViews.build(TableMode.Official, Split.Home, standingsFt, null, null, standingsFt, ft, emptyMap(), now)
        assertEquals((1..20).toList(), home.lines.map { it.home.position })
        assertTrue(home.lines.all { it.zone == Zone.None && it.movement == null })
        assertNull(home.arrowsLabel)
    }

    @Test fun `time machine rows take the computed form`() {
        val form = TableViews.formAfter(ft, 12)
        val view = TableViews.build(TableMode.Machine, Split.Overall, mw12, null, null, mw12, ft, emptyMap(), now, formOf = form)
        val spurs = view.lines.single { it.club.abbr == "TOT" }
        assertEquals(form[spurs.club.id], spurs.form)
    }
}
