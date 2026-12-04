package com.plbox.app.ui.today

import com.plbox.app.data.FplBoot
import com.plbox.app.data.FplFixture
import com.plbox.app.data.FplPlayer
import com.plbox.app.data.TaggedItem
import com.plbox.app.data.isDeparture
import com.plbox.app.data.pl.EventsDto
import com.plbox.app.data.pl.LeagueMappers
import com.plbox.app.data.pl.MatchDto
import com.plbox.app.data.pl.MomentumFullDto
import com.plbox.app.data.pl.Page
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.model.Commentary
import com.plbox.app.model.EventKind
import com.plbox.app.model.Half
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.MatchState
import com.plbox.app.model.NewsItem
import com.plbox.app.model.NewsKind
import com.plbox.app.model.PersonName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/** Today's fact templates (content.md §3.4, Appendix A.5/A.6) on the recorded Spurs v Fulham night. */
class TodayFactsTest {
    private inline fun <reified T> load(name: String): T =
        PlApi.json.decodeFromString(javaClass.getResource("/today/$name")!!.readText())

    private fun match(scene: String): Match =
        load<Page<MatchDto>>("$scene-mw13.json").data.mapNotNull(PlMappers::match).single { it.id == "2645324" }

    private fun now(scene: String): Instant = Instant.parse(javaClass.getResource("/today/$scene-now.txt")!!.readText().trim())

    private fun goal(id: String, club: String, half: Half, minute: Int, name: PersonName, kind: EventKind = EventKind.Goal) =
        MatchEvent("g-$id-$minute", kind, half, minute, club, id, null, name)

    @Test fun `brief names keep one-word names and family particles`() {
        assertEquals("Marmoush", TodayFacts.brief(PersonName("Omar", "Marmoush", "Omar Marmoush")))
        assertEquals("Richarlison", TodayFacts.brief(PersonName("Richarlison", "de Andrade", "Richarlison")))
        assertEquals("van de Ven", TodayFacts.brief(PersonName("Micky", "van de Ven", "Micky van de Ven")))
        // The display name is shorter than first + last: its family name wins.
        assertEquals("Fernandes", TodayFacts.brief(PersonName("Mateus", "Espanha Fernandes", "Mateus Fernandes")))
        assertEquals("van Hecke", TodayFacts.surname("Jan Paul van Hecke"))
    }

    @Test fun `scorers group a player's goals and mark penalties and own goals`() {
        val spurs = "6"
        val ev = listOf(
            goal("1", spurs, Half.First, 23, PersonName("Omar", "Marmoush", "Omar Marmoush")),
            goal("2", spurs, Half.Second, 94, PersonName("Lucas", "Bergvall", "Lucas Bergvall"), EventKind.PenaltyGoal),
            goal("1", spurs, Half.Second, 67, PersonName("Omar", "Marmoush", "Omar Marmoush")),
            goal("3", spurs, Half.First, 47, PersonName("Calvin", "Bassey", "Calvin Bassey"), EventKind.OwnGoal),
        )
        assertEquals("Marmoush 23', 67', Bassey 45+2' (og), Bergvall 90+4' (pen)", TodayFacts.scorers(ev, spurs))
        assertNull(TodayFacts.scorers(ev, "54"))
    }

