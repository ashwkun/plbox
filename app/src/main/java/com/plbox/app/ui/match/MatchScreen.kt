package com.plbox.app.ui.match

import com.plbox.app.ui.media.goalMoments
import androidx.compose.runtime.CompositionLocalProvider
import com.plbox.app.ui.components.rememberEntranceWindow
import com.plbox.app.ui.components.LocalEntranceWindow
import com.plbox.app.ui.components.PageRefreshBox
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.R
import com.plbox.app.app
import com.plbox.app.data.matchcentre.CentreBuilder
import com.plbox.app.data.matchcentre.MatchControl
import com.plbox.app.ui.MatchViewModel
import com.plbox.app.ui.components.BellFab
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.feedViewModel
import com.plbox.app.ui.nav.DetailScaffold
import com.plbox.app.ui.nav.DetailSection
import com.plbox.app.ui.nav.FloatingBackButton
import com.plbox.app.ui.nav.LocalAppActions
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.nav.LocalShellData
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import com.plbox.app.ui.nav.Sections
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.TintedToward
import com.plbox.app.ui.theme.groupShape

/**
 * Match centre (content.md 4; design.md 3.8), route `match/{id}?section=`.
 *
 * Fixed signature (the shell calls it): [matchId] is the PL match id; [section] a section key (`live`, `summary`,
 * `stats`, `lineups`, `commentary`, `preview`, `table`, `info`) or null for the state's default. [from] is the
 * shared-element origin the match was opened from (null for deep links).
 *
 * Two view models: [MatchViewModel] (MATCH detail, shared with the Stats, Line-ups and Preview sections) and
 * [MatchCentreViewModel] (COMMENTARY, MOMENTUM, CONTENT, tables, FPL), which builds the whole [CentreModel]
 * off the main thread. Tabs follow 4.2 and never yank (Principle 8, [MatchTabs]).
 */
@Composable
fun MatchScreen(matchId: String, section: String?, from: String? = null) {
    val app = LocalContext.current.app
    val vm = feedViewModel(key = matchId) { MatchViewModel(app, matchId) }
    val centre = feedViewModel(key = "centre:$matchId") { MatchCentreViewModel(app, matchId, vm.detail.state, vm.cached) }
    val load by vm.detail.state.collectAsStateWithLifecycle()
    val model by centre.model.collectAsStateWithLifecycle()
    val loadingMore by centre.loadingMore.collectAsStateWithLifecycle()
    val shellWeek = LocalShellData.current.value?.week
    // Opening a match brings back its Live Update if it was swiped away or unpinned (the watcher re-pins it on a
    // nudge rather than at its next poll).
    LaunchedEffect(matchId) {
        val revealed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.plbox.app.live.AlertStore(app).reveal(matchId)
        }
        if (revealed) com.plbox.app.live.LiveMatchService.start(app, poke = true)
    }
    val detail = load.value
    val base = detail?.match ?: model?.match ?: vm.cached ?: shellWeek?.firstOrNull { it.id == matchId }
    // The model's clock is moved on to the newest minute the page shows (CentreClock): the pill and bar follow it.
    val match = base?.let { b ->
        val mm = model?.match?.takeIf { it.id == b.id && it.half != null && it.clockMinutes != null }
        if (mm == null) b else com.plbox.app.data.matchcentre.CentreClock.bump(b, listOf(mm.half!! to mm.clockMinutes!!))
    }
    // The blank skeleton cross-fades into the screen once a match is known (defaultEffects), never a cut.
    androidx.compose.animation.Crossfade(match != null, animationSpec = PlTheme.motion.defaultEffectsSpec(), label = "match-blank") { ready ->
        if (!ready || match == null) MatchBlank(failed = load.failed, error = load.error, onRetry = vm::refresh)
        else MatchLoaded(matchId, section, from, vm, centre, load, model, loadingMore, detail, match)
    }
}

