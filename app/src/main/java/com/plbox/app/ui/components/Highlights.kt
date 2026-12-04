package com.plbox.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.plbox.app.model.Match
import com.plbox.app.ui.Format
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii

/**
 * A highlights thumbnail's centre band: 1.7× (the middle 59 %), nudged right past the score down the thumbnail's
 * left edge. PL thumbnails letter "HIGHLIGHTS" across the top and the score down the left; every tile zooms past them.
 */
const val HIGHLIGHTS_ZOOM = 1.7f
const val HIGHLIGHTS_SHIFT = 0.075f

/** "Spurs 1–1 Fulham" for a highlights tile's second line. */
fun highlightsSubtitle(m: Match): String =
    "${m.home.club.shortName} ${Format.score(m) ?: "v"} ${m.away.club.shortName}"

/**
 * The one highlights tile (design.md 4.6, A9): a 112 × 63 (16:9, radius 16) thumbnail cropped to its centre band
 * ([HIGHLIGHTS_ZOOM], [HIGHLIGHTS_SHIFT]), with a small ink play medallion (volt icon only) on it, then "Highlights"
 * in titleSmall and [subtitle] ("Spurs 1–1 Fulham") in bodySmall beside it. No title is ever drawn over the
 * thumbnail (video stills carry their own baked-in text, which the crop zooms past).
 * It sits on a card ([onInk] false) or on ink; it is never volt-filled. Tap runs [onClick] (the video URL).
 */
@Composable
fun HighlightsTile(
    image: String?,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onInk: Boolean = false,
    shape: Shape = RoundedCornerShape(Radii.tile),
) {
    val colors = PlTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val bg = if (onInk) colors.ink else colors.card
    val title = if (onInk) colors.onInk else colors.onSurface
    val sub = if (onInk) colors.onInkVariant else colors.onSurfaceVariant
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .clickable(interaction, indication = ripple(), role = Role.Button, onClickLabel = "Watch highlights", onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.width(112.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp)).background(colors.ink),
            contentAlignment = Alignment.Center,
        ) {
            // The centre band, as the Summary tile: zoomed past the thumbnail's own "HIGHLIGHTS" and score lettering.
            NewsImage(
                image,
                Modifier.fillMaxSize().graphicsLayer {
                    scaleX = HIGHLIGHTS_ZOOM; scaleY = HIGHLIGHTS_ZOOM
                    translationX = -HIGHLIGHTS_SHIFT * size.width
                },
                aspect = 16f / 9f, requestWidth = 480,
            )
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(colors.ink),
                contentAlignment = Alignment.Center,
            ) { PlIcon(PlIcons.play, null, size = 18.dp, tint = colors.volt) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Highlights", style = PlTheme.typography.titleSmall, color = title, maxLines = 1)
            Text(subtitle, style = PlTheme.typography.bodySmall, color = sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
