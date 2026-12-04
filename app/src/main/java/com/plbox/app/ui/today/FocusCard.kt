package com.plbox.app.ui.today

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plbox.app.R
import com.plbox.app.model.Club
import com.plbox.app.model.MatchState
import com.plbox.app.model.PersonName
import com.plbox.app.ui.components.AnimatedScore
import com.plbox.app.ui.components.AutoName
import com.plbox.app.ui.components.BallGlyph
import com.plbox.app.ui.components.BellToggle
import com.plbox.app.ui.components.CardColour
import com.plbox.app.ui.components.CardGlyph
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ClubPanel
import com.plbox.app.ui.components.CrestPlate
import com.plbox.app.ui.components.CutoutSize
import com.plbox.app.ui.components.FormPills
import com.plbox.app.ui.components.InkPanel
import com.plbox.app.ui.components.LiveChip
import com.plbox.app.ui.components.LiveProgress
import com.plbox.app.ui.components.LocalPanelFill
import com.plbox.app.ui.components.LowerThirdPlate
import com.plbox.app.ui.components.NewsImage
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlayerCutout
import com.plbox.app.ui.components.RedCardMark
import com.plbox.app.ui.components.StatusChip
import com.plbox.app.ui.nav.LocalAppActions
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.nav.SharedKeys
import com.plbox.app.ui.nav.sharedScoreBug
import com.plbox.app.ui.theme.Backdrop
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.LocalBackdrop
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.rememberReducedMotion

/** Shared-element origin for the focus cards and the hero (see SharedKeys). */
internal const val FROM_HERO = "today-hero"

/**
 * F (content.md §3.2, §3.4; design.md 3.1 YourClubHero): one focus card in its form — full (ink strip, two club
 * panels with key-player zones, fact lines), the compact strip (expands on tap) or the live compact card.
 */
@Composable
internal fun FocusCard(card: FocusCardUi, modifier: Modifier = Modifier) {
    when (card.form) {
        CardForm.LiveCompact -> LiveCompactCard(card, modifier)
        CardForm.Full -> FullCard(card, modifier)
        CardForm.Strip -> {
            var expanded by rememberSaveable(card.match.id) { mutableStateOf(false) }
            val enter = PlTheme.motion.defaultEffectsSpec<Float>()
            val exit = PlTheme.motion.fastEffectsSpec<Float>()
            val size = PlTheme.motion.defaultSpatialSpec<androidx.compose.ui.unit.IntSize>()
            AnimatedContent(
                targetState = expanded,
                modifier = modifier,
                transitionSpec = {
                    (fadeIn(enter) togetherWith fadeOut(exit)).using(SizeTransform(clip = true) { _, _ -> size })
                },
                label = "strip",
            ) { open ->
                if (open) FullCard(card, Modifier) else CompactStrip(card) { expanded = true }
            }
        }
    }
}

/** Press feedback: a short spatial squeeze while held (none with reduced motion). */
@Composable
internal fun Modifier.pressScale(interaction: MutableInteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val reduced = rememberReducedMotion()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (pressed && !reduced) 0.97f else 1f, PlTheme.motion.fastSpatialSpec(), label = "press",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

@Composable
private fun FullCard(card: FocusCardUi, modifier: Modifier) {
    val nav = LocalNavigator.current
    val interaction = remember { MutableInteractionSource() }
    val m = card.match
    val hasLines = card.lines.isNotEmpty() || card.highlights != null
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = Space.screen)
            .pressScale(interaction)
            .clickable(interaction, indication = null, role = Role.Button, onClickLabel = "Open match") { nav.openMatch(m.id, from = FROM_HERO) }
            .testTag("match-row")
            .animateContentSize(PlTheme.motion.defaultSpatialSpec()),
    ) {
        Strip(card)
        Spacer(Modifier.height(4.dp))
        PanelPair(card, bottom = if (hasLines) 8.dp else 32.dp)
        if (hasLines) {
            Spacer(Modifier.height(4.dp))
            LinesBlock(card)
        }
    }
}

// ---- Strip --------------------------------------------------------------------------------------------