@Composable
private fun MatchLoaded(
    matchId: String,
    section: String?,
    from: String?,
    vm: MatchViewModel,
    centre: MatchCentreViewModel,
    load: com.plbox.app.ui.Load<com.plbox.app.model.MatchDetail>,
    model: com.plbox.app.data.matchcentre.CentreModel?,
    loadingMore: Boolean,
    detail: com.plbox.app.model.MatchDetail?,
    match: com.plbox.app.model.Match,
) {
    val app = LocalContext.current.app
    val settings = LocalSettings.current
    val actions = LocalAppActions.current
    val (homeFill, awayFill) = remember(match.home.club.id, match.away.club.id) { ClubColors.panels(match.home.club, match.away.club) }
    val lightIcons = remember(homeFill, awayFill) { (ClubColors.luminance(homeFill) + ClubColors.luminance(awayFill)) / 2 < 0.5 }

    // Opened live: the live order stays when the whistle goes with the screen open (4.5, 4.8).
    var openedLive by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val phase = model?.situation?.phase
    LaunchedEffect(phase != null) { if (openedLive == null && phase != null) openedLive = phase.live }
    val keptLive = openedLive == true && phase != null && (phase.finished || phase == com.plbox.app.data.matchcentre.Phase.Abandoned)

    // Tabs: the model's (4.2) merged into what the row already shows, so nothing vanishes or jumps. Until the model
    // has MATCH detail (S3 needs the XIs), one page holds the route's section, else the tab the match's state opens
    // on: a real page under its real key, so the first full tab set keeps it in place (no placeholder is swapped).
    val ready = model?.let { it.detailLoaded || load.failed } == true
    val hint = rememberSaveable { section?.takeIf { it in MatchTabs.ALL } ?: MatchTabs.hint(match) }
    var shown by remember { mutableStateOf<List<String>?>(null) }
    var lastWanted by remember { mutableStateOf<List<String>?>(null) }
    val wanted = model?.tabs?.takeIf { ready }
    val merged = remember(wanted, shown) { wanted?.let { MatchTabs.merge(shown, it, lastWanted) } }
    val keys = merged?.order ?: listOf(hint)
    // Tabs a merge brought in carry the row's "new" mark until each is first opened (content.md 4.2).
    var newKeys by rememberSaveable { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(merged) {
        if (merged != null) {
            shown = merged.order
            lastWanted = wanted
            if (merged.added.isNotEmpty()) newKeys = newKeys + merged.added
        }
    }
    val sections = remember(keys) { keys.map(MatchTabs::section) }

    // In-page jumps ("All stats", the XIs → Line-ups) and route changes both drive the scaffold's section.
    var requested by rememberSaveable { mutableStateOf(section) }
    LaunchedEffect(section) { requested = section }
    // Opening a tab clears its "new" mark.
    LaunchedEffect(requested) { requested?.let { if (it in newKeys) newKeys = newKeys - it } }
    val onSection: (String) -> Unit = { k -> if (k in keys) requested = k }

    // The header draws what it last showed for this match until its model is built (no jump on a revisit).
    val seed = remember(matchId) { HeaderSeeds[matchId] }
    LaunchedEffect(model?.header, phase) {
        val m = model ?: return@LaunchedEffect
        HeaderSeeds[matchId] = HeaderSeed(m.header, m.situation.phase)
    }
    // The shapes each side starts in, noted before kick-off for the S4–S8 pitch (StartingXi).
    LaunchedEffect(detail?.homeLineup, detail?.awayLineup) {
        val d = detail ?: return@LaunchedEffect
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val store = com.plbox.app.data.matchcentre.FirstXiStore(app)
            store.note(d.match, d.homeLineup)
            store.note(d.match, d.awayLineup)
        }
    }
    // While this screen is resumed, the match's own goal / red / penalty alerts land silently (VisibleMatch).
    androidx.lifecycle.compose.LifecycleResumeEffect(matchId) {
        com.plbox.app.live.VisibleMatch.show(matchId)
        onPauseOrDispose { com.plbox.app.live.VisibleMatch.hide(matchId) }
    }

    // Pull to refresh: every feed of the screen, forced (MATCH, COMMENTARY, MOMENTUM, CONTENT, the tables, FPL).
    val centreLoads = listOf(centre.live.state, centre.content.state, centre.tables.state).map { it.collectAsStateWithLifecycle().value.refreshing }
    val refreshing = load.refreshing || centreLoads.any { it }

    // Media enrichments (content.md E4–E7): photos, venue, videos, weather; each absent when its source fails.
    val mediaLoad = com.plbox.app.ui.media.rememberMatchMedia(app, match)
    val media = remember(mediaLoad, model) { mediaLoad.copy(goals = model?.goalMoments.orEmpty(), names = model?.names) }

    // E1–E3 (ratings, UK TV, shot map) for the header and every tab; absent until loaded or when a source fails.
    ProvideMatchExtras(app, matchId, vm.detail.state) {
    TintedToward(homeFill) {
      PageRefreshBox(refreshing = refreshing, onRefresh = { vm.refresh(); centre.refresh() }) {
        DetailScaffold(
            sections = sections,
            section = requested,
            // ci/capture.sh checks for this before recording the open-match clip (A30).
            modifier = Modifier.testTag("match-screen"),
            header = { MatchHeader(match, model, homeFill, awayFill, from, model?.otherFollowed.orEmpty(), seed) },
            compactBarFill = PlTheme.colors.ink,
            compactBar = { MatchBar(match) },
            headerLuminanceLight = lightIcons,
            fab = if (model?.header?.control == MatchControl.Bell) {
                { BellFab(on = settings.alertsOn(match), onToggle = { actions.setMatchAlerts(match, it) }) }
            } else null,
            onSectionChange = { requested = it; newKeys = newKeys - it },
            // Tabs that appeared while the screen was open carry the toolbar's "new" dot until visited (B7, A16 e).
            newKeys = newKeys,
        ) { s, padding ->
          CompositionLocalProvider(LocalEntranceWindow provides rememberEntranceWindow(), com.plbox.app.ui.media.LocalMatchMedia provides media) {
            when (s.key) {
                CentreBuilder.LIVE, CentreBuilder.SUMMARY -> MatchLiveSection(model, padding, keptLive, onSection)
                CentreBuilder.STATS -> MatchStatsSection(detail, padding)
                CentreBuilder.LINEUPS -> MatchLineupsSection(detail, padding)
                CentreBuilder.COMMENTARY -> MatchCommentarySection(model, padding, keptLive, loadingMore, centre::loadMore)
                CentreBuilder.INFO -> MatchInfoSection(model, padding)
                CentreBuilder.PREVIEW -> MatchPreviewSection(detail, padding)
                else -> MatchLiveSection(null, padding, keptLive = false, onSection = onSection)
            }
          }
        }
      }
    }
    }
}

