package com.plbox.app.data

import com.plbox.app.data.pl.EventsDto
import com.plbox.app.data.pl.LineupsDto
import com.plbox.app.data.pl.MatchDto
import com.plbox.app.data.pl.Page
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.data.pl.SideStatsDto
import com.plbox.app.data.pl.StandingsDto
import com.plbox.app.model.EventKind
import com.plbox.app.model.Half
import com.plbox.app.model.LineupPlayer
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.NewsItem
import com.plbox.app.model.NewsKind
import com.plbox.app.model.PersonName
import com.plbox.app.model.PlayerRef
import com.plbox.app.model.Position
import com.plbox.app.model.StatFormat
import com.plbox.app.ui.match.lineDepths
import com.plbox.app.ui.match.mayWrap
import com.plbox.app.ui.match.segmentWidths
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

/** Match centre derivations (content.md 4.3, 4.4, 4.7) on the recorded Spurs v Fulham, 3 Dec 2026. */
class MatchCentreTest {
    private inline fun <reified T> md(name: String): T =
        PlApi.json.decodeFromString(javaClass.getResource("/match-detail/$name")!!.readText())

    private inline fun <reified T> fpl(name: String): T =
        PlApi.json.decodeFromString(javaClass.getResource("/ext/fpl/$name")!!.readText())

    private val pre by lazy { PlMappers.match(md<MatchDto>("pre_match.json"))!! }
    private val ft by lazy { PlMappers.match(md<MatchDto>("ft_match.json"))!! }
    private val now = Instant.parse("2026-12-03T19:54:29Z")
    private val boot by lazy { Fpl.parseBoot(fpl<Fpl.BootDto>("bootstrap-static_trimmed.json"), now) }
    private val ftEvents by lazy { PlMappers.events(md<EventsDto>("ft_events.json"), "6", "54") }

    // ---- Stats (4.7) ------------------------------------------------------------------------------

    @Test fun `full stats map sides by team id although the feed lists the away side first`() {
        val sides = md<List<SideStatsDto>>("ft_stats.json")
        assertEquals("Away", sides.first().side)
        val s = MatchCentre.fullStats(sides, "6", "54", ftEvents)
        val xg = s.xg!!
        assertEquals(0.4358, xg.home, 1e-4)
        assertEquals(0.8263, xg.away, 1e-4)
        assertEquals(StatFormat.Decimal, xg.format)
        assertEquals(0.1137, s.xgot!!.home, 1e-4)
        assertEquals(57 to 43, s.possession)
        assertEquals(listOf("Attack", "Passing", "Defence and discipline"), s.groups.map { it.title })
        val attack = s.groups.first().lines.map { it.label }
        assertEquals("Shots", attack.first())
        assertFalse("rows at 0–0 are dropped", "Hit the woodwork" in attack)
        val passing = s.groups[1].lines
        assertEquals(88.0, passing.single { it.key == "passAccuracy" }.home, 0.0) // 484 / 552
        assertEquals(85.0, passing.single { it.key == "passAccuracy" }.away, 0.0) // 360 / 426
    }

    @Test fun `cards take the larger of stats and events when the stats lag`() {
        val lagging = md<List<SideStatsDto>>("ft_stats.json").map { it.copy(stats = it.stats - "totalYelCard") }
        val s = MatchCentre.fullStats(lagging, "6", "54", ftEvents)
        val yellows = s.groups.last().lines.single { it.key == "totalYelCard" }
        assertEquals(1.0, yellows.home, 0.0)
        assertEquals(2.0, yellows.away, 0.0)
        assertTrue(yellows.lowerIsBetter)
    }

    @Test fun `all-zero stats before kick-off are empty`() {
        val s = MatchCentre.fullStats(md<List<SideStatsDto>>("pre_stats.json"), "6", "54")
        assertTrue(s.isEmpty)
        assertNull(s.possession)
    }

    // ---- Line-ups (4.4) ---------------------------------------------------------------------------

    private fun player(id: String, first: String, last: String) =
        LineupPlayer(PlayerRef(id, PersonName(first, last, "$first $last"), Position.Midfielder, "6"), captain = false, starter = true, slot = null)

