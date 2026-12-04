package com.plbox.app.data.ext

import com.plbox.app.data.NewsRules
import com.plbox.app.data.Replay
import com.plbox.app.data.StoryPageDto
import com.plbox.app.data.pl.ContentPageDto
import com.plbox.app.data.pl.PlApi
import com.plbox.app.data.pl.PlMappers
import com.plbox.app.model.PersonName
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList

/** The media enrichments' sources (content.md "Fourth update" E4–E7), on the samples in `ext/`. */
class MediaSourcesTest {
    private fun text(path: String) = javaClass.getResource("/ext/$path")!!.readText()
    private inline fun <reified T> sample(path: String): T = PlApi.json.decodeFromString(text(path))

    private val muniz = PersonName("Rodrigo", "Muniz", "Rodrigo Muniz")
    private val bergvall = PersonName("Lucas", "Bergvall", "Lucas Bergvall")

    private fun photos2645324() = sample<PhotoPageDto>("plcontent/photo_list_ref_match_2645324_both_pages_trimmed.json").content.mapNotNull(PhotoRules::photo)

    // ---- E4 photos -------------------------------------------------------------------------------------------

    @Test fun `photo items map with base url, aspect, time and player references`() {
        val photos = sample<PhotoPageDto>("plcontent/photo_list_ref_match_2645198_trimmed.json").content.mapNotNull(PhotoRules::photo)
        assertEquals(6, photos.size)
        val first = photos.first()
        assertEquals(4694270L, first.id)
        assertEquals("Mbeumo v Hull", first.title)
        assertTrue(first.url.startsWith("https://resources.premierleague.pulselive.com/photo-resources/") && '?' !in first.url)
        assertEquals("${first.url}?width=1280", first.sized(1280))
        assertEquals(1.377f, first.aspect, 0.001f)
        assertEquals(Instant.ofEpochMilli(1787432361263), first.published)
        assertEquals(listOf("446008"), first.playerIds)
        assertEquals(emptyList<String>(), photos[2].playerIds)
    }

    @Test fun `carousel is the newest 8 match photos without promotional stills`() {
        val all = photos2645324()
        assertEquals(50, all.size)
        val c = PhotoRules.carousel(all)
        assertEquals(8, c.size)
        assertEquals(listOf(4783018L, 4783016L, 4783010L, 4783006L, 4783005L, 4783003L, 4782990L, 4782983L), c.map { it.id })
        assertTrue(c.zipWithNext().all { (a, b) -> !a.published.isBefore(b.published) })
        // PL+ highlight cards, thumbnails and graphics are referenced to the match but are not photography.
        val promo = all.filterNot(PhotoRules::isMatchPhoto).map { it.title }
        assertEquals(6, promo.size)
        assertTrue(promo.all { "PL+" in it || "thumbnail" in it.lowercase() })
    }

    @Test fun `carousel at a scene's moment only holds photos published by then`() {
        val ht = Instant.parse("2026-12-03T20:49:53Z")
        val c = PhotoRules.carousel(photos2645324().filter { !it.published.isAfter(ht) })
        assertEquals(4782897L, c.first().id) // "Roberto De Zerbi, Spurs", 20:49:36
        assertTrue(c.all { !it.published.isAfter(ht) })
    }

    @Test fun `a goal's photo names the scorer and scores or celebrates, first after the goal`() {
        val all = photos2645324()
        val munizGoal = Instant.parse("2026-12-03T20:20:34Z")
        assertEquals(4782841L, PhotoRules.goalPhoto(all, muniz, munizGoal)?.id) // 20:23:02, the first of two
        val bergvallGoal = Instant.parse("2026-12-03T21:17:59Z")
        assertEquals(4782936L, PhotoRules.goalPhoto(all, bergvall, bergvallGoal)?.id) // 21:19:59
        // Without a goal time: the newest.
        assertEquals(4782956L, PhotoRules.goalPhoto(all, bergvall)?.id)
        // "Spurs' Lucas Bergvall heads at goal" (21:15:45) never counts; nor does "Rodrigo Muniz, Fulham".
        assertNull(PhotoRules.goalPhoto(all.filter { it.published.isBefore(Instant.parse("2026-12-03T21:19:30Z")) }, bergvall, bergvallGoal))
        // A goal later than every photo of that scorer has none yet (the Now card waits for it).
        assertNull(PhotoRules.goalPhoto(all, muniz, Instant.parse("2026-12-03T21:40:00Z")))
    }

