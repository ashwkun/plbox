package com.plbox.app.live

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.time.Instant

/** Exact alarms (start polling, kick-off reminder) and the "mute" notification action. */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_START -> LiveMatchService.start(context)
            ACTION_REMINDER -> {
                val id = intent.getStringExtra(EXTRA_ID) ?: return
                val title = intent.getStringExtra(EXTRA_TITLE) ?: return
                val kickoff = Instant.ofEpochMilli(intent.getLongExtra(EXTRA_KICKOFF, 0))
                MatchNotifier(context).reminder(id, title, kickoff)
            }
            ACTION_MUTE -> {
                val id = intent.data?.lastPathSegment ?: return
                Muted.add(context, id)
                LiveMatchService.start(context)
            }
        }
    }

    companion object {
        const val ACTION_START = "com.plbox.app.START_LIVE"
        const val ACTION_REMINDER = "com.plbox.app.REMINDER"
        const val ACTION_MUTE = "com.plbox.app.MUTE"
        const val EXTRA_ID = "id"
        const val EXTRA_TITLE = "title"
        const val EXTRA_KICKOFF = "kickoff"

        fun intent(context: Context, action: String, matchId: String): Intent =
            Intent(context, AlarmReceiver::class.java)
                .setAction(action)
                .setData(Uri.parse("plbox://alarm/${action.substringAfterLast('.')}/$matchId"))

        fun mute(context: Context, matchId: String): PendingIntent = PendingIntent.getBroadcast(
            context, 0, intent(context, ACTION_MUTE, matchId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

/** Matches muted from the notification. Small, so plain SharedPreferences. */
object Muted {
    private fun sp(context: Context) = context.getSharedPreferences("muted", Context.MODE_PRIVATE)
    fun get(context: Context): Set<String> = sp(context).getStringSet("ids", emptySet()).orEmpty()
    fun add(context: Context, id: String) = sp(context).edit().putStringSet("ids", get(context) + id).apply()
    fun retain(context: Context, keep: Set<String>) =
        sp(context).edit().putStringSet("ids", get(context).filterTo(mutableSetOf()) { it in keep }).apply()
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            ScheduleWorker.runNow(context)
        }
    }
}
