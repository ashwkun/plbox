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

    /** Play a recorded scene (debug), or go back to live data with null. */
    fun replay(scene: String?): Boolean {
        if (!replay.play(scene)) return false
        _league = newLeague()
        return true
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
        // content.md 6.1: ids kept from 0.1, display names renamed, `news` added.
        val channels = listOf(
            NotificationChannel(CH_GOALS, "Goals and red cards", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Goals, goals ruled out, penalties and red cards in your matches"
            },
            NotificationChannel(CH_EVENTS, "Match status", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Kick-off, half-time, full time, abandoned"
            },
            NotificationChannel(CH_PREMATCH, "Line-ups and fixtures", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Line-ups, kick-off moved, time confirmed, postponed"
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
        const val CH_GOALS = "goals"
        const val CH_EVENTS = "events"
        const val CH_PREMATCH = "prematch"
        const val CH_LIVE = "live"
        const val CH_NEWS = "news"
    }
}

val Context.app: PlboxApp get() = applicationContext as PlboxApp