    @Test fun `scorer names match whole words only`() {
        assertTrue(PhotoRules.namesScorer("Rodrigo Muniz scores for Fulham", muniz))
        assertTrue(PhotoRules.namesScorer("MUNIZ celebrates", muniz))
        assertFalse(PhotoRules.namesScorer("Munizinho scores", muniz))
        assertTrue(PhotoRules.celebrates("Lucas Bergvall celebrates"))
        assertFalse(PhotoRules.celebrates("Lucas Bergvall heads at goal"))
    }

    // ---- E6 videos -------------------------------------------------------------------------------------------

    private fun videos2645198() = sample<VideoPageDto>("plcontent/video_list_ref_match_2645198.json").content.mapNotNull(VideoRules::video)

    @Test fun `video items map with the HLS master, thumbnail, duration and references`() {
        val v = videos2645198()
        assertEquals(5, v.size)
        assertTrue(v.all { it.playable && it.streamUrl!!.startsWith("https://uksouth-2.av.mk.io/") && it.streamUrl!!.endsWith(".m3u8") })
        val fans = v.first { it.id == 4693246L }
        assertEquals("Watch: Hull fans REACT to goals against Man Utd", fans.title)
        assertEquals(17, fans.durationSeconds)
        assertEquals(listOf("88"), fans.clubIds)
        assertEquals(listOf("2645198"), fans.matchIds)
        assertTrue("content-format:video-playlist" in fans.tags)
        assertNotNull(fans.thumbnail)
    }

    @Test fun `stream url only from an https m3u8 in additionalInfo`() {
        fun info(s: String) = Json.parseToJsonElement(s)
        assertEquals("https://a.b/x/index.m3u8", VideoRules.streamOf(info("""{"mediaKindStreamingUrl":"https://a.b/x/index.m3u8"}""")))
        assertNull(VideoRules.streamOf(info("{}")))
        assertNull(VideoRules.streamOf(info("[]")))
        assertNull(VideoRules.streamOf(null))
        assertNull(VideoRules.streamOf(info("""{"mediaKindStreamingUrl":"http://a.b/x/index.m3u8"}""")))
        assertNull(VideoRules.streamOf(info("""{"mediaKindStreamingUrl":"https://a.b/x/video.mp4"}""")))
    }

    @Test fun `reaction videos are match-only, after kick-off, not FPL or compilations`() {
        val kickoff = Instant.parse("2026-08-22T11:30:00Z")
        val r = VideoRules.reactions(videos2645198(), "2645198", kickoff, Instant.parse("2026-08-26T12:00:00Z"))
        // The fans' reaction (one match). Out: the FPL lessons (series:fantasy, 5 matches), the opening-weekend goals
        // (10 matches) and the two pre-match interviews (before kick-off).
        assertEquals(listOf(4693246L), r.map { it.id })
        // Nothing published after the scene's moment.
        assertTrue(VideoRules.reactions(videos2645198(), "2645198", kickoff, Instant.parse("2026-08-22T13:20:00Z")).isEmpty())
    }

    @Test fun `at most two reactions, interviews first`() {
        val kickoff = Instant.parse("2026-08-20T00:00:00Z")
        val v = videos2645198()
        val r = VideoRules.reactions(v, "2645198", kickoff, Instant.parse("2026-08-26T12:00:00Z"))
        assertEquals(2, r.size)
        assertTrue(r.all { "series:interviews" in it.tags || "REACT" in it.title })
    }

