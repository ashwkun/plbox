package com.plbox.app.ui.news

import androidx.lifecycle.viewModelScope
import com.plbox.app.PlboxApp
import com.plbox.app.data.NewsDesk
import com.plbox.app.model.Match
import com.plbox.app.model.PlayerRef
import com.plbox.app.model.Story
import com.plbox.app.model.StoryBlock
import com.plbox.app.ui.Feed
import com.plbox.app.ui.FeedViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** What the reader shows: the story, its body as blocks, and the "In this story" matches and players. */
data class StoryPage(val story: Story, val blocks: List<StoryBlock>, val matches: List<Match>, val players: List<PlayerRef>)

/**
 * One story in the sheet: the item (from the list it was tapped in, else `text/EN/{id}` or `video/EN/{id}`), its body
 * parsed with every embed resolved, the referenced matches (when the story is about at most four) and players
 * (names from the squads of its clubs).
 */
class StoryViewModel(private val app: PlboxApp, private val id: Long, private val video: Boolean, private val preview: Story?) : FeedViewModel() {

    val page: Feed<StoryPage> = Feed(viewModelScope) { force ->
        val desk = NewsDesk.of(app.league, app.http)
        val story = preview?.takeIf { it.hasBody || it.kind != com.plbox.app.model.StoryKind.Article } ?: desk.story(id, video)
        coroutineScope {
            val blocks = async { if (story.hasBody) desk.read(story) else emptyList() }
            val matches = async {
                if (story.matchIds.size !in 1..4) emptyList()
                else {
                    val all = runCatching { app.league.schedule() }.getOrDefault(emptyList()).associateBy { it.id }
                    story.matchIds.mapNotNull { m -> all[m] ?: runCatching { app.league.match(m) }.getOrNull() }
                }
            }
            val players = async {
                val ids = story.playerIds.take(8)
                if (ids.isEmpty()) emptyList()
                else runCatching { app.league.names.resolve(ids, clubIds = story.clubIds.take(4)) }.getOrDefault(emptyMap()).let { m -> ids.mapNotNull(m::get) }
            }
            val ms = matches.await()
            // A match report or highlights item takes its match's title and date (A7).
            val shown = com.plbox.app.data.NewsPresent.story(story, com.plbox.app.data.NewsPresent.matchOf(story.matchIds) { id -> ms.firstOrNull { it.id == id } })
            StoryPage(shown, blocks.await(), ms, players.await())
        }
    }

    override val feeds: List<Feed<*>> = listOf(page)
}
