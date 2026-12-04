package com.plbox.app.data.ext

import com.plbox.app.data.TtlCache
import com.plbox.app.data.pl.PlApi
import com.plbox.app.model.AppClock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.time.Duration
import java.time.Instant

/**
 * E6 playable video (content.md "Fourth update"; sources.md 9 "PL videos with playable HLS"): PL content videos
 * whose `additionalInfo.mediaKindStreamingUrl` is an unencrypted HLS master, played in-app with Media3.
 * Rights-holder highlights are not these: they stay YouTube hotlinks.
 *
 * [forClub] reads the same `video/EN/?pageSize=10&references=SDP_FOOTBALL_TEAM:{id}` call as the Club page's news
 * (one replay file serves both); [forMatch] reads the match's own videos. Both are null on any failure.
 */
class PlVideos internal constructor(
    private val http: OkHttpClient,
    private val clock: () -> Instant = AppClock::now,
) {
    private val lists = TtlCache<String, List<PlVideo>>(clock) { TTL }
    private val breaker = HostBreaker(clock)

    /** A club's newest videos (press conferences live here). */
    suspend fun forClub(clubId: String, force: Boolean = false): List<PlVideo>? = list("SDP_FOOTBALL_TEAM:$clubId", CLUB_PAGE, force)

    /** Videos referencing a match (reaction, interviews, compilations). */
    suspend fun forMatch(matchId: String, force: Boolean = false): List<PlVideo>? = list("SDP_FOOTBALL_MATCH:$matchId", MATCH_PAGE, force)

    private suspend fun list(reference: String, size: Int, force: Boolean): List<PlVideo>? = breaker.guard(PlPhotos.HOST) {
        MediaHttp.attempt {
            lists.get("$reference|$size", force) {
                val url = "${PlApi.CONTENT}/video/EN/".toHttpUrl().newBuilder()
                    .addQueryParameter("pageSize", "$size")
                    .addQueryParameter("references", reference)
                    .build()
                MediaHttp.json<VideoPageDto>(http, url, mapOf("Origin" to PlApi.ORIGIN)).content.mapNotNull(VideoRules::video)
            }
        }
    }

    companion object {
        /** The Club page's video call uses 10: the same URL, so one cached response (and one replay file) serves both. */
        const val CLUB_PAGE = 10
        const val MATCH_PAGE = 20
        private val TTL = Duration.ofMinutes(5)

        @Volatile private var shared: PlVideos? = null

        fun get(http: OkHttpClient): PlVideos = shared?.takeIf { it.http === http }
            ?: synchronized(this) { shared?.takeIf { it.http === http } ?: PlVideos(http).also { shared = it } }
    }
}

/** One PL video. [streamUrl] is its HLS master, null when it can't play in-app (then it opens on the web as before). */
data class PlVideo(
    val id: Long,
    val title: String,
    val summary: String?,
    val streamUrl: String?,
    /** Base thumbnail URL (no query); size it with `Images.sized`. */
    val thumbnail: String?,
    val durationSeconds: Int?,
    val published: Instant,
    val clubIds: List<String>,
    val matchIds: List<String>,
    val tags: Set<String>,
) {
    val playable: Boolean get() = streamUrl != null
}

/** E6's rules: what plays in-app, the Preview's press conference and the Summary's reaction videos. */
object VideoRules {
    /** Preview S0–S3: a press conference from the last 3 days. */
    val PRESS_WINDOW: Duration = Duration.ofDays(3)

    /** Summary S7/S8: at most this many reaction videos in Report and reaction. */
    const val REACTIONS = 2

    /**
     * The HLS URL in a CONTENT item's `additionalInfo` (any shape tolerated: photos carry `{}`), or null unless it is
     * an https `.m3u8`.
     */
    fun streamOf(additionalInfo: JsonElement?): String? {
        val v = ((additionalInfo as? JsonObject)?.get("mediaKindStreamingUrl") as? JsonPrimitive)?.takeIf { it.isString }?.content
        return v?.trim()?.takeIf { it.startsWith("https://") && it.substringBefore('?').endsWith(".m3u8") }
    }

