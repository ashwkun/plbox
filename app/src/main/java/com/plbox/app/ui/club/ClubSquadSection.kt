package com.plbox.app.ui.club

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.R
import com.plbox.app.model.AppClock
import com.plbox.app.model.Club
import com.plbox.app.model.Clubs
import com.plbox.app.model.Player
import com.plbox.app.ui.components.rememberImage
import com.plbox.app.ui.components.loadState
import com.plbox.app.ui.components.failed
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.ImageSpecs
import com.plbox.app.model.Images
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.ClubPanel
import com.plbox.app.ui.components.CutoutSize
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.Flag
import com.plbox.app.ui.components.LocalPanelFill
import com.plbox.app.ui.components.PlayerCutout
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.match.statusColor
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.PlayerHint
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.OnColour
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space

private const val FROM_SQUAD = "club-squad"

/**
 * Club Squad (3.6): Goalkeepers, Defenders, Midfielders, Forwards with counts, as a two-column grid of SquadCards.
 * Availability badges (injured, doubtful, suspended) are FPL's and attach where `SquadCard` takes [badge].
 */
@Composable
fun ClubSquadSection(vm: ClubPageViewModel, contentPadding: PaddingValues) {
    val load by vm.squad.state.collectAsStateWithLifecycle()
    val avail by vm.availability.state.collectAsStateWithLifecycle()
    val flagged = avail.value?.byPlayer.orEmpty()
    val club = Clubs.get(vm.clubId)
    val squad = load.value
    val groups = remember(squad) { squad?.let(::squadGroups).orEmpty() }
    LazyColumn(
        Modifier.fillMaxSize().testTag("club-squad"),
        state = rememberLazyListState(),
        contentPadding = PaddingValues(top = Space.s, bottom = contentPadding.calculateBottomPadding()),
    ) {
        if (squad == null) {
            if (load.failed) item("error") { ErrorCard(load.error ?: "Couldn't load the squad", onRetry = vm::refresh, Modifier.padding(Space.screen)) }
            else {
                item("sk-h") { Spacer(Modifier.height(Space.sectionAbove + 48.dp)) }
                items(4) { i ->
                    Row(Modifier.padding(start = Space.screen, end = Space.screen, top = if (i == 0) 0.dp else 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(2) { Skeleton(Modifier.weight(1f).height(148.dp), RoundedCornerShape(Radii.tile)) }
                    }
                }
            }
            return@LazyColumn
        }
        if (groups.isEmpty()) {
            item("empty") { EmptyState(R.drawable.ic_groups, "The squad list isn't published yet") }
            return@LazyColumn
        }
        var order = 0
        groups.forEach { (label, players) ->
            item("h-$label") { SectionHeader("$label · ${players.size}", Modifier.animateItem(), top = if (label == groups.first().first) Space.l else Space.sectionAbove) }
            players.chunked(2).forEach { pair ->
                val index = order++
                item("r-${pair.first().id}") {
                    Row(Modifier.animateItem().padding(start = Space.screen, end = Space.screen, bottom = 8.dp).entrance(index), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { p ->
                            val row = flagged[p.id]
                            SquadCard(p, club, Modifier.weight(1f), badge = row?.let(::squadBadge), badgeColor = row?.let { statusColor(it.status) })
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/**
 * SquadCard (3.6): 186 × 148, radius 20, club field. Shirt number scoreL at 60 % top-left; first name, surname
 * (autoSize 15 → 12, two lines) and flag + age bottom-left; cut-out M bottom-right on an Arch halo; "On loan" chip.
 */
@Composable
fun SquadCard(p: Player, club: Club, modifier: Modifier = Modifier, badge: String? = null, badgeColor: Color? = null) {
    val nav = LocalNavigator.current
    val fill = Color(club.palette.field)
    val on = ClubColors.onPanel(club.palette, fill)
    val age = remember(p.birth) { p.age(AppClock.today()) }
    val name = p.ref.name
    ClubPanel(
        club.palette,
        modifier
            .height(148.dp)
            .clip(RoundedCornerShape(Radii.tile))
            .clickable(role = Role.Button, onClickLabel = "Open ${Format.full(name)}") {
                nav.openPlayer(p.id, from = FROM_SQUAD, hint = PlayerHint(club.id, p.ref.shirt, Format.full(name)))
            }
            .semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(Format.full(name), p.ref.shirt?.let { "number $it" }, age?.let { "age $it" }, if (p.onLoan) "on loan" else null, badge).joinToString(", ")
            }
            .testTag("player-row"),
        shape = RoundedCornerShape(Radii.tile),
    ) {
        OnColour {
            CompositionLocalProvider(LocalPanelFill provides fill, LocalContentColor provides on) {
                // When IMG_CUTOUT and IMG_40 both fail: a silhouette on the halo, never initials and never a second
                // number (the card already shows the number top-left).
                SquadCutout(p, club, on, Modifier.align(Alignment.BottomEnd).padding(end = 8.dp))
                p.ref.shirt?.let {
                    Text(it.toString(), style = PlType.scoreL, color = on.copy(alpha = 0.6f), modifier = Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 8.dp))
                }
                val chip = badge ?: if (p.onLoan) "On loan" else null
                if (chip != null) {
                    // Availability (FPL) wears its status colour; "On loan" stays a quiet tint of the field.
                    val chipFill = if (badge != null && badgeColor != null) badgeColor else Color.White.copy(alpha = 0.16f)
                    val chipText = if (badge != null && badgeColor != null) ClubColors.bestOn(badgeColor) else on
                    Box(Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(50)).background(chipFill).padding(horizontal = 8.dp, vertical = 3.dp)) {
                        Text(chip, style = PlTheme.typography.labelSmall, color = chipText, maxLines = 1)
                    }
                }
                Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 12.dp).width(104.dp)) {
                    if (name.first.isNotBlank() && name.last.isNotBlank() && name.display == "${name.first} ${name.last}") {
                        Text(name.first, style = PlTheme.typography.bodySmall, color = on.copy(alpha = 0.8f), maxLines = 1)
                    }
                    Text(
                        name.surname,
                        style = PlTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = on,
                        maxLines = 2,
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(12.sp, 15.sp, 1.sp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        p.ref.country?.let { Flag(it.iso, contentDescription = null) }
                        age?.let { Text("$it yrs", style = PlTheme.typography.bodySmall, color = on.copy(alpha = 0.8f)) }
                    }
                }
            }
        }
    }
}

/**
 * The squad card's cut-out (B17): the photo on its halo; when neither IMG_CUTOUT nor IMG_40 loads, a person silhouette
 * on the halo (onField 50 %) instead of initials, and no shirt number (the card shows it). Stands in for the
 * components PlayerFace silhouette fallback.
 */
@Composable
private fun SquadCutout(p: Player, club: Club, on: Color, modifier: Modifier) {
    // The same request as the cut-out's own (one memory-cache key per url and size), so nothing loads twice.
    val main = rememberImage(Images.player(p.id), ImageSpecs.CUTOUT_W_PX, ImageSpecs.CUTOUT_H_PX, ImageSpecs.CUTOUT_CROSSFADE_MS)
    val mainState by main.loadState()
    Box(modifier) {
        PlayerCutout(
            p.id, CutoutSize.M, name = null, shirt = null, clickable = false, sharedFrom = FROM_SQUAD, clubId = club.id,
            contentDescription = null,
        )
        if (mainState.failed) {
            val thumb = rememberImage(Images.playerThumb(p.id), ImageSpecs.THUMB_PX, ImageSpecs.THUMB_PX)
            val thumbState by thumb.loadState()
            if (thumbState.failed) {
                PlIcon(PlIcons.person, null, Modifier.align(Alignment.BottomCenter), size = 64.dp, tint = on.copy(alpha = 0.5f))
            }
        }
    }
}
