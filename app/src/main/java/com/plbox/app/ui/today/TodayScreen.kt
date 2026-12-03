package com.plbox.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.data.Settings
import com.plbox.app.data.model.Match
import com.plbox.app.data.model.MatchState
import com.plbox.app.data.model.StandingRow
import com.plbox.app.data.model.shortPlayer
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.BellButton
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.LiveChip
import com.plbox.app.ui.components.Loading
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.components.SpinningShape
import com.plbox.app.ui.components.color
import com.plbox.app.ui.components.groupShape
import com.plbox.app.ui.match.MatchRow
import com.plbox.app.ui.theme.Pl
import com.plbox.app.ui.theme.score

@Composable
fun TodayScreen(
    vm: TodayViewModel,
    settings: Settings,
    onMatch: (String) -> Unit,
    onBell: (String) -> Unit,
    onFixtures: () -> Unit,
    onTable: () -> Unit,
    header: @Composable () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val view = remember(state, settings) { TodayView.build(state, settings) }

    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { header() }
            item {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 16.dp)) {
                    Text(Format.longDate(Format.today()), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Today", style = MaterialTheme.typography.displayMedium, modifier = Modifier.padding(top = 2.dp))
                }
            }
            if (state.loading && state.byDay.isEmpty()) {
                item { Loading() }
                return@LazyColumn
            }
            if (state.error != null && state.byDay.isEmpty()) {
                item { ErrorCard(state.error!!, vm::refresh) }
                return@LazyColumn
            }
            view.hero?.let { hero ->
                item {
                    HeroCard(
                        match = hero,
                        label = view.heroLabel,
                        table = state.table,
                        followed = settings.followed,
                        belled = hero.id in settings.belled,
                        onBell = { onBell(hero.id) },
                        onClick = { onMatch(hero.id) },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
            if (view.alsoLive.isNotEmpty()) {
                item { Spacer(Modifier.height(28.dp)); SectionHeader("Also live", Modifier.padding(horizontal = 12.dp)) }
                itemsIndexed(view.alsoLive, key = { _, m -> "live" + m.id }) { i, m ->
                    MatchRow(
                        m, settings, onClick = { onMatch(m.id) }, onBell = { onBell(m.id) },
                        shape = groupShape(i, view.alsoLive.size),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 1.dp),
                    )
                }
            }
            if (view.results.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(28.dp))
                    SectionHeader(view.resultsLabel, Modifier.padding(horizontal = 12.dp), trailing = view.resultsDate)
                    ResultsCarousel(view.results, onMatch)
                }
            }
            if (view.upcoming.isNotEmpty() || view.big != null) {
                item {
                    Spacer(Modifier.height(28.dp))
                    SectionHeader(view.roundLabel, Modifier.padding(horizontal = 12.dp), trailing = "All fixtures", onTrailing = onFixtures)
                }
                view.big?.let { (m, caption) ->
                    item {
                        BigGameCard(
                            m, caption, belled = settings.watches(m.id, m.home.club.id, m.away.club.id),
                            onBell = { onBell(m.id) }, onClick = { onMatch(m.id) },
                            modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 6.dp),
                        )
                    }
                }
                for ((day, games) in view.upcoming) {
                    item(key = "day$day") {
                        Text(
                            Format.dayLabel(day), style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 8.dp),
                        )
                    }
                    itemsIndexed(games, key = { _, m -> "up" + m.id }) { i, m ->
                        MatchRow(
                            m, settings, onClick = { onMatch(m.id) }, onBell = { onBell(m.id) },
                            shape = groupShape(i, games.size),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 1.dp),
                        )
                    }
                }
            }
            if (state.table.size >= 4) {
                item {
                    Spacer(Modifier.height(28.dp))
                    SectionHeader("Title race", Modifier.padding(horizontal = 12.dp), trailing = "Full table", onTrailing = onTable)
                    TitleRace(state.table.take(4), settings.followed, Modifier.padding(horizontal = 12.dp))
                }
            }
        }
    }
}

// ---- Hero ----

