package com.plbox.app.ui

import com.plbox.app.data.model.Match
import com.plbox.app.data.model.MatchState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object Format {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val hm = DateTimeFormatter.ofPattern("HH:mm")
    private val longDay = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)
    private val shortDay = DateTimeFormatter.ofPattern("EEEE d MMM", Locale.UK)
    private val tinyDay = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)

    fun time(i: Instant): String = hm.format(i.atZone(zone))
    fun localDate(i: Instant): LocalDate = i.atZone(zone).toLocalDate()
    fun today(): LocalDate = LocalDate.now(zone)
    fun longDate(d: LocalDate): String = longDay.format(d)
    fun tinyDate(d: LocalDate): String = tinyDay.format(d)

    fun dayLabel(d: LocalDate, today: LocalDate = today()): String = when (d) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        today.minusDays(1) -> "Yesterday"
        else -> shortDay.format(d)
    }

    /** "Tonight", "Today", "Tomorrow", "Saturday 5 Dec". */
    fun whenLabel(i: Instant): String {
        val z = i.atZone(zone)
        val d = z.toLocalDate()
        return if (d == today() && z.hour >= 17) "Tonight" else dayLabel(d)
    }

    /** What sits where the score goes before and after: time, clock or result marker. */
    fun status(m: Match): String = when (m.state) {
        MatchState.Scheduled -> time(m.kickoff)
        MatchState.Live -> m.clock ?: "Live"
        MatchState.HalfTime -> "HT"
        MatchState.FullTime -> m.clock ?: "FT"
        MatchState.Postponed -> "Postponed"
    }

    fun score(m: Match) = if (m.home.score == null) "v" else "${m.home.score}–${m.away.score}"

    fun signed(n: Int) = if (n > 0) "+$n" else n.toString()
}
