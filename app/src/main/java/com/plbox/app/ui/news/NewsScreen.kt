package com.plbox.app.ui.news

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.R
import com.plbox.app.app
import com.plbox.app.model.Clubs
import com.plbox.app.model.Match
import com.plbox.app.model.Story
import com.plbox.app.ui.Load
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.components.StaleBanner
import com.plbox.app.ui.components.entrance
import com.plbox.app.ui.feedViewModel
import com.plbox.app.ui.nav.AlertsAction
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.nav.OnReselect
import com.plbox.app.ui.nav.RootScaffold
import com.plbox.app.ui.nav.SearchAction
import com.plbox.app.ui.nav.Tab
import com.plbox.app.ui.nav.rememberRootScroll
import com.plbox.app.ui.nav.rootPadding
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.graphicsLayer
import com.plbox.app.ui.components.plAnimateItem

/**
 * The News tab (design.md 3.9, content.md 5.5), route `news`. Stories open in the Story sheet (D7), not a route.
 *
 * Fixed signature (the shell calls it): no arguments.
 *
 * Top to bottom: FilterChips (Latest | one per followed club | Video); on Latest, "Your clubs" first (the newest
 * stories across the followed clubs' feeds); then the NewsHero, NewsRow, NewsRow, NewsCard … with the Video strip
 * after the third item, and "Load more" (one CONTENT page further back) with "Showing the latest N". Every item opens
 * the native reader in the Story sheet.
 */
@Composable
fun NewsScreen() {
    val context = LocalContext.current
    val vm = feedViewModel { NewsViewModel(context.app) }
    val settings = LocalSettings.current
    val main = settings.main
    val followed = remember(settings.followed, main) {
        settings.followed.filter { it in currentClubIds }
            .sortedWith(compareBy<String>({ it != main }, { Clubs.get(it).shortName }))
    }

    var filterKey by rememberSaveable { mutableStateOf(NewsFilter.Latest.key) }
    val filter = remember(filterKey, followed) {
        NewsFilter.parse(filterKey).let { if (it is NewsFilter.Club && it.id !in followed) NewsFilter.Latest else it }
    }
    var pages by rememberSaveable(filter.key) { mutableIntStateOf(1) }
    val feed = remember(filter, pages) { vm.list(filter, pages) }
    val previous = remember(filter, pages) { if (pages > 1) vm.list(filter, pages - 1) else null }
    val current by feed.state.collectAsStateWithLifecycle()
    val before = previous?.state?.collectAsStateWithLifecycle()?.value
    val loaded = current.value ?: before?.value
    // A filter switch keeps the last list on screen, dimmed to 0.6, until the new one lands; then animateItem diffs
    // it into the new list (A27). The skeleton is for the very first load only.
    val last = remember { arrayOfNulls<NewsPage>(1) }
    if (loaded != null) last[0] = loaded
    val page = loaded ?: last[0]?.takeIf { !current.failed }
    val switching = loaded == null && page != null
    val dim by androidx.compose.animation.core.animateFloatAsState(
        if (switching) 0.6f else 1f, PlTheme.motion.defaultEffectsSpec(), label = "newsSwitch",
    )
    val loadingMore = pages > 1 && current.value == null && !current.failed

    val showYourClubs = filter == NewsFilter.Latest && followed.isNotEmpty()
    val yourFeed = remember(followed, showYourClubs) { if (showYourClubs) vm.yourClubs(followed.toSet()) else null }
    val yours = yourFeed?.state?.collectAsStateWithLifecycle()?.value
    val videos by vm.videos.state.collectAsStateWithLifecycle()
    val matches by vm.matches.state.collectAsStateWithLifecycle()

    // The shell's sheet (over the bottom bar, inside the shared-transition layout); a local one outside the shell.
    val shellStories = LocalStories.current
    val stories = shellStories ?: rememberStorySheetState()
    val open = stories.opener(FROM_NEWS)
    val scroll = rememberRootScroll()
    OnReselect(Tab.News) { scroll.toTop() }

    // The entrance plays for the first content only; later refreshes and filters just animate their items.
    var firstLoad by rememberSaveable { mutableStateOf(true) }
    val motion = com.plbox.app.ui.theme.motionScale()
    LaunchedEffect(page != null) {
        if (page != null && firstLoad) {
            delay((ENTRANCE_WINDOW_MS * motion).toLong())
            firstLoad = false
        }
    }

    val yourIds = remember(yours?.value) { yours?.value?.map { it.id }?.toSet().orEmpty() }
    val withStrip = filter == NewsFilter.Latest && !videos.value.isNullOrEmpty()
    val slots = remember(page?.items, yourIds, withStrip) {
        page?.items?.let { items -> NewsLayout.plan(items.filter { it.id !in yourIds }, withStrip) }
    }
    val refreshing = current.refreshing || yours?.refreshing == true

    RootScaffold(
        title = "News",
        subtitle = "Premier League",
        actions = { SearchAction(); AlertsAction() },
        scroll = scroll,
        banner = if (current.stale) ({ StaleBanner(current.updatedAt) }) else null,
    ) { padding ->
        val pull = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { vm.refresh() },
            state = pull,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                PullToRefreshDefaults.LoadingIndicator(
                    state = pull,
                    isRefreshing = refreshing,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = padding.calculateTopPadding()),
                )
            },
        ) {
            LazyColumn(state = scroll.list, contentPadding = rootPadding(padding), modifier = Modifier.fillMaxSize()) {
                item("filters", contentType = "filters") {
                    Filters(filter, followed, onSelect = { filterKey = it.key })
                }
                if (showYourClubs) yourClubsSection(yours, matches.value, firstLoad, open)
                val items = page?.items
                when {
                    items == null && current.failed -> item("error", contentType = "error") {
                        ErrorCard(current.error ?: "Couldn't load the news", { feed.refresh() }, Modifier.padding(horizontal = Space.screen))
                    }
                    items == null -> listSkeleton()
                    items.isEmpty() -> item("empty", contentType = "empty") {
                        val text = when (filter) {
                            is NewsFilter.Club -> "No recent stories about ${Clubs.get(filter.id).shortName}"
                            NewsFilter.Video -> "No new videos"
                            NewsFilter.Latest -> "No new stories"
                        }
                        EmptyState(if (filter == NewsFilter.Video) R.drawable.ic_play_arrow else R.drawable.ic_newspaper, text)
                    }
                    else -> {
                        if (showYourClubs && !yours?.value.isNullOrEmpty()) {
                            item("latest-header", contentType = "header") { SectionHeader("Latest") }
                        }
                        slotsSection(slots.orEmpty(), videos.value.orEmpty(), matches.value, firstLoad, open, dim = { dim })
                        footer(items.size, page.exhausted, loadingMore, onMore = { pages += 1 })
                    }
                }
            }
        }
    }
    if (shellStories == null) StorySheetHost(stories)
}

