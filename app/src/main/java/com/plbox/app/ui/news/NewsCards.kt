package com.plbox.app.ui.news

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.carousel.CarouselItemDrawInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plbox.app.model.Clubs
import com.plbox.app.model.Match
import com.plbox.app.model.Story
import com.plbox.app.model.StoryKind
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.CrestPlate
import com.plbox.app.ui.components.InkPanel
import com.plbox.app.ui.components.NewsImage
import com.plbox.app.ui.components.PhotoScrim
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.ScoreBugMini
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.components.SkeletonLine
import com.plbox.app.ui.components.pressScale
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii

/** News sizes (design.md 3.9 / 4.4). */
object NewsSpec {
    const val HERO_ASPECT = 16f / 10f
    val rowHeight = 108.dp
    /** A row without a photo: title and meta only. */
    val textRowHeight = 76.dp
    val thumbW = 112.dp
    val thumbH = 84.dp
    val tileW = 280.dp
    val tileH = 158.dp
    /** One request width for list photos, so the sheet's 1280 load is the only other size. */
    const val LIST_PX = 960
    const val THUMB_PX = 480
}

/** The first referenced club that is in the league (a crest for the meta line). */
/** The ids of this season's 20 clubs. */
internal val currentClubIds: Set<String> by lazy { Clubs.current.map { it.id }.toSet() }

internal fun Story.leadClub(): com.plbox.app.model.Club? {
    val ids = clubIds.filter { it in currentClubIds }.distinct()
    // A round-up that names half the league is about no club in particular.
    return ids.takeIf { it.size in 1..2 }?.first()?.let { Clubs.get(it) }
}

/** The match a story is about: only when it references one or two matches (roundups reference many). */
internal fun Story.leadMatch(matches: Map<String, Match>?): Match? =
    if (matchIds.size in 1..2) matches?.get(matchIds.first()) else null

/** Who wrote a Link story (club or partner site), for its meta line: "tottenhamhotspur.com". */
private fun Story.sourceLabel(): String? = if (kind == StoryKind.Link) linkHost else null

private fun Story.spoken(): String = buildString {
    if (kind == StoryKind.Video) append("Video. ")
    append(title)
    append(". ")
    append(Format.ago(published))
}

/**
 * NewsHero (design.md 3.9): the 16:10 photo, radius 28, with the scrim; the title in headlineSmall white (3 lines)
 * 20 dp from the bottom; the date in labelMedium onInkVariant; up to two referenced-club crests on white
 * Cookie9Sided plates. Videos carry the play medallion and their running time.
 */
@Composable
fun NewsHero(story: Story, onOpen: (Story) -> Unit, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val shape = RoundedCornerShape(Radii.card)
    val interaction = remember { MutableInteractionSource() }
    val clubs = remember(story) { story.clubIds.filter { it in currentClubIds }.take(2).map { Clubs.get(it) } }
    Box(
        modifier
            .fillMaxWidth()
            .pressScale(interaction, 0.98f)
            .clip(shape)
            .clickable(interaction, ripple(), role = Role.Button, onClickLabel = "Read") { onOpen(story) }
            .semantics(mergeDescendants = true) { contentDescription = story.spoken() }
            .testTag("news-row"),
    ) {
        NewsImage(story.image, Modifier.fillMaxWidth(), aspect = NewsSpec.HERO_ASPECT, shape = shape, requestWidth = NewsSpec.LIST_PX)
        PhotoScrim(Modifier.matchParentSize())
        TitleScrim(Modifier.matchParentSize())
        if (story.kind == StoryKind.Video) PlayMedallion(Modifier.align(Alignment.TopEnd).padding(16.dp))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
            Text(story.title, style = PlTheme.typography.headlineSmall, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                clubs.forEach { ClubCrest(it, 20.dp, plate = CrestPlate.Club, clickable = false, contentDescription = null) }
                Text(Format.ago(story.published), style = PlTheme.typography.labelMedium, color = colors.onInkVariant)
                story.durationSeconds?.takeIf { story.kind == StoryKind.Video }?.let { DurationPill(it) }
            }
        }
    }
}

