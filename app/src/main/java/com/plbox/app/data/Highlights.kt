package com.plbox.app.data

import com.plbox.app.data.pl.ContentPageDto
import com.plbox.app.data.pl.PlApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Duration
import java.time.Instant

/**
 * The league-wide highlights query (content.md 5.1 S7/S8 "play glyph once highlights exist", §7.2): the latest
 * CONTENT items tagged `Highlights`, reduced to the match ids they reference. Verified 3 Dec: every MW13 item
 * carries an `SDP_FOOTBALL_MATCH` reference and the "Highlights" tag. Cached for [TTL]; a failed refresh keeps
 * the last good set.
 */
class Highlights(private val client: OkHttpClient, private val clock: () -> Instant) {
    @Volatile private var held: Pair<Set<String>, Instant>? = null

    suspend fun matchIds(force: Boolean = false): Set<String> {
        held?.let { (ids, at) -> if (!force && Duration.between(at, clock()) < TTL) return ids }
        return try {
            val ids = fetch()
            held = ids to clock()
            ids
        } catch (e: Exception) {
            held?.first ?: throw e
        }
    }

    private suspend fun fetch(): Set<String> = withContext(Dispatchers.IO) {
        val url = "${PlApi.CONTENT}/text/EN/".toHttpUrl().newBuilder()
            .addQueryParameter("tagNames", "Highlights")
            .addQueryParameter("pageSize", "$PAGE")
            .build()
        val request = Request.Builder().url(url).header("Origin", PlApi.ORIGIN).header("Accept", "application/json").build()
        client.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("PL ${r.code} for highlights")
            ids(PlApi.json.decodeFromString(ContentPageDto.serializer(), r.body.string()))
        }
    }

    companion object {
        const val PAGE = 40
        val TTL: Duration = Duration.ofMinutes(10)

        private val shared = java.util.WeakHashMap<OkHttpClient, Highlights>()

        /** One cache per HTTP client (the app's client, which replays route through too). */
        fun shared(client: OkHttpClient, clock: () -> Instant): Highlights =
            synchronized(shared) { shared.getOrPut(client) { Highlights(client, clock) } }

        /** Match ids referenced by the items of a highlights page. */
        fun ids(page: ContentPageDto): Set<String> =
            page.content.flatMap { c -> c.references.filter { it.type == "SDP_FOOTBALL_MATCH" }.mapNotNull { it.sid } }.toSet()
    }
}
