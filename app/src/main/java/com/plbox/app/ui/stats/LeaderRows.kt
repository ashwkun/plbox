package com.plbox.app.ui.stats

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.plbox.app.R
import com.plbox.app.data.BoardMath
import com.plbox.app.data.ClubBoard
import com.plbox.app.data.ClubRow
import com.plbox.app.data.PlayerBoard
import com.plbox.app.model.Clubs
import com.plbox.app.model.Leader
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.AutoName
import com.plbox.app.ui.components.AvatarSize
import com.plbox.app.ui.components.NameFloor
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.CountUpNumber
import com.plbox.app.ui.components.Flag
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlayerAvatar
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.components.SkeletonLine
import com.plbox.app.ui.components.StatBar
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.PlayerHint
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import kotlin.math.roundToInt

/**
 * LeaderRow (design.md 3.4 / 4.3), 64 dp: rank caption ("=4" when tied), avatar 40, name (titleSmall 15 → 13), a
 * crest 16 + short name + flag line, a 4 dp StatBar ∝ value ÷ [top] in the club's data colour, the value in
 * scoreM and the secondary caption under it. The whole row opens the player; the avatar flies from [from].
 */
@Composable
fun LeaderRow(
    leader: Leader,
    rankLabel: String,
    board: PlayerBoard,
    top: Double,
    shape: Shape,
    index: Int,
    from: String,
    modifier: Modifier = Modifier,
) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val p = leader.player
    val club = remember(p.clubId) { p.clubId?.let { Clubs.get(it) } }
    val data = remember(club, colors) { club?.let { ClubColors.dataColor(it.palette, colors.card, colors.isDark) } ?: colors.primary }
    val fraction by animateFloatAsState(BoardMath.fraction(leader.value, top), PlTheme.motion.defaultSpatialSpec(), label = "bar")
    val secondary = remember(leader, board) { BoardMath.secondary(board, leader) }
    val value = leader.value.roundToInt()
    Row(
        modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(colors.card, shape)
            .clip(shape)
            .clickable(role = Role.Button, onClickLabel = "Open player") {
                nav.openPlayer(p.id, from = from, hint = PlayerHint(p.clubId, p.shirt, p.name.display))
            }
            .semantics(mergeDescendants = true) {
                contentDescription = "$rankLabel, ${Format.full(p.name)}, ${club?.shortName.orEmpty()}, $value ${board.unitFor(leader.value)}" +
                    (secondary?.let { ", $it" } ?: "")
            }
            .testTag("player-row")
            .padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            rankLabel,
            style = PlType.scoreXS,
            color = colors.caption,
            textAlign = TextAlign.End,
            modifier = Modifier.width(28.dp),
        )
        Spacer(Modifier.width(10.dp))
        PlayerAvatar(p.id, AvatarSize.L, club?.palette, name = p.name, shirt = p.shirt, clickable = false, sharedFrom = from, clubId = p.clubId)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            AutoName(Format.full(p.name), style = PlTheme.typography.titleSmall, min = NameFloor.row)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 2.dp)) {
                if (club != null) {
                    ClubCrest(club, 16.dp, clickable = false, contentDescription = null)
                    Text(club.shortName, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                }
                p.country?.let { Flag(it.iso, contentDescription = it.name) }
            }
            StatBar(fraction, data, Modifier.padding(top = 6.dp, end = 8.dp), index = index)
        }
        Column(horizontalAlignment = Alignment.End) {
            CountUpNumber(leader.value, PlType.scoreM, color = colors.onSurface, format = { it.roundToInt().toString() })
            if (secondary != null) Text(secondary, style = PlTheme.typography.labelSmall, color = colors.caption, maxLines = 1)
        }
    }
}

/**
 * ClubLeaderRow (design.md 3.4), 56 dp: rank, crest 28, name (bodyLarge Medium), a 4 dp StatBar in the data colour,
 * the value in scoreM. Opens the club; the crest flies from [from].
 */
@Composable
fun ClubLeaderRow(row: ClubRow, rankLabel: String, board: ClubBoard, best: Double, shape: Shape, index: Int, from: String, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val data = remember(row.club, colors) { ClubColors.dataColor(row.club.palette, colors.card, colors.isDark) }
    val fraction by animateFloatAsState(BoardMath.clubFraction(board, row.value, best), PlTheme.motion.defaultSpatialSpec(), label = "bar")
    Row(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(colors.card, shape)
            .clip(shape)
            .clickable(role = Role.Button, onClickLabel = "Open club") { nav.openClub(row.club.id, from = from) }
            .semantics(mergeDescendants = true) { contentDescription = "$rankLabel, ${row.club.name}, ${board.format(row.value)} ${board.unit}" }
            .testTag("club-row")
            .padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(rankLabel, style = PlType.scoreXS, color = colors.caption, textAlign = TextAlign.End, modifier = Modifier.width(28.dp))
        Spacer(Modifier.width(10.dp))
        ClubCrest(row.club, 28.dp, clickable = false, sharedFrom = from, sharedKey = com.plbox.app.ui.nav.SharedKeys.clubCrest(row.club.id, from), contentDescription = null)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            AutoName(row.club.shortName, style = PlTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            StatBar(fraction, data, Modifier.padding(top = 6.dp, end = 12.dp), index = index)
        }
        CountUpNumber(row.value, PlType.scoreM, color = colors.onSurface, format = board::format)
    }
}

/** A final-size row skeleton (64 dp player or 56 dp club). */
@Composable
fun LeaderRowSkeleton(shape: Shape, club: Boolean, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Row(
        modifier.fillMaxWidth().height(if (club) 56.dp else 64.dp).background(colors.card, shape).padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(38.dp))
        Skeleton(Modifier.size(if (club) 28.dp else 40.dp), CircleShape)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SkeletonLine(140.dp)
            if (!club) SkeletonLine(90.dp, height = 10.dp)
        }
        Skeleton(Modifier.size(32.dp, 24.dp))
    }
}

/** The final row "Show top 50" (design.md 3.4): reloads the board with `_limit=50`; a loading indicator while it does. */
@Composable
fun ShowMoreRow(text: String, loading: Boolean, shape: Shape, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(colors.card, shape)
            .clip(shape)
            .clickable(enabled = !loading, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            if (loading) ContainedLoadingIndicator(Modifier.size(24.dp)) else PlIcon(R.drawable.ic_expand_more, null, size = 20.dp, tint = colors.primary)
        }
        Spacer(Modifier.width(8.dp))
        Text(text, style = PlTheme.typography.labelLarge, color = colors.primary)
    }
}
