package com.plbox.app.live

import android.app.Notification
import androidx.test.core.app.ApplicationProvider
import com.plbox.app.PlboxApp
import com.plbox.app.data.AlertSources
import com.plbox.app.data.Fpl
import com.plbox.app.data.momentumInfo
import com.plbox.app.data.pl.LineupsDto
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.live.AlertFixtures.FULHAM
import com.plbox.app.live.AlertFixtures.LONDON
import com.plbox.app.live.AlertFixtures.SPURS
import com.plbox.app.model.AppClock
import com.plbox.app.model.Lineup
import com.plbox.app.model.MatchState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.LocalDate

/**
 * Builds every notification the recorded match produced, scene by scene (pre-early → pre → live1 → ht →
 * goal-before → goal-after → live2 → ft), from the replay's real data through [AlertEngine], [LiveUpdates] and
 * [MatchNotifier], then asserts each one's channel, title, text and actions. The rendered text is written to
 * `build/alerts-notify/notifications.txt`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotificationsTest {
    private val app get() = ApplicationProvider.getApplicationContext<PlboxApp>()
    private val out = StringBuilder()

    @After fun tearDown() {
        app.replay(null)
    }

    private fun resource(name: String) = javaClass.classLoader!!.getResource("alerts/$name")!!.readText()

    private fun lastXi(file: String, clubId: String): Lineup? {
        val dto = PlApi.json.decodeFromString<LineupsDto>(resource(file))
        return listOfNotNull(dto.home, dto.away).firstNotNullOfOrNull { t -> PlMappers.lineup(t, clubId)?.takeIf { t.teamId == clubId } }
    }

    private fun asset(scene: String, key: String): String? =
        runCatching { app.assets.open("replay/$scene/$key.json").use { it.readBytes().decodeToString() } }.getOrNull()

    private val nextArsenal = AlertFixtures.match(
        state = MatchState.Scheduled, id = "2645334", homeId = SPURS, awayId = "3", home = null, away = null, clock = null, half = null,
        kickoff = Instant.parse("2026-12-06T16:30:00Z"),
    )

    /** One poll's snapshot from a replay scene: MATCH, EVENTS, LINEUPS, MSTATS, OFFICIALS, STANDINGS, MATCHES. */
    private suspend fun snapshot(scene: String): MatchSnapshot {
        assertTrue(app.replay(scene))
        val league = app.league
        val d = league.detail("2645324", force = true)
        val m = d.match
        val week = league.matchweek(13, force = true)
        val rows = AlertTable.lines(league.table(force = true))
        val today = week.filter { it.kickoff.atZone(LONDON).toLocalDate() == LocalDate.of(2026, 12, 3) }
        val fpl = AlertSources.parseFpl(PlApi.json.parseToJsonElement(resource("fpl_boot_tot_ful.json")))
        val boot = Fpl.parseBoot(PlApi.json.decodeFromString<Fpl.BootDto>(resource("fpl_boot_tot_ful.json")), AppClock.now())
        return MatchSnapshot(
            match = m, now = AppClock.now(),
            events = if (m.started) d.events else null,
            homeLineup = d.homeLineup, awayLineup = d.awayLineup,
            homeLastXi = lastXi("lineups_2645314.json", SPURS), awayLastXi = lastXi("lineups_2645309.json", FULHAM),
            calls = asset(scene, "v2_matches_2645324_commentary")?.let { AlertSources.parseCalls(PlApi.json.parseToJsonElement(it)) },
            stats = d.stats, notes = asset(scene, "v1_matches_2645324_momentum")?.let { AlertSources.parseNotes(PlApi.json.parseToJsonElement(it)) },
            periods = if (m.started) league.momentumInfo(m.id, force = true).periods else emptyList(),
            referee = d.referee, table = TableContext(rows, today, AlertTable.counted(rows, today, week)),
            next = mapOf(SPURS to nextArsenal), clubMatchNumber = mapOf(SPURS to 13, FULHAM to 13), fpl = fpl,
            boot = boot,
        )
    }

    private fun Notification.text(key: String) = extras.getCharSequence(key)?.toString()

    private fun dump(n: Notification, tag: String) {
        out.appendLine("  [$tag] channel=${n.channelId}")
        out.appendLine("    title: ${n.text(Notification.EXTRA_TITLE)}")
        out.appendLine("    text:  ${n.text(Notification.EXTRA_TEXT)}")
        n.text(Notification.EXTRA_BIG_TEXT)?.let { big -> big.lines().forEach { out.appendLine("    big:   $it") } }
        n.text(Notification.EXTRA_SUB_TEXT)?.let { out.appendLine("    sub:   $it") }
        if (!n.actions.isNullOrEmpty()) out.appendLine("    actions: ${n.actions.joinToString(" | ") { it.title }}")
        n.group?.let { out.appendLine("    group: $it") }
    }

    @Test fun `every notification of the recorded match`() = runBlocking {
        val notifier = MatchNotifier(app, icons = false)
        val scope = AlertFixtures.scope()
        var state = MatchAlertState()
        val posted = LinkedHashMap<String, Notification>()
        val live = LinkedHashMap<String, LiveUpdateModel?>()
        for (scene in listOf("pre-early", "pre", "live1", "ht", "goal-before", "goal-after", "live2", "ft")) {
            val snap = snapshot(scene)
            val r = AlertEngine.step(state, snap, scope, LONDON)
            state = r.state
            out.appendLine("== $scene · ${snap.now} · ${AlertCopy.scoreLine(snap.match)} ${snap.match.clockLabel ?: snap.match.state}")
            for (op in r.ops) when (op) {
                is AlertOp.Cancel -> out.appendLine("  cancel ${op.tag}")
                is AlertOp.Post -> {
                    val n = notifier.notification(op.spec)
                    posted["$scene ${op.spec.tag}"] = n
                    out.appendLine("  post ${op.spec.tag}${if (op.spec.silent) " (silent)" else " (alerts)"}${if (op.spec.onlyAlertOnce) " onlyAlertOnce" else ""}")
                    dump(n, op.spec.tag)
                }
            }
            val model = LiveUpdates.build(snap, state, SPURS, emptyList(), muted = false, LONDON)
            live[scene] = model
            if (model == null) {
                out.appendLine("  live update: none")
            } else {
                state = state.copy(progress = maxOf(state.progress, model.progress))
                val n = notifier.live(model, promote = true)
                out.appendLine("  live update (${model.phase}) chip=${model.chip ?: "-"} countdown=${model.countdownTo ?: "-"} bar=${model.segments.joinToString("+")} at ${model.progress} points=${model.points.joinToString { "${it.position}${if (it.red) "R" else ""}:${it.clubId}" }}")
                dump(n, "live")
                assertEquals(listOf(AlertCopy.MUTE, AlertCopy.UNPIN), n.actions.map { it.title.toString() })
                assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
                assertEquals(Channels.LIVE, n.channelId)
            }
            out.appendLine()
        }
        File("build/alerts-notify").mkdirs()
        File("build/alerts-notify/notifications.txt").writeText(out.toString())

        // Line-ups at S3: the followed club's changes against its last XI, the XI as text, Fulham appended.
        val xi = posted.getValue("pre lineups:2645324")
        assertEquals(Channels.PREMATCH, xi.channelId)
        assertTrue(xi.text(Notification.EXTRA_TITLE)!!.startsWith("Spurs XI"))
        assertTrue(xi.text(Notification.EXTRA_BIG_TEXT)!!.contains("4-3-1-2: Kinsky; "))
        assertTrue(xi.text(Notification.EXTRA_BIG_TEXT)!!.lines().last().startsWith("Fulham "))
        assertEquals(listOf(AlertCopy.SEE_LINEUPS), xi.actions.map { it.title.toString() })

        // live1: Muniz's goal alerts; the kick-off notification was already old.
        val g1 = posted.getValue("live1 goal:2645324:1")
        assertEquals(Channels.GOALS, g1.channelId)
        assertEquals("Spurs 0–1 Fulham", g1.text(Notification.EXTRA_TITLE))
        assertEquals("Fulham lead · Muniz 21' · assist Robinson", g1.text(Notification.EXTRA_TEXT))
        assertEquals(listOf(AlertCopy.MUTE), g1.actions.map { it.title.toString() })
        assertEquals("match:2645324", g1.group)

        // Half-time: scorers, then MSTATS.
        val ht = posted.getValue("ht ht:2645324")
        assertEquals("Half-time · Spurs 0–1 Fulham", ht.text(Notification.EXTRA_TITLE))
        assertEquals("Fulham: Muniz 21' · xG 0.20–0.62 · on target 0–2", ht.text(Notification.EXTRA_TEXT))

        // Bergvall's equaliser.
        val g2 = posted.getValue("goal-after goal:2645324:2")
        assertEquals("Spurs 1–1 Fulham", g2.text(Notification.EXTRA_TITLE))
        assertEquals("Spurs equalise · Bergvall 60' · assist Marmoush", g2.text(Notification.EXTRA_TEXT))

        // Full time: the only notification left; TableImpact from STANDINGS, final (the round's last match).
        val ft = posted.getValue("ft ft:2645324")
        assertEquals(Channels.EVENTS, ft.channelId)
        assertEquals("Full time · Spurs 1–1 Fulham", ft.text(Notification.EXTRA_TITLE))
        assertEquals("Draw · up to 8th ▲3", ft.text(Notification.EXTRA_TEXT))
        val big = ft.text(Notification.EXTRA_BIG_TEXT)!!.lines()
        assertEquals("Draw · up to 8th ▲3 · 19 pts", big.first())
        assertTrue("Spurs: Bergvall 60'" in big && "Fulham: Muniz 21'" in big)
        assertEquals("Next · Sun 6 Dec · 16:30 · Arsenal (H)", big.last())
        assertEquals(setOf("ft:2645324"), state.posted)

        // The Live Update per phase.
        assertNull(live["pre-early"])
        live.getValue("pre")!!.let {
            assertEquals(LivePhase.Pre, it.phase)
            assertEquals("Spurs v Fulham", it.title)
            assertTrue(it.text, it.text.startsWith("Kick-off 20:00 · 4-3-1-2"))
            assertNull(it.chip)
            assertNull(it.scoreChip)
        }
        live.getValue("live1")!!.let {
            assertEquals("Spurs 0–1 Fulham", it.title)
            assertEquals("22' · Muniz 21'", it.text)
            assertEquals("TOT\u20090–1", it.chip)
            assertEquals(ScoreChip("TOT", "FUL", "0–1"), it.scoreChip)
            assertEquals("TOT\u20090–1\u2009FUL", it.scoreChip!!.both)
            assertEquals(22, it.progress)
        }
        live.getValue("ht")!!.let {
            assertEquals("Half-time · back about 21:02", it.text)
            assertEquals("TOT\u20090–1", it.chip)
            assertEquals("0–1", it.scoreChip!!.betweenCrests)
            assertEquals(47, it.segments[0])
            assertEquals(47, it.progress)
        }
        live.getValue("goal-after")!!.let {
            assertEquals("Spurs 1–1 Fulham", it.title)
            assertTrue(it.text, it.text.endsWith("· Bergvall 60'"))
            assertEquals(2, it.points.size)
            assertEquals(47 + 15, it.points[1].position)
        }
        assertNull(live["ft"])
    }

    @Test fun `line-ups name who is not in squad by the Line-ups section's rule`() = runBlocking {
        // Maddison started the last match and is in neither the XI nor the bench; Richarlison (FPL "not included in
        // squad") is no regular, so the alert never names him.
        var state = AlertEngine.step(MatchAlertState(), snapshot("pre-early"), AlertFixtures.scope(), LONDON).state
        val r = AlertEngine.step(state, snapshot("pre"), AlertFixtures.scope(), LONDON)
        state = r.state
        val spec = r.ops.filterIsInstance<AlertOp.Post>().map { it.spec }.single { it.tag == "lineups:2645324" }
        val big = spec.bigText!!
        assertTrue(big, "Not in squad: Maddison" in big.lines())
        assertTrue(big, "Richarlison" !in big)
        // Told once: not again under Out.
        assertTrue(spec.text, "Maddison" !in spec.text)
    }

    @Test fun `test alert replays a real goal`() {
        val m = AlertFixtures.match(state = MatchState.FullTime, id = "2645314", homeId = "56", awayId = SPURS, home = 0, away = 2, clock = 95)
        val goals = listOf(
            AlertFixtures.goal(SPURS, "Maddison", 34, assist = "Kudus"),
            AlertFixtures.goal(SPURS, "Marmoush", 77),
        )
        val spec = TestAlert.spec(m, goals, goals.last())
        assertEquals("Sunderland 0–2 Spurs", spec.title)
        assertEquals("Spurs extend the lead · Marmoush 77'", spec.text)
        assertEquals("Test", spec.subText)
        val n = runBlocking { MatchNotifier(app, icons = false).notification(spec) }
        assertEquals("Test", n.text(Notification.EXTRA_SUB_TEXT))
        assertEquals(Channels.GOALS, n.channelId)
    }

    @Test fun `highlights come from the content feed`() {
        val url = AlertSources.parseHighlights(PlApi.json.parseToJsonElement(resource("content_2645314.json")))
        assertEquals("https://www.youtube.com/watch?v=-maE2V49pIU", url)
    }

    @Test fun `momentum notes carry red-card reasons and real half lengths`() {
        val notes = AlertSources.parseNotes(PlApi.json.parseToJsonElement(resource("momentum_2645256.json")))
        assertEquals(listOf("RC" to "Violent Conduct", "Y2C" to "Foul"), notes.cards.filter { it.type != "YC" }.map { it.type to it.reason })
        assertEquals(listOf(55, 51), notes.periods.map { it.lengthMin })
        assertEquals(listOf(6, 6), notes.periods.map { it.announcedMin })
        assertEquals(2, notes.subs.count { it.reason == "Injury" })
    }
}
