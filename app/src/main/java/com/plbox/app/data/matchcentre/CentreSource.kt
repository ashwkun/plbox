package com.plbox.app.data.matchcentre

import com.plbox.app.data.pl.PlApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Duration
import java.time.Instant

/**
 * The Match centre's own reads (A.1): COMMENTARY newest first with paging, MOMENTUM with goals, cards, subs and
 * officials, the match's CONTENT, and FPL's fixtures and players for Top performers. On the app's OkHttp client, so
 * replay scenes and the shots harness see every call.
 */
class CentreSource(private val client: OkHttpClient, private val clock: () -> Instant) {

    /** COMMENTARY(id) newest first; pass the previous page's `_next` to page back in time. */
    suspend fun commentary(matchId: String, next: String? = null, limit: Int = PAGE): CommentaryPage {
        val dto: CommentaryPageDto = get(
            "${PlApi.BASE}/v2/matches/$matchId/commentary",
            "lang" to "en", "_sort" to "timestamp:desc", "_limit" to "$limit", "_next" to next,
        )
        return CommentaryPage(CentreMappers.commentary(dto.data), dto.pagination?.next?.takeIf { it.isNotBlank() })
    }

    /** Every COMMENTARY page, newest first ([maxPages] at most): after full time, so the archive is whole. */
    suspend fun allCommentary(matchId: String, maxPages: Int = 5): CommentaryPage {
        val lines = ArrayList<CommentaryLine>()
        var next: String? = null
        repeat(maxPages) {
            val page = commentary(matchId, next)
            lines += page.lines
            next = page.next ?: return CommentaryPage(CentreMappers.newestFirst(lines), null)
        }
        return CommentaryPage(CentreMappers.newestFirst(lines), next)
    }

    suspend fun momentum(matchId: String): MomentumFacts =
        CentreMappers.momentum(get("${PlApi.BASE}/v1/matches/$matchId/momentum"))

    /** CONTENT for the match, unclassified (classification needs the match's moments; see [CentreMappers.content]). */
    suspend fun content(matchId: String): ContentFeedDto =
        get("${PlApi.CONTENT}/text/EN/", "references" to "SDP_FOOTBALL_MATCH:$matchId", "pageSize" to "30")

    /** FPL fixtures of gameweek [event] (the PL matchweek). */
    suspend fun fplFixtures(event: Int): List<FplFixtureDto> = get("$FPL/fixtures/", "event" to "$event", origin = false)

    /** FPL's players, cached for six hours. */
    suspend fun fplBootstrap(): FplBootstrapDto = bootLock.withLock {
        val held = boot
        if (held != null && Duration.between(held.second, clock()) < BOOT_TTL) return held.first
        val fresh: FplBootstrapDto = get("$FPL/bootstrap-static/", origin = false)
        // Only what Top performers reads: the element list is about 800 players.
        val trimmed = FplBootstrapDto(fresh.elements, emptyList())
        boot = trimmed to clock()
        trimmed
    }

    private suspend inline fun <reified T> get(url: String, vararg params: Pair<String, String?>, origin: Boolean = true): T =
        withContext(Dispatchers.IO) {
            val built = url.toHttpUrl().newBuilder().apply {
                params.forEach { (k, v) -> if (v != null) addQueryParameter(k, v) }
            }.build()
            val request = Request.Builder().url(built).apply {
                if (origin) header("Origin", PlApi.ORIGIN)
                header("Accept", "application/json")
            }.build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("Centre ${response.code} for ${built.encodedPath}")
                PlApi.json.decodeFromString<T>(response.body.string())
            }
        }

    companion object {
        const val PAGE = 100
        const val FPL = "https://fantasy.premierleague.com/api"
        private val BOOT_TTL: Duration = Duration.ofHours(6)

        // FPL's player list is the same for every match: one copy per process.
        private val bootLock = Mutex()
        @Volatile private var boot: Pair<FplBootstrapDto, Instant>? = null
    }
}

data class CommentaryPage(val lines: List<CommentaryLine>, val next: String?)
