package com.plbox.app.live

import android.content.Context
import com.plbox.app.app
import com.plbox.app.data.Settings
import com.plbox.app.data.clubForm
import com.plbox.app.model.EventKind
import com.plbox.app.model.Match
import com.plbox.app.model.MatchEvent

/**
 * "Send a test goal" (design.md 3.10): replays the main club's most recent real goal (CLUB_FORM → EVENTS) as a
 * goal notification with subText "Test". Nothing is invented: without a real goal, nothing is sent.
 */
object TestAlert {
    const val TAG = "test"

    /** What "Send a test goal" did, for the Alerts screen's result line. */
    sealed interface Outcome {
        data class Sent(val spec: AlertSpec) : Outcome
        /** No goal by the main club in its last six finished matches. */
        data object NoGoal : Outcome
        /** No main club, or CLUB_FORM / EVENTS could not be loaded. */
        data object Failed : Outcome
    }

    /** Posts the replayed goal; see [Outcome]. [hold] is kept for the debug hook's signature. */
    @Suppress("UNUSED_PARAMETER")
    suspend fun send(context: Context, settings: Settings, hold: Long = 0): Outcome {
        val league = context.app.league
        val main = settings.main ?: return Outcome.Failed
        val form = runCatching { league.clubForm(main) }.getOrNull() ?: return Outcome.Failed
        val recent = form.filter { it.isFinished }.take(6)
        var reached = false
        for (m in recent) {
            val events = runCatching { league.events(m) }.getOrNull() ?: continue
            reached = true
            val goal = events.lastOrNull { it.isGoal && it.clubId == main } ?: continue
            val spec = spec(m, events, goal)
            MatchNotifier(context).apply(listOf(AlertOp.Post(spec)))
            return Outcome.Sent(spec)
        }
        return if (reached || recent.isEmpty()) Outcome.NoGoal else Outcome.Failed
    }

    /** The goal alert as it read at the time, marked "Test". */
    fun spec(m: Match, events: List<MatchEvent>, goal: MatchEvent): AlertSpec {
        val upTo = events.filter { it.isGoal }.let { gs -> gs.take(gs.indexOf(goal) + 1) }
        val home = upTo.count { it.clubId == m.home.club.id }
        val away = upTo.count { it.clubId == m.away.club.id }
        val isHome = goal.clubId == m.home.club.id
        val after = if (isHome) home to away else away to home
        val before = after.first - 1 to after.second
        val club = if (isHome) m.home.club else m.away.club
        val phrase = AlertCopy.phrase(AlertCopy.name(club), before, after, AlertCopy.isLate(goal.half, goal.minute))
        return AlertSpec(
            tag = TAG, channel = Channels.GOALS, title = AlertCopy.scoreLine(m, home, away),
            text = AlertCopy.goalText(phrase, goal.kind, goal.player, AlertCopy.minute(goal), goal.other),
            subText = "Test", matchId = m.id, link = "plbox://match/${m.id}?section=summary",
            icon = LargeIcon(club.id, goal.playerId.takeIf { goal.kind != EventKind.OwnGoal }), colourClub = club.id, group = null,
        )
    }
}