@Composable
fun HeroCard(
    match: Match,
    label: String,
    table: List<StandingRow>,
    followed: Set<String>,
    belled: Boolean,
    onBell: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pl = Pl.colors
    val rank = table.associate { it.club.id to it.rank }
    val viaClub = match.home.club.id in followed || match.away.club.id in followed
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(40.dp, 40.dp, 40.dp, 12.dp),
        color = pl.ink,
        contentColor = pl.onInk,
        modifier = modifier.fillMaxWidth(),
    ) {
        Box {
            SpinningShape(MaterialShapes.Cookie9Sided.toShape(), pl.inkRaised, 400.dp, Alignment.TopEnd, 150.dp, (-170).dp, periodMs = 90_000)
            SpinningShape(MaterialShapes.Clover4Leaf.toShape(), Color(0xFF1E0F44), 150.dp, Alignment.BottomStart, (-46).dp, 60.dp, periodMs = 50_000)
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (match.isLive) {
                        LiveChip(if (match.state == MatchState.HalfTime) "Half-time" else "Live", onDark = true)
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.72f))
                }
                Row(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    HeroSide(match.home.club, rank[match.home.club.id], Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (match.home.score == null) {
                            Text(Format.time(match.kickoff), style = score(56), color = pl.volt)
                        } else {
                            Text("${match.home.score}–${match.away.score}", style = score(64), color = pl.volt)
                            Text(Format.status(match), style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.8f), modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                    HeroSide(match.away.club, rank[match.away.club.id], Modifier.weight(1f))
                }
                if (match.events.any { it.isGoal }) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
                        Scorers(match, match.home.club.id, Alignment.Start, Modifier.weight(1f))
                        Spacer(Modifier.width(16.dp))
                        Scorers(match, match.away.club.id, Alignment.End, Modifier.weight(1f))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        match.venue.orEmpty(), style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.66f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (match.state != MatchState.FullTime) {
                        val on = viaClub || belled
                        Surface(
                            onClick = onBell,
                            enabled = !viaClub,
                            shape = RoundedCornerShape(24.dp),
                            color = if (on) pl.volt else Color.White.copy(alpha = 0.12f),
                            contentColor = if (on) pl.onVolt else Color.White,
                        ) {
                            Row(Modifier.height(48.dp).padding(start = 14.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (on) Icons.Rounded.Notifications else Icons.Outlined.NotificationsNone, null, Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (on) "Alerts on" else "Get alerts", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroSide(club: com.plbox.app.data.model.Club, rank: Int?, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ClubCrest(club, 76.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(club.shortName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (rank != null) {
                Text(com.plbox.app.data.Rounds.ordinal(rank), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.66f))
            }
        }
    }
}

@Composable
private fun Scorers(match: Match, clubId: String, align: Alignment.Horizontal, modifier: Modifier) {
    Column(modifier, horizontalAlignment = align, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        match.events.filter { it.isGoal && it.clubId == clubId }.forEach {
            val name = it.player?.let(::shortPlayer) ?: "Goal"
            val tag = when (it.kind) {
                com.plbox.app.data.model.EventKind.PenaltyGoal -> " (pen)"
                com.plbox.app.data.model.EventKind.OwnGoal -> " (og)"
                else -> ""
            }
            Text("$name$tag ${it.minuteLabel}", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f), maxLines = 1)
        }
    }
}

// ---- Results carousel ----

@Composable
private fun ResultsCarousel(results: List<Match>, onMatch: (String) -> Unit) {
    val state = rememberCarouselState { results.size }
    HorizontalMultiBrowseCarousel(
        state = state,
        preferredItemWidth = 260.dp,
        itemSpacing = 8.dp,
        minSmallItemWidth = 48.dp,
        maxSmallItemWidth = 72.dp,
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier = Modifier.fillMaxWidth().height(196.dp),
    ) { i ->
        val m = results[i]
        val winner = when {
            (m.home.score ?: 0) > (m.away.score ?: 0) -> m.home
            (m.away.score ?: 0) > (m.home.score ?: 0) -> m.away
            else -> null
        }
        val tint = (winner ?: m.home).club.palette
        val bg = tint.field.color()
        val fg = tint.onField.color()
        val density = LocalDensity.current
        val maskWidth = with(density) { carouselItemDrawInfo.maskRect.width.toDp() }
        val maxWidth = with(density) { carouselItemDrawInfo.maxSize.toDp() }
        Box(
            Modifier.fillMaxSize()
                .maskClip(MaterialTheme.shapes.large)
                .background(bg)
                .clickable { onMatch(m.id) },
        ) {
            Box(Modifier.align(Alignment.Center).width(maskWidth).fillMaxSize()) {
                when {
                    maskWidth > maxWidth * 0.7f -> LargeResult(m, fg)
                    maskWidth > 64.dp -> Column(
                        Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    ) {
                        Text(m.home.club.abbr, style = MaterialTheme.typography.labelMedium, color = fg)
                        Text("${m.home.score}", style = score(40), color = fg)
                        Text("${m.away.score}", style = score(40), color = fg.copy(alpha = if (winner === m.home) 0.6f else 1f))
                        Text(m.away.club.abbr, style = MaterialTheme.typography.labelMedium, color = fg)
                    }
                    else -> Column(
                        Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                    ) {
                        Text("${m.home.score}", style = score(22), color = fg)
                        Text("${m.away.score}", style = score(22), color = fg)
                    }
                }
            }
        }
    }
}

@Composable
private fun LargeResult(m: Match, fg: Color) {
    val homeWon = (m.home.score ?: 0) > (m.away.score ?: 0)
    val awayWon = (m.away.score ?: 0) > (m.home.score ?: 0)
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Text(if (m.isLive) Format.status(m) else "Full time", style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.8f))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((side, dim) in listOf(m.home to awayWon, m.away to homeWon)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    ClubCrest(side.club, 30.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        side.club.shortName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
                        color = fg.copy(alpha = if (dim) 0.6f else 1f), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text("${side.score}", style = score(36), color = fg.copy(alpha = if (dim) 0.6f else 1f))
                }
            }
        }
    }
}

// ---- Big game ----

@Composable
private fun BigGameCard(match: Match, caption: String, belled: Boolean, onBell: () -> Unit, onClick: () -> Unit, modifier: Modifier) {
    val pl = Pl.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp, 40.dp, 40.dp, 40.dp),
        color = pl.volt,
        contentColor = pl.onVolt,
        modifier = modifier.fillMaxWidth(),
    ) {
        Box {
            SpinningShape(MaterialShapes.Burst.toShape(), pl.voltDeep, 170.dp, Alignment.TopEnd, 40.dp, (-50).dp, periodMs = 40_000)
            Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${Format.dayLabel(Format.localDate(match.kickoff))} · Big game", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                    Text(Format.time(match.kickoff), style = score(26))
                }
                Row(Modifier.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ClubCrest(match.home.club, 52.dp)
                    Text(match.home.club.shortName, style = MaterialTheme.typography.titleLarge, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                    Text("v", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 2.dp))
                    Text(match.away.club.shortName, style = MaterialTheme.typography.titleLarge, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                    ClubCrest(match.away.club, 52.dp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(caption, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    BellButton(belled, "Alerts for ${match.home.club.shortName} v ${match.away.club.shortName}", onBell)
                }
            }
        }
    }
}

