package com.plbox.app.ui.match

import com.plbox.app.data.matchcentre.TeamNewsRules
import com.plbox.app.ui.nav.sharedScoreBug
import com.plbox.app.ui.nav.SharedKeys
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.R
import com.plbox.app.app
import com.plbox.app.data.Derive
import com.plbox.app.data.Fpl
import com.plbox.app.data.MatchCentre
import com.plbox.app.model.AllTimeH2H
import com.plbox.app.model.AppClock
import com.plbox.app.model.Club
import com.plbox.app.model.Match
import com.plbox.app.model.MatchDetail
import com.plbox.app.model.NewsItem
import com.plbox.app.model.Official
import com.plbox.app.model.PersonName
import com.plbox.app.model.Record
import com.plbox.app.model.StandingRow
import com.plbox.app.model.StatFormat
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.AvatarSize
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ClubPanel
import com.plbox.app.ui.components.CutoutSize
import com.plbox.app.ui.components.NewsImage
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.PlayerAvatar
import com.plbox.app.ui.components.PlayerCutoutPanel
import com.plbox.app.ui.components.ScoreLineRow
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.components.rememberReveal
import com.plbox.app.ui.components.result
import com.plbox.app.ui.feedViewModel
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.news.rememberNewsOpener
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlMotion
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape
import com.plbox.app.ui.theme.rememberReducedMotion
import java.time.ZoneId
import kotlin.math.max

/**
 * Preview section (content.md 4.3, in its block order; design.md 3.8 "Preview"):
 * 0 "Line-ups due about 18:55 · Notify me" (S2, S3 Partial); 1 Team news, both sides (FPL; "Current
 * availability" for a later match; hidden for a side whose XI is out); 2 Table and stakes; 3 Form; 4 Previous
 * meetings (this match excluded; "First Premier League meeting" when they never met); 5 Venue form and season;
 * 6 Key players; 7 Head to head; 8 Officials and managers; 9 Reading.
 */
@Composable
fun MatchPreviewSection(detail: MatchDetail?, contentPadding: PaddingValues) {
    if (detail == null) {
        SectionList(contentPadding) { sectionSkeleton(listOf(200, 160, 200, 300)) }
        return
    }
    val app = LocalContext.current.app
    val m = detail.match
    val vm = feedViewModel(key = "match-preview-${m.id}") { MatchPreviewViewModel(app, m) }
    val extrasLoad by vm.extras.state.collectAsStateWithLifecycle()
    val fplLoad by vm.fpl.state.collectAsStateWithLifecycle()
    val followed = followedOf(m)
    val p = remember(detail, extrasLoad.value, fplLoad.value, followed) { PreviewModel.build(detail, extrasLoad.value, fplLoad.value, followed) }
    val fplPending = fplLoad.loading && fplLoad.value == null
    // E2: block 8 gains a first row "On Sky Sports Main Event · also Sky Sports Premier League".
    val tv = LocalMatchExtras.current.tv?.takeIf { com.plbox.app.data.ext.MatchEnrich.tvShown(m) }
    val media = com.plbox.app.ui.media.LocalMatchMedia.current
    val press = media?.pressConference
    val stagger = rememberStagger()

    SectionList(contentPadding) {
        var i = 0
        if (p.showDue) {
            val e = i++
            item(key = "due") { LineupsDueCard(m, followed, Modifier.padding(bottom = Space.s).entrance(e)) }
        }
        // 1. Team news.
        if (fplPending && p.newsSides.isNotEmpty()) {
            item(key = "news-skeleton") {
                SectionHeader("Team news", top = Space.s)
                Skeleton(Modifier.padding(horizontal = Space.screen).fillMaxWidth().height(220.dp), RoundedCornerShape(Radii.card))
            }
        } else if (p.news.isNotEmpty()) {
            item(key = "news-header") { SectionHeader("Team news", subtitle = "Injuries and suspensions · Fantasy Premier League", top = Space.s) }
            p.news.forEachIndexed { k, (club, news) ->
                val e = i++
                item(key = "news-${club.id}") {
                    TeamNewsCard(
                        club, news,
                        boot = fplLoad.value,
                        squad = extrasLoad.value?.squads?.get(club.id).orEmpty(),
                        article = extrasLoad.value?.teamNews?.get(club.id),
                        modifier = Modifier.padding(top = if (k > 0) Space.cardGap else 0.dp).entrance(e),
                    )
                }
            }
        }
        val extras = extrasLoad.value
        if (extras == null) {
            if (extrasLoad.loading) sectionSkeleton(listOf(160, 180, 260))
            return@SectionList
        }
        // Order: who's missing, who to watch, form, the table, head to head, the season, officials, news.
        // 6. Key players.
        if (p.keyPlayers.any) {
            val e = i++
            item(key = "key") {
                SectionHeader("Key players")
                KeyPlayers(m, p.keyPlayers, Modifier.entrance(e))
            }
        }
        // 3. Form.
        if (p.formHome.isNotEmpty() || p.formAway.isNotEmpty()) {
            val e = i++
            item(key = "form") {
                SectionHeader("Form", top = topFor(e))
                FormCard(m, p.formHome, p.formAway, Modifier.entrance(e))
            }
        }
        // 2. Table and stakes.
        p.standings?.let { (h, a) ->
            val e = i++
            item(key = "table") {
                SectionHeader(if (p.stakes != null) "Table and stakes" else "Table", top = topFor(e))
                TableCard(m, h, a, p.stakes, followed, Modifier.entrance(e))
            }
        }
        // Head to head: the all-time tiles, then the last meetings as colour rows, under one header.
        if (p.firstMeeting) {
            val e = i++
            item(key = "first") {
                SectionHeader("Head to head", top = topFor(e))
                DetailCard(Modifier.entrance(e)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PlIcon(PlIcons.history, null, size = 24.dp, tint = PlTheme.colors.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Text("First Premier League meeting", style = PlTheme.typography.titleSmall, color = PlTheme.colors.onSurface)
                    }
                }
            }
        } else if (p.h2h != null || p.meetings.isNotEmpty()) {
            val e = i++
            item(key = "h2h") {
                SectionHeader("Head to head", top = topFor(e))
                p.h2h?.let { h -> H2HCard(m, h, Modifier.entrance(e)) }
            }
            p.meetings.forEachIndexed { k, meeting ->
                item(key = "meeting-${meeting.id}") {
                    MeetingRow(meeting, k, p.meetings.size, Modifier.padding(top = if (k == 0 && p.h2h != null) Space.cardGap else 0.dp).entrance(e))
                }
            }
        }
        // 5. Venue form and season.
        p.venue?.let { v ->
            val e = i++
            item(key = "venue") {
                SectionHeader("Season")
                VenueCard(m, v, Modifier.entrance(e))
            }
        }
        // 8. Officials and managers.
        if (tv != null || p.officials.isNotEmpty() || p.managers.any { it.second != null }) {
            val e = i++
            item(key = "officials") {
                SectionHeader("Officials")
                OfficialsCard(p.officials, p.managers, Modifier.entrance(e), tv)
            }
        }
        // The ground (E5) and the kick-off forecast (E7).
        groundBlock(media, stagger)
        // 9. Reading (E6: may lead with one press conference).
        if (p.reading.isNotEmpty() || press != null) {
            item(key = "reading-header") { SectionHeader("News") }
            val e = i++
            press?.let { v -> item(key = "press-${v.id}") { PressConferenceRow(v, Modifier.entrance(e)) } }
            p.reading.forEachIndexed { k, n ->
                item(key = "read-${n.id}") { ReadingRow(n, k, p.reading.size, Modifier.entrance(e)) }
            }
        }
        item(key = "end") { Spacer(Modifier.height(Space.listEnd)) }
    }
}

