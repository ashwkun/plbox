package com.plbox.app.ui.nav

import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import kotlinx.serialization.Serializable

/*
 * Type-safe routes (design.md 2.4). Tab roots carry their optional arguments; detail routes carry ids.
 * `section` arguments name a detail section (`DetailSection.key`): match `live|summary|stats|lineups|commentary|preview`,
 * club `overview|matches|squad|news`.
 */

/** `today` */
@Serializable data object TodayRoute

/** `matches/{mw?}`: the Matches tab, optionally on matchweek [mw]. */
@Serializable data class MatchesRoute(val mw: Int? = null)

/** `table?after={mw}`: the Table tab, optionally in the time machine after matchweek [after]. */
@Serializable data class TableRoute(val after: Int? = null)

/** `stats/{board?}`: the Stats tab, optionally on [board]. */
@Serializable data class StatsRoute(val board: String? = null)

/** `news` */
@Serializable data object NewsRoute

/** `alerts` (pushed; no longer a tab). */
@Serializable data object AlertsRoute

/** `search` (pushed). */
@Serializable data object SearchRoute

/** `match/{id}?section=` */
@Serializable data class MatchRoute(val id: String, val section: String? = null)

/** `club/{teamId}?section=` */
@Serializable data class ClubRoute(val teamId: String, val section: String? = null)

/** `player/{playerId}` */
@Serializable data class PlayerRoute(val playerId: String)

/** Debug builds: the component gallery. */
@Serializable data object GalleryRoute

/** The tab a destination is the root of, or null for pushed routes. */
fun NavDestination?.tab(): Tab? = when {
    this == null -> null
    hasRoute<TodayRoute>() -> Tab.Today
    hasRoute<MatchesRoute>() -> Tab.Matches
    hasRoute<TableRoute>() -> Tab.Table
    hasRoute<StatsRoute>() -> Tab.Stats
    hasRoute<NewsRoute>() -> Tab.News
    else -> null
}

/** The root route of [tab] with no arguments. */
fun Tab.route(): Any = when (this) {
    Tab.Today -> TodayRoute
    Tab.Matches -> MatchesRoute()
    Tab.Table -> TableRoute()
    Tab.Stats -> StatsRoute()
    Tab.News -> NewsRoute
}
