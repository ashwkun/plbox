package com.plbox.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.content.Context
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import com.plbox.app.data.DiskStore
import com.plbox.app.data.FileStore
import com.plbox.app.data.League
import com.plbox.app.data.Prefs
import com.plbox.app.data.Replay
import com.plbox.app.data.pl.PlApi
import com.plbox.app.live.ScheduleWorker
import android.os.SystemClock
import android.util.Log
import com.plbox.app.live.AlertStore
import com.plbox.app.model.AppClock
import com.plbox.app.ui.Reload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class PlboxApp : Application(), SingletonImageLoader.Factory {

    /** Recorded-match playback for debug builds; does nothing until a scene is played. */
    val replay: Replay by lazy { Replay(assets) }

    val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(replay)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
    @Volatile private var _league: League? = null

    /** Replaced (with empty caches) when a replay scene starts or stops. */
    val league: League get() = _league ?: synchronized(this) { _league ?: newLeague().also { _league = it } }

    /** SeasonIndex and player names persist here; replays get a throwaway in-memory League. */
    private val disk: DiskStore by lazy { FileStore(java.io.File(filesDir, "pl")) }

    private fun newLeague() = League(PlApi(http), store = if (replay.scene == null) disk else null)

    /**
     * Play a recorded scene (debug), or go back to live data with null. In order: pin [AppClock] to the scene
     * ([Replay.play]), replace the League (empty caches), forget alert state if this scene is earlier than the
     * previous one or than live data (else the engine would see goals vanish: "Goal ruled out"), then reload every
     * live screen ([Reload]). Logs `plbox: scene ready: <scene>` once those reloads and their network calls have
     * settled (ci/capture.sh waits for it).
     */
    fun replay(scene: String?): Boolean {
        // The previous scene's moment (live: now). Replaying the same scene again is not a step back.
        val was = replay.recordedAt ?: AppClock.now()
        if (!replay.play(scene)) return false
        _league = newLeague()
        if (replay.recordedAt?.isBefore(was) == true) forgetAlerts()
        Reload.all()
        announceReady(scene ?: "off")
        return true
    }

    /** A replay stepped back in time: alert memory, fixture marks and posted notifications belong to the future. */
    private fun forgetAlerts() {
        AlertStore.clear(this)
        getSharedPreferences("fixture_marks", MODE_PRIVATE).edit().clear().apply()
        runCatching { getSystemService(NotificationManager::class.java).cancelAll() }
    }

    private val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var ready: Job? = null

    private fun announceReady(scene: String) {
        ready?.cancel()
        ready = background.launch {
            delay(300)
            val deadline = SystemClock.uptimeMillis() + 30_000
            var quietSince = SystemClock.uptimeMillis()
            while (SystemClock.uptimeMillis() < deadline) {
                val d = http.dispatcher
                val now = SystemClock.uptimeMillis()
                if (Reload.busy || d.runningCallsCount() + d.queuedCallsCount() > 0) quietSince = now
                else if (now - quietSince >= 800) break
                delay(100)
            }
            Log.i("plbox", "scene ready: $scene")
        }
    }
    val prefs: Prefs by lazy { Prefs(this) }

    override fun onCreate() {
        super.onCreate()
        createChannels()
        // WorkManager isn't initialised under JVM tests; never let scheduling break startup.
        runCatching { ScheduleWorker.enqueue(this) }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { http }))
                add(SvgDecoder.Factory())
            }
            .crossfade(true)
            .build()

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannelGroup(NotificationChannelGroup(GROUP, "Matches"))
        RETIRED.forEach { runCatching { nm.deleteNotificationChannel(it) } }
        // ninety's alert sound: one soft low tap (E5, 0.3 s, -14 dBFS), made to stay pleasant
        // when it plays twenty times a match.
        val sound = android.net.Uri.parse("android.resource://$packageName/${R.raw.ninety_alert}")
        val attrs = android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        // content.md 6.1: ids kept from 0.1, display names renamed, `news` added.
        val channels = listOf(
            NotificationChannel(CH_GOALS, "Goals and red cards", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Goals, goals ruled out, penalties and red cards in your matches"
                setSound(sound, attrs)
            },
            NotificationChannel(CH_EVENTS, "Match status", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Kick-off, half-time, full time, abandoned"
                setSound(sound, attrs)
            },
            NotificationChannel(CH_PREMATCH, "Line-ups and fixtures", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Line-ups, kick-off moved, time confirmed, postponed"
                setSound(sound, attrs)
            },
            NotificationChannel(CH_NEWS, "Team news and highlights", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Team news, bans, highlights and monthly awards, without sound"
            },
            NotificationChannel(CH_LIVE, "Live score", NotificationManager.IMPORTANCE_LOW).apply {
                description = "The pinned score while your match is on"
                setShowBadge(false)
            },
        )
        channels.forEach { it.group = GROUP }
        nm.createNotificationChannels(channels)
    }

    companion object {
        const val GROUP = "matches"
        const val CH_GOALS = com.plbox.app.live.Channels.GOALS
        const val CH_EVENTS = com.plbox.app.live.Channels.EVENTS
        const val CH_PREMATCH = com.plbox.app.live.Channels.PREMATCH
        /** Channel ids before the custom sound; deleted so the old, default-sound channels leave Settings. */
        private val RETIRED = listOf("goals", "events", "prematch")
        const val CH_LIVE = "live"
        const val CH_NEWS = "news"
    }
}

val Context.app: PlboxApp get() = applicationContext as PlboxApp
