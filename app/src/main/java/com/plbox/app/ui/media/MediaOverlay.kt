package com.plbox.app.ui.media

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.plbox.app.data.ext.MatchPhoto
import com.plbox.app.model.Images
import com.plbox.app.model.Story
import com.plbox.app.model.StoryKind
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.nav.SharedKeys
import com.plbox.app.ui.nav.StatusBarIcons
import com.plbox.app.ui.nav.sharedElement
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.launch

/** What the media overlay shows: a video, or a match's photos from one of them. */
sealed interface MediaRequest {
    data class Video(val video: PlayableVideo) : MediaRequest
    data class Photos(val photos: List<MatchPhoto>, val start: Int, val from: String?) : MediaRequest
}

/** Shared-element keys for media tiles (the `from` convention of [SharedKeys]: null never flies). */
object MediaKeys {
    fun photo(id: Long, from: String?): Any? = from?.let { "photo:$it:$id" }
    /** Videos share the news photo key, so News and Today video tiles expand into the player as they are. */
    fun video(id: Long, from: String?): Any? = SharedKeys.newsPhoto(id, from)
}

/**
 * The shell's media overlay (content.md E4 photo pager, E6 player): over every screen, inside the shell's
 * SharedTransitionLayout, so a tile's photo expands into it and collapses back into the tile.
 */
@Stable
class MediaOverlayState {
    var request by mutableStateOf<MediaRequest?>(null)
        private set

    /** The photo page on screen (photos only). */
    var page by mutableIntStateOf(0)
        internal set

    val isOpen: Boolean get() = request != null

    fun play(video: PlayableVideo) {
        request = MediaRequest.Video(video)
    }

    /** Opens the full-screen pager on [photos] at [index]; [from] is the tiles' shared-element origin. */
    fun photos(photos: List<MatchPhoto>, index: Int, from: String?) {
        if (photos.isEmpty()) return
        page = index.coerceIn(0, photos.lastIndex)
        request = MediaRequest.Photos(photos, page, from)
    }

    /** A PL video story with a stream plays here (true); anything else is the story sheet's (false). */
    fun playStory(story: Story, from: String?): Boolean {
        val url = story.streamUrl ?: return false
        if (story.kind != StoryKind.Video) return false
        play(
            PlayableVideo(
                id = story.id,
                title = story.title,
                streamUrl = url,
                poster = story.image?.let { Images.sized(it, VIDEO_POSTER_PX) },
                durationSeconds = story.durationSeconds,
                sharedKey = MediaKeys.video(story.id, from),
            ),
        )
        return true
    }

    fun close() {
        request = null
    }

    /** The shared key of what is on screen now: its tile hands its photo over ([LocalPhotoInSheet]). */
    fun showsPhoto(key: Any): Boolean = when (val r = request) {
        is MediaRequest.Video -> r.video.sharedKey == key
        is MediaRequest.Photos -> MediaKeys.photo(r.photos.getOrNull(page)?.id ?: -1, r.from) == key
        null -> false
    }

    companion object {
        /** News and Today list stills load at 960: the player's poster uses the same, already cached. */
        const val VIDEO_POSTER_PX = 960
    }
}

/** The shell's media overlay; null outside the shell (tiles then do nothing in-app). */
val LocalMediaOverlay = staticCompositionLocalOf<MediaOverlayState?> { null }

/**
 * The overlay: a black stage that fades in while the tapped tile's picture expands into place (a shared element
 * on the theme's defaultSpatial spec), and the reverse on close. Predictive back scrubs it: the stage shrinks
 * toward 88 % with rounding corners and the backdrop thins; releasing collapses it into the tile, cancelling
 * springs it back.
 */
@Composable
fun MediaOverlayHost(state: MediaOverlayState) {
    val reduced = rememberReducedMotion()
    val scope = rememberCoroutineScope()
    val open = state.isOpen
    // What to draw while the overlay leaves after close() cleared the request.
    val kept = remember { arrayOfNulls<MediaRequest>(1) }
    state.request?.let { kept[0] = it }
    val back = remember { Animatable(0f) }
    LaunchedEffect(open) { if (open) back.snapTo(0f) }
    val effects = PlTheme.motion.defaultEffectsSpec<Float>()
    val spring = PlTheme.motion.defaultSpatialSpec<Float>()
    AnimatedVisibility(
        visible = open,
        enter = if (reduced) EnterTransition.None else fadeIn(effects),
        exit = if (reduced) ExitTransition.None else fadeOut(effects),
    ) {
        val visibility: AnimatedVisibilityScope = this
        StatusBarIcons(light = true)
        PredictiveBackHandler(enabled = open) { events ->
            try {
                events.collect { e -> back.snapTo(e.progress) }
                state.close()
            } catch (e: kotlinx.coroutines.CancellationException) {
                scope.launch { back.animateTo(0f, spring) }
                throw e
            }
        }
        val request = state.request ?: kept[0] ?: return@AnimatedVisibility
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = 1f - 0.35f * back.value }
                .background(Color.Black),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = 1f - BACK_SHRINK * back.value
                        scaleX = s
                        scaleY = s
                        shape = RoundedCornerShape((28 * back.value).dp)
                        clip = back.value > 0f
                    },
            ) {
                when (request) {
                    is MediaRequest.Video -> VideoPlayerScreen(request.video, visibility, onClose = state::close)
                    is MediaRequest.Photos -> PhotoPager(state, request, visibility)
                }
            }
        }
    }
}

