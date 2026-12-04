package com.plbox.app.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Duration

/** What a screen shows for one piece of remote data. */
data class Load<T>(
    val value: T? = null,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
    /** When [value] was last loaded successfully (for "Offline · showing 14:02"). */
    val updatedAt: java.time.Instant? = null,
) {
    /** A value is on screen but the last refresh failed: show it under a StaleBanner. */
    val stale get() = value != null && error != null
    /** Nothing to show yet and nothing coming: show the error. */
    val failed get() = value == null && !loading && error != null
}

/**
 * Loads a value, keeps it while the screen is visible, and re-polls on its own schedule
 * (e.g. every 20 seconds while a match is live). [prime] loads once as soon as the screen is composed (so detail
 * data arrives during the enter transition, not after it); [start] polls while the screen is resumed and [stop]
 * stops when it pauses; [refresh] for pull-to-refresh.
 *
 * A poll that returns a value equal to the one on screen emits nothing, so a 20 s poll of an unchanged
 * matchweek recomposes nothing. [Load.updatedAt] is still right whenever it is shown (it is set from the last
 * successful poll when an error lands).
 */
class Feed<T>(
    private val scope: CoroutineScope,
    /** Re-poll interval for a value, or null to load once. */
    private val every: (T) -> Duration? = { null },
    private val load: suspend (force: Boolean) -> T,
) {
    private val _state = MutableStateFlow(Load<T>())
    val state: StateFlow<Load<T>> = _state
    private var job: Job? = null
    private var primer: Job? = null
    @Volatile private var lastSuccess: java.time.Instant? = null

    /** Load once if nothing is loaded or loading yet (no polling). Safe to call on every composition. */
    fun prime() {
        if (job?.isActive == true || primer?.isActive == true || _state.value.value != null) return
        primer = scope.launch { fetch(force = false) }
    }

    fun start() {
        if (job?.isActive == true) return
        val primed = primer
        primer = null
        job = scope.launch {
            primed?.join()
            // A primer that just loaded counts as this resume's fetch; later resumes fetch (cache-respecting).
            var skip = primed != null && _state.value.value != null && _state.value.error == null
            var force = false
            while (isActive) {
                if (!skip) fetch(force)
                skip = false
                val wait = _state.value.value?.let(every) ?: break
                delay(wait.toMillis())
                force = true
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    /** A forced load without the refreshing flag (a replay scene change, [Reload]); counted in [Reload.pending]. */
    fun reload() {
        Reload.pending.incrementAndGet()
        scope.launch {
            try { fetch(force = true) } finally { Reload.pending.decrementAndGet() }
        }
    }

    fun refresh() {
        scope.launch {
            _state.update { it.copy(refreshing = true) }
            fetch(force = true)
            _state.update { it.copy(refreshing = false) }
        }
    }

    private suspend fun fetch(force: Boolean) {
        try {
            val v = load(force)
            val now = com.plbox.app.model.AppClock.now()
            lastSuccess = now
            _state.update {
                // Same value, nothing pending: leave the state alone so nothing recomposes.
                if (it.value == v && !it.loading && it.error == null) it
                else it.copy(value = v, loading = false, error = null, updatedAt = now)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(loading = false, error = friendly(e), updatedAt = lastSuccess ?: it.updatedAt) }
        }
    }

    private fun friendly(e: Exception): String = when (e) {
        is java.net.UnknownHostException, is java.net.ConnectException -> "You're offline"
        is java.net.SocketTimeoutException -> "The Premier League isn't answering"
        else -> e.message ?: "Something went wrong"
    }
}

/**
 * A screen's [FeedViewModel], scoped to its back-stack entry. Its feeds load once as soon as the screen is
 * composed (during the enter transition, so headers have data on their first frames) and poll only while the
 * screen is resumed. [key] separates instances of the same type (e.g. one per match id).
 */
@androidx.compose.runtime.Composable
inline fun <reified VM : FeedViewModel> feedViewModel(key: String? = null, noinline create: () -> VM): VM {
    val vm = androidx.lifecycle.viewmodel.compose.viewModel(key = key) { create() }
    androidx.compose.runtime.remember(vm) { vm.prime(); Unit }
    androidx.lifecycle.compose.LifecycleResumeEffect(vm) {
        vm.resume()
        onPauseOrDispose { vm.pause() }
    }
    return vm
}
