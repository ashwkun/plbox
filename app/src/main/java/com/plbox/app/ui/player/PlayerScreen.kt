package com.plbox.app.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.R
import com.plbox.app.app
import com.plbox.app.model.Clubs
import com.plbox.app.model.PersonName
import com.plbox.app.ui.Format
import com.plbox.app.ui.PlayerViewModel
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ClubPanel
import com.plbox.app.ui.components.CutoutSize
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.Flag
import com.plbox.app.ui.components.FlagSize
import com.plbox.app.ui.components.PlayerAvatar
import com.plbox.app.ui.components.PlayerCutout
import com.plbox.app.ui.feedViewModel
import com.plbox.app.ui.nav.DetailScaffold
import com.plbox.app.ui.nav.DetailSection
import com.plbox.app.ui.nav.ImmersiveHeader
import com.plbox.app.ui.nav.PlayerCompactBar
import com.plbox.app.ui.nav.PlayerHint
import com.plbox.app.ui.nav.SharedKeys
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Space

/**
 * Player page (design.md 3.7), route `player/{playerId}`: an immersive header and a single scroll (no sections).
 *
 * Fixed signature (the shell calls it): [playerId] is the PL player id; [from] the shared-element origin (null for
 * deep links); [hint] what the tapped element knew (club, shirt, name), so the header draws its colour, number and
 * name on the first frame, before PLAYER loads.
 *
 * Foundation version: header (club field, stripes, shirt-number watermark, cut-out XL with halo as the shared
 * element, names, flag, club) and a placeholder body. The Player builder owns this package.
 */
@Composable
fun PlayerScreen(playerId: String, from: String? = null, hint: PlayerHint? = null) {
    val app = LocalContext.current.app
    val vm = feedViewModel(key = playerId) { PlayerViewModel(app, playerId) }
    val load by vm.player.state.collectAsStateWithLifecycle()
    val profile = load.value
    val club = profile?.club ?: (profile?.player?.ref?.clubId ?: hint?.clubId)?.let { Clubs.get(it) }
    val palette = club?.palette ?: Clubs.FALLBACK
    val fill = Color(palette.field)
    val name = profile?.player?.ref?.name ?: hint?.name?.let { n ->
        val t = n.trim()
        if (' ' in t) PersonName(t.substringBeforeLast(' '), t.substringAfterLast(' '), t) else PersonName("", t, t)
    }
    val shirt = profile?.player?.ref?.shirt ?: hint?.shirt
    DetailScaffold(
        sections = listOf(DetailSection("overview", "Overview", R.drawable.ic_person, R.drawable.ic_person)),
        section = null,
        header = {
            ImmersiveHeader(background = { ClubPanel(palette, Modifier.matchParentSize(), stroke = false) {} }) {
                val on = ClubColors.onPanel(palette, fill)
                Box(Modifier.fillMaxWidth().height(280.dp - 56.dp + 56.dp)) {
                    shirt?.let {
                        Text(
                            it.toString(),
                            style = PlType.watermark,
                            color = on.copy(alpha = 0.12f),
                            modifier = Modifier.align(Alignment.TopEnd).padding(top = 0.dp, end = 12.dp),
                        )
                    }
                    androidx.compose.runtime.CompositionLocalProvider(
                        com.plbox.app.ui.components.LocalPanelFill provides fill,
                        LocalContentColor provides on,
                    ) {
                        PlayerCutout(
                            playerId, CutoutSize.XL,
                            name = name, shirt = shirt, clickable = false,
                            sharedKey = SharedKeys.player(playerId, from),
                            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp),
                        )
                    }
                    Column(Modifier.padding(start = 20.dp, top = 72.dp).width(252.dp)) {
                        if (name != null) {
                            if (name.first.isNotBlank()) Text(name.first, style = PlTheme.typography.titleMedium, fontWeight = FontWeight.Normal, color = on.copy(alpha = 0.8f))
                            Text(
                                name.last.ifBlank { name.display },
                                style = PlTheme.typography.headlineLarge,
                                color = on,
                                maxLines = 2,
                                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(24.sp, 32.sp, 1.sp),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        profile?.player?.ref?.country?.let { c ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Flag(c.iso, width = FlagSize.Header)
                                Text(c.demonym ?: c.name, style = PlTheme.typography.bodyMedium, color = on)
                            }
                        }
                        if (club != null) {
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ClubCrest(club, 18.dp, plate = com.plbox.app.ui.components.CrestPlate.Club, reservePlate = true)
                                Text(club.shortName, style = PlTheme.typography.labelLarge, color = on)
                            }
                        }
                    }
                }
            }
        },
        compactBarFill = fill,
        compactBar = { PlayerCompactBar(playerId, name?.let(Format::full), palette, fill, shirt, name) },
        headerLuminanceLight = ClubColors.lightStatusIcons(fill),
    ) { _, padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = Space.l, bottom = padding.calculateBottomPadding())) {
            item { EmptyState(R.drawable.ic_person, "Season stats, recent matches and career land here next.") }
        }
    }
}
