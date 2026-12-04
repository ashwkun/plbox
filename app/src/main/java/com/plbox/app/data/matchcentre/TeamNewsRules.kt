package com.plbox.app.data.matchcentre

import com.plbox.app.data.Fpl
import com.plbox.app.data.MatchCentre

/**
 * Team news as the Today card words it (content.md A.1 status filter), for the Preview team news and the Club
 * Squad watch: players FPL marks 'u' because they have gone are not news; Out is ordered by FPL minutes (the
 * regulars first, so the first names match Today's); suspended and doubtful follow; one booking from a ban last.
 */
object TeamNewsRules {
    private val gone = Regex(
        "departed|free agent|released|contract (terminated|expired)|mutual consent|retired|has joined|joined|loan|permanently|left the club",
        RegexOption.IGNORE_CASE,
    )

    /** An FPL 'u' player whose news says he has left the club (transfer, loan, release, retirement). */
    fun departed(p: Fpl.Player): Boolean = p.status == Fpl.Status.Unavailable && gone.containsMatchIn(p.news)

    /** [news] without departed players, in Today's order. */
    fun arrange(news: MatchCentre.TeamNews, boot: Fpl.Boot): MatchCentre.TeamNews {
        val byId = boot.club(news.clubId).associateBy { it.plId }
        val minutes = { r: MatchCentre.NewsRow -> byId[r.ref.id]?.minutes ?: 0 }
        val rows = news.rows
            .filter { r -> byId[r.ref.id]?.let { !departed(it) } ?: true }
            .sortedWith(
                compareBy<MatchCentre.NewsRow> { it.status.ordinal }
                    .thenBy { if (it.status == MatchCentre.NewsStatus.Doubtful) it.chance ?: 0 else 0 }
                    .thenByDescending { minutes(it) }
                    .thenByDescending { it.updated },
            )
        return news.copy(rows = rows)
    }

    /** The rows that collapse behind "+n more", and the one-booking-from-a-ban group that is always shown. */
    fun split(rows: List<MatchCentre.NewsRow>): Pair<List<MatchCentre.NewsRow>, List<MatchCentre.NewsRow>> =
        rows.partition { it.status != MatchCentre.NewsStatus.BanRisk }
}