/** The first block on the page sits close under the header; later ones keep the section gap. */
private fun topFor(index: Int) = if (index == 0) Space.s else Space.sectionAbove

/** Everything the Preview shows, derived once per data change (no work in composition). */
private class PreviewModel(
    val showDue: Boolean,
    /** Sides whose team news applies (XI not out), followed first else home first. */
    val newsSides: List<Club>,
    val news: List<Pair<Club, MatchCentre.TeamNews>>,
    val standings: Pair<StandingRow, StandingRow>?,
    val stakes: MatchCentre.Stakes?,
    val formHome: List<Match>,
    val formAway: List<Match>,
    val meetings: List<Match>,
    val firstMeeting: Boolean,
    val venue: MatchCentre.VenueForm?,
    val keyPlayers: KeyPlayers,
    val h2h: AllTimeH2H?,
    val officials: List<Official>,
    val managers: List<Pair<Club, PersonName?>>,
    val reading: List<NewsItem>,
) {
    companion object {
        fun build(detail: MatchDetail, extras: PreviewExtras?, boot: Fpl.Boot?, followed: Club?): PreviewModel {
            val m = detail.match
            val now = AppClock.now()
            val homeOut = (detail.homeLineup?.starters?.size ?: 0) >= 11
            val awayOut = (detail.awayLineup?.starters?.size ?: 0) >= 11
            fun out(c: Club) = if (c.id == m.home.club.id) homeOut else awayOut
            val order = listOf(m.home.club, m.away.club).sortedBy { if (it == followed) 0 else 1 }
            val showDue = !m.started && isMatchDay(m) && (followed?.let { !out(it) } ?: (!homeOut && !awayOut))
            val newsSides = if (m.started) emptyList() else order.filter { !out(it) }
            val rows = extras?.table?.rows.orEmpty()
            val rh = rows.firstOrNull { it.club.id == m.home.club.id }
            val ra = rows.firstOrNull { it.club.id == m.away.club.id }
            val standings = if (rh != null && ra != null && rh.overall.played > 0 && ra.overall.played > 0) rh to ra else null
            val news = if (boot == null) emptyList() else newsSides.map { club ->
                val full = MatchCentre.isNextMatch(m, extras?.forms?.get(club.id)?.next, now)
                val played = rows.firstOrNull { it.club.id == club.id }?.overall?.played
                club to TeamNewsRules.arrange(MatchCentre.teamNews(club.id, boot, full, now, extras?.squads?.get(club.id).orEmpty(), played?.plus(1)), boot)
            }
            val stakes = if (followed != null && standings != null && isMatchDay(m) && extras?.table != null) {
                MatchCentre.stakes(extras.table, m, followed.id, extras.round, now)?.takeIf { !it.allEqual }
            } else null
            val meetings = Derive.previousMeetings(detail.preview, m.id)
            val h2h = extras?.h2h ?: detail.preview?.headToHead?.let {
                AllTimeH2H(it.homeWins, it.draws, it.awayWins, it.homeGoals, it.awayGoals, 0, 0, 0, 0)
            }
            val never = meetings.isEmpty() && (h2h == null || h2h.homeWins + h2h.draws + h2h.awayWins == 0)
            val keyPlayers = KeyPlayers.build(m, extras, boot, detail)
            val managers = listOf(m.home.club, m.away.club).map { c ->
                c to (detail.lineupOf(c.id)?.manager ?: extras?.lastXi?.get(c.id)?.lineup?.manager)
            }
            return PreviewModel(
                showDue = showDue,
                newsSides = newsSides,
                news = news,
                standings = standings,
                stakes = stakes,
                formHome = if (standings != null) extras?.forms?.get(m.home.club.id)?.recent.orEmpty().filter { it.id != m.id } else emptyList(),
                formAway = if (standings != null) extras?.forms?.get(m.away.club.id)?.recent.orEmpty().filter { it.id != m.id } else emptyList(),
                meetings = meetings,
                firstMeeting = never && extras != null,
                venue = MatchCentre.venueForm(m, extras?.table, detail.preview, extras?.clubLeaders.orEmpty()),
                keyPlayers = keyPlayers,
                h2h = h2h?.takeIf { it.homeWins + it.draws + it.awayWins > 0 },
                officials = detail.officials,
                managers = managers,
                reading = MatchCentre.reading(extras?.news.orEmpty(), m, now = now),
            )
        }
    }
}

