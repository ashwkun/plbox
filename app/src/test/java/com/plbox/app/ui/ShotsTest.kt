package com.plbox.app.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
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
import com.plbox.app.ui.nav.AppShell
import com.plbox.app.ui.nav.DeepLink
import com.plbox.app.ui.theme.PlTheme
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
 * Renders the real app — `AppShell` inside `PlTheme`, real view-models, real network or a replay scene — at a start
 * route, and writes one PNG per screen × scene × theme. Off unless `plbox.shots` names an output directory.
 *
 * ```
 * ./gradlew :app:testDebugUnitTest --tests '*ShotsTest*' \
 *     -Dplbox.shots=/tmp/shots \
 *     -Dplbox.screens=today,match:2645324 \
 *     -Dplbox.scenes=live,pre \
 *     -Dplbox.themes=light,dark \
 *     -Dplbox.follow=6
 * ```
 *
 * System properties (forwarded to the test JVM by app/build.gradle.kts):
 * - `plbox.shots` — output directory (required; the test is skipped without it).
 * - `plbox.screens` — comma-separated start routes. Default `today,matches,table,stats,news,alerts,gallery`.
 *   `today`, `matches`, `matches:<mw>`, `table`, `table:<after mw>`, `stats`, `stats:<board>`, `news`, `search`,
 *   `alerts`, `gallery`, `match:<id>`, `match:<id>:<section>`, `club:<id>`, `club:<id>:<section>`, `player:<id>`.
 * - `plbox.scenes` — `live` (real network, real clock; the default) and/or replay scenes from
 *   `app/src/debug/assets/replay/` (`pre-early`, `pre`, `live1`, `ht`, `live2`, `ft`, `goal-before`, `goal-after`).
 *   A replay pins `AppClock` to the recording; calls it didn't record go to the network.
 * - `plbox.themes` — `light`, `dark`, or both (default both).
 * - `plbox.follow` — club ids to follow, e.g. `6` (Spurs) or `6,54`. Default none.
 * - `plbox.height` — canvas height in dp, overriding the default (2400, or 10400 for the gallery).
 *
 * Files are named `<screen>[-<scene>][-dark].png` with `:` in the screen turned into `-`, e.g. `today.png`,
 * `today-pre-dark.png`, `match-2645324-pre.png`, `match-2645324-stats-live1.png`. The canvas is 412 dp wide at
 * xhdpi and tall enough for a whole scrolling screen; the bottom bar sits at the bottom of it.
 *
 * The shot is taken once nothing is loading: no OkHttp call running and no Coil request in flight, for
 * [QUIET_MS] in a row (at most [TIMEOUT_MS] overall). Coil gets a software-bitmap loader with the SVG decoder,
 * since the JVM renderer can't draw hardware bitmaps; infinite animations are stopped by the Compose test clock.
 */
