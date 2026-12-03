package com.plbox.app.ui

import com.plbox.app.model.AppClock
import com.plbox.app.model.PersonName
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class FormatTest {
    private val london = ZoneId.of("Europe/London")

    @After fun tearDown() = AppClock.reset()

    @Test fun `copy rules`() {
        assertEquals("2–1", Format.score(2, 1))
        assertEquals("−3", Format.signed(-3))
        assertEquals("+10", Format.signed(10))
        assertEquals("0", Format.signed(0))
        assertEquals("+1.6", Format.signed(1.6))
        assertEquals("−0.4", Format.signed(-0.42))
        assertEquals("1st", Format.ordinal(1))
        assertEquals("2nd", Format.ordinal(2))
        assertEquals("3rd", Format.ordinal(3))
        assertEquals("11th", Format.ordinal(11))
        assertEquals("12th", Format.ordinal(12))
        assertEquals("22nd", Format.ordinal(22))
        assertEquals("60,187", Format.thousands(60187))
        assertEquals("1.84", Format.xgMatch(1.8381))
        assertEquals("24.1", Format.xgSeason(24.0939))
        assertEquals("58%", Format.percent(57.6))
        assertEquals("Matchweek 14", Format.matchweek(14))
        assertEquals("Tottenham Hotspur Stadium", Format.ground("Tottenham Hotspur Stadium, London"))
    }

    @Test fun `dates and relative days`() {
        val today = LocalDate.of(2026, 12, 3)
        assertEquals("Sat 5 Dec", Format.shortDate(LocalDate.of(2026, 12, 5)))
        assertEquals("Today", Format.relativeDay(today, today))
        assertEquals("Tomorrow", Format.relativeDay(today.plusDays(1), today))
        assertEquals("Yesterday", Format.relativeDay(today.minusDays(1), today))
        assertEquals("Thursday 3 December", Format.longDate(today))
        assertEquals("Saturday 5 Dec", Format.dayHeader(LocalDate.of(2026, 12, 5)))
    }

    @Test fun `relative times`() {
        val now = Instant.parse("2026-12-03T19:48:00Z")
        assertEquals("in 42 min", Format.relativeTime(Instant.parse("2026-12-03T20:30:00Z"), now, london))
        assertEquals("in 3 days", Format.relativeTime(Instant.parse("2026-12-06T16:30:00Z"), now, london))
        assertEquals("tomorrow", Format.relativeTime(Instant.parse("2026-12-04T20:00:00Z"), now, london))
        assertEquals("now", Format.relativeTime(now, now, london))
        assertEquals("3h ago", Format.ago(Instant.parse("2026-12-03T16:30:00Z"), now, london))
    }

    @Test fun `app clock drives today`() {
        AppClock.pin(Instant.parse("2026-12-03T19:54:29Z"))
        assertEquals(LocalDate.of(2026, 12, 3), Format.today(london))
    }

    @Test fun `name forms`() {
        val saka = PersonName("Bukayo", "Saka", "Bukayo Saka")
        assertEquals("Bukayo Saka", Format.full(saka))
        assertEquals("Saka", Format.short(saka))
        assertEquals("B. Saka", Format.initialled(saka))
        assertEquals("BS", Format.initials(saka))
        val rodri = PersonName("Rodrigo", "Hernández", "Rodri")
        assertEquals("Rodri", Format.short(rodri))
        assertEquals("Rodri", Format.initialled(rodri))
    }
}