@Composable
private fun Strip(card: FocusCardUi) {
    val colors = PlTheme.colors
    val m = card.match
    val live = card.phase == Phase.S4 || card.phase == Phase.S6
    val settings = LocalSettings.current
    val actions = LocalAppActions.current
    InkPanel(Modifier.fillMaxWidth(), shape = RoundedCornerShape(32.dp, 32.dp, 8.dp, 8.dp)) {
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 12.dp, bottom = if (live) 8.dp else 12.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                when (card.lead) {
                    Lead.Time -> Text(
                        com.plbox.app.ui.components.BugText.time(m), style = PlType.scoreXL, color = colors.volt,
                        modifier = Modifier.sharedScoreBug(SharedKeys.scoreBug(m.id, FROM_HERO)),
                    )
                    Lead.Score -> Box(Modifier.sharedScoreBug(SharedKeys.scoreBug(m.id, FROM_HERO))) {
                        AnimatedScore(m.home.score ?: 0, m.away.score ?: 0, PlType.scoreXL, color = colors.onInk)
                    }
                    Lead.None -> Unit
                }
                Column(
                    Modifier.weight(1f).padding(start = if (card.lead == Lead.None) 0.dp else 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    card.eyebrow?.let { Text(it, style = PlTheme.typography.labelMedium, color = colors.volt, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    StatusLine(card)
                    val slide = PlTheme.motion.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
                    val fadeInSpec = PlTheme.motion.defaultEffectsSpec<Float>()
                    val fadeOutSpec = PlTheme.motion.fastEffectsSpec<Float>()
                    AnimatedContent(
                        targetState = card.detail,
                        transitionSpec = {
                            (slideInVertically(slide) { it / 2 } + fadeIn(fadeInSpec)) togetherWith fadeOut(fadeOutSpec)
                        },
                        label = "detail",
                    ) { d ->
                        if (d != null) Text(d, style = PlTheme.typography.bodySmall, color = colors.onInkVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (card.bell) {
                    BellToggle(settings.alertsOn(m), onToggle = { actions.setMatchAlerts(m, it) }, size = 48.dp)
                }
            }
            if (live) {
                Spacer(Modifier.height(8.dp))
                LiveProgress(m, Modifier.fillMaxWidth().height(12.dp))
            }
        }
    }
}

@Composable
private fun StatusLine(card: FocusCardUi) {
    val colors = PlTheme.colors
    val m = card.match
    when {
        card.phase == Phase.S4 || card.phase == Phase.S6 -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LiveChip(m.clockLabel, stopped = card.stopped)
            card.added?.let { Text(it, style = PlType.scoreXS, color = colors.volt) }
        }
        card.phase == Phase.S5 -> StatusChip("Half-time")
        card.phase == Phase.S7 -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusChip("Full time")
            card.detail?.let { } // the result word sits on the detail line
        }
        card.phase == Phase.Postponed || card.phase == Phase.Abandoned || card.phase == Phase.NotPlayed ->
            card.status?.let { StatusChip(it) }
        card.status != null -> Text(card.status, style = PlTheme.typography.titleSmall, color = colors.onInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

// ---- Panels ---------------------------------------------------------------------------------------------

/**
 * The two club panels (188 dp each, 4 dp seam): equal heights, key-player zones bottom-flush. Backgrounds are laid
 * out after the contents are measured, so neither side reflows and no intrinsic measurement is needed.
 */
@Composable
private fun PanelPair(card: FocusCardUi, bottom: Dp) {
    val home = card.home
    val away = card.away
    val (hFill, aFill) = remember(home.club.id, away.club.id) { ClubColors.panels(home.club.palette, away.club.palette) }
    val hShape = RoundedCornerShape(8.dp, 8.dp, 8.dp, bottom)
    val aShape = RoundedCornerShape(8.dp, 8.dp, bottom, 8.dp)
    val zoneH = RoundedCornerShape(0.dp, 0.dp, 8.dp, bottom)
    val zoneA = RoundedCornerShape(0.dp, 0.dp, bottom, 8.dp)
    Layout(
        contents = listOf(
            { ClubPanel(home.club.palette, shape = hShape, fill = hFill, watermark = home.club.takeIf { home.player == null }) {} },
            { ClubPanel(away.club.palette, shape = aShape, fill = aFill, watermark = away.club.takeIf { away.player == null }) {} },
            { OnPanel(home.club, hFill) { PanelTop(card, home, start = true) } },
            { OnPanel(away.club, aFill) { PanelTop(card, away, start = false) } },
            { home.player?.let { p -> OnPanel(home.club, hFill) { KeyPlayerZone(p, home.club, Modifier.clip(zoneH)) } } },
            { away.player?.let { p -> OnPanel(away.club, aFill) { KeyPlayerZone(p, away.club, Modifier.clip(zoneA)) } } },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) { parts, constraints ->
        val bgH = parts[0]; val bgA = parts[1]; val topH = parts[2]; val topA = parts[3]; val zH = parts[4]; val zA = parts[5]
        val gap = 4.dp.roundToPx()
        val w = (constraints.maxWidth - gap) / 2
        val fixed = Constraints(minWidth = w, maxWidth = w)
        val th = topH.firstOrNull()?.measure(fixed)
        val ta = topA.firstOrNull()?.measure(fixed)
        val zh = zH.firstOrNull()?.measure(fixed)
        val za = zA.firstOrNull()?.measure(fixed)
        val height = maxOf((th?.height ?: 0) + (zh?.height ?: 0), (ta?.height ?: 0) + (za?.height ?: 0))
        val bh = bgH.first().measure(Constraints.fixed(w, height))
        val ba = bgA.first().measure(Constraints.fixed(w, height))
        layout(constraints.maxWidth, height) {
            bh.place(0, 0)
            ba.place(w + gap, 0)
            th?.place(0, 0)
            ta?.place(w + gap, 0)
            zh?.place(0, height - zh.height)
            za?.place(w + gap, height - za.height)
        }
    }
}

/** Content colours for a club-coloured panel. */
@Composable
private fun OnPanel(club: Club, fill: Color, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalContentColor provides ClubColors.onPanel(club.palette, fill),
        LocalBackdrop provides Backdrop.Colour,
        LocalPanelFill provides fill,
        content = content,
    )
}

@Composable
private fun PanelTop(card: FocusCardUi, panel: PanelUi, start: Boolean) {
    val on = LocalContentColor.current
    val m = card.match
    val isHome = panel.club.id == m.home.club.id
    val align = if (start) Alignment.Start else Alignment.End
    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = align) {
        ClubCrest(
            panel.club, 40.dp, plate = CrestPlate.Club, reservePlate = true, clickable = false,
            sharedKey = SharedKeys.matchCrest(m.id, isHome, FROM_HERO),
            celebrate = if (m.isLive) (if (isHome) m.home.score else m.away.score) ?: 0 else 0,
        )
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!start && panel.reds > 0 && card.lead == Lead.Score) RedCardMark(panel.reds)
            AutoName(
                panel.club.shortName, Modifier.weight(1f, fill = false), style = PlTheme.typography.titleLarge, min = 16.sp,
                textAlign = if (start) TextAlign.Start else TextAlign.End,
            )
            if (start && panel.reds > 0 && card.lead == Lead.Score) RedCardMark(panel.reds)
        }
        panel.line?.let {
            Spacer(Modifier.height(2.dp))
            Text(
                it, style = PlTheme.typography.labelMedium, color = on.copy(alpha = 0.8f), maxLines = 3, overflow = TextOverflow.Ellipsis,
                textAlign = if (start) TextAlign.Start else TextAlign.End,
            )
        }
        if (panel.form.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            FormPills(panel.form, size = 16.dp)
        }
    }
}

/**
 * Key-player zone (124 dp): Arch halo + cut-out L, bottom-flush, and a LowerThirdPlate over the shoulders; an
 * optional caption ("Top performer · FPL bonus 3", "Doubtful 75%") above it, up to three lines.
 */
@Composable
private fun KeyPlayerZone(p: KeyPlayer, club: Club, modifier: Modifier) {
    val on = LocalContentColor.current
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        p.caption?.let {
            Text(
                it, style = PlTheme.typography.labelSmall, color = on.copy(alpha = 0.85f), maxLines = 3, textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 4.dp),
            )
        }
        Box(Modifier.fillMaxWidth().height(124.dp)) { KeyPlayerArt(p, club) }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.KeyPlayerArt(p: KeyPlayer, club: Club) {
    val colors = PlTheme.colors
    PlayerCutout(
        p.id, CutoutSize.L, Modifier.align(Alignment.BottomCenter),
        name = PersonName("", p.surname, p.surname), shirt = p.shirt, sharedFrom = FROM_HERO, clubId = club.id,
    )
    LowerThirdPlate(
        p.surname, ring = Color(club.palette.ring),
        modifier = Modifier.align(Alignment.BottomCenter).padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
        value = p.value,
        glyph = if (p.glyph == Glyph.Ball) ({ BallGlyph(size = 16.dp, tint = colors.volt, contentDescription = "goals") }) else null,
    )
}

// ---- Lines ----------------------------------------------------------------------------------------------

@Composable
private fun LinesBlock(card: FocusCardUi) {
    val colors = PlTheme.colors
    val uri = LocalUriHandler.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp, 8.dp, 32.dp, 32.dp))
            .background(colors.card)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        card.highlights?.let { h -> HighlightsTile(h) { runCatching { uri.openUri(h.url) } } }
        card.lines.forEach { line -> androidx.compose.runtime.key(line.kind, line.text) { Fact(line) } }
    }
}

