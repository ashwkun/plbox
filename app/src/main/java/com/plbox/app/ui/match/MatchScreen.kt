package com.plbox.app.ui.match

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
import com.plbox.app.ui.nav.MatchCompactBar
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
    val detail = load.value
    val match = detail?.match ?: model?.match ?: vm.cached ?: shellWeek?.firstOrNull { it.id == matchId }
    if (match == null) {
        MatchBlank(failed = load.failed, error = load.error, onRetry = vm::refresh)
        return
    }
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
    // has MATCH detail (S3 needs the XIs), one placeholder page holds the route's section, so the first real tab set
    // opens on the route's section or the state's default without a swipe.
    val ready = model?.let { it.detailLoaded || load.failed } == true
    var shown by remember { mutableStateOf<List<String>?>(null) }
    val wanted = model?.tabs?.takeIf { ready }
    val keys = remember(wanted, shown) {
        if (wanted == null) listOf(section?.takeIf { it in MatchTabs.ALL } ?: MatchTabs.LOADING) else MatchTabs.merge(shown, wanted)
    }
    LaunchedEffect(keys) { if (wanted != null) shown = keys }
    val sections = remember(keys) { keys.map(MatchTabs::section) }

    // In-page jumps ("All stats", the XIs → Line-ups) and route changes both drive the scaffold's section.
    var requested by rememberSaveable { mutableStateOf(section) }
    LaunchedEffect(section) { requested = section }
    val onSection: (String) -> Unit = { k -> if (k in keys) requested = k }

    TintedToward(homeFill) {
        DetailScaffold(
            sections = sections,
            section = requested,
            header = { MatchHeader(match, model, homeFill, awayFill, from, model?.otherFollowed.orEmpty()) },
            compactBarFill = PlTheme.colors.ink,
            compactBar = { MatchCompactBar(match) },
            headerLuminanceLight = lightIcons,
            fab = if (model?.header?.control == MatchControl.Bell) {
                { BellFab(on = settings.alertsOn(match), onToggle = { actions.setMatchAlerts(match, it) }) }
            } else null,
            onSectionChange = { requested = it },
        ) { s, padding ->
            when (s.key) {
                CentreBuilder.LIVE, CentreBuilder.SUMMARY -> MatchLiveSection(model, padding, keptLive, onSection)
                CentreBuilder.STATS -> MatchStatsSection(detail, padding)
                CentreBuilder.LINEUPS -> MatchLineupsSection(detail, padding)
                CentreBuilder.COMMENTARY -> MatchCommentarySection(model, padding, keptLive, loadingMore, centre::loadMore)
                CentreBuilder.TABLE -> MatchTableSection(model, padding)
                CentreBuilder.INFO -> MatchInfoSection(model, padding)
                CentreBuilder.PREVIEW -> MatchPreviewSection(detail, padding)
                else -> MatchLiveSection(null, padding, keptLive = false, onSection = onSection)
            }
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
    val ALL = setOf(
        CentreBuilder.LIVE, CentreBuilder.SUMMARY, CentreBuilder.STATS, CentreBuilder.LINEUPS,
        CentreBuilder.COMMENTARY, CentreBuilder.PREVIEW, CentreBuilder.TABLE, CentreBuilder.INFO,
    )
    val table = DetailSection(CentreBuilder.TABLE, "Table", R.drawable.ic_format_list_numbered, R.drawable.ic_format_list_numbered_fill)
    val info = DetailSection(CentreBuilder.INFO, "Info", R.drawable.ic_info, R.drawable.ic_info_fill)

    fun section(key: String): DetailSection = when (key) {
        CentreBuilder.LIVE -> Sections.live
        CentreBuilder.SUMMARY -> Sections.summary
        CentreBuilder.STATS -> Sections.stats
        CentreBuilder.LINEUPS -> Sections.lineups
        CentreBuilder.COMMENTARY -> Sections.commentary
        CentreBuilder.TABLE -> table
        CentreBuilder.INFO -> info
        CentreBuilder.PREVIEW -> Sections.preview
        else -> DetailSection(LOADING, "Match", R.drawable.ic_sports_soccer, R.drawable.ic_sports_soccer_fill)
    }

    fun merge(shown: List<String>?, wanted: List<String>): List<String> {
        if (shown.isNullOrEmpty()) return wanted
        val out = shown.toMutableList()
        if (CentreBuilder.SUMMARY in wanted && CentreBuilder.SUMMARY !in out) {
            val live = out.indexOf(CentreBuilder.LIVE)
            if (live >= 0) out[live] = CentreBuilder.SUMMARY else out.add(0, CentreBuilder.SUMMARY)
        }
        if (CentreBuilder.LIVE in wanted && CentreBuilder.LIVE !in out && CentreBuilder.SUMMARY !in out) out.add(0, CentreBuilder.LIVE)
        wanted.forEach { if (it !in out) out.add(it) }
        return out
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