    @Test fun `the Now line reads the goal's meaning for two minutes`() {
        val m = match("live1").copy(state = MatchState.Live)
        val ev = PlMappers.events(load<EventsDto>("live1-events.json"), m.home.club.id, m.away.club.id)
        val periods = LeagueMappers.momentum(load<MomentumFullDto>("live1-momentum.json")).periods
        val moment = TodayFacts.latestMoment(m, ev, periods)!!
        assertEquals("Fulham lead · 21'", moment.text)
        assertEquals("Fulham lead · 21'", TodayFacts.nowLine(m, ev, emptyList(), periods, now("live1"), lateClose = false))
        // Later, only commentary newer than the goal: a corner is not meaningful outside Late and close.
        val later = moment.at.plusSeconds(300)
        val com = listOf(
            Commentary("attempt saved", "25'", "Attempt saved. Omar Marmoush (Tottenham Hotspur) right footed shot from outside the box.", moment.at.plusSeconds(200)),
            Commentary("corner", "26'", "Corner, Tottenham Hotspur. Conceded by Calvin Bassey.", moment.at.plusSeconds(260)),
            Commentary("miss", "19'", "Attempt missed. Raúl Jiménez (Fulham) header.", moment.at.minusSeconds(120)),
        )
        assertEquals("25' · Marmoush shot saved", TodayFacts.nowLine(m, ev, com, periods, later, lateClose = false))
        assertEquals("26' · Corner, Spurs", TodayFacts.nowLine(m, ev, com, periods, later, lateClose = true))
    }

    @Test fun `commentary short forms`() {
        val m = match("live1")
        fun s(type: String, text: String) = TodayFacts.shortForm(Commentary(type, "50'", text, null), m, corners = false)
        assertEquals("Muniz booked", s("yellow card", "Rodrigo Muniz (Fulham) is shown the yellow card for a bad foul."))
        assertEquals("Spurs: Kudus on, Odobert off (injury)", s("substitution", "Substitution, Tottenham Hotspur. Mohammed Kudus replaces Wilson Odobert because of an injury."))
        assertEquals("Iwobi hits the woodwork", s("post", "Alex Iwobi (Fulham) hits the left post with a right footed shot."))
        assertEquals("+4 added", s("added time", "Fourth official has announced 4 minutes of added time."))
        assertNull(s("free kick won", "Joao Palhinha (Tottenham Hotspur) wins a free kick in the defensive half."))
        assertNull(s("corner", "Corner, Fulham. Conceded by Pedro Porro."))
    }

    private fun player(id: Int, name: String, status: String = "a", chance: Int? = null, yellows: Int = 0, minutes: Int = 900, news: String = "") =
        FplPlayer(id, "p$id", "6", name, status, chance, news, null, 0, yellows, 0, minutes)

    @Test fun `team news line groups out, suspended and doubtful`() {
        val boot = FplBoot(
            listOf(
                player(1, "Sávio", "i", 0, minutes = 300), player(2, "Xavi", "i", 0, minutes = 200), player(3, "Odobert", "i", 0, minutes = 100),
                player(4, "Solanke", "i", 0, minutes = 50), player(5, "van de Ven", "s"), player(6, "Tel", "d", 75),
                player(7, "Porro", yellows = 4), player(8, "Loanee", "u", news = "Has joined Bologna on loan"),
            ),
            currentEvent = 13,
        )
        val n = TodayFacts.teamNews(boot, "6", nextMatchNumber = 14)
        assertEquals("Out: Sávio, Xavi, Odobert +1 · Suspended: van de Ven · Doubtful: Tel 75%", TodayFacts.teamNewsLine(n, ban = false))
        assertEquals(
            "Out: Sávio, Xavi, Odobert +1 · Suspended: van de Ven · Doubtful: Tel 75% · One booking from a ban: Porro",
            TodayFacts.teamNewsLine(n, ban = true),
        )
        assertEquals("Out: Sávio, Xavi, Odobert +1 · Suspended: van de Ven", TodayFacts.teamNewsLine(n, ban = false, outAndSuspendedOnly = true))
        assertEquals(listOf("Porro is one booking from a ban"), TodayFacts.banWarnings(n))
        assertEquals("No reported absences", TodayFacts.teamNewsLine(TodayFacts.teamNews(FplBoot(emptyList(), 13), "6", 14), ban = true))
        // The second threshold applies from the club's 20th match.
        assertEquals(9, TodayFacts.warningAt(20))
    }

