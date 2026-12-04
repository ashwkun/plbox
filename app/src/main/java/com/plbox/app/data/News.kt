package com.plbox.app.data

import com.plbox.app.data.pl.FlexInt
import com.plbox.app.data.pl.PlApi
import com.plbox.app.model.AppClock
import com.plbox.app.model.Match
import com.plbox.app.model.Story
import com.plbox.app.model.StoryBlock
import com.plbox.app.model.StoryKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.util.Locale
import java.util.WeakHashMap

// ---- DTOs (CONTENT items with the fields PlDtos.ContentDto leaves out: body, author, tags, thumbnails) ------------

@Serializable
data class StoryPageDto(val content: List<StoryDto> = emptyList())

@Serializable
data class StoryDto(
    val id: Long = 0,
    val type: String? = null,
    val title: String? = null,
    val description: String? = null,
    val summary: String? = null,
    val subtitle: String? = null,
    val date: String? = null,
    val titleUrlSegment: String? = null,
    val hotlinkUrl: String? = null,
    val body: String? = null,
    val author: String? = null,
    @Serializable(FlexInt::class) val duration: Int? = null,
    val imageUrl: String? = null,
    val onDemandUrl: String? = null,
    val thumbnailUrl: String? = null,
    val leadMedia: StoryMediaDto? = null,
    val tags: List<StoryTagDto> = emptyList(),
    val references: List<StoryRefDto> = emptyList(),
    /** Videos: `{"mediaKindStreamingUrl": …}` (E6); any shape tolerated. */
    val additionalInfo: kotlinx.serialization.json.JsonElement? = null,
    /** Epoch millis of the last edit (a report shell is filled after full time). */
    val lastModified: Long? = null,
)

@Serializable
data class StoryMediaDto(
    val id: Long = 0,
    val type: String? = null,
    val title: String? = null,
    val description: String? = null,
    val imageUrl: String? = null,
    val onDemandUrl: String? = null,
)

@Serializable
data class StoryTagDto(val label: String? = null)

@Serializable
data class StoryRefDto(val type: String? = null, val sid: String? = null)

/** A PHOTO item (gallery widgets). */
@Serializable
data class PhotoDto(
    val id: Long = 0,
    val title: String? = null,
    val description: String? = null,
    val imageUrl: String? = null,
    val onDemandUrl: String? = null,
)

// ---- API ------------------------------------------------------------------------------------------------------

/**
 * CONTENT (api.md) for News: lists by tag, club reference or type, with `page` paging (pages hold at most 30
 * items whatever `pageSize` says, so "Load more" fetches the next page), and single text, video and photo items.
 */
class ContentApi(private val client: OkHttpClient) {

    suspend fun page(type: String, page: Int, tag: String? = null, reference: String? = null, size: Int = PAGE): List<StoryDto> =
        get<StoryPageDto>("${PlApi.CONTENT}/$type/EN/", "pageSize" to "$size", "page" to "$page", "tagNames" to tag, "references" to reference).content

    suspend fun text(id: Long): StoryDto = get("${PlApi.CONTENT}/text/EN/$id")
    suspend fun video(id: Long): StoryDto = get("${PlApi.CONTENT}/video/EN/$id")
    suspend fun photo(id: Long): PhotoDto = get("${PlApi.CONTENT}/photo/EN/$id")

    private suspend inline fun <reified T> get(url: String, vararg params: Pair<String, String?>): T = withContext(Dispatchers.IO) {
        val built = url.toHttpUrl().newBuilder().apply { params.forEach { (k, v) -> if (v != null) addQueryParameter(k, v) } }.build()
        val request = Request.Builder().url(built).header("Origin", PlApi.ORIGIN).header("Accept", "application/json").build()
        client.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Content ${r.code} for ${built.encodedPath}")
            PlApi.json.decodeFromString<T>(r.body.string())
        }
    }

    companion object {
        const val PAGE = 30
    }
}

