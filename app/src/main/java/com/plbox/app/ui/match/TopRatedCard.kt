package com.plbox.app.ui.match

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.plbox.app.data.ext.RatingRules
import com.plbox.app.data.ext.Ratings
import com.plbox.app.model.Match
import com.plbox.app.model.PersonName
import com.plbox.app.ui.components.CutoutSize
import com.plbox.app.ui.components.PlayerCutoutPanel
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space

/** Shared-element origin for the Top rated cut-outs. */
internal const val FROM_TOP_RATED = "match-top-rated"

/**
 * Summary block 4 with ratings (content.md E1): the two sides' top-rated players as a PlayerFaceOff (two connected
 * PlayerCutoutPanels, 216 dp, 4 dp seam, the clash rule's fills): the rating in scoreXL, the reason from his stats
 * under it ("1 goal · 3 key passes"), the surname on the plate, and the star on the higher of the two. Never "player
 * of the match".
 */
@Composable
internal fun TopRatedCard(m: Match, ratings: Ratings, modifier: Modifier = Modifier) {
    val home = ratings.top(true)
    val away = ratings.top(false)
    val (homeFill, awayFill) = remember(m.home.club.id, m.away.club.id) { ClubColors.panels(m.home.club, m.away.club) }
    val both = home != null && away != null
    Row(modifier.padding(horizontal = Space.screen).fillMaxWidth().height(216.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(Triple(home, m.home.club, homeFill), Triple(away, m.away.club, awayFill)).forEachIndexed { i, (p, club, fill) ->
            if (p == null) return@forEachIndexed
            val shape = when {
                !both -> RoundedCornerShape(Radii.groupOuter)
                i == 0 -> RoundedCornerShape(topStart = Radii.groupOuter, bottomStart = Radii.groupOuter, topEnd = Radii.groupInner, bottomEnd = Radii.groupInner)
                else -> RoundedCornerShape(topStart = Radii.groupInner, bottomStart = Radii.groupInner, topEnd = Radii.groupOuter, bottomEnd = Radii.groupOuter)
            }
            val onFill = ClubColors.onPanel(club.palette, com.plbox.app.ui.components.liftedFill(club.palette, fill))
            Box(Modifier.weight(1f).fillMaxHeight()) {
                PlayerCutoutPanel(
                    playerId = p.plId,
                    name = PersonName("", p.name, p.name),
                    palette = club.palette,
                    modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                    size = CutoutSize.XL,
                    shirt = p.shirt,
                    shape = shape,
                    fill = fill,
                    value = RatingRules.format(p.rating!!),
                    plateText = p.name,
                    clickable = p.plId != null,
                    sharedFrom = FROM_TOP_RATED,
                    clubId = club.id,
                )
                if (p in ratings.starred) {
                    StarGlyph(PlTheme.colors.volt, 20.dp, Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 14.dp))
                }
                p.reason?.let { reason ->
                    // One stat per line ("1 goal" over "1 tackle won"), so a wrap never splits a stat.
                    Text(
                        reason.replace(" · ", "\n"),
                        style = PlTheme.typography.labelSmall,
                        color = onFill,
                        textAlign = TextAlign.End,
                        maxLines = 2,
                        modifier = Modifier.align(Alignment.TopEnd).padding(top = 60.dp, end = 12.dp).widthIn(max = 120.dp),
                    )
                }
            }
        }
    }
}

/** The FPL bonus card's label under Top rated ("FPL bonus · provisional"), where its section header was. */
@Composable
internal fun FplBonusLabel(provisional: Boolean, modifier: Modifier = Modifier) {
    Text(
        if (provisional) "FPL bonus · provisional" else "FPL bonus",
        style = PlTheme.typography.labelMedium,
        color = PlTheme.colors.onSurfaceVariant,
        modifier = modifier.padding(start = Space.screen + 4.dp, end = Space.screen, top = Space.l, bottom = 8.dp),
    )
}

/** Top rated shows once either side has a top-rated player with a rating. */
internal fun Ratings.hasTopRated(): Boolean = top(true) != null || top(false) != null
