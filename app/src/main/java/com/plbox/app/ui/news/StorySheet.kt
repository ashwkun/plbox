package com.plbox.app.ui.news

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapTo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Velocity
import com.plbox.app.ui.nav.LocalNavAnimatedScope
import com.plbox.app.ui.nav.SharedKeys
import kotlin.math.roundToInt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.IntOffset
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
data class StoryRequest(val id: Long, val video: Boolean, val preview: Story?, val from: String? = null) {
    /** The photo flying from the list into the reader's hero (and back), or null. */
    val photoKey: Any? get() = SharedKeys.newsPhoto(id, from)
}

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

    /** Plays a video story in-app (the shell sets it to its media overlay); true when it took the story. */
    var player: ((Story, String?) -> Boolean)? = null

    /**
     * Opens [story]; a pointer to another PL story opens that story (use [opener] to also route match pointers).
     * [from]: the list's shared-element origin, so its photo flies into the reader.
     */
    fun open(story: Story, from: String? = null) {
        // E6: a PL video with a stream plays in-app (the shell's media overlay) instead of the sheet.
        if (player?.invoke(story, from) == true) return
        stack.clear()
        stack += request(story).let { if (it.id == story.id) it.copy(from = from) else it }
    }

    /** Opens a `model.NewsItem` (Today, Club and Match lists); the body is fetched by id. */
    fun open(item: NewsItem, from: String? = null) = open(item.toPreview(), from)

    /** True while the sheet shows the story whose list photo has [key] (the first story of the stack). */
    fun showsPhoto(key: Any): Boolean = stack.firstOrNull()?.photoKey == key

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
    val open = rememberNewsOpenerFrom()
    return remember(open) { { n -> open(n, null) } }
}

/** [rememberNewsOpener] with the list's shared-element origin, so the photo flies into the reader. */
@Composable
fun rememberNewsOpenerFrom(): (NewsItem, String?) -> Unit {
    val stories = LocalStories.current
    val nav = LocalNavigator.current
    val uri = LocalUriHandler.current
    return remember(stories, nav, uri) {
        { n, from ->
            val story = n.toPreview()
            when {
                stories == null -> { runCatching { uri.openUri(n.url) }; Unit }
                else -> (story.pointer() as? StoryLink.Match)?.let { nav.openMatch(it.id, from = from) } ?: stories.open(story, from)
            }
        }
    }
}

/**
 * The tap action for story lists: opens the sheet, except for a pointer to a match ("Man City v Leeds: Team news,
 * form guide, past meetings" links to the match page), which opens the Match centre instead.
 */
@Composable
fun StorySheetState.opener(from: String? = null): (Story) -> Unit {
    val nav = LocalNavigator.current
    return remember(this, nav, from) { { s -> (s.pointer() as? StoryLink.Match)?.let { nav.openMatch(it.id, from = from) } ?: open(s, from) } }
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
    streamUrl = streamUrl,
)

private enum class SheetAnchor { Open, Hidden }

/**
 * The Story sheet (A26): an in-hierarchy sheet over the shell (inside its SharedTransitionLayout), so the list
 * photo flies into the reader's hero and back. A scrim behind it (tap to close); drag the sheet down (or pull the
 * reader down at its top) to dismiss, on an [AnchoredDraggableState]; predictive back scrubs it down and closes on
 * commit; a nested story pops first. Leaving for a Match, Club or Player navigates at once while the sheet hides.
 * Nested stories slide in from the end and back out on back.
 */