// ---- Mapping and rules ------------------------------------------------------------------------------------------

/**
 * How a match's own items present on every surface (A7, content.md A.3): one rule for News, Today, Club news and
 * the Story sheet. A match report ("Report", tagged "Match Report") reads "Match report · Spurs 1–1 Fulham" and a
 * highlights item "Highlights · Spurs 1–1 Fulham" (AlertCopy.highlightsTitle's words: home first, en dash); both
 * are dated by their last edit when that is later (a report shell is created days early) and never before full
 * time. Without the match, a "WATCH HIGHLIGHTS: Spurs 1-1 Fulham" title still loses its shouting.
 */
object NewsPresent {
    enum class MatchKind { Report, Highlights }

    private const val DASH = "\u2013"
    private val WATCH = Regex("^WATCH\\s+HIGHLIGHTS\\s*:\\s*", RegexOption.IGNORE_CASE)
    private val SCORE = Regex("(\\d+)\\s*-\\s*(\\d+)")
    private val markup = Regex("(?is)<(script|style)[^>]*>.*?</\\1>|<[^>]+>")
    private val spaces = Regex("\\s+")

    /** The item's class when it belongs to one match (at most two match references), else null. */
    fun matchKind(title: String, tags: List<String>, matchIds: List<String>): MatchKind? {
        if (matchIds.isEmpty() || matchIds.size > 2) return null
        fun tagged(t: String) = tags.any { it.equals(t, ignoreCase = true) }
        return when {
            tagged("Highlights") || tagged("label:Match highlights") || WATCH.containsMatchIn(title) || title.startsWith("Highlights ·") -> MatchKind.Highlights
            tagged("Match Report") || title.trim().equals("Report", ignoreCase = true) -> MatchKind.Report
            else -> null
        }
    }

    /** "WATCH HIGHLIGHTS: Spurs 1-1 Fulham" → "Highlights · Spurs 1–1 Fulham"; other titles unchanged. */
    fun cleanTitle(title: String): String =
        if (!WATCH.containsMatchIn(title)) title
        else "Highlights · " + title.replace(WATCH, "").replace(SCORE) { "${it.groupValues[1]}$DASH${it.groupValues[2]}" }

    /** "Spurs 1–1 Fulham". */
    fun scoreLine(m: Match): String = "${m.home.club.shortName} ${m.home.score ?: 0}$DASH${m.away.score ?: 0} ${m.away.club.shortName}"

    fun title(kind: MatchKind, m: Match): String = when (kind) {
        MatchKind.Report -> "Match report · ${scoreLine(m)}"
        MatchKind.Highlights -> "Highlights · ${scoreLine(m)}"
    }

    /** The date to show: the last edit when later, and never before full time ([ft], else kick-off + 115 min). */
    fun published(published: Instant, updated: Instant?, m: Match, ft: Instant?): Instant {
        val edited = updated?.takeIf { it.isAfter(published) } ?: published
        return maxOf(edited, ft ?: m.kickoff.plus(Duration.ofMinutes(115)))
    }

    /** The one match an item is about, from [matches] (at most two references). */
    fun matchOf(matchIds: List<String>, matches: (String) -> Match?): Match? =
        matchIds.takeIf { it.size in 1..2 }?.firstNotNullOfOrNull(matches)

    /** [s] as its match presents it (finished matches only); unchanged otherwise. */
    fun story(s: Story, m: Match?, ft: Instant? = null): Story {
        if (m == null || !m.isFinished || m.id !in s.matchIds) return s
        val kind = matchKind(s.title, s.tags, s.matchIds) ?: return s
        return s.copy(title = title(kind, m), published = published(s.published, s.updated, m, ft))
    }

    fun story(s: Story, matches: Map<String, Match>?): Story =
        if (matches == null) s else story(s, matchOf(s.matchIds) { matches[it] })

