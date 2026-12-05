package com.plbox.app.ui.nav

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.plbox.app.data.Settings
import com.plbox.app.data.ThemePref
import com.plbox.app.model.Match

/**
 * What the tapped element already knows about a player, so the Player header can draw on its first frame:
 * [clubId] (colour), [shirt], [name] (display name).
 */
@Immutable
data class PlayerHint(val clubId: String? = null, val shirt: Int? = null, val name: String? = null)

/**
 * Every navigation a screen or component can ask for. Read it with `LocalNavigator.current`; the
 * shell implements it on the NavController (single-top by id, per-tab stacks, back rules 2.5).
 * Outside the shell (tests, gallery) it is [NoopNavigator].
 *
 * `from` names the element that was tapped ("today", "matches", "table", …, see `SharedKeys`). Pass it only
 * from an element that carries shared-element keys built with the same `from`; the destination header then
 * builds its keys from the route, so exactly that element flies. Null means no shared transition.
 */
interface AppNavigator {
    /** Match centre; [section] is `live`, `summary`, `stats`, `lineups`, `commentary` or `preview`. */
    fun openMatch(id: String, section: String? = null, from: String? = null)
    /** Club page; [section] is `overview`, `matches`, `squad` or `news`. */
    fun openClub(id: String, section: String? = null, from: String? = null)
    fun openPlayer(id: String, from: String? = null, hint: PlayerHint? = null)
    fun openAlerts()
    fun openSearch()
    /** Table tab, optionally in the time machine after matchweek [after]. */
    fun openTable(after: Int? = null)
    /** Matches tab, optionally on matchweek [mw]. */
    fun openMatches(mw: Int? = null)
    /** Stats tab, optionally on a board (`goals`, `assists`, `clean_sheets`, `yellow_cards`, `red_cards`, or `clubs:<key>`). */
    fun openStats(board: String? = null)
    /** News, pushed over the current tab (it is not a tab of its own). */
    fun openNews()
    fun openTab(tab: Tab)
    fun back()
}

object NoopNavigator : AppNavigator {
    override fun openMatch(id: String, section: String?, from: String?) = Unit
    override fun openClub(id: String, section: String?, from: String?) = Unit
    override fun openPlayer(id: String, from: String?, hint: PlayerHint?) = Unit
    override fun openAlerts() = Unit
    override fun openSearch() = Unit
    override fun openTable(after: Int?) = Unit
    override fun openMatches(mw: Int?) = Unit
    override fun openStats(board: String?) = Unit
    override fun openNews() = Unit
    override fun openTab(tab: Tab) = Unit
    override fun back() = Unit
}

val LocalNavigator = staticCompositionLocalOf<AppNavigator> { NoopNavigator }

/** App-wide actions that are not navigation (they may prompt for permission or reschedule alarms). */
@Immutable
interface AppActions {
    /**
     * Alerts for one match on or off (every bell, every long-press menu). A followed club's match is muted or
     * un-muted; any other match is belled or un-belled. Read the state with `Settings.alertsOn(match)`.
     */
    fun setMatchAlerts(match: Match, on: Boolean)
    /** Follow or unfollow a club. */
    fun toggleFollow(clubId: String)
    /** Make [clubId] the main club (following it if needed). */
    fun setMainClub(clubId: String)
    fun setTheme(theme: ThemePref)
}

object NoopActions : AppActions {
    override fun setMatchAlerts(match: Match, on: Boolean) = Unit
    override fun toggleFollow(clubId: String) = Unit
    override fun setMainClub(clubId: String) = Unit
    override fun setTheme(theme: ThemePref) = Unit
}

val LocalAppActions = staticCompositionLocalOf<AppActions> { NoopActions }

/**
 * The user's settings (followed and main club, bells and mutes, alert switches, theme), provided by the shell.
 * Dynamic, so a toggle recomposes only the readers.
 */
val LocalSettings = compositionLocalOf { Settings() }
