package com.plbox.app.data

import com.plbox.app.data.pl.CareerDto
import com.plbox.app.data.pl.EventsDto
import com.plbox.app.data.pl.LineupsDto
import com.plbox.app.data.pl.MatchDto
import com.plbox.app.data.pl.MomentumReasonsDto
import com.plbox.app.data.pl.Page
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.model.Clubs
import com.plbox.app.model.MatchState
import com.plbox.app.model.SeasonStats
import com.plbox.app.ui.player.PlayerCopy
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Player page derivations (content.md 5.4): profile choice, career, involvement, BanWatch and copy. */
class PlayerLogicTest {
    private inline fun <reified T> load(path: String): T =
        PlApi.json.decodeFromString(javaClass.getResource(path)!!.readText())

    /** Hull 2–0 Man Utd, 22 Aug 2026 (LINEUPS + EVENTS). */
    private val sheet by lazy {
        val m = load<Page<MatchDto>>("/pl/season_page0.json").data.mapNotNull(PlMappers::match).single { it.id == "2645198" }
        val l = load<LineupsDto>("/pl/lineups.json")
        MatchSheet(
            match = m,
            home = PlMappers.lineup(l.home!!, "88"),
            away = PlMappers.lineup(l.away!!, "1"),
            events = PlMappers.events(load<EventsDto>("/pl/events.json"), "88", "1"),
            final = true,
        )
    }
    private fun inv(id: String, club: String = "88") = PlayerLogic.involvement(sheet, id, club)

    // ---- Profile --------------------------------------------------------------------------------

    @Test fun `the PL profile of the latest season is chosen, not the first`() {
        val profiles = load<List<JsonObject>>("/clubplayer/player_profiles_223340.json")
        assertEquals(50, profiles.size)
        val chosen = PlayerLogic.pickProfile(profiles)!!
        assertEquals(2026, PlayerLogic.seasonOf(chosen))
        assertTrue(PlayerLogic.isPl(chosen))
        // The first profile is a 2018 one.
        assertEquals(2018, PlayerLogic.seasonOf(profiles.first()))
        assertNull(PlayerLogic.pickProfile(emptyList()))
    }

    // ---- Career -----------------------------------------------------------------------------------

    @Test fun `career keeps senior spells, league numbers for clubs, all caps for countries`() {
        val dto = load<CareerDto>("/clubplayer/career_223340.json")
        val rows = PlayerLogic.career(dto, Clubs.current.map { it.id }.toSet())
        assertEquals(listOf("Arsenal", "England"), rows.map { it.name })
        val ars = rows[0]
        assertEquals("3", ars.clubId)
        assertTrue(ars.current)
        assertFalse(ars.national)
        assertEquals("Premier League", ars.competition)
        assertEquals(2018, ars.from)
        assertNull(ars.to)
        assertEquals(233, ars.apps)
        assertEquals(63, ars.goals)
        val eng = rows[1]
        assertTrue(eng.national)
        assertNull(eng.clubId)
        assertEquals("Internationals", eng.competition)
        assertEquals(59, eng.apps)
        assertEquals(19, eng.goals)
        assertEquals("2020–2026", PlayerCopy.span(eng.from, eng.to, eng.current))
        assertEquals("2018–", PlayerCopy.span(ars.from, ars.to, ars.current))
    }

    @Test fun `a numberless spell next to another spell at the same club is a transfer stub`() {
        fun spell(name: String, from: String, to: String?, apps: Int?, loan: Boolean = false, active: Boolean = false, second: Int? = null) = com.plbox.app.data.pl.MembershipDto(
            opContestantId = name.lowercase(), contestantType = "club", contestantName = name, active = if (active) "yes" else "no",
            startDate = "$from-07-01Z", endDate = to?.let { "$it-06-30Z" }, role = "player", type = "men", transferType = if (loan) "Loan" else "Transfer",
            stat = apps?.let { listOf(com.plbox.app.data.pl.CareerStatDto(competitionName = "Premier League", appearances = it, goals = 0, competitionFormat = "Domestic league")) }.orEmpty() + listOfNotNull(second?.let { com.plbox.app.data.pl.CareerStatDto(competitionName = "Championship", appearances = it, goals = 0, competitionFormat = "Domestic league") }),
        )
        val dto = CareerDto(listOf(com.plbox.app.data.pl.CareerPersonDto(membership = listOf(
            spell("Arsenal", "2024", null, 88, active = true),
            spell("Brentford", "2024", "2024", null),
            spell("Arsenal", "2023", "2024", 32, loan = true),
            spell("Brentford", "2019", "2023", 56, second = 100),
            spell("Southport", "2014", "2015", null, loan = true),
        ))))
        val rows = PlayerLogic.career(dto, setOf("3"))
        // The Brentford stub goes; Southport (no numbers, but its only spell) stays.
        assertEquals(listOf("Arsenal", "Arsenal", "Brentford", "Southport"), rows.map { it.name })
        assertEquals(listOf(88, 32, 156, null), rows.map { it.apps })
        assertEquals("Championship, Premier League", rows[2].competition)
    }

