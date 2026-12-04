package com.plbox.app.data

import com.plbox.app.data.pl.PlApi
import com.plbox.app.live.Call
import com.plbox.app.live.CardNote
import com.plbox.app.live.FplNote
import com.plbox.app.live.MatchNotes
import com.plbox.app.live.PeriodNote
import com.plbox.app.live.SubNote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The extra fields the notifications need that the shared DTOs drop (content.md A.1, A.3, A.4), read raw through
 * the app's OkHttp client so debug replays still serve them:
 *  - COMMENTARY with `team1`, `team2`, `player1` (penalties, VAR, added time);
 *  - MOMENTUM `card[]` (type, `cardReason`), `substitute[]` (`subReason`), `matchDetails.period[]` (`lengthMin`,
 *    `announcedInjuryTime`);
 *  - FPL_BOOT statuses and yellow-card counts (BanWatch, team news);
 *  - CONTENT highlights items (`Highlights` / `label:Match highlights`, `hotlinkUrl`).
 * Every shape here was checked with curl on 3 Dec 2026 (fixtures under `app/src/test/resources/alerts/`).
 */
class AlertSources(private val client: OkHttpClient) {

    /** COMMENTARY, newest first when the API allows it (`_sort=timestamp:desc`), else the default page. */
    suspend fun calls(matchId: String, limit: Int = 60): List<Call> {
        val url = "${PlApi.BASE}/v2/matches/$matchId/commentary"
        val json = runCatching { get(url, "lang" to "en", "_limit" to "$limit", "_sort" to "timestamp:desc") }
            .getOrElse { get(url, "lang" to "en", "_limit" to "$limit") }
        return parseCalls(json)
    }

    /** MOMENTUM's card and substitution reasons and its real period lengths. */
    suspend fun notes(matchId: String): MatchNotes = parseNotes(get("${PlApi.BASE}/v1/matches/$matchId/momentum"))

    /** FPL_BOOT elements keyed by PL player id. */
    suspend fun fpl(): Map<String, FplNote> = parseFpl(get("https://fantasy.premierleague.com/api/bootstrap-static/"))

    /** The highlights link for a match, once a CONTENT item tagged as highlights references it. */
    suspend fun highlights(matchId: String): String? =
        parseHighlights(get("${PlApi.CONTENT}/text/EN/", "pageSize" to "30", "references" to "SDP_FOOTBALL_MATCH:$matchId"))

    private suspend fun get(url: String, vararg params: Pair<String, String?>): JsonElement = withContext(Dispatchers.IO) {
        val built = url.toHttpUrl().newBuilder().apply { params.forEach { (k, v) -> if (v != null) addQueryParameter(k, v) } }.build()
        val request = Request.Builder().url(built).header("Origin", PlApi.ORIGIN).header("Accept", "application/json").build()
        client.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("${r.code} for ${built.encodedPath}")
            PlApi.json.parseToJsonElement(r.body.string())
        }
    }

    companion object {
        private val london = ZoneId.of("Europe/London")
        private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

        private fun JsonObject.str(key: String): String? = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        private fun JsonObject.int(key: String): Int? = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toDoubleOrNull()?.toInt() }

        /** "2026-12-03 20:00:17" (London) or an ISO instant. */
        fun instant(s: String?): Instant? = s?.let {
            runCatching { Instant.parse(it) }.getOrNull()
                ?: runCatching { LocalDateTime.parse(it, stamp).atZone(london).toInstant() }.getOrNull()
        }

        fun parseCalls(json: JsonElement): List<Call> {
            val data = (json as? JsonObject)?.get("data") as? JsonArray ?: return emptyList()
            return data.mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                Call(
                    type = o.str("type") ?: return@mapNotNull null, time = o.str("time"), text = o.str("comment").orEmpty(),
                    team1 = o.str("team1"), team2 = o.str("team2"), player1 = o.str("player1"), at = instant(o.str("timestamp")),
                )
            }
        }

        fun parseNotes(json: JsonElement): MatchNotes {
            val live = (json as? JsonObject)?.get("liveData") as? JsonObject ?: return MatchNotes()
            val periods = ((live["matchDetails"] as? JsonObject)?.get("period") as? JsonArray).orEmpty().mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                PeriodNote(
                    id = o.int("id") ?: return@mapNotNull null, start = instant(o.str("start")), end = instant(o.str("end")),
                    lengthMin = o.int("lengthMin"), announcedMin = o.int("announcedInjuryTime")?.let { it / 60 },
                )
            }
            val cards = (live["card"] as? JsonArray).orEmpty().mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                CardNote(
                    playerId = o.str("opPlayerId") ?: return@mapNotNull null, clubId = o.str("opContestantId").orEmpty(),
                    type = o.str("type").orEmpty(), reason = o.str("cardReason"), periodId = o.int("periodId") ?: 1, minute = o.int("timeMin") ?: 0,
                )
            }
            val subs = (live["substitute"] as? JsonArray).orEmpty().mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                SubNote(
                    offId = o.str("opPlayerOffId") ?: return@mapNotNull null, onId = o.str("opPlayerOnId"), clubId = o.str("opContestantId").orEmpty(),
                    reason = o.str("subReason"), periodId = o.int("periodId") ?: 1, minute = o.int("timeMin") ?: 0,
                )
            }
            return MatchNotes(periods, cards, subs)
        }

        fun parseFpl(json: JsonElement): Map<String, FplNote> {
            val o = json as? JsonObject ?: return emptyMap()
            val elements = o["elements"]?.jsonArray.orEmpty()
            return elements.mapNotNull { e ->
                val p = e as? JsonObject ?: return@mapNotNull null
                val code = p.int("code") ?: return@mapNotNull null
                FplNote(
                    playerId = "$code", clubId = "${p.int("team_code") ?: 0}", name = p.str("web_name").orEmpty(),
                    status = p.str("status") ?: "a", chance = p.int("chance_of_playing_next_round"), news = p.str("news").orEmpty(),
                    yellows = p.int("yellow_cards") ?: 0,
                )
            }.associateBy { it.playerId }
        }

        fun parseHighlights(json: JsonElement): String? {
            val items = (json as? JsonObject)?.get("content") as? JsonArray ?: return null
            return items.mapNotNull { it as? JsonObject }.firstOrNull { item ->
                val tags = (item["tags"] as? JsonArray).orEmpty().mapNotNull { t -> (t as? JsonObject)?.str("label") }
                ("Highlights" in tags || "label:Match highlights" in tags) && item.str("hotlinkUrl") != null
            }?.str("hotlinkUrl")
        }

        private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()
    }
}
