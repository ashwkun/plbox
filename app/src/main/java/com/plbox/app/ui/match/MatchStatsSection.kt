package com.plbox.app.ui.match

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.plbox.app.R
import com.plbox.app.model.MatchDetail
import com.plbox.app.model.StatFormat
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.components.StatRow
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape

/**
 * Stats section (design.md 3.8 "Stats", MSTATS). Foundation stub: one [StatRow] per stat in the clubs' data
 * colours (clash rule applied). Owner: the Match builder.
 */
@Composable
fun MatchStatsSection(detail: MatchDetail?, contentPadding: PaddingValues) {
    val colors = PlTheme.colors
    SectionList(contentPadding) {
        if (detail == null) {
            sectionSkeleton(listOf(52, 52, 52, 52, 52))
            return@SectionList
        }
        val m = detail.match
        if (detail.stats.isEmpty()) {
            item { EmptyState(R.drawable.ic_bar_chart, "Match stats arrive once the match kicks off.") }
            return@SectionList
        }
        val (h, a) = ClubColors.dataPair(m.home.club.palette, m.away.club.palette, colors.card, colors.isDark, colors.onSurfaceVariant)
        item { SectionHeader("${m.home.club.shortName} v ${m.away.club.shortName}", top = Space.s) }
        items(detail.stats.size, key = { detail.stats[it].key }) { i ->
            val s = detail.stats[i]
            StatRow(
                label = s.label,
                home = s.home,
                away = s.away,
                homeColor = h,
                awayColor = a,
                index = i,
                format = when (s.format) {
                    StatFormat.Percent -> Format::percent
                    StatFormat.Decimal -> Format::xgMatch
                    StatFormat.Int -> { v -> v.toInt().toString() }
                },
                modifier = Modifier
                    .padding(horizontal = Space.screen, vertical = 1.dp)
                    .clip(groupShape(i, detail.stats.size))
                    .background(colors.card)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .fillMaxWidth(),
            )
        }
    }
}
