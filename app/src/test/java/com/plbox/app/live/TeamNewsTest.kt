package com.plbox.app.live

import com.plbox.app.data.AlertSources
import com.plbox.app.data.pl.PlApi
import com.plbox.app.live.AlertFixtures.KICKOFF
import com.plbox.app.live.AlertFixtures.LONDON
import com.plbox.app.live.AlertFixtures.SPURS
import com.plbox.app.live.AlertFixtures.match
import com.plbox.app.model.Clubs
import com.plbox.app.model.MatchState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

/** The team-news digest (content.md 6.3): copy, change detection and timing, from the recorded FPL payload. */
class TeamNewsTest {
    private val fpl: Map<String, FplNote> by lazy {
        val text = javaClass.classLoader!!.getResource("alerts/fpl_boot_tot_ful.json")!!.readText()
        AlertSources.parseFpl(PlApi.json.parseToJsonElement(text))
    }
    private val baseline get() = fpl.mapValues { TeamNews.Seen.of(it.value) }

    @Test fun detailReadsFplNews() {
        assertEquals("ankle, return unknown", TeamNews.detail("Ankle injury - Unknown return date"))
        assertEquals("hip, back 12 Dec", TeamNews.detail("Hip injury - Expected back 12 Dec"))
        assertEquals("return unknown", TeamNews.detail("Unspecified injury - Unknown return date"))
        assertEquals("knock", TeamNews.detail("Knock - 75% chance of playing"))
        assertEquals(null, TeamNews.detail(""))
    }

    @Test fun firstRunOnlyRecordsTheBaseline() {
        assertEquals(emptyList<String>(), TeamNews.lines(null, fpl, SPURS))
        assertEquals(emptyList<String>(), TeamNews.lines(baseline, fpl, SPURS))
    }

    @Test fun changesInTheS1Order() {
        val tel = fpl.values.first { it.name == "Tel" }
        val savio = fpl.values.first { it.name == "Sávio" }
        val mudryk = fpl.values.first { it.name == "Mudryk" }
        val now = fpl +
            (tel.playerId to tel.copy(status = "a", chance = null, news = "")) +
            (savio.playerId to savio.copy(status = "d", chance = 75, news = "Hamstring injury - 75% chance of playing")) +
            (mudryk.playerId to mudryk.copy(news = "Ankle injury - Expected back 20 Dec"))
        assertEquals(
            listOf("Tel back in contention", "Mudryk out (ankle, back 20 Dec)", "Sávio doubtful (hamstring, 75%)"),
            TeamNews.lines(baseline, now, SPURS),
        )
        // Fulham's changes are not Spurs' team news; loans and transfers (`u`) never are.
        val richarlison = fpl.values.first { it.name == "Richarlison" }
        val other = fpl + (richarlison.playerId to richarlison.copy(news = "Has joined Everton permanently"))
        assertEquals(emptyList<String>(), TeamNews.lines(baseline, other, SPURS))
    }

    @Test fun suspensionsNameTheEnd() {
        val vdv = FplNote("1", SPURS, "Van de Ven", "s", 0, "Suspended until 13 Dec", 5)
        val prev = mapOf("1" to TeamNews.Seen("a", null, ""))
        assertEquals(listOf("Van de Ven suspended until 13 Dec"), TeamNews.lines(prev, mapOf("1" to vdv), SPURS))
    }

    @Test fun digestCopy() {
        val next = match(state = MatchState.Scheduled, home = null, away = null, clock = null, half = null)
        val spec = TeamNews.spec(Clubs.get(SPURS), listOf("Tel back in contention", "Mudryk out (ankle, return unknown)"), next, KICKOFF.minus(Duration.ofDays(1)))
        assertEquals("Spurs team news", spec.title)
        assertEquals("Tel back in contention · Mudryk out (ankle, return unknown)", spec.text)
        assertEquals(Channels.NEWS, spec.channel)
        assertEquals("tn:6", spec.tag)
        assertEquals("plbox://match/2645324?section=preview", spec.link)
        assertTrue(spec.silent)
        val far = TeamNews.spec(Clubs.get(SPURS), listOf("Tel back in contention"), next, KICKOFF.minus(Duration.ofDays(9)))
        assertEquals("plbox://club/6", far.link)
    }

    @Test fun slots() {
        val ko = match(state = MatchState.Scheduled, home = null, away = null, clock = null, half = null)
        // Wednesday 09:00: no match that day, so 18:00 London.
        assertEquals(Instant.parse("2026-12-02T18:00:00Z"), TeamNews.nextSlot(Instant.parse("2026-12-02T09:00:00Z"), LONDON, listOf(ko)))
        // Match day: kick-off − 3 h replaces 18:00.
        assertEquals(Instant.parse("2026-12-03T17:00:00Z"), TeamNews.nextSlot(Instant.parse("2026-12-03T09:00:00Z"), LONDON, listOf(ko)))
        // After the match-day slot: the next day's 18:00.
        assertEquals(Instant.parse("2026-12-04T18:00:00Z"), TeamNews.nextSlot(Instant.parse("2026-12-03T17:30:00Z"), LONDON, listOf(ko)))
        // A postponed date is an ordinary day.
        val off = ko.copy(state = MatchState.Postponed)
        assertEquals(Instant.parse("2026-12-03T18:00:00Z"), TeamNews.nextSlot(Instant.parse("2026-12-03T09:00:00Z"), LONDON, listOf(off)))
    }

    @Test fun quietAroundTheMatch() {
        val ko = match(state = MatchState.Scheduled, home = null, away = null, clock = null, half = null)
        assertFalse(TeamNews.quiet(KICKOFF.minus(Duration.ofMinutes(76)), listOf(ko)))
        assertTrue(TeamNews.quiet(KICKOFF.minus(Duration.ofMinutes(75)), listOf(ko)))
        assertTrue(TeamNews.quiet(KICKOFF.plus(Duration.ofMinutes(30)), listOf(match())))
    }
}
