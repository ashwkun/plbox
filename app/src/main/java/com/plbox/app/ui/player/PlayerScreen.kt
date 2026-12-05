package com.plbox.app.ui.player

import com.plbox.app.ui.components.rememberEntranceWindow
import com.plbox.app.ui.components.LocalEntranceWindow
import androidx.compose.animation.animateColorAsState
import com.plbox.app.ui.components.PageRefreshBox
import com.plbox.app.ui.components.HeaderBottomEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.R
import com.plbox.app.app
import com.plbox.app.model.AppClock
import com.plbox.app.model.Club
import com.plbox.app.model.Clubs
import com.plbox.app.model.PersonName
import com.plbox.app.model.Player
import com.plbox.app.ui.Format
import com.plbox.app.ui.club.NewsRow
import com.plbox.app.ui.club.entrance
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ClubPanel
import com.plbox.app.ui.components.CrestPlate
import com.plbox.app.ui.components.CutoutSize
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.Flag
import com.plbox.app.ui.components.FlagSize
import com.plbox.app.ui.components.LocalPanelFill
import com.plbox.app.ui.components.PlayerCutout
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.components.StaleBanner
import com.plbox.app.ui.feedViewModel
import com.plbox.app.ui.nav.DetailScaffold
import com.plbox.app.ui.nav.DetailSection
import com.plbox.app.ui.nav.ImmersiveHeader
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.PlayerCompactBar
import com.plbox.app.ui.nav.PlayerHint
import com.plbox.app.ui.nav.SharedKeys
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape

internal const val FROM_PLAYER_HEADER = "player-header"
internal const val FROM_THIS_MATCH = "player-this"
internal const val FROM_RECENT = "player-recent"
internal const val FROM_CAREER = "player-career"

/** Career rows shown before "Show all". */
private const val CAREER_FOLD = 6

/**
 * Player page (design.md 3.7, content.md 5.4), route `player/{playerId}`: an immersive header and a single scroll.
 *
 * Fixed signature (the shell calls it): [playerId] is the PL player id; [from] the shared-element origin (null for
 * deep links); [hint] what the tapped element knew (club, shirt, name), so the header draws its colour, number and
 * name on the first frame, before PLAYER loads.
 *
 * Body order (content.md 5.4): availability (FPL: attaches above "This match", not built here), This match (S3 to
 * the hold end), Season card with rank chips, Recent matches, Discipline, BioStrip, Career, News.
 */
@Composable
fun PlayerScreen(playerId: String, from: String? = null, hint: PlayerHint? = null) {
    val app = LocalContext.current.app
    val vm = feedViewModel(key = "player-page:$playerId") { PlayerPageViewModel(app, playerId) }
    val season by vm.season.state.collectAsStateWithLifecycle()
    val core = season.value?.core
    val player = core?.player
    val club = core?.club ?: (player?.ref?.clubId ?: hint?.clubId)?.let { Clubs.get(it) }
    val palette = club?.palette ?: Clubs.FALLBACK
    val fill = Color(palette.field)
    val name = player?.ref?.name ?: hint?.name?.let(::hintName)
    val shirt = player?.ref?.shirt ?: hint?.shirt
    // Pull to refresh: every feed of the page, forced (B16).
    PageRefreshBox(refreshing = season.refreshing, onRefresh = vm::refresh) {
    DetailScaffold(
        sections = listOf(DetailSection("overview", "Overview", R.drawable.ic_person, R.drawable.ic_person)),
        section = null,
        header = {
            PlayerHeader(
                playerId = playerId,
                from = from,
                player = player,
                // Only his current PL club is a link; a past club colours the header but is not named as his.
                club = club,
                currentClub = core?.club ?: hint?.clubId?.takeIf { core == null }?.let { Clubs.get(it) },
                name = name,
                shirt = shirt,
            )
        },
        compactBarFill = fill,
        compactBar = { PlayerCompactBar(playerId, name?.let(Format::full), palette, fill, shirt, name) },
        headerLuminanceLight = ClubColors.lightStatusIcons(fill),
    ) { _, padding ->
        CompositionLocalProvider(LocalEntranceWindow provides rememberEntranceWindow()) { PlayerBody(vm, padding) }
    }
    }
}

