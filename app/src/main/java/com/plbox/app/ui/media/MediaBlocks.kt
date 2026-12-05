package com.plbox.app.ui.media

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plbox.app.PlboxApp
import com.plbox.app.data.ext.KickoffForecast
import com.plbox.app.data.ext.MatchPhoto
import com.plbox.app.data.ext.PlVideo
import com.plbox.app.data.ext.SportsDb
import com.plbox.app.data.ext.Venue
import com.plbox.app.model.Images
import com.plbox.app.ui.Format
import com.plbox.app.ui.Reload
import com.plbox.app.ui.club.PlayMedallion
import com.plbox.app.ui.components.NewsImage
import com.plbox.app.ui.components.PhotoScrim
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.pressScale
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space

// ---- Source captions (Appendix D: every enrichment block carries its source) -----------------------------------

/** A source label under an enrichment block: labelSmall caption, 16 dp margins. */
@Composable
fun SourceCaption(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = PlTheme.typography.labelSmall,
        color = PlTheme.colors.caption,
        modifier = modifier.padding(horizontal = Space.screen).padding(top = Space.s),
    )
}

// ---- E4: the Photos carousel and goal thumbnails ---------------------------------------------------------------

/** The carousel tiles' width; 3:2, so 160 dp tall. */
private val PHOTO_TILE: Dp = 240.dp

/**
 * The Photos carousel (Summary S7/S8, after Key events): the newest 8 agency photos, 3:2 at 240 dp, 8 dp apart, then "Photos · Premier League". A tap opens the full-screen pager on that photo;
 * the photo expands from its tile ([MediaKeys.photo]).
 */
@Composable
fun PhotoCarousel(photos: List<MatchPhoto>, from: String, modifier: Modifier = Modifier) {
    val overlay = LocalMediaOverlay.current
    Column(modifier) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = Space.screen),
            horizontalArrangement = Arrangement.spacedBy(Space.carouselGap),
        ) {
            itemsIndexed(photos, key = { _, p -> p.id }) { i, p ->
                PhotoTile(p, from) { overlay?.photos(photos, i, from) }
            }
        }
        SourceCaption("Photos · Premier League")
    }
}

@Composable
private fun PhotoTile(photo: MatchPhoto, from: String, onOpen: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Radii.thumbnail)
    Column(
        Modifier
            .width(PHOTO_TILE)
            .pressScale(interaction, 0.97f)
            .clickable(interaction, ripple(bounded = false), role = Role.Button, onClickLabel = "View photo") { onOpen() }
            .semantics(mergeDescendants = true) { contentDescription = "Photo: ${photo.title}" },
    ) {
        // No title under each tile: the agency titles are the same "Chelsea FC v Liverpool -
        // Premier League 2026/27" on every photo. The pager shows a photo's own title.
        MatchPhotoImage(photo, Modifier.fillMaxWidth().aspectRatio(3f / 2f), shape, MediaKeys.photo(photo.id, from))
    }
}

/**
 * A match photo at [MediaKeys]-shared [key]: while the overlay shows it, the tile keeps its place and the picture
 * flies into the pager (and back). Requested at [PhotoSizes.TILE_PX], which the pager draws first.
 */
@Composable
fun MatchPhotoImage(photo: MatchPhoto, modifier: Modifier, shape: androidx.compose.ui.graphics.Shape, key: Any?) {
    NewsImage(photo.sized(PhotoSizes.TILE_PX), modifier, aspect = 3f / 2f, shape = shape, contentDescription = null, sharedKey = key)
}

/**
 * A goal row's photo (Key events, the Now goal card): the scorer's "scores"/"celebrates" photo filling the row's
 * leading zone; a tap opens it full screen with the match's other photos after it.
 */
@Composable
fun GoalPhotoThumb(photo: MatchPhoto, from: String, modifier: Modifier = Modifier) {
    val overlay = LocalMediaOverlay.current
    val media = LocalMatchMedia.current
    Box(
        modifier
            .clickable(role = Role.Button, onClickLabel = "View photo") {
                val rest = media?.carousel.orEmpty().filter { it.id != photo.id }
                overlay?.photos(listOf(photo) + rest, 0, from)
            }
            .semantics { contentDescription = "Photo: ${photo.title}" },
    ) {
        NewsImage(
            photo.sized(PhotoSizes.TILE_PX),
            Modifier.fillMaxSize(),
            aspect = 1f,
            contentDescription = null,
            sharedKey = MediaKeys.photo(photo.id, from),
        )
    }
}

