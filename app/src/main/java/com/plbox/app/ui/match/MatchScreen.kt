package com.plbox.app.ui.match

import android.app.Activity
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.plbox.app.PlboxApp
import com.plbox.app.data.Mappers
import com.plbox.app.data.Settings
import com.plbox.app.data.model.EventKind
import com.plbox.app.data.model.Lineup
import com.plbox.app.data.model.LineupPlayer
import com.plbox.app.data.model.Match
import com.plbox.app.data.model.MatchDetail
import com.plbox.app.data.model.MatchEvent
import com.plbox.app.data.model.MatchState
import com.plbox.app.data.model.Side
import com.plbox.app.data.model.TeamStat
import com.plbox.app.data.model.shortPlayer
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.BellButton
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.LiveDot
import com.plbox.app.ui.components.Loading
import com.plbox.app.ui.components.SpinningShape
import com.plbox.app.ui.components.color
import com.plbox.app.ui.theme.score
import com.plbox.app.ui.theme.seededDarkScheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class MatchViewModel(private val app: PlboxApp, private val id: String) : ViewModel() {
    data class State(val match: Match? = null, val detail: MatchDetail? = null, val error: String? = null)

    private val _state = MutableStateFlow(State(match = app.repository.cachedMatch(id)))
    val state: StateFlow<State> = _state

    init {
        viewModelScope.launch {
            while (isActive) {
                runCatching { app.repository.detail(id) }
                    .onSuccess { d -> _state.update { it.copy(detail = d, match = d?.match ?: it.match, error = null) } }
                    .onFailure { e -> _state.update { it.copy(error = e.message ?: "Network error") } }
                val m = _state.value.match
                delay(if (m != null && (m.isLive || m.state == MatchState.Scheduled)) 20_000 else 120_000)
            }
        }
    }

    fun retry() = viewModelScope.launch {
        runCatching { app.repository.detail(id, force = true) }
            .onSuccess { d -> _state.update { it.copy(detail = d, match = d?.match ?: it.match, error = null) } }
    }
}

private enum class Tab(val label: String) { Moments("Moments"), Stats("Stats"), Lineups("Line-ups") }

