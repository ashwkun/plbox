package com.plbox.app.data.ext

import com.plbox.app.data.TtlCache
import com.plbox.app.data.pl.PlApi
import com.plbox.app.model.AppClock
import com.plbox.app.model.PersonName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.time.Duration
import java.time.Instant

/**
 * E4 match photography (content.md "Fourth update"; sources.md 6b): the PL content API's agency photos for one
 * match, `photo/EN/?pageSize=30&references=SDP_FOOTBALL_MATCH:{id}`, newest first. Personal-use editorial photos:
 * the app shows them and never offers a download or share.
 *
 * Optional like FPL: [forMatch] is null on any failure and the Photos carousel, the goal-row thumbnails and the
 * Now line's goal photo are then simply absent.
 */
class PlPhotos internal constructor(
    private val http: OkHttpClient,
    private val clock: () -> Instant = AppClock::now,
) {
    private val pages = TtlCache<String, List<MatchPhoto>>(clock) { TTL }
    private val breaker = HostBreaker(clock)

    /**
     * The match's photos, newest first. [deep] also reads the second page when the first is full (an early goal's
     * photo is past the newest 30 by full time).
     */
    suspend fun forMatch(matchId: String, deep: Boolean = false, force: Boolean = false): List<MatchPhoto>? =
        breaker.guard(HOST) {
            MediaHttp.attempt {
                val first = page(matchId, 0, force)
                if (!deep || first.size < PAGE) first
                else (first + (MediaHttp.attempt { page(matchId, 1, force) } ?: emptyList())).distinctBy { it.id }
            }
        }

    private suspend fun page(matchId: String, page: Int, force: Boolean): List<MatchPhoto> =
        pages.get("$matchId|$page", force) {
            val url = "${PlApi.CONTENT}/photo/EN/".toHttpUrl().newBuilder()
                .addQueryParameter("pageSize", "$PAGE")
                .apply { if (page > 0) addQueryParameter("page", "$page") }
                .addQueryParameter("references", "SDP_FOOTBALL_MATCH:$matchId")
                .build()
            MediaHttp.json<PhotoPageDto>(http, url, mapOf("Origin" to PlApi.ORIGIN)).content.mapNotNull(PhotoRules::photo)
        }

    companion object {
        const val HOST = "footballapi.pulselive.com"
        /** The API's page cap. */
        const val PAGE = 30
        /** Live photos land about 2 min after a goal; the Match centre polls no faster than this. */
        private val TTL = Duration.ofSeconds(90)

        @Volatile private var shared: PlPhotos? = null

        /** The process-wide client for [http] (a new client, as in tests, gets a new instance). */
        fun get(http: OkHttpClient): PlPhotos = shared?.takeIf { it.http === http }
            ?: synchronized(this) { shared?.takeIf { it.http === http } ?: PlPhotos(http).also { shared = it } }
    }
}

/** One agency photo of a match. [url] is the base `onDemandUrl`: size it with [sized] (the CDN needs a width). */
data class MatchPhoto(
    val id: Long,
    val title: String,
    val url: String,
    /** Width / height of the original (about 1.5 for most). */
    val aspect: Float,
    val published: Instant,
    val playerIds: List<String>,
) {
    /** The rendition for [width] px (`?width=`; without a size the CDN answers 400). */
    fun sized(width: Int): String = "$url?width=$width"
}

/** E4's rules: which photos are match photos, the carousel, and a goal's photo. */
object PhotoRules {
    /** The carousel's length (content.md E4: "newest 8"). */
    const val CAROUSEL = 8

    /** Promotional stills referenced to the match (PL+ highlights cards, thumbnails, graphics): not photography. */
    private val promo = Regex(
        "\\bPL\\+|highlights|\\bthumb(nail)?\\b|match replay|graphic|\\b16x9\\b|\\(png\\)",
        RegexOption.IGNORE_CASE,
    )

