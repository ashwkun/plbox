package com.plbox.app.ui.news

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.app
import com.plbox.app.data.StoryLink
import com.plbox.app.model.Clubs
import com.plbox.app.model.Match
import com.plbox.app.model.PlayerRef
import com.plbox.app.model.RichText
import com.plbox.app.model.Story
import com.plbox.app.model.StoryBlock
import com.plbox.app.model.StoryKind
import com.plbox.app.ui.Format
import com.plbox.app.ui.Load
import com.plbox.app.ui.components.AvatarSize
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.entrance
import com.plbox.app.ui.components.NewsImage
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.PlayerAvatar
import com.plbox.app.ui.components.ScoreBugMini
import com.plbox.app.ui.components.ScoreLineRow
import com.plbox.app.ui.components.SkeletonLine
import com.plbox.app.ui.feedViewModel
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.PlayerHint
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay

/** Reader sizes (design.md Appendix A: paragraphs bodyLarge 17/27, h2 titleLarge, full-width images radius 20). */
private object Reader {
    val margin = 20.dp
    const val PHOTO_PX = 1280
    val gap = 16.dp
}

/**
 * One story in the sheet: loads it ([StoryViewModel]) and shows [StoryReader]. [onLeave] closes the sheet and then
 * runs the navigation it is given (to a club, player, match or the Table).
 */

/** Shared-element origins in the reader: match cards in the body, and the "In this story" chips. */
internal const val FROM_READER = "reader"
internal const val FROM_READER_CHIPS = "reader-chips"
/** In-text links and linked match previews: the destination keys its header by this origin (A29). */
internal const val FROM_READER_LINK = "reader-link"

@Composable
internal fun StoryPane(
    request: StoryRequest,
    canGoBack: Boolean,
    onBack: () -> Unit,
    onLeave: (then: () -> Unit) -> Unit,
    onOpenStory: (Story) -> Unit,
    topInset: Boolean = true,
) {
    val context = LocalContext.current
    val vm = feedViewModel(key = "story-${request.id}") { StoryViewModel(context.app, request.id, request.video, request.preview) }
    val load by vm.page.state.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val open: (Story) -> Unit = { s -> (s.pointer() as? StoryLink.Match)?.let { m -> onLeave { nav.openMatch(m.id, from = FROM_READER_LINK) } } ?: onOpenStory(s) }
    StoryReader(request.preview, load, canGoBack, onBack, onLeave, open, onRetry = { vm.page.refresh() }, topInset = topInset, photoKey = request.photoKey)
}

