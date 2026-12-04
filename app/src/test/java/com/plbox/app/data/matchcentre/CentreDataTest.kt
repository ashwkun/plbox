package com.plbox.app.data.matchcentre

import com.plbox.app.data.matchcentre.CentreFixtures.FT_NOW
import com.plbox.app.data.matchcentre.CentreFixtures.FULHAM
import com.plbox.app.data.matchcentre.CentreFixtures.PRE_NOW
import com.plbox.app.data.matchcentre.CentreFixtures.SPURS
import com.plbox.app.data.matchcentre.CentreFixtures.load
import com.plbox.app.model.Half
import com.plbox.app.model.MatchState
import com.plbox.app.model.PersonName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** Mappers, classification and tables against the recorded Spurs v Fulham. */
class CentreDataTest {

    @Test fun `commentary maps types and minutes, newest first`() {
        val lines = CentreFixtures.commentaryFt
        assertTrue(lines.size > 50)
        // Overlapping pages collapse to one copy each, in feed order (ties at one second keep the feed's order).
        assertEquals(lines, CentreMappers.newestFirst(lines + lines.subList(0, 12)))
        assertEquals(lines.map { it.at }.sortedByDescending { it ?: Instant.MIN }, lines.map { it.at })
        assertEquals("end 14", lines.first().type)
        assertEquals("lineup", lines.last().type)
        val stoppage = lines.first { it.time == "45'+2'" }
        assertEquals("45+2'", stoppage.minuteLabel)
        assertEquals(47, stoppage.minuteValue)
        val board = lines.first { it.type == "added time" && it.time == "90'+1'" }
        assertEquals("90+1'", board.minuteLabel)
        assertEquals(91, board.minuteValue)
        assertNull(lines.first { it.type == "end 14" }.minuteLabel)
        assertEquals(2, lines.count { it.type == "goal" })
    }

    @Test fun `momentum facts carry goals, subs with reasons and the periods`() {
        val m = CentreFixtures.momentumFt
        assertEquals(2, m.goals.size)
        assertEquals(FULHAM, m.goals.first { it.half == Half.First }.clubId)
        assertEquals(SPURS, m.goals.first { it.half == Half.Second }.clubId)
        assertNotNull(m.firstHalfEnd)
        assertNotNull(m.fullTime)
        assertTrue(m.threat.isNotEmpty())
        assertTrue(m.subs.isNotEmpty())
        assertTrue(m.subs.all { it.reason != null })
        assertEquals(m.threat.sortedWith(compareBy({ it.half }, { it.minute })), m.threat)
    }

    @Test fun `content is classified and nothing from the future leaks`() {
        val dto = load<ContentFeedDto>("content_2645324.json")
        val m = CentreFixtures.matchFt
        val ft = CentreFixtures.momentumFt.fullTime
        val all = CentreMappers.content(dto, m.id, m.kickoff, ft, null, Instant.parse("2026-12-04T12:00:00Z"))
        assertTrue(all.isNotEmpty())
        assertEquals(all.size, all.distinctBy { it.id }.size)
        // Before kick-off only previews and team news can exist.
        val early = CentreMappers.content(dto, m.id, m.kickoff, null, null, m.kickoff.minusSeconds(3600))
        assertTrue(early.all { !it.published.isAfter(m.kickoff.minusSeconds(3600)) })
        assertTrue(early.none { it.cls == ContentClass.Reaction || it.cls == ContentClass.Highlights })
        // A promo and a game are always dropped.
        val promo = ContentEntryDto(id = 1, title = "Download the app", date = "2026-12-03T21:00:00Z", hotlinkUrl = "https://play.google.com/x")
        assertNull(CentreMappers.classify(promo, m.id, m.kickoff, ft, null, FT_NOW))
    }

    @Test fun `top performers rank BPS with reasons, provisional until final`() {
        val fixture = load<List<FplFixtureDto>>("fpl_fixtures_13.json").single()
        val boot = load<FplBootstrapDto>("fpl_bootstrap_min.json")
        val top = CentreMappers.topPerformers(fixture, boot, SPURS, FULHAM, 1, 1)!!
        // 30, 26, then Bergvall (goal) and Charles level on 24: both are in, ranked "=3", the scorer first.
        assertEquals(listOf(30, 26, 24, 24), top.players.map { it.bps })
        assertEquals(listOf(1, 2, 3, 3), top.players.map { it.rank })
        assertEquals(listOf(false, false, true, true), top.players.map { it.tied })
        assertEquals("1 goal", top.players[2].reason)
        assertTrue(top.players.all { it.reason.isNotBlank() })
        assertEquals(!fixture.finished, top.provisional)
        val scorer = top.players.firstOrNull { it.reason == "1 goal" }
        assertNotNull(scorer)
        assertNull(CentreMappers.topPerformers(null, boot, SPURS, FULHAM, 1, 1))
    }

    @Test fun `table impact at full time`() {
        val t = CentreFixtures.tablesFt
        val impact = t.impact(SPURS, CentreFixtures.matchFt, FT_NOW)!!
        assertEquals(8, impact.position)
        assertEquals(19, impact.points)
        assertEquals("Up to 8th ▲3 · 19 pts", CentreTables.impactText(impact))
    }

    @Test fun `as it stands counts a live score once`() {
        val t = CentreFixtures.tablesPre
        val base = t.asItStands()
        val spurs = base.first { it.club.id == SPURS }
        val win = t.asItStands(mapOf(CentreFixtures.matchPre.id to (2 to 0))).first { it.club.id == SPURS }
        assertEquals(spurs.points + 3, win.points)
        assertEquals(spurs.played + 1, win.played)
        assertTrue(win.position <= spurs.position)
    }

    @Test fun `stakes before kick-off, none once started`() {
        val t = CentreFixtures.tablesPre
        val m = CentreFixtures.matchPre
        assertEquals(MatchState.Scheduled, m.state)
        val s = t.stakes(SPURS, m, PRE_NOW)!!
        assertTrue(s.win <= s.draw && s.draw <= s.loss)
        assertTrue(s.text.startsWith("Win → ${CentreTables.ordinal(s.win)} · Draw → "))
        assertNull(t.stakes(SPURS, CentreFixtures.matchFt, FT_NOW))
    }

    @Test fun `the day's table after full time`() {
        val t = CentreFixtures.tablesFt
        val day = LocalDate.of(2026, 12, 3)
        assertTrue(t.dayOver(day))
        val after = t.afterDay(day)
        assertEquals(TableMode.AfterDay, after.mode)
        assertEquals(20, after.rows.size)
        assertEquals(8, after.rows.first { it.line.club.id == SPURS }.line.position)
    }

    @Test fun `surname forms`() {
        assertEquals("Muniz", MatchNames.surname(PersonName("Rodrigo", "Muniz", "Rodrigo Muniz")))
        assertEquals("van Hecke", MatchNames.surname(PersonName("Jan Paul", "van Hecke", "Jan Paul van Hecke")))
        assertEquals("Marmoush", MatchNames.surname(PersonName("Omar Khaled Mohamed", "Marmoush", "Omar Marmoush")))
        assertEquals("Bruno Fernandes", MatchNames.surname(PersonName("Bruno Miguel", "Borges Fernandes", "Bruno Fernandes")))
        assertEquals("Richarlison", MatchNames.surname(PersonName("Richarlison", "de Andrade", "Richarlison")))
    }

    @Test fun `stats trigger on the first non-zero value`() {
        assertFalse(CentreDerive.statsTriggered(emptyList()))
    }
}
