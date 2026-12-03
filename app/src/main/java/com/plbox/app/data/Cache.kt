package com.plbox.app.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * An in-memory cache whose entries live for a [ttl] that depends on the value (null = forever).
 * Loads are de-duplicated per key; when a refresh fails the last good value is served (offline,
 * design.md 0.2.5) and [lastGood] says when it was fetched.
 */
class TtlCache<K : Any, V>(private val clock: () -> Instant, private val ttl: (V) -> Duration?) {
    private inner class Entry(val value: V, val at: Instant) {
        fun fresh(): Boolean = ttl(value)?.let { clock().isBefore(at.plus(it)) } ?: true
    }

    private val entries = ConcurrentHashMap<K, Entry>()
    private val locks = ConcurrentHashMap<K, Mutex>()

    fun peek(key: K): V? = entries[key]?.value

    /** When the value for [key] was last fetched successfully. */
    fun lastGood(key: K): Instant? = entries[key]?.at

    fun put(key: K, value: V) {
        entries[key] = Entry(value, clock())
    }

    suspend fun get(key: K, force: Boolean = false, load: suspend () -> V): V {
        if (!force) entries[key]?.takeIf { it.fresh() }?.let { return it.value }
        return locks.getOrPut(key) { Mutex() }.withLock {
            if (!force) entries[key]?.takeIf { it.fresh() }?.let { return@withLock it.value }
            val value = try {
                load()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                entries[key]?.value ?: throw e
            }
            entries[key] = Entry(value, clock())
            value
        }
    }
}