/** Block 6 data: each side's top scorer and top assister (PLAYER_LB, else FPL) and penalty taker (FPL). */
private class KeyPlayers(
    val scorers: Pair<MatchCentre.KeyMan?, MatchCentre.KeyMan?>,
    val assisters: Pair<MatchCentre.KeyMan?, MatchCentre.KeyMan?>,
    val penalties: Pair<Fpl.Player?, Fpl.Player?>,
    val flags: Map<String, MatchCentre.NewsRow>,
    /** Key men left out of a matchday squad that is already out (S3): "Not in squad" outranks any FPL flag. */
    val notInSquad: Set<String> = emptySet(),
) {
    val any get() = scorers.toList().any { it != null } || assisters.toList().any { it != null } || penalties.toList().any { it != null }

    companion object {
        fun build(m: Match, extras: PreviewExtras?, boot: Fpl.Boot?, detail: MatchDetail? = null): KeyPlayers {
            val h = m.home.club.id
            val a = m.away.club.id
            val lb = extras?.scorers != null && extras.assisters != null
            fun scorer(id: String) = if (lb) MatchCentre.leaderOf(extras!!.scorers!!, id)?.let { it.copy(xg = extras.xg[it.ref.id]) }
                else boot?.let { MatchCentre.fplLeaderOf(it, id, goals = true) }
            fun assister(id: String) = if (lb) MatchCentre.leaderOf(extras!!.assisters!!, id) else boot?.let { MatchCentre.fplLeaderOf(it, id, goals = false) }
            val scorers = scorer(h) to scorer(a)
            val assisters = assister(h) to assister(a)
            val penalties = boot?.penaltyTaker(h) to boot?.penaltyTaker(a)
            val now = AppClock.now()
            val ids = (scorers.toList() + assisters.toList()).filterNotNull().map { it.ref.id } + penalties.toList().filterNotNull().map { it.plId }
            val flags = if (boot == null) emptyMap() else ids.mapNotNull { id ->
                boot[id]?.let { MatchCentre.newsRow(it, now) }?.takeIf { it.status != MatchCentre.NewsStatus.BanRisk }?.let { id to it }
            }.toMap()
            fun missing(lineup: com.plbox.app.model.Lineup?, men: List<String?>): List<String> =
                if (lineup == null || lineup.starters.size < 11) emptyList() else men.filterNotNull().filter { lineup.find(it) == null }
            val notInSquad = (
                missing(detail?.homeLineup, listOf(scorers.first?.ref?.id, assisters.first?.ref?.id, penalties.first?.plId)) +
                    missing(detail?.awayLineup, listOf(scorers.second?.ref?.id, assisters.second?.ref?.id, penalties.second?.plId))
                ).toSet()
            return KeyPlayers(scorers, assisters, penalties, flags, notInSquad)
        }
    }
}