/** The compact bar (on ink): crests, abbreviations, the rolling score (or kick-off time) and the state chip. */
@Composable
private fun androidx.compose.foundation.layout.RowScope.MatchBar(match: com.plbox.app.model.Match) {
    val colors = PlTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        com.plbox.app.ui.components.ClubCrest(match.home.club, 24.dp, clickable = false, contentDescription = null)
        Text(match.home.club.abbr, style = com.plbox.app.ui.theme.PlType.scoreXS, color = colors.onInk)
        val abandoned = match.abandonedScore
        val home = abandoned?.first ?: match.home.score
        val away = abandoned?.second ?: match.away.score
        if ((match.hasScore || abandoned != null) && home != null && away != null) {
            com.plbox.app.ui.components.AnimatedScore(home, away, com.plbox.app.ui.theme.PlType.scoreS, color = if (match.abandoned) colors.onInkVariant else colors.onInk)
        } else {
            Text(com.plbox.app.ui.components.BugText.time(match), style = com.plbox.app.ui.theme.PlType.scoreS, color = colors.onInk)
        }
        Text(match.away.club.abbr, style = com.plbox.app.ui.theme.PlType.scoreXS, color = colors.onInk)
        com.plbox.app.ui.components.ClubCrest(match.away.club, 24.dp, clickable = false, contentDescription = null)
    }
    androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
    // The chip swaps at KO, HT, the restart and FT (PhaseSwitch); while live it rolls its minute in place.
    com.plbox.app.ui.components.PhaseSwitch(match) { m ->
        when {
            m.abandoned -> com.plbox.app.ui.components.StatusChip("Abandoned")
            m.state == com.plbox.app.model.MatchState.Live -> com.plbox.app.ui.components.LiveChip(m.clockLabel, stopped = m.suspended)
            m.state == com.plbox.app.model.MatchState.HalfTime -> com.plbox.app.ui.components.StatusChip("HT")
            m.state == com.plbox.app.model.MatchState.FullTime -> com.plbox.app.ui.components.StatusChip("FT")
            m.state == com.plbox.app.model.MatchState.Postponed -> com.plbox.app.ui.components.StatusChip("P–P")
            else -> com.plbox.app.ui.components.StatusChip(com.plbox.app.ui.components.BugText.time(m))
        }
    }
}

/**
 * The tab row's never-yank merge (content.md 4.2, Principle 8): tabs already shown keep their order and stay until
 * the screen is left; Live at kick-off goes first; Summary takes Live's slot at full time; any other new tab is
 * appended at the end.
 */