/** How far predictive back shrinks the stage before it commits. */
private const val BACK_SHRINK = 0.12f

/**
 * The full-screen photo pager (E4): swipe between the match's photos, pinch or double-tap to zoom (pan when zoomed;
 * the pager only swipes at 1×), tap to hide the chrome. The title, "3 of 8" and the source sit at the bottom. No
 * download or share: personal-use editorial photos.
 */
@Composable
private fun PhotoPager(state: MediaOverlayState, request: MediaRequest.Photos, animatedScope: AnimatedVisibilityScope) {
    val photos = request.photos
    val pager = rememberPagerState(initialPage = request.start) { photos.size }
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { state.page = it } }
    val zoomed = remember { mutableStateMapOf<Int, Boolean>() }
    var chrome by remember { mutableStateOf(true) }
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(
            pager,
            Modifier.fillMaxSize(),
            userScrollEnabled = zoomed[pager.currentPage] != true,
            beyondViewportPageCount = 1,
            key = { photos[it].id },
        ) { i ->
            val photo = photos[i]
            ZoomablePhoto(
                photo,
                // Only the page on screen is the shared element (the tile it came from, or the one swiped to).
                sharedKey = if (i == pager.currentPage) MediaKeys.photo(photo.id, request.from) else null,
                animatedScope = animatedScope,
                onZoom = { zoomed[i] = it },
                onTap = { chrome = !chrome },
            )
        }
        AnimatedVisibility(chrome, enter = fadeIn(PlTheme.motion.fastEffectsSpec()), exit = fadeOut(PlTheme.motion.fastEffectsSpec())) {
            Box(Modifier.fillMaxSize()) {
                IconButton(
                    onClick = state::close,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(4.dp),
                ) { PlIcon(PlIcons.back, "Close photos", tint = Color.White) }
                val photo = photos.getOrNull(pager.currentPage)
                if (photo != null) {
                    Column(
                        Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.55f))
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text(photo.title, style = PlTheme.typography.titleSmall, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Row(Modifier.padding(top = 4.dp)) {
                            Text("${pager.currentPage + 1} of ${photos.size}", style = PlTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
                            Spacer(Modifier.weight(1f))
                            Text("Photos · Premier League", style = PlTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomablePhoto(
    photo: MatchPhoto,
    sharedKey: Any?,
    animatedScope: AnimatedVisibilityScope,
    onZoom: (Boolean) -> Unit,
    onTap: () -> Unit,
) {
    val context = LocalContext.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    fun clamp(o: Offset): Offset {
        val maxX = size.width * (scale - 1f) / 2f
        val maxY = size.height * (scale - 1f) / 2f
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }
    fun set(s: Float, o: Offset) {
        scale = s.coerceIn(1f, MAX_ZOOM)
        offset = if (scale == 1f) Offset.Zero else clamp(o)
        onZoom(scale > 1f)
    }
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .pointerInput(photo.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pinch = event.changes.count { it.pressed } > 1
                        if (pinch || scale > 1f) {
                            set(scale * event.calculateZoom(), offset + event.calculatePan())
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(photo.id) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { at ->
                        if (scale > 1f) set(1f, Offset.Zero)
                        else set(DOUBLE_TAP_ZOOM, (Offset(size.width / 2f, size.height / 2f) - at) * (DOUBLE_TAP_ZOOM - 1f))
                    },
                )
            }
            .semantics { contentDescription = photo.title },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(photo.aspect.coerceIn(0.5f, 2.5f))
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        ) {
            Box(Modifier.fillMaxSize().sharedElement(sharedKey, animatedScope, RoundedCornerShape(16.dp))) {
                // The tile's rendition first (cached, so the expand never shows an empty frame), the sharp one over it.
                AsyncImage(photo.sized(PhotoSizes.TILE_PX), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                val sharp = remember(photo.id) { ImageRequest.Builder(context).data(photo.sized(PhotoSizes.FULL_PX)).crossfade(200).build() }
                AsyncImage(sharp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
    }
}

private const val MAX_ZOOM = 5f
private const val DOUBLE_TAP_ZOOM = 2.5f

/** CDN widths for match photos (the CDN needs `?width=`). */
object PhotoSizes {
    const val TILE_PX = 640
    const val FULL_PX = 1600
}
