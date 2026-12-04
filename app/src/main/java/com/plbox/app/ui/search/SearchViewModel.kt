package com.plbox.app.ui.search

import androidx.lifecycle.viewModelScope
import com.plbox.app.PlboxApp
import com.plbox.app.data.RecentSearch
import com.plbox.app.data.RecentSearches
import com.plbox.app.data.SearchIndex
import com.plbox.app.data.SearchResults
import com.plbox.app.data.searchIndex
import com.plbox.app.data.teams
import com.plbox.app.model.Club
import com.plbox.app.ui.Feed
import com.plbox.app.ui.FeedViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Search (design.md 3.5): TEAMS for the crest grid (fast), the full index (TEAMS + SQUAD × 20, cached a day) for
 * results, and recent searches. Results are filtered off the main thread on every keystroke.
 */
class SearchViewModel(app: PlboxApp, initialQuery: String = "") : FeedViewModel() {

    val clubs: Feed<List<Club>> = Feed(viewModelScope) { force -> app.league.teams(force).sortedBy { it.name } }
    val index: Feed<SearchIndex> = Feed(viewModelScope) { force ->
        // FPL minutes rank players within a tier (A26); without FPL the index still works, alphabetically.
        coroutineScope {
            val minutes = async { runCatching { com.plbox.app.data.Fpl.get(app.http).boot(force)?.players?.mapValues { it.value.minutes } }.getOrNull() }
            val idx = app.league.searchIndex(force)
            minutes.await()?.let(idx::withMinutes) ?: idx
        }
    }

    private val store = RecentSearches(app)
    private val _recent = MutableStateFlow(store.read())
    val recent: StateFlow<List<RecentSearch>> = _recent

    val query = MutableStateFlow(initialQuery)

    /** Results for the current query; null while the query is blank or the index is still loading. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val results: StateFlow<SearchResults?> = combine(query.map { it.trim() }.distinctUntilChanged(), index.state.map { it.value }.distinctUntilChanged()) { q, idx ->
        if (q.isEmpty() || idx == null) null else idx.query(q)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun opened(entry: RecentSearch) {
        _recent.value = store.add(entry)
    }

    fun clearRecent() {
        store.clear()
        _recent.value = emptyList()
    }

    override val feeds: List<Feed<*>> = listOf(clubs, index)
}