@Composable
private fun HighlightsTile(h: HighlightsUi, onClick: () -> Unit) {
    val colors = PlTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .pressScale(interaction)
            .clip(RoundedCornerShape(20.dp))
            .background(colors.volt)
            .clickable(interaction, indication = null, role = Role.Button, onClickLabel = "Watch highlights", onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(96.dp).height(54.dp).clip(RoundedCornerShape(14.dp)).background(colors.voltDeep), contentAlignment = Alignment.Center) {
            if (h.image != null) NewsImage(h.image, Modifier.fillMaxWidth(), aspect = 16f / 9f, requestWidth = 320)
            Box(Modifier.size(28.dp).clip(RoundedCornerShape(50)).background(colors.ink), contentAlignment = Alignment.Center) {
                PlIcon(R.drawable.ic_play_arrow, null, size = 18.dp, tint = colors.volt)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Watch", style = PlTheme.typography.labelMedium, color = colors.onVolt.copy(alpha = 0.7f))
            Text(h.title, style = PlTheme.typography.titleSmall, color = colors.onVolt, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun LineKind.icon(): Int? = when (this) {
    LineKind.Now -> R.drawable.ic_bolt
    LineKind.Stakes, LineKind.Impact, LineKind.AsItStands -> R.drawable.ic_leaderboard
    LineKind.TeamNews, LineKind.TheirNews -> R.drawable.ic_person
    LineKind.LineupsDue -> R.drawable.ic_schedule
    LineKind.Referee -> R.drawable.ic_sports
    LineKind.Next -> R.drawable.ic_today
    LineKind.Last -> R.drawable.ic_history
    LineKind.Momentum, LineKind.Stats -> R.drawable.ic_bar_chart
    LineKind.Injury, LineKind.Info -> R.drawable.ic_info
    LineKind.Performer -> R.drawable.ic_emoji_events
    LineKind.Xi, LineKind.NotStarting, LineKind.Opponent -> R.drawable.ic_groups
    LineKind.Why -> R.drawable.ic_newspaper
    LineKind.Ban, LineKind.Eyebrow -> null
}

@Composable
private fun Fact(line: FactLine) {
    val colors = PlTheme.colors
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            val icon = line.kind.icon()
            when {
                line.kind == LineKind.Ban -> CardGlyph(if ("red" in line.text || "sent off" in line.text) CardColour.Red else CardColour.Yellow, height = 14.dp)
                icon != null && !(line.kind == LineKind.Xi && !line.strong) -> PlIcon(icon, null, size = 18.dp, tint = colors.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(12.dp))
        val text = if (line.emphasis.isEmpty()) buildAnnotatedString { append(line.text) } else buildAnnotatedString {
            var rest = line.text
            while (rest.isNotEmpty()) {
                val hit = line.emphasis.mapNotNull { n -> rest.indexOf(n).takeIf { it >= 0 }?.let { it to n } }.minByOrNull { it.first }
                if (hit == null) { append(rest); break }
                append(rest.substring(0, hit.first))
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = colors.primary)) { append(hit.second) }
                rest = rest.substring(hit.first + hit.second.length)
            }
        }
        Text(
            text,
            style = if (line.strong) PlTheme.typography.titleSmall else PlTheme.typography.bodyMedium,
            color = if (line.strong) colors.onSurface else colors.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

// ---- Compact forms ----------------------------------------------------------------------------------------

/** The non-live compact strip (§3.2 F): opponent or result, date, position; tap to expand. */
@Composable
private fun CompactStrip(card: FocusCardUi, onExpand: () -> Unit) {
    val colors = PlTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val club = card.clubId?.let { if (it == card.match.home.club.id) card.home.club else card.away.club } ?: card.home.club
    val other = if (club.id == card.home.club.id) card.away.club else card.home.club
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.screen)
            .pressScale(interaction)
            .clip(RoundedCornerShape(28.dp))
            .background(colors.card)
            .clickable(interaction, indication = null, role = Role.Button, onClickLabel = "Expand", onClick = onExpand)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ClubCrest(club, 32.dp, clickable = false, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        ClubCrest(other, 24.dp, clickable = false, contentDescription = null)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(card.stripText, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            card.stripPosition?.let { Text("${club.shortName} · $it", style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
        }
        PlIcon(R.drawable.ic_expand_more, "Expand", size = 24.dp, tint = colors.onSurfaceVariant)
    }
}

/** The live compact card (§2.4): crests, score, clock, red marks, one scorers line per side, As it stands. */
@Composable
private fun LiveCompactCard(card: FocusCardUi, modifier: Modifier) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val interaction = remember { MutableInteractionSource() }
    val m = card.match
    InkPanel(
        modifier
            .fillMaxWidth()
            .padding(horizontal = Space.screen)
            .pressScale(interaction)
            .clip(RoundedCornerShape(28.dp))
            .clickable(interaction, indication = null, role = Role.Button) { nav.openMatch(m.id, from = FROM_HERO) }
            .testTag("match-row"),
        shape = RoundedCornerShape(28.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (m.state == MatchState.HalfTime) StatusChip("HT") else LiveChip(m.clockLabel, stopped = card.stopped)
                card.lines.firstOrNull { it.kind == LineKind.AsItStands }?.let {
                    Text(it.text, style = PlTheme.typography.labelMedium, color = colors.volt, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            listOf(card.home to (m.home.score ?: 0), card.away to (m.away.score ?: 0)).forEach { (p, score) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ClubCrest(p.club, 24.dp, clickable = false, sharedKey = SharedKeys.matchCrest(m.id, p.club.id == m.home.club.id, FROM_HERO))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AutoName(p.club.shortName, style = PlTheme.typography.titleSmall, min = 13.sp, color = colors.onInk)
                            if (p.reds > 0) RedCardMark(p.reds)
                        }
                        p.line?.let { Text(it, style = PlTheme.typography.bodySmall, color = colors.onInkVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    com.plbox.app.ui.components.RollingNumber(score, PlType.scoreM, color = colors.onInk)
                }
            }
        }
    }
}

/** "Choose your club" under the no-club hero (design.md 3.1). */
@Composable
internal fun ChooseClub(modifier: Modifier = Modifier) {
    val nav = LocalNavigator.current
    FilledTonalButton(onClick = { nav.openAlerts() }, modifier = modifier.padding(horizontal = Space.screen)) {
        PlIcon(R.drawable.ic_notifications, null, size = 18.dp)
        Spacer(Modifier.width(8.dp))
        Text("Choose your club")
    }
}
