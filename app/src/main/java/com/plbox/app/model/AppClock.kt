package com.plbox.app.model

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The app's idea of "now". Normally the wall clock; a debug replay shifts it to the moment a
 * scene was recorded, so countdowns, "Today" and live clocks read as they did then.
 * Everything in the UI and data layers asks this instead of [Instant.now].
 */
object AppClock {
    @Volatile var offset: Duration = Duration.ZERO

    fun now(): Instant = Instant.now().plus(offset)
    fun today(zone: ZoneId = ZoneId.systemDefault()): LocalDate = now().atZone(zone).toLocalDate()

    /** Pretend it is [at] from now on (time keeps running). */
    fun pin(at: Instant) {
        offset = Duration.between(Instant.now(), at)
    }

    fun reset() {
        offset = Duration.ZERO
    }
}
