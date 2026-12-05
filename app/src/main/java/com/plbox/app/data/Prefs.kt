package com.plbox.app.data

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.plbox.app.model.Clubs

private val Context.store: DataStore<Preferences> by preferencesDataStore(
    name = "plbox",
    produceMigrations = { listOf(EspnToPlIds) },
)

/** plbox 0.1 stored ESPN ids. Map followed clubs to PL ids; ESPN match bells can't carry over. */
private object EspnToPlIds : DataMigration<Preferences> {
    private val version = intPreferencesKey("ids_version")
    private val followed = stringSetPreferencesKey("followed")
    private val belled = stringSetPreferencesKey("belled")

    override suspend fun shouldMigrate(currentData: Preferences) = (currentData[version] ?: 1) < 2

    override suspend fun migrate(currentData: Preferences): Preferences = currentData.toMutablePreferences().apply {
        this[followed] = this[followed].orEmpty().map { Clubs.fromEspn[it] ?: it }.toSet()
        this[belled] = emptySet()
        this[version] = 2
    }

    override suspend fun cleanUp() = Unit
}

/**
 * The Alerts rows (content.md 6.1, Appendix C #10): each one independent switch, on by default. Which matches a
 * row reaches (main club, other followed clubs, belled matches) is decided by `live.AlertEngine.allowed`.
 * [Lineups] keeps its 0.1 key but is on by default now: the line-ups alert replaces the removed reminder.
 */
enum class Alert(val key: String, val title: String, val subtitle: String, val default: Boolean = true) {
    Goals("alert_goals", "Goals", "Scorer, assist and the new score; a goal ruled out"),
    Cards("alert_cards", "Red cards", "Sendings-off only"),
    // Off by default: the goal alert already says how a penalty ended.
    Penalties("alert_penalties", "Penalties", "Awarded, saved, missed or overturned", default = false),
    Lineups("alert_lineups_v2", "Line-ups", "About an hour before kick-off, with the changes"),
    Kickoff("alert_kickoff", "Kick-off", "When the match starts"),
    Results("alert_results", "Half-time and full-time", "Score at the break, and the result with scorers"),
    Fixtures("alert_fixtures", "Fixture changes", "Kick-off moved, postponed, abandoned"),
    TeamNews("alert_team_news", "Team news", "Injury news for your main club; bans for all your clubs", default = false),
    Highlights("alert_highlights", "Highlights", "When the match video is up", default = false),
    Awards("alert_awards", "Awards", "Player and Manager of the Month", default = false),
}

/** The app theme the user picked in Alerts and settings. */
enum class ThemePref(val key: String, val label: String) {
    System("system", "System"),
    Light("light", "Light"),
    Dark("dark", "Dark");

    /** Dark or not, given the system's setting. */
    fun dark(system: Boolean): Boolean = when (this) {
        System -> system
        Light -> false
        Dark -> true
    }

    companion object {
        fun of(key: String?): ThemePref = entries.firstOrNull { it.key == key } ?: System
    }
}

data class Settings(
    val followed: Set<String> = emptySet(),
    /** Matches alerted on their own (not through a followed club). */
    val belled: Set<String> = emptySet(),
    /** Matches of followed clubs the user silenced with the bell. */
    val muted: Set<String> = emptySet(),
    val alerts: Map<Alert, Boolean> = Alert.entries.associateWith { it.default },
    val liveUpdates: Boolean = true,
    val onboarded: Boolean = false,
    /** The main club as picked ("Main" in Alerts); read [main] instead, which falls back. */
    val mainClub: String? = null,
    /** Followed clubs in the order they were followed (the set itself has none). */
    val followOrder: List<String> = emptyList(),
    val theme: ThemePref = ThemePref.System,
) {
    fun alert(a: Alert) = alerts[a] ?: a.default

    /**
     * The main club (content.md 2.4: its card leads Today): the one picked, while it is still followed, else the
     * club followed first, so following another club never moves "Main". The lowest id is only the last resort, for
     * follows made before the order was kept.
     */
    val main: String? get() = mainClub?.takeIf { it in followed }
        ?: followOrder.firstOrNull { it in followed }
        ?: followed.minByOrNull { it.toIntOrNull() ?: Int.MAX_VALUE }

    /**
     * Does this match get alerts? A followed club's matches do unless muted; any other match only when belled.
     * The bell on every match surface shows exactly this.
     */
    fun watches(matchId: String, homeId: String, awayId: String) =
        matchId !in muted && (matchId in belled || homeId in followed || awayId in followed)

    /** [watches] for a match. */
    fun alertsOn(m: com.plbox.app.model.Match) = watches(m.id, m.home.club.id, m.away.club.id)

    /** Whether [m] involves a followed club (its bell then mutes rather than adds). */
    fun followsEither(m: com.plbox.app.model.Match) = m.home.club.id in followed || m.away.club.id in followed
}

class Prefs(private val context: Context) {
    private val followedKey = stringSetPreferencesKey("followed")
    private val belledKey = stringSetPreferencesKey("belled")
    private val mutedKey = stringSetPreferencesKey("muted")
    private val liveKey = booleanPreferencesKey("live_updates")
    private val onboardedKey = booleanPreferencesKey("onboarded")
    private val mainKey = stringPreferencesKey("main_club")
    private val themeKey = stringPreferencesKey("theme")
    private val orderKey = stringPreferencesKey("followed_order")

