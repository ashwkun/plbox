package com.plbox.app.ui.fixtures

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.plbox.app.PlboxApp
import com.plbox.app.data.Round
import com.plbox.app.data.Rounds
import com.plbox.app.data.Settings
import com.plbox.app.data.model.Match
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.Loading
import com.plbox.app.ui.components.groupShape
import com.plbox.app.ui.match.MatchRow
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class FixturesViewModel(private val app: PlboxApp) : ViewModel() {
    data class State(
        val rounds: List<Round> = emptyList(),
        val index: Int = -1,
        val matches: List<Match> = emptyList(),
        val loading: Boolean = true,
        val refreshing: Boolean = false,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    private var job: Job? = null

    init {
        viewModelScope.launch {
            runCatching { Rounds.cluster(app.repository.matchDays()) }
                .onSuccess { rounds ->
                    val i = Rounds.currentIndex(rounds, app.repository.feedToday())
                    _state.update { it.copy(rounds = rounds, index = i) }
                    show(i)
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message ?: "Network error") } }
        }
    }

    fun step(delta: Int) {
        val s = _state.value
        val i = (s.index + delta).coerceIn(0, (s.rounds.size - 1).coerceAtLeast(0))
        if (i != s.index) show(i)
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(refreshing = true) }
            load(_state.value.index, force = true)
            _state.update { it.copy(refreshing = false) }
        }
    }

    private fun show(i: Int) {
        job?.cancel()
        _state.update { it.copy(index = i, loading = true, matches = emptyList()) }
        job = viewModelScope.launch {
            while (isActive) {
                load(i, force = false)
                delay(if (_state.value.matches.any { it.isLive }) 20_000 else 120_000)
            }
        }
    }

    private suspend fun load(i: Int, force: Boolean) {
        val round = _state.value.rounds.getOrNull(i) ?: return
        runCatching { app.repository.days(round.days, force).values.flatten().distinctBy { it.id }.sortedBy { it.kickoff } }
            .onSuccess { list -> _state.update { if (it.index == i) it.copy(matches = list, loading = false, error = null) else it } }
            .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
    }
}

@Composable
fun FixturesScreen(vm: FixturesViewModel, settings: Settings, onMatch: (String) -> Unit, onBell: (String) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    var mineOnly by rememberSaveable { mutableStateOf(false) }
    val round = state.rounds.getOrNull(state.index)
    val shown = state.matches.filter { !mineOnly || it.home.club.id in settings.followed || it.away.club.id in settings.followed }
    val byDay = shown.groupBy { Format.localDate(it.kickoff) }.toSortedMap()

    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.padding(start = 20.dp, end = 12.dp, top = 24.dp, bottom = 8.dp)) {
                    Text(round?.let { "Round ${state.index + 1} of ${state.rounds.size}" }.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(round?.label() ?: "Fixtures", style = MaterialTheme.typography.displaySmall, modifier = Modifier.weight(1f))
                        FilledTonalIconButton(
                            onClick = { vm.step(-1) }, enabled = state.index > 0,
                            shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(48.dp),
                        ) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous round") }
                        Spacer(Modifier.width(4.dp))
                        FilledTonalIconButton(
                            onClick = { vm.step(1) }, enabled = state.index < state.rounds.lastIndex,
                            shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(48.dp),
                        ) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next round") }
                    }
                }
            }
            if (settings.followed.isNotEmpty()) {
                item {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ToggleButton(
                            checked = !mineOnly, onCheckedChange = { mineOnly = false },
                            colors = ToggleButtonDefaults.colors(checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer, checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer),
                        ) { Text("All matches") }
                        ToggleButton(
                            checked = mineOnly, onCheckedChange = { mineOnly = true },
                            colors = ToggleButtonDefaults.colors(checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer, checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer),
                        ) { Text("My clubs") }
                    }
                }
            }
            when {
                state.loading && state.matches.isEmpty() -> item { Loading() }
                state.error != null && state.matches.isEmpty() -> item { ErrorCard(state.error!!, vm::refresh) }
                byDay.isEmpty() -> item {
                    Text(
                        if (mineOnly) "Your clubs don't play in this round." else "No matches.",
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                    )
                }
                else -> byDay.forEach { (day, games) ->
                    item(key = "d$day") {
                        Text(
                            Format.dayLabel(day), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 8.dp),
                        )
                    }
                    itemsIndexed(games, key = { _, m -> m.id }) { i, m ->
                        MatchRow(
                            m, settings, onClick = { onMatch(m.id) }, onBell = { onBell(m.id) },
                            shape = groupShape(i, games.size),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 1.dp).animateItem(),
                        )
                    }
                }
            }
        }
    }
}
