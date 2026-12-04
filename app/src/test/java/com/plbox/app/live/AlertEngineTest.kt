package com.plbox.app.live

import com.plbox.app.data.Alert
import com.plbox.app.live.AlertFixtures.FULHAM
import com.plbox.app.live.AlertFixtures.KICKOFF
import com.plbox.app.live.AlertFixtures.LONDON
import com.plbox.app.live.AlertFixtures.SPURS
import com.plbox.app.live.AlertFixtures.card
import com.plbox.app.live.AlertFixtures.goal
import com.plbox.app.live.AlertFixtures.match
import com.plbox.app.live.AlertFixtures.scope
import com.plbox.app.model.EventKind
import com.plbox.app.model.Half
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.MatchState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

/** The catalogue's triggers and lifecycle (content.md 6.3, 6.5), poll by poll, without a device. */
class AlertEngineTest {

    private var state = MatchAlertState()

    private fun at(minute: Long): Instant = KICKOFF.plus(Duration.ofMinutes(minute))

    private fun poll(
        m: Match,
        events: List<MatchEvent>? = emptyList(),
        calls: List<Call>? = null,
        now: Instant = at(m.clockMinutes?.toLong()?.let { if (m.half == Half.Second) it + 16 else it } ?: 0),
        scope: AlertScope = scope(),
        table: TableContext? = null,
    ): List<AlertOp> {
        val r = AlertEngine.step(state, MatchSnapshot(m, now, events = events, calls = calls, table = table), scope, LONDON)
        state = r.state
        return r.ops
    }

    private fun List<AlertOp>.posts() = filterIsInstance<AlertOp.Post>().map { it.spec }.filter { !it.summary }
    private fun List<AlertOp>.cancels() = filterIsInstance<AlertOp.Cancel>().map { it.tag }

    @Test fun `kick-off alerts once and is cancelled at the first goal`() {
        poll(match(state = MatchState.Scheduled, home = null, away = null, clock = null, half = null), now = at(-10))
        val ko = poll(match(clock = 1)).posts().single()
        assertEquals("ko:2645324", ko.tag)
        assertEquals("Kick-off · Spurs v Fulham", ko.title)
        assertEquals("Tottenham Hotspur Stadium", ko.text)
        assertFalse(ko.silent)
        assertTrue(poll(match(clock = 2)).isEmpty())
        val ops = poll(match(clock = 22, away = 1), listOf(goal(FULHAM, "Muniz", 21, assist = "Robinson")))
        assertEquals(listOf("ko:2645324"), ops.cancels())
        val g = ops.posts().single()
        assertEquals("goal:2645324:1", g.tag)
        assertEquals("Spurs 0–1 Fulham", g.title)
        assertEquals("Fulham lead · Muniz 21' · assist Robinson", g.text)
        assertEquals(listOf(AlertCopy.MUTE), g.actions.map { it.label })
        assertEquals(LargeIcon(FULHAM, "Muniz"), g.icon)
    }

    @Test fun `a goal before EVENTS names it says scorer to follow, then fills in silently`() {
        poll(match(clock = 59, half = Half.Second, away = 1), listOf(goal(FULHAM, "Muniz", 21)))
        val first = poll(match(clock = 61, half = Half.Second, home = 1, away = 1), listOf(goal(FULHAM, "Muniz", 21))).posts().single()
        assertEquals("Spurs equalise · 61' · scorer to follow", first.text)
        assertEquals("goal:2645324:2", first.tag)
        val fill = poll(
            match(clock = 62, half = Half.Second, home = 1, away = 1),
            listOf(goal(FULHAM, "Muniz", 21), goal(SPURS, "Bergvall", 60, assist = "Marmoush")),
        ).posts().single()
        assertEquals("goal:2645324:2", fill.tag)
        assertEquals("Spurs equalise · Bergvall 60' · assist Marmoush", fill.text)
        assertTrue(fill.silent && fill.onlyAlertOnce)
    }