    val settings: Flow<Settings> = context.store.data.map { p ->
        Settings(
            followed = p[followedKey].orEmpty(),
            belled = p[belledKey].orEmpty(),
            muted = p[mutedKey].orEmpty(),
            alerts = Alert.entries.associateWith { p[booleanPreferencesKey(it.key)] ?: it.default },
            liveUpdates = p[liveKey] ?: true,
            onboarded = p[onboardedKey] ?: false,
            mainClub = p[mainKey],
            followOrder = p[orderKey].orEmpty().split(',').filter { it.isNotBlank() },
            theme = ThemePref.of(p[themeKey]),
        )
    }

    suspend fun current(): Settings = settings.first()

    suspend fun toggleFollow(clubId: String) = context.store.edit { p ->
        if (clubId in p[followedKey].orEmpty()) unfollowIn(p, clubId) else followIn(p, clubId)
    }

    suspend fun follow(clubId: String) = context.store.edit { p -> if (clubId !in p[followedKey].orEmpty()) followIn(p, clubId) }

    /**
     * Follow [clubId], keeping "Main" where it is: before the set changes, the current main (picked, else the
     * one shown by the old fallback) is written down, so a new follow can never take it; the first club ever
     * followed becomes main.
     */
    private fun followIn(p: androidx.datastore.preferences.core.MutablePreferences, clubId: String) {
        val followed = p[followedKey].orEmpty()
        val order = p[orderKey].orEmpty().split(',').filter { it.isNotBlank() && it in followed }
        val current = p[mainKey]?.takeIf { it in followed } ?: order.firstOrNull() ?: followed.minByOrNull { it.toIntOrNull() ?: Int.MAX_VALUE }
        p[mainKey] = current ?: clubId
        p[followedKey] = followed + clubId
        p[orderKey] = (order + followed.filter { it !in order }.sortedBy { it.toIntOrNull() ?: Int.MAX_VALUE } + clubId).distinct().joinToString(",")
    }

    /** Unfollow [clubId]; if it was main, the club followed earliest of the rest takes over. */
    private fun unfollowIn(p: androidx.datastore.preferences.core.MutablePreferences, clubId: String) {
        val followed = p[followedKey].orEmpty() - clubId
        val order = p[orderKey].orEmpty().split(',').filter { it.isNotBlank() && it in followed }
        p[followedKey] = followed
        p[orderKey] = order.joinToString(",")
        if (p[mainKey] == clubId || p[mainKey] !in followed) {
            val next = order.firstOrNull() ?: followed.minByOrNull { it.toIntOrNull() ?: Int.MAX_VALUE }
            if (next != null) p[mainKey] = next else p.remove(mainKey)
        }
    }

    suspend fun toggleBell(matchId: String) = context.store.edit { it.toggle(belledKey, matchId) }

    /**
     * Turn alerts for one match on or off, whatever the reason it alerts: a followed club's match is muted or
     * un-muted; any other match is belled or un-belled.
     */
    suspend fun setMatchAlerts(matchId: String, homeId: String, awayId: String, on: Boolean) = context.store.edit { p ->
        val followed = p[followedKey].orEmpty()
        val viaClub = homeId in followed || awayId in followed
        p[mutedKey] = if (on || !viaClub) p[mutedKey].orEmpty() - matchId else p[mutedKey].orEmpty() + matchId
        p[belledKey] = if (on && !viaClub) p[belledKey].orEmpty() + matchId else p[belledKey].orEmpty() - matchId
    }

    /** Pick the main club (following it if needed). */
    suspend fun setMainClub(clubId: String) = context.store.edit { p ->
        if (clubId !in p[followedKey].orEmpty()) followIn(p, clubId)
        p[mainKey] = clubId
    }

    suspend fun setTheme(theme: ThemePref) = context.store.edit { it[themeKey] = theme.key }

    suspend fun setAlert(alert: Alert, on: Boolean) = context.store.edit { it[booleanPreferencesKey(alert.key)] = on }

    suspend fun setLiveUpdates(on: Boolean) = context.store.edit { it[liveKey] = on }

    suspend fun setOnboarded() = context.store.edit { it[onboardedKey] = true }

    /** Drop bells for matches that are long over, so the set doesn't grow forever. */
    suspend fun pruneBells(keep: Set<String>) = context.store.edit { p ->
        p[belledKey] = p[belledKey].orEmpty().filterTo(mutableSetOf()) { it in keep }
        p[mutedKey] = p[mutedKey].orEmpty().filterTo(mutableSetOf()) { it in keep }
    }

    // Seen event keys per match, so alerts fire once even across process death.
    private fun seenKey(matchId: String) = stringSetPreferencesKey("seen_$matchId")

    suspend fun seen(matchId: String): Set<String> = context.store.data.first()[seenKey(matchId)].orEmpty()

    suspend fun markSeen(matchId: String, keys: Collection<String>) = context.store.edit { p ->
        p[seenKey(matchId)] = p[seenKey(matchId)].orEmpty() + keys
    }

    suspend fun clearSeen(except: Set<String>) = context.store.edit { p ->
        p.asMap().keys.filter { it.name.startsWith("seen_") && it.name.removePrefix("seen_") !in except }
            .forEach { p.remove(stringSetPreferencesKey(it.name)) }
    }

    private fun MutablePreferences.toggle(key: Preferences.Key<Set<String>>, value: String) {
        val current = this[key].orEmpty()
        this[key] = if (value in current) current - value else current + value
    }
}
