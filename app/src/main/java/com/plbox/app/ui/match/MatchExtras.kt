package com.plbox.app.ui.match

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.plbox.app.PlboxApp
import com.plbox.app.data.ext.MatchEnrich
import com.plbox.app.data.ext.MatchExtras
import com.plbox.app.model.MatchDetail
import com.plbox.app.ui.Feed
import com.plbox.app.ui.FeedViewModel
import com.plbox.app.ui.Load
import com.plbox.app.ui.feedViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import java.time.Duration

/**
 * The match's optional enrichments (E1 ratings, E2 UK TV, E3 shot map) for every tab and the header. Absent
 * ([MatchExtras.None]) until they load or when their sources fail: nothing else on the page moves.
 */
internal val LocalMatchExtras = compositionLocalOf { MatchExtras.None }

/** True while the enrichments' first load is in flight (a block may hold a final-size skeleton meanwhile). */
internal val LocalMatchExtrasLoading = compositionLocalOf { false }

/** Polls the enrichments: every 60 s while live, every 10 min before kick-off, once after full time. */
internal class MatchExtrasViewModel(
    private val app: PlboxApp,
    private val detail: StateFlow<Load<MatchDetail>>,
) : FeedViewModel() {
    data class Loaded(val extras: MatchExtras, val every: Duration?)

    private val feed = Feed(viewModelScope, every = { l: Loaded -> l.every }) { force ->
        val d = detail.first { it.value != null || it.failed }.value ?: throw IllegalStateException("No match")
        val m = d.match
        val extras = MatchEnrich.load(app.http, m, d.homeLineup, d.awayLineup, force)
        val every = when {
            m.isLive -> Duration.ofSeconds(60)
            m.isUpcoming -> Duration.ofMinutes(10)
            else -> null
        }
        Loaded(extras, every)
    }
    override val feeds = listOf(feed)

    @Composable
    fun load(): Pair<MatchExtras, Boolean> {
        val s by feed.state.collectAsStateWithLifecycle()
        return (s.value?.extras ?: MatchExtras.None) to (s.value == null && s.loading)
    }
}

/** Loads [matchId]'s enrichments and provides them to [content] as [LocalMatchExtras]. */
@Composable
internal fun ProvideMatchExtras(app: PlboxApp, matchId: String, detail: StateFlow<Load<MatchDetail>>, content: @Composable () -> Unit) {
    val vm = feedViewModel(key = "extras:$matchId") { MatchExtrasViewModel(app, detail) }
    val (extras, loading) = vm.load()
    CompositionLocalProvider(LocalMatchExtras provides extras, LocalMatchExtrasLoading provides loading, content = content)
}
