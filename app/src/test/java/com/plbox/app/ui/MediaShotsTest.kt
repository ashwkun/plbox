package com.plbox.app.ui

import android.app.Activity
import android.graphics.Bitmap
import android.view.View
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import coil3.EventListener
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.svg.SvgDecoder
import com.plbox.app.PlboxApp
import com.plbox.app.data.ext.MatchPhoto
import com.plbox.app.data.ext.PhotoRules
import com.plbox.app.data.ext.PlPhotos
import com.plbox.app.data.ext.PlVideo
import com.plbox.app.data.ext.PlVideos
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.match.PressConferenceRow
import com.plbox.app.ui.match.ReactionVideos
import com.plbox.app.ui.media.LocalMediaOverlay
import com.plbox.app.ui.media.LocalVideoLoads
import com.plbox.app.ui.media.MediaOverlayHost
import com.plbox.app.ui.media.MediaOverlayState
import com.plbox.app.ui.media.playable
import com.plbox.app.ui.nav.LocalSharedTransitionScope
import com.plbox.app.ui.nav.StatusBarIcons
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * [ShotsTest] for the media overlay and tiles (content.md E4, E6), which no deep link starts at. Real replay data:
 * - `video:<clubId>:<videoId>` — the full-screen player (E6) on one of the club's PL videos, as it stands the moment
 *   the expand lands: poster, chrome, paused at 0:00 (the stream is not fetched in a render: [LocalVideoLoads]);
 * - `photos:<matchId>:<index>` — the photo pager (E4) on the match's Summary carousel, opened at [index];
 * - `media-tiles:<clubId>` — the E6 tiles as the Preview's Reading block and the Summary's reaction block draw them,
 *   on the club's real videos. A component sheet: the PL published no press conference or reaction video for the
 *   recorded match, so no replay scene shows these tiles in place.
 *
 * Same system properties as ShotsTest; off unless `plbox.shots` is set. Run it on its own (ShotsTest can't start
 * these screens):
 * ```
 * ./gradlew :app:testDebugUnitTest --tests '*MediaShotsTest*' -Dplbox.shots=/tmp/shots \
 *     -Dplbox.screens=video:6:4756727,photos:2645324:0,media-tiles:6 -Dplbox.scenes=ft -Dplbox.insets=true
 * ```
 */
