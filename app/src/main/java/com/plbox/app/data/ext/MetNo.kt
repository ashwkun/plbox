package com.plbox.app.data.ext

import com.plbox.app.data.pl.PlApi
import com.plbox.app.model.AppClock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.time.Duration
import java.time.Instant
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * E7 weather at kick-off (content.md "Fourth update"; sources.md 9 "Weather at kick-off: MET Norway"): the
 * locationforecast `compact` product at the ground's coordinates (TheSportsDB `strMap`), read only within 48 h of
 * kick-off and dropped at kick-off. MET's terms: an identifying User-Agent ([MediaHttp.USER_AGENT], no personal
 * details), honour `Expires`, send `If-Modified-Since`, at most 4 decimals in coordinates. Licence CC BY 4.0: the
 * line is credited "Weather: MET Norway". Null on any failure (the line is then absent).
 */
class MetNo internal constructor(
    private val http: OkHttpClient,
    private val clock: () -> Instant = AppClock::now,
    private val base: String = BASE,
) {
    private class Entry(val series: List<Step>, val expires: Instant, val lastModified: String?)

    private val entries = ConcurrentHashMap<String, Entry>()
    private val breaker = HostBreaker(clock)

    /**
     * The forecast for [kickoff] at ([lat], [lon]), or null outside the window ([WeatherRules.shows]) without a call,
     * or when MET Norway fails or has no step near kick-off.
     */
    suspend fun atKickoff(lat: Double, lon: Double, kickoff: Instant, force: Boolean = false): KickoffForecast? {
        val now = clock()
        if (!WeatherRules.shows(now, kickoff)) return null
        val series = breaker.guard(HOST) { MediaHttp.attempt { series(lat, lon, force) } } ?: return null
        return WeatherRules.atKickoff(series, kickoff)
    }

    private suspend fun series(lat: Double, lon: Double, force: Boolean): List<Step> {
        val key = "${WeatherRules.coord(lat)},${WeatherRules.coord(lon)}"
        val now = clock()
        val cached = entries[key]
        // MET asks clients not to refetch before Expires; a forced refresh (pull, scene change) still respects it.
        if (cached != null && now.isBefore(cached.expires)) return cached.series
        val url = "${base}compact".toHttpUrl().newBuilder()
            .addQueryParameter("lat", WeatherRules.coord(lat))
            .addQueryParameter("lon", WeatherRules.coord(lon))
            .build()
        val r = MediaHttp.get(http, url, ifModifiedSince = cached?.lastModified)
        val expires = r.expires?.takeIf { it.isAfter(now) } ?: now.plus(DEFAULT_TTL)
        val series = if (r.notModified && cached != null) cached.series
        else WeatherRules.steps(PlApi.json.decodeFromString<ForecastDto>(r.body))
        entries[key] = Entry(series, expires, r.lastModified ?: cached?.lastModified)
        return series
    }

    companion object {
        const val HOST = "api.met.no"
        const val BASE = "https://$HOST/weatherapi/locationforecast/2.0/"
        private val DEFAULT_TTL = Duration.ofMinutes(30)

        @Volatile private var shared: MetNo? = null

        fun get(http: OkHttpClient): MetNo = shared?.takeIf { it.http === http }
            ?: synchronized(this) { shared?.takeIf { it.http === http } ?: MetNo(http).also { shared = it } }
    }
}

/** One forecast step: the instant values and the next hour's (else next 6 hours') weather symbol. */
data class Step(val time: Instant, val temperature: Double?, val windSpeed: Double?, val symbol: String?)

/** "Forecast at kick-off · 6° · light rain · wind 18 km/h". */
data class KickoffForecast(val at: Instant, val temperatureC: Int, val words: String?, val windKmh: Int?) {
    val line: String
        get() = listOfNotNull("Forecast at kick-off", "$temperatureC°", words, windKmh?.let { "wind $it km/h" }).joinToString(" · ")

    /** The spoken form: "Forecast at kick-off: 6 degrees, light rain, wind 18 kilometres per hour". */
    val spoken: String
        get() = "Forecast at kick-off: " + listOfNotNull(
            "$temperatureC degrees", words, windKmh?.let { "wind $it kilometres per hour" },
        ).joinToString(", ")
}

/** E7's rules: the window, the step for kick-off and the words for MET's symbols. */
object WeatherRules {
    /** Shown within this long before kick-off. */
    val WINDOW: Duration = Duration.ofHours(48)

    /** A step this close to kick-off still describes it (MET is hourly for about 60 h). */
    private val NEAR: Duration = Duration.ofMinutes(90)