/**
 * The native reader (design.md 3.9 + Appendix A): the 16:9 photo (corners 28 at the top), an eyebrow, the title
 * (headlineSmall), the byline, the standfirst, then the body — paragraphs with bold, italic and links (PL clubs,
 * players, matches and stories open in the app), headings, quotes, lists, tables, pictures, and embeds as cards
 * (match cards, linked stories, videos, galleries, posts, the table) — then "In this story" chips and the actions:
 * "Open on premierleague.com" (or the club's site) and Share.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StoryReader(
    preview: Story?,
    load: Load<StoryPage>,
    canGoBack: Boolean,
    onBack: () -> Unit,
    onLeave: (then: () -> Unit) -> Unit,
    onOpenStory: (Story) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    topInset: Boolean = true,
    /** The list photo's shared key: the hero takes its flight (A26). */
    photoKey: Any? = null,
) {
    val colors = PlTheme.colors
    val context = LocalContext.current
    val nav = LocalNavigator.current
    val page = load.value
    val story = page?.story ?: preview
    val web: (String) -> Unit = { url -> Browser.open(context, url, colors.ink, colors.isDark) }
    val onLink: (String) -> Unit = { url ->
        when (val l = StoryLink.of(url)) {
            is StoryLink.Club -> onLeave { nav.openClub(l.id, from = FROM_READER_LINK) }
            is StoryLink.Player -> onLeave { nav.openPlayer(l.id, from = FROM_READER_LINK) }
            is StoryLink.Match -> onLeave { nav.openMatch(l.id, from = FROM_READER_LINK) }
            is StoryLink.News -> if (l.id != story?.id) onOpenStory(placeholder(l.id, false)) else Unit
            is StoryLink.Video -> web(url)
            StoryLink.Table -> onLeave { nav.openTable() }
            is StoryLink.Web -> web(l.url)
        }
    }
    // The sheet stops under the status bar (scrim above it); its top corners are the photo's. The sheet is its own
    // window over a transparent container, so the reader sets its content colour itself (icons, outlined buttons).
    Column(modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
            if (topInset) Spacer(Modifier.padding(top = 8.dp).windowInsetsTopHeight(WindowInsets.statusBars))
            LazyColumn(
                Modifier.fillMaxSize().clip(RoundedCornerShape(topStart = Radii.card, topEnd = Radii.card)).background(colors.surface).testTag("story"),
                contentPadding = PaddingValues(bottom = Space.listEnd),
            ) {
                item("photo", contentType = "photo") {
                    StoryPhoto(story, canGoBack, onBack, onWatch = { story?.let { web(it.webUrl) } }, photoKey = photoKey, matches = page?.matches.orEmpty())
                }
                if (story != null) {
                    item("head", contentType = "head") { StoryHead(story, Modifier.entrance(0)) }
                }
                val blocks = page?.blocks
                when {
                    blocks != null -> itemsIndexed(blocks, key = { i, _ -> "b$i" }, contentType = { _, b -> b::class.simpleName }) { i, b ->
                        Block(b, onLink, onOpenStory, web, onLeave, Modifier.padding(top = Reader.gap).entrance(1 + i))
                    }
                    load.failed -> item("error") { ErrorCard(load.error ?: "Couldn't load this story", onRetry, Modifier.padding(Reader.margin)) }
                    story == null || story.hasBody || story.kind == StoryKind.Article -> item("skeleton") { BodySkeleton() }
                }
                if (page != null) {
                    item("chips", contentType = "chips") { InThisStory(page, onLeave, Modifier.entrance(8)) }
                }
                if (story != null) {
                    item("actions", contentType = "actions") { Actions(story, web, Modifier.entrance(9)) }
                }
                item("nav") { Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars)) }
            }
        }
    }
}

private fun placeholder(id: Long, video: Boolean) = Story(
    id, if (video) StoryKind.Video else StoryKind.Article, "", null, java.time.Instant.EPOCH, null, null, null, null,
    "https://www.premierleague.com/en/news/$id", null, null, emptyList(), emptyList(), emptyList(), emptyList(),
)