/** Shared-element origin of News list photos (A26). */
internal const val FROM_NEWS = "news"
private const val ENTRANCE_WINDOW_MS = 900L

/** Latest | followed clubs (crest 20 + short name) | Video, single select; the selected chip is kept in view. */
@Composable
private fun Filters(selected: NewsFilter, followed: List<String>, onSelect: (NewsFilter) -> Unit) {
    val colors = PlTheme.colors
    val all = remember(followed) { listOf<NewsFilter>(NewsFilter.Latest) + followed.map { NewsFilter.Club(it) } + NewsFilter.Video }
    val state = rememberLazyListState()
    LaunchedEffect(selected) {
        val i = all.indexOf(selected)
        val fully = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == i }
            ?.let { it.offset >= 0 && it.offset + it.size <= state.layoutInfo.viewportEndOffset }
        if (i >= 0 && fully != true) state.animateScrollToItem((i - 1).coerceAtLeast(0))
    }
    LazyRow(
        state = state,
        contentPadding = PaddingValues(horizontal = Space.screen),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        modifier = Modifier.fillMaxWidth().padding(top = Space.xs, bottom = Space.l),
    ) {
        items(all, key = { it.key }) { f ->
            val club = (f as? NewsFilter.Club)?.let { Clubs.get(it.id) }
            com.plbox.app.ui.components.PlFilterChip(
                selected = f == selected,
                onClick = { onSelect(f) },
                label = when (f) {
                    NewsFilter.Latest -> "Latest"
                    NewsFilter.Video -> "Video"
                    is NewsFilter.Club -> club!!.shortName
                },
                leading = club?.let { c -> { ClubCrest(c, 20.dp, clickable = false, contentDescription = null, sharedKey = null) } },
                modifier = Modifier.testTag("news-filter-${f.key}"),
            )
        }
    }
}

