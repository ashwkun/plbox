package com.plbox.app.ui

import android.app.Activity
import android.graphics.Bitmap
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performSemanticsAction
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
 *   `app/src/debug/assets/replay/` (`pre-early`, `pre`, `live1`, `ht`, `live2`, `ft`, `goal-before`, `goal-after`,
 *   `next-morning`: the `ft` payloads at 07:00 the next day, S8).
 *   A replay pins `AppClock` to the recording and answers from the scene folder, then from the frozen
 *   `replay/common` snapshot. A call neither recorded fails the shot (listed after the PNG is written).
 * - `plbox.record` — a folder (normally `app/src/debug/assets/replay/common`): instead of failing, fetch the
 *   unrecorded calls and save them there, so the next build serves them to every scene.
 * - `plbox.themes` — `light`, `dark`, or both (default both).
 * - `plbox.follow` — club ids to follow, e.g. `6` (Spurs) or `6,54`. Default none.
 * - `plbox.height` — canvas height in dp, overriding the default (2400, or 13200 for the gallery).
 * - `plbox.insets` — fake system bars: `true` (24 dp status bar, 48 dp navigation bar) or `<top>,<bottom>` in dp.
 *   The insets are dispatched to the window, so edge-to-edge layouts, scrims and the bottom bar's inset show as on a
 *   device, and a mock status bar (clock and icons) and gesture handle are drawn in the colour the app asked for
 *   (`isAppearanceLightStatusBars`), so status-bar icon contrast can be checked. Default off (zero insets).
 *
 * Files are named `<screen>[-<scene>][-dark].png` with `:` in the screen turned into `-`, e.g. `today.png`,
 * `today-pre-dark.png`, `match-2645324-pre.png`, `match-2645324-stats-live1.png`. The canvas is 412 dp wide at
 * xhdpi and tall enough for most scrolling screens; the bottom bar sits at the bottom of it. When the screen's
 * main vertical scroller still has content below the canvas, it is then scrolled to its end and a second PNG,
 * `<name>-end.png` (`match-2645324-ft-end.png`), shows the last items (A30).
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
                // Load the native graphics runtime and initialise its JNI class cache here, on the test thread,
                // before Coil's decoder threads can race to do it from a thread whose class loader can't see
                // java.nio (that race aborts the JVM with "JniConstants: Class not found: java/nio/LongBuffer").
                // A buffer copy is what makes the runtime call JniConstants::init; touch every buffer type it
                // looks up so they are loaded by this thread's class loader first.
                java.nio.ByteBuffer.allocate(1); java.nio.ShortBuffer.allocate(1); java.nio.IntBuffer.allocate(1)
                java.nio.LongBuffer.allocate(1); java.nio.FloatBuffer.allocate(1); java.nio.DoubleBuffer.allocate(1)
                java.nio.CharBuffer.allocate(1)
                Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
                    copyPixelsToBuffer(java.nio.ByteBuffer.allocate(4))
                    copyPixelsFromBuffer(java.nio.ByteBuffer.allocate(4))
                    recycle()
                }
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
        assumeTrue("Only StatsNewsShotsTest screens were asked for", shot.screen != NONE)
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
        app.replay.recordTo = RECORD
        app.replay.strict = RECORD == null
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
        app.replay.strict = false
        app.replay.recordTo = null
        Dispatchers.resetMain()
    }

    /** The composition's root view, for dispatching fake insets. */
    private var root: View? = null
    /** Whether the app currently asks for light status-bar and navigation-bar icons (read back from the window). */
    private val lightIcons = mutableStateOf(false)
    private val lightNavIcons = mutableStateOf(false)

    @Test fun render() {
        val start = link(shot.screen)
        compose.setContent {
            val view = LocalView.current
            SideEffect { root = view }
            PlTheme(dark = shot.dark) {
                if (INSETS == null) AppShell(start = start) else Box(Modifier.fillMaxSize()) {
                    AppShell(start = start)
                    FakeSystemBars(INSETS, lightIcons.value, lightNavIcons.value)
                }
            }
        }
        settle()
        // Nothing is drawn until a capture asks for it, so Coil's cross-fades only start then: draw once, let
        // them finish in real time, and keep the second frame.
        compose.onRoot().captureToImage()
        Thread.sleep(CROSSFADE_WAIT_MS)
        applyInsets()
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val dir = File(OUT).apply { mkdirs() }
        File(dir, shot.file).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("ShotsTest: wrote ${File(dir, shot.file).absolutePath}")
        captureEnd(dir)
        assertRecorded(app, shot.scene)
    }

    /**
     * A30: if the screen still has content below the canvas, scrolls to its end and writes `<name>-end.png`. Each
     * step scrolls the largest on-screen vertical scroller that can still move by its own height, so an outer
     * collapsing header and the list inside it both reach their end (the Match centre); a scroller that stops
     * moving is left alone. Nothing is written for a screen that fits.
     */
    private fun captureEnd(dir: File) {
        val scrollable = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and
            SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy)
        val width = compose.onRoot().fetchSemanticsNode().size.width
        val stuck = HashSet<Int>()
        fun movable() = compose.onAllNodes(scrollable, useUnmergedTree = true).fetchSemanticsNodes()
            .filter { n ->
                val r = n.config[SemanticsProperties.VerticalScrollAxisRange]
                val b = n.boundsInRoot
                n.id !in stuck && r.value() < r.maxValue() && b.height > 0f && b.left >= 0f && b.left < width
            }
            .sortedByDescending { it.size.width.toLong() * it.size.height }
        if (movable().isEmpty()) return
        repeat(MAX_END_STEPS) {
            val main = movable().firstOrNull() ?: return@repeat
            val id = main.id
            val node = compose.onNode(SemanticsMatcher("node $id") { it.id == id }, useUnmergedTree = true)
            val before = main.config[SemanticsProperties.VerticalScrollAxisRange].value()
            node.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, main.size.height.toFloat()) }
            compose.waitForIdle()
            val after = runCatching { node.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value() }.getOrNull()
            if (after == null || after == before) stuck += id
        }
        settle()
        compose.onRoot().captureToImage()
        Thread.sleep(CROSSFADE_WAIT_MS)
        applyInsets()
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val file = File(dir, shot.file.removeSuffix(".png") + "-end.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("ShotsTest: wrote ${file.absolutePath}")
    }

    /**
     * Re-applies the fake insets (Robolectric re-dispatches zero insets on layout) and reads back the status-bar
     * icon colour the app asked for.
     */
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

    /** Pumps Compose until neither the network nor Coil has had anything in flight for [QUIET_MS]. */
    private fun settle() {
        val http = app.http.dispatcher
        val deadline = System.currentTimeMillis() + TIMEOUT_MS
        var quietSince = System.currentTimeMillis()
        while (System.currentTimeMillis() < deadline) {
            applyInsets()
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
        /** At most this many viewport scrolls to reach the end of a long screen (A30). */
        private const val MAX_END_STEPS = 40
        private const val GALLERY_DP = 13_200
        private const val DEFAULT_SCREENS = "today,matches,table,stats,news,alerts,gallery"
        private const val NONE = "none"

        private val OUT = System.getProperty("plbox.shots").orEmpty()
        /** Fake status and navigation bar heights in dp (`plbox.insets`), or null. */
        private val INSETS: Pair<Int, Int>? = System.getProperty("plbox.insets")?.trim()?.let { v ->
            when {
                v.isEmpty() || v == "false" -> null
                v == "true" -> 24 to 48
                else -> v.split(',').let { it[0].trim().toInt() to (it.getOrNull(1)?.trim()?.toInt() ?: 48) }
            }
        }
        private val FOLLOW = list("plbox.follow", "").toSet()
        /** Where to save calls a replay scene didn't record (`plbox.record`), or null to fail on them. */
        val RECORD: File? = System.getProperty("plbox.record")?.trim()?.takeIf { it.isNotEmpty() && it != "false" }?.let(::File)

        /** A replay render must not have reached the network: every call it made was recorded. */
        fun assertRecorded(app: PlboxApp, scene: String?) {
            if (scene == null || RECORD != null) return
            val missed = app.replay.misses.sorted()
            check(missed.isEmpty()) {
                "Replay '$scene' made ${missed.size} call(s) nobody recorded. Record them into the shared snapshot with " +
                    "-Dplbox.record=<repo>/app/src/debug/assets/replay/common:\n" + missed.joinToString("\n")
            }
        }

        private fun list(key: String, default: String): List<String> =
            System.getProperty(key).orEmpty().ifBlank { default }.split(',').map { it.trim() }.filter { it.isNotEmpty() }

        private fun heightDp(screen: String): Int =
            System.getProperty("plbox.height")?.toIntOrNull() ?: if (screen == "gallery") GALLERY_DP else 2400

        /**
         * Screens other harnesses render instead: StatsNewsShotsTest takes the story reader (`story:<id>`) and a typed
         * search (`search:<q>`); MediaShotsTest takes the player, photo pager and media tiles (`video:`, `photos:`, `media-tiles:`).
         */
        fun ownsScreen(screen: String): Boolean =
            listOf("story:", "search:", "video:", "photos:", "media-tiles:").none { screen.startsWith(it) }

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
            val screens = list("plbox.screens", DEFAULT_SCREENS).filter(::ownsScreen)
            if (screens.isEmpty()) return listOf(arrayOf(Shot(NONE, null, false)))
            val scenes = list("plbox.scenes", "live").map { it.takeUnless { s -> s == "live" } }
            val themes = list("plbox.themes", "light,dark").map { it == "dark" }
            return screens.flatMap { screen ->
                scenes.flatMap { scene -> themes.map { dark -> arrayOf<Any>(Shot(screen, scene, dark)) } }
            }
        }
    }
}

/**
 * A mock status bar (clock and three icons) and gesture handle over the app, each in the icon colour the window
 * asks for ([light] status-bar icons, [lightNav] navigation-bar icons): white for light icons, near-black for dark.
 * No fill, so the app's own edge-to-edge drawing shows through.
 */
@Composable
private fun FakeSystemBars(dp: Pair<Int, Int>, light: Boolean, lightNav: Boolean) {
    val ink = if (light) Color.White else Color(0xFF1C1A23)
    val navInk = if (lightNav) Color.White else Color(0xFF1C1A23)
    Box(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().height(dp.first.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText("20:00", style = TextStyle(color = ink, fontSize = 12.sp, fontWeight = FontWeight.Medium))
            Spacer(Modifier.weight(1f))
            repeat(3) { i ->
                Box(Modifier.padding(start = 6.dp).size(if (i == 2) 18.dp else 12.dp, 10.dp).background(ink, RoundedCornerShape(2.dp)))
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(dp.second.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(108.dp, 4.dp).background(navInk.copy(alpha = 0.7f), RoundedCornerShape(2.dp)))
        }
    }
}
