package com.plbox.app.live

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Exact alarms (start polling before kick-off) and the notification actions: "Mute until full time", "Unpin",
 * and the delete intent that tells the engine a notification left the shade.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.data?.lastPathSegment
        when (intent.action) {
            ACTION_START -> LiveMatchService.start(context)
            ACTION_MUTE -> {
                Muted.add(context, id ?: return)
                LiveMatchService.start(context, poke = true)
            }
            ACTION_UNPIN -> {
                AlertStore(context).dismissed(id ?: return, "live:$id")
                LiveMatchService.start(context, poke = true)
            }
            ACTION_DISMISSED -> {
                val tag = intent.getStringExtra(EXTRA_TAG) ?: return
                AlertStore(context).dismissed(id ?: return, tag)
            }
        }
    }

    companion object {
        const val ACTION_START = "com.plbox.app.START_LIVE"
        const val ACTION_MUTE = "com.plbox.app.MUTE"
        const val ACTION_UNPIN = "com.plbox.app.UNPIN"
        const val ACTION_DISMISSED = "com.plbox.app.DISMISSED"
        const val EXTRA_TAG = "tag"

        fun intent(context: Context, action: String, matchId: String): Intent =
            Intent(context, AlarmReceiver::class.java)
                .setAction(action)
                .setData(Uri.parse("plbox://alarm/${action.substringAfterLast('.')}/$matchId"))

        private fun broadcast(context: Context, intent: Intent, code: Int = 0): PendingIntent = PendingIntent.getBroadcast(
            context, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        fun mute(context: Context, matchId: String): PendingIntent = broadcast(context, intent(context, ACTION_MUTE, matchId))

        fun unpin(context: Context, matchId: String): PendingIntent = broadcast(context, intent(context, ACTION_UNPIN, matchId))

        fun dismissed(context: Context, matchId: String, tag: String): PendingIntent =
            broadcast(context, intent(context, ACTION_DISMISSED, matchId).putExtra(EXTRA_TAG, tag), tag.hashCode())
    }
}

/** Matches muted from the notification ("Mute until full time"). Small, so plain SharedPreferences. */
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