/**
 * NewsRow (design.md 3.9), 108 dp in a grouped card: title titleSmall (3 lines) and a meta line ("3h ago", crest 16
 * of the first club, a ScoreBug chip for a match story), with a 112 × 84 thumbnail (radius 16) on the right; text
 * only when there is no photo. Videos get the play medallion on the thumbnail.
 */
@Composable
fun NewsRow(story: Story, shape: Shape, onOpen: (Story) -> Unit, modifier: Modifier = Modifier, matches: Map<String, Match>? = null) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = if (story.image != null) NewsSpec.rowHeight else NewsSpec.textRowHeight)
            .clip(shape)
            .background(colors.card)
            .clickable(role = Role.Button, onClickLabel = "Read") { onOpen(story) }
            .semantics(mergeDescendants = true) { contentDescription = story.spoken() }
            .testTag("news-row")
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(story.title, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
            NewsMeta(story, matches, onMatch = { nav.openMatch(it.id) })
        }
        if (story.image != null) {
            Spacer(Modifier.width(12.dp))
            Box {
                NewsImage(
                    story.image,
                    Modifier.size(NewsSpec.thumbW, NewsSpec.thumbH),
                    aspect = NewsSpec.thumbW / NewsSpec.thumbH,
                    shape = RoundedCornerShape(Radii.thumbnail),
                    requestWidth = NewsSpec.THUMB_PX,
                )
                if (story.kind == StoryKind.Video) PlayMedallion(Modifier.align(Alignment.Center), size = 36.dp)
            }
        }
    }
}

/**
 * NewsCard (design.md 3.9): a 16:9 photo with corners 28/28/0/0, then title titleMedium (3 lines), summary
 * bodyMedium onSurfaceVariant (2 lines) and the meta line, padding 16.
 */
