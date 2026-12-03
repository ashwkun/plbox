package com.plbox.app.ui.match

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.plbox.app.data.Settings
import com.plbox.app.data.model.Match
import com.plbox.app.data.model.MatchState
import com.plbox.app.data.model.Side
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.BellButton
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.LiveDot
import com.plbox.app.ui.theme.Pl
import com.plbox.app.ui.theme.score

/**
 * One fixture in a list: time or clock on the left, both clubs stacked,
 * scores when there are any, and a bell for alerts.
 */
@Composable
fun MatchRow(
    m: Match,
    settings: Settings,
    onClick: () -> Unit,
    onBell: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    val followed = m.home.club.id in settings.followed || m.away.club.id in settings.followed
    Surface(
        onClick = onClick,
        shape = shape,
        color = if (followed) MaterialTheme.colorScheme.primaryContainer else Pl.colors.card,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.heightIn(min = 72.dp).padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(52.dp)) {
                when (m.state) {
                    MatchState.Live, MatchState.HalfTime -> Row(verticalAlignment = Alignment.CenterVertically) {
                        LiveDot(size = 6.dp)
                        Spacer(Modifier.width(5.dp))
                        Text(Format.status(m), style = score(18), color = Pl.colors.live, maxLines = 1)
                    }
                    MatchState.Postponed -> Text("PP", style = score(18), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MatchState.FullTime -> Text(m.clock ?: "FT", style = score(18), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MatchState.Scheduled -> Text(Format.time(m.kickoff), style = score(18), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val h = m.home.score
                val a = m.away.score
                SideLine(m.home, h, dim = h != null && a != null && m.isFinished && h < a)
                SideLine(m.away, a, dim = h != null && a != null && m.isFinished && a < h)
            }
            if (m.state == MatchState.Scheduled || m.isLive) {
                Spacer(Modifier.width(8.dp))
                val on = settings.watches(m.id, m.home.club.id, m.away.club.id)
                BellButton(
                    on = on,
                    label = if (followed) "Alerts on: you follow this club" else "Alerts for ${m.home.club.shortName} v ${m.away.club.shortName}",
                    onToggle = { if (!followed) onBell() },
                )
            } else {
                Spacer(Modifier.width(12.dp))
            }
        }
    }
}

@Composable
private fun SideLine(side: Side, goals: Int?, dim: Boolean) {
    val color = if (dim) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    Row(verticalAlignment = Alignment.CenterVertically) {
        ClubCrest(side.club, 24.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            side.club.shortName,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (dim || goals == null) FontWeight.Normal else FontWeight.Medium),
            color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        if (goals != null) {
            Text("$goals", style = score(20), color = color, modifier = Modifier.padding(start = 8.dp).size(width = 22.dp, height = 22.dp))
        }
    }
}