    @Test fun `press conference needs the words, a club reference and the last 3 days`() {
        val v = videos2645198()
        val clubs = setOf("88", "1")
        val before = Instant.parse("2026-08-22T09:00:00Z")
        // The real pre-match interviews say "encouraged" and "buzzing", not "press conference": no tile.
        assertNull(VideoRules.pressConference(v, clubs, before))
        val renamed = v.map { if (it.id == 4690048L) it.copy(title = "Carrick's pre-Hull press conference") else it }
        assertEquals(4690048L, VideoRules.pressConference(renamed, clubs, before)?.id)
        assertNull(VideoRules.pressConference(renamed, setOf("6", "54"), before))
        assertNull(VideoRules.pressConference(renamed, clubs, Instant.parse("2026-08-20T19:32:27.354Z").plus(Duration.ofDays(3)).plusSeconds(1)))
        assertNull(VideoRules.pressConference(renamed.map { it.copy(streamUrl = null) }, clubs, before))
    }

    @Test fun `news mappers carry the stream url for videos only`() {
        val stories = sample<StoryPageDto>("plcontent/video_list_ref_match_2645198.json").content.mapNotNull(NewsRules::story)
        assertTrue(stories.isNotEmpty() && stories.all { it.streamUrl?.endsWith(".m3u8") == true })
        val items = sample<ContentPageDto>("plcontent/video_list_ref_match_2645198.json").content.mapNotNull(PlMappers::news)
        assertTrue(items.isNotEmpty() && items.all { it.streamUrl?.endsWith(".m3u8") == true })
        val text = sample<StoryPageDto>("plcontent/text_list_tag_match_report_2645323.json").content.mapNotNull(NewsRules::story)
        assertTrue(text.isNotEmpty() && text.all { it.streamUrl == null })
    }

    // ---- E5 venues -------------------------------------------------------------------------------------------

    @Test fun `venue maps name, city, capacity, opening year, medium photo and coordinates`() {
        val v = SportsDb.parseVenue(sample<VenuesDto>("thesportsdb/lookupvenue_16118.json").venues!!.first())!!
        assertEquals("16118", v.id)
        assertEquals("Tottenham Hotspur Stadium", v.name)
        assertEquals("London", v.city)
        assertEquals(62850, v.capacity)
        assertEquals(2019, v.opened)
        assertEquals("https://r2.thesportsdb.com/images/media/venue/thumb/pigyw41550061064.jpg/medium", v.photo)
        assertEquals(51.604444, v.lat!!, 1e-6)
        assertEquals(-0.066389, v.lon!!, 1e-6)
    }

    @Test fun `coordinates in degrees, minutes and seconds`() {
        val v = SportsDb.parseVenue(sample<VenuesDto>("thesportsdb/lookupvenue_16373_craven_cottage.json").venues!!.first())!!
        assertEquals("Craven Cottage", v.name)
        assertEquals("London", v.city) // "Fulham, London, England"
        assertEquals(1896, v.opened)
        assertEquals(51.475, v.lat!!, 1e-4)
        assertEquals(-0.221667, v.lon!!, 1e-4)
        assertNull(SportsDb.coordinates("somewhere"))
        assertNull(SportsDb.coordinates("0, 0"))
        assertEquals(53.4308 to -2.9608, SportsDb.coordinates("53.4308,-2.9608"))
    }

    @Test fun `the venue table matches sources §0 for all 20 clubs`() {
        val clubs = Json.parseToJsonElement(text("thesportsdb/pl_to_tsdb_clubs_20261203.json")).jsonObject["clubs"]!!.jsonArray
        assertEquals(20, clubs.size)
        val expected = clubs.associate { (it as JsonObject)["plTeamId"]!!.jsonPrimitive.content to it["tsdbVenueId"]!!.jsonPrimitive.content }
        assertEquals(expected, SportsDb.VENUES)
    }

    // ---- E7 weather ------------------------------------------------------------------------------------------

