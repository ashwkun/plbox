package com.plbox.app.ui.match

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plbox.app.data.matchcentre.CardMoment
import com.plbox.app.data.matchcentre.GoalMoment
import com.plbox.app.data.matchcentre.MatchNames
import com.plbox.app.data.matchcentre.Moment
import com.plbox.app.data.matchcentre.NoteKind
import com.plbox.app.data.matchcentre.NoteMoment
import com.plbox.app.data.matchcentre.PeriodMoment
import com.plbox.app.data.matchcentre.SubMoment
import com.plbox.app.model.Club
import com.plbox.app.model.EventKind
import com.plbox.app.model.Match
import com.plbox.app.ui.components.AvatarSize
import com.plbox.app.ui.components.BallGlyph
import com.plbox.app.ui.components.CardColour
import com.plbox.app.ui.components.CardGlyph
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ClubPanel
import com.plbox.app.ui.components.CutoutSize
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.PlayerAvatar
import com.plbox.app.ui.components.PlayerCutout
import com.plbox.app.ui.components.SubGlyph
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape

/** One key-moments row with its place in a grouped card (consecutive cards, subs and notes group). */
@Immutable
internal data class MomentRow(val moment: Moment, val index: Int, val count: Int)

/** Groups consecutive card, sub and note rows into grouped cards (outer 24 / inner 6, 2 dp gaps). */
internal fun momentRows(moments: List<Moment>): List<MomentRow> {
    val out = ArrayList<MomentRow>(moments.size)
    var i = 0
    while (i < moments.size) {
        val m = moments[i]
        if (m is GoalMoment || m is PeriodMoment) {
            out += MomentRow(m, 0, 1); i++; continue
        }
        var j = i
        while (j < moments.size && moments[j] !is GoalMoment && moments[j] !is PeriodMoment) j++
        val n = j - i
        for (k in i until j) out += MomentRow(moments[k], k - i, n)
        i = j
    }
    return out
}

private val SPINE_X = 26.dp
private val BODY_X = 60.dp

/**
 * Key moments (design.md 3.8, content.md 4.5 block 5 / 4.6 block 3): a single column over a 2 dp spine at x = 26 dp,
 * a minute bubble on the spine per event, then a GoalBanner, CardRow, SubRow or note row; period chips centred.
 * Items are keyed by the moment and animate with `animateItem` as new ones arrive.
 */
internal fun LazyListScope.momentItems(
    rows: List<MomentRow>,
    match: Match,
    names: MatchNames,
    focusClubId: String?,
    keyPrefix: String = "moment",
    stagger: Stagger? = null,
) {
    rows.forEachIndexed { idx, r ->
        val key = "$keyPrefix:${r.moment.key}"
        item(key = key, contentType = r.moment::class) {
            MomentItem(r, match, names, focusClubId, first = idx == 0, last = idx == rows.lastIndex, stagger = stagger, key = key)
        }
    }
}

@Composable
private fun LazyItemScope.MomentItem(
    r: MomentRow, match: Match, names: MatchNames, focusClubId: String?, first: Boolean, last: Boolean,
    stagger: Stagger? = null, key: String = r.moment.key,
) {
    val colors = PlTheme.colors
    val m = r.moment
    val spine = colors.outlineVariant
    val groupGap = if (r.index < r.count - 1) Space.groupGap else Space.s
    Box(
        motionItem()
            // Each moment follows its "Key events" header in the first-load cascade (capped at the sixth step).
            .then(if (stagger != null) Modifier.staggered(stagger, key) else Modifier)
            .fillMaxWidth()
            .padding(horizontal = Space.screen)
            .drawBehind {
                val x = SPINE_X.toPx()
                val w = 2.dp.toPx()
                val topY = if (first) size.height / 2 else 0f
                val bottomY = if (last) size.height / 2 else size.height
                drawRect(spine, Offset(x - w / 2, topY), Size(w, bottomY - topY))
            }
            .padding(bottom = if (m is PeriodMoment || m is GoalMoment) Space.s else groupGap),
    ) {
        if (m is PeriodMoment) {
            // On the rail: centred on its x where the pill fits, never past the row's start.
            PeriodPill(m.text, ring = colors.surface, modifier = Modifier.centredOn(SPINE_X))
            return@Box
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(BODY_X), contentAlignment = Alignment.CenterStart) {
                MinuteBubble(m.label, Modifier.offset(x = SPINE_X - 24.dp))
            }
            val club = if (clubOf(m) == match.home.club.id) match.home.club else match.away.club
            when (m) {
                is GoalMoment -> GoalBanner(m, match, club, names, focusClubId)
                is CardMoment -> GroupedRow(r) { CardRow(m, club, names) }
                is SubMoment -> GroupedRow(r) { SubRow(m, club, names) }
                is NoteMoment -> GroupedRow(r) { NoteRow(m, match) }
                else -> {}
            }
        }
    }
}

