package com.plbox.app.ui

import com.plbox.app.model.AppClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger

/**
 * "Everything on screen is stale": bumped when a debug replay scene starts or stops (`plbox://debug/replay/…`),
 * after [AppClock] has moved and the League has been replaced. Every live [FeedViewModel] then reloads all its
 * feeds (forced), and clocks ([clockTicks]) re-read the time at once, so no screen mixes two scenes. Never moves
 * in normal use.
 */
object Reload {
    private val _epoch = MutableStateFlow(0)
    val epoch: StateFlow<Int> = _epoch

    /** Reloads started by [all] that haven't finished (for the replay's "scene ready" signal). */
    internal val pending = AtomicInteger()
    val busy: Boolean get() = pending.get() > 0

    fun all() = _epoch.update { it + 1 }
}

/** [AppClock.now] every [every], and again at once whenever [Reload] fires (a replay scene moved the clock). */
@OptIn(ExperimentalCoroutinesApi::class)
fun clockTicks(every: Duration = Duration.ofSeconds(30)): Flow<Instant> = Reload.epoch.flatMapLatest {
    flow { while (true) { emit(AppClock.now()); delay(every.toMillis()) } }
}