    private fun steps() = WeatherRules.steps(sample<ForecastDto>("metno/locationforecast_compact_tottenham-hotspur-stadium_20261203T2210Z_trimmed.json"))

    @Test fun `forecast step at kick-off with temperature, words and wind in km per hour`() {
        val s = steps()
        assertEquals(20, s.size)
        val first = WeatherRules.atKickoff(s, Instant.parse("2026-12-03T22:00:00Z"))!!
        assertEquals(10, first.temperatureC)
        assertEquals("cloudy", first.words)
        assertEquals(9, first.windKmh) // 2.6 m/s
        assertEquals("Forecast at kick-off · 10° · cloudy · wind 9 km/h", first.line)
        // A 22:30 kick-off reads the 22:00 step (the hour it starts in).
        assertEquals(Instant.parse("2026-12-03T22:00:00Z"), WeatherRules.atKickoff(s, Instant.parse("2026-12-03T22:30:00Z"))!!.at)
        // 16:30 on Sunday: the 6-hourly steps (12:00, 18:00); 18:00 is within 90 min.
        assertEquals(Instant.parse("2026-12-06T18:00:00Z"), WeatherRules.atKickoff(s, Instant.parse("2026-12-06T16:30:00Z"))!!.at)
        // Nothing near: no line.
        assertNull(WeatherRules.atKickoff(s, Instant.parse("2026-12-05T12:00:00Z")))
    }

    @Test fun `weather shows within 48 hours and is dropped at kick-off`() {
        val ko = Instant.parse("2026-12-03T20:00:00Z")
        assertTrue(WeatherRules.shows(ko.minus(Duration.ofHours(48)), ko))
        assertTrue(WeatherRules.shows(ko.minusSeconds(1), ko))
        assertFalse(WeatherRules.shows(ko.minus(Duration.ofHours(48)).minusSeconds(1), ko))
        assertFalse(WeatherRules.shows(ko, ko))
        assertFalse(WeatherRules.shows(ko.plusSeconds(60), ko))
    }

    @Test fun `MET symbols in words`() {
        assertEquals("light rain", WeatherRules.words("lightrain"))
        assertEquals("partly cloudy", WeatherRules.words("partlycloudy_night"))
        assertEquals("clear sky", WeatherRules.words("clearsky_day"))
        assertEquals("heavy rain showers and thunder", WeatherRules.words("heavyrainshowersandthunder_day"))
        assertEquals("light sleet showers and thunder", WeatherRules.words("lightssleetshowersandthunder_night"))
        assertEquals("light sleet", WeatherRules.words("lightsleet"))
        assertEquals("snow showers", WeatherRules.words("snowshowers_polartwilight"))
        assertEquals("fog", WeatherRules.words("fog"))
        assertNull(WeatherRules.words("sandstorm"))
        assertNull(WeatherRules.words(null))
    }

    @Test fun `coordinates are sent with at most 4 decimals`() {
        assertEquals("51.6044", WeatherRules.coord(51.604444))
        assertEquals("-0.0664", WeatherRules.coord(-0.066389))
        assertEquals("51.475", WeatherRules.coord(51.475))
        assertEquals("-0.2217", WeatherRules.coord(-0.221667))
    }

    // ---- Clients: generic User-Agent, never throw, replay names ----------------------------------------------

    private class Fake(private val answer: (okhttp3.Request) -> Pair<Int, String>) : Interceptor {
        val seen = CopyOnWriteArrayList<okhttp3.Request>()
        override fun intercept(chain: Interceptor.Chain): Response {
            val r = chain.request()
            seen += r
            val (code, body) = answer(r)
            return Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(code).message("x")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }
    }

    private fun client(fake: Fake) = OkHttpClient.Builder().addInterceptor(fake).build()