private fun clubOf(m: Moment): String? = when (m) {
    is GoalMoment -> m.clubId
    is CardMoment -> m.clubId
    is SubMoment -> m.clubId
    is NoteMoment -> m.clubId
    else -> null
}

@Composable
private fun MinuteBubble(text: String, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Box(
        // On the page, not in a card: well (#F1ECF7) vanishes against the light surface, chip reads in both themes.
        modifier.size(48.dp, 24.dp).clip(RoundedCornerShape(50)).background(colors.chip),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = PlType.scoreXS, color = colors.onSurface, maxLines = 1, autoSize = TextAutoSize.StepBased(11.sp, 15.sp, 1.sp))
    }
}

/**
 * "Kick-off", "Half-time · 0–1", "Full time · 1–1": the one period pill of Key events and Commentary, a 32 dp chip
 * with a 4 dp [ring] in the colour behind it (the page, or the card), so a rail running through it breaks cleanly.
 */
@Composable
internal fun PeriodPill(text: String, ring: Color, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    Box(
        modifier
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(50))
            .background(ring)
            .padding(4.dp)
            .height(32.dp)
            .clip(RoundedCornerShape(50))
            .background(colors.chip)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = PlTheme.typography.labelMedium, color = colors.onSurface, maxLines = 1)
    }
}

/** Places the child centred on [x] from the start, moved in only as far as it must to stay inside the row. */
private fun Modifier.centredOn(x: androidx.compose.ui.unit.Dp): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minWidth = 0))
    val width = if (constraints.hasBoundedWidth) constraints.maxWidth else p.width
    val left = (x.roundToPx() - p.width / 2).coerceIn(0, (width - p.width).coerceAtLeast(0))
    layout(width, p.height) { p.place(left, 0) }
}

@Composable
private fun GroupedRow(r: MomentRow, content: @Composable BoxScope.() -> Unit) {
    val colors = PlTheme.colors
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(groupShape(r.index, r.count))
            .background(colors.card)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart,
        content = content,
    )
}

/**
 * GoalBanner (320 × 96, radius 24, the benefiting side's field): the scorer's cut-out bottom-flush on an Arch halo,
 * full name, assist / penalty / own goal, and the running score in an ink pill (volt when the followed club scored).
 * A ruled-out goal stays, struck through: "Ruled out (VAR)".
 */
@Composable
private fun GoalBanner(g: GoalMoment, match: Match, club: Club, names: MatchNames, focusClubId: String?) {
    val colors = PlTheme.colors
    val (homeFill, awayFill) = ClubColors.panels(match.home.club, match.away.club)
    val fill = if (club.id == match.home.club.id) homeFill else awayFill
    val on = ClubColors.onPanel(club.palette, com.plbox.app.ui.components.liftedFill(club.palette, fill))
    val person = names.person(g.scorerId)
    val sub = when {
        g.ruledOut -> if (g.viaVar) "Ruled out (VAR)" else "Ruled out"
        g.kind == EventKind.OwnGoal -> "Own goal"
        g.kind == EventKind.PenaltyGoal -> "Penalty" + (g.assist?.let { " · won by $it" } ?: "")
        g.assist != null -> "Assist ${g.assist}"
        else -> null
    }
    val ours = focusClubId != null && focusClubId == g.clubId
    ClubPanel(
        club.palette,
        Modifier.fillMaxWidth().height(96.dp).clearAndSetSemantics {
            contentDescription = "Goal, ${g.label}, ${g.scorer}${sub?.let { ", $it" } ?: ""}, ${g.homeScore}–${g.awayScore}"
        },
        shape = RoundedCornerShape(Radii.groupOuter),
        fill = fill,
    ) {
        Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            // E4: the scorer's "scores"/"celebrates" photo replaces the cut-out once the PL has one.
            val photo = com.plbox.app.ui.media.LocalMatchMedia.current?.goalPhoto(g, names)
            if (photo != null) {
                com.plbox.app.ui.media.GoalPhotoThumb(photo, MediaFrom.MOMENTS, Modifier.padding(end = 12.dp).width(96.dp).fillMaxHeight())
            } else Box(Modifier.width(76.dp).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                PlayerCutout(
                    g.scorerId, CutoutSize.M,
                    name = person,
                    shirt = null,
                    clubId = club.id,
                    sharedFrom = "moment-${g.key}",
                )
            }
            Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.Center) {
                Text(
                    g.scorer,
                    style = PlTheme.typography.titleMedium.copy(textDecoration = if (g.ruledOut) TextDecoration.LineThrough else null),
                    color = on,
                    maxLines = 2,
                    autoSize = TextAutoSize.StepBased(15.sp, 18.sp, 1.sp),
                )
                if (sub != null) Text(sub, style = PlTheme.typography.bodySmall, color = on.copy(alpha = 0.8f), maxLines = 1)
            }
            val volt = ours && !g.ruledOut
            // Ink vanishes on a near-black field (Fulham): lift the pill to inkRaised, or white 16% when that is dark too.
            val pill = when {
                volt -> colors.volt
                ClubColors.contrast(colors.ink, fill) >= 1.5 -> colors.ink
                ClubColors.contrast(colors.inkRaised, fill) >= 1.5 -> colors.inkRaised
                else -> Color.White.copy(alpha = 0.16f)
            }
            Box(
                Modifier.padding(end = 12.dp).height(32.dp).clip(RoundedCornerShape(50)).background(pill).padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "${g.homeScore}–${g.awayScore}",
                    style = PlType.scoreS.copy(textDecoration = if (g.ruledOut) TextDecoration.LineThrough else null),
                    color = if (volt) colors.onVolt else colors.onInk,
                )
            }
        }
    }
}