// ---- E5: the venue hero, the Ground card ---------------------------------------------------------------------

/**
 * The Info tab's hero (E5): the ground's photo 16:9 in a hero card (radius 32) with the photo scrim, its name in
 * titleLarge with the city under it, then the numbers as stat columns ("39,619 / Attendance", "41,798 / Capacity");
 * "Photo · TheSportsDB" under it. [ground] is the
 * match's own name for the ground when SDP has one.
 */
@Composable
fun VenueHero(venue: Venue, ground: String?, attendance: Int?, modifier: Modifier = Modifier) {
    val name = ground ?: venue.name
    val stats = listOfNotNull(
        attendance?.let { Format.thousands(it) to "Attendance" },
        venue.capacity?.let { Format.thousands(it) to "Capacity" },
    )
    val spoken = (listOfNotNull(name, venue.city) + stats.map { "${it.second} ${it.first}" }).joinToString(". ")
    Column(modifier) {
        Box(
            Modifier
                .padding(horizontal = Space.screen)
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radii.hero))
                .clearAndSetSemantics { contentDescription = spoken },
        ) {
            VenuePhoto(venue.photo, Modifier.fillMaxWidth())
            PhotoScrim(Modifier.matchParentSize())
            Row(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = Space.heroPadding, end = Space.heroPadding, bottom = Space.l),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlIcon(PlIcons.stadium, null, size = 20.dp, tint = Color.White)
                        Text(name, style = PlTheme.typography.titleLarge, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    venue.city?.let { Text(it, style = PlTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f), modifier = Modifier.padding(top = 2.dp)) }
                }
                VenueStats(stats, Color.White, Color.White.copy(alpha = 0.72f), Modifier.padding(start = Space.m))
            }
        }
        SourceCaption("Photo · TheSportsDB")
    }
}

/** A ground's numbers side by side: each value over its label, right-aligned. */
@Composable
private fun VenueStats(stats: List<Pair<String, String>>, value: Color, label: Color, modifier: Modifier = Modifier) {
    if (stats.isEmpty()) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Space.l)) {
        stats.forEach { (v, l) ->
            Column(horizontalAlignment = Alignment.End) {
                Text(v, style = PlTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = value, maxLines = 1, softWrap = false)
                Text(l, style = PlTheme.typography.labelSmall, color = label, maxLines = 1, softWrap = false)
            }
        }
    }
}

/**
 * A TheSportsDB ground photo, 16:9 (its `/medium` rendition is 888×500; the CDN refuses a `?width=`, so this does not
 * go through NewsImage). A well colour while it loads; the ink fill with the stadium glyph if it fails.
 */
@Composable
private fun VenuePhoto(url: String?, modifier: Modifier) {
    val colors = PlTheme.colors
    var failed by remember(url) { mutableStateOf(url == null) }
    Box(modifier.aspectRatio(16f / 9f).background(if (failed) colors.ink else colors.well), contentAlignment = Alignment.Center) {
        if (failed) {
            PlIcon(PlIcons.stadium, null, size = 40.dp, tint = colors.onInkVariant)
        } else {
            val context = LocalContext.current
            val request = remember(url) { ImageRequest.Builder(context).data(url).crossfade(160).build() }
            AsyncImage(request, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onError = { failed = true })
        }
    }
}

/**
 * E7: "Forecast at kick-off · 6° · light rain · wind 18 km/h" in a card row under the venue photo, credited
 * "Weather: MET Norway".
 */
@Composable
fun WeatherLine(forecast: KickoffForecast, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Column(modifier) {
        Row(
            Modifier
                .padding(horizontal = Space.screen)
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(Radii.groupOuter))
                .background(colors.card)
                .clearAndSetSemantics { contentDescription = forecast.spoken }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(forecast.line, style = PlTheme.typography.titleSmall, color = colors.onSurface, modifier = Modifier.weight(1f))
        }
        SourceCaption("Weather: MET Norway")
    }
}