@OptIn(ExperimentalCoroutinesApi::class, DelicateCoilApi::class, ExperimentalSharedTransitionApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class MediaShotsTest(private val shot: ShotsTest.Shot) {

    @Suppress("DEPRECATION")
    private val compose = createComposeRule()

    private val canvas = TestRule { base, _: Description ->
        object : Statement() {
            override fun evaluate() {
                java.nio.ByteBuffer.allocate(1); java.nio.ShortBuffer.allocate(1); java.nio.IntBuffer.allocate(1)
                java.nio.LongBuffer.allocate(1); java.nio.FloatBuffer.allocate(1); java.nio.DoubleBuffer.allocate(1)
                java.nio.CharBuffer.allocate(1)
                Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
                    copyPixelsToBuffer(java.nio.ByteBuffer.allocate(4))
                    copyPixelsFromBuffer(java.nio.ByteBuffer.allocate(4))
                    recycle()
                }
                // A phone's height: the overlay is a full-screen surface, not a scrolling list.
                val h = System.getProperty("plbox.height")?.toIntOrNull() ?: 915
                RuntimeEnvironment.setQualifiers("w412dp-h${h}dp-port-xhdpi")
                base.evaluate()
            }
        }
    }

    @get:Rule val rules: RuleChain = RuleChain.outerRule(canvas).around(compose)

    private val app get() = ApplicationProvider.getApplicationContext<PlboxApp>()
    private val images = AtomicInteger()

    @Before fun setUp() {
        assumeTrue("Set -Dplbox.shots=<dir> to render", OUT.isNotBlank())
        assumeTrue("No media screen asked for", shot.screen != NONE)
        Dispatchers.setMain(Dispatchers.Unconfined)
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(app)
                .components {
                    add(OkHttpNetworkFetcherFactory(callFactory = { app.http }))
                    add(SvgDecoder.Factory())
                }
                .allowHardware(false)
                .eventListener(object : EventListener() {
                    override fun onStart(request: ImageRequest) { images.incrementAndGet() }
                    override fun onSuccess(request: ImageRequest, result: SuccessResult) { images.decrementAndGet() }
                    override fun onError(request: ImageRequest, result: ErrorResult) { images.decrementAndGet() }
                    override fun onCancel(request: ImageRequest) { images.decrementAndGet() }
                })
                .build(),
        )
        app.replay.recordTo = ShotsTest.RECORD
        app.replay.strict = ShotsTest.RECORD == null
        check(app.replay(shot.scene)) { "No replay scene '${shot.scene}'; have ${app.replay.scenes()}" }
    }

    @After fun tearDown() {
        if (OUT.isBlank()) return
        app.replay(null)
        app.replay.strict = false
        app.replay.recordTo = null
        Dispatchers.resetMain()
    }

    private var root: View? = null
    private val lightIcons = mutableStateOf(false)
    private val lightNavIcons = mutableStateOf(false)

    @Test fun render() {
        val parts = shot.screen.split(':')
        val overlay = MediaOverlayState()
        var videos: List<PlVideo> = emptyList()
        when (parts[0]) {
            "video" -> {
                val list = runBlocking { PlVideos.get(app.http).forClub(parts[1]) }.orEmpty()
                val video = list.firstOrNull { it.id == parts[2].toLong() } ?: error("No video ${parts[2]} for club ${parts[1]}: ${list.map { it.id }}")
                overlay.play(requireNotNull(video.playable("videos")) { "Video ${video.id} has no stream" })
            }
            "photos" -> {
                val photos: List<MatchPhoto> = runBlocking { PlPhotos.get(app.http).forMatch(parts[1], deep = true) }.orEmpty()
                val carousel = PhotoRules.carousel(photos)
                check(carousel.isNotEmpty()) { "No photos for ${parts[1]} in '${shot.scene}'" }
                overlay.photos(carousel, parts.getOrNull(2)?.toIntOrNull() ?: 0, "photos")
            }
            "media-tiles" -> videos = runBlocking { PlVideos.get(app.http).forClub(parts[1]) }.orEmpty().filter { it.streamUrl != null }
            else -> error("Unknown media screen '${shot.screen}'")
        }
        compose.setContent {
            val view = LocalView.current
            SideEffect { root = view }
            PlTheme(dark = shot.dark) {
                Box(Modifier.fillMaxSize()) {
                    SharedTransitionLayout {
                        CompositionLocalProvider(
                            LocalSharedTransitionScope provides this,
                            LocalMediaOverlay provides overlay,
                            LocalVideoLoads provides false,
                        ) {
                            if (parts[0] == "media-tiles") {
                                StatusBarIcons(light = shot.dark)
                                MediaTiles(videos)
                            } else {
                                // What the overlay covers: the screen the tile was on.
                                Box(Modifier.fillMaxSize().background(PlTheme.colors.surface))
                                MediaOverlayHost(overlay)
                            }
                        }
                    }
                    INSETS?.let { MediaFakeBars(it, lightIcons.value, lightNavIcons.value) }
                }
            }
        }
        settle()
        compose.onRoot().captureToImage()
        Thread.sleep(400)
        applyInsets()
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val dir = File(OUT).apply { mkdirs() }
        File(dir, shot.file).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("MediaShotsTest: wrote ${File(dir, shot.file).absolutePath}")
        ShotsTest.assertRecorded(app, shot.scene)
    }

    private fun applyInsets() {
        val (top, bottom) = INSETS ?: return
        compose.runOnUiThread {
            val view = root ?: return@runOnUiThread
            val px = view.resources.displayMetrics.density
            val status = Insets.of(0, (top * px).toInt(), 0, 0)
            val nav = Insets.of(0, 0, 0, (bottom * px).toInt())
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), status)
                .setInsets(WindowInsetsCompat.Type.navigationBars(), nav)
                .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, status.top, 0, nav.bottom))
                .build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                lightIcons.value = !controller.isAppearanceLightStatusBars
                lightNavIcons.value = !controller.isAppearanceLightNavigationBars
            }
        }
    }

    private fun settle() {
        val http = app.http.dispatcher
        val deadline = System.currentTimeMillis() + 90_000L
        var quietSince = System.currentTimeMillis()
        while (System.currentTimeMillis() < deadline) {
            applyInsets()
            compose.waitForIdle()
            val busy = http.runningCallsCount() > 0 || http.queuedCallsCount() > 0 || images.get() > 0
            val now = System.currentTimeMillis()
            if (busy) quietSince = now else if (now - quietSince >= 1_500L) break
            Thread.sleep(100)
        }
        compose.waitForIdle()
    }

    companion object {
        private const val NONE = "media-none"
        private val OUT = System.getProperty("plbox.shots").orEmpty()
        private val INSETS: Pair<Int, Int>? = System.getProperty("plbox.insets")?.trim()?.let { v ->
            when {
                v.isEmpty() || v == "false" -> null
                v == "true" -> 24 to 48
                else -> v.split(',').let { it[0].trim().toInt() to (it.getOrNull(1)?.trim()?.toInt() ?: 48) }
            }
        }

        private fun list(key: String, default: String): List<String> =
            System.getProperty(key).orEmpty().ifBlank { default }.split(',').map { it.trim() }.filter { it.isNotEmpty() }

        private fun ours(screen: String) = screen.startsWith("video:") || screen.startsWith("photos:") || screen.startsWith("media-tiles:")

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun shots(): List<Array<Any>> {
            val screens = list("plbox.screens", "").filter(::ours)
            if (OUT.isBlank() || screens.isEmpty()) return listOf(arrayOf(ShotsTest.Shot(NONE, null, false)))
            val scenes = list("plbox.scenes", "ft").map { it.takeUnless { s -> s == "live" } }
            val themes = list("plbox.themes", "light,dark").map { it == "dark" }
            return screens.flatMap { screen ->
                scenes.flatMap { scene -> themes.map { dark -> arrayOf<Any>(ShotsTest.Shot(screen, scene, dark)) } }
            }
        }
    }
}

