package com.plbox.app.ui.today

import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.plbox.app.PlboxApp
import com.plbox.app.data.TableModes
import com.plbox.app.data.frame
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
 * Today's T on the recorded Spurs v Fulham night (A1): the Table screen's mode at each moment, with the same
 * header and the same arrows. Runs the real TodayViewModel on the replay scenes, offline (strict replay).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TodayTableReplayTest {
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
        val t: TableSection get() = ui.sections.filterIsInstance<TableSection>().single { it.key == "T" }
        fun row(clubId: String): TableRowUi = (listOfNotNull(t.leader) + t.rows).single { it.club.id == clubId }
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

    @Test fun `at full time T is final for today with arrows vs the start of the day`() {
        val l = today("ft")
        assertEquals("Final for today", l.t.caption)
        assertEquals(8 to "▲3", l.row(SPURS).let { it.position to it.arrow })
        assertEquals(9 to "▼1", l.row(CHELSEA).let { it.position to it.arrow })
        assertEquals(10 to "▼1", l.row(NEWCASTLE).let { it.position to it.arrow })
        // The card's TableImpact names the same move as Spurs' arrow.
        val impact = l.ui.sections.filterIsInstance<FocusSection>().flatMap { it.cards }
            .first { it.clubId == SPURS }.lines.single { it.kind == LineKind.Impact }.text
        assertTrue(impact, "▲3" in impact)
    }

    @Test fun `before kick-off T is the table since the round started, as on the Table screen`() {
        val l = today("pre")
        assertEquals("Since Tue 1 Dec", l.t.caption)
        assertEquals(11 to "▼3", l.row(SPURS).let { it.position to it.arrow })
        // Chelsea sits outside "Around Spurs"; the Table screen's frame (the one T uses) gives it ▲3 from 11th.
        val all = l.core.all
        val table = requireNotNull(l.core.table)
        val frame = TableModes.frame(AppClock.now(), all)
        assertEquals("Since Tue 1 Dec", frame.header)
        val before = TableModes.tableAt(requireNotNull(frame.referenceAt), table, all)
        val now = table.rows.single { it.club.id == CHELSEA }.position
        val then = before.rows.single { it.club.id == CHELSEA }.position
        assertEquals(8 to 11, now to then)
    }

    private companion object {
        const val SPURS = "6"
        const val CHELSEA = "8"
        const val NEWCASTLE = "4"
    }
}