@OptIn(ExperimentalCoroutinesApi::class, DelicateCoilApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class ShotsTest(private val shot: Shot) {

    data class Shot(val screen: String, val scene: String?, val dark: Boolean) {
        val file: String get() = buildString {
            append(screen.replace(':', '-'))
            scene?.let { append('-').append(it) }
            if (dark) append("-dark")
            append(".png")
        }

        override fun toString() = file.removeSuffix(".png")
    }

    @Suppress("DEPRECATION") // v1 runs effects eagerly, which the Unconfined main dispatcher relies on
    private val compose = createComposeRule()

    /** Sets the canvas before the compose rule launches its activity. */
    private val canvas = TestRule { base, _: Description ->
        object : Statement() {
            override fun evaluate() {
                // Load the native graphics runtime here, on the test thread, before Coil's decoder threads can race
                // to load it (that race aborts the JVM with "JniConstants: Class not found: java/nio/LongBuffer").
                Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).recycle()
                RuntimeEnvironment.setQualifiers("w412dp-h${heightDp(shot.screen)}dp-port-xhdpi")
                base.evaluate()
            }
        }
    }

    @get:Rule val rules: RuleChain = RuleChain.outerRule(canvas).around(compose)

    private val app get() = ApplicationProvider.getApplicationContext<PlboxApp>()
    private val images = AtomicInteger()

    @Before fun setUp() {
        assumeTrue("Set -Dplbox.shots=<dir> to render", OUT.isNotBlank())
        // Robolectric doesn't drive Dispatchers.Main while Compose waits, so view-models would never load.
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
        val scene = shot.scene
        check(app.replay(scene)) { "No replay scene '$scene'; have ${app.replay.scenes()}" }
        runBlocking {
            val want = FOLLOW
            val have = app.prefs.current().followed
            (want - have).forEach { app.prefs.toggleFollow(it) }
            (have - want).forEach { app.prefs.toggleFollow(it) }
        }
    }

    @After fun tearDown() {
        if (OUT.isBlank()) return
        app.replay(null)
        Dispatchers.resetMain()
    }

    @Test fun render() {
        val start = link(shot.screen)
        compose.setContent {
            PlTheme(dark = shot.dark) { AppShell(start = start) }
        }
        settle()
        // Nothing is drawn until a capture asks for it, so Coil's cross-fades only start then: draw once, let
        // them finish in real time, and keep the second frame.
        compose.onRoot().captureToImage()
        Thread.sleep(CROSSFADE_WAIT_MS)
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val dir = File(OUT).apply { mkdirs() }
        File(dir, shot.file).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("ShotsTest: wrote ${File(dir, shot.file).absolutePath}")
    }

    /** Pumps Compose until neither the network nor Coil has had anything in flight for [QUIET_MS]. */
    private fun settle() {
        val http = app.http.dispatcher
        val deadline = System.currentTimeMillis() + TIMEOUT_MS
        var quietSince = System.currentTimeMillis()
        while (System.currentTimeMillis() < deadline) {
            compose.waitForIdle()
            val busy = http.runningCallsCount() > 0 || http.queuedCallsCount() > 0 || images.get() > 0
            val now = System.currentTimeMillis()
            if (busy) quietSince = now else if (now - quietSince >= QUIET_MS) break
            Thread.sleep(STEP_MS)
        }
        compose.waitForIdle()
    }

    companion object {
        private const val QUIET_MS = 1_500L
        private const val STEP_MS = 100L
        private const val TIMEOUT_MS = 90_000L
        private const val CROSSFADE_WAIT_MS = 400L
        private const val GALLERY_DP = 10_400
        private const val DEFAULT_SCREENS = "today,matches,table,stats,news,alerts,gallery"

        private val OUT = System.getProperty("plbox.shots").orEmpty()
        private val FOLLOW = list("plbox.follow", "").toSet()

        private fun list(key: String, default: String): List<String> =
            System.getProperty(key).orEmpty().ifBlank { default }.split(',').map { it.trim() }.filter { it.isNotEmpty() }

        private fun heightDp(screen: String): Int =
            System.getProperty("plbox.height")?.toIntOrNull() ?: if (screen == "gallery") GALLERY_DP else 2400

        /** `match:2645324:stats` → `plbox://match/2645324?section=stats`, and so on. */
        fun link(screen: String): DeepLink {
            val parts = screen.split(':')
            val head = parts[0]
            val arg = parts.getOrNull(1)
            val section = parts.getOrNull(2)
            val url = when (head) {
                "match", "club" -> "plbox://$head/$arg" + (section?.let { "?section=$it" } ?: "")
                "table" -> "plbox://table" + (arg?.let { "?after=$it" } ?: "")
                else -> "plbox://$head" + (arg?.let { "/$it" } ?: "")
            }
            return requireNotNull(DeepLink.parse(url)) { "Unknown screen '$screen' ($url)" }
        }

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun shots(): List<Array<Any>> {
            // Without an output directory, one placeholder that skips itself keeps JUnit happy.
            if (OUT.isBlank()) return listOf(arrayOf(Shot("today", null, false)))
            val screens = list("plbox.screens", DEFAULT_SCREENS)
            val scenes = list("plbox.scenes", "live").map { it.takeUnless { s -> s == "live" } }
            val themes = list("plbox.themes", "light,dark").map { it == "dark" }
            return screens.flatMap { screen ->
                scenes.flatMap { scene -> themes.map { dark -> arrayOf<Any>(Shot(screen, scene, dark)) } }
            }
        }
    }
}
