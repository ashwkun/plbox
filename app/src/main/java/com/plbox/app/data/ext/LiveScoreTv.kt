package com.plbox.app.data.ext

import com.plbox.app.data.TtlCache
import com.plbox.app.data.pl.PlApi
import com.plbox.app.model.AppClock
import com.plbox.app.model.Match
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Duration
import java.time.Instant

/**
 * LiveScore (sources.md §8): the fallback for UK TV (E2). One call reads the whole Premier League season (every
 * event with its `Media["112"]` channel list), cached for hours, so the Matches rows of two rounds cost one request.
 * Never throws: a failure is null and no channel is shown.
 *
 * Ids (sources.md §0): clubs by the table below; a match by its two clubs (a pairing is played once each way).
 */
class LiveScoreTv internal constructor(
    private val http: OkHttpClient,
    private val clock: () -> Instant = AppClock::now,
    private val base: String = BASE,
) {
    private val season = TtlCache<Unit, List<EventDto>>(clock) { SEASON_TTL }

    /** UK channels for [m] as LiveScore lists them, or null when it can't be found or reached. */
    suspend fun channels(m: Match, force: Boolean = false): List<String>? = channels(listOf(m), force)?.get(m.id)

    /** UK channels for each of [ms] that LiveScore lists, by PL match id; null when LiveScore can't be reached. */
    suspend fun channels(ms: List<Match>, force: Boolean = false): Map<String, List<String>>? = attempt {
        val events = season.get(Unit, force) { fetch<StageEnvelope>(STAGE).stages.flatMap { it.events } }
        ms.mapNotNull { m -> find(events, m)?.let { m.id to ukChannels(it) } }.toMap()
    }

    private suspend fun <T> attempt(block: suspend () -> T?): T? = try {
        withTimeoutOrNull(TIMEOUT_MS) { block() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private suspend inline fun <reified T> fetch(path: String): T = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("$base$path")
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()
        http.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("LiveScore ${r.code}")
            PlApi.json.decodeFromString<T>(r.body.string())
        }
    }

    // ---- DTOs -----------------------------------------------------------------------------------------

    @Serializable
    class StageEnvelope(@SerialName("Stages") val stages: List<StageDto> = emptyList())

    @Serializable
    class StageDto(@SerialName("Events") val events: List<EventDto> = emptyList())

    @Serializable
    class EventDto(
        @SerialName("Eid") val id: String = "",
        @SerialName("T1") val home: List<TeamDto> = emptyList(),
        @SerialName("T2") val away: List<TeamDto> = emptyList(),
        @SerialName("Media") val media: Map<String, List<MediaDto>> = emptyMap(),
    )

    @Serializable
    class TeamDto(@SerialName("ID") val id: String = "")

    @Serializable
    class MediaDto(
        /** The channel name for a `TV_CHANNEL` item. */
        val eventId: String? = null,
        val type: String? = null,
        val allowedCountries: List<String> = emptyList(),
    )

    companion object {
        const val BASE = "https://prod-public-api.livescore.com/v1/api/app/"
        private const val STAGE = "stage/soccer/england/premier-league/0?locale=en&MD=1"
        private const val TIMEOUT_MS = 15_000L
        private val SEASON_TTL: Duration = Duration.ofHours(3)
        private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14; Mobile)"
        /** LiveScore's TV provider key. */
        private const val TV = "112"

        /** PL club id → LiveScore team id (sources.md §0, verified 3 Dec 2026). */
        val CLUBS: Map<String, String> = mapOf(
            "3" to "2773", "7" to "3863", "91" to "3928", "94" to "2865", "36" to "2918", "8" to "2881", "9" to "3039",
            "31" to "2772", "11" to "2917", "54" to "2872", "88" to "2871", "40" to "2786", "2" to "3143", "14" to "3340",
            "43" to "12633", "1" to "2810", "4" to "2986", "17" to "3060", "56" to "2949", "6" to "3339",
        )

        @Volatile private var shared: LiveScoreTv? = null

        fun get(http: OkHttpClient): LiveScoreTv = shared?.takeIf { it.http === http }
            ?: synchronized(this) { shared?.takeIf { it.http === http } ?: LiveScoreTv(http).also { shared = it } }

        fun find(events: List<EventDto>, m: Match): EventDto? {
            val h = CLUBS[m.home.club.id] ?: return null
            val a = CLUBS[m.away.club.id] ?: return null
            return events.firstOrNull { it.home.firstOrNull()?.id == h && it.away.firstOrNull()?.id == a }
        }

        /** The event's UK (GB) TV channels, as listed. */
        fun ukChannels(e: EventDto): List<String> = e.media[TV].orEmpty()
            .filter { it.type == "TV_CHANNEL" && "GB" in it.allowedCountries }
            .mapNotNull { it.eventId?.trim()?.takeIf(String::isNotEmpty) }
    }
}