    /** A Today item as its match presents it (A7): the same rule as [story]. */
    fun item(t: TaggedItem, m: Match?, ft: Instant?): com.plbox.app.model.NewsItem {
        if (m == null || !m.isFinished || m.id !in t.item.matchIds) return t.item
        val kind = matchKind(t.item.title, t.tags, t.item.matchIds) ?: return t.item
        // A report is shown only once it has text (A.3); a shell keeps its own title and is never listed.
        if (kind == MatchKind.Report && !t.hasBody && t.item.summary == null) return t.item
        return t.item.copy(title = title(kind, m), published = published(t.item.published, t.updated, m, ft))
    }

    /** Reader-visible words in a body (scripts and styles dropped). */
    fun words(body: String): Int {
        val text = body.replace(markup, " ").replace(spaces, " ").trim()
        return if (text.isEmpty()) 0 else text.split(' ').size
    }
}

object NewsRules {

    private const val WEB = "https://www.premierleague.com/en"

    fun story(dto: StoryDto): Story? {
        val published = dto.date?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
        val video = dto.type.equals("video", true)
        val hotlink = dto.hotlinkUrl?.trim()?.takeIf { it.isNotEmpty() }
        val body = dto.body?.takeIf { hasText(it) }
        val image = (dto.leadMedia?.onDemandUrl ?: dto.leadMedia?.imageUrl ?: dto.onDemandUrl ?: dto.imageUrl ?: dto.thumbnailUrl)
            ?.substringBefore('?')?.takeIf { it.startsWith("http") }
        val kind = when {
            video -> StoryKind.Video
            body == null && hotlink != null && hotlink.startsWith("http") && !isPl(hotlink) -> StoryKind.Link
            else -> StoryKind.Article
        }
        fun refs(type: String) = dto.references.filter { it.type == type }.mapNotNull { it.sid?.takeIf(String::isNotBlank) }.distinct()
        return Story(
            id = dto.id,
            kind = kind,
            title = NewsPresent.cleanTitle((dto.title ?: "").replace(Regex("\\s+"), " ").trim()),
            summary = (dto.summary ?: dto.description ?: dto.subtitle)?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() },
            published = published,
            image = image,
            imageAlt = dto.leadMedia?.title?.trim()?.takeIf { it.isNotEmpty() },
            author = dto.author?.trim()?.takeIf { it.isNotEmpty() },
            durationSeconds = dto.duration?.takeIf { it > 0 },
            webUrl = if (video) "$WEB/video/${dto.id}" else "$WEB/news/${dto.id}",
            hotlink = hotlink,
            body = body,
            clubIds = refs("SDP_FOOTBALL_TEAM"),
            matchIds = refs("SDP_FOOTBALL_MATCH"),
            playerIds = refs("SDP_FOOTBALL_PLAYER"),
            tags = dto.tags.mapNotNull { it.label },
            streamUrl = if (video) com.plbox.app.data.ext.VideoRules.streamOf(dto.additionalInfo) else null,
            updated = dto.lastModified?.let(Instant::ofEpochMilli),
            bodyWords = body?.let(NewsPresent::words) ?: 0,
        )
    }

    private fun isPl(url: String) = runCatching { java.net.URI(url).host.orEmpty().endsWith("premierleague.com") }.getOrDefault(false)

    /** A body with real text once scripts, styles and tags are gone (an empty shell has none). */
    internal fun hasText(body: String): Boolean {
        val stripped = body
            .replace(Regex("(?is)<script.*?</script>"), "")
            .replace(Regex("(?is)<style.*?</style>"), "")
            .replace(Regex("(?s)<!--.*?-->"), "")
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\s+"), " ")
        return stripped.trim().length >= 40
    }

    private val DROP_TAGS = setOf(
        "content-type:game", "label:gaming", "series:gaming", "label:giveaways", "series:fantasy",
        "label:fantasy premier league", "subtitletheme - fpl",
    )
    private val VOTE = Regex("^(vote|pick|choose|select)\\b", RegexOption.IGNORE_CASE)
    private val TEST = Regex("^\\W*(\\w+\\s+){0,2}test(ing)?\\W*$", RegexOption.IGNORE_CASE)

    /**
     * content.md A.3 "Always drop" for list surfaces, plus the live blog (only ever a Match-centre link) and the
     * app's own `plapp://` duplicates of web items.
     */
    fun dropped(s: Story): Boolean {
        val title = s.title
        val tags = s.tags.map { it.lowercase(Locale.ROOT) }
        val hot = s.hotlink?.lowercase(Locale.ROOT).orEmpty()
        return when {
            title.isBlank() -> true
            hot.startsWith("plapp:") -> true
            tags.isEmpty() && (hot.contains("utm_campaign=app") || hot.contains("play.google.com") || hot.contains("apps.apple.com")) -> true
            title.startsWith("Download", ignoreCase = true) -> true
            title.startsWith("Win ", ignoreCase = true) -> true
            tags.any { it in DROP_TAGS } -> true
            VOTE.containsMatchIn(title) && (tags.any { it.endsWith("-award") } || title.startsWith("Vote for", true)) -> true
            title.startsWith("LIVE", ignoreCase = false) || hot.endsWith("/blog") -> true
            TEST.matches(title) -> true
            // Shells: nothing to show beyond a title.
            s.summary == null && s.hotlink == null && s.image == null && !s.hasBody -> true
            else -> false
        }
    }

    private val NORMAL = Regex("[^a-z0-9]+")
    fun titleKey(title: String) = title.lowercase(Locale.ROOT).replace(NORMAL, " ").trim()

    /** Drops what [dropped] says, anything published after [now] (replays), and repeats (by title); newest first. */
    fun clean(items: List<Story>, now: Instant): List<Story> {
        val seen = HashSet<String>()
        val ids = HashSet<Long>()
        return items
            .asSequence()
            .filterNot(::dropped)
            .filter { !it.published.isAfter(now.plusSeconds(60)) }
            .sortedByDescending { it.published }
            .filter { ids.add(it.id) && seen.add(titleKey(it.title)) }
            .toList()
    }

    /**
     * Merges several feeds read page by page (News and Features) without items jumping when the next pages land:
     * only items at or after the horizon — the newest of each unfinished feed's oldest item — are complete.
     */
    fun merge(feeds: List<FeedPages>, now: Instant): List<Story> {
        val horizon = feeds.filter { !it.exhausted && it.items.isNotEmpty() }.maxOfOrNull { f -> f.items.minOf { it.published } }
        val all = clean(feeds.flatMap { it.items }, now)
        return if (horizon == null) all else all.filter { !it.published.isBefore(horizon) }
    }

    /** The "Your clubs" block: newest first across the followed clubs' feeds, at most [n]. */
    fun yourClubs(feeds: List<List<Story>>, now: Instant, n: Int = 4): List<Story> = clean(feeds.flatten(), now).take(n)
}

