package com.plbox.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.store: DataStore<Preferences> by preferencesDataStore(name = "plbox")

enum class Alert(val key: String, val title: String, val subtitle: String, val default: Boolean) {
    Goals("alert_goals", "Goals", "Scorer, assist and the new score", true),
    Cards("alert_cards", "Red cards", "Sendings-off only", true),
    Kickoff("alert_kickoff", "Kick-off", "When the match starts", true),
    Results("alert_results", "Half-time and full-time", "Score at the break and the result", true),
    Lineups("alert_lineups", "Line-ups", "About an hour before kick-off", false),
    Reminder("alert_reminder", "Reminder", "15 minutes before kick-off", false),
}

data class Settings(
    val followed: Set<String> = emptySet(),
    val belled: Set<String> = emptySet(),
    val alerts: Map<Alert, Boolean> = Alert.entries.associateWith { it.default },
    val liveUpdates: Boolean = true,
    val onboarded: Boolean = false,
) {
    fun alert(a: Alert) = alerts[a] ?: a.default

    /** Does this match get alerts? Followed clubs' matches always do; others only when belled. */
    fun watches(matchId: String, homeId: String, awayId: String) =
        matchId in belled || homeId in followed || awayId in followed
}

class Prefs(private val context: Context) {
    private val followedKey = stringSetPreferencesKey("followed")
    private val belledKey = stringSetPreferencesKey("belled")
    private val liveKey = booleanPreferencesKey("live_updates")
    private val onboardedKey = booleanPreferencesKey("onboarded")

    val settings: Flow<Settings> = context.store.data.map { p ->
        Settings(
            followed = p[followedKey].orEmpty(),
            belled = p[belledKey].orEmpty(),
            alerts = Alert.entries.associateWith { p[booleanPreferencesKey(it.key)] ?: it.default },
            liveUpdates = p[liveKey] ?: true,
            onboarded = p[onboardedKey] ?: false,
        )
    }

    suspend fun current(): Settings = settings.first()

    suspend fun toggleFollow(clubId: String) = context.store.edit { it.toggle(followedKey, clubId) }

    suspend fun toggleBell(matchId: String) = context.store.edit { it.toggle(belledKey, matchId) }

    suspend fun setAlert(alert: Alert, on: Boolean) = context.store.edit { it[booleanPreferencesKey(alert.key)] = on }

    suspend fun setLiveUpdates(on: Boolean) = context.store.edit { it[liveKey] = on }

    suspend fun setOnboarded() = context.store.edit { it[onboardedKey] = true }

    /** Drop bells for matches that are long over, so the set doesn't grow forever. */
    suspend fun pruneBells(keep: Set<String>) = context.store.edit { p ->
        p[belledKey] = p[belledKey].orEmpty().filterTo(mutableSetOf()) { it in keep }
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