    @Test fun `changes against the last XI name each player out with a reason`() {
        val spurs = PlMappers.lineup(md<LineupsDto>("pre_lineups.json").home!!, "6")!!
        val benchMan = spurs.bench.first()
        val tel = player("511499", "Mathys", "Tel") // FPL: injured, not in tonight's squad
        val last = spurs.copy(
            lines = spurs.lines.map { line ->
                line.map { p ->
                    when (p.ref.id) {
                        "232787" -> benchMan.copy(starter = true) // Gallagher started tonight instead
                        "547701" -> tel // Gray started tonight instead
                        else -> p
                    }
                }
            },
        )
        val c = MatchCentre.xiChanges(spurs, last, boot)
        assertEquals(2, c.count)
        assertEquals(setOf("232787", "547701"), c.inIds)
        assertEquals(MatchCentre.OutReason.Bench, c.outs.single { it.first.ref.id == benchMan.ref.id }.second)
        assertEquals(MatchCentre.OutReason.Injured, c.outs.single { it.first.ref.id == "511499" }.second)
        val line = MatchCentre.changesLine(c)
        assertTrue(line, line.startsWith("2 changes · In: "))
        assertTrue(line, line.contains("Tel (injured)"))
        assertTrue(line, line.contains("${benchMan.ref.name.surname} (bench)"))
        assertEquals("Unchanged", MatchCentre.changesLine(MatchCentre.xiChanges(spurs, spurs, boot)))
    }

    @Test fun `marks carry goals, assists, cards, half-time subs and bonus`() {
        val marks = MatchCentre.marks(ftEvents, mapOf("244042" to 3))
        val muniz = marks["244042"]!!
        assertEquals(1, muniz.goals)
        assertEquals("71'", muniz.off)
        assertEquals(3, muniz.bonus)
        assertEquals(1, marks["169528"]!!.assists) // Robinson
        assertTrue(marks["469142"]!!.yellow) // van Hecke
        assertEquals("46'", marks["221466"]!!.on) // Senesi, on at the break
        assertEquals("46'", marks["469142"]!!.off)
        val stoppage = MatchEvent("k", EventKind.Substitution, Half.Second, 93, "54", "1", "2")
        assertEquals("90+3'", MatchCentre.subMinute(stoppage))
    }

    @Test fun `the last match before excludes this one and anything later`() {
        val week = md<Page<MatchDto>>("pre_matchweek13.json").data.mapNotNull(PlMappers::match)
        val earlier = week.filter { it.isFinished && it.kickoff.isBefore(pre.kickoff) }
        val form = week + ft
        val last = MatchCentre.lastMatchBefore(form, pre)
        assertNotNull(last)
        assertEquals(earlier.maxOf { it.kickoff }, last!!.kickoff)
        assertFalse(last.id == pre.id)
    }

    // ---- Team news (4.3 block 1) ------------------------------------------------------------------

    @Test fun `team news orders out before doubtful and limits a later match to out and suspended`() {
        val full = MatchCentre.teamNews("31", boot, full = true, now = now)
        assertTrue(full.rows.any { it.status == MatchCentre.NewsStatus.Doubtful && it.chance == 75 })
        val limited = MatchCentre.teamNews("31", boot, full = false, now = now)
        assertTrue(limited.rows.none { it.status == MatchCentre.NewsStatus.Doubtful })
        val spurs = MatchCentre.teamNews("6", boot, full = true, now = now)
        assertTrue(spurs.rows.isNotEmpty())
        assertTrue(spurs.rows.all { it.status == MatchCentre.NewsStatus.Out })
        // Newest news first within a status.
        val updated = spurs.rows.mapNotNull { it.updated }
        assertEquals(updated.sortedDescending(), updated)
        val tel = spurs.rows.single { it.ref.id == "511499" }
        assertEquals("Ankle · back 6 Dec", MatchCentre.detailText(tel))
        assertEquals("updated 26 d ago", MatchCentre.updatedText(tel.updated, now))
    }