    @Test fun `top performer is the side's highest BPS with the plainest reason`() {
        val boot = FplBoot(listOf(player(1, "Bergvall"), player(2, "Kinsky"), FplPlayer(3, "p3", "54", "Muniz", "a", null, "", null, 0, 0, 0, 900)), 13)
        fun fix(goals: Map<Int, Int> = emptyMap(), saves: Map<Int, Int> = emptyMap(), defensive: Map<Int, Int> = emptyMap(), bonus: Map<Int, Int> = emptyMap()) =
            FplFixture(1, "2645324", 13, true, mapOf(1 to 30, 2 to 25, 3 to 40), goals, emptyMap(), saves, bonus, emptyMap(), defensive)
        val withGoal = TodayFacts.topPerformer(fix(goals = mapOf(1 to 1), bonus = mapOf(1 to 2)), boot, "6", cleanSheet = false)!!
        assertEquals("p1", withGoal.plId)
        assertEquals("1 goal", withGoal.reason)
        assertEquals(2, withGoal.bonus)
        assertEquals("7 defensive contributions", TodayFacts.topPerformer(fix(defensive = mapOf(1 to 7)), boot, "6", false)!!.reason)
        assertEquals("30 BPS", TodayFacts.topPerformer(fix(), boot, "6", false)!!.reason)
        // The other side's player never counts for ours.
        assertEquals("p3", TodayFacts.topPerformer(fix(), boot, "54", false)!!.plId)
    }

    private fun item(id: Long, title: String, published: String, matchIds: List<String>, tags: List<String>, body: Boolean = false) =
        TaggedItem(
            NewsItem(id, NewsKind.Article, title, null, Instant.parse(published), null, "https://www.premierleague.com/news/$id", null, emptyList(), matchIds),
            tags, hasBody = body, link = null,
        )

    @Test fun `the Report item is a shell until it is filled after full time`() {
        val pre = match("pre")
        val ft = match("ft")
        val report = item(4771167, "Report", "2026-11-25T11:39:00Z", listOf("2645324"), listOf("Match Report"), body = true)
        val empty = report.copy(hasBody = false)
        assertEquals(TodayFacts.Kind.Shell, TodayFacts.classify(report, pre, null))
        assertEquals(TodayFacts.Kind.Shell, TodayFacts.classify(empty, ft, null))
        assertEquals(TodayFacts.Kind.Report, TodayFacts.classify(report, ft, null))
        val blog = item(2, "LIVE: Spurs v Fulham", "2026-12-03T19:00:00Z", listOf("2645324"), emptyList())
        val news = item(3, "Spurs team news: Latest on Maddison", "2026-12-02T10:00:00Z", listOf("2645324"), listOf("label:Club News"))
        assertEquals(TodayFacts.Kind.LiveBlog, TodayFacts.classify(blog, pre, null))
        assertEquals(TodayFacts.Kind.TeamNews, TodayFacts.classify(news, pre, null))
        // S2 reading: team news, then previews; never the shell or the live blog.
        assertEquals(listOf(3L), TodayFacts.matchReading(listOf(report, blog, news), pre, null, listOf(TodayFacts.Kind.TeamNews, TodayFacts.Kind.Preview)).map { it.item.id })
        // S7 reading: the filled Report first, though it is dated before the 7-day window.
        assertEquals(listOf(4771167L), TodayFacts.matchReading(listOf(report, blog, news), ft, null, listOf(TodayFacts.Kind.Report, TodayFacts.Kind.Reaction)).map { it.item.id })
    }