@Composable
private fun StoryPhoto(story: Story?, canGoBack: Boolean, onBack: () -> Unit, onWatch: () -> Unit, photoKey: Any? = null, matches: List<Match> = emptyList()) {
    val colors = PlTheme.colors
    val shape = RoundedCornerShape(topStart = Radii.card, topEnd = Radii.card)
    // Every story has a visual header (A7): its photo, or for a photo-less item (a match report) the fallback tile.
    val hasPhoto = true
    Box(Modifier.fillMaxWidth()) {
        if (story != null && story.image == null && story.title.isNotEmpty()) {
            com.plbox.app.ui.components.NewsArtFallback(
                story.matchIds, story.clubIds, { id -> matches.firstOrNull { it.id == id } }, Modifier.fillMaxWidth().settle(), shape = shape,
            )
            Box(Modifier.align(Alignment.TopCenter).padding(top = 10.dp).size(32.dp, 4.dp).background(Color.White.copy(alpha = 0.75f), CircleShape))
        } else if (hasPhoto) {
            val video = story?.kind == StoryKind.Video
            // A photo flying in from the list lands as is; otherwise it settles in.
            Box((if (photoKey == null) Modifier.settle() else Modifier).then(if (video) Modifier.clickable(role = Role.Button, onClickLabel = "Watch", onClick = onWatch) else Modifier)) {
                NewsImage(
                    story?.image, Modifier.fillMaxWidth(), aspect = 16f / 9f, shape = shape, contentDescription = story?.imageAlt,
                    // The list's request width when flying, so both ends draw the same cached bitmap.
                    requestWidth = if (photoKey != null) NewsSpec.LIST_PX else Reader.PHOTO_PX,
                    sharedKey = photoKey, handOff = false,
                )
                if (video) PlayMedallion(Modifier.align(Alignment.Center), size = 56.dp)
            }
            // Drag handle over the photo.
            Box(Modifier.align(Alignment.TopCenter).padding(top = 10.dp).size(32.dp, 4.dp).background(Color.White.copy(alpha = 0.75f), CircleShape))
        } else {
            Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(32.dp, 4.dp).background(colors.onSurfaceVariant.copy(alpha = 0.4f), CircleShape))
            }
        }
        if (canGoBack) {
            Box(
                Modifier
                    .padding(start = 12.dp, top = if (hasPhoto) 12.dp else 28.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.scrim.copy(alpha = 0.72f))
                    .clickable(role = Role.Button, onClickLabel = "Back", onClick = onBack)
                    .testTag("back"),
                contentAlignment = Alignment.Center,
            ) { PlIcon(PlIcons.back, "Back to the previous story", size = 22.dp, tint = Color.White) }
        }
    }
}

private fun eyebrow(s: Story): String? {
    val tags = s.tags.map { it.lowercase() }
    return when {
        s.kind == StoryKind.Video -> "Video"
        "match report" in tags -> "Match report"
        "label:club news" in tags || "external" in tags -> s.linkHost?.let { "Club news · $it" } ?: "Club news"
        "label:features" in tags -> "Feature"
        "label:news" in tags -> "News"
        else -> null
    }
}

@Composable
private fun StoryHead(s: Story, modifier: Modifier) {
    val colors = PlTheme.colors
    if (s.title.isEmpty()) return
    Column(modifier.fillMaxWidth().padding(horizontal = Reader.margin).padding(top = 20.dp)) {
        eyebrow(s)?.let { Text(it, style = PlTheme.typography.labelLarge, color = colors.primary, modifier = Modifier.padding(bottom = 8.dp)) }
        Text(s.title, style = PlTheme.typography.headlineSmall, color = colors.onSurface, modifier = Modifier.semantics { heading() })
        val byline = listOfNotNull(
            s.author?.let { "By $it" },
            Format.ago(s.published),
            s.readMinutes?.let { "$it min read" },
            s.durationSeconds?.takeIf { s.kind == StoryKind.Video }?.let(::duration),
        ).joinToString(" · ")
        Text(byline, style = PlTheme.typography.labelMedium, color = colors.caption, modifier = Modifier.padding(top = 10.dp))
        s.summary?.let {
            Text(
                it,
                style = PlTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 27.sp),
                fontWeight = FontWeight.Medium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Composable
private fun BodySkeleton() {
    Column(Modifier.fillMaxWidth().padding(horizontal = Reader.margin).padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(340, 320, 350, 300, 180, 0, 340, 330, 260).forEach { w ->
            if (w == 0) Spacer(Modifier.height(8.dp)) else SkeletonLine(w.dp, height = 16.dp)
        }
    }
}

private val paragraphStyle @Composable get() = PlTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 27.sp)

/** Bold, italic and link spans; links in primary, underlined, routed by [onLink]. */
private fun annotated(t: RichText, link: Color, onLink: (String) -> Unit): AnnotatedString = buildAnnotatedString {
    append(t.text)
    for (s in t.spans) {
        if (s.bold) addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), s.start, s.end)
        if (s.italic) addStyle(SpanStyle(fontStyle = FontStyle.Italic), s.start, s.end)
        s.link?.let { url ->
            addLink(
                LinkAnnotation.Clickable(url, TextLinkStyles(SpanStyle(color = link, textDecoration = TextDecoration.Underline))) { onLink(url) },
                s.start,
                s.end,
            )
        }
    }
}