    @Test fun `clients read the samples through OkHttp with the generic User-Agent`() = runBlocking {
        val fake = Fake { r ->
            200 to when (r.url.host) {
                SportsDb.HOST -> text("thesportsdb/lookupvenue_16118.json")
                MetNo.HOST -> text("metno/locationforecast_compact_tottenham-hotspur-stadium_20261203T2210Z_trimmed.json")
                else -> if ("/photo/" in r.url.encodedPath) text("plcontent/photo_list_ref_match_2645198_trimmed.json")
                else text("plcontent/video_list_ref_match_2645198.json")
            }
        }
        val http = client(fake)
        val now = Instant.parse("2026-12-03T22:10:00Z")
        val venue = SportsDb(http, { now }).venueOfClub("6")!!
        assertEquals("Tottenham Hotspur Stadium", venue.name)
        val f = MetNo(http, { now }).atKickoff(venue.lat!!, venue.lon!!, Instant.parse("2026-12-03T23:00:00Z"))!!
        assertEquals(Instant.parse("2026-12-03T23:00:00Z"), f.at)
        assertEquals(6, PlPhotos(http, { now }).forMatch("2645198")!!.size)
        assertEquals(5, PlVideos(http, { now }).forMatch("2645198")!!.size)
        assertTrue(fake.seen.all { it.header("User-Agent") == MediaHttp.USER_AGENT })
        val met = fake.seen.first { it.url.host == MetNo.HOST }.url
        assertEquals("51.6044", met.queryParameter("lat"))
        assertEquals("-0.0664", met.queryParameter("lon"))
        val photo = fake.seen.first { "/photo/" in it.url.encodedPath }
        assertEquals("SDP_FOOTBALL_MATCH:2645198", photo.url.queryParameter("references"))
        assertEquals(PlApi.ORIGIN, photo.header("Origin"))
        // No club in the table, no call.
        val calls = fake.seen.size
        assertNull(SportsDb(http, { now }).venueOfClub("999"))
        assertEquals(calls, fake.seen.size)
    }

    @Test fun `weather outside the window makes no call`() = runBlocking {
        val fake = Fake { 200 to "{}" }
        val ko = Instant.parse("2026-12-03T20:00:00Z")
        assertNull(MetNo(client(fake), { ko.plusSeconds(1) }).atKickoff(51.6, -0.07, ko))
        assertNull(MetNo(client(fake), { ko.minus(Duration.ofHours(50)) }).atKickoff(51.6, -0.07, ko))
        assertTrue(fake.seen.isEmpty())
    }

    @Test fun `a failing source is null, never an exception, and is paused after 3 failures`() = runBlocking {
        val fake = Fake { 500 to "oops" }
        val http = client(fake)
        val now = Instant.parse("2026-12-03T20:00:00Z")
        assertNull(SportsDb(http, { now }).venue("16118"))
        val photos = PlPhotos(http, { now })
        repeat(5) { assertNull(photos.forMatch("2645324")) }
        assertEquals(1 + 3, fake.seen.size) // one venue call, then 3 photo calls before the breaker opens
        val garbage = Fake { 200 to "<html>not json</html>" }
        assertNull(PlVideos(client(garbage), { now }).forClub("6"))
        assertNull(MetNo(client(garbage), { now }).atKickoff(51.6, -0.07, now.plusSeconds(3600)))
    }

    @Test fun `replay names the media hosts' calls`() {
        assertEquals("tsdb_lookupvenue@id=16118", Replay.key("https://www.thesportsdb.com/api/v1/json/123/lookupvenue.php?id=16118".toHttpUrl()))
        assertEquals(
            "metno_compact@lat=51.6044&lon=-0.0664",
            Replay.key("https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=51.6044&lon=-0.0664".toHttpUrl()),
        )
        assertEquals(
            "content_photo_EN@pageSize=30&page=1&references=SDP_FOOTBALL_MATCH-2645324",
            Replay.key("https://footballapi.pulselive.com/content/premierleague/photo/EN/?pageSize=30&page=1&references=SDP_FOOTBALL_MATCH:2645324".toHttpUrl()),
        )
        assertNull(Replay.key("https://r2.thesportsdb.com/images/media/venue/thumb/pigyw41550061064.jpg/medium".toHttpUrl()))
    }
}
