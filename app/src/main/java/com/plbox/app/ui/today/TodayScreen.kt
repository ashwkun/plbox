package com.plbox.app.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.plbox.app.model.AppClock
import com.plbox.app.model.Clubs
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.CrestPlate
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.ScoreLineRow
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.components.StaleBanner
import com.plbox.app.ui.nav.AlertsAction
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.nav.LocalShellData
import com.plbox.app.ui.nav.LocalShellRefresh
import com.plbox.app.ui.nav.OnReselect
import com.plbox.app.ui.nav.RootScaffold
import com.plbox.app.ui.nav.SharedKeys
import com.plbox.app.ui.nav.Tab
import com.plbox.app.ui.nav.rememberRootScroll
import com.plbox.app.ui.nav.rootPadding
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape

/**
 * The Today tab (design.md 3.1), route `today`.
 *
 * Fixed signature (the shell calls it): no arguments. Reads `LocalShellData` (current matchweek and its
 * matches, polled by the shell) for an instant first frame; the Today builder adds a view-model for the hero,
 * live now, results, Big game, table snapshot, Golden Boot, Player of the Month and news (3.1 order).
 *
 * The foundation version shows the top bar (main-club crest action, Alerts) and the current matchweek as
 * [ScoreLineRow]s grouped by day, with skeleton, error and stale states.
 */
@Composable
fun TodayScreen() {
    val shell = LocalShellData.current
    val refresh = LocalShellRefresh.current
    val settings = LocalSettings.current
    val nav = LocalNavigator.current
    val scroll = rememberRootScroll()
    OnReselect(Tab.Today) { scroll.toTop() }
    val data = shell.value
    val days = remember(data) {
        data?.week.orEmpty().sortedBy { it.kickoff }.groupBy { Format.date(it.kickoff) }.toList()
    }
    val mainClub = settings.main?.let { Clubs.get(it) }
    RootScaffold(
        scroll = scroll,
        title = "Today",
        subtitle = todaySubtitle(data?.matchweek, data?.liveCount ?: 0),
        actions = {
            if (mainClub != null) {
                IconButton(
                    onClick = { nav.openClub(mainClub.id, from = FROM_BAR) },
                    modifier = Modifier.testTag("club-row"),
                ) {
                    ClubCrest(
                        mainClub, 31.dp, plate = CrestPlate.Club, reservePlate = true, clickable = false,
                        sharedKey = SharedKeys.clubCrest(mainClub.id, FROM_BAR),
                        contentDescription = "Open ${mainClub.shortName}",
                    )
                }
            }
            AlertsAction()
        },
        banner = if (shell.stale) ({ StaleBanner(shell.updatedAt) }) else null,
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), state = scroll.list, contentPadding = rootPadding(padding)) {
            when {
                data != null -> {
                    item(key = "mw-header") {
                        SectionHeader(
                            Format.matchweek(data.matchweek),
                            subtitle = if (data.liveCount > 0) "${data.liveCount} live now" else null,
                            action = "All matches",
                            onAction = { nav.openMatches(data.matchweek) },
                            top = Space.s,
                        )
                    }
                    days.forEach { (day, matches) ->
                        item(key = "day-$day", contentType = "day") {
                            Text(
                                Format.relativeDayHeader(day),
                                style = PlTheme.typography.labelMedium,
                                color = PlTheme.colors.caption,
                                modifier = Modifier.padding(start = Space.screen + 4.dp, top = Space.l, bottom = Space.s),
                            )
                        }
                        items(matches.size, key = { matches[it].id }, contentType = { "match" }) { i ->
                            ScoreLineRow(
                                matches[i],
                                sharedFrom = FROM_WEEK,
                                shape = groupShape(i, matches.size),
                                modifier = Modifier.padding(horizontal = Space.screen).padding(bottom = Space.groupGap),
                            )
                        }
                    }
                }
                shell.failed -> item { ErrorCard(shell.error ?: "Couldn't load today's matches", refresh, Modifier.padding(Space.screen)) }
                else -> item(key = "skeleton") { TodaySkeleton() }
            }
        }
    }
}

/** Shared-element origins on Today (see SharedKeys): the top-bar crest and the matchweek list. */
private const val FROM_BAR = "today-bar"
private const val FROM_WEEK = "today-week"

/** content.md 3.1: "Thursday 3 December · Matchweek 13", or "Thursday 3 December · 2 live" while matches are live. */
internal fun todaySubtitle(matchweek: Int?, live: Int): String =
    listOfNotNull(
        Format.longDate(AppClock.today(Format.zone())),
        if (live > 0) "$live live" else matchweek?.let(Format::matchweek),
    ).joinToString(" · ")

/** Final-size placeholders for the matchweek block: header, day label and five 64 dp rows. */
@Composable
private fun TodaySkeleton() {
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.screen), verticalArrangement = Arrangement.spacedBy(Space.groupGap)) {
        Spacer(Modifier.height(Space.s))
        Skeleton(Modifier.fillMaxWidth(0.5f).height(28.dp))
        Spacer(Modifier.height(Space.xl))
        repeat(5) { i -> Skeleton(Modifier.fillMaxWidth().height(64.dp), groupShape(i, 5)) }
    }
}
