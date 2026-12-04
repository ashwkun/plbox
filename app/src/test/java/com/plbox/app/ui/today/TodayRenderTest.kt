package com.plbox.app.ui.today

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.serviceLoaderEnabled
import com.plbox.app.PlboxApp
import com.plbox.app.ui.ShotsTest
import com.plbox.app.ui.nav.AppShell
import com.plbox.app.ui.theme.PlTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Today rendered for real (AppShell, the real view-models, strict replay, Spurs followed) in every recorded match
 * state from S2 to S7, on a 412 × 2400 dp canvas with native text layout:
 * - A2: no text on the screen is ellipsized (names step down or wrap; scorer lines overflow as "+n").
 * - A10: Results rows keep their dims: 8 dp padding, 22 dp sides, 16 sp scorer lines, 4 dp between the sides, so
 *   a 0–0 is 64 dp, a row with one scorer line 80 dp and a row with two 96 dp.
 * Images are not loaded (the loader has no fetchers), so the test is offline.
 */
@OptIn(ExperimentalCoroutinesApi::class, DelicateCoilApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h2400dp-port-xhdpi")
class TodayRenderTest(private val scene: String) {

    @Suppress("DEPRECATION") // v1 runs effects eagerly, which the Unconfined main dispatcher relies on
    @get:Rule val compose = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<PlboxApp>()

    @Before fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(app).serviceLoaderEnabled(false).build())
        app.replay.strict = true
        check(app.replay(scene)) { "No replay scene '$scene'" }
        runBlocking {
            val have = app.prefs.current().followed
            (setOf(SPURS) - have).forEach { app.prefs.toggleFollow(it) }
            (have - setOf(SPURS)).forEach { app.prefs.toggleFollow(it) }
        }
    }

    @After fun tearDown() {
        app.replay(null)
        app.replay.strict = false
        Dispatchers.resetMain()
    }

    @Test fun today() {
        compose.setContent { PlTheme(dark = false) { AppShell(start = ShotsTest.link("today")) } }
        settle()
        ShotsTest.assertRecorded(app, scene)

        // A2: nothing ellipsized.
        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertTrue("Today rendered no text in $scene", texts.isNotEmpty())
        val cut = texts.flatMap { layouts(it) }.filter { l -> (0 until l.lineCount).any(l::isLineEllipsized) }
            .map { it.layoutInput.text.text }
        assertTrue("Ellipsized on Today in $scene: $cut", cut.isEmpty())

        // A10: Results row heights by the number of scorer lines.
        val density = app.resources.displayMetrics.density
        compose.onAllNodesWithTag("result-sides", useUnmergedTree = true).fetchSemanticsNodes().forEach { sides ->
            val row = requireNotNull(sides.parent)
            val lines = descendants(sides).count { it.config.getOrNull(SemanticsProperties.TestTag) == "result-scorers" }
            val dp = row.size.height / density
            val max = 64 + 16 * lines
            assertTrue("A Results row with $lines scorer line(s) is $dp dp in $scene (max $max)", dp <= max + 0.5f)
        }
    }

    private fun layouts(node: SemanticsNode): List<TextLayoutResult> {
        val out = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(out)
        return out
    }

    private fun descendants(node: SemanticsNode): List<SemanticsNode> = node.children.flatMap { listOf(it) + descendants(it) }

    /** Pumps Compose until the replayed network has been quiet for [QUIET_MS]. */
    private fun settle() {
        val http = app.http.dispatcher
        val deadline = System.currentTimeMillis() + 90_000
        var quietSince = System.currentTimeMillis()
        while (System.currentTimeMillis() < deadline) {
            compose.waitForIdle()
            val busy = http.runningCallsCount() > 0 || http.queuedCallsCount() > 0
            val now = System.currentTimeMillis()
            if (busy) quietSince = now else if (now - quietSince >= QUIET_MS) break
            Thread.sleep(100)
        }
        compose.waitForIdle()
    }

    companion object {
        private const val SPURS = "6"
        private const val QUIET_MS = 1_500L

        /** S2 (pre-early), S3 (pre), S4 (live1), S5 (ht), S6 (live2), S7 (ft). S1 has no recording. */
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun scenes(): List<Array<Any>> = listOf("pre-early", "pre", "live1", "ht", "live2", "ft").map { arrayOf(it) }
    }
}