@Composable
fun NewsCard(story: Story, onOpen: (Story) -> Unit, modifier: Modifier = Modifier, matches: Map<String, Match>? = null) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val shape = RoundedCornerShape(Radii.card)
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .fillMaxWidth()
            .pressScale(interaction, 0.98f)
            .clip(shape)
            .background(colors.card)
            .clickable(interaction, ripple(), role = Role.Button, onClickLabel = "Read") { onOpen(story) }
            .semantics(mergeDescendants = true) { contentDescription = story.spoken() }
            .testTag("news-row"),
    ) {
        Box {
            NewsImage(
                story.image,
                Modifier.fillMaxWidth(),
                aspect = 16f / 9f,
                shape = RoundedCornerShape(topStart = Radii.card, topEnd = Radii.card),
                requestWidth = NewsSpec.LIST_PX,
            )
            if (story.kind == StoryKind.Video) PlayMedallion(Modifier.align(Alignment.Center))
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(story.title, style = PlTheme.typography.titleMedium, color = colors.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
            story.summary?.let { Text(it, style = PlTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            NewsMeta(story, matches, onMatch = { nav.openMatch(it.id) })
        }
    }
}

/** The meta line: date, the lead club's crest 16 and short name, a ScoreBug chip for a match story, a source host. */
@Composable
fun NewsMeta(story: Story, matches: Map<String, Match>?, onMatch: (Match) -> Unit, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val club = remember(story) { story.leadClub() }
    val match = remember(story, matches) { story.leadMatch(matches) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(Format.ago(story.published), style = PlTheme.typography.labelSmall, color = colors.caption, maxLines = 1)
        if (story.kind == StoryKind.Video) story.durationSeconds?.let { Text("· ${duration(it)}", style = PlTheme.typography.labelSmall, color = colors.caption) }
        if (match != null) {
            ScoreBugMini(match, onClick = { onMatch(match) })
        } else if (club != null) {
            ClubCrest(club, 16.dp, clickable = false, contentDescription = null)
            Text(club.shortName, style = PlTheme.typography.labelSmall, color = colors.caption, maxLines = 1)
        }
        if (story.kind == StoryKind.Link && match == null) PlIcon(PlIcons.openInNew, "Opens ${story.sourceLabel() ?: "the club site"}", size = 14.dp, tint = colors.caption)
    }
}

/** The play medallion (design.md 3.8): an ink Cookie9Sided 44 dp with a volt play arrow. */
@Composable
fun PlayMedallion(modifier: Modifier = Modifier, size: Dp = 44.dp) {
    InkPanel(modifier.size(size), shape = PlTheme.shapes.club) {
        PlIcon(PlIcons.play, "Video", Modifier.align(Alignment.Center), size = size * 0.55f, tint = PlTheme.colors.volt)
    }
}

/** "2:05" on an ink pill. */
@Composable
fun DurationPill(seconds: Int, modifier: Modifier = Modifier) {
    InkPanel(modifier.height(20.dp), shape = RoundedCornerShape(50)) {
        Text(duration(seconds), style = PlType.score2XS, color = PlTheme.colors.onInk, modifier = Modifier.align(Alignment.Center).padding(horizontal = 8.dp))
    }
}

internal fun duration(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)

/**
 * VideoTile (design.md 4.4): 280 × 158 in the Video strip — the photo with the scrim, the play medallion, the
 * title (2 lines) and the running time. In a carousel, pass the item's [drawInfo]: the medallion and caption then
 * stay at the visible left edge of the mask, and the caption fades out as the item narrows, so a compressed item
 * shows its picture, never a clipped half-title.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun VideoTile(story: Story, onOpen: (Story) -> Unit, modifier: Modifier = Modifier, drawInfo: CarouselItemDrawInfo? = null) {
    val follow = if (drawInfo == null) Modifier else Modifier.graphicsLayer { translationX = drawInfo.maskRect.left }
    val caption = if (drawInfo == null) Modifier else Modifier.graphicsLayer {
        translationX = drawInfo.maskRect.left
        val f = if (drawInfo.maxSize > 0f) drawInfo.size / drawInfo.maxSize else 1f
        alpha = ((f - 0.75f) / 0.2f).coerceIn(0f, 1f)
    }
    Box(
        modifier
            .fillMaxSize()
            .clickable(role = Role.Button, onClickLabel = "Watch") { onOpen(story) }
            .semantics(mergeDescendants = true) { contentDescription = story.spoken() }
            .testTag("news-row"),
    ) {
        NewsImage(story.image, Modifier.fillMaxSize(), aspect = NewsSpec.tileW / NewsSpec.tileH, requestWidth = NewsSpec.THUMB_PX * 2)
        PhotoScrim(Modifier.matchParentSize())
        TitleScrim(Modifier.matchParentSize())
        PlayMedallion(Modifier.align(Alignment.TopStart).then(follow).padding(12.dp), size = 36.dp)
        Column(Modifier.align(Alignment.BottomStart).then(caption).padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
            Text(story.title, style = PlTheme.typography.titleSmall, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            story.durationSeconds?.let { Text(duration(it), style = PlType.score2XS, color = PlTheme.colors.onInkVariant, modifier = Modifier.padding(top = 4.dp)) }
        }
    }
}

// ---- Skeletons ---------------------------------------------------------------------------------------------------

@Composable
fun NewsHeroSkeleton(modifier: Modifier = Modifier) {
    Skeleton(modifier.fillMaxWidth().aspectRatio(NewsSpec.HERO_ASPECT), RoundedCornerShape(Radii.card))
}

@Composable
fun NewsRowSkeleton(shape: Shape, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Row(
        modifier.fillMaxWidth().height(NewsSpec.rowHeight).clip(shape).background(colors.card).padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SkeletonLine(200.dp)
            SkeletonLine(150.dp)
            SkeletonLine(60.dp, height = 10.dp)
        }
        Spacer(Modifier.width(12.dp))
        Skeleton(Modifier.size(NewsSpec.thumbW, NewsSpec.thumbH), RoundedCornerShape(Radii.thumbnail))
    }
}

/**
 * A second, lower scrim under titles drawn on photos: PL artwork often carries its own lettering at the bottom
 * ("WHAT WE LEARNED"), so the title needs more than the standard PhotoScrim to stay readable (ink 0 → 80 % over the
 * lower 65 %, on top of PhotoScrim).
 */
@Composable
internal fun TitleScrim(modifier: Modifier = Modifier) {
    val ink = PlTheme.colors.scrim
    Box(
        modifier.background(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                0f to Color.Transparent,
                0.35f to Color.Transparent,
                0.7f to ink.copy(alpha = 0.55f),
                1f to ink.copy(alpha = 0.8f),
            ),
        ),
    )
}