    @Test fun `the goal meaning uses the notification's phrase`() {
        val m = match("live1").copy(state = MatchState.Live)
        val spurs = m.home.club.id
        val fulham = m.away.club.id
        val a = PersonName("Omar", "Marmoush", "Omar Marmoush")
        // 1–0 → 2–0: the goal notification's "extend the lead".
        val two = listOf(goal("1", spurs, Half.First, 23, a), goal("1", spurs, Half.Second, 67, a))
        assertEquals("Spurs extend the lead · 67'", TodayFacts.latestMoment(m, two, emptyList())!!.text)
        assertEquals(com.plbox.app.live.AlertCopy.phrase("Spurs", 1 to 0, 2 to 0, late = false) + " · 67'", TodayFacts.latestMoment(m, two, emptyList())!!.text)
        // 1–1 → 2–1 at 88': "go ahead late".
        val late = listOf(goal("1", spurs, Half.First, 23, a), goal("9", fulham, Half.Second, 60, PersonName("Rodrigo", "Muniz", "Rodrigo Muniz")), goal("1", spurs, Half.Second, 88, a))
        assertEquals("Spurs go ahead late · 88'", TodayFacts.latestMoment(m, late, emptyList())!!.text)
        assertEquals(com.plbox.app.live.AlertCopy.phrase("Spurs", 1 to 1, 2 to 1, late = true) + " · 88'", TodayFacts.latestMoment(m, late, emptyList())!!.text)
    }

    @Test fun `departed players are never listed as out`() {
        val nelson = player(10, "Nelson", "u", news = "has departed the club as a free agent.")
        assertEquals(false, TodayFacts.absent(nelson))
        assertEquals(true, com.plbox.app.data.Fpl.isDeparture("has departed the club as a free agent."))
        // "not included in squad." is real news and still shows (A.1).
        assertEquals(true, TodayFacts.absent(player(11, "Richarlison", "u", news = "Not included in squad.")))
        val boot = FplBoot(listOf(nelson, player(12, "Saka", "i", 0, minutes = 800)), currentEvent = 13)
        assertEquals("Out: Saka", TodayFacts.teamNewsLine(TodayFacts.teamNews(boot, "6", 14), ban = false))
    }

    @Test fun `team news names use the PL surname and most minutes first`() {
        val vdv = FplPlayer(5, "p5", "6", "Van de Ven", "a", null, "", null, 0, 4, 0, 1100, first = "Micky", second = "van de Ven")
        val boot = FplBoot(
            listOf(
                player(1, "Odobert", "i", 0, minutes = 100), player(2, "Sávio", "i", 0, minutes = 300), player(3, "Xavi", "i", 0, minutes = 200),
                player(4, "Solanke", "i", 0, minutes = 600), vdv,
            ),
            currentEvent = 13,
        )
        val n = TodayFacts.teamNews(boot, "6", nextMatchNumber = 14)
        // Out by FPL minutes, most first; the particle is never capitalised mid-line.
        assertEquals("Out: Solanke, Sávio, Xavi +1 · One booking from a ban: van de Ven", TodayFacts.teamNewsLine(n, ban = true))
        // With the PL name known (FPL code = PL id), its brief form wins.
        val names = mapOf("p5" to PersonName("Micky", "van de Ven", "Micky van de Ven"))
        assertEquals("van de Ven", TodayFacts.nameOf(vdv, names))
        assertEquals(listOf("Van de Ven is one booking from a ban"), TodayFacts.banWarnings(n, names))
    }


    @Test fun `a results scorer line overflows as +n and never cuts a name (A10)`() {
        val e = listOf("Colwill 90+4'", "Estêvão 90+6'", "Palmer 12'", "Red: Caicedo 70'")
        assertEquals("Colwill 90+4', Estêvão 90+6', Palmer 12' · Red: Caicedo 70'", TodayFacts.fitEntries(e) { true })
        // Whatever fits (here 31 characters), the rest counted.
        assertEquals("Colwill 90+4', Estêvão 90+6' +2", TodayFacts.fitEntries(e) { it.length <= 31 })
        assertEquals("Colwill 90+4' +3", TodayFacts.fitEntries(e) { it.length <= 20 })
        // Nothing fits: the first entry stays whole, with the count.
        assertEquals("Colwill 90+4' +3", TodayFacts.fitEntries(e) { false })
        assertEquals("Colwill 90+4'", TodayFacts.fitEntries(e.take(1)) { false })
        assertEquals("", TodayFacts.fitEntries(emptyList()) { true })
    }
}