    @Test fun `first sight mid-match folds old goals in silently and alerts recent ones`() {
        val ops = poll(match(clock = 58, half = Half.Second, home = 1, away = 1), listOf(goal(FULHAM, "Muniz", 21), goal(SPURS, "Bergvall", 55)))
        val posts = ops.posts()
        assertEquals(listOf("goal:2645324:1", "goal:2645324:2"), posts.map { it.tag })
        assertTrue(posts[0].silent)
        assertFalse(posts[1].silent)
        assertTrue(ops.posts().none { it.tag.startsWith("ko:") })
    }

    @Test fun `several goals in one poll keep their own tags and only the last sounds`() {
        poll(match(clock = 70, half = Half.Second, home = 0, away = 0))
        val ops = poll(match(clock = 74, half = Half.Second, home = 2, away = 1), listOf(goal(SPURS, "Marmoush", 71), goal(FULHAM, "Iwobi", 72), goal(SPURS, "Gallagher", 73)))
        val posts = ops.posts()
        assertEquals(listOf("Spurs 1–0 Fulham", "Spurs 1–1 Fulham", "Spurs 2–1 Fulham"), posts.map { it.title })
        assertEquals(listOf("Spurs lead · Marmoush 71'", "Fulham equalise · Iwobi 72'", "Spurs lead · Gallagher 73'"), posts.map { it.text })
        assertEquals(listOf(true, true, false), posts.map { it.silent })
        val summary = ops.filterIsInstance<AlertOp.Post>().single { it.spec.summary }.spec
        assertEquals("Spurs 2–1 Fulham · 3 goals", summary.text)
        assertEquals(3, state.counter)
    }

    @Test fun `a ruled-out goal replaces its own notification and the counter never goes back`() {
        poll(match(clock = 22), emptyList())
        poll(match(clock = 24, home = 1), listOf(goal(SPURS, "Marmoush", 23)))
        val ops = poll(match(clock = 26, home = 0), emptyList(), calls = listOf(Call("contentious referee decisions", "25'", "VAR Decision: No Goal Tottenham Hotspur.")))
        val out = ops.posts().single()
        assertEquals("goal:2645324:1", out.tag)
        assertEquals("Spurs 0–0 Fulham", out.title)
        assertEquals("Goal ruled out · Marmoush 23' · VAR", out.text)
        assertFalse(out.silent)
        val next = poll(match(clock = 30, home = 1), listOf(goal(SPURS, "Gallagher", 29))).posts().single()
        assertEquals("goal:2645324:2", next.tag)
        assertEquals("Spurs lead · Gallagher 29'", next.text)
    }

    @Test fun `penalty is held one poll, then saved under the same tag`() {
        poll(match(clock = 66, half = Half.Second, home = 1, away = 1))
        val won = Call("penalty won", "67'", "Penalty Tottenham Hotspur. Conor Gallagher draws a foul in the penalty area.", team1 = SPURS, at = at(83))
        assertTrue(poll(match(clock = 67, half = Half.Second, home = 1, away = 1), calls = listOf(won)).posts().isEmpty())
        val posted = poll(match(clock = 68, half = Half.Second, home = 1, away = 1), calls = listOf(won)).posts().single()
        assertEquals("pen:2645324:1", posted.tag)
        assertEquals("Penalty to Spurs · won by Gallagher · 67'", posted.text)
        val saved = Call("penalty saved", "68'", "Penalty saved! Omar Marmoush (Tottenham Hotspur) fails to capitalise on this great opportunity.", team1 = SPURS, at = at(85))
        val out = poll(match(clock = 69, half = Half.Second, home = 1, away = 1), calls = listOf(won, saved)).posts().single()
        assertEquals("pen:2645324:1", out.tag)
        assertEquals("Penalty saved · Marmoush · 68'", out.text)
    }