    // ---- Involvement --------------------------------------------------------------------------------

    @Test fun `starter who scored and was replaced`() {
        val ajayi = inv("146426")
        assertEquals(Role.Started, ajayi.role)
        assertEquals(1, ajayi.goals.size)
        assertEquals(64, ajayi.offAt)
        assertEquals(64, ajayi.minutes)
        assertEquals("64'", ajayi.offLabel)
        assertEquals("Started · 64 min · 1 goal", PlayerCopy.recent(ajayi))
        assertEquals("Off 64' · 64 min · 1 goal", PlayerCopy.thisMatch(ajayi, "Man Utd"))
    }

    @Test fun `substitute, assist, cards and the unused`() {
        val herrington = inv("597462")
        assertEquals(Role.Sub, herrington.role)
        assertEquals(64, herrington.onAt)
        assertEquals(26, herrington.minutes)
        assertEquals("Sub · 26 min", PlayerCopy.recent(herrington))
        assertEquals("On 64' · 26 min", PlayerCopy.thisMatch(herrington, "Man Utd"))

        val slater = inv("243413")
        assertEquals(1, slater.assists)
        assertEquals(90, slater.minutes)
        assertEquals("90 min · 1 assist", PlayerCopy.thisMatch(slater, "Man Utd"))

        val crooks = inv("101282")
        assertEquals("42'", crooks.yellow)
        assertNull(crooks.red)

        // Millar came on at 71 and was booked in stoppage time.
        val millar = inv("232905")
        assertEquals("90+6'", millar.yellow)
        assertEquals("On 71' · 19 min · yellow 90+6'", PlayerCopy.thisMatch(millar, "Man Utd"))

        val phillips = inv("167825")
        assertEquals(Role.Unused, phillips.role)
        assertFalse(phillips.played)
        assertNull(phillips.minutes)
        assertEquals("Did not play · on the bench", PlayerCopy.recent(phillips))
        assertEquals("Unused substitute", PlayerCopy.thisMatch(phillips, "Man Utd"))

        val nobody = inv("999999")
        assertEquals(Role.NotInSquad, nobody.role)
        assertEquals("Did not play", PlayerCopy.recent(nobody))

        // Away side: booked at 34, off at half-time.
        val utd = inv("596777", club = "1")
        assertEquals(Role.Started, utd.role)
        assertEquals(45, utd.minutes)
    }

    @Test fun `this match before kick-off and while live`() {
        val pre = sheet.copy(match = sheet.match.copy(state = MatchState.Scheduled, home = sheet.match.home.copy(score = null), away = sheet.match.away.copy(score = null)), events = emptyList())
        assertEquals("Starting v Man Utd", PlayerCopy.thisMatch(PlayerLogic.involvement(pre, "146426", "88"), "Man Utd"))
        assertEquals("On the bench v Man Utd", PlayerCopy.thisMatch(PlayerLogic.involvement(pre, "597462", "88"), "Man Utd"))
        assertEquals("Not in the squad v Man Utd", PlayerCopy.thisMatch(PlayerLogic.involvement(pre, "1", "88"), "Man Utd"))

        val live = sheet.copy(match = sheet.match.copy(state = MatchState.Live))
        assertEquals("Off 64' · goal 17'", PlayerCopy.thisMatch(PlayerLogic.involvement(live, "146426", "88", now = 75), "Man Utd"))
        assertEquals("On since 64'", PlayerCopy.thisMatch(PlayerLogic.involvement(live, "597462", "88", now = 75), "Man Utd"))
        assertEquals("Started · yellow 42'", PlayerCopy.thisMatch(PlayerLogic.involvement(live, "101282", "88", now = 75), "Man Utd"))
        assertEquals("On the bench", PlayerCopy.thisMatch(PlayerLogic.involvement(live, "167825", "88", now = 75), "Man Utd"))
    }

    // ---- BanWatch ------------------------------------------------------------------------------------

    private fun stats(y: Int, r: Int = 0) = SeasonStats(mapOf("yellowCards" to y.toDouble(), "totalRedCards" to r.toDouble()))

