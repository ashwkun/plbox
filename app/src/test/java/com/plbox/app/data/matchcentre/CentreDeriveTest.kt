package com.plbox.app.data.matchcentre

import com.plbox.app.data.matchcentre.CentreFixtures.FT_NOW
import com.plbox.app.data.matchcentre.CentreFixtures.FULHAM
import com.plbox.app.data.matchcentre.CentreFixtures.SPURS
import com.plbox.app.model.Half
import com.plbox.app.model.MatchState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Now lines, Pressure, key moments, tabs and Elsewhere (content.md 4.2, 4.5, A.2, A.5). */
class CentreDeriveTest {

    private val match = CentreFixtures.matchFt
    private val names = MatchNames(emptyList(), CentreFixtures.momentumFt)

    private fun line(type: String, minute: Int, text: String, team1: String? = null, team2: String? = null, player1: String? = null) =
        CommentaryLine(type, "$minute'", text, Instant.parse("2026-12-03T20:00:00Z").plusSeconds(minute * 60L), team1, team2, player1)

    @Test fun `a corner is credited to team2, never to player1's side`() {
        val corners = CentreFixtures.commentaryFt.filter { it.type == "corner" }
        assertTrue(corners.isNotEmpty())
        corners.forEach { c ->
            val now = NowLines.short(c, match, names)!!
            assertEquals(c.team2, now.clubId)
            assertEquals(NowKind.Corner, now.kind)
            assertEquals("Corner, ${if (c.team2 == SPURS) "Spurs" else "Fulham"}", now.text)
        }
        // Text only (no team2): the club named in the text.
        val bare = line("corner", 70, "Corner, Fulham. Conceded by Micky van de Ven.", team1 = SPURS, player1 = "p1")
        assertEquals("Corner, Fulham", NowLines.short(bare, match, names)!!.text)
    }

    @Test fun `short forms name the player by surname`() {
        val blocked = line("attempt blocked", 14, "Attempt blocked. Omar Marmoush (Tottenham Hotspur) right footed shot is blocked.", team1 = SPURS)
        assertEquals("Marmoush shot blocked", NowLines.short(blocked, match, names)!!.text)
        val sub = line("substitution", 71, "Substitution, Fulham. Tom Cairney replaces Ryan Sessegnon.", team1 = FULHAM)
        assertEquals("Fulham: Cairney on, Sessegnon off", NowLines.short(sub, match, names)!!.text)
        val hurt = line("substitution", 30, "Substitution, Fulham. Tom Cairney replaces Ryan Sessegnon because of an injury.", team1 = FULHAM)
        assertEquals("Fulham: Cairney on, Sessegnon off (injury)", NowLines.short(hurt, match, names)!!.text)
        val added = line("added time", 90, "Fourth official has announced 5 minutes of added time.")
        assertEquals("+5 added", NowLines.short(added, match, names)!!.text)
        assertNull(NowLines.short(line("lineup", 0, "Lineups are announced and players are warming up."), match, names))
    }

    @Test fun `pending goal when the score is ahead of the commentary`() {
        val live = match.copy(state = MatchState.Live)
        val noGoals = listOf(line("corner", 58, "Corner, Tottenham Hotspur.", FULHAM, SPURS))
        val p = NowLines.pendingGoal(noGoals, live)!!
        assertTrue(p.pinned)
        assertEquals("Goal · Spurs · scorer to follow", p.text)
        assertNull(NowLines.pendingGoal(CentreFixtures.commentaryFt, live))
    }

    @Test fun `pressure over the last ten minutes`() {
        val c = listOf(
            line("attempt saved", 88, "Attempt saved. X (Tottenham Hotspur).", team1 = SPURS),
            line("miss", 86, "Attempt missed. Y (Tottenham Hotspur).", team1 = SPURS),
            line("corner", 85, "Corner, Tottenham Hotspur.", team1 = FULHAM, team2 = SPURS),
            line("attempt blocked", 83, "Attempt blocked. Z (Fulham).", team1 = FULHAM),
            line("corner", 70, "Corner, Tottenham Hotspur.", team1 = FULHAM, team2 = SPURS),
        )
        assertEquals("Last 10 min: Spurs 2 attempts, 1 corner · Fulham 1 attempt, 0 corners", NowLines.pressure(c, match))
    }

    @Test fun `the header wave follows the last five minutes of momentum`() {
        fun p(minute: Int, home: Float, away: Float) = ThreatPoint(Half.First, minute, home, away)
        assertEquals(1f, CentreDerive.waveAmplitude(emptyList()), 0f)
        val calm = (1..20).map { p(it, if (it == 3) 0.8f else 0.1f, 0.1f) }
        assertEquals(0.25f, CentreDerive.waveAmplitude(calm), 0.001f)
        val storm = (1..20).map { p(it, 0.8f, 0f) }
        assertEquals(1f, CentreDerive.waveAmplitude(storm), 0.001f)
        val half = (1..15).map { p(it, 0.8f, 0f) } + (16..20).map { p(it, 0f, 0.4f) }
        assertEquals(0.25f + 0.75f * 0.5f, CentreDerive.waveAmplitude(half), 0.001f)
        val real = CentreDerive.waveAmplitude(CentreFixtures.momentumFt.threat)
        assertTrue(real in 0.25f..1f)
    }

