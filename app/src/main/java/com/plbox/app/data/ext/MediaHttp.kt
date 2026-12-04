package com.plbox.app.data.ext

import com.plbox.app.data.pl.PlApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared plumbing for the media enrichments (content.md "Fourth update", E4–E7): PL photos and videos, TheSportsDB
 * venues and MET Norway forecasts. The rules are FPL's (principle 10): every call goes through the app's OkHttp
 * client (so replay scenes serve it), is cached by its client, is time-limited and **never throws**. A failure is
 * null, and the block it would have filled is simply absent.
 *
 * Requests carry only the generic [USER_AGENT] (MET Norway requires an identifying one) and never personal data.
 */
internal object MediaHttp {
    /** The app's generic User-Agent: no personal details (sources.md "How to fetch"). */
    const val USER_AGENT = "plbox/1.0 (personal app)"

    /** One whole call, connect to parse. */
    const val TIMEOUT_MS = 8_000L

    /** Runs [block] with a time limit; any failure is null (cancellation still propagates). */
    suspend fun <T> attempt(block: suspend () -> T?): T? = try {
        withTimeoutOrNull(TIMEOUT_MS) { block() }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** A successful response's text, with what caching needs. [notModified] when the server answered 304. */
    class Fetched(val body: String, val expires: Instant?, val lastModified: String?, val notModified: Boolean = false)

    /**
     * GET [url] as JSON. [ifModifiedSince] is sent when given (MET Norway asks for it). Throws on any HTTP error;
     * callers wrap it in [attempt].
     */
    suspend fun get(
        http: OkHttpClient,
        url: HttpUrl,
        headers: Map<String, String> = emptyMap(),
        ifModifiedSince: String? = null,
    ): Fetched = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .apply {
                headers.forEach { (k, v) -> header(k, v) }
                ifModifiedSince?.let { header("If-Modified-Since", it) }
            }
            .build()
        http.newCall(request).execute().use { r ->
            if (r.code == 304) return@use Fetched("", httpDate(r.header("Expires")), r.header("Last-Modified") ?: ifModifiedSince, notModified = true)
            if (!r.isSuccessful) throw IOException("${url.host} ${r.code} for ${url.encodedPath}")
            Fetched(r.body.string(), httpDate(r.header("Expires")), r.header("Last-Modified"))
        }
    }

    /** [get] and decode with the app's lenient JSON (unknown keys ignored, every field optional). */
    suspend inline fun <reified T> json(http: OkHttpClient, url: HttpUrl, headers: Map<String, String> = emptyMap()): T =
        PlApi.json.decodeFromString<T>(get(http, url, headers).body)

    /** An RFC 1123 HTTP date ("Thu, 03 Dec 2026 22:41:12 GMT"), or null. */
    fun httpDate(s: String?): Instant? =
        s?.let { runCatching { ZonedDateTime.parse(it, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant() }.getOrNull() }
}

/**
 * A per-host circuit breaker (sources.md "How to fetch"): after [limit] failures in a row a host is skipped for
 * [pause], so a dead source costs nothing while screens poll. One per client instance.
 */
internal class HostBreaker(
    private val clock: () -> Instant,
    private val limit: Int = 3,
    private val pause: Duration = Duration.ofMinutes(30),
) {
    private class State(var failures: Int = 0, var openUntil: Instant? = null)

    private val hosts = ConcurrentHashMap<String, State>()

    fun open(host: String): Boolean = hosts[host]?.openUntil?.let { clock().isBefore(it) } ?: false

    /** Runs [block] unless [host] is paused; counts a null result as a failure. */
    suspend fun <T> guard(host: String, block: suspend () -> T?): T? {
        if (open(host)) return null
        val value = block()
        val s = hosts.getOrPut(host) { State() }
        synchronized(s) {
            if (value == null) {
                s.failures++
                if (s.failures >= limit) {
                    s.openUntil = clock().plus(pause)
                    s.failures = 0
                }
            } else {
                s.failures = 0
                s.openUntil = null
            }
        }
        return value
    }
}
