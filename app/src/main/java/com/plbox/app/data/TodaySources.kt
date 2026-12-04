package com.plbox.app.data

import com.plbox.app.data.pl.FlexInt
import com.plbox.app.data.pl.ContentDto
import com.plbox.app.data.pl.LeaderDto
import com.plbox.app.data.pl.Page
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.model.Leader
import com.plbox.app.model.NewsItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.util.WeakHashMap

/**
 * Today's extra sources (content.md Appendix A): FPL bootstrap and fixtures (team news, BanWatch, top performers,
 * the Golden Boot fallback), tagged CONTENT (classes of A.3: highlights, team news, report…), and PLAYER_LB paged
 * with `_next` (ClubLeaders and the Golden Boot from one source). Every call goes through the app's OkHttp client
 * (so replays and the screenshot harness see it) and is cached per [League] instance.
 */
class TodaySources internal constructor(private val http: OkHttpClient, clock: () -> Instant) {

    private val boot = TtlCache<Unit, FplBoot>(clock) { Duration.ofHours(1) }
    private val fixtures = TtlCache<Int, List<FplFixture>>(clock) { f -> if (f.all { it.finished }) Duration.ofHours(6) else Duration.ofMinutes(15) }
    private val content = TtlCache<String, List<TaggedItem>>(clock) { Duration.ofMinutes(10) }
    private val scorers = TtlCache<Set<String>, ScorerBoard>(clock) { Duration.ofMinutes(30) }

    /** FPL_BOOT: players with status, news, cards and goals; null when FPL is unreachable. */
    suspend fun fpl(force: Boolean = false): FplBoot? = runCatching {
        boot.get(Unit, force) { get<FplBootDto>("$FPL/bootstrap-static/").let(::mapBoot) }
    }.getOrNull()

    /** FPL_FIX for gameweek [event], keyed by PL match id. */
    suspend fun fplFixtures(event: Int, force: Boolean = false): List<FplFixture> = runCatching {
        fixtures.get(event, force) { get<List<FplFixtureDto>>("$FPL/fixtures/", "event" to "$event").map(::mapFixture) }
    }.getOrDefault(emptyList())

    /** CONTENT text with tags for a reference (`SDP_FOOTBALL_TEAM:6`, `SDP_FOOTBALL_MATCH:2645324`) or a tag. */
    suspend fun tagged(reference: String? = null, tag: String? = null, pageSize: Int = 30, force: Boolean = false): List<TaggedItem> =
        runCatching {
            content.get("$reference|$tag|$pageSize", force) {
                get<TaggedPageDto>(
                    "${PlApi.CONTENT}/text/EN/",
                    "pageSize" to "$pageSize", "references" to reference, "tagNames" to tag,
                ).content.mapNotNull(::mapTagged)
            }
        }.getOrDefault(emptyList())

    /**
     * PLAYER_LB(goals), paged 100 at a time until every club in [clubs] has a row (at most 5 pages): the top of the
     * board plus each club's best scorer with his rank, from one source (A.2 ClubLeaders).
     */
    suspend fun scorers(clubs: Set<String>, force: Boolean = false): ScorerBoard? = runCatching {
        scorers.get(clubs, force) {
            val rows = ArrayList<LeaderDto>()
            var next: String? = null
            var pages = 0
            do {
                val page: Page<LeaderDto> = get(
                    "${PlApi.BASE}/v3/competitions/${PlApi.COMPETITION}/seasons/${PlApi.SEASON}/players/stats/leaderboard",
                    "_sort" to "goals:desc", "_limit" to "100", "_next" to next,
                )
                rows += page.data
                next = page.pagination?.next
                pages++
                val have = rows.mapNotNull { it.playerMetadata.currentTeam?.id }.toSet()
            } while (next != null && pages < 5 && !have.containsAll(clubs))
            val leaders = PlMappers.leaders(rows, "goals")
            ScorerBoard(leaders, clubs.associateWith { c -> leaders.firstOrNull { it.player.clubId == c && it.value > 0 } })
        }
    }.getOrNull()

    /**
     * COMMENTARY newest first (`_sort=timestamp:desc`, verified, A.4), for the card's Now line. MATCH centre's
     * DETAIL commentary is the oldest 60 entries, so a live Now line needs this page.
     */
    suspend fun latestCommentary(matchId: String): List<com.plbox.app.model.Commentary> = runCatching {
        val page: Page<com.plbox.app.data.pl.CommentaryDto> = get(
            "${PlApi.BASE}/v2/matches/$matchId/commentary", "lang" to "en", "_limit" to "40", "_sort" to "timestamp:desc",
        )
        PlMappers.commentary(page.data)
    }.getOrDefault(emptyList())