    @Test fun `one booking from a ban follows the 19, 32 and 38 match thresholds`() {
        assertTrue(MatchCentre.oneFromBan(4, 14))
        assertFalse(MatchCentre.oneFromBan(4, 20))
        assertTrue(MatchCentre.oneFromBan(9, 32))
        assertFalse(MatchCentre.oneFromBan(9, 33))
        assertTrue(MatchCentre.oneFromBan(14, 37))
        assertFalse(MatchCentre.oneFromBan(5, 14))
    }

    // ---- Stakes (4.3 block 2) ---------------------------------------------------------------------

    @Test fun `stakes apply win, draw and defeat to the table`() {
        val table = PlMappers.table(md<StandingsDto>("pre_standings.json"))
        val week = md<Page<MatchDto>>("pre_matchweek13.json").data.mapNotNull(PlMappers::match)
        val s = MatchCentre.stakes(table, pre, "6", week, now)!!
        assertEquals(7, s.win)
        assertEquals(8, s.draw)
        assertEquals(11, s.loss)
        // The round's last match: no qualifier.
        assertNull(s.qualifier)
        assertEquals("Win → 7th · Draw → 8th · Defeat → 11th", MatchCentre.stakesLine(s) { "${it}th" })
        assertNull("no stakes once the match has started", MatchCentre.stakes(table, ft, "6", week, now))
    }

    // ---- Reading (4.3 block 9) --------------------------------------------------------------------

    private fun item(id: Long, title: String, ago: Duration, matches: List<String> = listOf("2645324"), url: String = "https://example.test/$id") =
        NewsItem(id, NewsKind.Article, title, null, pre.kickoff.minus(ago), null, url, null, emptyList(), matches)

    @Test fun `reading puts team news first and drops blogs, promotions and round-ups`() {
        val items = listOf(
            item(1, "Spurs v Fulham preview: Five things to know", Duration.ofDays(1)),
            item(2, "LIVE: Spurs v Fulham", Duration.ofHours(1)),
            item(3, "Spurs team news: Latest on Maddison", Duration.ofDays(2)),
            item(4, "Matchweek 13 round-up", Duration.ofDays(1), matches = listOf("2645324", "2", "3")),
            item(5, "Win tickets to the final", Duration.ofDays(1)),
            item(6, "Old news", Duration.ofDays(9)),
            item(7, "De Zerbi makes five changes - see the line-up", Duration.ofMinutes(50)),
        )
        val r = MatchCentre.reading(items, pre)
        assertEquals(listOf(7L, 3L, 1L), r.map { it.id })
    }

    // ---- Layout helpers -----------------------------------------------------------------------------

    @Test fun `H2H segments keep an 88 dp floor and share the rest by count`() {
        val w = segmentWidths(listOf(19, 9, 11), 372.dp, 88.dp)
        assertEquals(3, w.size)
        assertTrue(w.all { it >= 88.dp })
        assertEquals(372f, w.sumOf { it.value.toDouble() }.toFloat(), 0.01f)
        assertTrue(w[0] > w[2] && w[2] > w[1])
        assertEquals(List(3) { 124.dp }, segmentWidths(listOf(0, 0, 0), 372.dp, 88.dp))
    }

    @Test fun `pitch lines are spaced by their count, the keeper 44 dp off the goal line, wrapped names get 14 dp more`() {
        // The goal line is 12 dp in from the card edge: the keeper's line centre sits 44 dp beyond it.
        val (four, half4) = lineDepths(listOf(false, false, false, false))
        assertEquals(listOf(56f, 148f, 240f, 332f), four)
        assertEquals(388f, half4, 0.01f)
        val (five, _) = lineDepths(listOf(false, false, false, false, false))
        assertEquals(78f, five[1] - five[0], 0.01f)
        val (wrapped, halfW) = lineDepths(listOf(false, true, false, true))
        assertEquals(listOf(56f, 148f, 254f, 346f), wrapped)
        assertEquals(346f + 14f + 56f, halfW, 0.01f)
        assertTrue(mayWrap("Williams-Barnett") && mayWrap("van de Ven") && !mayWrap("Gallagher"))
    }
}
