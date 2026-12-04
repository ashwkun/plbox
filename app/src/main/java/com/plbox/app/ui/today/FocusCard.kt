package com.plbox.app.ui.today

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import com.plbox.app.ui.components.BellToggle
import com.plbox.app.ui.components.CardColour
import com.plbox.app.ui.components.CardGlyph
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ClubPanel
import com.plbox.app.ui.components.CrestPlate
import com.plbox.app.ui.components.CutoutSize
import com.plbox.app.ui.components.FormPills
import com.plbox.app.ui.components.HighlightsTile
import com.plbox.app.ui.components.InkPanel
import com.plbox.app.ui.components.LiveChip
import com.plbox.app.ui.components.LiveProgress
import com.plbox.app.ui.components.LocalPanelFill
import com.plbox.app.ui.components.LowerThirdPlate
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlayerCutout
import com.plbox.app.ui.components.RedCardMark
import com.plbox.app.ui.components.StatusChip
import com.plbox.app.ui.components.TableImpactText
import com.plbox.app.ui.components.highlightsSubtitle
import com.plbox.app.ui.components.impactAnnotated
import com.plbox.app.ui.components.rememberGoalMoment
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
 * F (content.md §3.2, §3.4; design.md 3.1 YourClubHero): one focus card in its form — full (ink strip, highlights
 * tile, two club panels with key-player zones, fact lines), the compact strip (expands on tap) or the live
 * compact card.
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
    val uri = LocalUriHandler.current
    val interaction = remember { MutableInteractionSource() }
    val m = card.match
    val hasLines = card.lines.isNotEmpty()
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
        // S7/S8 line 1 (§3.4): the highlights tile sits directly under the strip, above the panels, on ink.
        card.highlights?.let { h ->
            Spacer(Modifier.height(4.dp))
            HighlightsTile(
                h.image, highlightsSubtitle(m), onClick = { runCatching { uri.openUri(h.url) } },
                onInk = true, shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("highlights-tile"),
            )
        }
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
    val effects = PlTheme.motion.defaultEffectsSpec<Float>()
    val fast = PlTheme.motion.fastEffectsSpec<Float>()
    InkPanel(Modifier.fillMaxWidth(), shape = RoundedCornerShape(32.dp, 32.dp, 8.dp, 8.dp)) {
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 12.dp, bottom = if (live) 8.dp else 12.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                // The lead swaps kick-off time ↔ score at kick-off (and back on a refresh) with a cross-fade.
                AnimatedContent(
                    targetState = card.lead,
                    transitionSpec = { fadeIn(effects) togetherWith fadeOut(fast) },
                    label = "lead",
                ) { lead ->
                    when (lead) {
                        Lead.Time -> Text(
                            com.plbox.app.ui.components.BugText.time(m), style = PlType.scoreXL, color = colors.volt,
                            modifier = Modifier.sharedScoreBug(SharedKeys.scoreBug(m.id, FROM_HERO)),
                        )
                        Lead.Score -> Box(Modifier.sharedScoreBug(SharedKeys.scoreBug(m.id, FROM_HERO))) {
                            AnimatedScore(m.home.score ?: 0, m.away.score ?: 0, PlType.scoreXL, color = colors.onInk)
                        }
                        Lead.None -> Unit
                    }
                }
                Column(
                    Modifier.weight(1f).padding(start = if (card.lead == Lead.None) 0.dp else 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    card.eyebrow?.let { Text(it, style = PlTheme.typography.labelMedium, color = colors.volt, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    StatusLine(card)
                    val slide = PlTheme.motion.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
                    val fadeOutSpec = PlTheme.motion.fastEffectsSpec<Float>()
                    AnimatedContent(
                        targetState = card.detail,
                        transitionSpec = {
                            (slideInVertically(slide) { it / 2 } + fadeIn(effects)) togetherWith fadeOut(fadeOutSpec)
                        },
                        label = "detail",
                    ) { d ->
                        if (d != null) TableImpactText(d, style = PlTheme.typography.bodySmall, color = colors.onInkVariant, maxLines = 2)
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
        card.phase == Phase.S7 -> StatusChip("Full time")
        card.phase == Phase.Postponed || card.phase == Phase.Abandoned || card.phase == Phase.NotPlayed ->
            card.status?.let { StatusChip(it) }
        card.status != null -> Crossfade(card.status, animationSpec = PlTheme.motion.defaultEffectsSpec(), label = "status") { s ->
            Text(s, style = PlTheme.typography.titleSmall, color = colors.onInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---- Panels ---------------------------------------------------------------------------------------------

/** S1/S2 (and S3 before our XI): compact panels — crest plate, name, position, about 120 dp, no pills. */
private fun FocusCardUi.compactPanels(): Boolean = phase == Phase.S1 || phase == Phase.S2 || phase == Phase.S3

private val CUTOUT_INSET = 12.dp
private val CUTOUT_HEADROOM = 16.dp
private val CUTOUT_TEXT_OVERLAP = 12.dp
/** How far the name plate may reach past the cut-out towards the panel's outer side. */
private val PLATE_REACH = 0.dp

/**
 * The two club panels (4 dp seam), equal heights (§3.4, A5). Each panel is a text column (crest, name, line,
 * caption; aligned to the panel's outer side) and, when the side has a key player, a cut-out on an Arch halo
 * anchored to the panel's inner bottom corner (home BottomEnd, away BottomStart, 12 dp inset), bottom-flush. The
 * cut-out sits beside the text column, which is narrowed to clear it. Height = max(text columns, cut-out + 16).
 * Backgrounds are laid out after the contents are measured, so neither side reflows.
 */
@Composable
private fun PanelPair(card: FocusCardUi, bottom: Dp) {
    val home = card.home
    val away = card.away
    val (hFill, aFill) = remember(home.club.id, away.club.id) { ClubColors.panels(home.club.palette, away.club.palette) }
    val hShape = RoundedCornerShape(8.dp, 8.dp, 8.dp, bottom)
    val aShape = RoundedCornerShape(8.dp, 8.dp, bottom, 8.dp)
    val compact = card.compactPanels()
    val size = if (compact) CutoutSize.L else CutoutSize.XL
    val m = card.match
    // One goal moment per card: crests celebrate a goal seen live, never a refresh catching up.
    val moment = rememberGoalMoment(m, armed = m.isLive)
    Layout(
        contents = listOf(
            { ClubPanel(home.club.palette, shape = hShape, fill = hFill) {} },
            { ClubPanel(away.club.palette, shape = aShape, fill = aFill) {} },
            { OnPanel(home.club, hFill) { PanelTop(card, home, start = true, celebrate = moment.homeGoals, beside = home.player != null) } },
            { OnPanel(away.club, aFill) { PanelTop(card, away, start = false, celebrate = moment.awayGoals, beside = away.player != null) } },
            { if (home.player != null) OnPanel(home.club, hFill) { KeyPlayerArt(home.player, home.club, size, start = true, clip = hShape) } },
            { if (away.player != null) OnPanel(away.club, aFill) { KeyPlayerArt(away.player, away.club, size, start = false, clip = aShape) } },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) { parts, constraints ->
        val bgH = parts[0]; val bgA = parts[1]; val topH = parts[2]; val topA = parts[3]; val zH = parts[4]; val zA = parts[5]
        val gap = 4.dp.roundToPx()
        val w = (constraints.maxWidth - gap) / 2
        val inset = CUTOUT_INSET.roundToPx()
        val cutW = size.width.roundToPx()
        // The text column reaches 20 dp into the cut-out's slot: the cut-out photos keep about that much clear
        // margin beside the head and shoulders, so the text sits over the halo's edge, never over the player.
        val narrow = (w - cutW - inset + CUTOUT_TEXT_OVERLAP.roundToPx()).coerceAtLeast(w / 2)
        fun textConstraints(player: Boolean) = if (player) Constraints(minWidth = narrow, maxWidth = narrow) else Constraints(minWidth = w, maxWidth = w)
        val th = topH.firstOrNull()?.measure(textConstraints(zH.isNotEmpty()))
        val ta = topA.firstOrNull()?.measure(textConstraints(zA.isNotEmpty()))
        val art = Constraints(maxWidth = w)
        val zh = zH.firstOrNull()?.measure(art)
        val za = zA.firstOrNull()?.measure(art)
        val headroom = if (compact) 8.dp else CUTOUT_HEADROOM
        val artH = if (zh != null || za != null) size.height.roundToPx() + headroom.roundToPx() else 0
        val height = maxOf(th?.height ?: 0, ta?.height ?: 0, artH)
        val bh = bgH.first().measure(Constraints.fixed(w, height))
        val ba = bgA.first().measure(Constraints.fixed(w, height))
        layout(constraints.maxWidth, height) {
            bh.place(0, 0)
            ba.place(w + gap, 0)
            // Art first, text over it: the text column never overlaps the cut-out, but the plate may reach under.
            zh?.place(w - inset - zh.width, height - zh.height)
            // (the art box is wider than the cut-out on its outer side, so the plate can reach past the shoulders)
            za?.place(w + gap + inset, height - za.height)
            th?.place(0, 0)
            ta?.place(w + gap + (w - (ta.width)), 0)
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
private fun PanelTop(card: FocusCardUi, panel: PanelUi, start: Boolean, celebrate: Int, beside: Boolean) {
    val on = LocalContentColor.current
    val m = card.match
    val isHome = panel.club.id == m.home.club.id
    val align = if (start) Alignment.Start else Alignment.End
    val textAlign = if (start) TextAlign.Start else TextAlign.End
    val compact = card.compactPanels()
    // Beside a cut-out the column has no inner padding: its width already stops short of the player.
    val inner = if (beside) 0.dp else 16.dp
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = if (start) 16.dp else inner, end = if (start) inner else 16.dp)
            .padding(vertical = 12.dp),
        horizontalAlignment = align,
    ) {
        ClubCrest(
            panel.club, if (compact) 32.dp else 40.dp, plate = CrestPlate.Club, reservePlate = true, clickable = false,
            sharedKey = SharedKeys.matchCrest(m.id, isHome, FROM_HERO),
            celebrate = celebrate,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!start && panel.reds > 0 && card.lead == Lead.Score) RedCardMark(panel.reds)
            AutoName(
                panel.club.shortName, Modifier.weight(1f, fill = false), style = PlTheme.typography.titleLarge, min = 14.sp,
                textAlign = textAlign,
            )
            if (start && panel.reds > 0 && card.lead == Lead.Score) RedCardMark(panel.reds)
        }
        panel.line?.let {
            Crossfade(it, animationSpec = PlTheme.motion.defaultEffectsSpec(), label = "panelLine") { line ->
                TableImpactText(
                    line, style = PlTheme.typography.labelMedium, color = on.copy(alpha = 0.85f), maxLines = if (compact) 1 else 3, textAlign = textAlign,
                )
            }
        }
        if (panel.form.isNotEmpty() && !card.compactPanels()) {
            Spacer(Modifier.height(8.dp))
            FormPills(panel.form, size = 16.dp)
        }
        // The key player's caption ("Top performer · FPL bonus 1 (provisional)", "Doubtful 75%") belongs to the
        // text column, aligned with the panel's side, so it never floats over the cut-out.
        panel.player?.caption?.let {
            Spacer(Modifier.height(6.dp))
            Text(
                it, style = PlTheme.typography.labelSmall.copy(letterSpacing = 0.sp), color = on.copy(alpha = 0.85f), maxLines = 4,
                overflow = TextOverflow.Ellipsis, textAlign = textAlign,
            )
        }
    }
}

/**
 * The key player's cut-out on its Arch halo, bottom-flush in the panel's inner corner, with the LowerThirdPlate
 * over the shoulders anchored to the panel's outer side. The cut-out cross-fades and rises when the player changes
 * (a new scorer).
 */
@Composable
private fun KeyPlayerArt(p: KeyPlayer, club: Club, size: CutoutSize, start: Boolean, clip: androidx.compose.ui.graphics.Shape) {
    val spatial = PlTheme.motion.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
    val effects = PlTheme.motion.defaultEffectsSpec<Float>()
    val fast = PlTheme.motion.fastEffectsSpec<Float>()
    AnimatedContent(
        targetState = p,
        contentKey = { it.id },
        transitionSpec = { (fadeIn(effects) + slideInVertically(spatial) { it / 4 }) togetherWith fadeOut(fast) },
        label = "keyPlayer",
    ) { player ->
        Box(Modifier.width(size.width + PLATE_REACH).height(size.height)) {
            PlayerCutout(
                player.id, size, Modifier.align(if (start) Alignment.BottomEnd else Alignment.BottomStart),
                name = PersonName("", player.surname, player.surname), shirt = player.shirt, sharedFrom = FROM_HERO, clubId = club.id,
            )
            LowerThirdPlate(
                player.surname, ring = Color(club.palette.ring),
                // Over the shoulders, kept clear of the text column (which reaches a little into the slot).
                modifier = Modifier
                    .align(if (start) Alignment.BottomEnd else Alignment.BottomStart)
                    .padding(bottom = 8.dp)
                    .widthIn(max = size.width - CUTOUT_TEXT_OVERLAP),
                value = player.value,
            )
        }
    }
}

// ---- Lines ----------------------------------------------------------------------------------------------

@Composable
private fun LinesBlock(card: FocusCardUi) {
    val colors = PlTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp, 8.dp, 32.dp, 32.dp))
            .background(colors.card)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        card.lines.forEach { line -> androidx.compose.runtime.key(line.kind, line.text) { Fact(line, card) } }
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
    LineKind.Form -> R.drawable.ic_history
    LineKind.Ban, LineKind.Eyebrow -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Fact(line: FactLine, card: FocusCardUi) {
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
        val forms = line.forms
        if (line.kind == LineKind.Form && forms != null) {
            // "Form · Spurs ▢▢▢▢▢ · Fulham ▢▢▢▢▢": both sides' last five, oldest first, home first.
            FlowRow(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(card.home.club to forms.first, card.away.club to forms.second).filter { it.second.isNotEmpty() }.forEach { (club, form) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(club.shortName, style = PlTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1)
                        FormPills(form, size = 16.dp)
                    }
                }
            }
            return@Row
        }
        val win = colors.win
        val loss = colors.loss
        val text = if (line.emphasis.isEmpty()) impactAnnotated(line.text, win, loss) else buildAnnotatedString {
            var rest = line.text
            while (rest.isNotEmpty()) {
                val hit = line.emphasis.mapNotNull { n -> rest.indexOf(n).takeIf { it >= 0 }?.let { it to n } }.minByOrNull { it.first }
                if (hit == null) { append(rest); break }
                append(rest.substring(0, hit.first))
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = colors.onSurface)) { append(hit.second) }
                // A small "new" marker after a changed starter (content.md §3.4 S3), never the link colour.
                withStyle(SpanStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium, color = colors.caption, baselineShift = androidx.compose.ui.text.style.BaselineShift(0.3f))) { append(" new") }
                rest = rest.substring(hit.first + hit.second.length)
            }
        }
        Crossfade(text, Modifier.weight(1f), animationSpec = PlTheme.motion.defaultEffectsSpec(), label = "fact") { t ->
            Text(
                t,
                style = if (line.strong) PlTheme.typography.titleSmall else PlTheme.typography.bodyMedium,
                color = if (line.strong) colors.onSurface else colors.onSurfaceVariant,
            )
        }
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
            card.stripPosition?.let { TableImpactText("${club.shortName} · $it", style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1) }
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
                    TableImpactText(it.text, style = PlTheme.typography.labelMedium, color = colors.volt, maxLines = 1)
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
