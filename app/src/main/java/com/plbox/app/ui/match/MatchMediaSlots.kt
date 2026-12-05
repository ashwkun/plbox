package com.plbox.app.ui.match

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.plbox.app.data.ext.PlVideo
import com.plbox.app.data.matchcentre.CentreModel
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.media.MatchMedia
import com.plbox.app.ui.media.PhotoCarousel
import com.plbox.app.ui.media.VenueHero
import com.plbox.app.ui.media.VideoRow
import com.plbox.app.ui.media.WeatherLine
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape

/*
 * The media enrichments' slots in the Match centre (content.md "Fourth update", E4–E7). Each is the lowest position
 * that still makes sense in its state and is absent when its source fails, so nothing else moves.
 */

/** Shared-element origins of the Match centre's media tiles. */
internal object MediaFrom {
    const val PHOTOS = "match-photos"
    const val MOMENTS = "match-moment-photo"
    const val NOW = "match-now-photo"
    const val VIDEOS = "match-videos"
}

/** E4, Summary S7/S8 after Key events: "Photos", the newest 8, then the source. */
internal fun LazyListScope.photosBlock(media: MatchMedia?, stagger: Stagger) {
    val photos = media?.carousel.orEmpty()
    if (photos.isEmpty()) return
    item(key = "photos", contentType = "photos") {
        Column(Modifier.animateItem().staggered(stagger, "photos")) {
            SectionHeader("Photos")
            PhotoCarousel(photos, from = MediaFrom.PHOTOS)
        }
    }
}

/** E6, Summary S7/S8 inside Report and reaction (block 7): up to 2 reaction videos, after the articles. */
@Composable
internal fun ReactionVideos(videos: List<PlVideo>) {
    if (videos.isEmpty()) return
    Column(Modifier.padding(top = Space.groupGap), verticalArrangement = Arrangement.spacedBy(Space.groupGap)) {
        videos.forEachIndexed { i, v -> VideoRow(v, "Reaction", MediaFrom.VIDEOS, groupShape(i, videos.size)) }
    }
}

/** E6, Preview S0–S3: block 9 (Reading) may lead with one press conference. */
@Composable
internal fun PressConferenceRow(video: PlVideo, modifier: Modifier = Modifier) {
    VideoRow(video, "Press conference", MediaFrom.VIDEOS, RoundedCornerShape(Radii.groupOuter), modifier.padding(bottom = Space.cardGap))
}

/**
 * E5 and E7, closing Live and Summary (S4–S8) under one "Match info" header: the venue hero (a final-size skeleton
 * while TheSportsDB answers, absent when it fails), then the officials and managers (ground and attendance too
 * when there is no venue photo). The match centre has no Info tab outside S9, so the toolbar keeps four sections.
 */
internal fun LazyListScope.venueInfo(model: CentreModel, media: MatchMedia?, stagger: Stagger) {
    val venue = media?.venue
    val info = model.matchInfo?.takeUnless { it.isEmpty }
    if (venue == null && media?.venueLoading != true && media != null && info == null) return
    item(key = "match-info-head") { SectionHeader("Match info", modifier = Modifier.animateItem()) }
    when {
        venue != null -> item(key = "match-info-venue", contentType = "venue") {
            VenueHero(venue, model.matchInfo?.ground, model.matchInfo?.attendance, Modifier.animateItem().staggered(stagger, "venue"))
        }
        media == null || media.venueLoading -> item(key = "match-info-venue-skeleton") {
            Skeleton(
                Modifier.animateItem().padding(horizontal = Space.screen).fillMaxWidth().height(VENUE_SKELETON_DP.dp),
                RoundedCornerShape(Radii.hero),
            )
        }
    }
    media?.forecast?.let { f ->
        item(key = "match-info-weather", contentType = "weather") {
            WeatherLine(f, Modifier.animateItem().staggered(stagger, "weather").padding(top = Space.cardGap))
        }
    }
    info ?: return
    item(key = "match-info", contentType = "info") {
        Column(Modifier.animateItem().staggered(stagger, "info").padding(top = Space.cardGap)) { MatchInfoCard(info, model.match, venueShown = media?.venue != null) }
    }
}

/**
 * E5 and E7 on Preview (S0–S3), after Officials: "Ground", the venue hero and the kick-off forecast (within 48 h).
 */
internal fun LazyListScope.groundBlock(media: MatchMedia?, stagger: Stagger) {
    val venue = media?.venue ?: return
    item(key = "ground-head") { SectionHeader("Ground", modifier = Modifier.animateItem()) }
    item(key = "ground-venue", contentType = "venue") {
        VenueHero(venue, null, null, Modifier.animateItem().staggered(stagger, "venue"))
    }
    media.forecast?.let { f ->
        item(key = "ground-weather", contentType = "weather") {
            WeatherLine(f, Modifier.animateItem().staggered(stagger, "weather").padding(top = Space.cardGap))
        }
    }
}

/** E5 in S9 (Postponed, Not played): the venue photo goes last, under the status and the next match. */
internal fun LazyListScope.venueLast(model: CentreModel, media: MatchMedia?, stagger: Stagger) {
    val venue = media?.venue ?: return
    item(key = "venue", contentType = "venue") {
        VenueHero(venue, model.matchInfo?.ground, null, Modifier.animateItem().staggered(stagger, "venue").padding(top = Space.sectionAbove))
    }
}

/** 412 dp wide: 16:9 of 380 dp plus the caption. */
private const val VENUE_SKELETON_DP = 214 + 24