    private suspend inline fun <reified T> get(url: String, vararg params: Pair<String, String?>): T = withContext(Dispatchers.IO) {
        val built = url.toHttpUrl().newBuilder().apply { params.forEach { (k, v) -> if (v != null) addQueryParameter(k, v) } }.build()
        val request = Request.Builder().url(built).header("Accept", "application/json").apply {
            if (!url.startsWith(FPL)) header("Origin", PlApi.ORIGIN)
        }.build()
        http.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("${r.code} for ${built.encodedPath}")
            PlApi.json.decodeFromString<T>(r.body.string())
        }
    }

    companion object {
        const val FPL = "https://fantasy.premierleague.com/api"
        private val instances = WeakHashMap<League, TodaySources>()

        /** One instance per [League] (a replay scene gets a fresh League, so fresh caches). */
        fun of(league: League, http: OkHttpClient): TodaySources = synchronized(instances) {
            instances.getOrPut(league) { TodaySources(http, league.clock) }
        }

        internal fun mapBoot(dto: FplBootDto): FplBoot {
            val teamCode = dto.teams.associate { it.id to it.code.toString() }
            val players = dto.elements.map { e ->
                FplPlayer(
                    fplId = e.id, plId = e.code.toString(), clubId = e.teamCode?.toString() ?: teamCode[e.team].orEmpty(),
                    name = e.webName, status = e.status, chance = e.chance, news = e.news.trim(),
                    newsAdded = e.newsAdded?.let { runCatching { Instant.parse(it) }.getOrNull() },
                    goals = e.goals, yellows = e.yellows, reds = e.reds, minutes = e.minutes,
                    first = e.firstName, second = e.secondName,
                )
            }
            return FplBoot(players, dto.events.firstOrNull { it.current }?.id)
        }

        internal fun mapFixture(dto: FplFixtureDto): FplFixture {
            fun stat(key: String) = dto.stats.firstOrNull { it.identifier == key }
            fun all(key: String): Map<Int, Int> = stat(key)?.let { s -> (s.h + s.a).associate { it.element to it.value } }.orEmpty()
            return FplFixture(
                id = dto.id, matchId = dto.code.toString(), event = dto.event, finished = dto.finished,
                bps = all("bps"), goals = all("goals_scored"), assists = all("assists"), saves = all("saves"),
                bonus = all("bonus"), penaltiesSaved = all("penalties_saved"), defensive = all("defensive_contribution"),
            )
        }

        private val drops = listOf("content-type:game", "label:gaming", "series:gaming", "label:giveaways", "series:fantasy", "label:fantasy premier league", "subtitletheme - fpl")

        /** A.3 "Always drop": promotions, games, giveaways, fantasy, award votes, blank titles and empty shells. */
        internal fun dropped(dto: TaggedDto): Boolean {
            val tags = dto.tags.mapNotNull { it.label?.lowercase() }
            val title = dto.title.trim()
            val link = dto.hotlinkUrl.orEmpty()
            return title.isBlank() ||
                title.startsWith("Download") || title.startsWith("Win ") ||
                (tags.isEmpty() && (link.contains("utm_campaign=app") || link.contains("play.google.com") || link.contains("apps.apple.com"))) ||
                tags.any { it in drops } ||
                (tags.any { it.endsWith("-award") } && listOf("Vote", "Pick", "Choose", "Select").any { title.startsWith(it) }) ||
                (dto.summary.isNullOrBlank() && dto.description.isNullOrBlank() && dto.hotlinkUrl.isNullOrBlank() && dto.leadMedia == null && dto.body.isNullOrBlank())
        }

        internal fun mapTagged(dto: TaggedDto): TaggedItem? {
            if (dropped(dto)) return null
            val item = PlMappers.news(
                ContentDto(
                    id = dto.id, type = dto.type, title = dto.title, description = dto.description, summary = dto.summary,
                    date = dto.date, titleUrlSegment = dto.titleUrlSegment, hotlinkUrl = dto.hotlinkUrl, duration = dto.duration,
                    imageUrl = dto.imageUrl, onDemandUrl = dto.onDemandUrl, thumbnailUrl = dto.thumbnailUrl,
                    leadMedia = dto.leadMedia, references = dto.references,
                ),
            ) ?: return null
            return TaggedItem(
                item, dto.tags.mapNotNull { it.label }, hasBody = bodyText(dto.body).isNotEmpty(), link = dto.hotlinkUrl,
                updated = dto.lastModified?.let(Instant::ofEpochMilli),
            )
        }

        private val markup = Regex("(?is)<(script|style)[^>]*>.*?</\\1>|<[^>]+>")
        private val spaces = Regex("\\s+")

        /** A body's reader-visible text: an unfilled "Report" shell's body is only a stylesheet link and scripts. */
        internal fun bodyText(body: String?): String = body?.replace(markup, " ")?.replace(spaces, " ")?.trim().orEmpty()
    }
}

