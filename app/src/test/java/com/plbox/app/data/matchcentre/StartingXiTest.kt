package com.plbox.app.data.matchcentre

import com.plbox.app.data.pl.EventsDto
import com.plbox.app.data.pl.LineupsDto
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.model.Lineup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/** The S4–S8 pitch shows the XI and shape a side started with (content.md 4.4), from the recorded Spurs v Fulham. */
class StartingXiTest {
    private fun replay(scene: String, file: String): String =
        listOf("src/debug/assets/replay", "app/src/debug/assets/replay").map { File(it, "$scene/$file") }.first { it.exists() }.readText()

    private fun spurs(scene: String): Lineup =
        PlMappers.lineup(PlApi.json.decodeFromString<LineupsDto>(replay(scene, "v3_matches_2645324_lineups.json")).home!!, "6")!!

    private val live2Events by lazy {
        PlMappers.events(PlApi.json.decodeFromString<EventsDto>(replay("live2", "v1_matches_2645324_events.json")), "6", "54")
    }

    private fun idsByLine(l: Lineup) = l.lines.map { line -> line.map { it.ref.name.last } }

    @Test fun `the shape first seen before kick-off comes back with Porro at right back and Gray in midfield`() {
        val first = StartingXi.shapeOf(spurs("pre"))
        val live2 = spurs("live2")
        assertEquals("4-3-3", live2.formation)
        val shown = StartingXi.resolve(live2, StartingXi.decode(StartingXi.encode(first)), live2Events)
        assertEquals("4-3-1-2", shown.formation)
        assertEquals(listOf(1, 4, 3, 1, 2), shown.lines.map { it.size })
        assertEquals("Porro", shown.lines[1].last().ref.name.last)
        assertEquals(true, shown.lines[2].any { it.ref.name.last == "Gray" })
    }

    @Test fun `without a first shape the pitch shows who is on it now, in the current shape`() {
        val live2 = spurs("live2")
        val shown = StartingXi.resolve(live2, null, live2Events)
        assertEquals("4-3-3", shown.formation)
        val names = idsByLine(shown).flatten()
        // Kudus for Porro, Bergvall for Gallagher, Senesi for van Hecke at 46'.
        listOf("Kudus", "Bergvall", "Senesi").forEach { assertEquals(it, names.single { n -> n == it }) }
        listOf("Porro", "Gallagher", "van Hecke").forEach { assertEquals(false, it in names) }
    }

    @Test fun `a shape with a missing player is ignored`() {
        assertNull(StartingXi.decode("4-4-2|1;2,3"))
        assertNull(StartingXi.decode(null))
    }
}