    @Test fun `VAR's No Penalty inside the hold means nothing posts, after it an overturn alerts`() {
        poll(match(clock = 40))
        val won = Call("penalty won", "41'", "Penalty Fulham. Calvin Bassey draws a foul in the penalty area.", team1 = FULHAM, at = at(41))
        val no = Call("contentious referee decisions", "42'", "VAR Decision: No Penalty Fulham.", at = at(41).plusSeconds(43))
        poll(match(clock = 41), calls = listOf(won))
        assertTrue(poll(match(clock = 42), calls = listOf(won, no)).posts().isEmpty())

        state = MatchAlertState()
        poll(match(clock = 40))
        poll(match(clock = 41), calls = listOf(won))
        poll(match(clock = 42), calls = listOf(won))
        val over = poll(match(clock = 43), calls = listOf(won, no)).posts().single()
        assertEquals("Penalty overturned · VAR · 41'", over.text)
    }

    @Test fun `red card from MATCH first, named from EVENTS silently, staff cards cancelled`() {
        poll(match(clock = 57, half = Half.Second))
        val red = poll(match(clock = 58, half = Half.Second, awayReds = 1)).posts().single()
        assertEquals("red:2645324:away:1", red.tag)
        assertEquals("Red card · Fulham down to 10 · 58'", red.text)
        val named = poll(
            match(clock = 59, half = Half.Second, awayReds = 1),
            listOf(card(FULHAM, "Bassey", 40, EventKind.YellowCard), card(FULHAM, "Bassey", 58, EventKind.SecondYellow)),
        ).posts().single()
        assertEquals("Red card · Fulham down to 10 · Bassey 58' (second yellow)", named.text)
        assertTrue(named.silent)

        state = MatchAlertState()
        poll(match(clock = 57, half = Half.Second))
        poll(match(clock = 58, half = Half.Second, homeReds = 1))
        val staff = poll(match(clock = 59, half = Half.Second, homeReds = 1), listOf(card(SPURS, null, 58, EventKind.RedCard)))
        assertEquals(listOf("red:2645324:home:1"), staff.cancels())
        assertTrue(staff.posts().isEmpty())
    }

    @Test fun `half-time posts once, cancels kick-off and carries the scorers`() {
        poll(match(clock = 1))
        poll(match(clock = 22, away = 1), listOf(goal(FULHAM, "Muniz", 21)))
        val ht = poll(match(state = MatchState.HalfTime, away = 1, clock = 47), listOf(goal(FULHAM, "Muniz", 21)), now = at(48)).posts().single()
        assertEquals("ht:2645324", ht.tag)
        assertEquals("Half-time · Spurs 0–1 Fulham", ht.title)
        assertEquals("Fulham: Muniz 21'", ht.text)
        assertTrue(poll(match(state = MatchState.HalfTime, away = 1, clock = 47), listOf(goal(FULHAM, "Muniz", 21)), now = at(50)).posts().isEmpty())
    }

    @Test fun `full time leaves one notification and its BigText holds every fact`() {
        poll(match(clock = 1))
        poll(match(clock = 22, away = 1), listOf(goal(FULHAM, "Muniz", 21)))
        poll(match(clock = 61, half = Half.Second, home = 1, away = 1), listOf(goal(FULHAM, "Muniz", 21), goal(SPURS, "Bergvall", 60)))
        val ft = poll(
            match(state = MatchState.FullTime, home = 1, away = 1, clock = 95, half = Half.Second),
            listOf(goal(FULHAM, "Muniz", 21), goal(SPURS, "Bergvall", 60)), now = at(117),
        )
        assertTrue(ft.cancels().containsAll(listOf("goal:2645324:1", "goal:2645324:2")))
        assertFalse("ko:2645324" in state.posted)
        val spec = ft.posts().single()
        assertEquals("ft:2645324", spec.tag)
        assertEquals("Full time · Spurs 1–1 Fulham", spec.title)
        assertEquals("Draw", spec.text)
        assertEquals(listOf("Draw", "Spurs: Bergvall 60'", "Fulham: Muniz 21'"), spec.lines)
        assertFalse(spec.silent)
        assertEquals(setOf("ft:2645324"), state.posted)
    }