/**
 * The Club page's Ground card (E5, after the season blocks): the photo 16:9 on top of a card (radius 28), then the
 * name over the city, with the capacity and the year it opened as stat columns on the right; "Photo · TheSportsDB"
 * under it.
 */
@Composable
fun GroundCard(venue: Venue, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val stats = listOfNotNull(
        venue.capacity?.let { Format.thousands(it) to "Capacity" },
        venue.opened?.let { "$it" to "Opened" },
    )
    Column(modifier) {
        Column(
            Modifier
                .padding(horizontal = Space.screen)
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radii.card))
                .background(colors.card)
                .semantics(mergeDescendants = true) {},
        ) {
            VenuePhoto(venue.photo, Modifier.fillMaxWidth())
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(venue.name, style = PlTheme.typography.titleMedium, color = colors.onSurface)
                    venue.city?.let { Text(it, style = PlTheme.typography.bodySmall, color = colors.caption) }
                }
                VenueStats(stats, colors.onSurface, colors.caption, Modifier.padding(start = Space.m))
            }
        }
        SourceCaption("Photo · TheSportsDB")
    }
}

/** The ground of PL club [clubId] for the Club page, or null (loading, unknown club, or TheSportsDB failing). */
@Composable
fun rememberClubGround(clubId: String?): Venue? {
    val app = LocalContext.current.applicationContext as? PlboxApp ?: return null
    val epoch by Reload.epoch.collectAsState()
    val venue by produceState<Venue?>(null, clubId, epoch) {
        value = clubId?.let { SportsDb.get(app.http).venueOfClub(it, force = epoch > 0) }
    }
    return venue
}

// ---- E6: video tiles -------------------------------------------------------------------------------------------

/** A PL video as the player wants it, sharing [MediaKeys.video] with its tile; null when it can't play in-app. */
fun PlVideo.playable(from: String?): PlayableVideo? = streamUrl?.let { url ->
    PlayableVideo(id, title, url, thumbnail?.let { Images.sized(it, MediaOverlayState.VIDEO_POSTER_PX) }, durationSeconds, MediaKeys.video(id, from))
}

/**
 * A playable video as a card row (Preview's "Press conference", Summary's reaction videos): the 16:9 still 128 dp
 * wide (radius 16) with the play medallion, a label in primary labelSmall, the title (3 lines) and "Video · 4:24".
 * A tap expands the still into the full-screen player; nothing plays in the list.
 */
@Composable
fun VideoRow(video: PlVideo, label: String, from: String, shape: androidx.compose.ui.graphics.Shape, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val overlay = LocalMediaOverlay.current
    val playable = remember(video, from) { video.playable(from) } ?: return
    Row(
        modifier
            .padding(horizontal = Space.screen)
            .fillMaxWidth()
            .clip(shape)
            .background(colors.card)
            .clickable(role = Role.Button, onClickLabel = "Play") { overlay?.play(playable) }
            .semantics(mergeDescendants = true) { contentDescription = "$label. ${video.title}. Video${video.durationSeconds?.let { ", " + clock(it * 1000L) } ?: ""}" }
            .heightIn(min = 96.dp)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(128.dp), contentAlignment = Alignment.Center) {
            NewsImage(
                video.thumbnail,
                Modifier.width(128.dp),
                aspect = 16f / 9f,
                shape = RoundedCornerShape(Radii.thumbnail),
                requestWidth = MediaOverlayState.VIDEO_POSTER_PX,
                sharedKey = playable.sharedKey,
            )
            PlayMedallion(32.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(label, style = PlTheme.typography.labelSmall, color = colors.primary)
            Spacer(Modifier.height(2.dp))
            Text(video.title, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(
                listOfNotNull("Video", video.durationSeconds?.let { clock(it * 1000L) }, Format.ago(video.published)).joinToString(" · "),
                style = PlTheme.typography.labelSmall,
                color = colors.caption,
            )
        }
    }
}
