package com.plbox.app.ui.nav

import java.net.URI
import java.net.URLDecoder

/**
 * A parsed `plbox://` link (docs/conventions.md "Deep links"). Pure Kotlin so it can be unit-tested; MainActivity
 * hands the result to the shell (navigation) or handles [Debug] itself.
 */
sealed interface DeepLink {
    data class OpenTab(val tab: Tab) : DeepLink
    data class OpenMatch(val id: String, val section: String? = null) : DeepLink
    data class OpenClub(val id: String, val section: String? = null) : DeepLink
    data class OpenPlayer(val id: String) : DeepLink
    data object OpenAlerts : DeepLink
    data object OpenSearch : DeepLink
    data object OpenNews : DeepLink
    data class OpenTable(val after: Int?) : DeepLink
    data class OpenMatches(val mw: Int?) : DeepLink
    data class OpenStats(val board: String?) : DeepLink
    data object OpenGallery : DeepLink
    /** Debug builds only: `follow/<clubId>`, `testgoal`, `replay/<scene|off>`. */
    data class Debug(val action: String, val arg: String?) : DeepLink

    companion object {
        const val SCHEME = "plbox"

        /**
         * Parses `plbox://tab/<today|matches|table|stats|news>`, `plbox://today` (and the other tab names),
         * `plbox://match/<id>?section=`, `plbox://club/<id>?section=`, `plbox://player/<id>`, `plbox://alerts`,
         * `plbox://search`, `plbox://table?after=<mw>`, `plbox://matches/<mw>`, `plbox://stats/<board>`,
         * `plbox://gallery` and `plbox://debug/<action>/<arg>`. Returns null for anything else.
         */
        fun parse(link: String?): DeepLink? {
            if (link.isNullOrBlank()) return null
            val uri = runCatching { URI(link.trim()) }.getOrNull() ?: return null
            if (!uri.scheme.equals(SCHEME, ignoreCase = true)) return null
            val host = uri.host?.lowercase() ?: uri.authority?.lowercase() ?: return null
            val segments = uri.rawPath.orEmpty().split('/').filter { it.isNotEmpty() }.map { URLDecoder.decode(it, "UTF-8") }
            val query = uri.rawQuery.orEmpty().split('&').filter { '=' in it }.associate {
                val (k, v) = it.split('=', limit = 2)
                URLDecoder.decode(k, "UTF-8") to URLDecoder.decode(v, "UTF-8")
            }
            val first = segments.firstOrNull()
            val section = query["section"]?.lowercase()?.takeIf { it.isNotBlank() }
            return when (host) {
                "tab" -> when (first?.lowercase()) {
                    "stats" -> OpenStats(null)
                    else -> Tab.of(first)?.let(::OpenTab)
                }
                "today" -> OpenTab(Tab.Today)
                "news" -> OpenNews
                "matches" -> first?.toIntOrNull()?.let { OpenMatches(it) } ?: OpenTab(Tab.Matches)
                "table" -> (query["after"] ?: first)?.toIntOrNull()?.let { OpenTable(it) } ?: OpenTab(Tab.Table)
                "stats" -> OpenStats(first)
                "match" -> first?.let { OpenMatch(it, section) }
                "club" -> first?.let { OpenClub(it, section) }
                "player" -> first?.let { OpenPlayer(it) }
                "alerts" -> OpenAlerts
                "search" -> OpenSearch
                "gallery" -> OpenGallery
                "debug" -> first?.let { Debug(it.lowercase(), segments.getOrNull(1)) }
                else -> null
            }
        }
    }
}