// ---- 1. Team news -------------------------------------------------------------------------------

@Composable
private fun TeamNewsCard(
    club: Club,
    news: MatchCentre.TeamNews,
    boot: com.plbox.app.data.Fpl.Boot?,
    squad: Map<String, com.plbox.app.model.PlayerRef>,
    article: com.plbox.app.model.NewsItem?,
    modifier: Modifier = Modifier,
) {
    val colors = PlTheme.colors
    val reduced = rememberReducedMotion()
    var more by rememberSaveable(club.id) { mutableStateOf(false) }
    val open = com.plbox.app.ui.news.rememberNewsOpenerFrom()
    // One name resolver for Preview and Line-ups "Also unavailable", Today's rule ("Xavi", "van de Ven").
    val row: @Composable (MatchCentre.NewsRow) -> Unit = { r -> PlayerNewsRow(r, club, name = newsName(r.ref, boot, squad)) }
    DetailCard(modifier, padding = 16.dp) {
        ClubLabel(club, trailing = if (news.full) null else "Current availability")
        Spacer(Modifier.height(4.dp))
        if (news.rows.isEmpty()) {
            Text(
                "No reported absences",
                style = PlTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
            )
        } else {
            // One booking from a ban is its own group after the rest, never folded into "+n more"; the 6 cap counts
            // it too ("Max 6 per side, then +n"): 6 − ban rows of Out / Suspended / Doubtful, "+n more", then the ban rows.
            val (flagged, ban) = TeamNewsRules.split(news.rows)
            val cap = (6 - ban.size).coerceAtLeast(0)
            flagged.take(cap).forEach { row(it) }
            val rest = flagged.drop(cap)
            if (rest.isNotEmpty()) {
                AnimatedVisibility(
                    visible = more,
                    enter = if (reduced) EnterTransition.None else expandVertically(PlTheme.motion.defaultSpatialSpec()) + fadeIn(PlTheme.motion.defaultEffectsSpec()),
                    exit = if (reduced) ExitTransition.None else shrinkVertically(PlTheme.motion.defaultSpatialSpec()) + fadeOut(PlTheme.motion.fastEffectsSpec()),
                ) {
                    Column { rest.forEach { row(it) } }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = Space.touch)
                        .clip(RoundedCornerShape(Radii.smallTile))
                        .clickable(role = Role.Button) { more = !more },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (more) "Show fewer" else "+${rest.size} more",
                        style = PlTheme.typography.labelLarge,
                        color = colors.primary,
                        modifier = Modifier.weight(1f),
                    )
                    Chevron(more)
                }
            }
            if (ban.isNotEmpty()) {
                if (flagged.isNotEmpty()) Spacer(Modifier.height(8.dp))
                ban.forEach { row(it) }
            }
        }
        // §4.3 block 1: the club's own team-news article, opened in the story sheet.
        AnimatedVisibility(
            visible = article != null,
            enter = if (reduced) EnterTransition.None else expandVertically(PlTheme.motion.defaultSpatialSpec()) + fadeIn(PlTheme.motion.defaultEffectsSpec()),
            exit = if (reduced) ExitTransition.None else shrinkVertically(PlTheme.motion.defaultSpatialSpec()) + fadeOut(PlTheme.motion.fastEffectsSpec()),
        ) {
            val item = article ?: return@AnimatedVisibility
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = Space.touch)
                    .clip(RoundedCornerShape(Radii.smallTile))
                    .clickable(role = Role.Button, onClickLabel = "Read ${club.shortName} team news") { open(item, null) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${club.shortName} team news · Read",
                    style = PlTheme.typography.labelLarge,
                    color = colors.primary,
                    modifier = Modifier.weight(1f),
                )
                PlIcon(PlIcons.chevronRight, null, size = 20.dp, tint = colors.primary)
            }
        }
    }
}

// ---- 2. Table and stakes --------------------------------------------------------------------------

