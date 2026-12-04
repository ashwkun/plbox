package com.plbox.app.ui.media

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import androidx.media3.ui.compose.state.rememberPresentationState
import com.plbox.app.PlboxApp
import com.plbox.app.data.ext.MediaHttp
import com.plbox.app.ui.components.NewsImage
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.nav.sharedElement
import com.plbox.app.ui.theme.PlTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import okhttp3.OkHttpClient

/** One PL video the overlay can play: [poster] is the exact image URL its tile showed (so it is already cached). */
data class PlayableVideo(
    val id: Long,
    val title: String,
    val streamUrl: String,
    val poster: String?,
    val durationSeconds: Int?,
    /** The tile's shared-element key: the player expands from it and collapses back into it. */
    val sharedKey: Any?,
)

/**
 * Whether the player loads its stream (false in render tests: the chrome draws over the poster, nothing is fetched).
 */
val LocalVideoLoads = staticCompositionLocalOf { true }

/** A Media3 ExoPlayer for HLS through the app's OkHttp client, with the generic User-Agent; media focus handled. */
@OptIn(UnstableApi::class)
fun hlsPlayer(context: Context, http: OkHttpClient): ExoPlayer {
    val data = OkHttpDataSource.Factory(http).setUserAgent(MediaHttp.USER_AGENT)
    val attributes = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()
    return ExoPlayer.Builder(context)
        .setMediaSourceFactory(HlsMediaSource.Factory(data))
        .setAudioAttributes(attributes, /* handleAudioFocus = */ true)
        .setHandleAudioBecomingNoisy(true)
        .build()
}

/**
 * The full-screen player (content.md E6): black, the 16:9 frame centred, expanded from the tile ([PlayableVideo.sharedKey],
 * a shared element in [animatedScope], the overlay's AnimatedVisibility). The poster shows first and the video
 * surface fades in over it at its first frame. Playback starts once the expand has finished, because the tap on the
 * tile asked for it; nothing ever plays in a list. Pauses when the app leaves the foreground; released on close.
 *
 * Chrome (tap the video to show or hide; hides itself 3 s into playback): close and title at the top, a large
 * play/pause in the middle, the scrubber with elapsed and total time and the sound toggle at the bottom. No
 * download or share.
 */
@Composable
fun VideoPlayerScreen(video: PlayableVideo, animatedScope: AnimatedVisibilityScope?, onClose: () -> Unit) {
    val context = LocalContext.current
    val loads = LocalVideoLoads.current
    val player = remember(video.streamUrl) {
        val http = (context.applicationContext as? PlboxApp)?.http ?: OkHttpClient()
        hlsPlayer(context, http)
    }
    DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(player, loads) {
        if (!loads) return@LaunchedEffect
        player.setMediaItem(MediaItem.Builder().setUri(video.streamUrl).setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8).build())
        player.prepare()
        // Start when the expand has landed (the shared element owns the frame until then).
        animatedScope?.let { s -> snapshotFlow { s.transition.isRunning }.first { !it } }
        player.playWhenReady = true
    }
    LifecycleResumeEffect(player) { onPauseOrDispose { player.pause() } }

    val presentation = rememberPresentationState(player)
    val surfaceAlpha by animateFloatAsState(if (presentation.coverSurface) 0f else 1f, PlTheme.motion.defaultEffectsSpec(), label = "surface")
    var chrome by remember { mutableStateOf(true) }
    val playPause = rememberPlayPauseButtonState(player)
    LaunchedEffect(chrome, playPause.showPlay) {
        if (chrome && !playPause.showPlay) { delay(3_000); chrome = false }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) { detectTapGestures { chrome = !chrome } }
            .semantics { contentDescription = "Video: ${video.title}" },
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(16f / 9f).sharedElement(video.sharedKey, animatedScope, RoundedCornerShape(16.dp))) {
            NewsImage(video.poster, Modifier.fillMaxSize(), aspect = 16f / 9f, contentDescription = null, handOff = false)
            PlayerSurface(player, Modifier.fillMaxSize().graphicsLayer { alpha = surfaceAlpha }, surfaceType = SURFACE_TYPE_TEXTURE_VIEW)
        }
        AnimatedVisibility(chrome, enter = fadeIn(PlTheme.motion.fastEffectsSpec()), exit = fadeOut(PlTheme.motion.fastEffectsSpec())) {
            PlayerChrome(video, player, playPause.showPlay, playPause.isEnabled || !loads, onPlayPause = playPause::onClick, onClose = onClose)
        }
    }
}

