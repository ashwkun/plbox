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
 * (e.g. every 20 seconds while a match is live). Call [start] when the screen resumes and [stop]
 * when it pauses; [refresh] for pull-to-refresh.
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

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            var force = false
            while (isActive) {
                fetch(force)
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
            _state.update { it.copy(value = v, loading = false, error = null, updatedAt = com.plbox.app.model.AppClock.now()) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(loading = false, error = friendly(e)) }
        }
    }

    private fun friendly(e: Exception): String = when (e) {
        is java.net.UnknownHostException, is java.net.ConnectException -> "You're offline"
        is java.net.SocketTimeoutException -> "The Premier League isn't answering"
        else -> e.message ?: "Something went wrong"
    }
}

/**
 * A screen's [FeedViewModel], scoped to its back-stack entry and polling only while the screen is resumed.
 * [key] separates instances of the same type (e.g. one per match id).
 */
@androidx.compose.runtime.Composable
inline fun <reified VM : FeedViewModel> feedViewModel(key: String? = null, noinline create: () -> VM): VM {
    val vm = androidx.lifecycle.viewmodel.compose.viewModel(key = key) { create() }
    androidx.lifecycle.compose.LifecycleResumeEffect(vm) {
        vm.resume()
        onPauseOrDispose { vm.pause() }
    }
    return vm
}