/** A CONTENT item with what A.3 classifies on. */
data class TaggedItem(val item: NewsItem, val tags: List<String>, val hasBody: Boolean, val link: String?, val updated: Instant? = null) {
    fun tagged(t: String) = tags.any { it.equals(t, ignoreCase = true) }
}

data class ScorerBoard(val leaders: List<Leader>, val byClub: Map<String, Leader?>)

data class FplPlayer(
    val fplId: Int,
    val plId: String,
    val clubId: String,
    val name: String,
    val status: String,
    val chance: Int?,
    val news: String,
    val newsAdded: Instant?,
    val goals: Int,
    val yellows: Int,
    val reds: Int,
    val minutes: Int,
    /** FPL `first_name` / `second_name` ("Micky", "van de Ven"), for the name when PL's is unknown. */
    val first: String = "",
    val second: String = "",
)

data class FplBoot(val players: List<FplPlayer>, val currentEvent: Int?) {
    val byPl: Map<String, FplPlayer> by lazy { players.associateBy { it.plId } }
    val byFpl: Map<Int, FplPlayer> by lazy { players.associateBy { it.fplId } }
}

data class FplFixture(
    val id: Int,
    val matchId: String,
    val event: Int?,
    val finished: Boolean,
    val bps: Map<Int, Int>,
    val goals: Map<Int, Int>,
    val assists: Map<Int, Int>,
    val saves: Map<Int, Int>,
    val bonus: Map<Int, Int>,
    val penaltiesSaved: Map<Int, Int>,
    /** FPL `defensive_contribution` (clearances, blocks, interceptions, tackles, recoveries). */
    val defensive: Map<Int, Int> = emptyMap(),
)

// ---- DTOs ------------------------------------------------------------------------------------

@Serializable
data class FplBootDto(
    val elements: List<FplElementDto> = emptyList(),
    val teams: List<FplTeamDto> = emptyList(),
    val events: List<FplEventDto> = emptyList(),
)

@Serializable
data class FplElementDto(
    val id: Int = 0,
    val code: Long = 0,
    val team: Int = 0,
    @SerialName("team_code") val teamCode: Int? = null,
    @SerialName("web_name") val webName: String = "",
    @SerialName("first_name") val firstName: String = "",
    @SerialName("second_name") val secondName: String = "",
    val status: String = "a",
    @SerialName("chance_of_playing_next_round") @Serializable(FlexInt::class) val chance: Int? = null,
    val news: String = "",
    @SerialName("news_added") val newsAdded: String? = null,
    @SerialName("goals_scored") val goals: Int = 0,
    @SerialName("yellow_cards") val yellows: Int = 0,
    @SerialName("red_cards") val reds: Int = 0,
    val minutes: Int = 0,
)

@Serializable
data class FplTeamDto(val id: Int = 0, val code: Int = 0)

@Serializable
data class FplEventDto(val id: Int = 0, @SerialName("is_current") val current: Boolean = false, val finished: Boolean = false)

@Serializable
data class FplFixtureDto(
    val id: Int = 0,
    val code: Long = 0,
    val event: Int? = null,
    val finished: Boolean = false,
    val stats: List<FplStatDto> = emptyList(),
)

@Serializable
data class FplStatDto(val identifier: String = "", val h: List<FplValueDto> = emptyList(), val a: List<FplValueDto> = emptyList())

@Serializable
data class FplValueDto(val value: Int = 0, val element: Int = 0)

@Serializable
data class TaggedPageDto(val content: List<TaggedDto> = emptyList())

@Serializable
data class TaggedTagDto(val label: String? = null)

/** ContentDto plus `tags` and `body` (A.3 needs both). */
@Serializable
data class TaggedDto(
    val id: Long = 0,
    val type: String? = null,
    val title: String = "",
    val description: String? = null,
    val summary: String? = null,
    val date: String? = null,
    val titleUrlSegment: String? = null,
    val hotlinkUrl: String? = null,
    @Serializable(FlexInt::class) val duration: Int? = null,
    val imageUrl: String? = null,
    val onDemandUrl: String? = null,
    val thumbnailUrl: String? = null,
    val leadMedia: com.plbox.app.data.pl.LeadMediaDto? = null,
    val references: List<com.plbox.app.data.pl.ReferenceDto> = emptyList(),
    val tags: List<TaggedTagDto> = emptyList(),
    val body: String? = null,
    /** Epoch millis of the last edit (A7: a report shell is filled after full time). */
    val lastModified: Long? = null,
)