@Composable
private fun PlayerChrome(
    video: PlayableVideo,
    player: Player,
    showPlay: Boolean,
    enabled: Boolean,
    onPlayPause: () -> Unit,
    onClose: () -> Unit,
) {
    val scrim = Color.Black.copy(alpha = 0.45f)
    Box(Modifier.fillMaxSize().background(scrim)) {
        // Top: close and the title.
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) { PlIcon(PlIcons.back, "Close video", tint = Color.White) }
            Text(
                video.title,
                style = PlTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 16.dp),
            )
        }
        // Centre: play / pause, an 72 dp tonal circle.
        Box(
            Modifier
                .align(Alignment.Center)
                .size(72.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f))
                .clickable(enabled = enabled, role = Role.Button, onClickLabel = if (showPlay) "Play" else "Pause") { onPlayPause() },
            contentAlignment = Alignment.Center,
        ) {
            if (showPlay) PlIcon(PlIcons.play, "Play", size = 40.dp, tint = Color.White)
            else Icon(PauseIcon, "Pause", Modifier.size(40.dp), tint = Color.White)
        }
        // Bottom: scrubber, times, sound.
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Progress(player, video.durationSeconds)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Video · Premier League", style = PlTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                Spacer(Modifier.weight(1f))
                SoundToggle(player)
            }
        }
    }
}

/** Elapsed and total time over a scrubber, polled 4× a second while playing. */
@Composable
private fun Progress(player: Player, fallbackSeconds: Int?) {
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf((fallbackSeconds ?: 0) * 1000L) }
    var dragging by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(player) {
        while (true) {
            if (!dragging) position = player.currentPosition.coerceAtLeast(0)
            player.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.let { duration = it }
            delay(250)
        }
    }
    val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    Column {
        Slider(
            value = if (dragging) drag else fraction,
            onValueChange = { dragging = true; drag = it },
            onValueChangeFinished = {
                if (duration > 0) player.seekTo((drag * duration).toLong())
                position = (drag * duration).toLong()
                dragging = false
            },
            colors = SliderDefaults.colors(
                thumbColor = PlTheme.colors.volt,
                activeTrackColor = PlTheme.colors.volt,
                inactiveTrackColor = Color.White.copy(alpha = 0.3f),
            ),
            modifier = Modifier.fillMaxWidth().height(32.dp).semantics { contentDescription = "Seek" },
        )
        Row {
            Text(clock(if (dragging) (drag * duration).toLong() else position), style = PlTheme.typography.labelMedium, color = Color.White)
            Spacer(Modifier.weight(1f))
            Text(if (duration > 0) clock(duration) else "", style = PlTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun SoundToggle(player: Player) {
    var muted by remember { mutableStateOf(player.volume == 0f) }
    IconButton(onClick = { muted = !muted; player.volume = if (muted) 0f else 1f }) {
        Icon(if (muted) MutedIcon else SoundIcon, if (muted) "Sound off" else "Sound on", tint = Color.White)
    }
}

/** "1:05" or "1:02:03". */
internal fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

private fun icon(name: String, block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).path(fill = SolidColor(Color.White), pathBuilder = block).build()

private val PauseIcon = icon("pause") {
    moveTo(7f, 5f); lineTo(10f, 5f); lineTo(10f, 19f); lineTo(7f, 19f); close()
    moveTo(14f, 5f); lineTo(17f, 5f); lineTo(17f, 19f); lineTo(14f, 19f); close()
}

private val SoundIcon = icon("sound") {
    moveTo(4f, 9f); lineTo(8f, 9f); lineTo(13f, 4.5f); lineTo(13f, 19.5f); lineTo(8f, 15f); lineTo(4f, 15f); close()
    moveTo(15.5f, 8.2f); lineTo(16.9f, 7f); curveTo(19.4f, 9.6f, 19.4f, 14.4f, 16.9f, 17f); lineTo(15.5f, 15.8f); curveTo(17.4f, 13.8f, 17.4f, 10.2f, 15.5f, 8.2f); close()
}

private val MutedIcon = icon("muted") {
    moveTo(4f, 9f); lineTo(8f, 9f); lineTo(13f, 4.5f); lineTo(13f, 19.5f); lineTo(8f, 15f); lineTo(4f, 15f); close()
    moveTo(15.3f, 9.7f); lineTo(16.4f, 8.6f); lineTo(18.3f, 10.5f); lineTo(20.2f, 8.6f); lineTo(21.3f, 9.7f); lineTo(19.4f, 11.6f)
    lineTo(21.3f, 13.5f); lineTo(20.2f, 14.6f); lineTo(18.3f, 12.7f); lineTo(16.4f, 14.6f); lineTo(15.3f, 13.5f); lineTo(17.2f, 11.6f); close()
}
