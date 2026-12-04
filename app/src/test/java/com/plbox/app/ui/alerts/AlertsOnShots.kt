package com.plbox.app.ui.alerts

import android.Manifest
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
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * Alerts with notification permission granted (the state `ShotsTest` can't reach: Robolectric denies
 * POST_NOTIFICATIONS by default, so ShotsTest renders the permission card). Same properties as ShotsTest
 * (`plbox.shots`, `plbox.scenes`, `plbox.themes`, `plbox.follow`, `plbox.height`); off without `plbox.shots`.
 * Writes `alerts-on[-<scene>][-dark].png`.
 *
 * ```
 * ./gradlew :app:testDebugUnitTest --tests '*AlertsOnShots*' -Dplbox.shots=/tmp/shots -Dplbox.scenes=pre,live1 -Dplbox.follow=6
 * ```
 */
@OptIn(ExperimentalCoroutinesApi::class, DelicateCoilApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class AlertsOnShots(private val scene: String?, private val dark: Boolean) {

    @Suppress("DEPRECATION")
    private val compose = createComposeRule()

    private val canvas = TestRule { base, _ ->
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
                RuntimeEnvironment.setQualifiers("w412dp-h${HEIGHT}dp-port-xhdpi")
                base.evaluate()
            }
        }
    }

    @get:Rule val rules: RuleChain = RuleChain.outerRule(canvas).around(compose)

    private val app get() = ApplicationProvider.getApplicationContext<PlboxApp>()
    private val images = AtomicInteger()

    @Before fun setUp() {
        assumeTrue("Set -Dplbox.shots=<dir> to render", OUT.isNotBlank())
        Dispatchers.setMain(Dispatchers.Unconfined)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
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
        app.replay.recordTo = com.plbox.app.ui.ShotsTest.RECORD
        app.replay.strict = com.plbox.app.ui.ShotsTest.RECORD == null
        check(app.replay(scene)) { "No replay scene '$scene'" }
        runBlocking {
            val have = app.prefs.current().followed
            (FOLLOW - have).forEach { app.prefs.toggleFollow(it) }
            (have - FOLLOW).forEach { app.prefs.toggleFollow(it) }
            // Two matchweek 14 matches belled on their own, for the Belled matches section.
            val belled = app.prefs.current().belled
            (BELLED - belled).forEach { app.prefs.toggleBell(it) }
        }
    }

    @After fun tearDown() {
        if (OUT.isBlank()) return
        runBlocking { (app.prefs.current().belled intersect BELLED).forEach { app.prefs.toggleBell(it) } }
        app.replay(null)
        app.replay.strict = false
        app.replay.recordTo = null
        Dispatchers.resetMain()
    }

    @Test fun render() {
        val start = requireNotNull(DeepLink.parse("plbox://alerts"))
        compose.setContent { PlTheme(dark = dark) { AppShell(start = start) } }
        settle()
        compose.onRoot().captureToImage()
        Thread.sleep(400)
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val name = buildString {
            append("alerts-on")
            scene?.let { append('-').append(it) }
            if (dark) append("-dark")
            append(".png")
        }
        val file = File(File(OUT).apply { mkdirs() }, name)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("AlertsOnShots: wrote ${file.absolutePath}")
        com.plbox.app.ui.ShotsTest.assertRecorded(app, scene)
    }

    private fun settle() {
        val http = app.http.dispatcher
        val deadline = System.currentTimeMillis() + 90_000
        var quietSince = System.currentTimeMillis()
        while (System.currentTimeMillis() < deadline) {
            compose.waitForIdle()
            val busy = http.runningCallsCount() > 0 || http.queuedCallsCount() > 0 || images.get() > 0
            val now = System.currentTimeMillis()
            if (busy) quietSince = now else if (now - quietSince >= 1_500) break
            Thread.sleep(100)
        }
        compose.waitForIdle()
    }

    companion object {
        private val OUT = System.getProperty("plbox.shots").orEmpty()
        private val HEIGHT = System.getProperty("plbox.height")?.toIntOrNull() ?: 3400
        private val FOLLOW = list("plbox.follow", "").toSet()
        private val BELLED = setOf("2645328", "2645331")

        private fun list(key: String, default: String): List<String> =
            System.getProperty(key).orEmpty().ifBlank { default }.split(',').map { it.trim() }.filter { it.isNotEmpty() }

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-{1}")
        fun shots(): List<Array<Any?>> {
            if (OUT.isBlank()) return listOf(arrayOf(null, false))
            val scenes = list("plbox.scenes", "live").map { it.takeUnless { s -> s == "live" } }
            val themes = list("plbox.themes", "light,dark").map { it == "dark" }
            return scenes.flatMap { s -> themes.map { d -> arrayOf<Any?>(s, d) } }
        }
    }
}
