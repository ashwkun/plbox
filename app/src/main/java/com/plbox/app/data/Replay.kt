package com.plbox.app.data

import android.content.res.AssetManager
import android.util.Log
import com.plbox.app.model.AppClock
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.File
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * Debug aid: serves Premier League API calls from payloads recorded during a real match, so any
 * match state (before kick-off, live, half-time, full time) can be rendered on demand.
 *
 * A scene is a folder `assets/replay/<scene>/` holding one JSON file per call, named by [key], and
 * a `scene.json` with the moment it was recorded (`{"now": "2026-12-03T20:25:00Z"}`). A file whose
 * whole content is `404` answers 404. A call the scene folder doesn't have is answered from
 * `assets/replay/common/` ([COMMON]): one frozen snapshot of everything else the app reads (the season's
 * fixtures, FPL, player and club leaderboards, news, club and player pages), recorded after full time on
 * 4 Dec 2026, so renders are the same on every run. FPL, the leaderboards and news therefore read as
 * post-match in every scene.
 *
 * A scene may name a `"base"` scene in its `scene.json` (`{"now": "2026-12-04T07:00:00Z", "base": "ft"}`): a call
 * its own folder doesn't have is answered from the base's folder before [COMMON], so a later moment of the same
 * payloads (`next-morning`: the `ft` payloads the morning after) needs only its clock.
 *
 * A call neither has goes to the network, unless [strict] (render tests: it fails, and is listed in
 * [misses]) or [recordTo] is set (it is fetched and saved there, to grow the snapshot).
 * Inert unless a scene is set; the recordings only ship in debug builds.
 */
class Replay(private val assets: AssetManager) : Interceptor {
    @Volatile var scene: String? = null
        private set

    /** The moment the current scene was recorded (what [AppClock] was pinned to), or null when live. */
    @Volatile var recordedAt: Instant? = null
        private set

    /** Answer calls nobody recorded with an error instead of going to the network (render tests). */
    @Volatile var strict: Boolean = false

    /** Fetch calls nobody recorded and save them into this folder (`app/src/debug/assets/replay/common`). */
    @Volatile var recordTo: File? = null

    /** The scene the current one borrows its payloads from (its `scene.json` `"base"`), or null. */
    @Volatile private var base: String? = null

    /** Calls the scene and [COMMON] didn't have since the scene started, as `key ← url`. */
    val misses: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Start [name], or stop replaying with null. Returns false if the scene doesn't exist. */
    fun play(name: String?): Boolean {
        if (name == null) {
            scene = null
            base = null
            recordedAt = null
            AppClock.reset()
            misses.clear()
            return true
        }
        if (name == COMMON) return false
        val meta = read("replay/$name/scene.json") ?: return false
        val now = Regex("\"now\"\\s*:\\s*\"([^\"]+)\"").find(meta)?.groupValues?.get(1)?.let(Instant::parse)
        // The clock moves first, so anything that reloads for the new scene already sees its time.
        now?.let(AppClock::pin)
        recordedAt = now
        misses.clear()
        base = Regex("\"base\"\\s*:\\s*\"([^\"]+)\"").find(meta)?.groupValues?.get(1)?.takeIf { it != name && it != COMMON }
        scene = name
        return true
    }

