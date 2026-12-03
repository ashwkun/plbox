package com.plbox.app.ui.match

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.plbox.app.R
import com.plbox.app.model.EventKind
import com.plbox.app.model.MatchDetail
import com.plbox.app.ui.components.BallGlyph
import com.plbox.app.ui.components.CardGlyph
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.MomentumBars
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.components.SubGlyph
import com.plbox.app.ui.components.cardColour
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape

/**
 * Live (in play) and Summary (full time) section (design.md 3.8 "Live and Summary"). [detail] is null while it
 * loads. Foundation stub: the momentum card and key moments, newest first. Owner: the Match builder.
 */
@Composable
fun MatchLiveSection(detail: MatchDetail?, contentPadding: PaddingValues) {
    val colors = PlTheme.colors
    SectionList(contentPadding) {
        if (detail == null) {
            sectionSkeleton()
            return@SectionList
        }
        val m = detail.match
        if (detail.momentum.isNotEmpty()) {
            item(key = "momentum") {
                SectionHeader("Momentum", top = Space.s)
                val (h, a) = ClubColors.dataPair(m.home.club.palette, m.away.club.palette, colors.card, colors.isDark, colors.onSurfaceVariant)
                Box(
                    Modifier.padding(horizontal = Space.screen).fillMaxWidth().clip(RoundedCornerShape(Radii.card)).background(colors.card).padding(16.dp),
                ) {
                    MomentumBars(detail.momentum, h, a, Modifier.fillMaxWidth().height(160.dp))
                }
            }
        }
        val events = detail.events.sortedWith(compareByDescending<com.plbox.app.model.MatchEvent> { it.half }.thenByDescending { it.minute })
        item(key = "moments") { SectionHeader("Key moments", top = if (detail.momentum.isEmpty()) Space.s else Space.sectionAbove) }
        if (events.isEmpty()) {
            item(key = "none") { EmptyState(R.drawable.ic_bolt, "Goals, cards and changes will appear here as they happen.") }
        }
        items(events.size, key = { events[it].key }) { i ->
            val e = events[i]
            val club = if (e.clubId == m.home.club.id) m.home.club else m.away.club
            Row(
                Modifier
                    .padding(horizontal = Space.screen, vertical = 1.dp)
                    .fillMaxWidth()
                    .clip(groupShape(i, events.size))
                    .background(colors.card)
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(48.dp, 24.dp).clip(RoundedCornerShape(50)).background(colors.well), contentAlignment = Alignment.Center) {
                    Text(e.label, style = PlType.scoreXS, color = colors.onSurface)
                }
                when {
                    e.isGoal -> BallGlyph(size = 20.dp, tint = colors.onSurface)
                    e.kind == EventKind.Substitution -> SubGlyph(on = true)
                    else -> e.kind.cardColour()?.let { CardGlyph(it) }
                }
                Text(
                    listOfNotNull(e.player?.short, e.other?.short?.let { if (e.kind == EventKind.Substitution) "for $it" else "assist $it" }).joinToString(" · ").ifBlank { club.shortName },
                    style = PlTheme.typography.titleSmall,
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f),
                )
                ClubCrest(club, 20.dp, contentDescription = club.shortName)
            }
        }
    }
}