    @Test fun `a match that finished offline posts only FT, silent when old, nothing after three hours`() {
        val m = match(state = MatchState.FullTime, home = 1, away = 1, clock = 95, half = Half.Second)
        val events = listOf(goal(FULHAM, "Muniz", 21), goal(SPURS, "Bergvall", 60))
        val fresh = poll(m, events, now = at(120)).posts()
        assertEquals(listOf("ft:2645324"), fresh.map { it.tag })
        assertFalse(fresh.single().silent)
        state = MatchAlertState()
        assertTrue(poll(m, events, now = at(160)).posts().single().silent)
        state = MatchAlertState()
        assertTrue(poll(m, events, now = at(115 + 181)).posts().isEmpty())
    }

    @Test fun `belled matches follow their own defaults`() {
        val belled = scope(followed = emptySet(), main = null, belled = true)
        poll(match(state = MatchState.Scheduled, home = null, away = null, clock = null, half = null), now = at(-10), scope = belled)
        assertTrue(poll(match(clock = 1), scope = belled).posts().isEmpty()) // no kick-off
        assertEquals("Spurs lead · Marmoush 23'", poll(match(clock = 24, home = 1), listOf(goal(SPURS, "Marmoush", 23)), scope = belled).posts().single().text)
        assertTrue(poll(match(state = MatchState.HalfTime, home = 1, clock = 46), listOf(goal(SPURS, "Marmoush", 23)), now = at(47), scope = belled).posts().isEmpty())
        val ft = poll(match(state = MatchState.FullTime, home = 1, clock = 95, half = Half.Second), listOf(goal(SPURS, "Marmoush", 23)), now = at(117), scope = belled).posts().single()
        assertEquals("Marmoush 23'", ft.text)
    }

    @Test fun `muted matches post nothing but a silent full time`() {
        val muted = scope(muted = true)
        poll(match(clock = 1), scope = muted)
        assertTrue(poll(match(clock = 24, home = 1), listOf(goal(SPURS, "Marmoush", 23)), scope = muted).isEmpty())
        val ft = poll(match(state = MatchState.FullTime, home = 1, clock = 95, half = Half.Second), listOf(goal(SPURS, "Marmoush", 23)), now = at(117), scope = muted).posts().single()
        assertTrue(ft.silent)
        assertEquals("Win", ft.text)
    }

    @Test fun `the match on screen gets its goal silently, other matches still sound`() {
        VisibleMatch.show("2645324")
        try {
            val m = match(clock = 61, half = Half.Second, home = 1, away = 1)
            poll(match(clock = 59, half = Half.Second, away = 1), listOf(goal(FULHAM, "Muniz", 21)), scope = scope().copy(visible = VisibleMatch.shows(m.id)))
            val g = poll(m, listOf(goal(FULHAM, "Muniz", 21), goal(SPURS, "Bergvall", 60)), scope = scope().copy(visible = VisibleMatch.shows(m.id))).posts().single()
            assertEquals("goal:2645324:2", g.tag)
            assertEquals("Spurs equalise · Bergvall 60'", g.text)
            assertTrue(g.silent)

            VisibleMatch.hide("2645324")
            state = MatchAlertState()
            poll(match(clock = 59, half = Half.Second, away = 1), listOf(goal(FULHAM, "Muniz", 21)), scope = scope().copy(visible = VisibleMatch.shows(m.id)))
            val loud = poll(m, listOf(goal(FULHAM, "Muniz", 21), goal(SPURS, "Bergvall", 60)), scope = scope().copy(visible = VisibleMatch.shows(m.id))).posts().single()
            assertFalse(loud.silent)
        } finally {
            VisibleMatch.hide("2645324")
        }
    }