// ---- Title race ----

@Composable
private fun TitleRace(rows: List<StandingRow>, followed: Set<String>, modifier: Modifier) {
    val pl = Pl.colors
    val leader = rows.first()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Surface(shape = RoundedCornerShape(28.dp, 28.dp, 8.dp, 8.dp), color = MaterialTheme.colorScheme.primary) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(MaterialShapes.Sunny.toShape()).background(pl.volt), contentAlignment = Alignment.Center) {
                    Text("1", style = score(22), color = pl.onVolt)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(leader.club.shortName, style = MaterialTheme.typography.titleLarge)
                    Text("${leader.played} played · GD ${Format.signed(leader.goalDifference)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f))
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("${leader.points}", style = score(36))
                    Text("pts", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f))
                }
            }
        }
        rows.drop(1).forEachIndexed { i, r ->
            val mine = r.club.id in followed
            Surface(
                shape = if (i == rows.size - 2) RoundedCornerShape(8.dp, 8.dp, 28.dp, 28.dp) else RoundedCornerShape(8.dp),
                color = if (mine) MaterialTheme.colorScheme.primaryContainer else pl.card,
            ) {
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${r.rank}", style = score(18), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(22.dp))
                    ClubCrest(r.club, 28.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(r.club.shortName, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    val gap = leader.points - r.points
                    Box(
                        Modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(if (gap == 0) "Level" else "−$gap", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text("${r.points}", style = score(22), modifier = Modifier.width(34.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
        }
    }
}
