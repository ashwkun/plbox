package com.plbox.app.ui.nav

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.plbox.app.data.Settings

/**
 * Every navigation a screen or component can ask for. Read it with `LocalNavigator.current`; the
 * shell implements it on the NavController (single-top by id, per-tab stacks, back rules 2.5).
 * Outside the shell (tests, gallery) it is [NoopNavigator].
 */
interface AppNavigator {
    /** Match centre; [section] is `live`, `summary`, `stats`, `lineups`, `commentary` or `preview`. */
    fun openMatch(id: String, section: String? = null)
    /** Club page; [section] is `overview`, `matches`, `squad` or `news`. */
    fun openClub(id: String, section: String? = null)
    fun openPlayer(id: String)
    fun openAlerts()
    fun openSearch()
    /** Table tab, optionally in the time machine after matchweek [after]. */
    fun openTable(after: Int? = null)
    /** Matches tab, optionally on matchweek [mw]. */
    fun openMatches(mw: Int? = null)
    /** Stats tab, optionally on a board (`goals`, `assists`, `clean_sheets`, `yellow_cards`, `red_cards`, or `clubs:<key>`). */
    fun openStats(board: String? = null)
    fun openTab(tab: Tab)
    fun back()
}

object NoopNavigator : AppNavigator {
    override fun openMatch(id: String, section: String?) = Unit
    override fun openClub(id: String, section: String?) = Unit
    override fun openPlayer(id: String) = Unit
    override fun openAlerts() = Unit
    override fun openSearch() = Unit
    override fun openTable(after: Int?) = Unit
    override fun openMatches(mw: Int?) = Unit
    override fun openStats(board: String?) = Unit
    override fun openTab(tab: Tab) = Unit
    override fun back() = Unit
}

val LocalNavigator = staticCompositionLocalOf<AppNavigator> { NoopNavigator }

/** App-wide actions that are not navigation (they may prompt for permission or reschedule alarms). */
@Immutable
interface AppActions {
    /** Bell or un-bell a match (alerts for that match only). */
    fun toggleBell(matchId: String)
    /** Follow or unfollow a club. */
    fun toggleFollow(clubId: String)
}

object NoopActions : AppActions {
    override fun toggleBell(matchId: String) = Unit
    override fun toggleFollow(clubId: String) = Unit
}

val LocalAppActions = staticCompositionLocalOf<AppActions> { NoopActions }

/** The user's settings (followed clubs, belled matches, alert switches), provided by the shell. */
val LocalSettings = staticCompositionLocalOf { Settings() }
