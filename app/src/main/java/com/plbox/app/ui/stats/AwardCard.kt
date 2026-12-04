package com.plbox.app.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plbox.app.data.MonthAwards
import com.plbox.app.model.Clubs
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.AutoName
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ClubPanel
import com.plbox.app.ui.components.CrestPlate
import com.plbox.app.ui.components.CutoutSize
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.PlayerCutout
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.components.pressScale
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.PlayerHint
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii

/** AwardCard sizes (design.md 4.1): compact 300 × 156 in the Stats carousel, full 380 × 156 on Today. */
object AwardCardSpec {
    val compactWidth = 300.dp
    val fullWidth = 380.dp
    val height = 156.dp
    val strip = 40.dp
}

/**
 * AwardCard (design.md 3.1 §7, 3.4): the winner's club field, a Clover4Leaf volt badge with the trophy, the month
 * eyebrow, the full name (titleLarge 22 → 18), crest plate 24 + short name, and the cut-out bottom-right on its
 * Arch halo, bottom-flush. The same month's manager award is a 40 dp bottom strip (field darkened 15 %): "Manager ·
 * Fabian Hürzeler · Brighton" with crest 20, no photo. Tapping opens the player; the cut-out flies from [from].
 */
@Composable
fun AwardCard(awards: MonthAwards, from: String, modifier: Modifier = Modifier, compact: Boolean = true) {
    val nav = LocalNavigator.current
    val p = awards.player
    val club = remember(p.clubId) { p.clubId?.let { Clubs.get(it) } }
    val palette = club?.palette ?: Clubs.FALLBACK
    val manager = awards.manager
    val managerClub = remember(manager?.clubId) { manager?.clubId?.let { Clubs.get(it) } }
    val interaction = remember { MutableInteractionSource() }
    val month = Format.month(awards.month)
    ClubPanel(
        palette,
        modifier
            .size(if (compact) AwardCardSpec.compactWidth else AwardCardSpec.fullWidth, AwardCardSpec.height)
            .pressScale(interaction, 0.97f)
            .clickable(interaction, indication = null, role = Role.Button, onClickLabel = "Open player") {
                nav.openPlayer(p.id, from = from, hint = PlayerHint(p.clubId, p.shirt, p.name.display))
            }
            .semantics(mergeDescendants = true) {
                contentDescription = "Player of the Month, $month: ${Format.full(p.name)}, ${club?.shortName.orEmpty()}" +
                    (manager?.let { ". Manager of the Month: ${Format.full(it.name)}" } ?: "")
            }
            .testTag("player-row"),
        shape = RoundedCornerShape(Radii.card),
    ) {
        val fill = Color(palette.field)
        val stripH = if (manager != null) AwardCardSpec.strip else 0.dp
        // The cut-out (size L, full opacity: no placeholder crossfade) stands bottom-flush on the field's lower edge
        // (the manager strip, or the card's bottom), right-aligned, on its Arch halo (A36).
        PlayerCutout(
            playerId = p.id,
            size = CutoutSize.L,
            name = p.name,
            shirt = p.shirt,
            clickable = false,
            sharedFrom = from,
            clubId = p.clubId,
            crossfadeMs = 0,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = stripH),
        )
        // The text column takes at most 60 % of the card, so it never runs under the cut-out.
        Column(Modifier.fillMaxHeight().fillMaxWidth(0.6f).padding(start = 16.dp, top = 14.dp, bottom = stripH + 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp).background(PlTheme.colors.volt, PlTheme.shapes.award), contentAlignment = Alignment.Center) {
                    PlIcon(PlIcons.trophy, null, size = 16.dp, tint = PlTheme.colors.onVolt)
                }
                Spacer(Modifier.width(8.dp))
                // Compact: the section header already says "Player of the Month", so the eyebrow is the month.
                Text(
                    if (compact) month else "Player of the Month · $month",
                    style = PlTheme.typography.labelMedium,
                    color = androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.8f),
                    maxLines = 1,
                )
            }
            Spacer(Modifier.weight(1f))
            AutoName(
                Format.full(p.name),
                style = PlTheme.typography.titleLarge.copy(fontSize = 22.sp, lineHeight = 26.sp),
                min = 18.sp,
                maxLines = if (manager != null) 1 else 2,
            )
            if (club != null) {
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    ClubCrest(club, 24.dp, plate = CrestPlate.Club, clickable = false, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(club.shortName, style = PlTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
        if (manager != null) {
            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(AwardCardSpec.strip)
                    .background(ClubColors.lerpSrgb(fill, Color.Black, 0.15f))
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (managerClub != null) ClubCrest(managerClub, 20.dp, plate = CrestPlate.Club, clickable = false, contentDescription = null)
                AutoName(
                    listOfNotNull("Manager", Format.full(manager.name), managerClub?.shortName).joinToString(" · "),
                    style = PlTheme.typography.labelLarge,
                    min = 11.sp,
                )
            }
        }
    }
}

/** Final-size skeleton for the award carousel. */
@Composable
fun AwardCardSkeleton(modifier: Modifier = Modifier, compact: Boolean = true) {
    Skeleton(modifier.size(if (compact) AwardCardSpec.compactWidth else AwardCardSpec.fullWidth, AwardCardSpec.height), RoundedCornerShape(Radii.card))
}
