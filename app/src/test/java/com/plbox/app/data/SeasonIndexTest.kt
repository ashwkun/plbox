package com.plbox.app.data

import com.plbox.app.data.pl.PlApi
import com.plbox.app.model.EventKind
import com.plbox.app.model.Half
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.MatchState
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Serves recorded payloads by path; counts calls and peak concurrency. */
class FakePl(private val routes: (path: String, query: Map<String, String>) -> String?) : Interceptor {
    val calls = ConcurrentHashMap<String, AtomicInteger>()
    private val inFlight = AtomicInteger()
    val peak = AtomicInteger()
    @Volatile var offline = false

    override fun intercept(chain: Interceptor.Chain): Response {
        val url = chain.request().url
        val path = url.encodedPath.removePrefix("/api/")
        val query = url.queryParameterNames.associateWith { url.queryParameter(it).orEmpty() }
        val key = path + (query["matchweek"]?.let { "@$it" } ?: "")
        calls.getOrPut(key) { AtomicInteger() }.incrementAndGet()
        val n = inFlight.incrementAndGet()
        peak.accumulateAndGet(n) { a, b -> maxOf(a, b) }
        try {
            Thread.sleep(5)
            if (offline) throw java.io.IOException("offline")
            val body = routes(path, query)
            return Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(if (body == null) 404 else 200).message("")
                .body((body ?: "{}").toResponseBody("application/json".toMediaType())).build()
        } finally {
            inFlight.decrementAndGet()
        }
    }

    fun count(key: String) = calls[key]?.get() ?: 0

    companion object {
        fun resource(name: String): String = FakePl::class.java.getResource("/pl/$name")!!.readText()
        fun api(fake: FakePl) = PlApi(OkHttpClient.Builder().addInterceptor(fake).build())
    }
}

class SeasonIndexTest {
    private var now = Instant.parse("2026-12-03T19:00:00Z")
    private val empty = """{"data":[]}"""

    private fun fake() = FakePl { path, q ->
        if (path == "v2/matches") when (q["matchweek"]) {
            "12" -> FakePl.resource("matchweek12.json")
            "13" -> FakePl.resource("matchweek13.json")
            "14" -> FakePl.resource("matchweek14.json")
            else -> empty
        } else null
    }

    @Test fun `first run fetches all 38 with concurrency 4`() = runBlocking {
        val f = fake()
        val index = SeasonIndex(FakePl.api(f), { now })
        val all = index.all()
        assertEquals(30, all.size)
        assertEquals(all.sortedBy { it.kickoff }, all)
        assertTrue("peak ${f.peak.get()}", f.peak.get() <= 4)
        assertEquals(38, (1..38).count { f.count("v2/matches@$it") == 1 })
    }

    @Test fun `finished matchweeks are never fetched again`() = runBlocking {
        val f = fake()
        val index = SeasonIndex(FakePl.api(f), { now })
        index.all()
        assertTrue(index.settled(12))
        assertFalse(index.settled(13))
        now = now.plus(Duration.ofDays(30))
        index.all(force = true)
        assertEquals(1, f.count("v2/matches@12"))
        assertEquals(2, f.count("v2/matches@13"))
    }

    @Test fun `refresh rules`() {
        val mw13 = PlApiFixtures.week("matchweek13.json")
        val mw12 = PlApiFixtures.week("matchweek12.json")
        val mw14 = PlApiFixtures.week("matchweek14.json")
        assertNull(SeasonIndex.ttl(mw12, now))
        assertEquals(Duration.ofMinutes(10), SeasonIndex.ttl(mw13, now))
        assertEquals(Duration.ofDays(1), SeasonIndex.ttl(mw14, Instant.parse("2026-11-20T12:00:00Z")))
        val live = mw13.map { if (it.id == "2645324") it.copy(state = MatchState.Live, clockMinutes = 12) else it }
        assertEquals(Duration.ofSeconds(30), SeasonIndex.ttl(live, now))
    }

    @Test fun `held on disk across restarts and served offline`() = runBlocking {
        val store = MemoryStore()
        val f = fake()
        SeasonIndex(FakePl.api(f), { now }, store).all()
        f.offline = true
        val again = SeasonIndex(FakePl.api(f), { now }, store)
        assertEquals(30, again.cached().size)
        // Offline: refresh fails, the disk copy is served.
        now = now.plus(Duration.ofHours(2))
        assertEquals(10, again.week(13, force = true).size)
        assertEquals("Tottenham Hotspur Stadium, London", again.homeGround("6"))
        assertNotNull(again.dateRange(13))
        assertTrue(again.clubMatches("6").all { it.involves("6") })
    }
}

object PlApiFixtures {
    fun week(name: String) = PlApi.json.decodeFromString<com.plbox.app.data.pl.Page<com.plbox.app.data.pl.MatchDto>>(FakePl.resource(name))
        .data.mapNotNull(com.plbox.app.data.pl.PlMappers::match)
}

class PlayerNamesTest {
    private val now = Instant.parse("2026-12-03T19:00:00Z")

    @Test fun `line-ups, then squad, then basic, cached on disk`() = runBlocking {
        val f = FakePl { path, _ ->
            when {
                path.endsWith("/teams/3/squad") -> FakePl.resource("squad.json")
                path == "v1/players/223340/basic" -> FakePl.resource("player_basic.json")
                else -> null
            }
        }
        val store = MemoryStore()
        val names = PlayerNames(FakePl.api(f), { now }, store)
        val squadIds = PlApi.json.decodeFromString<com.plbox.app.data.pl.SquadDto>(FakePl.resource("squad.json")).players.map { it.id }
        val fromSquad = squadIds.first()
        val resolved = names.resolve(listOf(fromSquad, "223340", "999999"), clubIds = listOf("3"))
        assertNotNull(resolved[fromSquad])
        assertEquals("Saka", resolved["223340"]!!.name.surname)
        assertNull(resolved["999999"])
        assertEquals(1, f.count("v1/players/999999/basic"))
        // Failed ids are not retried at once.
        names.resolve(listOf("999999"))
        assertEquals(1, f.count("v1/players/999999/basic"))
        // A fresh instance reads names from disk without the network.
        val again = PlayerNames(FakePl.api(FakePl { _, _ -> null }), { now }, store)
        assertEquals("Saka", again.peek("223340")!!.name.surname)
    }

    @Test fun `placeholder names are never learned`() {
        val names = PlayerNames(FakePl.api(FakePl { _, _ -> null }), { now })
        names.learn(listOf(com.plbox.app.model.PlayerRef("1", com.plbox.app.model.PersonName("", "", "Goal"), com.plbox.app.model.Position.Unknown, null)))
        assertNull(names.peek("1"))
        assertFalse(PlayerNames.usable(com.plbox.app.model.PersonName("", "", "null")))
        assertTrue(PlayerNames.usable(com.plbox.app.model.PersonName("", "", "Rodri")))
    }

    @Suppress("unused") private val unused = MatchEvent("k", EventKind.Goal, Half.First, 1, "1", null, null)
}