/** The E6 tiles in their two slots, headed as the Preview and Summary head them. */
@Composable
private fun MediaTiles(videos: List<PlVideo>) {
    val colors = PlTheme.colors
    Column(
        Modifier.fillMaxSize().background(colors.surface).statusBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        val press = remember(videos) { videos.firstOrNull() }
        SectionHeader("Reading")
        press?.let { PressConferenceRow(it) }
        Spacer(Modifier.height(Space.cardGap))
        SectionHeader("Report and reaction")
        ReactionVideos(videos.drop(1).take(2))
    }
}

@Composable
private fun MediaFakeBars(dp: Pair<Int, Int>, light: Boolean, lightNav: Boolean) {
    val ink = if (light) Color.White else Color(0xFF1C1A23)
    val navInk = if (lightNav) Color.White else Color(0xFF1C1A23)
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(dp.first.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("20:00", style = TextStyle(color = ink, fontSize = 12.sp, fontWeight = FontWeight.Medium))
            Spacer(Modifier.weight(1f))
            repeat(3) { i -> Box(Modifier.padding(start = 6.dp).size(if (i == 2) 18.dp else 12.dp, 10.dp).background(ink, RoundedCornerShape(2.dp))) }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(dp.second.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(108.dp, 4.dp).background(navInk.copy(alpha = 0.7f), RoundedCornerShape(2.dp)))
        }
    }
}