@Composable
private fun Rich(t: RichText, onLink: (String) -> Unit, modifier: Modifier = Modifier, style: androidx.compose.ui.text.TextStyle = paragraphStyle, color: Color = PlTheme.colors.onSurface) {
    val link = PlTheme.colors.primary
    val text = remember(t, link) { annotated(t, link, onLink) }
    Text(text, style = style, color = color, modifier = modifier)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Block(
    b: StoryBlock,
    onLink: (String) -> Unit,
    onOpenStory: (Story) -> Unit,
    web: (String) -> Unit,
    onLeave: (() -> Unit) -> Unit,
    modifier: Modifier,
) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val margin = Modifier.padding(horizontal = Reader.margin)
    when (b) {
        is StoryBlock.Paragraph -> Rich(b.text, onLink, modifier.then(margin))
        is StoryBlock.Heading -> Text(
            b.text,
            style = PlTheme.typography.titleLarge,
            color = colors.onSurface,
            modifier = modifier.then(margin).padding(top = 12.dp).semantics { heading() },
        )
        is StoryBlock.Quote -> Row(modifier.then(margin).height(IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(colors.primary, RoundedCornerShape(2.dp)))
            Column(Modifier.padding(start = 16.dp)) {
                Rich(b.text, onLink, style = paragraphStyle.copy(fontStyle = FontStyle.Italic, fontSize = 18.sp))
                b.cite?.let { Text(it, style = PlTheme.typography.labelMedium, color = colors.caption, modifier = Modifier.padding(top = 6.dp)) }
            }
        }
        is StoryBlock.Bullets -> Column(modifier.then(margin), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            b.items.forEachIndexed { i, item ->
                Row {
                    Text(if (b.ordered) "${i + 1}." else "•", style = paragraphStyle, color = colors.primary, modifier = Modifier.width(22.dp))
                    Rich(item, onLink)
                }
            }
        }
        is StoryBlock.Picture -> Figure(b.url, b.caption, modifier)
        is StoryBlock.Photo -> b.url?.let { Figure(it, b.caption, modifier) }
        is StoryBlock.Grid -> Grid(b, modifier)
        is StoryBlock.MatchCard -> b.match?.let { m ->
            ScoreLineRow(m, modifier.then(margin), shape = RoundedCornerShape(Radii.tile), sharedFrom = FROM_READER, onClick = { onLeave { nav.openMatch(m.id, from = FROM_READER) } })
        }
        is StoryBlock.Article -> b.story?.let { s -> ArticleCard(s, { onOpenStory(s) }, modifier.then(margin)) }
        is StoryBlock.Video -> b.story?.let { s -> VideoCard(s, { web(s.webUrl) }, modifier.then(margin)) }
        is StoryBlock.Social -> SocialCard(b, { web(b.url) }, modifier.then(margin))
        is StoryBlock.Standings -> LinkCard(PlIcons.trophy, b.title, "Open the table", { onLeave { nav.openTable() } }, modifier.then(margin))
    }
}

@Composable
private fun Figure(url: String, caption: String?, modifier: Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = Reader.margin)) {
        NewsImage(url, Modifier.fillMaxWidth(), aspect = 16f / 9f, shape = RoundedCornerShape(Radii.tile), contentDescription = caption, requestWidth = 960)
        caption?.let { Text(it, style = PlTheme.typography.labelMedium, color = PlTheme.colors.caption, modifier = Modifier.padding(top = 8.dp)) }
    }
}

