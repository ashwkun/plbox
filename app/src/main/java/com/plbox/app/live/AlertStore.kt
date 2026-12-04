package com.plbox.app.live

import android.content.Context
import kotlinx.serialization.json.Json

/**
 * Per-match alert memory (content.md 6.5 "Keys"): posted tags, the goal counter and the rest of
 * [MatchAlertState], so a restart never re-alerts and never reuses a goal number. Small, so SharedPreferences.
 */
class AlertStore(context: Context) {
    private val sp = context.getSharedPreferences("match_alerts", Context.MODE_PRIVATE)

    fun get(matchId: String): MatchAlertState =
        sp.getString(matchId, null)?.let { runCatching { json.decodeFromString<MatchAlertState>(it) }.getOrNull() } ?: MatchAlertState()

    fun put(matchId: String, state: MatchAlertState) {
        sp.edit().putString(matchId, json.encodeToString(MatchAlertState.serializer(), state)).apply()
    }

    fun update(matchId: String, f: (MatchAlertState) -> MatchAlertState) = put(matchId, f(get(matchId)))

    /** A notification of this match left the shade (swiped away or cancelled by the user). */
    fun dismissed(matchId: String, tag: String) = update(matchId) { s ->
        if (tag.startsWith("live:")) s.copy(liveDismissed = true) else s.copy(posted = s.posted - tag)
    }

    /** Forget matches outside [keep], so the store doesn't grow. */
    fun retain(keep: Set<String>) {
        val edit = sp.edit()
        sp.all.keys.filter { it !in keep }.forEach(edit::remove)
        edit.apply()
    }

    companion object {
        /** Forget every match (a debug replay stepped back in time). */
        fun clear(context: Context) {
            context.getSharedPreferences("match_alerts", Context.MODE_PRIVATE).edit().clear().apply()
        }

        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    }
}
