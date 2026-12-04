package com.plbox.app.live

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The match the Match centre is showing while it is resumed (set by `MatchScreen`, cleared on pause). The screen
 * already shows that match's goals, red cards and penalties, with its own in-app goal banner, so [AlertEngine]
 * posts those alerts silently, without a heads-up; the notifications still land in the shade.
 */
object VisibleMatch {
    private val current = MutableStateFlow<String?>(null)
    val id: StateFlow<String?> = current.asStateFlow()

    fun show(matchId: String) {
        current.value = matchId
    }

    /** Clears [matchId] only if it is still the one shown (a newer screen may have taken over). */
    fun hide(matchId: String) {
        current.compareAndSet(matchId, null)
    }

    fun shows(matchId: String): Boolean = current.value == matchId
}
