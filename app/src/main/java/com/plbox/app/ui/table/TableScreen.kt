package com.plbox.app.ui.table

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.plbox.app.PlboxApp
import com.plbox.app.data.Settings
import com.plbox.app.data.model.StandingRow
import com.plbox.app.data.model.Zone
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.Loading
import com.plbox.app.ui.theme.Pl
import com.plbox.app.ui.theme.score
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class TableViewModel(private val app: PlboxApp) : ViewModel() {
    data class State(val rows: List<StandingRow> = emptyList(), val loading: Boolean = true, val refreshing: Boolean = false, val error: String? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    init { load(false) }

    fun refresh() = load(true)

    private fun load(force: Boolean) = viewModelScope.launch {
        _state.update { it.copy(refreshing = force) }
        runCatching { app.repository.standings(force) }
            .onSuccess { rows -> _state.update { it.copy(rows = rows, loading = false, refreshing = false, error = null) } }
            .onFailure { e -> _state.update { it.copy(loading = false, refreshing = false, error = e.message ?: "Network error") } }
    }
}

private val ucl = Color(0xFF2E6BFF)
private val uel = Color(0xFFFF8A00)
private val uecl = Color(0xFF00A88E)

@Composable
private fun zoneColor(z: Zone): Color? = when (z) {
    Zone.ChampionsLeague -> ucl
    Zone.EuropaLeague -> uel
    Zone.ConferenceLeague -> uecl
    Zone.Relegation -> Pl.colors.live
    Zone.None -> null
}

@Composable
fun TableScreen(vm: TableViewModel, settings: Settings) {
    val state by vm.state.collectAsStateWithLifecycle()
    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
            item {
                Column(Modifier.padding(start = 8.dp, top = 24.dp, bottom = 16.dp)) {
                    Text("Premier League", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Table", style = MaterialTheme.typography.displayMedium)
                }
            }
            when {
                state.loading -> item { Loading() }
                state.error != null && state.rows.isEmpty() -> item { ErrorCard(state.error!!, vm::refresh) }
                else -> {
                    item { Header() }
                    itemsIndexed(state.rows, key = { _, r -> r.club.id }) { i, r ->
                        val prevZone = state.rows.getOrNull(i - 1)?.zone
                        if (i > 0 && prevZone != r.zone) Spacer(Modifier.height(6.dp))
                        TableRow(r, i, state.rows, mine = r.club.id in settings.followed)
                    }
                    item { Legend(state.rows) }
                }
            }
        }
    }
}

@Composable
private fun Header() {
    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val c = MaterialTheme.colorScheme.onSurfaceVariant
        val st = MaterialTheme.typography.labelMedium
        Text("Club", style = st, color = c, modifier = Modifier.weight(1f).padding(start = 30.dp))
        listOf("Played" to 52.dp, "GD" to 44.dp, "Pts" to 44.dp).forEach { (t, w) ->
            Text(t, style = st, color = c, textAlign = TextAlign.End, modifier = Modifier.width(w))
        }
    }
}

@Composable
private fun TableRow(r: StandingRow, i: Int, rows: List<StandingRow>, mine: Boolean) {
    // Rows group visually by zone: rounded ends where the zone starts and stops.
    val zoneStart = i == 0 || rows[i - 1].zone != r.zone
    val zoneEnd = i == rows.lastIndex || rows[i + 1].zone != r.zone
    val big = 22.dp
    val small = 6.dp
    val shape = RoundedCornerShape(
        topStart = if (zoneStart) big else small, topEnd = if (zoneStart) big else small,
        bottomStart = if (zoneEnd) big else small, bottomEnd = if (zoneEnd) big else small,
    )
    val zc = zoneColor(r.zone)
    Surface(
        shape = shape,
        color = if (mine) MaterialTheme.colorScheme.primaryContainer else Pl.colors.card,
        modifier = Modifier.padding(vertical = 1.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(18.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                if (zc != null) Box(Modifier.size(4.dp, 24.dp).clip(RoundedCornerShape(2.dp)).background(zc))
            }
            if (r.rank == 1) {
                Box(Modifier.size(28.dp).clip(MaterialShapes.Sunny.toShape()).background(Pl.colors.volt), contentAlignment = Alignment.Center) {
                    Text("1", style = score(15), color = Pl.colors.onVolt)
                }
            } else {
                Text("${r.rank}", style = score(17), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(28.dp))
            }
            Spacer(Modifier.width(8.dp))
            ClubCrest(r.club, 26.dp)
            Spacer(Modifier.width(10.dp))
            Text(r.club.shortName, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            val num = score(17)
            val dim = MaterialTheme.colorScheme.onSurfaceVariant
            Text("${r.played}", style = num, color = dim, textAlign = TextAlign.End, modifier = Modifier.width(52.dp))
            Text(Format.signed(r.goalDifference), style = num, color = dim, textAlign = TextAlign.End, modifier = Modifier.width(44.dp))
            Text("${r.points}", style = score(20), textAlign = TextAlign.End, modifier = Modifier.width(44.dp))
        }
    }
}

@Composable
private fun Legend(rows: List<StandingRow>) {
    val zones = rows.filter { it.zone != Zone.None }.distinctBy { it.zone }
    if (zones.isEmpty()) return
    Column(Modifier.padding(start = 12.dp, top = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        zones.forEach { r ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(zoneColor(r.zone) ?: Color.Transparent))
                Spacer(Modifier.width(10.dp))
                Text(r.zoneLabel ?: r.zone.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