    /** Within 48 h of kick-off, and dropped at kick-off (content.md E7). */
    fun shows(now: Instant, kickoff: Instant): Boolean = now.isBefore(kickoff) && Duration.between(now, kickoff) <= WINDOW

    /** At most 4 decimals (MET's terms; more is a 403). */
    fun coord(v: Double): String = String.format(Locale.ROOT, "%.4f", v).trimEnd('0').trimEnd('.').let { if (it == "-0") "0" else it }

    fun steps(dto: ForecastDto): List<Step> = dto.properties?.timeseries.orEmpty().mapNotNull { t ->
        val time = t.time?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return@mapNotNull null
        val d = t.data ?: return@mapNotNull null
        Step(
            time = time,
            temperature = d.instant?.details?.airTemperature,
            windSpeed = d.instant?.details?.windSpeed,
            symbol = (d.next1Hours ?: d.next6Hours ?: d.next12Hours)?.summary?.symbolCode,
        )
    }.sortedBy { it.time }

    /**
     * The step for [kickoff]: the hour it starts in (the latest step at or before it), else the nearest within 90 min;
     * null when the forecast has no step that close or no temperature there.
     */
    fun atKickoff(steps: List<Step>, kickoff: Instant): KickoffForecast? {
        val near = steps.filter { abs(Duration.between(it.time, kickoff).toMinutes()) <= NEAR.toMinutes() }
        val step = near.filter { !it.time.isAfter(kickoff) }.maxByOrNull { it.time }
            ?: near.minByOrNull { abs(Duration.between(it.time, kickoff).toMinutes()) }
            ?: return null
        val t = step.temperature ?: return null
        return KickoffForecast(
            at = step.time,
            temperatureC = t.roundToInt().let { if (it == 0) 0 else it },
            words = words(step.symbol),
            windKmh = step.windSpeed?.let { (it * 3.6).roundToInt() },
        )
    }

    /**
     * MET's `symbol_code` in words, sentence case: "lightrain" → "light rain", "partlycloudy_night" → "partly cloudy",
     * "heavyrainshowersandthunder_day" → "heavy rain showers and thunder"; null when unknown.
     */
    fun words(symbol: String?): String? {
        // MET spells two codes with a doubled "s" ("lightssleetshowersandthunder", "lightssnowshowersandthunder").
        val code = symbol?.substringBefore('_')?.lowercase(Locale.ROOT)?.replace("lightss", "lights")?.takeIf { it.isNotEmpty() } ?: return null
        fixed[code]?.let { return it }
        var rest = code
        val words = mutableListOf<String>()
        listOf("light", "heavy").firstOrNull { rest.startsWith(it) }?.let { words += it; rest = rest.removePrefix(it) }
        val kind = listOf("rain", "sleet", "snow").firstOrNull { rest.startsWith(it) } ?: return null
        words += kind
        rest = rest.removePrefix(kind)
        if (rest.startsWith("showers")) { words += "showers"; rest = rest.removePrefix("showers") }
        if (rest.startsWith("andthunder")) { words += "and thunder"; rest = rest.removePrefix("andthunder") }
        return if (rest.isEmpty()) words.joinToString(" ") else null
    }

    private val fixed = mapOf(
        "clearsky" to "clear sky",
        "fair" to "fair",
        "partlycloudy" to "partly cloudy",
        "cloudy" to "cloudy",
        "fog" to "fog",
    )
}

// ---- DTOs (compact; every field optional) ---------------------------------------------------------------------

@Serializable
data class ForecastDto(val properties: ForecastPropertiesDto? = null)

@Serializable
data class ForecastPropertiesDto(val timeseries: List<ForecastStepDto>? = null)

@Serializable
data class ForecastStepDto(val time: String? = null, val data: ForecastDataDto? = null)

@Serializable
data class ForecastDataDto(
    val instant: ForecastInstantDto? = null,
    @SerialName("next_1_hours") val next1Hours: ForecastPeriodDto? = null,
    @SerialName("next_6_hours") val next6Hours: ForecastPeriodDto? = null,
    @SerialName("next_12_hours") val next12Hours: ForecastPeriodDto? = null,
)

@Serializable
data class ForecastInstantDto(val details: ForecastDetailsDto? = null)

@Serializable
data class ForecastDetailsDto(
    @SerialName("air_temperature") val airTemperature: Double? = null,
    @SerialName("wind_speed") val windSpeed: Double? = null,
)

@Serializable
data class ForecastPeriodDto(val summary: ForecastSummaryDto? = null)

@Serializable
data class ForecastSummaryDto(@SerialName("symbol_code") val symbolCode: String? = null)