@Composable
fun MatchScreen(vm: MatchViewModel, settings: Settings, onBack: () -> Unit, onBell: (String) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val match = state.match
    val seed = match?.home?.club?.palette?.field?.color() ?: Color(0xFF5A2BD6)
    LightStatusBarIcons(false)

    MaterialTheme(colorScheme = seededDarkScheme(seed), typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        Surface(color = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface, modifier = Modifier.fillMaxSize()) {
            var tab by rememberSaveable { mutableStateOf(Tab.Moments) }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
                item {
                    Row(
                        Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalIconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            match?.let { "${Format.dayLabel(Format.localDate(it.kickoff))} · ${Format.time(it.kickoff)}" }.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        if (match != null && !match.isFinished) {
                            val followed = match.home.club.id in settings.followed || match.away.club.id in settings.followed
                            BellButton(
                                on = settings.watches(match.id, match.home.club.id, match.away.club.id),
                                label = "Alerts for this match",
                                onToggle = { if (!followed) onBell(match.id) },
                                onDark = true,
                            )
                        }
                    }
                }
                if (match == null) {
                    item { if (state.error != null) ErrorCard(state.error!!, { vm.retry() }) else Loading() }
                    return@LazyColumn
                }
                item { ScoreBlock(match, Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) }
                item { MatchStory(match, state.detail, Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) }
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    ) {
                        Tab.entries.forEachIndexed { i, t ->
                            ToggleButton(
                                checked = tab == t,
                                onCheckedChange = { tab = t },
                                shapes = when (i) {
                                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    Tab.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                },
                                colors = ToggleButtonDefaults.colors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    checkedContainerColor = MaterialTheme.colorScheme.primary,
                                    checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier.weight(1f).height(52.dp),
                            ) {
                                Text(t.label, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                item {
                    AnimatedContent(tab, label = "tab") { t ->
                        Column(Modifier.padding(horizontal = 12.dp)) {
                            val d = state.detail
                            when {
                                d == null -> Loading()
                                t == Tab.Moments -> Moments(d)
                                t == Tab.Stats -> Stats(d)
                                else -> Lineups(d)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LightStatusBarIcons(light: Boolean) {
    val view = LocalView.current
    val activity = LocalContext.current as? Activity ?: return
    DisposableEffect(light) {
        val controller = WindowCompat.getInsetsController(activity.window, view)
        val before = controller.isAppearanceLightStatusBars
        controller.isAppearanceLightStatusBars = light
        onDispose { controller.isAppearanceLightStatusBars = before }
    }
}

// ---- Score block ----

@Composable
private fun ScoreBlock(m: Match, modifier: Modifier) {
    Box(modifier.fillMaxWidth().height(330.dp)) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SidePanel(m, m.home, RoundedCornerShape(44.dp, 10.dp, 10.dp, 44.dp), Alignment.Start, Modifier.weight(1f))
            SidePanel(m, m.away, RoundedCornerShape(10.dp, 44.dp, 44.dp, 10.dp), Alignment.End, Modifier.weight(1f))
        }
        Column(
            Modifier.align(Alignment.Center).offset(y = (-4).dp)
                .clip(RoundedCornerShape(40.dp)).background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StatusPill(m)
            Text(
                if (m.home.score == null) Format.time(m.kickoff) else "${m.home.score}–${m.away.score}",
                style = score(if (m.home.score == null) 52 else 68), color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun StatusPill(m: Match) {
    val (bg, fg, text) = when (m.state) {
        MatchState.Live -> Triple(Color(0xFFD7103F), Color.White, m.clock ?: "Live")
        MatchState.HalfTime -> Triple(Color(0xFFD7103F), Color.White, "Half-time")
        MatchState.FullTime -> Triple(Color(0xFFD8FF45), Color(0xFF1A2200), "Full time")
        MatchState.Postponed -> Triple(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurface, "Postponed")
        MatchState.Scheduled -> Triple(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurface, "Kick-off")
    }
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).background(bg).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (m.isLive) {
            LiveDot(Color.White, 6.dp)
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.labelMedium, color = fg)
    }
}

@Composable
private fun SidePanel(m: Match, side: Side, shape: RoundedCornerShape, align: Alignment.Horizontal, modifier: Modifier) {
    val p = side.club.palette
    val bg = p.field.color()
    val fg = p.onField.color()
    Box(modifier.fillMaxHeight().clip(shape).background(bg)) {
        SpinningShape(
            MaterialShapes.Cookie9Sided.toShape(), lerp(bg, Color.Black, 0.12f), 220.dp,
            if (align == Alignment.Start) Alignment.BottomStart else Alignment.BottomEnd,
            if (align == Alignment.Start) (-70).dp else 70.dp, 90.dp, periodMs = 80_000,
        )
        Column(Modifier.fillMaxWidth().padding(top = 26.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ClubCrest(side.club, 76.dp)
            Text(side.club.shortName, style = MaterialTheme.typography.titleMedium, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 8.dp))
        }
        Column(
            Modifier.align(if (align == Alignment.Start) Alignment.BottomStart else Alignment.BottomEnd).padding(18.dp),
            horizontalAlignment = align, verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            m.events.filter { it.isGoal && it.clubId == side.club.id }.takeLast(5).forEach { e ->
                val tag = when (e.kind) { EventKind.PenaltyGoal -> " (pen)"; EventKind.OwnGoal -> " (og)"; else -> "" }
                Text("${e.player?.let(::shortPlayer) ?: "Goal"}$tag ${e.minuteLabel}", style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1)
            }
            m.events.filter { it.kind == EventKind.RedCard && it.clubId == side.club.id }.forEach { e ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp, 11.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFE5202E)))
                    Spacer(Modifier.width(6.dp))
                    Text("${e.player?.let(::shortPlayer)} ${e.minuteLabel}", style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1)
                }
            }
        }
    }
}

// ---- Match story: a wavy timeline with every goal on it ----

@Composable
private fun MatchStory(m: Match, d: MatchDetail?, modifier: Modifier) {
    val goals = (d?.keyEvents ?: m.events).filter { it.isGoal }
    val progress = when (m.state) {
        MatchState.Scheduled, MatchState.Postponed -> 0f
        MatchState.FullTime -> 1f
        else -> m.minute / 90f
    }
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Match story", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                d?.attendance?.let {
                    Text("Attendance ${"%,d".format(it)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().height(104.dp)) {
                LinearWavyProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().align(Alignment.Center),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
                val w = maxWidth
                goals.forEach { g ->
                    val side = m.sideOf(g.clubId)
                    val home = side === m.home
                    val p = side?.club?.palette
                    val x = (w - 30.dp) * (g.minute.coerceIn(0, 95) / 95f)
                    Column(
                        Modifier.offset(x = x).align(if (home) Alignment.TopStart else Alignment.BottomStart).width(30.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (!home) Text(g.minuteLabel.removeSuffix("'"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Box(
                            Modifier.size(26.dp).clip(MaterialShapes.Burst.toShape())
                                .background(p?.primary?.color() ?: MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.SportsSoccer, null, Modifier.size(14.dp), tint = p?.onPrimary?.color() ?: Color.White)
                        }
                        if (home) Text(g.minuteLabel.removeSuffix("'"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            val ht = halfTimeScore(m, d)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("KO", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(if (ht != null) "HT $ht" else "HT", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(if (m.isFinished) "FT ${m.home.score}–${m.away.score}" else "90'", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun halfTimeScore(m: Match, d: MatchDetail?): String? {
    if (m.state == MatchState.Scheduled || (m.state == MatchState.Live && m.minute <= 45)) return null
    val evs = d?.keyEvents ?: m.events
    val htIndex = evs.indexOfFirst { it.kind == EventKind.HalfTime }
    val firstHalf = if (htIndex >= 0) {
        evs.take(htIndex).filter { it.isGoal }
    } else {
        evs.filter { it.isGoal && (it.minute <= 45 || it.minuteLabel.startsWith("45")) }
    }
    val h = firstHalf.count { it.clubId == m.home.club.id }
    val a = firstHalf.count { it.clubId == m.away.club.id }
    return "$h–$a"
}

// ---- Moments ----

@Composable
private fun Moments(d: MatchDetail) {
    val m = d.match
    val events = d.keyEvents.filter { it.kind != EventKind.Kickoff && it.kind != EventKind.FullTime }
    if (events.isEmpty()) {
        Empty(if (m.state == MatchState.Scheduled) "Moments appear here once the match kicks off." else "Nothing yet.")
        return
    }
    val htIndex = events.indexOfFirst { it.kind == EventKind.HalfTime }
    val halves = if (htIndex >= 0) {
        listOf("First half" to events.take(htIndex), "Second half" to events.drop(htIndex + 1))
    } else {
        listOf((if (m.minute > 45) "Match" else "First half") to events)
    }
    var h = 0
    var a = 0
    halves.forEach { (title, items) ->
        val rows = items.map { e ->
            if (e.isGoal) { if (e.clubId == m.home.club.id) h++ else if (e.clubId == m.away.club.id) a++ }
            e to "$h–$a"
        }
        if (rows.isEmpty()) return@forEach
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 18.dp, bottom = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text("$h–$a", style = score(17), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            rows.forEachIndexed { i, (e, running) -> MomentRow(m, e, running, com.plbox.app.ui.components.groupShape(i, rows.size, 24.dp, 6.dp)) }
        }
    }
}

@Composable
private fun MomentRow(m: Match, e: MatchEvent, running: String, shape: androidx.compose.ui.graphics.Shape) {
    val side = m.sideOf(e.clubId)
    val goal = e.isGoal
    Surface(shape = shape, color = if (goal) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = if (goal) 76.dp else 60.dp).padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                goal -> Box(
                    Modifier.size(48.dp).clip(MaterialShapes.Burst.toShape()).background(side?.club?.palette?.primary?.color() ?: MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.SportsSoccer, null, Modifier.size(22.dp), tint = side?.club?.palette?.onPrimary?.color() ?: Color.White) }
                e.kind == EventKind.YellowCard || e.kind == EventKind.RedCard -> Box(
                    Modifier.padding(horizontal = 4.dp).size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(12.dp, 16.dp).clip(RoundedCornerShape(3.dp)).background(if (e.kind == EventKind.RedCard) Color(0xFFE5202E) else Color(0xFFFFD43B))) }
                e.kind == EventKind.Substitution -> Box(
                    Modifier.padding(horizontal = 4.dp).size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.SwapVert, null, Modifier.size(20.dp)) }
                else -> Spacer(Modifier.size(48.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val name = e.player?.let(::shortPlayer)
                val (title, sub) = when (e.kind) {
                    EventKind.Goal -> (name ?: "Goal") to listOfNotNull(side?.club?.shortName, e.secondary?.let { "assist ${shortPlayer(it)}" }).joinToString(" · ")
                    EventKind.PenaltyGoal -> (name ?: "Penalty") to listOfNotNull(side?.club?.shortName, "penalty").joinToString(" · ")
                    EventKind.OwnGoal -> (name ?: "Own goal") to listOfNotNull("Own goal", side?.club?.shortName?.let { "for $it" }).joinToString(" ")
                    EventKind.YellowCard -> (name ?: "Yellow card") to "Yellow card · ${side?.club?.shortName.orEmpty()}"
                    EventKind.RedCard -> (name ?: "Red card") to "Sent off · ${side?.club?.shortName.orEmpty()}"
                    EventKind.Substitution -> (name ?: "Substitution") to listOfNotNull("On", e.secondary?.let { "for ${shortPlayer(it)}" }).joinToString(" ")
                    else -> (e.description ?: "") to ""
                }
                Text(title, style = if (goal) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(e.minuteLabel, style = score(18))
                if (goal) {
                    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface).padding(horizontal = 10.dp, vertical = 3.dp)) {
                        Text(running, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

// ---- Stats ----

@Composable
private fun Stats(d: MatchDetail) {
    val m = d.match
    if (d.stats.isEmpty()) {
        Empty("Stats appear once the match is under way.")
        return
    }
    val homeColor = statColor(m.home)
    val awayColor = statColor(m.away).let { if (it == homeColor) Color(0xFFE0E0E0) else it }
    Spacer(Modifier.height(12.dp))
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 10.dp)) {
            d.stats.firstOrNull { it.label == "Possession" }?.let { pos ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${pos.home.roundToInt()}%", style = score(34))
                    Text("Possession", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    Text("${pos.away.roundToInt()}%", style = score(34))
                }
                val share = (pos.home / (pos.home + pos.away).coerceAtLeast(1.0)).toFloat()
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp).height(16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.weight(share.coerceIn(0.05f, 0.95f)).fillMaxHeight().clip(RoundedCornerShape(8.dp, 3.dp, 3.dp, 8.dp)).background(homeColor))
                    Box(Modifier.weight((1 - share).coerceIn(0.05f, 0.95f)).fillMaxHeight().clip(RoundedCornerShape(3.dp, 8.dp, 8.dp, 3.dp)).background(awayColor))
                }
            }
            d.stats.filter { it.label != "Possession" }.forEach { s -> StatLine(s, homeColor, awayColor) }
        }
    }
}

private fun statColor(side: Side): Color {
    val p = side.club.palette
    val c = if (p.primary == 0xFFFFFFFFL) p.ring else p.primary
    val color = Color(c)
    // Very dark kits vanish on a dark card; lift them.
    return if (com.plbox.app.data.Clubs.luminance(c) < 0.06) lerp(color, Color.White, 0.45f) else color
}

@Composable
private fun StatLine(s: TeamStat, homeColor: Color, awayColor: Color) {
    fun fmt(v: Double) = if (s.suffix == "%") "${v.roundToInt()}%" else v.roundToInt().toString()
    val total = (s.home + s.away).takeIf { it > 0 } ?: 1.0
    val max = if (s.suffix == "%") 100.0 else total
    val homeLeads = s.home > s.away
    val awayLeads = s.away > s.home
    Column(Modifier.padding(vertical = 9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(fmt(s.home), style = score(20), color = if (homeLeads) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(56.dp))
            Text(s.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Text(fmt(s.away), style = score(20), color = if (awayLeads) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.width(56.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                Box(Modifier.align(Alignment.CenterEnd).fillMaxWidth((s.home / max).toFloat().coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(if (homeLeads) homeColor else homeColor.copy(alpha = 0.55f)))
            }
            Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                Box(Modifier.align(Alignment.CenterStart).fillMaxWidth((s.away / max).toFloat().coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(if (awayLeads) awayColor else awayColor.copy(alpha = 0.55f)))
            }
        }
    }
}

// ---- Line-ups: both XIs on one pitch ----

@Composable
private fun Lineups(d: MatchDetail) {
    val m = d.match
    val home = d.homeLineup
    val away = d.awayLineup
    if (home == null || away == null || home.starters.isEmpty() || away.starters.isEmpty()) {
        Empty("Line-ups are usually out about an hour before kick-off.")
        return
    }
    val yellow = d.keyEvents.filter { it.kind == EventKind.YellowCard }.mapNotNull { it.player }.toSet()
    val red = d.keyEvents.filter { it.kind == EventKind.RedCard }.mapNotNull { it.player }.toSet()
    val offAt = d.keyEvents.filter { it.kind == EventKind.Substitution }.associate { (it.secondary ?: "") to it.minuteLabel }
    val onAt = d.keyEvents.filter { it.kind == EventKind.Substitution }.associate { (it.player ?: "") to it.minuteLabel }
    val goals = d.keyEvents.filter { it.isGoal && it.kind != EventKind.OwnGoal }.groupingBy { it.player ?: "" }.eachCount()

    val awayRows = Mappers.pitchRows(away)
    val homeRows = Mappers.pitchRows(home).reversed()
    Spacer(Modifier.height(12.dp))
    Box(
        Modifier.fillMaxWidth().height(680.dp).clip(RoundedCornerShape(32.dp)).background(Color(0xFF14231B)),
    ) {
        // Mowing stripes and markings.
        Column(Modifier.fillMaxSize()) {
            repeat(10) { i -> Box(Modifier.fillMaxWidth().weight(1f).background(if (i % 2 == 0) Color(0xFF14231B) else Color(0xFF172A20))) }
        }
        val line = Color.White.copy(alpha = 0.16f)
        Box(Modifier.align(Alignment.Center).size(100.dp).border(2.dp, line, CircleShape))
        Box(Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 14.dp).height(2.dp).background(line))

        Column(Modifier.fillMaxSize().padding(vertical = 16.dp, horizontal = 8.dp), verticalArrangement = Arrangement.SpaceBetween) {
            FormationTag(m.away, away.formation)
            Column(Modifier.weight(1f).padding(vertical = 6.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                awayRows.forEach { row -> PitchRow(row, m.away, yellow, red, offAt, goals) }
            }
            Column(Modifier.weight(1f).padding(vertical = 6.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                homeRows.forEach { row -> PitchRow(row, m.home, yellow, red, offAt, goals) }
            }
            FormationTag(m.home, home.formation)
        }
    }
    Bench("${m.home.club.shortName} bench", home, onAt)
    Bench("${m.away.club.shortName} bench", away, onAt)
}

@Composable
private fun FormationTag(side: Side, formation: String?) {
    val p = side.club.palette
    Box(Modifier.padding(start = 10.dp).clip(RoundedCornerShape(13.dp)).background(p.field.color()).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text("${side.club.abbr} ${formation.orEmpty()}", style = MaterialTheme.typography.labelMedium, color = p.onField.color())
    }
}

@Composable
private fun PitchRow(
    row: List<LineupPlayer>, side: Side, yellow: Set<String>, red: Set<String>,
    offAt: Map<String, String>, goals: Map<String, Int>,
) {
    val p = side.club.palette
    val shape = if (side.club.palette.striped) MaterialShapes.Cookie6Sided.toShape() else CircleShape
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
        row.forEach { pl ->
            Column(Modifier.width(76.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Box {
                    Box(
                        Modifier.size(36.dp).clip(shape).background(if (pl.position == "G") Color(0xFF2B2B2B) else p.primary.color()),
                        contentAlignment = Alignment.Center,
                    ) { Text(pl.number, style = score(15), color = if (pl.position == "G") Color.White else p.onPrimary.color()) }
                    when {
                        pl.name in red -> Box(Modifier.align(Alignment.TopEnd).offset(6.dp, (-4).dp).size(9.dp, 12.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFE5202E)))
                        pl.name in yellow -> Box(Modifier.align(Alignment.TopEnd).offset(6.dp, (-4).dp).size(9.dp, 12.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFFFD43B)))
                    }
                    goals[pl.name]?.let { n ->
                        Box(Modifier.align(Alignment.BottomEnd).offset(6.dp, 2.dp).size(16.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.SportsSoccer, if (n > 1) "$n goals" else "Goal", Modifier.size(13.dp), tint = Color.Black)
                        }
                    }
                }
                Text(pl.shortName, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                offAt[pl.name]?.let { Text("off $it", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.6f)) }
            }
        }
    }
}

@Composable
private fun Bench(title: String, lineup: Lineup, onAt: Map<String, String>) {
    val bench = lineup.bench
    if (bench.isEmpty()) return
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp, top = 22.dp, bottom = 8.dp))
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        bench.forEachIndexed { i, pl ->
            Surface(shape = com.plbox.app.ui.components.groupShape(i, bench.size, 22.dp, 6.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(pl.number, style = score(17), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(36.dp))
                    Text(pl.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    onAt[pl.name]?.let {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.SwapVert, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(4.dp))
                            Text(it, style = score(16), color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Empty(text: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 24.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