    @Test fun `one booking from a ban`() {
        val four = PlayerLogic.discipline(stats(4), clubPlayed = 13)!!
        assertTrue(four.oneFromBan)
        assertEquals(19, four.banAt)
        assertEquals(1, four.banLength)
        assertEquals("4 yellows · one more before Spurs' 19th match = 1-match ban", PlayerCopy.yellows(four, "Spurs"))

        // Past the 19th match the five-booking threshold no longer applies.
        val late = PlayerLogic.discipline(stats(4), clubPlayed = 19)!!
        assertFalse(late.oneFromBan)
        assertEquals("4 yellows", PlayerCopy.yellows(late, "Spurs"))

        val nine = PlayerLogic.discipline(stats(9), clubPlayed = 25)!!
        assertEquals(32, nine.banAt)
        assertEquals(2, nine.banLength)

        val fourteen = PlayerLogic.discipline(stats(14), clubPlayed = 34)!!
        assertEquals(3, fourteen.banLength)
        assertEquals("14 yellows · one more = 3-match ban", PlayerCopy.yellows(fourteen, "Spurs"))

        assertNull(PlayerLogic.discipline(stats(0), 10))
        val red = PlayerLogic.discipline(stats(0, 1), 10)!!
        assertNull(PlayerCopy.yellows(red, "Spurs"))
        assertEquals("1 red card", PlayerCopy.reds(red))
        assertEquals("1 yellow", PlayerCopy.yellows(PlayerLogic.discipline(stats(1), 3)!!, "Spurs"))
    }

    @Test fun `how the goals went in, and which ranks earn a chip`() {
        assertEquals("1 goal, right-footed", PlayerCopy.goalsHow(1, left = 0, right = 1, headed = 0))
        assertEquals("3 goals, all headed", PlayerCopy.goalsHow(3, left = 0, right = 0, headed = 3))
        assertEquals("5 goals: 3 right-footed, 2 headed", PlayerCopy.goalsHow(5, left = 0, right = 3, headed = 2))
        // An own-goal-free breakdown that doesn't cover every goal still lists what it has.
        assertEquals("4 goals: 2 right-footed, 1 left-footed", PlayerCopy.goalsHow(4, left = 1, right = 2, headed = 0))
        assertEquals("11 goals: 5 left-footed, 4 headed, 2 right-footed", PlayerCopy.goalsHow(11, left = 5, right = 2, headed = 4))
        assertNull(PlayerCopy.goalsHow(0, 0, 0, 0))
        assertNull(PlayerCopy.goalsHow(2, 0, 0, 0))

        assertTrue(PlayerLogic.rankWorthAChip(1))
        assertTrue(PlayerLogic.rankWorthAChip(20))
        assertFalse(PlayerLogic.rankWorthAChip(21))
        assertFalse(PlayerLogic.rankWorthAChip(80))
        assertFalse(PlayerLogic.rankWorthAChip(0))
    }

    @Test fun `minutes per goal only from 270 minutes`() {
        assertNull(PlayerLogic.minutesPer(269, 3))
        assertEquals(199, PlayerLogic.minutesPer(598, 3))
        assertNull(PlayerLogic.minutesPer(900, 0))
    }

    // ---- MOMENTUM reasons ---------------------------------------------------------------------------

    @Test fun `momentum carries substitution reasons and managers`() {
        val live = load<MomentumReasonsDto>("/clubplayer/momentum_reasons_2645324.json").liveData!!
        assertEquals(9, live.substitute.size)
        assertTrue(live.substitute.none { it.subReason.equals("Injury", ignoreCase = true) })
        assertEquals(3, live.card.size)
        val managers = live.lineUp.associate { t -> t.opContestantId to t.teamOfficial.first { it.type == "manager" }.lastName }
        assertEquals("De Zerbi", managers["6"])
        assertEquals("Arbeloa Coca", managers["54"])
    }

    @Test fun `an availability note 14 days old or more reads since its date`() {
        val now = java.time.Instant.parse("2026-12-04T12:00:00Z")
        val london = java.time.ZoneId.of("Europe/London")
        org.junit.Assert.assertEquals("since 22 Oct", com.plbox.app.ui.player.PlayerCopy.newsAge(java.time.Instant.parse("2026-10-22T09:30:00Z"), now, london))
        org.junit.Assert.assertEquals("updated 3 d ago", com.plbox.app.ui.player.PlayerCopy.newsAge(java.time.Instant.parse("2026-12-01T12:00:00Z"), now, london))
        org.junit.Assert.assertNull(com.plbox.app.ui.player.PlayerCopy.newsAge(null, now, london))
    }
}
