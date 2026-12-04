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
import androidx.compose.ui.draw.clip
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
import com.plbox.app.ui.nav.AppShell
import com.plbox.app.ui.news.StoryPane
import com.plbox.app.ui.news.StoryRequest
import com.plbox.app.ui.search.SearchScreen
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
 * [ShotsTest] for the Stats, Search and News builders, with two extra screens the shell can't start at:
 * - `story:<id>` (or `story:<id>:video`) — the Story sheet's reader, drawn full-screen as the expanded sheet
 *   (scrim behind, corners 28 at the top) since the sheet is its own window, which `onRoot` can't capture;
 * - `search:<query>` — Search with the query typed.
 * Every other screen goes through `AppShell` exactly as in [ShotsTest]. Same system properties; off unless
 * `plbox.shots` is set:
 * ```
 * ./gradlew :app:testDebugUnitTest --tests '*StatsNewsShotsTest*' -Dplbox.shots=/tmp/shots \
 *     -Dplbox.screens=stats,stats:clubs-xg,search,search:son,news,story:4777333 -Dplbox.insets=true
 * ```
 */
@OptIn(ExperimentalCoroutinesApi::class, DelicateCoilApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class StatsNewsShotsTest(private val shot: ShotsTest.Shot) {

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
                val h = System.getProperty("plbox.height")?.toIntOrNull() ?: 2400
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
        assumeTrue("No story or search:<query> screen asked for", shot.screen != "story-none")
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
        runBlocking {
            val have = app.prefs.current().followed
            (FOLLOW - have).forEach { app.prefs.toggleFollow(it) }
            (have - FOLLOW).forEach { app.prefs.toggleFollow(it) }
        }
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
        compose.setContent {
            val view = LocalView.current
            SideEffect { root = view }
            PlTheme(dark = shot.dark) {
                Box(Modifier.fillMaxSize()) {
                    when (parts[0]) {
                        "story" -> SheetFrame {
                            // Over the sheet's scrim (outside the shell nothing else sets the window's icons).
                            com.plbox.app.ui.nav.StatusBarIcons(light = true)
                            StoryPane(
                                request = StoryRequest(parts[1].toLong(), parts.getOrNull(2) == "video", null),
                                canGoBack = parts.getOrNull(2) == "nested",
                                onBack = {},
                                onLeave = {},
                                onOpenStory = {},
                            )
                        }
                        "search" -> Box(Modifier.fillMaxSize().background(PlTheme.colors.surface)) {
                            // The theme default the shell applies for a surface-coloured top.
                            com.plbox.app.ui.nav.StatusBarIcons(light = shot.dark)
                            SearchScreen(initialQuery = parts.getOrNull(1).orEmpty())
                        }
                        else -> AppShell(start = ShotsTest.link(shot.screen))
                    }
                    INSETS?.let { FakeBars(it, lightIcons.value, lightNavIcons.value) }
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
        println("StatsNewsShotsTest: wrote ${File(dir, shot.file).absolutePath}")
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
        private val OUT = System.getProperty("plbox.shots").orEmpty()
        private val INSETS: Pair<Int, Int>? = System.getProperty("plbox.insets")?.trim()?.let { v ->
            when {
                v.isEmpty() || v == "false" -> null
                v == "true" -> 24 to 48
                else -> v.split(',').let { it[0].trim().toInt() to (it.getOrNull(1)?.trim()?.toInt() ?: 48) }
            }
        }
        private val FOLLOW = list("plbox.follow", "").toSet()

        private fun list(key: String, default: String): List<String> =
            System.getProperty(key).orEmpty().ifBlank { default }.split(',').map { it.trim() }.filter { it.isNotEmpty() }

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun shots(): List<Array<Any>> {
            if (OUT.isBlank()) return listOf(arrayOf(ShotsTest.Shot("stats", null, false)))
            // Only what ShotsTest can't reach (the reader sheet, a typed search); everything else is ShotsTest's,
            // which `--tests '*ShotsTest*'` also runs, so rendering it here too would only overwrite the same files.
            val screens = list("plbox.screens", "stats,news,search").filter { it.startsWith("story:") || it.startsWith("search:") }
            if (screens.isEmpty()) return listOf(arrayOf(ShotsTest.Shot("story-none", null, false)))
            val scenes = list("plbox.scenes", "live").map { it.takeUnless { s -> s == "live" } }
            val themes = list("plbox.themes", "light,dark").map { it == "dark" }
            return screens.flatMap { screen ->
                scenes.flatMap { scene -> themes.map { dark -> arrayOf<Any>(ShotsTest.Shot(screen, scene, dark)) } }
            }
        }
    }
}

/** The expanded Story sheet over the app's scrim (the reader draws its own surface under the status bar). */
@Composable
private fun SheetFrame(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xFF6E6A78))) { content() }
}

@Composable
private fun FakeBars(dp: Pair<Int, Int>, light: Boolean, lightNav: Boolean) {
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