internal object MatchTabs {
    const val LOADING = "loading"
    /** The most sections the match centre's toolbar holds, in every state. */
    const val MAX = 4
    val ALL = setOf(
        CentreBuilder.LIVE, CentreBuilder.SUMMARY, CentreBuilder.STATS, CentreBuilder.LINEUPS,
        CentreBuilder.COMMENTARY, CentreBuilder.PREVIEW, CentreBuilder.INFO,
    )
    val info = DetailSection(CentreBuilder.INFO, "Info", R.drawable.ic_info, R.drawable.ic_info_fill)
    /** Preview reads as an overview ('summarize'); 'info' is the S9 Info tab's alone. Never shown with Summary. */
    val preview = DetailSection(CentreBuilder.PREVIEW, "Preview", R.drawable.ic_summarize, R.drawable.ic_summarize_fill)

    fun section(key: String): DetailSection = when (key) {
        CentreBuilder.LIVE -> Sections.live
        CentreBuilder.SUMMARY -> Sections.summary
        CentreBuilder.STATS -> Sections.stats
        CentreBuilder.LINEUPS -> Sections.lineups
        CentreBuilder.COMMENTARY -> Sections.commentary
        CentreBuilder.INFO -> info
        CentreBuilder.PREVIEW -> preview
        else -> DetailSection(LOADING, "Match", R.drawable.ic_sports_soccer, R.drawable.ic_sports_soccer_fill)
    }

    /**
     * The tab a match opens on before its model is ready (4.2's defaults, from the state alone): Live while it is
     * on, Summary after, Info when called off, else Preview.
     */
    fun hint(m: com.plbox.app.model.Match): String = when {
        m.isLive -> CentreBuilder.LIVE
        m.state == com.plbox.app.model.MatchState.Postponed -> CentreBuilder.INFO
        m.isFinished || m.abandoned -> CentreBuilder.SUMMARY
        else -> CentreBuilder.PREVIEW
    }

    /** A merge's tab order, and the tabs it brought in (the row marks them new until each is first opened). */
    data class Merged(val order: List<String>, val added: Set<String>)

    /**
     * [shown] merged with [wanted]. [added] holds the keys the row didn't show before, and the state's new default
     * tab (wanted's first) when it differs from [previous]'s; nothing is new on the first merge.
     */
    fun merge(shown: List<String>?, wanted: List<String>, previous: List<String>? = null): Merged {
        if (shown.isNullOrEmpty()) return Merged(wanted, emptySet())
        val out = shown.toMutableList()
        if (CentreBuilder.SUMMARY in wanted && CentreBuilder.SUMMARY !in out) {
            val live = out.indexOf(CentreBuilder.LIVE)
            if (live >= 0) out[live] = CentreBuilder.SUMMARY else out.add(0, CentreBuilder.SUMMARY)
        }
        if (CentreBuilder.LIVE in wanted && CentreBuilder.LIVE !in out && CentreBuilder.SUMMARY !in out) out.add(0, CentreBuilder.LIVE)
        wanted.forEach { if (it !in out) out.add(it) }
        // Never more than MAX sections: past it, tabs the state no longer wants leave, oldest first (Preview
        // after kick-off once Stats arrives), so the toolbar always fits.
        while (out.size > MAX && out.any { it !in wanted }) out.remove(out.first { it !in wanted })
        val added = out.filterTo(LinkedHashSet()) { it !in shown }
        val default = wanted.firstOrNull()
        if (default != null && previous != null && previous.firstOrNull() != default && default in out) added += default
        return Merged(out, added)
    }
}

/**
 * Nothing to draw yet (a deep link to a match no list has loaded): a final-size header skeleton under the status
 * bar, then an error card if the load failed.
 */
@Composable
private fun MatchBlank(failed: Boolean, error: String?, onRetry: () -> Unit) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(Modifier.fillMaxSize().background(PlTheme.colors.surface)) {
        Column(Modifier.fillMaxWidth()) {
            Skeleton(Modifier.fillMaxWidth().height(top + 280.dp), RoundedCornerShape(bottomStart = Radii.hero, bottomEnd = Radii.hero))
            if (failed) {
                ErrorCard(error ?: "Couldn't load this match", onRetry, Modifier.padding(Space.screen))
            } else {
                Column(Modifier.padding(Space.screen), verticalArrangement = Arrangement.spacedBy(Space.groupGap)) {
                    repeat(4) { i -> Skeleton(Modifier.fillMaxWidth().height(56.dp), groupShape(i, 4)) }
                }
            }
        }
        FloatingBackButton(onColour = false, modifier = Modifier.padding(top = top + 8.dp, start = 8.dp))
    }
}
