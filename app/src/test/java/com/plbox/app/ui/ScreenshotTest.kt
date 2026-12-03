package com.plbox.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.test.core.app.ApplicationProvider
import com.plbox.app.PlboxApp
import com.plbox.app.data.Settings
import com.plbox.app.ui.alerts.AlertsScreen
import com.plbox.app.ui.fixtures.FixturesScreen
import com.plbox.app.ui.fixtures.FixturesViewModel
import com.plbox.app.ui.match.MatchScreen
import com.plbox.app.ui.match.MatchViewModel
import com.plbox.app.ui.table.TableScreen
import com.plbox.app.ui.table.TableViewModel
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.today.TodayScreen
import com.plbox.app.ui.today.TodayViewModel
import org.junit.Assume.assumeTrue
import org.junit.After
import org.junit.Before
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.allowHardware
import coil3.svg.SvgDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders each screen against live ESPN data and writes PNGs, for eyeballing
 * layouts without a device. Off by default; run with
 * `./gradlew testDebugUnitTest -Dplbox.shots=/some/dir --tests '*ScreenshotTest*'`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h2200dp-xhdpi")
class ScreenshotTest {

    @get:Rule val compose = createComposeRule()

    private val out = System.getProperty("plbox.shots").orEmpty()
    private val app get() = ApplicationProvider.getApplicationContext<PlboxApp>()
    private val settings = Settings(followed = setOf("359"), belled = emptySet())

    @Before fun setUp() {
        assumeTrue(out.isNotEmpty())
        // Robolectric doesn't drive Dispatchers.Main while Compose waits, so view-models would never load.
        Dispatchers.setMain(Dispatchers.Unconfined)
        // The JVM renderer can't draw hardware bitmaps; give Coil a software-only loader.
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(app)
                .components {
                    add(OkHttpNetworkFetcherFactory(callFactory = { app.http }))
                    add(SvgDecoder.Factory())
                }
                .allowHardware(false)
                .build(),
        )
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun shot(name: String, settle: () -> Boolean, content: @Composable () -> Unit) {
        compose.setContent {
            PlTheme(dark = name.endsWith("dark")) {
                Surface(color = MaterialTheme.colorScheme.surface) { Box(Modifier.fillMaxSize()) { content() } }
            }
        }
        compose.waitUntil(30_000) { settle() }
        // Give crests time to download and decode.
        repeat(40) {
            Thread.sleep(150)
            compose.waitForIdle()
        }
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        File(out).mkdirs()
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun today() {
        val vm = TodayViewModel(app)
        vm.resume()
        shot("today", { !vm.state.value.loading }) {
            TodayScreen(vm, settings, {}, {}, {}, {}, header = {})
        }
    }

    @Test fun todayDark() {
        val vm = TodayViewModel(app)
        vm.resume()
        shot("today-dark", { !vm.state.value.loading }) {
            TodayScreen(vm, settings, {}, {}, {}, {}, header = {})
        }
    }

    @Test fun fixtures() {
        val vm = FixturesViewModel(app)
        shot("fixtures", { !vm.state.value.loading }) { FixturesScreen(vm, settings, {}, {}) }
    }

    @Test fun table() {
        val vm = TableViewModel(app)
        shot("table", { !vm.state.value.loading }) { TableScreen(vm, settings) }
    }

    @Test fun alerts() {
        shot("alerts", { true }) { AlertsScreen(settings) }
    }

    @Test fun matchFinished() {
        val id = System.getProperty("plbox.match") ?: "401879222"
        val vm = MatchViewModel(app, id)
        shot("match", { vm.state.value.detail != null }) { MatchScreen(vm, settings, {}, {}) }
    }
}