    fun scenes(): List<String> = assets.list("replay")?.filterNot { it == COMMON }?.sorted().orEmpty()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val s = scene ?: return chain.proceed(request)
        val k = key(request.url) ?: return chain.proceed(request)
        val body = read("replay/$s/$k.json") ?: base?.let { read("replay/$it/$k.json") } ?: read("replay/$COMMON/$k.json")
            ?: recordTo?.let { File(it, "$k.json").takeIf(File::isFile)?.readText() }
        if (body != null) return answer(request, body)
        recordTo?.let { return record(chain, it, k) }
        // An optional enrichment the scene didn't record is simply absent (404), never today's live data.
        if (optional(k)) return answer(request, "404")
        misses += "$k ← ${request.url}"
        Log.w(TAG, "scene $s has no $k (${request.url})")
        if (!strict) return chain.proceed(request)
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(504)
            .message("Not recorded in replay scene $s")
            .body("{}".toResponseBody(JSON))
            .build()
    }

    private fun answer(request: Request, body: String): Response {
        val missing = body.trim() == "404"
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(if (missing) 404 else 200)
            .message(if (missing) "Not Found" else "OK")
            .body((if (missing) "{}" else body).toResponseBody(JSON))
            .build()
    }

    /** Fetches [k] and saves it into [dir] (a 404 as `404`); other failures are passed on unsaved. */
    private fun record(chain: Interceptor.Chain, dir: File, k: String): Response {
        val response = chain.proceed(chain.request())
        if (response.code != 200 && response.code != 404) return response
        val bytes = response.body.bytes()
        dir.mkdirs()
        File(dir, "$k.json").writeText(if (response.code == 404) "404" else bytes.decodeToString())
        Log.i(TAG, "recorded $k")
        return response.newBuilder().body(bytes.toResponseBody(response.body.contentType())).build()
    }

    private fun read(path: String): String? =
        runCatching { assets.open(path).use { it.readBytes().decodeToString() } }.getOrNull()

    companion object {
        private const val TAG = "plbox"
        private val JSON = "application/json".toMediaType()

        /**
         * The folder every scene falls back to. Not `_common`: the Android asset packager drops folders whose
         * name starts with `_`, so it would never reach the app.
         */
        const val COMMON = "common"

        /**
         * The file name for a call, or null for hosts never replayed (images, web pages):
         * - SDP: the API path with slashes as underscores, plus the query parameters that pick the data
         *   (`v2_matches@matchweek=13`); leaderboards add `_limit`, paged calls `_next`.
         * - CONTENT (`footballapi.pulselive.com`): `content_text_EN@pageSize=30&tagNames=News`.
         * - FPL (`fantasy.premierleague.com`): `fpl_bootstrap-static`, `fpl_fixtures@event=13`.
         * - The site config (`resources.premierleague.com/…/config/`): `config_current-gameweek`.
         * - TheSportsDB and MET Norway (media enrichments): [com.plbox.app.data.ext.MediaReplayKeys].
         */
        fun key(url: HttpUrl): String? {
            val host = url.host
            return when {
                host.startsWith("sdp-prem-prod") -> {
                    val path = url.encodedPath.removePrefix("/api/").trim('/').replace('/', '_')
                    val picks = listOf("matchweek", "team", "_sort").mapNotNull { p ->
                        url.queryParameter(p)?.let { "$p=${it.substringBefore(':')}" }
                    } + listOfNotNull(
                        url.queryParameter("_limit")?.takeIf { "leaderboard" in path }?.let { "_limit=$it" },
                        url.queryParameter("_next")?.let { "_next=${token(it)}" },
                    )
                    named(path, picks)
                }
                host == "footballapi.pulselive.com" && url.encodedPath.startsWith(CONTENT_PATH) -> {
                    val path = url.encodedPath.removePrefix(CONTENT_PATH).trim('/').replace('/', '_')
                    val picks = listOf("pageSize", "page", "tagNames", "references").mapNotNull { p ->
                        url.queryParameter(p)?.let { "$p=${safe(it)}" }
                    }
                    named("content_$path", picks)
                }
                host == "fantasy.premierleague.com" -> {
                    val path = url.encodedPath.removePrefix("/api/").trim('/').replace('/', '_')
                    named("fpl_$path", listOfNotNull(url.queryParameter("event")?.let { "event=${safe(it)}" }))
                }
                host == "resources.premierleague.com" && "/config/" in url.encodedPath ->
                    "config_" + url.pathSegments.last().removeSuffix(".json")
                // Media enrichments (E5 venue, E7 weather): data/ext/MediaReplayKeys.kt.
                host == com.plbox.app.data.ext.SportsDb.HOST || host == com.plbox.app.data.ext.MetNo.HOST ->
                    com.plbox.app.data.ext.MediaReplayKeys.key(url)
                else -> extKey(url)
            }
        }

        private const val CONTENT_PATH = "/content/premierleague/"

        /**
         * The optional match enrichments (content.md E1–E3), each under its source's prefix:
         * - 365Scores (`webws.365scores.com`): `365_game@gameId=4741972`, `365_games@startDate=03-12-2026&endDate=03-12-2026`.
         * - LiveScore (`prod-public-api.livescore.com`): `livescore_stage_soccer_england_premier-league_0`.
         * - ESPN: `espn_scoreboard@dates=20261203`, `espn_plays_401878749@page=1`.
         */
        private fun extKey(url: HttpUrl): String? = when (url.host) {
            "webws.365scores.com" -> {
                val path = url.encodedPath.removePrefix("/web/").trim('/').replace('/', '_')
                named("365_$path", listOf("gameId", "startDate", "endDate").mapNotNull { p -> url.queryParameter(p)?.let { "$p=${safe(it)}" } })
            }
            "prod-public-api.livescore.com" ->
                "livescore_" + url.encodedPath.removePrefix("/v1/api/app/").trim('/').replace('/', '_')
            "site.api.espn.com" ->
                named("espn_" + url.pathSegments.last(), listOfNotNull(url.queryParameter("dates")?.let { "dates=${safe(it)}" }))
            "sports.core.api.espn.com" -> {
                val event = url.pathSegments.getOrNull(url.pathSegments.indexOf("events") + 1)
                named("espn_${url.pathSegments.last()}_$event", listOfNotNull(url.queryParameter("page")?.let { "page=${safe(it)}" }))
            }
            else -> null
        }

        /** Keys of optional enrichments: unrecorded in a scene, they answer 404 (the block is absent). */
        fun optional(key: String): Boolean = key.startsWith("365_") || key.startsWith("livescore_") || key.startsWith("espn_")

        private fun named(path: String, picks: List<String>) =
            if (picks.isEmpty()) path else path + "@" + picks.joinToString("&")

        /** A query value as a file-name piece: letters, digits, `.`, `_`, `-`; anything else becomes `-`. */
        private fun safe(v: String) = v.replace(Regex("[^A-Za-z0-9._-]"), "-")

        /** A paging cursor, short and file-safe (a hash when it isn't already). */
        private fun token(v: String) =
            if (v.length <= 24 && v.matches(Regex("[A-Za-z0-9._-]+"))) v else "%08x".format(v.hashCode())
    }
}