private fun hintName(n: String): PersonName {
    val t = n.trim()
    return if (' ' in t) PersonName(t.substringBeforeLast(' '), t.substringAfterLast(' '), t) else PersonName("", t, t)
}

/**
 * Header (3.7): club field and stripes; the shirt-number watermark (168 sp, onField 12 %) top-right at 56 dp; the
 * cut-out XL on its Arch halo, bottom-flush 16 dp from the right (the shared element from the tapped cut-out);
 * first name, surname (32 → 24, two lines), position and number pills, flag and nationality with age, and the club
 * (tap → Club, its crest flies to the Club header).
 */
@Composable
private fun PlayerHeader(
    playerId: String,
    from: String?,
    player: Player?,
    club: Club?,
    currentClub: Club?,
    name: PersonName?,
    shirt: Int?,
) {
    val nav = LocalNavigator.current
    val palette = club?.palette ?: Clubs.FALLBACK
    // The palette eases in (defaultEffects) when the club lands after a push without a hint, instead of snapping.
    val fill by animateColorAsState(com.plbox.app.ui.components.liftedFill(palette, Color(palette.field)), PlTheme.motion.defaultEffectsSpec(), label = "player-field")
    val on by animateColorAsState(ClubColors.onPanel(palette, com.plbox.app.ui.components.liftedFill(palette, Color(palette.field))), PlTheme.motion.defaultEffectsSpec(), label = "player-on")
    val age = remember(player?.birth) { player?.age(AppClock.today()) }
    ImmersiveHeader(
        background = {
            ClubPanel(palette, Modifier.matchParentSize(), fill = fill, onFill = on, stroke = false) {}
            // Dark separation along the bottom curve when the field is close to the surface (quality bar 28).
            HeaderBottomEdge(fill, on)
        },
    ) {
        CompositionLocalProvider(LocalPanelFill provides fill, LocalContentColor provides on) {
            Box(Modifier.fillMaxWidth().heightIn(min = 280.dp).testTag("player-header")) {
                if (shirt != null) {
                    Text(
                        shirt.toString(),
                        style = PlType.watermark,
                        color = on.copy(alpha = 0.12f),
                        maxLines = 1,
                        modifier = Modifier.align(Alignment.TopEnd).padding(top = 40.dp, end = 12.dp).clearAndSetSemantics {},
                    )
                }
                PlayerCutout(
                    playerId, CutoutSize.XL,
                    name = name, shirt = shirt, clickable = false,
                    sharedKey = SharedKeys.player(playerId, from),
                    contentDescription = null,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp),
                )
                Column(Modifier.padding(start = Space.xl, top = 72.dp, bottom = Space.xl).width(252.dp)) {
                    if (name != null) {
                        if (name.first.isNotBlank() && name.display != name.last) {
                            Text(name.first, style = PlTheme.typography.titleMedium, fontWeight = FontWeight.Normal, color = on.copy(alpha = 0.8f), maxLines = 1)
                        }
                        Text(
                            name.last.ifBlank { name.display },
                            style = PlTheme.typography.headlineLarge,
                            color = on,
                            maxLines = 2,
                            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(24.sp, 32.sp, 1.sp),
                            modifier = Modifier.semantics { contentDescription = Format.full(name) },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    val position = player?.detailedPosition?.takeIf { it.isNotBlank() } ?: player?.ref?.position?.label?.takeIf { it.isNotBlank() }
                    if (position != null || shirt != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            position?.let { HeaderPill(it, on) }
                            shirt?.let { HeaderPill("#$it", on) }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    player?.ref?.country?.let { c ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Flag(c.iso, width = FlagSize.Header)
                            Text(
                                listOfNotNull(c.demonym ?: c.name, age?.let { "$it yrs" }).joinToString(" · "),
                                style = PlTheme.typography.bodyMedium,
                                color = on,
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    if (currentClub != null) {
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(role = Role.Button, onClickLabel = "Open ${currentClub.shortName}") {
                                    nav.openClub(currentClub.id, from = FROM_PLAYER_HEADER)
                                }
                                .testTag("club-row")
                                .padding(end = 8.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ClubCrest(
                                currentClub, 24.dp, plate = CrestPlate.Club, reservePlate = true, clickable = false,
                                sharedKey = SharedKeys.clubCrest(currentClub.id, FROM_PLAYER_HEADER), contentDescription = null,
                            )
                            Text(
                                currentClub.shortName + if (player?.onLoan == true) " · on loan" else "",
                                style = PlTheme.typography.labelLarge,
                                color = on,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderPill(text: String, on: Color) {
    Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(text, style = PlTheme.typography.labelLarge, color = on, maxLines = 1)
    }
}

/** The single scroll under the header, in content.md 5.4 order. */
@Composable
private fun PlayerBody(vm: PlayerPageViewModel, padding: PaddingValues) {
    val seasonLoad by vm.season.state.collectAsStateWithLifecycle()
    val matchesLoad by vm.matches.state.collectAsStateWithLifecycle()
    val careerLoad by vm.career.state.collectAsStateWithLifecycle()
    val newsLoad by vm.news.state.collectAsStateWithLifecycle()
    val availLoad by vm.availability.state.collectAsStateWithLifecycle()
    val nav = LocalNavigator.current
    val data = seasonLoad.value
    val matches = matchesLoad.value
    val career = careerLoad.value.orEmpty()
    val news = newsLoad.value.orEmpty()
    val club = data?.core?.club
    var careerOpen by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxSize().testTag("player-body"),
        state = rememberLazyListState(),
        contentPadding = PaddingValues(top = Space.l, bottom = padding.calculateBottomPadding()),
    ) {
        if (seasonLoad.stale) item("stale") { StaleBanner(seasonLoad.updatedAt, Modifier.animateItem().padding(horizontal = Space.screen).padding(bottom = Space.s)) }

        // 2. Availability (FPL_BOOT, BanWatch), only when he is not fully available.
        availLoad.value?.row?.takeIf { club != null }?.let { row ->
            item("availability") { AvailabilityBanner(row, Modifier.animateItem().padding(bottom = Space.cardGap).entrance(0)) }
        }

        // 3. This match (S3 to the hold end).
        val thisMatch = matches?.thisMatch
        if (thisMatch != null && club != null) {
            item("this-match") { ThisMatchCard(thisMatch, club, Modifier.animateItem().padding(bottom = Space.cardGap).entrance(0)) }
        }

        // 4. Season card.
        when {
            data == null && seasonLoad.failed -> item("season-error") {
                ErrorCard(seasonLoad.error ?: "Couldn't load this player", onRetry = vm::refresh, Modifier.animateItem().padding(horizontal = Space.screen))
            }
            data == null -> item("season-sk") {
                Skeleton(Modifier.animateItem().padding(horizontal = Space.screen).fillMaxWidth().height(332.dp), RoundedCornerShape(Radii.card))
            }
            club == null -> item("season-none") {
                EmptyState(R.drawable.ic_person, "Not at a Premier League club this season", Modifier.animateItem())
            }
            data.stats == null -> item("season-empty") {
                SeasonEmpty(Modifier.animateItem().entrance(1))
            }
            else -> item("season") { SeasonCard(data, Modifier.animateItem().entrance(1)) }
        }

        // 5. Recent matches.
        if (club != null) {
            val recent = matches?.recent
            if (recent == null && matchesLoad.loading) {
                item("recent-h-sk") { Spacer(Modifier.height(Space.sectionAbove + Space.sectionHeaderHeight)) }
                items(5, key = { "recent-sk-$it" }) { i ->
                    Skeleton(
                        Modifier.animateItem().padding(start = Space.screen, end = Space.screen, top = if (i == 0) 0.dp else Space.groupGap).fillMaxWidth().height(64.dp),
                        groupShape(i, 5),
                    )
                }
            } else if (!recent.isNullOrEmpty()) {
                val anyInvolvement = recent.any { it.inv != null }
                item("recent-h") {
                    SectionHeader(
                        if (anyInvolvement) "Recent matches" else "${PlayerCopy.possessive(club.shortName)} last ${recent.size}",
                        Modifier.animateItem(),
                        action = "Fixtures",
                        // The header's club crest (SharedKeys.clubCrest(id, FROM_PLAYER_HEADER)) flies to the Club header.
                        onAction = { nav.openClub(club.id, section = "matches", from = FROM_PLAYER_HEADER) },
                    )
                }
                recent.forEachIndexed { i, r ->
                    item("recent-${r.match.id}") {
                        RecentMatchRow(
                            r, club.id, groupShape(i, recent.size),
                            Modifier.animateItem().padding(top = if (i == 0) 0.dp else Space.groupGap).entrance(2 + i),
                        )
                    }
                }
            }
        }

        // 6. Discipline (BanWatch thresholds; set-piece order is FPL's).
        val discipline = data?.discipline
        if (discipline != null) {
            item("discipline") { DisciplineCard(discipline, club, Modifier.animateItem().padding(top = Space.sectionAbove).entrance(7)) }
        }

        // 7. BioStrip.
        if (data != null) {
            item("bio") { BioStrip(data.core.player, Modifier.animateItem().padding(top = Space.sectionAbove).entrance(8)) }
        }

        // 8. Career.
        val clubs = career.filter { !it.national }
        val national = career.filter { it.national }
        if (clubs.isNotEmpty() || national.isNotEmpty()) {
            item("career-h") { SectionHeader("Career", Modifier.animateItem(), subtitle = "League apps · goals") }
            val shownClubs = if (careerOpen) clubs else clubs.take(CAREER_FOLD)
            shownClubs.forEachIndexed { i, row ->
                item("career-${row.name}-${row.from}-$i") {
                    CareerRowView(row, groupShape(i, shownClubs.size), Modifier.animateItem().padding(top = if (i == 0) 0.dp else Space.groupGap), from = "$FROM_CAREER-$i")
                }
            }
            if (clubs.size > CAREER_FOLD) {
                item("career-more") {
                    ShowAllButton(
                        if (careerOpen) "Show fewer" else "Show all ${clubs.size} clubs",
                        Modifier.animateItem(),
                    ) { careerOpen = !careerOpen }
                }
            }
            if (national.isNotEmpty()) {
                item("career-nat-h") {
                    Text(
                        "International",
                        style = PlTheme.typography.titleSmall,
                        color = PlTheme.colors.onSurface,
                        modifier = Modifier.animateItem().padding(start = Space.screen + 4.dp, top = Space.sectionAbove, bottom = Space.s),
                    )
                }
                national.forEachIndexed { i, row ->
                    item("career-nat-${row.name}-$i") {
                        // His own country's senior side carries its flag; any other national side keeps initials.
                        val country = data?.core?.player?.ref?.country
                        val flag = country?.iso?.takeIf { country.name.equals(row.name, ignoreCase = true) || country.demonym.equals(row.name, ignoreCase = true) }
                        CareerRowView(row, groupShape(i, national.size), Modifier.animateItem().padding(top = if (i == 0) 0.dp else Space.groupGap), from = "$FROM_CAREER-nat-$i", flag = flag)
                    }
                }
            }
        }

        // 9. News mentioning him (last 60 days).
        if (news.isNotEmpty()) {
            item("news-h") { SectionHeader("In the news", Modifier.animateItem()) }
            news.forEachIndexed { i, n ->
                item("news-${n.id}") {
                    Column(Modifier.animateItem()) {
                        if (i > 0) Spacer(Modifier.height(Space.groupGap))
                        NewsRow(n, groupShape(i, news.size))
                    }
                }
            }
        }
    }
}

@Composable
private fun ShowAllButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.fillMaxWidth().padding(horizontal = Space.screen).padding(top = Space.s), contentAlignment = Alignment.CenterStart) {
        AnimatedContent(
            text,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "showAll",
        ) { t ->
            Text(
                t,
                style = PlTheme.typography.labelLarge,
                color = PlTheme.colors.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(role = Role.Button, onClick = onClick)
                    .heightIn(min = Space.touch)
                    .padding(horizontal = 4.dp, vertical = 14.dp),
            )
        }
    }
}
