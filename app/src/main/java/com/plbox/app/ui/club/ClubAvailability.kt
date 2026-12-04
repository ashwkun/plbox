package com.plbox.app.ui.club

import com.plbox.app.data.matchcentre.TeamNewsRules
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.plbox.app.data.Fpl
import com.plbox.app.data.MatchCentre
import com.plbox.app.model.Club
import com.plbox.app.model.Match
import com.plbox.app.model.Player
import com.plbox.app.model.PlayerRef
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.match.DetailCard
import com.plbox.app.ui.match.PlayerNewsRow
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Space
import java.time.Instant

/** Shared-element origin of the Squad watch rows (one list, one origin). */
internal const val FROM_WATCH = "club-watch"

/**
 * The club's availability from FPL (content.md 5.3 Squad watch and the Squad badges, A.1 status filter, A.2
 * BanWatch), by PL player id. FPL is optional: when it can't be reached [rows] is empty and [reached] is false, and
 * both blocks stay hidden rather than claiming a full squad.
 */
@Immutable
data class ClubAvailability(
    val reached: Boolean,
    /** Out, suspended, doubtful (least likely first), then one booking from a ban. */
    val rows: List<MatchCentre.NewsRow>,
    val at: Instant?,
) {
    val byPlayer: Map<String, MatchCentre.NewsRow> = rows.associateBy { it.ref.id }

    companion object {
        val None = ClubAvailability(false, emptyList(), null)

        /**
         * Builds the club's rows from FPL_BOOT. [squad] fills names and shirts the PL way; [season] gives the number
         * of the club's next match for BanWatch's thresholds.
         */
        fun of(boot: Fpl.Boot?, clubId: String, squad: List<Player>?, season: List<Match>, now: Instant): ClubAvailability {
            boot ?: return None
            val refs: Map<String, PlayerRef> = squad.orEmpty().associate { it.id to it.ref }
            val played = season.count { it.involves(clubId) && it.isFinished }
            val news = TeamNewsRules.arrange(MatchCentre.teamNews(clubId, boot, full = true, now = now, squad = refs, matchNumber = played + 1), boot)
            return ClubAvailability(true, news.rows, boot.fetchedAt)
        }
    }
}

/** The Squad card's availability chip: "Out · 20 Dec", "Doubtful 75%", "Suspended", "4 yellows", "Not in squad". */
fun squadBadge(r: MatchCentre.NewsRow): String = when (r.status) {
    MatchCentre.NewsStatus.Out -> when {
        r.reason.equals("Not in squad", ignoreCase = true) -> "Not in squad"
        r.back != null -> "Out · ${MatchCentre.dayMonth(r.back)}"
        else -> "Out"
    }
    MatchCentre.NewsStatus.Doubtful -> r.chance?.let { "Doubtful $it%" } ?: "Doubtful"
    MatchCentre.NewsStatus.Suspended -> "Suspended"
    MatchCentre.NewsStatus.BanRisk -> r.reason?.substringBefore(' ')?.toIntOrNull()?.let { "$it yellows" } ?: "One from a ban"
}

/**
 * Squad watch (content.md 5.3, rows S0/S1 3, S7/S8 9 and S9 3; S2 "More squad news"): the club's flagged players as
 * team-news rows, or "Full squad available" when FPL lists nobody. Hidden while FPL is unreachable.
 */
internal fun LazyListScope.squadWatchBlock(
    avail: ClubAvailability?,
    club: Club,
    title: String,
    order: Int,
    emptyText: String? = "Full squad available",
) {
    if (avail == null || !avail.reached) return
    if (avail.rows.isEmpty() && emptyText == null) return
    item("watch-h") { SectionHeader(title, motionItem().entrance(order), subtitle = if (avail.rows.isEmpty()) null else "From Fantasy Premier League") }
    item("watch") {
        DetailCard(Modifier.animateItem().entrance(order), padding = 16.dp) {
            if (avail.rows.isEmpty()) {
                Text(emptyText.orEmpty(), style = PlTheme.typography.bodyMedium, color = PlTheme.colors.onSurfaceVariant, modifier = Modifier.padding(vertical = 4.dp))
            } else {
                Column(Modifier.fillMaxWidth()) {
                    // One booking from a ban is its own group, always listed, never counted into "And n more".
                    val (flagged, ban) = TeamNewsRules.split(avail.rows)
                    flagged.take(8).forEach { PlayerNewsRow(it, club, sharedFrom = FROM_WATCH) }
                    if (flagged.size > 8) {
                        Spacer(Modifier.height(4.dp))
                        Text("And ${flagged.size - 8} more in the squad list", style = PlTheme.typography.labelMedium, color = PlTheme.colors.caption)
                    }
                    if (ban.isNotEmpty()) {
                        if (flagged.isNotEmpty()) Spacer(Modifier.height(8.dp))
                        ban.forEach { PlayerNewsRow(it, club, sharedFrom = FROM_WATCH) }
                    }
                }
            }
        }
    }
}