/** One feed's pages so far; [exhausted] when its last page came back short. */
data class FeedPages(val items: List<Story>, val exhausted: Boolean)

// ---- Repository ---------------------------------------------------------------------------------------------------

/**
 * News for the News tab and the Story sheet: the editorial feed (`label:News` + `label:Features`), club feeds,
 * videos, single items and the reader's resolved blocks. One per [League] (a replay gets fresh caches).
 */
class NewsDesk(private val api: ContentApi, private val league: League, private val clock: () -> Instant = AppClock::now) {

    private val pages = TtlCache<String, List<Story>>(clock) { Duration.ofMinutes(5) }
    private val items = TtlCache<Long, Story>(clock) { Duration.ofMinutes(30) }
    private val photos = TtlCache<Long, PhotoDto>(clock) { null }
    private val reads = TtlCache<Long, List<StoryBlock>>(clock) { Duration.ofMinutes(30) }

    private suspend fun page(key: String, force: Boolean, load: suspend () -> List<StoryDto>): List<Story> =
        pages.get(key, force) { load().mapNotNull(NewsRules::story).also { list -> list.forEach { items.put(it.id, it) } } }

    private suspend fun feed(type: String, tag: String?, ref: String?, count: Int, force: Boolean): FeedPages = coroutineScope {
        val got = (0 until count).map { p -> async { page("$type|$tag|$ref|$p", force) { api.page(type, p, tag, ref) } } }.awaitAll()
        FeedPages(got.flatten(), exhausted = got.last().size < ContentApi.PAGE)
    }

