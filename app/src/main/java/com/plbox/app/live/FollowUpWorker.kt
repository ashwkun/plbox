package com.plbox.app.live

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.plbox.app.app
import com.plbox.app.model.AppClock
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * After full time (content.md 6.3 Full time, Highlights; 7.2 background every 5 min): re-polls recently finished
 * watched matches so the FT notification's TableImpact is rewritten silently while other matches that day are
 * live or to play, scorer fixes land, and highlights are attached when they appear. Re-schedules itself while
 * anything is still pending; stops 6 h after the last full time.
 */
class FollowUpWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext.app
        val settings = app.prefs.current()
        val now = AppClock.now()
        val runner = AlertRunner(applicationContext)
        val recent = runCatching { app.league.between(now.minus(Duration.ofHours(8)), now, force = true) }.getOrElse { return Result.retry() }
            .filter { (settings.followsEither(it) || it.id in settings.belled) && it.isFinished }
        var pending = false
        for (m in recent) {
            val state = runner.store.get(m.id)
            val age = Duration.between(m.kickoff, now)
            val wantsHighlights = !state.has("hl") && age < Duration.ofHours(8) && AlertEngine.allowed(com.plbox.app.data.Alert.Highlights, m, runner.scope(m, settings))
            if (state.has("final") && !wantsHighlights && age > Duration.ofHours(2).plusMinutes(30)) continue
            val polled = runCatching { runner.poll(m, settings, now, tick = 0) }.getOrNull()
            val s = polled?.state ?: state
            if (!s.has("final") || (wantsHighlights && !s.has("hl"))) pending = true
        }
        if (pending) schedule(applicationContext, chain = true)
        return Result.success()
    }

    companion object {
        /** From the service: start a follow-up unless one is queued. From the worker itself ([chain]): run again after this one. */
        fun schedule(context: Context, chain: Boolean = false) {
            val work = OneTimeWorkRequestBuilder<FollowUpWorker>()
                .setInitialDelay(5, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            runCatching { WorkManager.getInstance(context).enqueueUniqueWork("follow-up", if (chain) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP, work) }
        }
    }
}
