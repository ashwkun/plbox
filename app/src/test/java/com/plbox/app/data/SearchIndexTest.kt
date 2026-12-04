package com.plbox.app.data

import com.plbox.app.data.pl.LeagueMappers
import com.plbox.app.data.pl.Page
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.data.pl.SquadDto
import com.plbox.app.data.pl.TeamDto
import com.plbox.app.model.Clubs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Search (design.md 3.5) over TEAMS and the Arsenal SQUAD fixture. */
class SearchIndexTest {

    private inline fun <reified T> load(name: String): T = PlApi.json.decodeFromString(javaClass.getResource("/pl/$name")!!.readText())

    private val index: SearchIndex by lazy {
        val teams = load<Page<TeamDto>>("teams.json")
        LeagueMappers.learnTeams(teams)
        val clubs = teams.data.map { Clubs.get(it.id) }.sortedBy { it.name }
        val arsenal = Clubs.get("3")
        val players = load<SquadDto>("squad.json").players.map { SearchPlayer(PlMappers.player(it, clubId = "3"), arsenal) }
        SearchIndex(clubs, players)
    }

    @Test fun `folding ignores case, accents and special letters`() {
        assertEquals("odegaard", SearchIndex.fold("Ødegaard"))
        assertEquals("gross", SearchIndex.fold("Groß"))
        assertEquals("gyokeres", SearchIndex.fold("Gyökeres"))
        assertEquals("o neill", SearchIndex.fold("O’Neill"))
        assertEquals("brighton hove albion", SearchIndex.fold("  Brighton & Hove Albion "))
    }

    @Test fun `ranking, exact then starts then word starts then anywhere`() {
        assertEquals(0, SearchIndex.score(listOf("saka"), "saka"))
        assertEquals(1, SearchIndex.score(listOf("saka"), "sak"))
        assertEquals(2, SearchIndex.score(listOf("bukayo saka"), "sa"))
        assertEquals(3, SearchIndex.score(listOf("havertz"), "ver"))
        assertNull(SearchIndex.score(listOf("havertz"), "v z"))
        assertNull(SearchIndex.score(listOf("havertz"), "x"))
    }

    @Test fun `players by folded name`() {
        val r = index.query("odegaard")
        assertEquals("184029", r.players.first().player.id)
        assertEquals("3", r.players.first().club.id)
        assertEquals("Martin Ødegaard", index.query("Martin Øde").players.single().player.ref.name.display)
        assertEquals("224117", index.query("gyok").players.first().player.id)
    }

    @Test fun `clubs by name, short name and abbreviation`() {
        assertEquals("6", index.query("spurs").clubs.first().id)
        assertEquals("6", index.query("TOT").clubs.first().id)
        assertEquals("43", index.query("man city").clubs.first().id)
        assertTrue(index.query("united").clubs.size >= 3)
    }

    @Test fun `exact surname outranks a name that merely contains it`() {
        val r = index.query("rice")
        assertEquals("Declan Rice", r.players.first().player.ref.name.display)
    }

    @Test fun `surnames first, then first names, then any word`() {
        val ma = index.query("ma").players.map { it.player.ref.name.display }
        assertEquals("Noni Madueke", ma.first())
        // Magalhães (shown surname, though the official one is "dos Santos Magalhães") before Max (a first name).
        assertTrue(ma.indexOf("Gabriel Magalhães") in 1 until ma.indexOf("Max Dowman"))
        val sa = index.query("sa").players.map { it.player.ref.name.last }
        assertEquals(listOf("Saka", "Saliba", "Salmon"), sa.take(3))
        assertEquals(1, SearchIndex.playerScore("saka", listOf("bukayo saka"), "sa"))
        assertEquals(2, SearchIndex.playerScore("berge", listOf("sander berge"), "sa"))
        assertEquals(0, SearchIndex.playerScore("savio", listOf("savio"), "savio"))
    }

    @Test fun `the surname is the one people see`() {
        assertEquals("savio", SearchIndex.surnameKey("savio", "moreira de oliveira"))
        assertEquals("saka", SearchIndex.surnameKey("bukayo saka", "saka"))
        assertEquals("samuel ogunsuyi", SearchIndex.surnameKey("trey samuel ogunsuyi", "samuel ogunsuyi"))
        // A long official last name never puts "Matheus Cunha" among the "sa" surnames.
        assertEquals("cunha", SearchIndex.surnameKey("matheus cunha", "santos carneiro da cunha"))
        assertEquals(3, SearchIndex.playerScore("cunha", listOf("matheus cunha", "matheus santos carneiro da cunha"), "sa"))
    }

    @Test fun `blank and unmatched queries`() {
        assertTrue(index.query("   ").isEmpty)
        assertTrue(index.query("zzzzqq").isEmpty)
    }

    @Test fun `recent searches, newest first, no repeats, at most eight`() {
        val saka = RecentSearch(RecentSearch.Kind.Player, "223340", "Bukayo Saka", "3")
        val spurs = RecentSearch(RecentSearch.Kind.Club, "6", "Spurs", null)
        assertEquals(saka, RecentSearch.decode(saka.encode()))
        assertEquals(spurs, RecentSearch.decode(spurs.encode()))
        assertNull(RecentSearch.decode("x|1|A"))
        assertNull(RecentSearch.decode("p||A"))
        var list = RecentSearch.push(emptyList(), saka)
        list = RecentSearch.push(list, spurs)
        list = RecentSearch.push(list, saka)
        assertEquals(listOf(saka, spurs), list)
        repeat(10) { i -> list = RecentSearch.push(list, RecentSearch(RecentSearch.Kind.Club, "$i", "Club $i", null)) }
        assertEquals(8, list.size)
        assertEquals("9", list.first().id)
        // A label with the separator survives.
        assertEquals("A B", RecentSearch.decode(RecentSearch(RecentSearch.Kind.Club, "1", "A|B", null).encode())!!.label)
    }

    @Test fun `prefix matches only, then FPL minutes within a tier (A26)`() {
        // Alphabetical without minutes; "dos Santos Magalhães" (a word inside the surname) is dropped while
        // names start with the query.
        assertEquals(listOf("Saka", "Saliba", "Salmon"), index.query("sa").players.map { it.player.ref.name.last })
        val ranked = index.withMinutes(mapOf("462424" to 1_100, "223340" to 1_000, "616065" to 0))
        assertEquals(listOf("Saliba", "Saka", "Salmon"), ranked.query("sa").players.map { it.player.ref.name.last })
        // Exact still beats surname prefix whatever the minutes.
        assertEquals("223340", ranked.query("saka").players.first().player.id)
        // With no prefix match, word and anywhere matches still show.
        assertTrue(index.query("santos").players.any { it.player.id == "226597" })
    }
}
