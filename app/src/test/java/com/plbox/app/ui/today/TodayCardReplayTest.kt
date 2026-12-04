package com.plbox.app.ui.today

import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.plbox.app.PlboxApp
import com.plbox.app.model.AppClock
import com.plbox.app.ui.Format
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Today's focus card on the recorded Spurs v Fulham night. A5: one clock: in live2 MATCH.clock says 70 while the
 * commentary already stamps 71' (Larsson on, King off); the card's chip, its Now line and T's live chip all read
 * 71'; half-time and full time are untouched. A4: after full time the FPL performer is a fact line, not a panel
 * caption. Runs the real TodayViewModel on the replay scenes, offline (strict replay).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TodayCardReplayTest {
    private val app get() = ApplicationProvider.getApplicationContext<PlboxApp>()

    @Before fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    @After fun tearDown() {
        app.replay(null)
        app.replay.strict = false
        Dispatchers.resetMain()
    }

    private class Loaded(val core: TodayCore, val ui: TodayUi) {
        val card: FocusCardUi get() = ui.sections.filterIsInstance<FocusSection>().flatMap { it.cards }.first { it.clubId == SPURS }
        val texts: List<String> get() = listOfNotNull(card.status, card.detail) + card.lines.map { it.text }
        fun tableLive(clubId: String): String? =
            ui.sections.filterIsInstance<TableSection>().firstOrNull()?.let { t -> (listOfNotNull(t.leader) + t.rows).firstOrNull { it.club.id == clubId }?.live }
    }

    private fun today(scene: String): Loaded {
        app.replay.strict = true
        check(app.replay(scene))
        runBlocking {
            val have = app.prefs.current().followed
            (setOf(SPURS) - have).forEach { app.prefs.toggleFollow(it) }
            (have - setOf(SPURS)).forEach { app.prefs.toggleFollow(it) }
        }
        val vm = TodayViewModel(app)
        try {
            vm.prime()
            val deadline = System.currentTimeMillis() + 60_000
            while ((vm.core.state.value.loading || vm.extras.state.value.loading) && System.currentTimeMillis() < deadline) Thread.sleep(50)
            val core = requireNotNull(vm.core.state.value.value) { "Today didn't load: ${vm.core.state.value.error}" }
            return Loaded(core, TodayBuilder(core, vm.extras.state.value.value, AppClock.now(), Format.zone()).build(null))
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    @Test fun `live2 - the chip never reads earlier than the newest event shown`() {
        val l = today("live2")
        val raw = l.core.focus.single { it.match.id == MATCH }.match
        assertEquals("the recording's MATCH.clock", 70, raw.clockMinutes)
        assertEquals("71'", l.card.match.clockLabel)
        assertTrue(l.texts.toString(), "71' · Fulham: Larsson on, King off" in l.texts)
        // T's live chip uses the same clamped match.
        l.tableLive(SPURS)?.let { assertTrue(it, it.endsWith("71'")) }
    }

    @Test fun `half-time and full time keep their own labels`() {
        assertEquals("HT", today("ht").card.match.clockLabel)
        assertEquals("FT", today("ft").card.match.clockLabel)
    }

    @Test fun `S7 and S8 show the performer line once, with its reason, and no caption in the panel (A4)`() {
        for (scene in listOf("ft", "next-morning")) {
            val card = today(scene).card
            val perf = card.lines.filter { it.kind == LineKind.Performer }
            assertEquals("$scene: ${card.lines.map { it.text }}", listOf("Top performer · 1 goal · FPL bonus 1 (provisional)"), perf.map { it.text })
            // The plate carries the player; the FPL reason is not repeated in the panel (E1's rated caption may be).
            val player = card.home.player
            assertTrue("$scene: ${player?.caption}", player?.caption?.contains("FPL") != true)
        }
    }

    private companion object {
        const val SPURS = "6"
        const val MATCH = "2645324"
    }
}
