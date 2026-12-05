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

    /**
     * A notification of this match left the shade (swiped away or cleared by the user). A swiped Live Update stays
     * away until the next kick-off, goal, red card or half-time (never shortening an Unpin).
     */
    fun dismissed(matchId: String, tag: String) = update(matchId) { s ->
        if (tag.startsWith("live:")) s.copy(liveHiddenUntil = maxOf(s.liveHiddenUntil ?: Int.MIN_VALUE, s.liveMark))
        else s.copy(posted = s.posted - tag)
    }

    /** Unpin from the Live Update: away for the rest of the match, unless the match is opened in the app. */
    fun unpinned(matchId: String) = update(matchId) { it.copy(liveHiddenUntil = Int.MAX_VALUE) }

    /** The match was opened in the app: its Live Update may show again. True when it was hidden. */
    fun reveal(matchId: String): Boolean {
        val s = get(matchId)
        if (s.liveHiddenUntil == null) return false
        put(matchId, s.copy(liveHiddenUntil = null))
        return true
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