@Composable
private fun TableCard(m: Match, h: StandingRow, a: StandingRow, stakes: MatchCentre.Stakes?, followed: Club?, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val gap = kotlin.math.abs(h.overall.points - a.overall.points)
    DetailCard(modifier) {
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = "Open the table") { nav.openTable() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Standing(m.home.club, h, Modifier.weight(1f), end = false)
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(96.dp)) {
                Text(if (gap == 0) "Level" else "$gap pts", style = PlTheme.typography.titleSmall, color = colors.onSurface)
                Text(if (gap == 0) "on points" else "apart", style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
            Standing(m.away.club, a, Modifier.weight(1f), end = true)
        }
        if (stakes != null && followed != null) {
            Spacer(Modifier.height(16.dp))
            Text(
                "Where ${followed.shortName} would stand",
                style = PlTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = MatchCentre.stakesLine(stakes, Format::ordinal) },
                horizontalArrangement = Arrangement.spacedBy(Space.groupGap),
            ) {
                listOf(Triple("Win", stakes.win, colors.win), Triple("Draw", stakes.draw, colors.draw), Triple("Defeat", stakes.loss, colors.loss))
                    .forEachIndexed { k, (label, pos, c) ->
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(groupShape(k, 3, outer = Radii.smallTile, inner = Radii.groupInner))
                                .background(colors.well)
                                .padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.size(24.dp, 4.dp).clip(RoundedCornerShape(50)).background(c))
                            Spacer(Modifier.height(6.dp))
                            Text(label, style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                            Text("→ ${Format.ordinal(pos)}", style = PlType.scoreS, color = colors.onSurface)
                        }
                    }
            }
            stakes.qualifier?.let {
                Spacer(Modifier.height(6.dp))
                Text(it.replaceFirstChar { c -> c.uppercaseChar() }, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Standing(club: Club, row: StandingRow, modifier: Modifier, end: Boolean) {
    val colors = PlTheme.colors
    Column(modifier, horizontalAlignment = if (end) Alignment.End else Alignment.Start) {
        ClubCrest(club, 32.dp)
        Spacer(Modifier.height(6.dp))
        Text(Format.ordinal(row.position), style = PlType.scoreM, color = colors.onSurface)
        Text("${club.shortName} · ${row.overall.points} pts", style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}

// ---- 3. Form -----------------------------------------------------------------------------------

@Composable
private fun FormCard(m: Match, home: List<Match>, away: List<Match>, modifier: Modifier = Modifier) {
    DetailCard(modifier, padding = 12.dp) {
        FormLine(m.home.club, home)
        Spacer(Modifier.height(8.dp))
        FormLine(m.away.club, away)
    }
}

/** A club's last 5 (oldest → newest): result pill, opponent crest with H/A, score; each opens its match. */
@Composable
private fun FormLine(club: Club, matches: List<Match>) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(84.dp).padding(start = 4.dp)) {
            ClubCrest(club, 24.dp)
            Spacer(Modifier.height(4.dp))
            Text(club.shortName, style = PlTheme.typography.labelMedium, color = colors.onSurface, maxLines = 1)
        }
        // Each line its own origin: a meeting of the two clubs can sit in both lines, and shared keys must be unique.
        val from = "${Origins.FORM}-${club.id}"
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
            matches.takeLast(5).forEachIndexed { k, f ->
                val r = f.resultFor(club.id)
                val opp = f.opponentOf(club.id)
                val home = f.isHome(club.id)
                val newest = k == matches.takeLast(5).lastIndex
                Column(
                    Modifier
                        .width(52.dp)
                        .clip(RoundedCornerShape(Radii.smallTile))
                        .clickable(onClickLabel = "Open match") { nav.openMatch(f.id, from = from) }
                        .testTag("match-row")
                        .padding(vertical = 6.dp)
                        .clearAndSetSemantics {
                            contentDescription = "${r?.name ?: ""} ${if (home) "at home to" else "away at"} ${opp.club.shortName}, ${Format.score(f) ?: ""}"
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(PlTheme.shapes.result)
                            .background(r?.let { colors.result(it) } ?: colors.chip)
                            .then(if (newest) Modifier.padding(0.dp) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(r?.letter ?: "–", style = PlType.score2XS, color = colors.onResult)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // The opponent's crest flies to its place in the match header; the score to the ScoreBlock.
                        ClubCrest(opp.club, 16.dp, clickable = false, sharedKey = SharedKeys.matchCrest(f.id, !home, from))
                        Spacer(Modifier.width(3.dp))
                        Text(if (home) "H" else "A", style = PlTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                    Text(
                        Format.score(f.home.score, f.away.score) ?: "",
                        style = PlTheme.typography.labelSmall,
                        color = colors.onSurface,
                        modifier = Modifier.sharedScoreBug(SharedKeys.scoreBug(f.id, from)),
                    )
                }
            }
        }
    }
}

// ---- 4. Previous meetings --------------------------------------------------------------------------

@Composable
private fun MeetingRow(meeting: Match, index: Int, count: Int, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    // Every meeting involves both clubs: no follow tint or edge bars here (they would mark every row).
    val bg = colors.card
    val d = meeting.kickoff.atZone(Format.zone()).toLocalDate()
    val eyebrow = listOfNotNull(Format.monthYear(d), Format.ground(meeting.venue)).joinToString(" · ")
    Column(
        modifier
            .padding(horizontal = Space.screen)
            .padding(bottom = Space.groupGap)
            .fillMaxWidth()
            .clip(groupShape(index, count))
            .background(bg),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(eyebrow, style = PlTheme.typography.labelSmall, color = colors.caption, modifier = Modifier.weight(1f))
            if (MatchCentre.isThisSeason(meeting)) {
                Box(Modifier.clip(RoundedCornerShape(50)).background(colors.chip).padding(horizontal = 8.dp, vertical = 2.dp)) {
                    Text("Reverse fixture", style = PlTheme.typography.labelSmall, color = colors.onSurface)
                }
            }
        }
        NoFollowTint(meeting) { ScoreLineRow(meeting, shape = RectangleShape, container = bg, sharedFrom = Origins.MEETINGS) }
    }
}

// ---- 5. Venue form and season -----------------------------------------------------------------------

@Composable
private fun VenueCard(m: Match, v: MatchCentre.VenueForm, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val (hc, ac) = rememberMatchColors(m)
    DetailCard(modifier) {
        Row(Modifier.fillMaxWidth()) {
            VenueRecord(m.home.club, "at home", v.home, Modifier.weight(1f), end = false)
            Spacer(Modifier.width(12.dp))
            VenueRecord(m.away.club, "away", v.away, Modifier.weight(1f), end = true)
        }
        if (v.season.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text("This season · league rank", style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            v.season.forEachIndexed { k, l -> RankedRow(l, hc, ac, k) }
        }
    }
}

@Composable
private fun VenueRecord(club: Club, where: String, r: Record, modifier: Modifier, end: Boolean) {
    val colors = PlTheme.colors
    Column(modifier, horizontalAlignment = if (end) Alignment.End else Alignment.Start) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!end) { ClubCrest(club, 20.dp); Spacer(Modifier.width(6.dp)) }
            Text("${club.shortName} $where", style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            if (end) { Spacer(Modifier.width(6.dp)); ClubCrest(club, 20.dp) }
        }
        Spacer(Modifier.height(6.dp))
        Text("W${r.won} D${r.drawn} L${r.lost}", style = PlType.scoreS, color = colors.onSurface)
        Text("${r.goalsFor}${Format.DASH}${r.goalsAgainst} · ${r.points} pts", style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}

/** A mirrored row with league ranks under each value and twin bars from the centre. */
@Composable
private fun RankedRow(l: MatchCentre.RankedLine, homeColor: Color, awayColor: Color, index: Int) {
    val colors = PlTheme.colors
    val reveal = rememberReveal(index * PlMotion.STAT_BAR_STAGGER_MS)
    val fmt: (Double) -> String = if (l.format == StatFormat.Decimal) Format::xgSeason else { v -> v.toInt().toString() }
    val homeLeads = if (l.lowerIsBetter) l.home < l.away else l.home > l.away
    val awayLeads = if (l.lowerIsBetter) l.away < l.home else l.away > l.home
    Column(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 6.dp).clearAndSetSemantics {
            contentDescription = "${l.label}: ${fmt(l.home)}${l.homeRank?.let { " (${Format.ordinal(it)})" } ?: ""} to ${fmt(l.away)}${l.awayRank?.let { " (${Format.ordinal(it)})" } ?: ""}"
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(72.dp)) {
                Text(fmt(l.home), style = PlType.scoreS, color = if (homeLeads) colors.onSurface else colors.onSurfaceVariant)
                l.homeRank?.let { Text(Format.ordinal(it), style = PlTheme.typography.labelSmall, color = colors.caption) }
            }
            Text(l.label, style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Column(Modifier.width(72.dp), horizontalAlignment = Alignment.End) {
                Text(fmt(l.away), style = PlType.scoreS, color = if (awayLeads) colors.onSurface else colors.onSurfaceVariant)
                l.awayRank?.let { Text(Format.ordinal(it), style = PlTheme.typography.labelSmall, color = colors.caption) }
            }
        }
        Spacer(Modifier.height(4.dp))
        Canvas(Modifier.fillMaxWidth().height(6.dp)) {
            val gap = 4.dp.toPx()
            val half = (size.width - gap) / 2f
            val r = CornerRadius(size.height / 2)
            drawRoundRect(colors.well, Offset.Zero, Size(half, size.height), r)
            drawRoundRect(colors.well, Offset(half + gap, 0f), Size(half, size.height), r)
            val top = max(l.home, l.away)
            if (top <= 0.0) return@Canvas
            val hw = half * (l.home / top).toFloat() * reveal.value
            val aw = half * (l.away / top).toFloat() * reveal.value
            if (hw > 0f) drawRoundRect(if (homeLeads || l.home == l.away) homeColor else homeColor.copy(alpha = 0.45f), Offset(half - hw, 0f), Size(hw, size.height), r)
            if (aw > 0f) drawRoundRect(if (awayLeads || l.home == l.away) awayColor else awayColor.copy(alpha = 0.45f), Offset(half + gap, 0f), Size(aw, size.height), r)
        }
    }
}

// ---- 6. Key players ---------------------------------------------------------------------------------

@Composable
private fun KeyPlayers(m: Match, k: KeyPlayers, modifier: Modifier = Modifier) {
    val (homeFill, awayFill) = remember(m) { ClubColors.panels(m.home.club, m.away.club) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.cardGap)) {
        if (k.scorers.toList().any { it != null }) FaceOff(m, "Top scorer", "goals", k.scorers, k, homeFill, awayFill, Origins.KEY_SCORERS)
        if (k.assisters.toList().any { it != null }) FaceOff(m, "Top assister", "assists", k.assisters, k, homeFill, awayFill, Origins.KEY_ASSISTS)
        if (k.penalties.toList().any { it != null }) PenaltyTakers(m, k.penalties, k)
    }
}

/**
 * PlayerFaceOff (design.md 3.8): two connected PlayerCutoutPanels (188 × 216, 4 dp seam, clash rule), the value in
 * scoreXL with its unit, the surname on the plate; an FPL flag (out, doubtful) pinned under the label.
 */
@Composable
private fun FaceOff(
    m: Match,
    label: String,
    unit: String,
    men: Pair<MatchCentre.KeyMan?, MatchCentre.KeyMan?>,
    k: KeyPlayers,
    homeFill: Color,
    awayFill: Color,
    origin: String,
) {
    Row(Modifier.padding(horizontal = Space.screen).fillMaxWidth().height(216.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val both = men.first != null && men.second != null
        listOf(Triple(men.first, m.home.club, homeFill), Triple(men.second, m.away.club, awayFill)).forEachIndexed { i, (man, club, fill) ->
            if (man == null) return@forEachIndexed
            val shape = when {
                !both -> RoundedCornerShape(Radii.groupOuter)
                i == 0 -> RoundedCornerShape(topStart = Radii.groupOuter, bottomStart = Radii.groupOuter, topEnd = Radii.groupInner, bottomEnd = Radii.groupInner)
                else -> RoundedCornerShape(topStart = Radii.groupInner, bottomStart = Radii.groupInner, topEnd = Radii.groupOuter, bottomEnd = Radii.groupOuter)
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                PlayerCutoutPanel(
                    playerId = man.ref.id,
                    name = man.ref.name,
                    palette = club.palette,
                    modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                    size = CutoutSize.XL,
                    shirt = man.ref.shirt,
                    shape = shape,
                    fill = fill,
                    label = label,
                    value = "${man.value}",
                    unit = listOfNotNull(if (man.value == 1) unit.removeSuffix("s") else unit, man.xg?.let { "xG ${Format.xgSeason(it)}" }).joinToString(" · "),
                    sharedFrom = origin,
                    clubId = club.id,
                )
                markOf(k, man.ref.id)?.let { (text, fill) ->
                    StatusPill(text, fill, Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = 36.dp))
                }
            }
        }
    }
}

/** A key man's availability mark: "Not in squad" once the XI is out, else his FPL flag ("Out", "Doubtful 75%"). */
@Composable
private fun markOf(k: KeyPlayers, id: String): Pair<String, Color>? = when {
    id in k.notInSquad -> "Not in squad" to PlTheme.colors.loss
    else -> k.flags[id]?.let { MatchCentre.statusText(it) to statusColor(it.status) }
}

@Composable
private fun PenaltyTakers(m: Match, takers: Pair<Fpl.Player?, Fpl.Player?>, k: KeyPlayers) {
    val colors = PlTheme.colors
    DetailCard {
        Text("Penalty takers", style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(takers.first to m.home.club, takers.second to m.away.club).forEach { (p, club) ->
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    if (p != null) {
                        PlayerAvatar(p.plId, AvatarSize.L, club.palette, name = p.name, sharedFrom = Origins.KEY_PENALTIES, clubId = club.id)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            val mark = markOf(k, p.plId)
                            Text(p.name.surname, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 1)
                            Text(
                                mark?.first ?: club.shortName,
                                style = PlTheme.typography.bodySmall,
                                color = if (mark != null) colors.loss else colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---- 7. Head to head ------------------------------------------------------------------------------

/**
 * H2HBar (design.md 3.8): three connected segments — home wins on the home field, draws on chip, away wins on the
 * away field (clash rule) — each ∝ its count (min 88 dp), with the all-time line and goals, clean sheets and home
 * wins under it.
 */
@Composable
private fun H2HCard(m: Match, h: AllTimeH2H, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val (homeFill, awayFill) = remember(m) { ClubColors.panels(m.home.club, m.away.club) }
    val total = h.homeWins + h.draws + h.awayWins
    Column(modifier.padding(horizontal = Space.screen).fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(112.dp)) {
            val seam = 4.dp
            val widths = segmentWidths(listOf(h.homeWins, h.draws, h.awayWins), maxWidth - seam * 2, 88.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(seam)) {
                val segs = listOf(
                    Triple(h.homeWins, "${m.home.club.shortName} wins", 0),
                    Triple(h.draws, "Draws", 1),
                    Triple(h.awayWins, "${m.away.club.shortName} wins", 2),
                )
                segs.forEach { (n, label, i) ->
                    val shape = when (i) {
                        0 -> RoundedCornerShape(topStart = Radii.card, bottomStart = Radii.card, topEnd = Radii.groupInner, bottomEnd = Radii.groupInner)
                        2 -> RoundedCornerShape(topStart = Radii.groupInner, bottomStart = Radii.groupInner, topEnd = Radii.card, bottomEnd = Radii.card)
                        else -> RoundedCornerShape(Radii.groupInner)
                    }
                    val content: @Composable () -> Unit = {
                        Column(Modifier.fillMaxWidth().fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            com.plbox.app.ui.components.CountUpNumber(n.toDouble(), style = PlType.scoreXL)
                            Text(label, style = PlTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                    val w = widths[i]
                    val mod = Modifier.width(w).fillMaxHeight().clearAndSetSemantics { contentDescription = "$label: $n" }
                    when (i) {
                        0 -> ClubPanel(m.home.club.palette, mod, shape = shape, fill = homeFill) { content() }
                        2 -> ClubPanel(m.away.club.palette, mod, shape = shape, fill = awayFill) { content() }
                        else -> Box(mod.clip(shape).background(colors.chip)) {
                            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides colors.onSurface) { content() }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("All-time Premier League · $total meetings", style = PlTheme.typography.labelMedium, color = colors.onSurface)
        val extra = listOfNotNull(
            "Goals ${h.homeGoals}${Format.DASH}${h.awayGoals}",
            if (h.homeCleanSheets + h.awayCleanSheets > 0) "Clean sheets ${h.homeCleanSheets}${Format.DASH}${h.awayCleanSheets}" else null,
            if (h.homeHomeWins + h.awayHomeWins > 0) "Home wins ${h.homeHomeWins}${Format.DASH}${h.awayHomeWins}" else null,
        ).joinToString(" · ")
        Text(extra, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}

/** Widths ∝ counts with a floor of [min] each (the floor's cost is shared by the larger segments). */
internal fun segmentWidths(counts: List<Int>, total: Dp, min: Dp): List<Dp> {
    val n = counts.size
    if (n == 0) return emptyList()
    val sum = counts.sum().toFloat()
    if (sum <= 0f || total <= min * n) return List(n) { total / n }
    val free = total - min * n
    return counts.map { min + free * (it / sum) }
}

// ---- 8. Officials and managers ---------------------------------------------------------------------

@Composable
private fun OfficialsCard(officials: List<Official>, managers: List<Pair<Club, PersonName?>>, modifier: Modifier = Modifier, tv: com.plbox.app.data.ext.TvListing? = null) {
    val colors = PlTheme.colors
    DetailCard(modifier) {
        if (tv != null) {
            TvRow(tv)
            if (officials.isNotEmpty() || managers.any { it.second != null }) Spacer(Modifier.height(4.dp))
        }
        if (managers.any { it.second != null }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                managers.forEach { (club, name) ->
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        ClubCrest(club, 24.dp)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Manager", style = PlTheme.typography.labelSmall, color = colors.caption)
                            Text(name?.let(Format::full) ?: Format.DASH, style = PlTheme.typography.titleSmall, color = colors.onSurface)
                        }
                    }
                }
            }
            if (officials.isNotEmpty()) Spacer(Modifier.height(12.dp))
        }
        // The referee and the VAR only: assistants and the fourth official are noise here.
        officials.filter { officialRole(it.role) == "Referee" || officialRole(it.role) == "VAR" }.forEach { o ->
            Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    officialRole(o.role),
                    style = PlTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.width(96.dp),
                )
                Text(o.name, style = PlTheme.typography.bodyMedium, color = colors.onSurface, modifier = Modifier.weight(1f))
            }
        }
    }
}

private fun officialRole(r: String): String = when {
    r.equals("Main", true) || r.equals("Referee", true) -> "Referee"
    r.startsWith("Assistant Referee", true) -> "Assistant"
    r.equals("Fourth official", true) -> "Fourth official"
    r.equals("Video Assistant Referee", true) -> "VAR"
    r.equals("Assistant VAR Official", true) -> "Assistant VAR"
    else -> r
}

// ---- 9. Reading ---------------------------------------------------------------------------------

@Composable
private fun ReadingRow(n: NewsItem, index: Int, count: Int, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val open = rememberNewsOpener()
    Row(
        modifier
            .padding(horizontal = Space.screen)
            .padding(bottom = Space.groupGap)
            .fillMaxWidth()
            .clip(groupShape(index, count))
            .background(colors.card)
            .clickable(onClickLabel = "Read") { open(n) }
            .heightIn(min = 96.dp)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(n.title, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 3)
            Spacer(Modifier.height(4.dp))
            Text(Format.ago(n.published), style = PlTheme.typography.labelSmall, color = colors.caption)
        }
        if (n.image != null) {
            Spacer(Modifier.width(12.dp))
            NewsImage(n.image, Modifier.width(112.dp), aspect = 4f / 3f, shape = RoundedCornerShape(Radii.smallTile))
        }
    }
}
