package com.plbox.app.model

/** Premier League CDN image URLs. See docs/api.md. */
object Images {
    private const val BASE = "https://resources.premierleague.com/premierleague25"

    /** 110×140 transparent head-and-shoulders cut-out. */
    fun player(id: String) = "$BASE/photos/players/110x140/$id.png"

    /** 40×40 square head shot, for lists. */
    fun playerThumb(id: String) = "$BASE/photos/players/40x40/$id.png"

    fun badge(teamId: String) = "$BASE/badges/$teamId.svg"

    fun flag(iso: String) = "$BASE/flags/${flagCode(iso)}.svg"

    const val GLOBE = "$BASE/flags/globe.svg"

    /** News photos need an explicit size or the CDN answers 400. */
    fun sized(url: String, width: Int): String = if ('?' in url) url else "$url?width=$width"

    /** The PL uses ISO 3166-1 alpha-2, plus the home nations as GB-ENG style codes. */
    private fun flagCode(iso: String): String = iso.lowercase()
}
