package com.plbox.app.ui.news

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.plbox.app.data.StoryLink
import com.plbox.app.model.NewsItem
import com.plbox.app.model.NewsKind
import com.plbox.app.model.Story
import com.plbox.app.model.StoryKind
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.launch

/** One story to show: [preview] draws the header at once while the rest loads. */
data class StoryRequest(val id: Long, val video: Boolean, val preview: Story?)

/**
 * The Story sheet's state (design.md 3.9). Any screen can show stories:
 * ```
 * val stories = rememberStorySheetState()
 * StorySheetHost(stories)
 * val open = stories.opener()
 * … NewsRow(story, shape, onOpen = open)    // or open(newsItem.toPreview()) for a model.NewsItem
 * ```
 * Stories linked from inside a story open on a stack within the sheet; back returns to the previous one.
 */
@Stable
class StorySheetState internal constructor() {
    internal val stack = mutableStateListOf<StoryRequest>()
    val isOpen: Boolean get() = stack.isNotEmpty()

    /** Opens [story]; a pointer to another PL story opens that story (use [opener] to also route match pointers). */
    fun open(story: Story) {
        stack.clear()
        stack += request(story)
    }

    /** Opens a `model.NewsItem` (Today, Club and Match lists); the body is fetched by id. */
    fun open(item: NewsItem) = open(item.toPreview())

    internal fun push(story: Story) {
        val next = request(story)
        if (stack.lastOrNull()?.id == next.id) return
        stack += next
    }

    private fun request(story: Story): StoryRequest = when (val p = story.pointer()) {
        is StoryLink.News -> StoryRequest(p.id, false, null)
        is StoryLink.Video -> StoryRequest(p.id, true, null)
        else -> StoryRequest(story.id, story.kind == StoryKind.Video, story)
    }

    internal fun pop() {
        if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
    }

    fun close() = stack.clear()
}

@Composable
fun rememberStorySheetState(): StorySheetState = remember { StorySheetState() }

/**
 * The shell's story sheet (AppShell provides it and hosts it above every screen), so Today, Club and the Match
 * centre open CONTENT items in the native reader rather than the browser. Null outside the shell.
 */
val LocalStories = staticCompositionLocalOf<StorySheetState?> { null }

/**
 * The tap action for a `model.NewsItem` anywhere in the app: the shell's story sheet (a pointer to a match opens the
 * Match centre instead), or the item's web page when there is no sheet.
 */
@Composable
fun rememberNewsOpener(): (NewsItem) -> Unit {
    val stories = LocalStories.current
    val nav = LocalNavigator.current
    val uri = LocalUriHandler.current
    return remember(stories, nav, uri) {
        { n ->
            val story = n.toPreview()
            when {
                stories == null -> { runCatching { uri.openUri(n.url) }; Unit }
                else -> (story.pointer() as? StoryLink.Match)?.let { nav.openMatch(it.id) } ?: stories.open(story)
            }
        }
    }
}

/**
 * The tap action for story lists: opens the sheet, except for a pointer to a match ("Man City v Leeds: Team news,
 * form guide, past meetings" links to the match page), which opens the Match centre instead.
 */
@Composable
fun StorySheetState.opener(): (Story) -> Unit {
    val nav = LocalNavigator.current
    return remember(this, nav) { { s -> (s.pointer() as? StoryLink.Match)?.let { nav.openMatch(it.id) } ?: open(s) } }
}

/**
 * Where a body-less PL item really points (CONTENT "pointer" items: a team-news teaser whose hotlink is the match
 * page, a predicted line-up whose hotlink is a section of the round's article), or null when the item is a story
 * in its own right.
 */
fun Story.pointer(): StoryLink? {
    if (hasBody) return null
    val link = hotlink?.let(StoryLink::of) ?: return null
    return when (link) {
        is StoryLink.News -> link.takeIf { it.id != id }
        is StoryLink.Video -> link.takeIf { it.id != id }
        is StoryLink.Match -> link
        else -> null
    }
}

/** A header-only Story from a list item, so the sheet draws at once. */
fun NewsItem.toPreview(): Story = Story(
    id = id,
    kind = if (kind == NewsKind.Video) StoryKind.Video else StoryKind.Article,
    title = title,
    summary = summary,
    published = published,
    image = image,
    imageAlt = null,
    author = null,
    durationSeconds = durationSeconds,
    webUrl = if (kind == NewsKind.Video) "https://www.premierleague.com/en/video/$id" else "https://www.premierleague.com/en/news/$id",
    hotlink = url,
    body = null,
    clubIds = clubIds,
    matchIds = matchIds,
    playerIds = emptyList(),
    tags = emptyList(),
)

/**
 * The Story sheet: a full-height `ModalBottomSheet` holding the native reader. The photo cannot fly into it from
 * the list (the sheet is its own window), so the reader's photo settles in and its text rises on open instead.
 * Nested stories slide in from the end and back out on back.
 */
@Composable
fun StorySheetHost(state: StorySheetState) {
    if (!state.isOpen) return
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val reduced = rememberReducedMotion()
    val colors = PlTheme.colors
    fun dismiss(then: () -> Unit = {}) {
        scope.launch { sheet.hide() }.invokeOnCompletion { state.close(); then() }
    }
    ModalBottomSheet(
        onDismissRequest = { state.close() },
        sheetState = sheet,
        dragHandle = null,
        // The reader draws its own surface below the status bar (corners 28 = the photo's).
        containerColor = Color.Transparent,
        shape = RectangleShape,
        tonalElevation = 0.dp,
        contentWindowInsets = { WindowInsets(0) },
    ) {
        BackHandler(enabled = state.stack.size > 1) { state.pop() }
        val depth = state.stack.size
        val top = state.stack.lastOrNull() ?: return@ModalBottomSheet
        val spatial = PlTheme.motion.defaultSpatialSpec<IntOffset>()
        val effects = PlTheme.motion.defaultEffectsSpec<Float>()
        AnimatedContent(
            targetState = top to depth,
            contentKey = { it.first.id },
            transitionSpec = {
                val forward = targetState.second >= initialState.second
                if (reduced) ContentTransform(EnterTransition.None, ExitTransition.None)
                else (slideInHorizontally(spatial) { w -> if (forward) w / 4 else -w / 4 } + fadeIn(effects)) togetherWith
                    (slideOutHorizontally(spatial) { w -> if (forward) -w / 6 else w / 6 } + fadeOut(effects))
            },
            label = "story",
        ) { (request, d) ->
            StoryPane(
                request = request,
                canGoBack = d > 1,
                onBack = state::pop,
                onLeave = { go -> dismiss(go) },
                onOpenStory = state::push,
            )
        }
    }
}