@Composable
private fun Grid(g: StoryBlock.Grid, modifier: Modifier) {
    val colors = PlTheme.colors
    val columns = (listOfNotNull(g.header) + g.rows).maxOf { it.size }
    val widths = remember(g) {
        (0 until columns).map { c ->
            val longest = (listOfNotNull(g.header) + g.rows).maxOf { it.getOrNull(c)?.length ?: 0 }
            (longest * 8 + 20).coerceIn(44, 200).dp
        }
    }
    Box(
        modifier.fillMaxWidth().padding(horizontal = Reader.margin).clip(RoundedCornerShape(Radii.tile)).background(colors.card),
    ) {
        Column(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
            g.header?.let { h ->
                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    widths.forEachIndexed { c, w -> Text(h.getOrNull(c).orEmpty(), style = PlTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = colors.onSurface, modifier = Modifier.width(w)) }
                }
            }
            g.rows.forEach { r ->
                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    widths.forEachIndexed { c, w -> Text(r.getOrNull(c).orEmpty(), style = PlTheme.typography.bodySmall, color = colors.onSurface, modifier = Modifier.width(w)) }
                }
            }
        }
    }
}

@Composable
private fun ArticleCard(s: Story, onClick: () -> Unit, modifier: Modifier) {
    val colors = PlTheme.colors
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Radii.tile)).background(colors.card)
            .clickable(role = Role.Button, onClickLabel = "Read", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "Read: ${s.title}" }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (s.image != null) {
            NewsImage(s.image, Modifier.size(96.dp, 72.dp), aspect = 4f / 3f, shape = RoundedCornerShape(Radii.smallTile), requestWidth = NewsSpec.THUMB_PX)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text("Read next", style = PlTheme.typography.labelMedium, color = colors.primary)
            Text(s.title, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun VideoCard(s: Story, onClick: () -> Unit, modifier: Modifier) {
    val colors = PlTheme.colors
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Radii.tile)).background(colors.card)
            .clickable(role = Role.Button, onClickLabel = "Watch", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "Video: ${s.title}" },
    ) {
        Box {
            NewsImage(s.image, Modifier.fillMaxWidth(), aspect = 16f / 9f, shape = RoundedCornerShape(topStart = Radii.tile, topEnd = Radii.tile), requestWidth = 960)
            PlayMedallion(Modifier.align(Alignment.Center))
            s.durationSeconds?.let { DurationPill(it, Modifier.align(Alignment.BottomEnd).padding(10.dp)) }
        }
        Text(s.title, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(14.dp))
    }
}

