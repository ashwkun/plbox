package com.plbox.app.ui.today

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.plbox.app.ui.components.PlIcons
import androidx.compose.foundation.layout.fillMaxSize
import com.plbox.app.R
import com.plbox.app.model.Club
import com.plbox.app.model.Clubs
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
import com.plbox.app.ui.components.MatchStateChip
import com.plbox.app.ui.components.PlayerAvatar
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
    // The form switches at KO and FT (full ↔ strip ↔ live compact) cross-fade while the size glides (A14).
    val effects = PlTheme.motion.defaultEffectsSpec<Float>()
    val fast = PlTheme.motion.fastEffectsSpec<Float>()
    val size = PlTheme.motion.defaultSpatialSpec<androidx.compose.ui.unit.IntSize>()
    AnimatedContent(
        targetState = card,
        contentKey = { it.form },
        // ci/capture.sh's open-match clip taps this (A30).
        modifier = modifier.testTag("focus-card"),
        transitionSpec = { (fadeIn(effects) togetherWith fadeOut(fast)).using(SizeTransform(clip = false) { _, _ -> size }) },
        label = "form",
    ) { c ->
        when (c.form) {
            // Folded: the colour match row every list uses; tap opens the match.
            CardForm.LiveCompact, CardForm.Strip -> com.plbox.app.ui.components.ScoreLineRow(
                c.match, Modifier.padding(horizontal = Space.screen), shape = RoundedCornerShape(24.dp), sharedFrom = FROM_HERO,
            )
            CardForm.Full -> FullCard(c, Modifier)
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
        if (card.inMatch != null) {
            // Live, half-time and full time (design.md 3.1 D2): one compact scoreboard, then the facts as tiles. Lean
            // card: no extra fact rows (bans, injuries) — the Match centre has them.
            val rest = emptyList<FactLine>()
            val x = card.inMatch
            val facts = card.highlights != null || x.player != null || x.standing != null || x.momentum != null ||
                x.stats.isNotEmpty() || x.next != null || rest.isNotEmpty()
            Scoreboard(card, x, last = !facts)
            if (facts) {
                Spacer(Modifier.height(4.dp))
                InMatchFacts(card, x, rest)
            }
            return@Column
        }
        if (card.pre != null) PreStrip(card, card.pre) else Strip(card)
        // S7/S8 line 1 (§3.4): the highlights tile sits directly under the strip, above the panels, on ink. It
        // expands in when it is published (A14), never pops.
        var lastHighlights by remember { mutableStateOf(card.highlights) }
        if (card.highlights != null) lastHighlights = card.highlights
        AnimatedVisibility(
            visible = card.highlights != null,
            enter = expandVertically(PlTheme.motion.defaultSpatialSpec()) + fadeIn(PlTheme.motion.defaultEffectsSpec()),
            exit = shrinkVertically(PlTheme.motion.fastSpatialSpec()) + fadeOut(PlTheme.motion.fastEffectsSpec()),
        ) {
            lastHighlights?.let { h ->
                Column {
                    Spacer(Modifier.height(4.dp))
                    HighlightsTile(
                        h.image, highlightsSubtitle(m), onClick = { runCatching { uri.openUri(h.url) } },
                        onInk = true, shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("highlights-tile"),
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        val preFacts = card.pre?.blocks?.isNotEmpty() == true
        PanelPair(card, bottom = if (preFacts || (card.pre == null && hasLines)) 8.dp else 32.dp)
        if (card.pre != null) {
            if (!preFacts) return@Column
            Spacer(Modifier.height(4.dp))
            PreFacts(card, card.pre)
        } else if (hasLines) {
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
    // The track shows from KO to FT, HT included (flat, filled to 45/90: only the squiggle stops), so the card
    // keeps its height through the break (A14).
    val tracked = live || card.phase == Phase.S5
    val settings = LocalSettings.current
    val actions = LocalAppActions.current
    val effects = PlTheme.motion.defaultEffectsSpec<Float>()
    val fast = PlTheme.motion.fastEffectsSpec<Float>()
    InkPanel(Modifier.fillMaxWidth(), shape = RoundedCornerShape(32.dp, 32.dp, 8.dp, 8.dp)) {
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 12.dp, bottom = if (tracked) 8.dp else 12.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                // The lead swaps kick-off time ↔ score at kick-off (and back on a refresh) with the status chip's
                // transition (A15): fade + small scale-in over a fast fade-out, the size following unclipped.
                val leadSpatial = PlTheme.motion.fastSpatialSpec<Float>()
                AnimatedContent(
                    targetState = card.lead,
                    transitionSpec = {
                        (fadeIn(effects) + androidx.compose.animation.scaleIn(leadSpatial, initialScale = 0.85f)) togetherWith
                            fadeOut(fast) using SizeTransform(clip = false)
                    },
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
            AnimatedVisibility(
                visible = tracked && m.isLive,
                enter = expandVertically(PlTheme.motion.defaultSpatialSpec()) + fadeIn(PlTheme.motion.defaultEffectsSpec()),
                exit = shrinkVertically(PlTheme.motion.fastSpatialSpec()) + fadeOut(PlTheme.motion.fastEffectsSpec()),
            ) {
                Column {
                    Spacer(Modifier.height(8.dp))
                    LiveProgress(m, Modifier.fillMaxWidth().height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun StatusLine(card: FocusCardUi) {
    val colors = PlTheme.colors
    // One chip keyed by the match's phase (A15): the countdown → live chip at KO, → Half-time, → live, → Full time
    // all cross-fade and scale in; the live minute rolls inside its chip.
    MatchStateChip(
        card.match,
        long = true,
        live = { card.added?.let { Text(it, style = PlType.scoreXS, color = colors.volt) } },
        pre = {
            if (card.phase == Phase.NotPlayed) card.status?.let { StatusChip(it) } else StatusText(card)
        },
        finished = if (card.phase == Phase.S8) ({ StatusText(card) }) else null,
        off = card.status,
    )
}

@Composable
private fun StatusText(card: FocusCardUi) {
    val colors = PlTheme.colors
    card.status?.let {
        Crossfade(it, animationSpec = PlTheme.motion.defaultEffectsSpec(), label = "status") { s ->
            Text(s, style = PlTheme.typography.titleSmall, color = colors.onInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---- Panels ---------------------------------------------------------------------------------------------

/** S1/S2 (and S3 before our XI): compact panels — crest plate, name, position, about 120 dp, no pills. */
private fun FocusCardUi.compactPanels(): Boolean = pre != null || phase == Phase.S1 || phase == Phase.S2 || phase == Phase.S3

/** The key-player zone's cut-out (design.md 3.1 YourClubHero: cut-out L on a 106 dp Arch halo). */
private val HERO_CUTOUT = CutoutSize.L
private val CUTOUT_INSET = 12.dp
private val CUTOUT_HEADROOM = 16.dp
/** The crest and name rows may reach this far into the cut-out's slot (head height, clear of the player). */
private val CUTOUT_TEXT_OVERLAP = 12.dp
/** The Arch halo is 1.2 × the slot wide, so it stands this far out of the slot on each side. */
private val HALO_OVERHANG = HERO_CUTOUT.width * 0.1f
/**
 * Every row below the name (scorer line, table line, captions) stops 4 dp short of the cut-out slot and its halo
 * (A4): this much inner padding on top of the text column, which itself reaches [CUTOUT_TEXT_OVERLAP] into the slot.
 */
private val BELOW_NAME_INSET = CUTOUT_TEXT_OVERLAP + HALO_OVERHANG + 4.dp
/** The plate (and the art box) stop this far from the panel's inner edge. */
private val PLATE_EDGE = 4.dp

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
    // Compact panels (S1–S3) and the no-club pre-match hero carry no cut-out: a 188 dp panel can't hold a cut-out,
    // its halo and a name side by side, so the panels are text only and the key player is a fact line (A2).
    val art = !compact && !(card.clubId == null && card.phase.preMatch)
    val hp = home.player.takeIf { art }
    val ap = away.player.takeIf { art }
    val size = HERO_CUTOUT
    val m = card.match
    // One goal moment per card: crests celebrate a goal seen live, never a refresh catching up.
    val moment = rememberGoalMoment(m, armed = m.isLive)
    Layout(
        contents = listOf(
            { ClubPanel(home.club.palette, shape = hShape, fill = hFill) {} },
            { ClubPanel(away.club.palette, shape = aShape, fill = aFill) {} },
            { OnPanel(home.club, hFill) { PanelTop(card, home, start = true, celebrate = moment.homeGoals, beside = hp != null) } },
            { OnPanel(away.club, aFill) { PanelTop(card, away, start = false, celebrate = moment.awayGoals, beside = ap != null) } },
            { if (hp != null) OnPanel(home.club, hFill) { KeyPlayerArt(hp, home.club, size, start = true) } },
            { if (ap != null) OnPanel(away.club, aFill) { KeyPlayerArt(ap, away.club, size, start = false) } },
        ),
        // Postponed: the panels stay, dimmed, so the card reads as off without losing the fixture.
        modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = if (card.pre?.dimmed == true) 0.5f else 1f },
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
        val artH = if (zh != null || za != null) size.height.roundToPx() + CUTOUT_HEADROOM.roundToPx() else 0
        val height = maxOf(th?.height ?: 0, ta?.height ?: 0, artH)
        val bh = bgH.first().measure(Constraints.fixed(w, height))
        val ba = bgA.first().measure(Constraints.fixed(w, height))
        layout(constraints.maxWidth, height) {
            bh.place(0, 0)
            ba.place(w + gap, 0)
            // Art first, text over it. The art box runs from the cut-out slot's outer edge to 4 dp from the panel's
            // inner edge (the plate's span, A4); the cut-out sits in the slot, 12 dp in from the inner edge.
            val edge = PLATE_EDGE.roundToPx()
            zh?.place(w - edge - zh.width, height - zh.height)
            za?.place(w + gap + edge, height - za.height)
            th?.place(0, 0)
            ta?.place(w + gap + (w - (ta.width)), 0)
        }
    }
}

/** Content colours for a club-coloured panel. */
@Composable
private fun OnPanel(club: Club, fill: Color, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalContentColor provides ClubColors.onPanel(club.palette, com.plbox.app.ui.components.liftedFill(club.palette, fill)),
        LocalBackdrop provides Backdrop.Colour,
        LocalPanelFill provides com.plbox.app.ui.components.liftedFill(club.palette, fill),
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
    // Beside a cut-out the column has no inner padding: the crest and name may reach CUTOUT_TEXT_OVERLAP into the
    // cut-out's slot (head height, clear of the player). Every row below the name stops 4 dp short of the slot
    // (A4), so no glyph lands on the halo or the shoulders.
    val inner = if (beside) 0.dp else 16.dp
    val below = if (beside) Modifier.padding(start = if (start) 0.dp else BELOW_NAME_INSET, end = if (start) BELOW_NAME_INSET else 0.dp) else Modifier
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
            Crossfade(it, below, animationSpec = PlTheme.motion.defaultEffectsSpec(), label = "panelLine") { line ->
                TableImpactText(
                    line, style = PlTheme.typography.labelMedium, color = on.copy(alpha = 0.85f), maxLines = if (compact) 2 else 3, textAlign = textAlign,
                )
            }
        }
        if (panel.form.isNotEmpty() && !card.compactPanels()) {
            Spacer(Modifier.height(8.dp))
            FormPills(panel.form, size = 16.dp, modifier = below)
        }
        // The key player's caption (E1's "Top rated · 7.5 · 365Scores", S0's "Doubtful 75%") belongs to the text
        // column, aligned with the panel's side, so it never floats over the cut-out. The FPL performer's reason is
        // a fact line (A4), never here.
        panel.player?.caption?.takeIf { beside }?.let {
            Spacer(Modifier.height(6.dp))
            Text(
                it, style = PlTheme.typography.labelSmall.copy(letterSpacing = 0.sp), color = on.copy(alpha = 0.85f), maxLines = 3,
                textAlign = textAlign, modifier = below,
            )
        }
    }
}

/**
 * The key player's cut-out on its Arch halo, bottom-flush in the panel's inner corner (12 dp in), with the
 * LowerThirdPlate over the shoulders spanning from the cut-out slot's outer edge to 4 dp from the panel's inner edge
 * (96 dp for the L cut-out, A4). The plate carries the surname (and a pre-match goal count, which drops to a second plate
 * line before the name could be cut); minutes stay on the panel's line 2. The cut-out cross-fades and rises when
 * the player changes (a new scorer).
 */
@Composable
private fun KeyPlayerArt(p: KeyPlayer, club: Club, size: CutoutSize, start: Boolean) {
    val spatial = PlTheme.motion.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
    val effects = PlTheme.motion.defaultEffectsSpec<Float>()
    val fast = PlTheme.motion.fastEffectsSpec<Float>()
    AnimatedContent(
        targetState = p,
        contentKey = { it.id },
        transitionSpec = { (fadeIn(effects) + slideInVertically(spatial) { it / 4 }) togetherWith fadeOut(fast) },
        label = "keyPlayer",
    ) { player ->
        Box(Modifier.width(size.width + CUTOUT_INSET - PLATE_EDGE).height(size.height)) {
            PlayerCutout(
                player.id, size, Modifier.align(if (start) Alignment.BottomStart else Alignment.BottomEnd),
                name = PersonName("", player.surname, player.surname), shirt = player.shirt, sharedFrom = FROM_HERO, clubId = club.id,
            )
            LowerThirdPlate(
                player.surname, ring = Color(club.palette.ring),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).fillMaxWidth(),
                value = player.value,
            )
        }
    }
}

// ---- Lines ----------------------------------------------------------------------------------------------

/** A fact line's identity (A14): its kind and its occurrence within that kind, never its text. */
private data class LineKey(val kind: LineKind, val n: Int)

/** One line in the retained list: its latest content and its own enter/exit state. */
private class RetainedLine(val key: LineKey, var line: FactLine, val state: MutableTransitionState<Boolean>)

private class LineHolder { var list: List<RetainedLine> = emptyList(); var first = true }

/**
 * Merges the card's new lines into the retained list: kept keys take their new content in place (a text change
 * cross-fades inside its Fact), new keys enter where they are, removed keys stay at their old place until their
 * exit has played, and lines whose exit has finished are dropped.
 */
private fun mergeLines(old: List<RetainedLine>, lines: List<FactLine>, first: Boolean): List<RetainedLine> {
    val counts = HashMap<LineKind, Int>()
    val keyed = lines.map { l -> LineKey(l.kind, counts.merge(l.kind, 1, Int::plus)!! - 1) to l }
    val byKey = old.associateBy { it.key }
    val fresh = keyed.map { (k, l) ->
        byKey[k]?.also { it.line = l; it.state.targetState = true }
            ?: RetainedLine(k, l, MutableTransitionState(first).apply { targetState = true })
    }
    val live = keyed.map { it.first }.toSet()
    val out = ArrayList<RetainedLine>()
    var i = 0
    for (o in old) {
        if (o.key in live) {
            while (i < fresh.size) { val f = fresh[i++]; out += f; if (f.key == o.key) break }
        } else if (o.state.targetState || o.state.currentState || !o.state.isIdle) {
            o.state.targetState = false
            out += o
        }
    }
    while (i < fresh.size) out += fresh[i++]
    return out
}

@Composable
private fun LinesBlock(card: FocusCardUi) {
    val colors = PlTheme.colors
    val holder = remember { LineHolder() }
    val list = remember(card.lines) {
        mergeLines(holder.list, card.lines, holder.first).also { holder.list = it; holder.first = false }
    }
    val enter = expandVertically(PlTheme.motion.defaultSpatialSpec()) + fadeIn(PlTheme.motion.defaultEffectsSpec())
    val exit = shrinkVertically(PlTheme.motion.fastSpatialSpec()) + fadeOut(PlTheme.motion.fastEffectsSpec())
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp, 8.dp, 32.dp, 32.dp))
            .background(colors.card)
            // Each line carries its own 10 dp gap below it, so a line that grows in or shrinks out takes its gap
            // with it (no jump when it starts or ends).
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp),
    ) {
        list.forEach { r ->
            androidx.compose.runtime.key(r.key) {
                AnimatedVisibility(r.state, enter = enter, exit = exit) {
                    Box(Modifier.padding(bottom = 10.dp)) { Fact(r.line, card) }
                }
            }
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
    // A18: "Last met" keeps the history clock; "Last · D 1–1 v Brentford" is a match, so the ball.
    LineKind.LastMet -> R.drawable.ic_history
    LineKind.Last -> R.drawable.ic_sports_soccer
    LineKind.Momentum, LineKind.Stats -> R.drawable.ic_bar_chart
    LineKind.Injury, LineKind.Info -> R.drawable.ic_info
    LineKind.Performer -> R.drawable.ic_emoji_events
    LineKind.Xi, LineKind.NotStarting, LineKind.Opponent -> R.drawable.ic_groups
    LineKind.Why -> R.drawable.ic_newspaper
    // The form rows carry no icon (indented under the others); the key player's face is his icon.
    LineKind.Form, LineKind.KeyPlayer -> null
    LineKind.Ban, LineKind.Eyebrow -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Fact(line: FactLine, card: FocusCardUi) {
    val colors = PlTheme.colors
    if (line.kind == LineKind.KeyPlayer && line.faces.isNotEmpty()) {
        KeyPlayerFact(line)
        return
    }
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
            // Both sides' last five, oldest first, home first: two rows whose pills share one x (A18).
            FormRows(listOf(card.home.club to forms.first, card.away.club to forms.second).filter { it.second.isNotEmpty() }, Modifier.weight(1f))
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
                // A "new" marker after a changed starter (content.md §3.4 S3), tied to the name by a no-break space so
                // it never wraps alone (A19); labelSmall size, Medium, onSurfaceVariant, on the baseline.
                withStyle(SpanStyle(fontSize = PlTheme.typography.labelSmall.fontSize, fontWeight = FontWeight.Medium, color = colors.onSurfaceVariant)) { append("\u00A0new") }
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

/**
 * The two form rows in one layout (A18): the name column is as wide as the wider short name + 8 dp, so both rows'
 * pills start at one x.
 */
@Composable
private fun FormRows(rows: List<Pair<Club, List<com.plbox.app.model.Result>>>, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Layout(
        contents = listOf(
            { rows.forEach { (club, _) -> Text(club.shortName, style = PlTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1) } },
            { rows.forEach { (_, form) -> FormPills(form, size = 16.dp) } },
        ),
        modifier = modifier,
    ) { (names, pills), constraints ->
        val gap = 8.dp.roundToPx()
        val rowGap = 6.dp.roundToPx()
        val np = names.map { it.measure(Constraints(maxWidth = constraints.maxWidth / 2)) }
        val col = (np.maxOfOrNull { it.width } ?: 0) + gap
        val pp = pills.map { it.measure(Constraints(maxWidth = (constraints.maxWidth - col).coerceAtLeast(0))) }
        val heights = np.indices.map { maxOf(np[it].height, pp.getOrNull(it)?.height ?: 0) }
        val h = heights.sum() + rowGap * (heights.size - 1).coerceAtLeast(0)
        layout(constraints.maxWidth, h) {
            var y = 0
            np.indices.forEach { i ->
                np[i].place(0, y + (heights[i] - np[i].height) / 2)
                pp.getOrNull(i)?.let { it.place(col, y + (heights[i] - it.height) / 2) }
                y += heights[i] + rowGap
            }
        }
    }
}

/**
 * The key-player line (A2): a followed club's top scorer with his 28 dp face in the icon column ("Top scorer ·
 * Maddison · 3 goals · doubtful 75%"), or the no-club hero's "Top scorers · [face] Schade 4 · [face] Haaland 11"
 * with two 24 dp faces, home first.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeyPlayerFact(line: FactLine) {
    val colors = PlTheme.colors
    val style = PlTheme.typography.bodyMedium
    if (line.faces.size == 1) {
        val f = line.faces.first()
        Row(verticalAlignment = Alignment.CenterVertically) {
            PlayerAvatar(f.playerId, 28.dp, f.clubId?.let { Clubs.get(it).palette }, shirt = f.shirt, clickable = false, contentDescription = null, clubId = f.clubId)
            Spacer(Modifier.width(4.dp))
            Text(line.text, style = style, color = colors.onSurfaceVariant)
        }
        return
    }
    Row(verticalAlignment = Alignment.Top) {
        Spacer(Modifier.width(32.dp))
        FlowRow(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(line.text.substringBefore(" · "), style = style, color = colors.onSurfaceVariant)
            line.faces.forEach { f ->
                Text("·", style = style, color = colors.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlayerAvatar(f.playerId, 24.dp, f.clubId?.let { Clubs.get(it).palette }, shirt = f.shirt, clickable = false, contentDescription = null, clubId = f.clubId)
                    Text(f.label, style = style, color = colors.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}

// ---- Header and the before-kick-off layout (design.md 3.1 "Next for") -------------------------------------

/**
 * "Next for Man City" (S0–S3, called off), "Man City live" (S4–S6), "Latest for Man City" (S7, S8); the no-club hero
 * "Top match" (the "Must watch" row under it holds the others).
 */
internal fun FocusCardUi.heading(): String {
    val name = clubId?.let { match.sideOf(it)?.club?.shortName } ?: return "Top match"
    return when {
        phase.live -> "$name live"
        phase.result || phase == Phase.Abandoned -> "Latest for $name"
        else -> "Next for $name"
    }
}

/**
 * The card's section header (design.md 3.1): [heading] on the left, "Matchweek 14 ›" on the right (→ Matches on
 * that matchweek). It names whose match this is and separates the card from the games row above it.
 */
@Composable
internal fun FocusHeader(card: FocusCardUi, top: Dp) {
    val nav = LocalNavigator.current
    val mw = card.match.matchweek
    com.plbox.app.ui.components.SectionHeader(card.heading(), top = top)
}

/**
 * The before-kick-off strip (every state before the first whistle): the volt eyebrow ("International break",
 * "Postponed", "Top-four clash · 2nd v 3rd"), the title ("Today · 01:30"), the sub line (opponent, ground, formations),
 * the volt countdown pill, and on the no-club hero the bell. No TV channel on this card.
 */
@Composable
private fun PreStrip(card: FocusCardUi, pre: PreMatchUi) {
    val colors = PlTheme.colors
    InkPanel(Modifier.fillMaxWidth(), shape = RoundedCornerShape(32.dp, 32.dp, 8.dp, 8.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = 20.dp, end = if (card.bell) 8.dp else 16.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                pre.eyebrow?.let { Text(it, style = PlTheme.typography.labelMedium, color = colors.volt, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Text(pre.title, style = PlTheme.typography.titleLarge, color = colors.onInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                pre.sub?.let { Text(it, style = PlTheme.typography.bodyMedium, color = colors.onInkVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            pre.countdown?.let {
                Spacer(Modifier.width(12.dp))
                Text(
                    it, style = PlTheme.typography.labelLarge, color = colors.onVolt, maxLines = 1,
                    modifier = Modifier.clip(CircleShape).background(colors.volt).padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            if (card.bell) {
                Spacer(Modifier.width(4.dp))
                val settings = com.plbox.app.ui.nav.LocalSettings.current
                val actions = com.plbox.app.ui.nav.LocalAppActions.current
                com.plbox.app.ui.components.BellToggle(settings.alertsOn(card.match), onToggle = { actions.setMatchAlerts(card.match, it) }, size = 48.dp)
            }
        }
    }
}

/**
 * The before-kick-off facts (design.md 3.1): the card surface under the panels, holding [PreMatchUi.blocks] in
 * order, 8 dp apart — form row, scorer feature, tile pairs, stakes, team news, the XI, plain rows.
 */
@Composable
private fun PreFacts(card: FocusCardUi, pre: PreMatchUi) {
    val colors = PlTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp, 8.dp, 32.dp, 32.dp))
            .background(colors.card)
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        pre.blocks.forEach { b ->
            when (b) {
                is PreBlock.Form -> Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FormPills(b.home, size = 18.dp)
                    Text("Last 5", style = PlTheme.typography.labelSmall, color = colors.caption, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    FormPills(b.away, size = 18.dp)
                }
                is PreBlock.Scorer -> ScorerFeature(b.tile)
                is PreBlock.Scorers -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    b.home?.let { ScorerCompact(it, Modifier.weight(1f).fillMaxHeight()) } ?: Spacer(Modifier.weight(1f))
                    b.away?.let { ScorerCompact(it, Modifier.weight(1f).fillMaxHeight()) } ?: Spacer(Modifier.weight(1f))
                }
                is PreBlock.Pair -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PreTileView(b.first, Modifier.weight(1f).fillMaxHeight())
                    b.second?.let { PreTileView(it, Modifier.weight(1f).fillMaxHeight()) }
                }
                is PreBlock.Stakes -> StakesTile(b)
                is PreBlock.News -> NewsRow(card, b)
                is PreBlock.Xi -> XiTile(b)
                is PreBlock.XiSummary -> XiSummaryRow(card, b)
                is PreBlock.Row -> PreRow(b)
            }
        }
    }
}

/** The tiles inside the card surface (20 dp corners, on the well). */
private val TileShape = RoundedCornerShape(20.dp)

@Composable
private fun PreTileView(t: PreTile, modifier: Modifier) = when (t) {
    is PreTile.Score -> ResultTile(t.result, modifier)
    is PreTile.Info -> InfoTile(t, modifier)
    PreTile.FirstMeeting -> FirstMeetingTile(modifier)
}

/** Label, value, caption, centred on the well: "Referee / Jarred Gillett", "Gap to the top / 4 pts / behind Arsenal". */
@Composable
private fun InfoTile(t: PreTile.Info, modifier: Modifier) {
    val colors = PlTheme.colors
    Column(
        modifier
            .clip(TileShape)
            .background(colors.well)
            .clearAndSetSemantics { contentDescription = listOfNotNull(t.label, t.value, t.caption).joinToString(", ") }
            .padding(horizontal = 10.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Text(t.label, style = PlTheme.typography.labelSmall, color = colors.caption, maxLines = 1)
        Text(t.value, style = PlTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        t.caption?.let { Text(it, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

/** Stakes: where a win, a draw and a defeat leave the club, three columns; the qualifier at the top right. */
@Composable
private fun StakesTile(b: PreBlock.Stakes) {
    val colors = PlTheme.colors
    val cd = "Stakes: win ${com.plbox.app.ui.Format.ordinal(b.win)}, draw ${com.plbox.app.ui.Format.ordinal(b.draw)}, defeat ${com.plbox.app.ui.Format.ordinal(b.defeat)}" +
        (b.qualifier?.let { ", $it" } ?: "")
    Column(
        Modifier.fillMaxWidth().clip(TileShape).background(colors.well).clearAndSetSemantics { contentDescription = cd }.padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Stakes", style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
            b.qualifier?.let { Text(it, style = PlTheme.typography.labelSmall, color = colors.caption, maxLines = 1) }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            listOf("Win" to b.win, "Draw" to b.draw, "Defeat" to b.defeat).forEach { (label, pos) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(label, style = PlTheme.typography.labelSmall, color = colors.caption)
                    Text(com.plbox.app.ui.Format.ordinal(pos), style = PlType.scoreM, color = colors.onSurface, maxLines = 1)
                }
            }
        }
    }
}

/** A starting XI: "Man City XI" and "2 changes" over the eleven, new starters in bold with a volt "new". */
@Composable
private fun XiTile(b: PreBlock.Xi) {
    val colors = PlTheme.colors
    Column(Modifier.fillMaxWidth().clip(TileShape).background(colors.well).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ClubCrest(b.club, 18.dp, clickable = false, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(b.head, style = PlTheme.typography.titleSmall, color = colors.onSurface, modifier = Modifier.weight(1f))
            b.changes?.let { Text(it, style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant) }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            buildAnnotatedString {
                val text = b.text
                var i = 0
                val marks = b.emphasis.mapNotNull { n -> text.indexOf(n).takeIf { it >= 0 }?.let { it to n } }.sortedBy { it.first }
                marks.forEach { (at, n) ->
                    if (at < i) return@forEach
                    append(text.substring(i, at))
                    withStyle(SpanStyle(color = colors.onSurface, fontWeight = FontWeight.SemiBold)) { append(n) }
                    withStyle(SpanStyle(color = colors.primary, fontWeight = FontWeight.SemiBold)) { append(" new") }
                    i = at + n.length
                }
                append(text.substring(i))
            },
            style = PlTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
        )
    }
}

/** Line-ups out: crest, "Man City XI", the changes tag, a chevron; opens the Line-ups tab. */
@Composable
private fun XiSummaryRow(card: FocusCardUi, b: PreBlock.XiSummary) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClickLabel = "Open line-ups") { nav.openMatch(card.match.id, section = com.plbox.app.ui.nav.Sections.lineups.key) }
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ClubCrest(b.club, 20.dp, clickable = false, contentDescription = null)
        Spacer(Modifier.width(12.dp))
        Text(b.head, style = PlTheme.typography.titleSmall, color = colors.onSurface, modifier = Modifier.weight(1f))
        b.changes?.let {
            Text(
                it, style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(colors.well).padding(horizontal = 10.dp, vertical = 4.dp),
            )
            Spacer(Modifier.width(4.dp))
        }
        PlIcon(PlIcons.chevronRight, null, size = 20.dp, tint = colors.caption)
    }
}

/** A plain row: a crest (or the line's icon) and the text. */
@Composable
private fun PreRow(b: PreBlock.Row) {
    val colors = PlTheme.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        when {
            b.club != null -> ClubCrest(b.club, 18.dp, clickable = false, contentDescription = null)
            b.kind?.icon() != null -> PlIcon(b.kind.icon()!!, null, size = 18.dp, tint = colors.onSurfaceVariant)
            else -> Spacer(Modifier.width(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(b.text, style = PlTheme.typography.bodyMedium, color = colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** The no-club hero's top scorers: a compact tile per side, face, "Top scorer", "Schade · 4". */
@Composable
private fun ScorerCompact(s: ScorerTile, modifier: Modifier) {
    val colors = PlTheme.colors
    val club = Clubs.get(s.clubId)
    Row(
        modifier.clip(TileShape).background(colors.well)
            .clearAndSetSemantics { contentDescription = "${club.shortName} top scorer, ${s.surname}, ${s.goals} goals" }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerAvatar(s.playerId, 36.dp, club.palette, shirt = s.shirt, clickable = false, contentDescription = null, clubId = s.clubId)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Top scorer", style = PlTheme.typography.labelSmall, color = colors.caption, maxLines = 1)
            Text("${s.surname} · ${s.goals}", style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ScorerFeature(s: ScorerTile) {
    val colors = PlTheme.colors
    val club = Clubs.get(s.clubId)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(TileShape)
            .background(colors.well)
            .clearAndSetSemantics {
                contentDescription = listOfNotNull("Top scorer, ${s.surname}, ${s.goals} goal${if (s.goals == 1) "" else "s"}", s.mark).joinToString(", ")
            }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            PlayerAvatar(s.playerId, 48.dp, club.palette, shirt = s.shirt, clickable = false, contentDescription = null, clubId = s.clubId)
            ClubCrest(club, 13.dp, Modifier.align(Alignment.BottomEnd).offset(3.dp, 3.dp), plate = CrestPlate.Circle, clickable = false, contentDescription = null)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Top scorer", style = PlTheme.typography.labelSmall, color = colors.caption)
            Text(s.surname, style = PlTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            s.mark?.let { Text(it, style = PlTheme.typography.labelSmall, color = if (it == "Out") colors.live else colors.caption) }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(s.goals.toString(), style = PlType.scoreM, color = colors.onSurface)
            Text(if (s.goals == 1) "goal" else "goals", style = PlTheme.typography.labelSmall, color = colors.caption)
        }
    }
}

/** Last met / last game: crest, score, crest, centred, with "May 2026" or "Won · Wed 3 Dec" under it. */
@Composable
private fun ResultTile(r: MiniResult, modifier: Modifier) {
    val colors = PlTheme.colors
    val word = when (r.result) {
        com.plbox.app.model.Result.Win -> "Won" to colors.win
        com.plbox.app.model.Result.Draw -> "Drew" to colors.draw
        com.plbox.app.model.Result.Loss -> "Lost" to colors.loss
        null -> null
    }
    Column(
        modifier
            .clip(TileShape)
            .background(colors.well)
            .clearAndSetSemantics {
                contentDescription = listOfNotNull(r.label, "${r.home.shortName} ${r.homeScore}, ${r.away.shortName} ${r.awayScore}", word?.first, r.caption).joinToString(", ")
            }
            .padding(horizontal = 8.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Text(r.label, style = PlTheme.typography.labelSmall, color = colors.caption, maxLines = 1)
        Row(verticalAlignment = Alignment.CenterVertically) {
            ClubCrest(r.home, 18.dp, clickable = false, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("${r.homeScore}${com.plbox.app.ui.Format.DASH}${r.awayScore}", style = PlType.scoreM, color = colors.onSurface, maxLines = 1, softWrap = false)
            Spacer(Modifier.width(8.dp))
            ClubCrest(r.away, 18.dp, clickable = false, contentDescription = null)
        }
        Text(
            buildAnnotatedString {
                word?.let { (w, c) ->
                    withStyle(SpanStyle(color = c, fontWeight = FontWeight.SemiBold)) { append(w) }
                    append(" · ")
                }
                append(r.caption)
            },
            style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1,
        )
    }
}

/** The clubs have never met in the Premier League. */
@Composable
private fun FirstMeetingTile(modifier: Modifier) {
    val colors = PlTheme.colors
    Column(
        modifier.clip(TileShape).background(colors.well).padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Text("Head to head", style = PlTheme.typography.labelSmall, color = colors.caption)
        Text("First Premier League meeting", style = PlTheme.typography.titleSmall, color = colors.onSurface, textAlign = TextAlign.Center)
    }
}

/** A club's team news (→ Preview, team news): crest and name; a check and "No absences", else the absences under it. */
@Composable
private fun NewsRow(card: FocusCardUi, b: PreBlock.News) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val ours = b.club.id == card.clubId
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClickLabel = "Open team news") { nav.openMatch(card.match.id, section = com.plbox.app.ui.nav.Sections.preview.key) }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ClubCrest(b.club, 18.dp, clickable = false, contentDescription = null)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(if (ours) "Team news" else b.club.shortName, style = PlTheme.typography.titleSmall, color = colors.onSurface)
            if (!b.clear) Text(b.text, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (b.clear) {
            Box(Modifier.size(20.dp).clip(CircleShape).background(colors.win), contentAlignment = Alignment.Center) {
                PlIcon(R.drawable.ic_check, null, size = 14.dp, tint = colors.onResult)
            }
            Spacer(Modifier.width(8.dp))
            Text("No absences", style = PlTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        Spacer(Modifier.width(4.dp))
        PlIcon(PlIcons.chevronRight, null, size = 20.dp, tint = colors.caption)
    }
}

// ---- Live, half-time and full time: D2 (design.md 3.1) -----------------------------------------------------

/** Lines the in-match tiles draw themselves; the rest (bans, off injured, info) follow as plain fact rows. */
private val IN_MATCH_DRAWN = setOf(LineKind.AsItStands, LineKind.Momentum, LineKind.Stats, LineKind.Impact, LineKind.Performer, LineKind.Next)

/**
 * The D2 scoreboard: the two clubs' colour halves (crest, name, scorers, red cards) with an 88 dp ink column
 * between them holding the score and the state chip; under it an ink bar with the progress wave while live and the
 * bar line ("⚡ Haaland scores · 61'", "Back about 21:02", "Win · HT 1–0"). [last]: nothing follows, so the
 * bottom corners close the card.
 */
@Composable
private fun Scoreboard(card: FocusCardUi, x: InMatchUi, last: Boolean) {
    val colors = PlTheme.colors
    val m = card.match
    val (hFill, aFill) = remember(card.home.club.id, card.away.club.id) { ClubColors.panels(card.home.club.palette, card.away.club.palette) }
    val tracked = card.phase.live
    val hasBar = x.bar != null || (tracked && m.isLive)
    val bottom = if (last && !hasBar) 32.dp else 6.dp
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(32.dp, 32.dp, bottom, bottom)),
    ) {
        ScoreHalf(card.home, hFill, start = true, Modifier.weight(1f).fillMaxHeight())
        InkPanel(Modifier.width(88.dp).fillMaxHeight()) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.sharedScoreBug(SharedKeys.scoreBug(m.id, FROM_HERO))) {
                    // An abandoned match keeps the score it reached.
                    val sc = m.abandonedScore ?: ((m.home.score ?: 0) to (m.away.score ?: 0))
                    AnimatedScore(sc.first, sc.second, PlType.scoreL, color = colors.onInk)
                }
                MatchStateChip(
                    m,
                    live = { card.added?.let { Text(it, style = PlType.scoreXS, color = colors.volt) } },
                    off = if (card.phase == Phase.Abandoned) "Abandoned" else card.status,
                )
            }
        }
        ScoreHalf(card.away, aFill, start = false, Modifier.weight(1f).fillMaxHeight())
    }
    if (hasBar) {
        Spacer(Modifier.height(4.dp))
        InkPanel(Modifier.fillMaxWidth(), shape = RoundedCornerShape(6.dp, 6.dp, if (last) 32.dp else 6.dp, if (last) 32.dp else 6.dp)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (tracked && m.isLive) LiveProgress(m, Modifier.fillMaxWidth().height(12.dp))
                x.bar?.let { text ->
                    val word = x.result
                    Text(
                        buildAnnotatedString {
                            if (word != null && text.startsWith(word)) {
                                withStyle(SpanStyle(color = if (word == "Win") colors.volt else colors.onInk, fontWeight = FontWeight.SemiBold)) { append(word) }
                                append(text.removePrefix(word))
                            } else append(text)
                        },
                        style = PlTheme.typography.bodySmall, color = colors.onInk, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** One club's half of the scoreboard: crest on its plate, the short name (with red cards), the scorers. */
@Composable
private fun ScoreHalf(panel: PanelUi, fill: Color, start: Boolean, modifier: Modifier) {
    ClubPanel(panel.club.palette, modifier, fill = fill, stripes = false, stroke = false) {
        val ink = LocalContentColor.current
        val align = if (start) Alignment.Start else Alignment.End
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalAlignment = align,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            ClubCrest(panel.club, 24.dp, clickable = false, contentDescription = null)
            com.plbox.app.ui.components.AutoName(
                panel.club.shortName, style = PlTheme.typography.titleMedium, color = ink,
                textAlign = if (start) TextAlign.Start else TextAlign.End,
            )
            // A list, never a wrapped sentence. One row per scorer (minutes grouped), each red
            // card as the card mark and the name; at most three rows, the rest as "+n more", so the card keeps
            // its size whatever the score.
            data class Entry(val text: String, val red: Boolean)
            val entries = panel.scorers.map { Entry(it, false) } + panel.sentOff.map { Entry(it, true) }
            if (entries.isNotEmpty()) {
                val shown = if (entries.size <= MAX_SCORER_ROWS) entries else entries.take(MAX_SCORER_ROWS - 1)
                Column(horizontalAlignment = align, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    shown.forEach { e ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (e.red && start) { RedCardMark(1); Spacer(Modifier.width(5.dp)) }
                            Text(e.text, style = PlTheme.typography.labelSmall, color = ink.copy(alpha = 0.92f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (e.red && !start) { Spacer(Modifier.width(5.dp)); RedCardMark(1) }
                        }
                    }
                    if (shown.size < entries.size) {
                        Text("+${entries.size - shown.size} more", style = PlTheme.typography.labelSmall, color = ink.copy(alpha = 0.7f), maxLines = 1)
                    }
                }
            } else {
                panel.line?.let {
                    Text(it, style = PlTheme.typography.labelSmall, color = ink.copy(alpha = 0.92f), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = if (start) TextAlign.Start else TextAlign.End)
                }
            }
        }
    }
}

/** Scorer rows a scoreboard half shows before "+n more". */
private const val MAX_SCORER_ROWS = 3

/**
 * The in-match facts (design.md 3.1 D2), on one grid (6 dp gaps, well tiles, 12 × 14 padding): live, the standing
 * as the feature tile (with the two outcome chips when late and close) and momentum; half-time, the stats tile, the
 * standing; full time, highlights, the player tile, table and xG as a pair, then bans and off injured, then the
 * next match.
 */
@Composable
private fun InMatchFacts(card: FocusCardUi, x: InMatchUi, rest: List<FactLine>) {
    // No box inside a box. The facts are blocks of the card itself, 4 dp under the scoreboard,
    // with the panels' corners (6 inside, 32 outside) — full time: Highlights and Table side by side; live and
    // half-time: As it stands. Every block is label on top, value at the bottom, so neighbours line up.
    val h = card.highlights
    val s = x.standing
    if (card.phase.result) {
        when {
            h != null && s != null -> Row(Modifier.fillMaxWidth().height(FactBlockHeight), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                HighlightsBlock(h, RoundedCornerShape(6.dp, 6.dp, 6.dp, 32.dp), Modifier.weight(1f).fillMaxHeight())
                TableBlock(s, RoundedCornerShape(6.dp, 6.dp, 32.dp, 6.dp), Modifier.weight(1f).fillMaxHeight())
            }
            s != null -> TableBlock(s, BottomBlock, Modifier.fillMaxWidth().height(FactBlockHeight))
            h != null -> HighlightsBlock(h, BottomBlock, Modifier.fillMaxWidth().height(FactBlockHeight))
        }
    } else if (s != null) {
        StandingBlock(s, x.outcomes)
    }
}

private val FactBlockHeight = 92.dp
private val BottomBlock = RoundedCornerShape(6.dp, 6.dp, 32.dp, 32.dp)

/** Full time: "Highlights" over a volt "Watch" button; the whole block opens the video. */
@Composable
private fun HighlightsBlock(h: HighlightsUi, shape: androidx.compose.ui.graphics.Shape, modifier: Modifier) {
    val colors = PlTheme.colors
    val uri = LocalUriHandler.current
    Column(
        modifier
            .clip(shape)
            .background(colors.card)
            .clickable(role = Role.Button, onClickLabel = "Watch highlights") { runCatching { uri.openUri(h.url) } }
            .testTag("highlights-tile")
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("Highlights", style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1)
        Row(
            Modifier.height(36.dp).clip(CircleShape).background(colors.volt).padding(start = 10.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlIcon(R.drawable.ic_play_arrow, null, size = 20.dp, tint = colors.onVolt)
            Spacer(Modifier.width(6.dp))
            Text("Watch", style = PlTheme.typography.labelLarge, color = colors.onVolt, maxLines = 1)
        }
    }
}

/** Full time: "Table" over the position with its move and the points. */
@Composable
private fun TableBlock(s: StandingTile, shape: androidx.compose.ui.graphics.Shape, modifier: Modifier) {
    val colors = PlTheme.colors
    Column(
        modifier.clip(shape).background(colors.card).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(s.label, style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1)
        Row(verticalAlignment = Alignment.Bottom) {
            PositionWithChange(s.position, s.change)
            s.caption?.substringBefore(" · ")?.let {
                Spacer(Modifier.width(10.dp))
                Text(it, style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1, modifier = Modifier.padding(bottom = 4.dp))
            }
        }
    }
}

/** Live and half-time: "As it stands" and the headline on the left, the position on the right; late and close, the swing tiles. */
@Composable
private fun StandingBlock(s: StandingTile, outcomes: List<Outcome>) {
    val colors = PlTheme.colors
    Column(Modifier.fillMaxWidth().clip(BottomBlock).background(colors.card).padding(horizontal = 18.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.label, style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                s.headline?.let { Text(it, style = PlTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            PositionWithChange(s.position, s.change)
        }
        if (outcomes.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                outcomes.forEach { o ->
                    Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(colors.well).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        ClubCrest(o.club, 16.dp, clickable = false, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("goal", style = PlTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                        Text(com.plbox.app.ui.Format.ordinal(o.position), style = PlTheme.typography.titleSmall, color = colors.onSurface)
                        if (o.change != 0) {
                            Spacer(Modifier.width(4.dp))
                            Text((if (o.change > 0) "▲" else "▼") + kotlin.math.abs(o.change), style = PlTheme.typography.labelMedium, color = if (o.change > 0) colors.win else colors.loss)
                        }
                    }
                }
            }
        }
    }
}

private val InTile = RoundedCornerShape(16.dp)

@Composable
private fun Modifier.tile(): Modifier = this.clip(InTile).background(PlTheme.colors.well).padding(horizontal = 14.dp, vertical = 12.dp)

/** "Up to 1st ▲1" as a big position and a coloured arrow. */
@Composable
private fun PositionWithChange(position: Int, change: Int) {
    val colors = PlTheme.colors
    Row(verticalAlignment = Alignment.Bottom) {
        Text(com.plbox.app.ui.Format.ordinal(position), style = PlType.scoreM, color = colors.onSurface)
        if (change != 0) {
            Spacer(Modifier.width(6.dp))
            Text(
                (if (change > 0) "▲" else "▼") + kotlin.math.abs(change),
                style = PlTheme.typography.labelLarge, color = if (change > 0) colors.win else colors.loss,
                modifier = Modifier.padding(bottom = 3.dp),
            )
        }
    }
}

/** Live: "As it stands" over the headline, the position on the right; late and close, the two outcome chips under it. */
@Composable
private fun StandingFeature(s: StandingTile, outcomes: List<Outcome>) {
    val colors = PlTheme.colors
    Column(Modifier.fillMaxWidth().tile()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.label, style = PlTheme.typography.labelSmall, color = colors.caption)
                s.headline?.let { Text(it, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            PositionWithChange(s.position, s.change)
        }
        if (outcomes.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                outcomes.forEach { o ->
                    Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(colors.card).padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ClubCrest(o.club, 12.dp, clickable = false, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("${o.club.shortName} goal", style = PlTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(com.plbox.app.ui.Format.ordinal(o.position), style = PlTheme.typography.titleSmall, color = colors.onSurface)
                            if (o.change != 0) {
                                Spacer(Modifier.width(4.dp))
                                Text((if (o.change > 0) "▲" else "▼") + kotlin.math.abs(o.change), style = PlTheme.typography.labelMedium, color = if (o.change > 0) colors.win else colors.loss)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Ten momentum readings as segments in the two clubs' data colours, the caption on the right. */
@Composable
private fun MomentumTile(mo: MomentumUi, card: FocusCardUi, hColor: Color, aColor: Color) {
    val colors = PlTheme.colors
    Column(Modifier.fillMaxWidth().tile().clearAndSetSemantics { contentDescription = "${mo.caption}, last 10 minutes" }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Momentum · last 10 min", style = PlTheme.typography.labelSmall, color = colors.caption, modifier = Modifier.weight(1f))
            Text(mo.caption, style = PlTheme.typography.labelLarge, color = colors.onSurface, maxLines = 1)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            mo.segments.forEach { s ->
                Box(Modifier.weight(1f).height(5.dp).clip(CircleShape).background(when { s > 0 -> hColor; s < 0 -> aColor; else -> colors.outlineVariant }))
            }
        }
    }
}

/** A home–away split bar: the home share in the home colour, the rest in the away colour, 2 dp apart. */
@Composable
private fun SplitBar(homeShare: Float, hColor: Color, aColor: Color, modifier: Modifier = Modifier) {
    val share = homeShare.coerceIn(0.04f, 0.96f)
    Row(modifier.fillMaxWidth().height(5.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(Modifier.weight(share).fillMaxHeight().clip(CircleShape).background(hColor))
        Box(Modifier.weight(1f - share).fillMaxHeight().clip(CircleShape).background(aColor))
    }
}

/** Half-time: "First half", then xG, on target and possession, each home value · label · away value over a split bar. */
@Composable
private fun StatsTile(stats: List<StatPair>, hColor: Color, aColor: Color) {
    val colors = PlTheme.colors
    Column(Modifier.fillMaxWidth().tile(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("First half", style = PlTheme.typography.labelSmall, color = colors.caption)
        stats.forEach { s ->
            Column(Modifier.clearAndSetSemantics { contentDescription = "${s.label} ${s.home} to ${s.away}" }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.home, style = PlType.scoreXS, color = colors.onSurface)
                    Text(s.label, style = PlTheme.typography.labelSmall, color = colors.caption, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    Text(s.away, style = PlType.scoreXS, color = colors.onSurface)
                }
                Spacer(Modifier.height(6.dp))
                SplitBar(s.homeShare, hColor, aColor)
            }
        }
    }
}

/** Full time: "Table", the position and its change, "29 pts · as it stands". */
@Composable
private fun TableTile(s: StandingTile, modifier: Modifier) {
    val colors = PlTheme.colors
    Column(modifier.tile(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(s.label, style = PlTheme.typography.labelSmall, color = colors.caption)
        PositionWithChange(s.position, s.change)
        s.caption?.let { Text(it, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2) }
    }
}

/** Full time, left of the pair: a volt play button, "Highlights", "Watch"; centred in its tile. */
@Composable
private fun HighlightsPairTile(h: HighlightsUi, modifier: Modifier) {
    val colors = PlTheme.colors
    val uri = LocalUriHandler.current
    Column(
        modifier
            .clip(InTile)
            .background(colors.well)
            .clickable(role = Role.Button, onClickLabel = "Watch highlights") { runCatching { uri.openUri(h.url) } }
            .testTag("highlights-tile")
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(colors.volt), contentAlignment = Alignment.Center) {
            PlIcon(R.drawable.ic_play_arrow, null, size = 24.dp, tint = colors.onVolt)
        }
        Text("Highlights", style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 1)
        Text("Watch", style = PlTheme.typography.labelSmall, color = colors.caption, maxLines = 1)
    }
}

/** Full time, right of the pair: "Table", the position with its move, the caption; centred in its tile. */
@Composable
private fun TableCentreTile(s: StandingTile, modifier: Modifier) {
    val colors = PlTheme.colors
    Column(
        modifier.clip(InTile).background(colors.well).padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Text(s.label, style = PlTheme.typography.labelSmall, color = colors.caption, maxLines = 1)
        PositionWithChange(s.position, s.change)
        s.caption?.let { Text(it, style = PlTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) }
    }
}

/** Full time: "xG", both values at the ends, the split bar under them. */
@Composable
private fun XgTile(s: StatPair, hColor: Color, aColor: Color, modifier: Modifier) {
    val colors = PlTheme.colors
    Column(modifier.tile().clearAndSetSemantics { contentDescription = "xG ${s.home} to ${s.away}" }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(s.label, style = PlTheme.typography.labelSmall, color = colors.caption)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.home, style = PlType.scoreM, color = colors.onSurface)
            Spacer(Modifier.weight(1f))
            Text(s.away, style = PlType.scoreM, color = colors.onSurface)
        }
        SplitBar(s.homeShare, hColor, aColor)
    }
}

/** Full time: the player's face with his club's crest, the label over the name, the detail on the right. */
@Composable
private fun PlayerTile(t: PlayerTileUi) {
    val colors = PlTheme.colors
    val club = t.clubId?.let { Clubs.get(it) }
    Row(
        Modifier.fillMaxWidth().tile().clearAndSetSemantics { contentDescription = listOfNotNull(t.label, t.name, t.detail).joinToString(", ") },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            PlayerAvatar(t.playerId, 42.dp, club?.palette, shirt = t.shirt, clickable = false, contentDescription = null, clubId = t.clubId)
            club?.let { ClubCrest(it, 12.dp, Modifier.align(Alignment.BottomEnd).offset(3.dp, 3.dp), plate = CrestPlate.Circle, clickable = false, contentDescription = null) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t.label, style = PlTheme.typography.labelSmall, color = colors.caption)
            Text(t.name, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        t.detail?.let {
            Spacer(Modifier.width(8.dp))
            Text(it.replace(" · ", "\n"), style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 3)
        }
    }
}

/** Full time: the highlights as a compact row (thumbnail with a volt play button, "Highlights", the score). */
@Composable
private fun HighlightsRow(h: HighlightsUi, m: com.plbox.app.model.Match) {
    val colors = PlTheme.colors
    val uri = LocalUriHandler.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val (w, hgt) = with(density) { 84.dp.roundToPx() to 48.dp.roundToPx() }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(InTile)
            .background(colors.well)
            .clickable(role = Role.Button, onClickLabel = "Watch highlights") { runCatching { uri.openUri(h.url) } }
            .testTag("highlights-tile")
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(84.dp, 48.dp).clip(RoundedCornerShape(10.dp)).background(colors.ink), contentAlignment = Alignment.Center) {
            if (h.image != null) {
                androidx.compose.foundation.Image(
                    com.plbox.app.ui.components.rememberImage(h.image, w, hgt), null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                )
            }
            Box(Modifier.size(24.dp).clip(CircleShape).background(colors.volt), contentAlignment = Alignment.Center) {
                PlIcon(R.drawable.ic_play_arrow, null, size = 16.dp, tint = colors.onVolt)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Highlights", style = PlTheme.typography.titleSmall, color = colors.onSurface)
            Text(highlightsSubtitle(m), style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        PlIcon(PlIcons.chevronRight, null, size = 20.dp, tint = colors.caption)
    }
}

/** Full time: the next match, "Next: Sunderland (H)" over the date, tap → its Match centre. */
@Composable
private fun NextRow(n: NextUi, card: FocusCardUi) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClickLabel = "Open next match") { nav.openMatch(n.matchId) }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ClubCrest(n.opponent, 18.dp, clickable = false, contentDescription = null)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Next: ${n.opponent.shortName} (${if (n.home) "H" else "A"})", style = PlTheme.typography.titleSmall, color = colors.onSurface)
            Text(n.whenText, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        PlIcon(PlIcons.chevronRight, null, size = 20.dp, tint = colors.caption)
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
    // While other games are live and this one is days away (S0, S1, S8): one ink strip — the opponent's crest on its
    // plate, "v Brentford (A) · Sun 01:30", where the club stands, and a chevron that opens the full card.
    InkPanel(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.screen)
            .pressScale(interaction)
            .clip(RoundedCornerShape(28.dp))
            .clickable(interaction, indication = null, role = Role.Button, onClickLabel = "Expand", onClick = onExpand),
        shape = RoundedCornerShape(28.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            ClubCrest(other, 28.dp, plate = CrestPlate.Circle, clickable = false, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(card.stripText, style = PlTheme.typography.titleSmall, color = colors.onInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                card.stripPosition?.let { TableImpactText(it, style = PlTheme.typography.bodySmall, color = colors.onInkVariant, maxLines = 1) }
            }
            PlIcon(R.drawable.ic_expand_more, "Expand", size = 24.dp, tint = colors.onInk)
        }
    }
}

/**
 * The live compact card (§2.4): the D2 scoreboard at half height — the clubs' colour halves with crest and name,
 * the ink column with the score and the live chip — and one caption line under it: scorers, as it stands.
 */
@Composable
private fun LiveCompactCard(card: FocusCardUi, modifier: Modifier) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val interaction = remember { MutableInteractionSource() }
    val m = card.match
    val (hFill, aFill) = remember(m.home.club.id, m.away.club.id) { ClubColors.panels(m.home.club.palette, m.away.club.palette) }
    val caption = listOfNotNull(
        listOfNotNull(card.home.line, card.away.line).joinToString(" · ").ifEmpty { null },
        card.lines.firstOrNull { it.kind == LineKind.AsItStands }?.text,
    ).joinToString(" · ").ifEmpty { null }
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = Space.screen)
            .pressScale(interaction)
            .clip(RoundedCornerShape(28.dp))
            .background(colors.card)
            .clickable(interaction, indication = null, role = Role.Button) { nav.openMatch(m.id, from = FROM_HERO) }
            .testTag("match-row"),
    ) {
        Row(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(28.dp, 28.dp, if (caption != null) 8.dp else 28.dp, if (caption != null) 8.dp else 28.dp))) {
            listOf(true, false).forEach { home ->
                if (!home) InkPanel(Modifier.width(80.dp).fillMaxHeight()) {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${m.home.score ?: 0}${com.plbox.app.ui.Format.DASH}${m.away.score ?: 0}", style = PlType.scoreM, color = colors.onInk, maxLines = 1)
                        MatchStateChip(m)
                    }
                }
                val p = if (home) card.home else card.away
                val fill = if (home) hFill else aFill
                OnPanel(p.club, fill) {
                    ClubPanel(p.club.palette, Modifier.weight(1f).fillMaxHeight(), fill = fill, stripes = false, stroke = false, shape = androidx.compose.ui.graphics.RectangleShape) {
                        Row(
                            Modifier.fillMaxSize().padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = if (home) Arrangement.Start else Arrangement.End,
                        ) {
                            if (home) {
                                ClubCrest(p.club, 22.dp, clickable = false, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                            }
                            AutoName(p.club.shortName, style = PlTheme.typography.titleSmall, min = 12.sp, color = LocalContentColor.current)
                            if (p.reds > 0) { Spacer(Modifier.width(4.dp)); RedCardMark(p.reds) }
                            if (!home) {
                                Spacer(Modifier.width(8.dp))
                                ClubCrest(p.club, 22.dp, clickable = false, contentDescription = null)
                            }
                        }
                    }
                }
            }
        }
        caption?.let {
            TableImpactText(it, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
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
