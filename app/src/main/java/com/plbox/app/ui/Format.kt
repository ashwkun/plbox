package com.plbox.app.ui

import com.plbox.app.model.AppClock
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.model.PersonName
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Copy and number formats (design.md 1.9). Every time is shown in the device zone (kickoffs arrive
 * as London local time and are converted when mapped). "Now" is [AppClock], so replays read right.
 */
object Format {
    /** The en dash used in scores ("2–1") and ranges. */
    const val DASH = "–"
    /** The true minus (U+2212) for negative numbers ("−3"). */
    const val MINUS = "−"

    private val hm = DateTimeFormatter.ofPattern("HH:mm", Locale.UK)
    private val tiny = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)
    private val weekdayShort = DateTimeFormatter.ofPattern("EEE", Locale.UK)
    private val dayMonth = DateTimeFormatter.ofPattern("EEEE d MMM", Locale.UK)
    private val full = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)
    private val monthYear = DateTimeFormatter.ofPattern("MMM yyyy", Locale.UK)
    private val monthName = DateTimeFormatter.ofPattern("MMMM", Locale.UK)

    fun zone(): ZoneId = ZoneId.systemDefault()
    fun today(z: ZoneId = zone()): LocalDate = AppClock.today(z)

    /** "16:30", 24-hour, device zone. */
    fun time(i: Instant, z: ZoneId = zone()): String = hm.format(i.atZone(z))

    fun date(i: Instant, z: ZoneId = zone()): LocalDate = i.atZone(z).toLocalDate()

    /** "Sat 5 Dec". */
    fun shortDate(d: LocalDate): String = tiny.format(d)
    fun shortDate(i: Instant, z: ZoneId = zone()): String = shortDate(date(i, z))

    /** "Sat". */
    fun weekday(d: LocalDate): String = weekdayShort.format(d)

    /** "Saturday 5 Dec" (day headers). */
    fun dayHeader(d: LocalDate): String = dayMonth.format(d)

    /** "Thursday 3 December" (Today's subtitle). */
    fun longDate(d: LocalDate): String = full.format(d)

    /** "Apr 2026" (previous-meeting eyebrows). */
    fun monthYear(d: LocalDate): String = monthYear.format(d)

    /** "November". */
    fun month(m: java.time.YearMonth): String = monthName.format(m)

    /** "Today", "Tomorrow", "Yesterday", else "Sat 5 Dec". */
    fun relativeDay(d: LocalDate, today: LocalDate = today()): String = when (d) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        today.minusDays(1) -> "Yesterday"
        else -> shortDate(d)
    }

    /** Day header with relative days: "Today", "Tomorrow", "Saturday 5 Dec". */
    fun relativeDayHeader(d: LocalDate, today: LocalDate = today()): String = when (d) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        today.minusDays(1) -> "Yesterday"
        else -> dayHeader(d)
    }

    /** "in 42 min", "in 3 h", "in 3 days"; "now" when due; "42 min ago" etc. in the past. */
    fun relativeTime(i: Instant, now: Instant = AppClock.now(), z: ZoneId = zone()): String {
        val d = Duration.between(now, i)
        val future = !d.isNegative
        val mins = abs(d.toMinutes())
        val text = when {
            mins < 1 -> return "now"
            mins < 60 -> "$mins min"
            mins < 24 * 60 && date(i, z) == date(now, z) || mins < 12 * 60 -> "${(mins / 60.0).roundToInt()} h"
            else -> {
                val days = abs(ChronoUnit.DAYS.between(date(now, z), date(i, z)))
                if (days == 1L) return if (future) "tomorrow" else "yesterday"
                "$days days"
            }
        }
        return if (future) "in $text" else "$text ago"
    }

    /** "3h ago", "Yesterday", "Sat 5 Dec": news dates. */
    fun ago(i: Instant, now: Instant = AppClock.now(), z: ZoneId = zone()): String {
        val mins = Duration.between(i, now).toMinutes()
        return when {
            mins < 1 -> "Just now"
            mins < 60 -> "${mins}m ago"
            mins < 24 * 60 && date(i, z) == date(now, z) -> "${mins / 60}h ago"
            else -> relativeDay(date(i, z), date(now, z))
        }
    }

    /** "2–1", always home–away. Null scores give null. */
    fun score(home: Int?, away: Int?): String? = if (home == null || away == null) null else "$home$DASH$away"

    fun score(m: Match): String? = score(m.home.score, m.away.score)

    /** Half-time score "HT 1–0", once known. */
    fun halfTime(m: Match): String? = score(m.home.halfTimeScore, m.away.halfTimeScore)?.let { "HT $it" }

    /** "+10", "0", "−3". */
    fun signed(n: Int): String = when {
        n > 0 -> "+$n"
        n < 0 -> "$MINUS${-n}"
        else -> "0"
    }

    /** "+1.6", "−0.4", one decimal. */
    fun signed(x: Double, decimals: Int = 1): String {
        val v = "%.${decimals}f".format(Locale.UK, abs(x))
        return when {
            x > 0.0 && v.any { it in '1'..'9' } -> "+$v"
            x < 0.0 && v.any { it in '1'..'9' } -> "$MINUS$v"
            else -> v
        }
    }

    /** "1st", "2nd", "3rd", "11th", "22nd". */
    fun ordinal(n: Int): String {
        val suffix = if (n % 100 in 11..13) "th" else when (n % 10) {
            1 -> "st"
            2 -> "nd"
            3 -> "rd"
            else -> "th"
        }
        return "$n$suffix"
    }

    /** "60,187". */
    fun thousands(n: Int): String = NumberFormat.getIntegerInstance(Locale.UK).format(n)

    /** xG in match stats: 2 decimals ("1.84"). */
    fun xgMatch(x: Double): String = "%.2f".format(Locale.UK, x)

    /** xG in season figures: 1 decimal ("24.1"). */
    fun xgSeason(x: Double): String = "%.1f".format(Locale.UK, x)

    /** Percentages are integers: "58%". */
    fun percent(x: Double): String = "${x.roundToInt()}%"

    /** "Matchweek 14". The word "Round" appears nowhere. */
    fun matchweek(n: Int): String = "Matchweek $n"

    /**
     * What a match token shows, exactly one state: kickoff time, live minute, HT, FT or P–P
     * (quality bar 21).
     */
    fun status(m: Match): String = when (m.state) {
        MatchState.Scheduled -> time(m.kickoff)
        MatchState.Live -> m.clockLabel ?: "Live"
        MatchState.HalfTime -> "HT"
        MatchState.FullTime -> "FT"
        MatchState.Postponed -> "P${DASH}P"
    }

    /** The ground up to its first comma ("Tottenham Hotspur Stadium"). */
    fun ground(venue: String?): String? = venue?.substringBefore(',')?.trim()?.takeIf { it.isNotEmpty() }

    // ---- Names (design.md 0.2.2) ----------------------------------------------------------------

    /** Full name: SQUAD display, else "first last". */
    fun full(n: PersonName): String = n.display.ifBlank { "${n.first} ${n.last}".trim() }

    /** Short name: the last name; mononyms stay whole. */
    fun short(n: PersonName): String = n.surname

    /** Initialled "B. Saka", only where a slot is narrow; mononyms stay whole. */
    fun initialled(n: PersonName): String = n.short

    /** Two-letter initials for fallbacks ("BS"). */
    fun initials(n: PersonName): String {
        val parts = full(n).split(' ').filter { it.isNotBlank() }
        return when {
            parts.isEmpty() -> ""
            parts.size == 1 -> parts[0].take(2)
            else -> "${parts.first().first()}${parts.last().first()}"
        }.uppercase()
    }
}
