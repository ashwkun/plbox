package com.plbox.app.ui.match

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.plbox.app.R
import com.plbox.app.model.Club
import com.plbox.app.model.Lineup
import com.plbox.app.model.MatchDetail
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.AvatarSize
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.PlayerAvatar
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space

/**
 * Line-ups section (design.md 3.8 "Line-ups": PitchView, PlayerToken, BenchList). Foundation stub: each XI as a
 * list with head-crop avatars and shirt numbers. Owner: the Match builder.
 */
@Composable
fun MatchLineupsSection(detail: MatchDetail?, contentPadding: PaddingValues) {
    SectionList(contentPadding) {
        if (detail == null) {
            sectionSkeleton(listOf(380, 200))
            return@SectionList
        }
        val m = detail.match
        if (detail.homeLineup == null && detail.awayLineup == null) {
            item { EmptyState(R.drawable.ic_groups, "Line-ups are usually out an hour before kick-off (${Format.time(m.kickoff.minusSeconds(3600))}).") }
            return@SectionList
        }
        listOf(m.home.club to detail.homeLineup, m.away.club to detail.awayLineup).forEach { (club, lineup) ->
            if (lineup != null) item(key = club.id) { LineupCard(club, lineup) }
        }
    }
}

@Composable
private fun LineupCard(club: Club, lineup: Lineup) {
    val colors = PlTheme.colors
    SectionHeader(club.shortName, subtitle = lineup.formation?.let { "Formation $it" }, top = Space.s)
    Column(
        Modifier.padding(horizontal = Space.screen).fillMaxWidth().clip(RoundedCornerShape(Radii.card)).background(colors.card).padding(vertical = 8.dp),
    ) {
        lineup.starters.forEach { p ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(p.ref.shirt?.toString() ?: "", style = PlType.scoreXS, color = colors.caption, modifier = Modifier.width(24.dp))
                PlayerAvatar(p.ref.id, AvatarSize.L, club.palette, shirt = p.ref.shirt, name = p.ref.name)
                Text(
                    Format.full(p.ref.name) + if (p.captain) " (c)" else "",
                    style = PlTheme.typography.titleSmall,
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(p.ref.position.short, style = PlTheme.typography.labelMedium, color = colors.caption)
            }
        }
    }
}
