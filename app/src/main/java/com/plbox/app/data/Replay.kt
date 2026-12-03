package com.plbox.app.data

import android.content.res.AssetManager
import com.plbox.app.model.AppClock
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.time.Instant

/**
 * Debug aid: serves Premier League API calls from payloads recorded during a real match, so any
 * match state (before kick-off, live, half-time, full time) can be rendered on demand.
 *
 * A scene is a folder `assets/replay/<scene>/` holding one JSON file per call, named by [key], and
 * a `scene.json` with the moment it was recorded (`{"now": "2026-12-03T20:25:00Z"}`). A file whose
 * whole content is `404` answers 404. Calls the scene doesn't cover go to the network as usual.
 * Inert unless a scene is set; the recordings only ship in debug builds.
 */
class Replay(private val assets: AssetManager) : Interceptor {
    @Volatile var scene: String? = null
        private set

    /** Start [name], or stop replaying with null. Returns false if the scene doesn't exist. */
    fun play(name: String?): Boolean {
        if (name == null) {
            scene = null
            AppClock.reset()
            return true
        }
        val meta = read("replay/$name/scene.json") ?: return false
        val now = Regex("\"now\"\\s*:\\s*\"([^\"]+)\"").find(meta)?.groupValues?.get(1)
        now?.let { AppClock.pin(Instant.parse(it)) }
        scene = name
        return true
    }

    fun scenes(): List<String> = assets.list("replay")?.sorted().orEmpty()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val s = scene ?: return chain.proceed(request)
        val k = key(request.url) ?: return chain.proceed(request)
        val body = read("replay/$s/$k.json") ?: return chain.proceed(request)
        val missing = body.trim() == "404"
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(if (missing) 404 else 200)
            .message(if (missing) "Not Found" else "OK")
            .body((if (missing) "{}" else body).toResponseBody(JSON))
            .build()
    }

    private fun read(path: String): String? =
        runCatching { assets.open(path).use { it.readBytes().decodeToString() } }.getOrNull()

    companion object {
        private val JSON = "application/json".toMediaType()

        /**
         * The file name for a call: the API path with slashes as underscores, plus the query
         * parameters that pick the data (`v2_matches@matchweek=13`). Null for hosts never replayed.
         */
        fun key(url: HttpUrl): String? {
            if (!url.host.startsWith("sdp-prem-prod")) return null
            val path = url.encodedPath.removePrefix("/api/").trim('/').replace('/', '_')
            val picks = listOf("matchweek", "team", "_sort").mapNotNull { p ->
                url.queryParameter(p)?.let { "$p=${it.substringBefore(':')}" }
            }
            return if (picks.isEmpty()) path else path + "@" + picks.joinToString("&")
        }
    }
}
