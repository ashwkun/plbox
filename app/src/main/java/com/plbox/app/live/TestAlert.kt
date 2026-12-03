package com.plbox.app.live

import android.content.Context
import com.plbox.app.data.Settings
import com.plbox.app.model.Clubs
import com.plbox.app.model.EventKind
import com.plbox.app.model.Half
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent
import com.plbox.app.model.MatchState
import com.plbox.app.model.PersonName
import com.plbox.app.model.Side
import kotlinx.coroutines.delay
import java.time.Instant

/** A made-up goal and live score, so you can see what alerts look like. */
object TestAlert {
    suspend fun send(context: Context, settings: Settings, hold: Long = 20_000) {
        val clubs = Clubs.current
        val followed = settings.followed.map { Clubs.fromEspn[it] ?: it }
        val home = clubs.firstOrNull { it.id in followed } ?: clubs[0]
        val away = clubs.first { it.id != home.id }
        val scorer = PersonName("Test", "Player", "Test Player")
        val goal = MatchEvent(
            "test:g2", EventKind.Goal, Half.Second, 83, home.id, "0", "1",
            player = scorer, other = PersonName("Another", "Player", "Another Player"),
        )
        val events = listOf(
            MatchEvent("test:a1", EventKind.Goal, Half.First, 34, away.id, "2", null),
            goal.copy(key = "test:g1", minute = 61),
            goal,
        )
        val match = Match(
            id = "test", matchweek = 0, kickoff = com.plbox.app.model.AppClock.now().minusSeconds(98 * 60L), tbc = false,
            state = MatchState.Live, clockMinutes = 83,
            home = Side(home, 2, 0, 0), away = Side(away, 1, 1, 0),
            venue = null, attendance = null, half = Half.Second,
        )
        val notifier = MatchNotifier(context)
        notifier.goal(match, goal, events)
        notifier.postLive(notifier.live(match, events, emptyList(), settings.liveUpdates, muted = true))
        try {
            delay(hold)
        } finally {
            notifier.cancelLive()
        }
    }
}