    @Test fun `key moments run the score and carry period chips`() {
        val ms = KeyMoments.of(match, CentreFixtures.eventsFt, CentreFixtures.momentumFt, CentreFixtures.commentaryFt, names, Phase.After)
        val periods = ms.filterIsInstance<PeriodMoment>().map { it.text }
        assertEquals(listOf("Kick-off", "Half-time · 0–1", "Full time · 1–1"), periods)
        val goals = ms.filterIsInstance<GoalMoment>()
        assertEquals(listOf(0 to 1, 1 to 1), goals.map { it.homeScore to it.awayScore })
        assertEquals(listOf(FULHAM, SPURS), goals.map { it.clubId })
        assertTrue(ms.first() is PeriodMoment && ms.last() is PeriodMoment)
        // Chronological: first-half moments before second-half ones.
        val halves = ms.filterNot { it is PeriodMoment }.map { it.half }
        assertEquals(halves.sortedBy { it.ordinal }, halves)
        // Yellows fold under Show all; goals never.
        assertTrue(ms.filterIsInstance<CardMoment>().filter { it.kind == com.plbox.app.model.EventKind.YellowCard }.all(KeyMoments::folded))
        assertTrue(goals.none(KeyMoments::folded))
        assertTrue(KeyMoments.of(CentreFixtures.matchPre, emptyList(), MomentumFacts.EMPTY, emptyList(), names, Phase.LineupsOut).isEmpty())
    }

    @Test fun `half-time subs read 46', others their minute`() {
        fun sub(half: Half, minute: Int) = SubMoment("s", half, minute, null, SPURS, null, "A. On", null, "B. Off", injury = false)
        assertEquals("46'", sub(Half.Second, 45).label)
        assertEquals("62'", sub(Half.Second, 62).label)
        assertEquals("31'", sub(Half.First, 31).label)
        val ms = KeyMoments.of(match, CentreFixtures.eventsFt, CentreFixtures.momentumFt, CentreFixtures.commentaryFt, names, Phase.After)
        assertTrue(ms.filterIsInstance<SubMoment>().isNotEmpty())
        assertTrue(ms.filterIsInstance<SubMoment>().all { it.on.isNotBlank() && it.off.isNotBlank() })
    }

    @Test fun `tabs per state`() {
        val i = CentreInputs(match = match, detail = null, now = FT_NOW)
        fun tabs(s: Situation, stats: Boolean = true) = CentreBuilder.tabs(s, stats, i)
        assertEquals(listOf("preview", "lineups", "table"), tabs(Situation(Phase.MatchDay)))
        assertEquals(listOf("preview", "table"), CentreBuilder.tabs(Situation(Phase.Next), true, i.copy(lastXiKnown = true)))
        assertEquals(listOf("lineups", "preview", "table"), tabs(Situation(Phase.LineupsOut, homeXiOut = true, followedClubId = SPURS, followedHome = true)))
        assertEquals(listOf("preview", "lineups", "table"), tabs(Situation(Phase.LineupsOut, awayXiOut = true, followedClubId = SPURS, followedHome = true)))
        assertEquals(listOf("live", "lineups", "commentary", "table"), tabs(Situation(Phase.FirstHalf, early = true), stats = false))
        assertEquals(listOf("live", "stats", "lineups", "commentary", "table"), tabs(Situation(Phase.SecondHalf)))
        assertEquals(listOf("summary", "stats", "lineups", "commentary", "table"), tabs(Situation(Phase.JustFinished)))
        assertEquals(listOf("summary", "stats", "lineups", "commentary"), tabs(Situation(Phase.After, otherSeason = true)))
        assertEquals(listOf("info", "table"), tabs(Situation(Phase.Postponed)))
        assertEquals(listOf("summary", "stats", "lineups", "commentary"), tabs(Situation(Phase.Abandoned)))
    }

    @Test fun `the full-time model`() {
        val i = CentreInputs(
            match = match,
            detail = null,
            commentary = CentreFixtures.commentaryFt,
            momentum = CentreFixtures.momentumFt,
            tables = CentreFixtures.tablesFt,
            season = CentreFixtures.weekFt,
            followed = setOf(SPURS),
            now = FT_NOW,
            zone = CentreTables.LONDON,
        )
        val model = CentreBuilder.build(i)
        assertEquals(Phase.JustFinished, model.situation.phase)
        assertEquals("summary", model.tabs.first())
        assertNull(model.live)
        val s = model.summary!!
        assertEquals("Up to 8th ▲3 · 19 pts", s.whatItMeans!!.lines.single().impact)
        assertTrue(s.whatItMeans!!.rows.any { it.line.club.id == SPURS })
        assertTrue(model.elsewhere.none { it.match.id == match.id })
        assertEquals(com.plbox.app.data.matchcentre.MatchControl.None, model.header.control)
        assertNotNull(s.momentum)
        assertFalse(model.detailLoaded)
    }

    @Test fun `elsewhere ranks live matches and keeps followed ones for the strip`() {
        val others = CentreFixtures.weekPre.filter { it.id != match.id }.take(3).map { it.copy(state = MatchState.Live) }
        assertTrue(others.size == 3)
        val followedClub = others[1].home.club.id
        val i = CentreInputs(match = match.copy(state = MatchState.Live), detail = null, season = others + match, followed = setOf(SPURS, followedClub), belled = setOf(others[2].id), now = FT_NOW)
        val (rows, strip) = CentreBuilder.elsewhere(i, Phase.SecondHalf)
        assertEquals(listOf(others[1].id), strip.map { it.id })
        assertTrue(rows.none { it.match.id == others[1].id })
        assertEquals(2, rows.size)
        val sameSlot = others[0].kickoff == others[2].kickoff
        if (sameSlot) assertEquals(others[2].id, rows.first().match.id)
        assertTrue(CentreBuilder.elsewhere(i, Phase.After).first.isEmpty())
    }
}
