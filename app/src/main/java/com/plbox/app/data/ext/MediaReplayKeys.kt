package com.plbox.app.data.ext

import okhttp3.HttpUrl

/**
 * Replay file names for the media enrichments' hosts (debug scenes, `data/Replay.kt`); PL photos and videos are
 * CONTENT calls Replay already names (`content_photo_EN@pageSize=30&references=SDP_FOOTBALL_MATCH-2645324`).
 * Images are never replayed.
 *
 * - TheSportsDB: `tsdb_lookupvenue@id=16118`.
 * - MET Norway: `metno_compact@lat=51.6044&lon=-0.0664`.
 */
object MediaReplayKeys {
    fun key(url: HttpUrl): String? = when (url.host) {
        SportsDb.HOST -> {
            val call = url.pathSegments.lastOrNull()?.removeSuffix(".php")?.takeIf { it.isNotEmpty() }
            call?.let { c -> named("tsdb_$c", listOfNotNull(url.queryParameter("id")?.let { "id=${safe(it)}" })) }
        }
        MetNo.HOST -> {
            val product = url.pathSegments.lastOrNull()?.takeIf { it.isNotEmpty() }
            product?.let { p -> named("metno_$p", listOf("lat", "lon").mapNotNull { k -> url.queryParameter(k)?.let { "$k=${safe(it)}" } }) }
        }
        else -> null
    }

    private fun named(path: String, picks: List<String>) = if (picks.isEmpty()) path else path + "@" + picks.joinToString("&")

    private fun safe(v: String) = v.replace(Regex("[^A-Za-z0-9._-]"), "-")
}
