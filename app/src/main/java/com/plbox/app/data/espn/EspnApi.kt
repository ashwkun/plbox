package com.plbox.app.data.espn

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * ESPN's public (undocumented) soccer API. No key needed.
 * League code "eng.1" is the Premier League.
 */
class EspnApi(
    private val client: OkHttpClient,
    private val league: String = "eng.1",
) {
    private val site = "https://site.api.espn.com/apis/site/v2/sports/soccer/$league"
    private val siteWeb = "https://site.web.api.espn.com/apis/site/v2/sports/soccer/$league"
    private val standingsUrl = "https://site.api.espn.com/apis/v2/sports/soccer/$league/standings"

    /** One day only: ESPN rejects date ranges for this league. */
    suspend fun scoreboard(date: LocalDate): ScoreboardDto =
        get("$site/scoreboard?dates=${date.format(DateTimeFormatter.BASIC_ISO_DATE)}")

    suspend fun summary(eventId: String): SummaryDto = get("$siteWeb/summary?event=$eventId")

    suspend fun standings(): StandingsDto = get(standingsUrl)

    private suspend inline fun <reified T> get(url: String): T = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("ESPN ${response.code} for $url")
            json.decodeFromString<T>(response.body.string())
        }
    }

    companion object {
        val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
            explicitNulls = false
        }
    }
}
