package com.plbox.app.ui.club

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.plbox.app.R
import com.plbox.app.ui.ClubData
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.AvatarSize
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.Flag
import com.plbox.app.ui.components.PlayerAvatar
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape

/**
 * Club Squad section (design.md 3.6 "Squad section", SquadCard). Foundation stub: a list with avatar, number,
 * name and flag. Owner: the Club builder.
 */
@Composable
fun ClubSquadSection(data: ClubData?, contentPadding: PaddingValues) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = Space.l, bottom = contentPadding.calculateBottomPadding())) {
        if (data == null) {
            item { Skeleton(Modifier.padding(Space.screen).fillMaxSize()) }
            return@LazyColumn
        }
        val squad = data.profile.squad
        if (squad.isEmpty()) item { EmptyState(R.drawable.ic_groups, "The squad list lands here next.") }
        items(squad.size, key = { squad[it].id }) { i ->
            val p = squad[i]
            Row(
                Modifier
                    .padding(horizontal = Space.screen, vertical = 1.dp)
                    .fillMaxWidth()
                    .clip(groupShape(i, squad.size))
                    .background(colors.card)
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(p.ref.shirt?.toString() ?: "", style = PlType.scoreXS, color = colors.caption, modifier = Modifier.width(24.dp))
                PlayerAvatar(p.id, AvatarSize.L, data.profile.club.palette, shirt = p.ref.shirt, name = p.ref.name)
                Text(Format.full(p.ref.name), style = PlTheme.typography.titleSmall, color = colors.onSurface, modifier = Modifier.weight(1f))
                p.ref.country?.let { Flag(it.iso, contentDescription = it.name) }
            }
        }
    }
}
