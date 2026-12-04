package com.plbox.app.ui.match

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.plbox.app.R
import com.plbox.app.data.matchcentre.CentreModel
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.InkPanel
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.ScoreLineRow
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space

/**
 * Info (content.md 4.10, S9 Postponed and Not played): the status with the original date and time, why (the
 * Postponement item's title, linking to it), "New date to be confirmed", then the club's next match.
 */
@Composable
internal fun MatchInfoSection(model: CentreModel?, contentPadding: PaddingValues) {
    val colors = PlTheme.colors
    val uri = LocalUriHandler.current
    val stagger = rememberStagger()
    val media = com.plbox.app.ui.media.LocalMatchMedia.current
    CentreList(contentPadding, rememberLazyListState()) {
        if (model == null) {
            sectionSkeleton(listOf(140, 64))
            return@CentreList
        }
        val info = model.info
        if (info == null) {
            // S0–S8 (E5, E7): the venue, the kick-off forecast and the match info.
            if (model.matchInfo != null) venueInfo(model, media, stagger)
            else item(key = "none") { EmptyState(R.drawable.ic_info, "No change to this match.") }
            return@CentreList
        }
        item(key = "status") {
            InkPanel(
                Modifier.animateItem().staggered(stagger, "status").padding(horizontal = Space.screen).fillMaxWidth(),
                shape = RoundedCornerShape(Radii.card),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(info.status, style = PlTheme.typography.titleLarge, color = colors.onInk)
                    Text(info.was, style = PlTheme.typography.bodyLarge, color = colors.onInkVariant, textDecoration = TextDecoration.LineThrough)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        PlIcon(PlIcons.schedule, null, size = 18.dp, tint = colors.volt)
                        Text("New date to be confirmed", style = PlTheme.typography.titleSmall, color = colors.volt)
                    }
                }
            }
        }
        info.why?.let { why ->
            item(key = "why") {
                Row(
                    Modifier
                        .animateItem()
                        .staggered(stagger, "why")
                        .padding(horizontal = Space.screen)
                        .padding(top = Space.cardGap)
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(Radii.groupOuter))
                        .background(colors.card)
                        .clickable(role = Role.Button, onClickLabel = "Read why") { runCatching { uri.openUri(why.url) } }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PlIcon(R.drawable.ic_newspaper, null, size = 20.dp, tint = colors.onSurfaceVariant)
                    Text(why.title, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 1, modifier = Modifier.weight(1f))
                    PlIcon(PlIcons.openInNew, null, size = 20.dp, tint = colors.primary)
                }
            }
        }
        info.next?.let { next ->
            item(key = "nextHead") { SectionHeader("Next match", modifier = Modifier.animateItem()) }
            item(key = "next:${next.id}") {
                ScoreLineRow(
                    next,
                    Modifier.animateItem().staggered(stagger, "next").padding(horizontal = Space.screen),
                    shape = RoundedCornerShape(Radii.groupOuter),
                    sharedFrom = "match-info-next",
                )
            }
        }
        venueLast(model, media, stagger)
    }
}