    /** The editorial feed, [count] pages deep. */
    suspend fun latest(count: Int, force: Boolean = false): Pair<List<Story>, Boolean> = coroutineScope {
        val news = async { feed("text", "label:News", null, count, force) }
        val features = async { feed("text", "label:Features", null, count, force) }
        val feeds = listOf(news.await(), features.await())
        NewsRules.merge(feeds, clock()) to feeds.all { it.exhausted }
    }

    /** A club's feed (`references=SDP_FOOTBALL_TEAM:{id}`), [count] pages deep. */
    suspend fun club(clubId: String, count: Int = 1, force: Boolean = false): Pair<List<Story>, Boolean> {
        val f = feed("text", null, "SDP_FOOTBALL_TEAM:$clubId", count, force)
        return NewsRules.clean(f.items, clock()) to f.exhausted
    }

    suspend fun videos(count: Int = 1, force: Boolean = false): Pair<List<Story>, Boolean> {
        val f = feed("video", null, null, count, force)
        return NewsRules.clean(f.items, clock()) to f.exhausted
    }

    fun cached(id: Long): Story? = items.peek(id)

    /** One item, fresh from `text/EN/{id}` or `video/EN/{id}` (lists already carry the body, so this is for links). */
    suspend fun story(id: Long, video: Boolean = false): Story =
        items.peek(id) ?: run {
            val dto = if (video) api.video(id) else api.text(id)
            (NewsRules.story(dto) ?: throw IOException("Story $id has no date")).also { items.put(id, it) }
        }

    /** The reader's blocks for [story]: parsed body with match cards, articles, videos and photos resolved. */
    suspend fun read(story: Story): List<StoryBlock> = reads.get(story.id) {
        val raw = withContext(Dispatchers.Default) { StoryHtml.parse(story.body) }
        resolve(raw)
    }

    private suspend fun resolve(blocks: List<StoryBlock>): List<StoryBlock> = coroutineScope {
        val schedule = async { runCatching { league.schedule() }.getOrDefault(emptyList()) }
        blocks.map { b ->
            async {
                when (b) {
                    is StoryBlock.MatchCard -> {
                        val m: Match? = schedule.await().firstOrNull { it.id == b.matchId } ?: runCatching { league.match(b.matchId) }.getOrNull()
                        m?.let { b.copy(match = it) }
                    }
                    is StoryBlock.Article -> runCatching { story(b.id) }.getOrNull()?.takeUnless(NewsRules::dropped)?.let { b.copy(story = it) }
                    is StoryBlock.Video -> runCatching { story(b.id, video = true) }.getOrNull()?.let { b.copy(story = it) }
                    is StoryBlock.Photo -> runCatching { photos.get(b.id) { api.photo(b.id) } }.getOrNull()?.let { p ->
                        val url = (p.onDemandUrl ?: p.imageUrl)?.substringBefore('?') ?: return@let null
                        b.copy(url = url, caption = (p.description ?: p.title)?.trim()?.takeIf { it.isNotEmpty() })
                    }
                    else -> b
                }
            }
        }.awaitAll().filterNotNull()
    }

    companion object {
        private val desks = WeakHashMap<League, NewsDesk>()

        /** The desk for [league] (replays replace the League, and with it these caches). */
        fun of(league: League, http: OkHttpClient): NewsDesk = synchronized(desks) {
            desks.getOrPut(league) { NewsDesk(ContentApi(http), league) }
        }
    }
}
