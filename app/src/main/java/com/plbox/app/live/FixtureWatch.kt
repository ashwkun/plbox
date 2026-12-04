package com.plbox.app.live

import android.content.Context
import com.plbox.app.app
import com.plbox.app.data.Alert
import com.plbox.app.data.Settings
import com.plbox.app.ui.Format
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.Instant

/** Runs [FixtureAlerts] against the stored schedule marks and posts what changed (from [ScheduleWorker]). */
class FixtureWatch(private val context: Context) {
    private val sp = context.getSharedPreferences("fixture_marks", Context.MODE_PRIVATE)
    private val serializer = MapSerializer(String.serializer(), FixtureMark.serializer())

    suspend fun check(settings: Settings, now: Instant) {
        val app = context.app
        val notifier = MatchNotifier(context)
        val store = AlertStore(context)
        val season = app.league.schedule(force = true)
        val prev = sp.getString("marks", null)?.let { runCatching { Json.decodeFromString(serializer, it) }.getOrNull() }.orEmpty()
        val zone = Format.zone()
        val diff = FixtureAlerts.diff(
            prev, season,
            watched = { m -> settings.followsEither(m) || m.id in settings.belled },
            focus = { m -> settings.main?.takeIf { m.involves(it) } ?: listOf(m.home.club.id, m.away.club.id).firstOrNull { it in settings.followed } },
            now = now, zone = zone,
        )
        sp.edit().putString("marks", Json.encodeToString(serializer, diff.marks)).apply()
        if (settings.alert(Alert.Fixtures)) {
            for (spec in diff.specs) {
                val id = spec.matchId
                // The live service may already have posted this match's Postponed notification.
                if (id != null && spec.tag.startsWith("off:") && spec.title.startsWith("Postponed") && store.get(id).has("off")) continue
                notifier.apply(listOf(AlertOp.Post(spec)))
                if (id != null && spec.tag.startsWith("off:")) store.update(id) { it.copy(flags = it.flags + "off", posted = it.posted + spec.tag) }
            }
        }
        if (settings.alert(Alert.Awards) && settings.followed.isNotEmpty()) {
            val awards = runCatching { app.league.awards() }.getOrNull() ?: return
            val seen = sp.getStringSet("awards", emptySet()).orEmpty()
            val (specs, keys) = FixtureAlerts.awards(awards, seen, settings.followed)
            sp.edit().putStringSet("awards", keys).apply()
            notifier.apply(specs.map { AlertOp.Post(it) })
        }
    }
}
