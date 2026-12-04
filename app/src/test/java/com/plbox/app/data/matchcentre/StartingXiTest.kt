package com.plbox.app.data.matchcentre

import com.plbox.app.data.MatchCentre
import com.plbox.app.data.pl.EventsDto
import com.plbox.app.data.pl.LineupsDto
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.model.Lineup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The S4–S8 pitch shows the XI and shape a side started with (content.md 4.4), from the recorded Spurs v Fulham. */
class StartingXiTest {
    private fun replay(scene: String, file: String): String =
        listOf("src/debug/assets/replay", "app/src/debug/assets/replay").map { File(it, "$scene/$file") }.first { it.exists() }.readText()

    private fun spurs(scene: String): Lineup =
        PlMappers.lineup(PlApi.json.decodeFromString<LineupsDto>(replay(scene, "v3_matches_2645324_lineups.json")).home!!, "6")!!

    private fun events(scene: String) =
        PlMappers.events(PlApi.json.decodeFromString<EventsDto>(replay(scene, "v1_matches_2645324_events.json")), "6", "54")

    /** Kinsky, Porro, van Hecke, van de Ven, Udogie, Gray, Tonali, Mateus Fernandes, Gallagher, Marmoush, Williams-Barnett. */
    private val preXi = setOf("485055", "441164", "469142", "491279", "487053", "547701", "432422", "551226", "232787", "438234", "611917")

    @Test fun `a seeded first shape draws 4-3-1-2 with Porro at right back and Gray in midfield`() {
        val first = StartingXi.shapeOf(spurs("pre"))
        val live2 = spurs("live2")
        assertEquals("4-3-3", live2.formation)
        val shown = StartingXi.resolve(live2, StartingXi.decode(StartingXi.encode(first)), "433")
        assertEquals("4-3-1-2", shown.formation)
        assertEquals(listOf(1, 4, 3, 1, 2), shown.lines.map { it.size })
        assertEquals("Porro", shown.lines[1].last().ref.name.last)
        assertEquals(true, shown.lines[2].any { it.ref.name.last == "Gray" })
    }

    @Test fun `without a first shape the pitch keeps the starters, never a substitute, at live2 and full time`() {
        assertEquals(preXi, spurs("pre").lines.flatten().map { it.ref.id }.toSet())
        listOf("live2", "ft").forEach { scene ->
            val current = spurs(scene)
            val shown = StartingXi.resolve(current, null, "433")
            assertEquals("4-3-3", shown.formation)
            val ids = shown.lines.flatten().map { it.ref.id }
            assertEquals(11, ids.size)
            assertEquals(preXi, ids.toSet())
            val bench = current.bench.map { it.ref.id }.toSet()
            assertTrue(ids.none { it in bench })
            // Every starter who went off carries his off minute (the pitch's "↓46'" badge).
            val marks = MatchCentre.marks(events(scene))
            listOf("Porro", "van Hecke", "Gallagher").forEach { n ->
                val p = shown.lines.flatten().single { it.ref.name.last == n }
                assertNotNull("$n has an off badge at $scene", marks[p.ref.id]?.off)
            }
        }
    }

    @Test fun `the label falls back to MATCH's formation without MOMENTUM, and Opta's digits are dashed`() {
        assertEquals("4-3-3", StartingXi.resolve(spurs("live2"), null, null).formation)
        assertEquals("4-2-3-1", StartingXi.formationLabel("4231"))
        assertEquals("4-3-3", StartingXi.formationLabel("4-3-3"))
        assertNull(StartingXi.formationLabel(""))
    }

    @Test fun `a shape with a missing player is ignored`() {
        assertNull(StartingXi.decode("4-4-2|1;2,3"))
        assertNull(StartingXi.decode(null))
    }
}