    @Test fun `rows switched off stay quiet`() {
        val noGoals = scope(rows = mapOf(Alert.Goals to false, Alert.Kickoff to false))
        assertTrue(poll(match(clock = 1), scope = noGoals).isEmpty())
        assertTrue(poll(match(clock = 24, home = 1), listOf(goal(SPURS, "Marmoush", 23)), scope = noGoals).posts().isEmpty())
        assertEquals(1, state.counter)
    }

    @Test fun `ban alert fires when the live count crosses a threshold`() {
        state = MatchAlertState(attached = true, flags = setOf("ko", "xi"), preYellows = mapOf("491279" to 4))
        val m = match(clock = 71, half = Half.Second)
        val yellow = MatchEvent("yellowcard:6:491279:71", EventKind.YellowCard, Half.Second, 71, SPURS, "491279", null, player = AlertFixtures.name("van de Ven"))
        val next = match(state = MatchState.Scheduled, homeId = SPURS, awayId = "3", kickoff = Instant.parse("2026-12-06T16:30:00Z"), home = null, away = null, id = "2645334")
        val r = AlertEngine.step(state, MatchSnapshot(m, at(87), events = listOf(yellow), next = mapOf(SPURS to next), clubMatchNumber = mapOf(SPURS to 13)), scope(), LONDON)
        val ban = r.ops.filterIsInstance<AlertOp.Post>().single().spec
        assertEquals("ban:491279", ban.tag)
        assertEquals("van de Ven will miss Arsenal", ban.title)
        assertEquals("5th Premier League booking · one-match ban · 71'", ban.text)
        assertTrue(ban.silent)
        assertEquals("news", ban.channel)
        assertEquals("Ban: van de Ven misses Arsenal · 5th booking", r.state.banLines["491279"])
    }

    @Test fun `postponed and abandoned cancel the rest`() {
        poll(match(clock = 1))
        assertTrue("ko:2645324" in state.posted)
        val off = poll(match(state = MatchState.Postponed, home = 1, away = 0, clock = 67, half = Half.Second, abandoned = true))
        assertEquals(listOf("ko:2645324"), off.cancels())
        val spec = off.posts().single()
        assertEquals("Abandoned · Spurs 1–0 Fulham", spec.title)
        assertEquals("Abandoned after 67' · awaiting a decision", spec.text)

        state = MatchAlertState()
        val p = poll(match(state = MatchState.Postponed, home = null, away = null, clock = null, half = null), now = at(-120)).posts().single()
        assertEquals("Postponed · Spurs v Fulham", p.title)
        assertEquals("Was Thu 3 Dec · 20:00 · new date to be confirmed", p.text)
    }

    @Test fun `as it stands joins the goal alert only when the place differs from Baseline`() {
        val rows = listOf(
            TableLine("1", 13, 30, 30, 10), TableLine("2", 13, 25, 25, 12), TableLine("3", 13, 24, 22, 14),
            TableLine("4", 13, 20, 20, 16), TableLine("5", 13, 19, 18, 15), TableLine("7", 13, 19, 17, 15),
            TableLine("8", 13, 18, 19, 16), TableLine("9", 13, 18, 18, 17), TableLine("10", 13, 18, 16, 17),
            TableLine("11", 13, 18, 15, 17), TableLine(SPURS, 12, 18, 18, 15), TableLine(FULHAM, 12, 11, 12, 20),
        )
        val m = match(clock = 24, home = 1)
        val table = TableContext(rows, listOf(m), emptySet())
        poll(match(clock = 22), table = table)
        val g = poll(m, listOf(goal(SPURS, "Marmoush", 23)), table = table).posts().single()
        assertEquals(listOf("Spurs lead · Marmoush 23'", "As it stands: Spurs 4th ▲4"), g.lines)
        assertNull(AlertTable.impact(table.copy(rows = emptyList()), SPURS))
    }
}