/** CardRow: avatar 40 with the card badge, initialled name, "Yellow card" (+ reason), crest 20. */
@Composable
private fun CardRow(c: CardMoment, club: Club, names: MatchNames) {
    val colors = PlTheme.colors
    val kind = when (c.kind) {
        EventKind.SecondYellow -> CardColour.SecondYellow
        EventKind.RedCard -> CardColour.Red
        else -> CardColour.Yellow
    }
    val label = when (c.kind) {
        EventKind.SecondYellow -> "Second yellow"
        EventKind.RedCard -> "Red card"
        else -> "Yellow card"
    } + (c.reason?.let { " · $it" } ?: "")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(44.dp)) {
            if (c.playerId != null) {
                PlayerAvatar(c.playerId, AvatarSize.L, club.palette, name = names.person(c.playerId), clubId = club.id, sharedFrom = "moment-${c.key}")
            } else {
                Box(Modifier.size(AvatarSize.L).clip(RoundedCornerShape(50)).background(colors.well), contentAlignment = Alignment.Center) {
                    PlIcon(PlIcons.person, null, size = 20.dp, tint = colors.onSurfaceVariant)
                }
            }
            CardGlyph(kind, Modifier.align(Alignment.BottomEnd), height = 14.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(c.name, style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 1)
            Text(label, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2)
        }
        ClubCrest(club, 20.dp, contentDescription = club.shortName)
    }
}

/** SubRow: incoming avatar 40 over the outgoing 32, "On …" with an up arrow, "Off …" with a down arrow, crest 20. */
@Composable
private fun SubRow(s: SubMoment, club: Club, names: MatchNames) {
    val colors = PlTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(width = 60.dp, height = 44.dp)) {
            // The player going off sits behind, dimmed.
            PlayerAvatar(s.offId, AvatarSize.M, club.palette, Modifier.align(Alignment.BottomEnd).alpha(0.6f), name = names.person(s.offId), clubId = club.id, sharedFrom = "moment-${s.key}")
            PlayerAvatar(s.onId, AvatarSize.L, club.palette, Modifier.align(Alignment.TopStart), name = names.person(s.onId), clubId = club.id, sharedFrom = "moment-${s.key}")
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SubGlyph(on = true, size = 16.dp)
                Text("On ${s.on}", style = PlTheme.typography.titleSmall, color = colors.onSurface, maxLines = 1)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SubGlyph(on = false, size = 16.dp)
                // "Off A. Iwobi · tactical" / "· injury": the reason in the injury colour only when it is one.
                val reason = s.reason ?: "injury".takeIf { s.injury }
                Text(
                    androidx.compose.ui.text.buildAnnotatedString {
                        append("Off ${s.off}")
                        if (reason != null) {
                            append(" · ")
                            if (s.injury) withStyle(androidx.compose.ui.text.SpanStyle(color = colors.loss)) { append(reason) } else append(reason)
                        }
                    },
                    style = PlTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
        ClubCrest(club, 20.dp, contentDescription = club.shortName)
    }
}

/** VAR, woodwork, penalties and "+N added": a glyph tile, the line, and the club's crest when it belongs to one. */
@Composable
private fun NoteRow(n: NoteMoment, match: Match) {
    val colors = PlTheme.colors
    val club = when (n.clubId) {
        match.home.club.id -> match.home.club
        match.away.club.id -> match.away.club
        else -> null
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(colors.well), contentAlignment = Alignment.Center) {
            when (n.kind) {
                NoteKind.Var -> Text("VAR", style = PlType.score2XS, color = colors.onSurface)
                NoteKind.Added -> PlIcon(PlIcons.schedule, null, size = 20.dp, tint = colors.onSurfaceVariant)
                else -> BallGlyph(size = 18.dp, tint = colors.onSurfaceVariant, contentDescription = null)
            }
        }
        Text(n.text, style = PlTheme.typography.bodyMedium, color = colors.onSurface, modifier = Modifier.weight(1f), maxLines = 3)
        if (club != null) ClubCrest(club, 20.dp, contentDescription = club.shortName)
    }
}
