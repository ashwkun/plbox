package com.plbox.app.ui.stats

import androidx.lifecycle.viewModelScope
import com.plbox.app.PlboxApp
import com.plbox.app.data.MonthAwards
import com.plbox.app.data.PlayerBoard
import com.plbox.app.data.monthAwards
import com.plbox.app.data.playerBoard
import com.plbox.app.data.clubLeaders
import com.plbox.app.data.teams
import com.plbox.app.model.ClubLeader
import com.plbox.app.model.Leader
import com.plbox.app.ui.Feed
import com.plbox.app.ui.FeedViewModel

/**
 * Stats tab data (design.md 3.4): STANDINGS.matchweek for the subtitle, AWARDS by month, CLUB_LB once, and one
 * PLAYER_LB feed per board and limit, created when first shown (and for the chips either side, so a chip tap
 * usually lands on loaded data). Nothing polls: PLAYER_LB doesn't update during matches (content.md 5.5).
 */
class StatsViewModel(private val app: PlboxApp) : FeedViewModel() {

    val matchweek = Feed(viewModelScope) { force -> app.league.table(force).matchweek }
    val awards: Feed<List<MonthAwards>> = Feed(viewModelScope) { force -> app.league.monthAwards(force) }
    val clubs: Feed<List<ClubLeader>> = Feed(viewModelScope) { force -> app.league.clubLeaders(force) }

    private val boards = LinkedHashMap<Pair<PlayerBoard, Int>, Feed<List<Leader>>>()

    /** The feed for [board] at [limit] rows (25, or 50 after "Show top 50"), loading it if new. */
    fun board(board: PlayerBoard, limit: Int): Feed<List<Leader>> = synchronized(boards) {
        boards.getOrPut(board to limit) {
            Feed(viewModelScope) { force ->
                // TEAMS first: it teaches Clubs every abbr, so rows get the right palettes and crests.
                runCatching { app.league.teams() }
                app.league.playerBoard(board, limit, force)
            }.also { it.prime() }
        }
    }

    /** Loads the boards next to [board] in chip order, so the next tap is instant. */
    fun warmNeighbours(board: PlayerBoard) {
        val all = PlayerBoard.entries
        val i = all.indexOf(board)
        listOfNotNull(all.getOrNull(i - 1), all.getOrNull(i + 1)).forEach { board(it, LIMIT) }
    }

    override val feeds: List<Feed<*>>
        get() = listOf(matchweek, awards, clubs) + synchronized(boards) { boards.values.toList() }

    companion object {
        const val LIMIT = 25
        const val MORE = 50
    }
}