    fun photo(dto: PhotoItemDto): MatchPhoto? {
        val url = (dto.onDemandUrl ?: dto.imageUrl)?.substringBefore('?')?.takeIf { it.startsWith("https://") } ?: return null
        val title = dto.title?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        val published = dto.publishFrom?.takeIf { it > 0 }?.let(Instant::ofEpochMilli) ?: return null
        val ratio = dto.originalDetails?.aspectRatio?.takeIf { it > 0.2 && it < 5 }
            ?: dto.originalDetails?.let { d -> if ((d.width ?: 0) > 0 && (d.height ?: 0) > 0) d.width!!.toFloat() / d.height!! else null }
            ?: 1.5f
        return MatchPhoto(
            id = dto.id,
            title = title,
            url = url,
            aspect = ratio,
            published = published,
            playerIds = dto.references.filter { it.type == "SDP_FOOTBALL_PLAYER" }.mapNotNull { it.sid ?: it.id?.toString() },
        )
    }

    /** A real match photo: titled, not a promotional still. */
    fun isMatchPhoto(p: MatchPhoto): Boolean = p.title.isNotBlank() && !promo.containsMatchIn(p.title)

    /** The Photos carousel (Summary S7/S8): the newest 8 match photos, newest first. */
    fun carousel(all: List<MatchPhoto>, n: Int = CAROUSEL): List<MatchPhoto> =
        all.filter(::isMatchPhoto).distinctBy { it.id }.sortedByDescending { it.published }.take(n)

    /**
     * The photo for a goal (Key events row, the Now line's goal card): a title that names the scorer and says
     * "scores" or "celebrates" ("Rodrigo Muniz scores for Fulham"). With the goal's [at] instant, the first such
     * photo published at or after it (a brace gets one photo per goal); otherwise the newest. Null for own goals'
     * scorers is the caller's call: pass only the scorer of a goal for their own side.
     */
    fun goalPhoto(all: List<MatchPhoto>, scorer: PersonName, at: Instant? = null): MatchPhoto? {
        val matching = all.filter { isMatchPhoto(it) && namesScorer(it.title, scorer) && celebrates(it.title) }
        if (matching.isEmpty()) return null
        if (at == null) return matching.maxByOrNull { it.published }
        // Photos land a minute or two after the goal; a minute of slack for clocks.
        val from = at.minusSeconds(60)
        return matching.filter { !it.published.isBefore(from) }.minByOrNull { it.published }
    }

    private val action = Regex("\\b(scores|celebrates)\\b", RegexOption.IGNORE_CASE)

    fun celebrates(title: String): Boolean = action.containsMatchIn(title)

    /** The title names the player: their display name, or their last name as a whole word. */
    fun namesScorer(title: String, name: PersonName): Boolean {
        val candidates = listOf(name.display, name.last, name.surname).map { it.trim() }.filter { it.length >= 3 }.distinct()
        return candidates.any { c -> Regex("(?<![\\p{L}])" + Regex.escape(c) + "(?![\\p{L}])", RegexOption.IGNORE_CASE).containsMatchIn(title) }
    }
}

// ---- DTOs (PHOTO items; every field optional) -----------------------------------------------------------------

@Serializable
data class PhotoPageDto(val content: List<PhotoItemDto> = emptyList())

@Serializable
data class PhotoItemDto(
    val id: Long = 0,
    val title: String? = null,
    val description: String? = null,
    val publishFrom: Long? = null,
    val onDemandUrl: String? = null,
    val imageUrl: String? = null,
    val originalDetails: PhotoDetailsDto? = null,
    val references: List<PhotoRefDto> = emptyList(),
)

@Serializable
data class PhotoDetailsDto(val width: Int? = null, val height: Int? = null, val aspectRatio: Float? = null)

@Serializable
data class PhotoRefDto(val type: String? = null, val sid: String? = null, val id: Long? = null)