    fun video(dto: VideoItemDto): PlVideo? {
        val published = dto.publishFrom?.takeIf { it > 0 }?.let(Instant::ofEpochMilli)
            ?: dto.date?.let { runCatching { Instant.parse(it) }.getOrNull() }
            ?: return null
        val title = dto.title?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        fun refs(type: String) = dto.references.filter { it.type == type }.mapNotNull { it.sid ?: it.id?.toString() }.distinct()
        return PlVideo(
            id = dto.id,
            title = title,
            summary = (dto.summary ?: dto.description)?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() },
            streamUrl = streamOf(dto.additionalInfo),
            thumbnail = (dto.thumbnailUrl ?: dto.imageUrl ?: dto.onDemandUrl)?.substringBefore('?')?.takeIf { it.startsWith("http") },
            durationSeconds = dto.duration?.takeIf { it > 0 },
            published = published,
            clubIds = refs("SDP_FOOTBALL_TEAM"),
            matchIds = refs("SDP_FOOTBALL_MATCH"),
            tags = dto.tags.mapNotNull { it.label }.toSet(),
        )
    }

    private val press = Regex("press conference", RegexOption.IGNORE_CASE)

    /**
     * Preview block 9's lead tile: a playable video referenced to one of [clubIds], published in the last 3 days
     * before [now], whose title says "press conference"; the newest. (PL interview titles rarely say it: on
     * 3 Dec 2026 none of the 20 clubs' feeds had one, so the tile is usually absent.)
     */
    fun pressConference(videos: List<PlVideo>, clubIds: Set<String>, now: Instant): PlVideo? = videos
        .asSequence()
        .filter { it.playable && press.containsMatchIn(it.title) && it.clubIds.any(clubIds::contains) }
        .filter { !it.published.isAfter(now) && Duration.between(it.published, now) <= PRESS_WINDOW }
        .distinctBy { it.id }
        .maxByOrNull { it.published }

    private val notReaction = setOf("series:fantasy", "label:Fantasy Premier League", "series:archive", "content-type:game")
    private val highlights = Regex("\\bhighlights\\b|match replay", RegexOption.IGNORE_CASE)
    private val reactionWords = Regex("\\breact(s|ion)?\\b|press conference|post-match|\\bsays\\b|['‘’\"“”:]", RegexOption.IGNORE_CASE)

    /**
     * Summary block 7's reaction videos: playable, about this match only (it references [matchId] and at most one
     * other match, so round-ups and compilations are out), published after [kickoff], not FPL, archive or
     * highlights. Interviews and reaction titles first, then newest; at most [REACTIONS].
     */
    fun reactions(videos: List<PlVideo>, matchId: String, kickoff: Instant, now: Instant): List<PlVideo> = videos
        .asSequence()
        .filter { it.playable && matchId in it.matchIds && it.matchIds.size <= 2 }
        .filter { !it.published.isBefore(kickoff) && !it.published.isAfter(now) }
        .filter { v -> v.tags.none { it in notReaction } && !highlights.containsMatchIn(v.title) }
        .distinctBy { it.id }
        .sortedWith(compareByDescending<PlVideo> { "series:interviews" in it.tags || reactionWords.containsMatchIn(it.title) }.thenByDescending { it.published })
        .take(REACTIONS)
        .toList()
}

// ---- DTOs (VIDEO items; every field optional) ----------------------------------------------------------------

@Serializable
data class VideoPageDto(val content: List<VideoItemDto> = emptyList())

@Serializable
data class VideoItemDto(
    val id: Long = 0,
    val title: String? = null,
    val description: String? = null,
    val summary: String? = null,
    val date: String? = null,
    val publishFrom: Long? = null,
    @Serializable(com.plbox.app.data.pl.FlexInt::class) val duration: Int? = null,
    val thumbnailUrl: String? = null,
    val imageUrl: String? = null,
    val onDemandUrl: String? = null,
    val additionalInfo: JsonElement? = null,
    val tags: List<VideoTagDto> = emptyList(),
    val references: List<VideoRefDto> = emptyList(),
)

@Serializable
data class VideoTagDto(val label: String? = null)

@Serializable
data class VideoRefDto(val type: String? = null, val sid: String? = null, val id: Long? = null)
