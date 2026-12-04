package com.plbox.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.ui.Format
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType

/**
 * "1–0 67'" (home–away, then the clock: "HT", "Stopped 67'"): the text of a playing club's live chip in a table row,
 * the same on either club's row (A1, B3). The Table tab's chip reads it too.
 */
fun tableLiveText(m: Match): String {
    val clock = when {
        m.suspended -> "Stopped ${m.stoppedAt.orEmpty()}".trim()
        m.state == MatchState.HalfTime -> "HT"
        else -> m.clockLabel.orEmpty()
    }
    return listOfNotNull(Format.score(m), clock.takeIf { it.isNotEmpty() }).joinToString(" ")
}

/**
 * A playing club's chip in a [TableRowCompact] (content.md §5.2: "1–0 67'" in place of form): liveContainer pill,
 * LiveDot, the home–away score and the clock. The same chip on Today's A / T, the Table, the Match centre and the
 * Club page's Table ±2.
 */
@Composable
fun TableLiveChip(text: String, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Row(
        modifier.clip(CircleShape).background(colors.liveContainer).padding(horizontal = 8.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiveDot(size = 5.dp)
        Spacer(Modifier.width(4.dp))
        Text(text, style = PlType.score2XS, color = colors.onLiveContainer, maxLines = 1)
    }
}
