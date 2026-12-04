package com.plbox.app.ui.matches

import com.plbox.app.data.Derive
import com.plbox.app.data.RoundPage
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.model.MatchweekSummary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The Matches filter (design.md 3.2): All | My clubs | Live. */
enum class MatchFilter { All, Mine, Live }

/** One day of a Matches page: its date (device zone) and rows in content.md 5.1 order. */
data class DayGroup(val date: LocalDate, val matches: List<Match>) {
    val live: Int get() = matches.count { it.isLive }
}

/**
 * A Matches page ready to draw: the page's matches with fresh copies swapped in, filtered and grouped by day,
 * the round summary (always over the whole page, whatever the filter) and the moved-match pointers.
 */
data class PageView(
    val number: Int,
    val groups: List<DayGroup>,
    val moved: List<Match>,
    /** All of the page's matches (unfiltered), fresh. */
    val all: List<Match>,
    val summary: MatchweekSummary,
    val live: Int,
    /** Every match is finished or called off: the page is in the past ("Table after matchweek N"). */
    val complete: Boolean,
    /** First kick-off on the page that isn't a placeholder (for "Starts Sat 5 Dec, 12:30"). */
    val firstKickoff: Instant?,
    /** Placeholder kick-offs only: times to be confirmed. */
    val timesTbc: Boolean,
) {
    val empty get() = groups.isEmpty()

    companion object {
        /**
         * Order within a day (content.md 5.1): kick-off, then a followed club first within a slot, then home name.
         * Chronological; live rows never re-sort.
         */
        fun of(
            page: RoundPage,
            fresh: Map<String, Match>,
            followed: Set<String>,
            filter: MatchFilter,
            zone: ZoneId,
        ): PageView {
            val all = page.matches.map { fresh[it.id] ?: it }
            val shown = when (filter) {
                MatchFilter.All -> all
                MatchFilter.Mine -> all.filter { it.home.club.id in followed || it.away.club.id in followed }
                MatchFilter.Live -> all.filter { it.isLive }
            }
            val order = compareBy<Match>(
                { it.kickoff },
                { if (it.home.club.id in followed || it.away.club.id in followed) 0 else 1 },
                { it.home.club.shortName },
            )
            val groups = shown.sortedWith(order).groupBy { it.kickoff.atZone(zone).toLocalDate() }
                .map { (d, ms) -> DayGroup(d, ms) }
            val counted = all.filter { it.state != MatchState.Postponed || it.abandoned }
            return PageView(
                number = page.number,
                groups = groups,
                moved = page.moved.map { fresh[it.id] ?: it },
                all = all,
                summary = Derive.summary(page.number, all),
                live = all.count { it.isLive },
                complete = all.isNotEmpty() && counted.all { it.isFinished || it.abandoned },
                firstKickoff = all.filter { !it.tbc && it.state != MatchState.Postponed }.minOfOrNull { it.kickoff },
                timesTbc = all.isNotEmpty() && all.all { it.tbc || it.state != MatchState.Scheduled },
            )
        }
    }
}

/** Where a page opens (content.md 5.1): the first live match, else today's group, else the first unplayed day. */
fun PageView.openingGroup(today: LocalDate): Int {
    groups.indexOfFirst { g -> g.matches.any { it.isLive } }.takeIf { it >= 0 }?.let { return it }
    groups.indexOfFirst { it.date == today }.takeIf { it >= 0 }?.let { return it }
    return groups.indexOfFirst { g -> g.matches.any { it.state == MatchState.Scheduled } }.coerceAtLeast(0)
}
