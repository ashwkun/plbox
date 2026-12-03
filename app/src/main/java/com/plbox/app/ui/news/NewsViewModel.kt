package com.plbox.app.ui.news

import androidx.lifecycle.viewModelScope
import com.plbox.app.PlboxApp
import com.plbox.app.data.NewsDesk
import com.plbox.app.data.NewsRules
import com.plbox.app.data.teams
import com.plbox.app.model.AppClock
import com.plbox.app.model.Match
import com.plbox.app.model.Story
import com.plbox.app.ui.Feed
import com.plbox.app.ui.FeedViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.time.Duration

/** The News tab's filter chips (design.md 3.9): Latest, one per followed club, Video. Saved as [key]. */
sealed interface NewsFilter {
    val key: String

    data object Latest : NewsFilter {
        override val key = "latest"
    }

    data class Club(val id: String) : NewsFilter {
        override val key get() = "club:$id"
    }

    data object Video : NewsFilter {
        override val key = "video"
    }

    companion object {
        fun parse(key: String): NewsFilter = when {
            key == "video" -> Video
            key.startsWith("club:") -> Club(key.removePrefix("club:"))
            else -> Latest
        }
    }
}

/** One list as loaded: items newest first, [pages] deep; [exhausted] when there is nothing older. */
data class NewsPage(val items: List<Story>, val pages: Int, val exhausted: Boolean)

/**
 * News tab data: one feed per filter and depth ("Load more" adds a page: CONTENT pages hold 30 items at most), the
 * video strip, the "Your clubs" block (content.md 5.5) and the season's matches for ScoreBug chips. First pages
 * re-poll every 10 minutes while the tab is open.
 */
class NewsViewModel(private val app: PlboxApp) : FeedViewModel() {

    private val desk: NewsDesk get() = NewsDesk.of(app.league, app.http)
    private val every = { p: NewsPage -> if (p.pages == 1) Duration.ofMinutes(10) else null }
    private val lists = LinkedHashMap<String, Feed<NewsPage>>()
    private val clubBlocks = LinkedHashMap<String, Feed<List<Story>>>()

    fun list(filter: NewsFilter, pages: Int): Feed<NewsPage> = synchronized(lists) {
        lists.getOrPut("${filter.key}|$pages") {
            Feed(viewModelScope, every) { force ->
                val (items, done) = when (filter) {
                    NewsFilter.Latest -> desk.latest(pages, force)
                    is NewsFilter.Club -> desk.club(filter.id, pages, force)
                    NewsFilter.Video -> desk.videos(pages, force)
                }
                NewsPage(items, pages, done)
            }.also { it.prime(); it.start() }
        }
    }

    /** The video strip on Latest: the newest PL videos (fantasy and promotions dropped). */
    val videos: Feed<List<Story>> = Feed(viewModelScope, { Duration.ofMinutes(10) }) { force -> desk.videos(1, force).first.take(10) }

    /** Season matches by id, for the ScoreBug chip of match-referenced items (also teaches Clubs every abbr). */
    val matches: Feed<Map<String, Match>> = Feed(viewModelScope) { force ->
        runCatching { app.league.teams() }
        app.league.schedule(force).associateBy { it.id }
    }

    /** "Your clubs": the newest items across the followed clubs' feeds, at most four. */
    fun yourClubs(followed: Set<String>): Feed<List<Story>> = synchronized(clubBlocks) {
        val key = followed.sorted().joinToString(",")
        clubBlocks.getOrPut(key) {
            Feed(viewModelScope, { Duration.ofMinutes(10) }) { force ->
                coroutineScope {
                    val feeds = followed.map { id -> async { runCatching { desk.club(id, 1, force).first }.getOrDefault(emptyList()) } }.awaitAll()
                    NewsRules.yourClubs(feeds, AppClock.now())
                }
            }.also { it.prime(); it.start() }
        }
    }

    override val feeds: List<Feed<*>>
        get() = listOf(videos, matches) + synchronized(lists) { lists.values.toList() } + synchronized(clubBlocks) { clubBlocks.values.toList() }
}