@Composable
private fun SocialCard(b: StoryBlock.Social, onClick: () -> Unit, modifier: Modifier) {
    val colors = PlTheme.colors
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Radii.tile)).background(colors.card)
            .clickable(role = Role.Button, onClickLabel = "Open on ${b.network}", onClick = onClick)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(b.network, style = PlTheme.typography.labelLarge, color = colors.primary)
            b.author?.let { Text("  ·  $it", style = PlTheme.typography.labelMedium, color = colors.caption, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        b.text?.let { Text(it, style = PlTheme.typography.bodyMedium, color = colors.onSurface, maxLines = 6, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp)) }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (b.network == "YouTube") "Watch on YouTube" else "View on ${b.network}", style = PlTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            PlIcon(PlIcons.openInNew, null, size = 16.dp, tint = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun LinkCard(icon: Int, title: String, action: String, onClick: () -> Unit, modifier: Modifier) {
    val colors = PlTheme.colors
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(Radii.tile)).background(colors.card)
            .clickable(role = Role.Button, onClickLabel = action, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).background(colors.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
            PlIcon(icon, null, size = 20.dp, tint = colors.onPrimaryContainer)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = PlTheme.typography.titleSmall, color = colors.onSurface)
            Text(action, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        PlIcon(PlIcons.chevronRight, null, size = 20.dp, tint = colors.caption)
    }
}

/** "In this story" (design.md 3.9): clubs (crest 20 + short name), matches (ScoreBug chips) and players (face). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InThisStory(page: StoryPage, onLeave: (() -> Unit) -> Unit, modifier: Modifier) {
    val nav = LocalNavigator.current
    val colors = PlTheme.colors
    val clubs = remember(page.story) { page.story.clubIds.filter { it in currentClubIds }.distinct().take(6).map { Clubs.get(it) } }
    if (clubs.isEmpty() && page.matches.isEmpty() && page.players.isEmpty()) return
    Column(modifier.fillMaxWidth().padding(horizontal = Reader.margin).padding(top = 32.dp)) {
        Text("In this story", style = PlTheme.typography.titleMedium, color = colors.onSurface, modifier = Modifier.semantics { heading() })
        FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            page.matches.forEach { m: Match ->
                Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) { ScoreBugMini(m, onClick = { onLeave { nav.openMatch(m.id, from = FROM_READER_CHIPS) } }, sharedFrom = FROM_READER_CHIPS) }
            }
            clubs.forEach { c ->
                AssistChip(
                    onClick = { onLeave { nav.openClub(c.id, from = FROM_READER_CHIPS) } },
                    label = { Text(c.shortName) },
                    leadingIcon = {
                        ClubCrest(c, 20.dp, clickable = false, contentDescription = null, sharedKey = com.plbox.app.ui.nav.SharedKeys.clubCrest(c.id, FROM_READER_CHIPS))
                    },
                    modifier = Modifier.testTag("club-row"),
                    colors = AssistChipDefaults.assistChipColors(containerColor = colors.surface),
                )
            }
            page.players.forEach { p: PlayerRef ->
                val club = p.clubId?.let { Clubs.get(it) }
                AssistChip(
                    onClick = { onLeave { nav.openPlayer(p.id, from = FROM_READER_CHIPS, hint = PlayerHint(p.clubId, p.shirt, p.name.display)) } },
                    label = { Text(Format.full(p.name)) },
                    leadingIcon = {
                        PlayerAvatar(p.id, AvatarSize.XS, club?.palette, shirt = p.shirt, name = p.name, clickable = false, contentDescription = null, sharedFrom = FROM_READER_CHIPS)
                    },
                    modifier = Modifier.testTag("player-row"),
                    colors = AssistChipDefaults.assistChipColors(containerColor = colors.surface),
                )
            }
        }
    }
}

/** The volt "Open on …" button (only one volt fill on the sheet) and Share. */
@Composable
private fun Actions(s: Story, web: (String) -> Unit, modifier: Modifier) {
    val colors = PlTheme.colors
    val context = LocalContext.current
    val (label, url) = when {
        s.kind == StoryKind.Link && s.hotlink != null -> "Open on ${s.linkHost ?: "the club site"}" to s.hotlink
        s.kind == StoryKind.Video -> "Watch on premierleague.com" to s.webUrl
        else -> "Open on premierleague.com" to s.webUrl
    }
    Row(
        modifier.fillMaxWidth().padding(horizontal = Reader.margin).padding(top = 28.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Button(
            onClick = { web(url) },
            modifier = Modifier.weight(1f).height(52.dp).testTag("open-web"),
            colors = ButtonDefaults.buttonColors(containerColor = colors.volt, contentColor = colors.onVolt),
        ) {
            PlIcon(PlIcons.openInNew, null, size = 18.dp)
            Spacer(Modifier.width(8.dp))
            Text(label, style = PlTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        OutlinedIconButton(onClick = { Browser.share(context, s.title, url) }, modifier = Modifier.size(52.dp)) {
            PlIcon(PlIcons.share, "Share")
        }
    }
}

/** The photo settles from 104 % as it fades in (in place of the list → sheet shared element). */
@Composable
private fun Modifier.settle(): Modifier {
    val reduced = rememberReducedMotion()
    var done by rememberSaveable { mutableStateOf(reduced) }
    val p = remember { Animatable(if (done) 1f else 0f) }
    val spec = PlTheme.motion.slowSpatialSpec<Float>()
    LaunchedEffect(Unit) {
        if (done) return@LaunchedEffect
        p.animateTo(1f, spec)
        done = true
    }
    return graphicsLayer {
        val v = p.value
        val s = 1.04f - 0.04f * v
        scaleX = s
        scaleY = s
        alpha = (v * 1.5f).coerceIn(0f, 1f)
    }
}
