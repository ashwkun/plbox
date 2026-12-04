package com.plbox.app.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.plbox.app.data.Fpl
import com.plbox.app.data.MatchCentre
import com.plbox.app.model.AppClock
import com.plbox.app.model.Match
import com.plbox.app.ui.match.DetailCard
import com.plbox.app.ui.match.StatusPill
import com.plbox.app.ui.match.statusColor
import com.plbox.app.ui.theme.PlTheme
import java.time.Instant

/** The player's FPL availability (content.md 5.4 block 2), or none when he is fully available or FPL is away. */
@Immutable
data class PlayerAvailability(val row: MatchCentre.NewsRow?) {
    companion object {
        /** BanWatch counts from the number of his club's next match (A.2). */
        fun of(boot: Fpl.Boot?, playerId: String, season: List<Match>, now: Instant): PlayerAvailability {
            val p = boot?.get(playerId) ?: return PlayerAvailability(null)
            if (p.departed) return PlayerAvailability(null)
            val played = season.count { it.involves(p.clubId) && it.isFinished }
            return PlayerAvailability(MatchCentre.newsRow(p, now, matchNumber = played + 1))
        }
    }
}

/**
 * Availability banner (content.md 5.4 block 2): the status pill ("Out", "Doubtful 75%", "Suspended until 13 Dec",
 * "One booking from a ban") with the reason and return ("Thigh · back 20 Dec") and when FPL last updated it.
 */
@Composable
internal fun AvailabilityBanner(row: MatchCentre.NewsRow, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val detail = MatchCentre.detailText(row)
    val updated = MatchCentre.updatedText(row.updated, AppClock.now())
    DetailCard(modifier.testTag("availability"), padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatusPill(MatchCentre.statusText(row), statusColor(row.status), outline = row.status == MatchCentre.NewsStatus.BanRisk)
            Column(Modifier.weight(1f)) {
                detail?.let { Text(it, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 2) }
                updated?.let { Text("Fantasy Premier League · $it", style = PlTheme.typography.labelSmall, color = colors.caption, maxLines = 1) }
            }
        }
    }
}