/** "Your clubs" (content.md 5.5): up to four of the newest stories across the followed clubs, first in every state. */
private fun LazyListScope.yourClubsSection(
    yours: Load<List<Story>>?,
    matches: Map<String, Match>?,
    play: Boolean,
    onOpen: (Story) -> Unit,
) {
    val list = yours?.value
    when {
        list == null && yours?.loading != false -> {
            item("yours-header", contentType = "header") { SectionHeader("Your clubs", top = 0.dp) }
            items(2, key = { "yours-skel-$it" }, contentType = { "row-skeleton" }) { i ->
                NewsRowSkeleton(groupShape(i, 2), Modifier.padding(horizontal = Space.screen).padding(bottom = Space.groupGap))
            }
        }
        !list.isNullOrEmpty() -> {
            item("yours-header", contentType = "header") { SectionHeader("Your clubs", top = 0.dp) }
            itemsIndexed(list, key = { _, s -> "y:${s.id}" }, contentType = { _, _ -> "row" }) { i, s ->
                NewsRow(
                    s,
                    groupShape(i, list.size),
                    onOpen,
                    Modifier.padding(horizontal = Space.screen).padding(bottom = Space.groupGap).animateItem().entrance(i, play),
                    matches,
                )
            }
        }
        else -> Unit
    }
}

private fun LazyListScope.slotsSection(
    slots: List<NewsSlot>,
    videos: List<Story>,
    matches: Map<String, Match>?,
    play: Boolean,
    onOpen: (Story) -> Unit,
    dim: () -> Float = { 1f },
) {
    itemsIndexed(slots, key = { _, s -> s.key }, contentType = { _, s -> s::class.simpleName }) { i, slot ->
        val base = plAnimateItem().graphicsLayer { alpha = dim() }.entrance(i, play)
        when (slot) {
            is NewsSlot.Hero -> NewsHero(slot.story, onOpen, base.padding(horizontal = Space.screen).padding(bottom = Space.cardGap))
            is NewsSlot.Row -> NewsRow(
                slot.story,
                groupShape(slot.index, slot.count),
                onOpen,
                base.padding(horizontal = Space.screen).padding(bottom = if (slot.index == slot.count - 1) Space.cardGap else Space.groupGap),
                matches,
            )
            is NewsSlot.Card -> NewsCard(slot.story, onOpen, base.padding(horizontal = Space.screen).padding(bottom = Space.cardGap), matches)
            NewsSlot.Videos -> VideoStrip(videos, onOpen, base.padding(bottom = Space.cardGap))
        }
    }
}

/** The Video strip (design.md 3.9, A8): a HorizontalUncontainedCarousel of 280 dp tiles (8 dp apart): still, then title. */
@Composable
private fun VideoStrip(videos: List<Story>, onOpen: (Story) -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxWidth()) {
        SectionHeader("Videos", top = Space.m)
        val state = rememberCarouselState { videos.size }
        // Uncontained (A8, like the awards carousel): every item is a whole 280 dp still + title card and the next
        // one peeks, so no compressed item shows a still over an empty card body.
        androidx.compose.material3.carousel.HorizontalUncontainedCarousel(
            state = state,
            itemWidth = NewsSpec.tileW,
            itemSpacing = 8.dp,
            contentPadding = PaddingValues(horizontal = Space.screen),
            modifier = Modifier.fillMaxWidth().height(NewsSpec.tileH + VIDEO_CAPTION),
        ) { i ->
            VideoTile(videos[i], onOpen, Modifier.maskClip(RoundedCornerShape(Radii.card)))
        }
        Spacer(Modifier.height(Space.s))
    }
}

/** The title (2 lines of titleSmall) and running time under a video still. */
private val VIDEO_CAPTION = 80.dp

/** Skeleton (design.md 3.9): the hero and five rows. */
private fun LazyListScope.listSkeleton() {
    item("hero-skel", contentType = "hero-skeleton") {
        NewsHeroSkeleton(Modifier.padding(horizontal = Space.screen).padding(bottom = Space.cardGap))
    }
    items(5, key = { "row-skel-$it" }, contentType = { "row-skeleton" }) { i ->
        NewsRowSkeleton(groupShape(i, 5), Modifier.padding(horizontal = Space.screen).padding(bottom = Space.groupGap))
    }
}

/** "Load more" (one CONTENT page further back) and "Showing the latest N". */
private fun LazyListScope.footer(count: Int, exhausted: Boolean, loading: Boolean, onMore: () -> Unit) {
    item("footer", contentType = "footer") {
        Column(
            Modifier.fillMaxWidth().padding(top = Space.l).animateItem(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!exhausted) {
                Box(Modifier.height(48.dp), contentAlignment = Alignment.Center) {
                    if (loading) {
                        ContainedLoadingIndicator(Modifier.height(40.dp).width(40.dp))
                    } else {
                        FilledTonalButton(onClick = onMore, modifier = Modifier.height(40.dp).testTag("load-more")) { Text("Load more") }
                    }
                }
            }
            Text(
                "Showing the latest $count",
                style = PlTheme.typography.labelMedium,
                color = PlTheme.colors.caption,
                modifier = Modifier.padding(top = Space.s),
            )
        }
    }
}
