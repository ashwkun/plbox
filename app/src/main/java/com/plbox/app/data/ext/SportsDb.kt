package com.plbox.app.data.ext

import com.plbox.app.data.TtlCache
import com.plbox.app.model.AppClock
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.time.Duration
import java.time.Instant
import java.util.Locale

/**
 * E5 venue photo and E7's coordinates (content.md "Fourth update"; sources.md 6a): TheSportsDB's venue for a PL
 * club's ground, `lookupvenue.php?id={tsdbVenueId}` on the free public key `123`. The photo is `strThumb/medium`
 * (888×500, a community upload: personal use only). Static data, cached for a day.
 *
 * Ids: PL club id → TheSportsDB venue id per sources.md §0 ([VENUES]); a club not in the table has no venue, never a
 * guess. Null on any failure: the Info tab's hero and the Club page's Ground card are then absent.
 */
class SportsDb internal constructor(
    private val http: OkHttpClient,
    private val clock: () -> Instant = AppClock::now,
    private val base: String = BASE,
) {
    private val venues = TtlCache<String, Venue>(clock) { TTL }
    private val breaker = HostBreaker(clock)

    /** The ground of PL club [clubId] (a match's venue is its home side's ground). */
    suspend fun venueOfClub(clubId: String, force: Boolean = false): Venue? = VENUES[clubId]?.let { venue(it, force) }

    suspend fun venue(venueId: String, force: Boolean = false): Venue? = breaker.guard(HOST) {
        MediaHttp.attempt {
            venues.get(venueId, force) {
                val url = "${base}lookupvenue.php".toHttpUrl().newBuilder().addQueryParameter("id", venueId).build()
                MediaHttp.json<VenuesDto>(http, url).venues.orEmpty().firstOrNull()?.let(::parseVenue)
                    ?: throw java.io.IOException("TheSportsDB has no venue $venueId")
            }
        }
    }

    companion object {
        const val HOST = "www.thesportsdb.com"
        const val BASE = "https://$HOST/api/v1/json/123/"
        private val TTL = Duration.ofHours(24)

        /** PL club id → TheSportsDB venue id (sources.md §0, verified on 3 Dec 2026 for all 20 clubs). */
        val VENUES: Map<String, String> = mapOf(
            "1" to "18332", // Manchester United, Old Trafford
            "2" to "15534", // Leeds United, Elland Road
            "3" to "15528", // Arsenal, Emirates Stadium
            "4" to "16294", // Newcastle United, St James' Park
            "6" to "16118", // Tottenham Hotspur, Tottenham Hotspur Stadium
            "7" to "16122", // Aston Villa, Villa Park
            "8" to "16126", // Chelsea, Stamford Bridge
            "9" to "21614", // Coventry City, Coventry Building Society Arena
            "11" to "31237", // Everton, Hill Dickinson Stadium
            "14" to "15407", // Liverpool, Anfield
            "17" to "18249", // Nottingham Forest, City Ground
            "31" to "16115", // Crystal Palace, Selhurst Park
            "36" to "28853", // Brighton, American Express Stadium
            "40" to "16258", // Ipswich Town, Portman Road
            "43" to "16119", // Manchester City, Etihad Stadium
            "54" to "16373", // Fulham, Craven Cottage
            "56" to "16251", // Sunderland, Stadium of Light
            "88" to "21620", // Hull City, MKM Stadium
            "91" to "16113", // Bournemouth, Vitality Stadium
            "94" to "18406", // Brentford, Brentford Community Stadium
        )

        @Volatile private var shared: SportsDb? = null

        fun get(http: OkHttpClient): SportsDb = shared?.takeIf { it.http === http }
            ?: synchronized(this) { shared?.takeIf { it.http === http } ?: SportsDb(http).also { shared = it } }

        fun parseVenue(dto: VenueDto): Venue? {
            val id = dto.idVenue?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val name = dto.strVenue?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val thumb = dto.strThumb?.trim()?.takeIf { it.startsWith("https://") }
            val (lat, lon) = coordinates(dto.strMap) ?: (null to null)
            return Venue(
                id = id,
                name = name,
                city = city(dto.strLocation),
                capacity = dto.intCapacity?.trim()?.toIntOrNull()?.takeIf { it > 0 },
                opened = dto.intFormedYear?.trim()?.toIntOrNull()?.takeIf { it in 1850..2100 },
                photo = thumb?.let { "$it/medium" },
                lat = lat,
                lon = lon,
            )
        }

        private val countries = setOf("england", "wales", "scotland", "united kingdom", "uk", "great britain")

        /** "Tottenham, London" → "London"; "Fulham, London, England" → "London"; "Liverpool" → "Liverpool". */
        fun city(location: String?): String? = location
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() && it.lowercase(Locale.UK) !in countries }
            ?.lastOrNull()

        /**
         * `strMap` as (lat, lon): decimal ("51.604444, -0.066389") or degrees-minutes-seconds
         * ("51°28′30″N 0°13′18″W"); null when it is neither or out of range.
         */
        fun coordinates(map: String?): Pair<Double, Double>? {
            val s = map?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            decimal.matchEntire(s)?.let { m ->
                val lat = m.groupValues[1].toDoubleOrNull()
                val lon = m.groupValues[2].toDoubleOrNull()
                if (lat != null && lon != null && valid(lat, lon)) return lat to lon
            }
            val parts = dms.findAll(s).toList()
            if (parts.size == 2) {
                val values = parts.map { m ->
                    val deg = m.groupValues[1].toDouble()
                    val min = m.groupValues[2].ifEmpty { "0" }.toDouble()
                    val sec = m.groupValues[3].ifEmpty { "0" }.toDouble()
                    val v = deg + min / 60 + sec / 3600
                    m.groupValues[4].uppercase() to v
                }
                val lat = values.firstOrNull { it.first in setOf("N", "S") }?.let { if (it.first == "S") -it.second else it.second }
                val lon = values.firstOrNull { it.first in setOf("E", "W") }?.let { if (it.first == "W") -it.second else it.second }
                if (lat != null && lon != null && valid(lat, lon)) return lat to lon
            }
            return null
        }

        private val decimal = Regex("^\\s*(-?\\d{1,2}(?:\\.\\d+)?)\\s*[,;\\s]\\s*(-?\\d{1,3}(?:\\.\\d+)?)\\s*$")
        private val dms = Regex("(\\d{1,3})\\s*°\\s*(?:(\\d{1,2}(?:\\.\\d+)?)\\s*[′'])?\\s*(?:(\\d{1,2}(?:\\.\\d+)?)\\s*[″\"])?\\s*([NSEW])", RegexOption.IGNORE_CASE)

        private fun valid(lat: Double, lon: Double) = lat in -90.0..90.0 && lon in -180.0..180.0 && !(lat == 0.0 && lon == 0.0)
    }
}

/** A ground, as the Info tab hero and the Club page's Ground card show it. */
data class Venue(
    val id: String,
    val name: String,
    val city: String?,
    val capacity: Int?,
    /** `intFormedYear`: the year the ground opened. */
    val opened: Int?,
    /** The 888×500 rendition of `strThumb`, or null when TheSportsDB has no photo. */
    val photo: String?,
    val lat: Double?,
    val lon: Double?,
)

// ---- DTOs ------------------------------------------------------------------------------------------------------

@Serializable
data class VenuesDto(val venues: List<VenueDto>? = null)

@Serializable
data class VenueDto(
    val idVenue: String? = null,
    val strVenue: String? = null,
    val strLocation: String? = null,
    val intCapacity: String? = null,
    val intFormedYear: String? = null,
    val strThumb: String? = null,
    val strMap: String? = null,
)