@Composable
fun StorySheetHost(state: StorySheetState) {
    val reduced = rememberReducedMotion()
    val colors = PlTheme.colors
    val scope = rememberCoroutineScope()
    val open = state.isOpen
    // What to draw while the sheet hides after close() emptied the stack.
    val kept = remember { arrayOfNulls<StoryRequest>(1) }
    val keptDepth = remember { intArrayOf(0) }
    val keptFlying = remember { booleanArrayOf(false) }
    state.stack.lastOrNull()?.let { kept[0] = it; keptDepth[0] = state.stack.size }
    state.stack.firstOrNull()?.let { keptFlying[0] = it.photoKey != null }
    val drag = remember { AnchoredDraggableState(SheetAnchor.Open) }
    var heightPx by remember { mutableIntStateOf(0) }
    val settle = PlTheme.motion.defaultSpatialSpec<Float>()
    fun dragged(): Float = drag.offset.takeIf { !it.isNaN() } ?: 0f
    LaunchedEffect(drag) {
        snapshotFlow { drag.settledValue }.collect { if (it == SheetAnchor.Hidden && state.isOpen) state.close() }
    }
    LaunchedEffect(open) { if (open && drag.settledValue != SheetAnchor.Open) drag.snapTo(SheetAnchor.Open) }

    val spatial = PlTheme.motion.defaultSpatialSpec<IntOffset>()
    val effects = PlTheme.motion.defaultEffectsSpec<Float>()
    val fast = PlTheme.motion.fastEffectsSpec<Float>()
    AnimatedVisibility(visible = open, enter = fadeIn(effects), exit = fadeOut(fast)) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (heightPx == 0) 1f else 1f - (dragged() / heightPx).coerceIn(0f, 1f) }
                .background(colors.scrim.copy(alpha = 0.45f))
                .pointerInput(state) { detectTapGestures { state.close() } }
                .testTag("story-scrim"),
        )
    }
    AnimatedVisibility(
        visible = open,
        enter = when {
            reduced -> EnterTransition.None
            // With a photo flying in, the sheet fades up under it; otherwise it slides up.
            keptFlying[0] -> fadeIn(effects)
            else -> slideInVertically(spatial) { it }
        },
        exit = when {
            reduced -> ExitTransition.None
            keptFlying[0] -> fadeOut(effects)
            else -> slideOutVertically(spatial) { it } + fadeOut(fast)
        },
    ) {
        val sheetScope = this
        val nested = remember(drag) { sheetScroll(drag) }
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged {
                    heightPx = it.height
                    drag.updateAnchors(DraggableAnchors { SheetAnchor.Open at 0f; SheetAnchor.Hidden at it.height.toFloat() })
                }
                .offset { IntOffset(0, dragged().roundToInt()) }
                .nestedScroll(nested)
                .anchoredDraggable(drag, Orientation.Vertical),
        ) {
            val depth = keptDepth[0]
            BackHandler(enabled = open && state.stack.size > 1) { state.pop() }
            PredictiveBackHandler(enabled = open && state.stack.size <= 1) { events ->
                try {
                    events.collect { e -> drag.dispatchRawDelta(e.progress * heightPx * BACK_SCRUB - dragged()) }
                    state.close()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    scope.launch { drag.animateTo(SheetAnchor.Open, settle) }
                    throw e
                }
            }
            val top = (state.stack.lastOrNull() ?: kept[0]) ?: return@Box
            CompositionLocalProvider(LocalNavAnimatedScope provides sheetScope) {
                AnimatedContent(
                    targetState = top to (if (open) state.stack.size else depth),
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
                        // Navigate at once; the sheet hides over the new screen.
                        onLeave = { go -> state.close(); go() },
                        onOpenStory = state::push,
                    )
                }
            }
        }
    }
}

/** How far (of the sheet's height) predictive back drags the sheet before it commits. */
private const val BACK_SCRUB = 0.3f

/** The reader's scroll drags the sheet: pulling down at the top moves it, flings settle it open or closed. */
private fun sheetScroll(drag: AnchoredDraggableState<SheetAnchor>): NestedScrollConnection = object : NestedScrollConnection {
    private fun offset() = drag.offset.takeIf { !it.isNaN() } ?: 0f

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        val dy = available.y
        return if (dy < 0f && source == NestedScrollSource.UserInput && offset() > 0f) Offset(0f, drag.dispatchRawDelta(dy)) else Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (source == NestedScrollSource.UserInput && available.y > 0f) Offset(0f, drag.dispatchRawDelta(available.y)) else Offset.Zero

    override suspend fun onPreFling(available: Velocity): Velocity =
        if (available.y < 0f && offset() > 0f) { drag.settle(available.y); available } else Velocity.Zero

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        if (offset() > 0f) { drag.settle(available.y); available } else Velocity.Zero
}
