package com.plbox.app.ui.debug

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.plbox.app.model.AppClock
import com.plbox.app.model.Club
import com.plbox.app.model.Clubs
import com.plbox.app.model.Half
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.model.MomentumPoint
import com.plbox.app.model.PersonName
import com.plbox.app.model.Result
import com.plbox.app.model.Side
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.AutoName
import com.plbox.app.ui.components.BallGlyph
import com.plbox.app.ui.components.BellFab
import com.plbox.app.ui.components.BellToggle
import com.plbox.app.ui.components.CardColour
import com.plbox.app.ui.components.CardGlyph
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ClubPanel
import com.plbox.app.ui.components.CountUpNumber
import com.plbox.app.ui.components.CrestPlate
import com.plbox.app.ui.components.CutoutSize
import com.plbox.app.ui.components.EmptyState
import com.plbox.app.ui.components.ErrorCard
import com.plbox.app.ui.components.Flag
import com.plbox.app.ui.components.FlagSize
import com.plbox.app.ui.components.FormPills
import com.plbox.app.ui.components.InkPanel
import com.plbox.app.ui.components.LiveChip
import com.plbox.app.ui.components.LiveDot
import com.plbox.app.ui.components.LiveProgress
import com.plbox.app.ui.components.LowerThirdPlate
import com.plbox.app.ui.components.MomentumBars
import com.plbox.app.ui.components.NameFloor
import com.plbox.app.ui.components.NewsImage
import com.plbox.app.ui.components.PhotoScrim
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.PlayerAvatar
import com.plbox.app.ui.components.PlayerCutout
import com.plbox.app.ui.components.PlayerCutoutPanel
import com.plbox.app.ui.components.RedCardMark
import com.plbox.app.ui.components.ScoreBlock
import com.plbox.app.ui.components.ScoreBugMini
import com.plbox.app.ui.components.ScoreBugRow
import com.plbox.app.ui.components.ScoreLineRow
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.components.Skeleton
import com.plbox.app.ui.components.SkeletonLine
import com.plbox.app.ui.components.StaleBanner
import com.plbox.app.ui.components.StatBar
import com.plbox.app.ui.components.StatRow
import com.plbox.app.ui.components.StatusChip
import com.plbox.app.ui.components.SubGlyph
import com.plbox.app.ui.nav.ClubCompactBar
import com.plbox.app.ui.nav.FloatingBackButton
import com.plbox.app.ui.nav.ImmersiveHeader
import com.plbox.app.ui.nav.MatchCompactBar
import com.plbox.app.ui.nav.PlayerCompactBar
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.nav.SectionToolbar
import com.plbox.app.ui.nav.Sections
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.math.sin

/**
 * The component gallery (debug; `plbox://gallery`, or `-Dplbox.screens=gallery` in ShotsTest): every shared component
 * from design.md 4 in each of its states, with real clubs and players, so a theme or component change can be checked
 * in one light and one dark render. Nothing here navigates except crests and faces (to real clubs and players).
 *
 * Shared elements are off throughout (no specimen passes an origin), so the same match can appear in several
 * specimens.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Gallery() {
    val colors = PlTheme.colors
    Box(Modifier.fillMaxSize().background(colors.surface).testTag("gallery")) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + Space.listEnd),
        ) {
            Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                FloatingBackButton(onColour = false)
                Text("Component gallery", style = PlTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp))
            }
            Crests()
            Panels()
            Players()
            Flags()
            Glyphs()
            LiveParts()
            Bugs()
            Blocks()
            Rows()
            Form()
            Stats()
            States()
            Chrome()
            Names()
            News()
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Samples

private object S {
    val ars = Clubs.get("3")
    val avl = Clubs.get("7")
    val bou = Clubs.get("91")
    val bha = Clubs.get("36")
    val cov = Clubs.get("9")
    val ful = Clubs.get("54")
    val hul = Clubs.get("88")
    val lee = Clubs.get("2")
    val liv = Clubs.get("14")
    val mci = Clubs.get("43")
    val new = Clubs.get("4")
    val sun = Clubs.get("56")
    val tot = Clubs.get("6")
    /** Not in the curated table: neutral palette, abbr placeholder until (if ever) the badge loads. */
    val unknown = Clubs.get("9999", name = "Wrexham", shortName = "Wrexham", abbr = "WRX")

    /** Three days ahead of [AppClock] at 20:00 UTC, so the pre-match countdown reads naturally in any scene. */
    private val kickoff: Instant = AppClock.now().truncatedTo(ChronoUnit.DAYS).plus(3, ChronoUnit.DAYS).plus(20, ChronoUnit.HOURS)

    private fun m(
        id: String,
        home: Club,
        away: Club,
        state: MatchState,
        score: Pair<Int, Int>? = null,
        clock: Int? = null,
        half: Half? = null,
        tbc: Boolean = false,
        reds: Pair<Int, Int> = 0 to 0,
        ht: Pair<Int, Int>? = null,
        at: Instant = kickoff,
    ) = Match(
        id = id, matchweek = 13, kickoff = at, tbc = tbc, state = state, clockMinutes = clock,
        home = Side(home, score?.first, ht?.first, reds.first),
        away = Side(away, score?.second, ht?.second, reds.second),
        venue = "Tottenham Hotspur Stadium, London", attendance = null, half = half,
    )

    val pre = m("g-pre", tot, ful, MatchState.Scheduled)
    val tbcMatch = m("g-tbc", avl, sun, MatchState.Scheduled, tbc = true, at = Instant.parse("2026-12-13T15:00:00Z"))
    val live = m("g-live", bou, new, MatchState.Live, 2 to 1, clock = 63, half = Half.Second, ht = 1 to 1)
    val stoppage = m("g-stop", ars, mci, MatchState.Live, 1 to 1, clock = 102, half = Half.Second, reds = 0 to 1, ht = 0 to 1)
    val firstHalf = m("g-first", cov, hul, MatchState.Live, 0 to 0, clock = 17, half = Half.First)
    val halfTime = m("g-ht", avl, sun, MatchState.HalfTime, 1 to 0, ht = 1 to 0)
    val fullTime = m("g-ft", liv, lee, MatchState.FullTime, 3 to 0, reds = 0 to 2, ht = 2 to 0)
    val rout = m("g-rout", bha, avl, MatchState.FullTime, 10 to 2, ht = 6 to 1)
    val draw = m("g-draw", new, bou, MatchState.FullTime, 2 to 2, ht = 1 to 0)
    val postponed = m("g-pp", sun, bha, MatchState.Postponed, at = Instant.parse("2026-12-06T15:00:00Z"))
    /** S9 Abandoned: state stays Postponed, score and clock kept. */
    val abandoned = m("g-abd", tot, ful, MatchState.Postponed, 1 to 0, clock = 67, half = Half.Second, ht = 1 to 0).copy(abandoned = true)
    /** Suspended sub-state of S6: still Live, clock frozen. */
    val suspended = m("g-susp", liv, ars, MatchState.Live, 1 to 1, clock = 58, half = Half.Second, ht = 1 to 0).copy(suspended = true)

    val all = listOf(pre, tbcMatch, firstHalf, live, stoppage, suspended, halfTime, fullTime, rout, draw, postponed, abandoned)

    data class P(val id: String, val first: String, val last: String, val shirt: Int, val club: Club, val iso: String) {
        val name = PersonName(first, last, "$first $last")
    }

    val haaland = P("223094", "Erling", "Haaland", 9, mci, "no")
    val isak = P("219168", "Alexander", "Isak", 9, liv, "se")
    val vandeVen = P("491279", "Micky", "van de Ven", 37, tot, "nl")
    val porro = P("441164", "Pedro", "Porro", 23, tot, "es")
    val leno = P("80201", "Bernd", "Leno", 1, ful, "de")
    val iwobi = P("153133", "Alex", "Iwobi", 17, ful, "ng")
    val mcBurnie = P("169432", "Oliver", "McBurnie", 9, hul, "gb-sct")
    val calvertLewin = P("177815", "Dominic", "Calvert-Lewin", 9, lee, "gb-eng")
    /** A real academy player whose cut-out may not exist yet: exercises the fallbacks. */
    val williamsBarnett = P("611917", "Luca", "Williams-Barnett", 68, tot, "gb-eng")

    /** A plausible per-minute momentum trace (home positive). */
    val momentum: List<MomentumPoint> = (1..94).map { minute ->
        val v = (sin(minute / 6.0) * 0.6 + sin(minute / 2.3) * 0.3 + if (minute in 55..70) 0.4 else 0.0).toFloat()
        MomentumPoint(if (minute <= 47) Half.First else Half.Second, minute, v)
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Layout helpers

@Composable
private fun Section(title: String, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    SectionHeader(title, subtitle = subtitle)
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.screen), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

/** A caption above a specimen. */
@Composable
private fun Label(text: String, modifier: Modifier = Modifier) {
    Text(text, style = PlTheme.typography.labelMedium, color = PlTheme.colors.caption, modifier = modifier)
}

@Composable
private fun Specimen(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Label(label)
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Flow(gap: Int = 12, content: @Composable RowScope.() -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(gap.dp),
        verticalArrangement = Arrangement.spacedBy(gap.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        content = { content() },
    )
}

/** A small card on the page's card colour, so specimens that need a neutral surface sit on a real one. */
@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Radii.tile)).background(PlTheme.colors.card).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

// ---------------------------------------------------------------------------------------------------------------------
// Sections

@Composable
private fun Crests() = Section("ClubCrest", "Sizes 16–72 · Auto plate on each backdrop") {
    val sizes = listOf(16, 20, 24, 28, 32, 40, 48, 56, 72)
    Specimen("Neutral surface (bare in light; Circle plate in dark up to 40 dp)") {
        Flow(gap = 18) { sizes.forEach { ClubCrest(S.tot, it.dp) } }
    }
    Specimen("Club colour panel (white Cookie9Sided plate)") {
        ClubPanel(S.ars.palette, Modifier.fillMaxWidth(), shape = RoundedCornerShape(Radii.tile)) {
            Box(Modifier.padding(horizontal = 20.dp, vertical = 24.dp)) { Flow(gap = 22) { sizes.forEach { ClubCrest(S.ful, it.dp) } } }
        }
    }
    Specimen("Ink (plate) · all 20 clubs at 32") {
        InkPanel(Modifier.fillMaxWidth(), shape = RoundedCornerShape(Radii.tile)) {
            Box(Modifier.padding(20.dp)) { Flow(gap = 18) { Clubs.current.forEach { ClubCrest(it, 32.dp) } } }
        }
    }
    Specimen("Forced plates on neutral · unknown club placeholder · reservePlate") {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            ClubCrest(S.new, 40.dp, plate = CrestPlate.Club)
            ClubCrest(S.new, 40.dp, plate = CrestPlate.Circle)
            ClubCrest(S.new, 40.dp, plate = CrestPlate.None)
            ClubCrest(S.unknown, 40.dp)
            ClubCrest(S.unknown, 24.dp)
            Box(Modifier.background(PlTheme.colors.well)) { ClubCrest(S.mci, 40.dp, plate = CrestPlate.Club, reservePlate = true) }
        }
    }
    Specimen("Celebrate (tap to morph the plate)") {
        var n by remember { mutableIntStateOf(0) }
        ClubPanel(S.bou.palette, shape = RoundedCornerShape(Radii.tile), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ClubCrest(S.bou, 56.dp, celebrate = n, clickable = false)
                BellToggle(on = n % 2 == 1, onToggle = { n++ }, label = "Celebrate")
            }
        }
    }
}

@Composable
private fun Panels() = Section("ClubPanel", "Field, onField, stripes ≥ 160 dp, 14% stroke under 1.5:1, watermark") {
    val clubs = listOf(S.ars, S.tot, S.ful, S.new, S.bou, S.mci, S.cov, S.hul, S.lee, S.bha)
    clubs.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { club ->
                ClubPanel(club.palette, Modifier.weight(1f).height(88.dp), shape = RoundedCornerShape(Radii.tile)) {
                    Row(Modifier.padding(14.dp).align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically) {
                        ClubCrest(club, 32.dp)
                        Column(Modifier.padding(start = 14.dp)) {
                            AutoName(club.shortName, style = PlTheme.typography.titleMedium, min = NameFloor.row)
                            Text(club.abbr, style = PlType.scoreXS)
                        }
                    }
                }
            }
        }
    }
    Specimen("Striped, 180 dp, with watermark (Newcastle · Bournemouth)") {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(S.new, S.bou).forEach { club ->
                ClubPanel(club.palette, Modifier.weight(1f).height(180.dp), shape = RoundedCornerShape(Radii.groupOuter), watermark = club) {
                    Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                        ClubCrest(club, 48.dp)
                        AutoName(club.name, style = PlTheme.typography.headlineSmall, min = NameFloor.hero, modifier = Modifier.padding(top = 12.dp))
                    }
                }
            }
        }
    }
    Specimen("Clash rule: home field · away panel (ClubColors.panels)") {
        listOf(S.tot to S.ful, S.ars to S.bou, S.mci to S.cov, S.liv to S.sun).forEach { (h, a) ->
            val (hf, af) = ClubColors.panels(h, a)
            Row(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(Radii.tile))) {
                ClubPanel(h.palette, Modifier.weight(1f).fillMaxSize(), fill = hf) {
                    Row(Modifier.align(Alignment.CenterStart).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        ClubCrest(h, 28.dp)
                        Text(h.shortName, style = PlTheme.typography.titleSmall, modifier = Modifier.padding(start = 12.dp))
                    }
                }
                ClubPanel(a.palette, Modifier.weight(1f).fillMaxSize(), fill = af) {
                    Row(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(a.shortName, style = PlTheme.typography.titleSmall, modifier = Modifier.padding(end = 12.dp))
                        ClubCrest(a, 28.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Players() = Section("Players", "Cut-outs S/M/L/XL, avatars 24–48, fallbacks, cut-out panels") {
    Specimen("PlayerCutout S · M · L · XL on the club panel") {
        ClubPanel(S.mci.palette, Modifier.fillMaxWidth().height(140.dp), shape = RoundedCornerShape(Radii.groupOuter)) {
            Row(
                Modifier.align(Alignment.BottomStart).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                CutoutSize.entries.forEach { PlayerCutout(S.haaland.id, it, name = S.haaland.name, shirt = S.haaland.shirt) }
            }
        }
    }
    Specimen("Fallbacks (M): no id (shirt) · no image (shirt) · no image or shirt (initials) · real academy id") {
        ClubPanel(S.tot.palette, Modifier.fillMaxWidth().height(140.dp), shape = RoundedCornerShape(Radii.groupOuter)) {
            Row(
                Modifier.align(Alignment.BottomStart).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                PlayerCutout(null, CutoutSize.M, name = S.porro.name, shirt = S.porro.shirt)
                PlayerCutout("0", CutoutSize.M, name = S.vandeVen.name, shirt = S.vandeVen.shirt)
                PlayerCutout("0", CutoutSize.M, name = S.williamsBarnett.name)
                PlayerCutout(S.williamsBarnett.id, CutoutSize.M, name = S.williamsBarnett.name, shirt = S.williamsBarnett.shirt)
            }
        }
    }
    Specimen("PlayerAvatar 24 · 28 · 32 · 40 · 48, then fallbacks") {
        Card {
            Flow {
                listOf(24, 28, 32, 40, 48).forEach { PlayerAvatar(S.isak.id, it.dp, S.isak.club.palette, shirt = S.isak.shirt, name = S.isak.name) }
                PlayerAvatar(S.haaland.id, 48.dp, S.haaland.club.palette, shirt = S.haaland.shirt, name = S.haaland.name)
                PlayerAvatar(S.porro.id, 48.dp, S.porro.club.palette, shirt = S.porro.shirt, name = S.porro.name)
            }
            Label("No id (shirt) · missing image (initials) · no palette (fallback field)")
            Flow {
                PlayerAvatar(null, 40.dp, S.leno.club.palette, shirt = S.leno.shirt, name = S.leno.name)
                PlayerAvatar("0", 40.dp, S.iwobi.club.palette, name = S.iwobi.name)
                PlayerAvatar("0", 40.dp, null, name = S.mcBurnie.name)
                PlayerAvatar("0", 24.dp, S.hul.palette, shirt = 9, name = S.mcBurnie.name)
            }
        }
    }
    Specimen("PlayerCutoutPanel: XL with value + unit, L with label and plate value") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlayerCutoutPanel(
                S.haaland.id, S.haaland.name, S.haaland.club.palette,
                Modifier.weight(1.1f).height(188.dp), size = CutoutSize.XL, shirt = 9,
                label = "Golden Boot", value = "11", unit = "goals",
            )
            PlayerCutoutPanel(
                S.leno.id, S.leno.name, S.leno.club.palette,
                Modifier.weight(1f).height(188.dp), size = CutoutSize.L, shirt = 1,
                label = "Clean sheets", plateValue = "6",
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlayerCutoutPanel(S.calvertLewin.id, S.calvertLewin.name, S.lee.palette, Modifier.weight(1f).height(156.dp), shirt = 9, value = "6")
            PlayerCutoutPanel(S.mcBurnie.id, S.mcBurnie.name, S.hul.palette, Modifier.weight(1f).height(156.dp), shirt = 9, value = "6")
        }
    }
    Specimen("LowerThirdPlate: short, long (autosize 15 → 11), value, glyph") {
        InkPanel(Modifier.fillMaxWidth(), shape = RoundedCornerShape(Radii.tile), fill = PlTheme.colors.inkRaised) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LowerThirdPlate("Haaland", ring = Color(S.mci.palette.ring))
                LowerThirdPlate("Williams-Barnett", ring = Color(S.tot.palette.ring), modifier = Modifier.width(150.dp))
                LowerThirdPlate("Calvert-Lewin", ring = Color(S.lee.palette.ring), value = "6")
                LowerThirdPlate("Isak", ring = Color(S.liv.palette.ring), value = "7", glyph = { BallGlyph(size = 14.dp, tint = Color.White) })
            }
        }
    }
}

@Composable
private fun Flags() = Section("Flag", "3:2, 2 dp corners, 12% outline, globe fallback") {
    Card {
        listOf(FlagSize.Row, FlagSize.Header).forEach { w ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf("no", "se", "nl", "es", "de", "ng", "gb-eng", "gb-sct", "jp", "zz").forEach { Flag(it, width = w) }
            }
        }
    }
}

@Composable
private fun Glyphs() = Section("Glyphs and icons") {
    Card {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            CardGlyph(CardColour.Yellow)
            CardGlyph(CardColour.Red)
            CardGlyph(CardColour.SecondYellow)
            SubGlyph(on = true)
            SubGlyph(on = false)
            BallGlyph()
            RedCardMark(1)
            RedCardMark(2)
        }
        Flow(gap = 14) {
            listOf(
                PlIcons.today, PlIcons.notifications, PlIcons.notificationsActive, PlIcons.notificationsOff, PlIcons.search,
                PlIcons.back, PlIcons.share, PlIcons.openInNew, PlIcons.stadium, PlIcons.referee, PlIcons.schedule,
                PlIcons.trophy, PlIcons.play, PlIcons.history, PlIcons.chevronRight, PlIcons.refresh, PlIcons.offline,
                PlIcons.error, PlIcons.ball, PlIcons.gloves, PlIcons.boot, PlIcons.person,
            ).forEach { PlIcon(it, contentDescription = null) }
        }
    }
}

@Composable
private fun LiveParts() = Section("Live", "LiveDot, LiveChip, StatusChip, LiveProgress") {
    Card {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            LiveDot(pulse = false)
            LiveDot(size = 6.dp, pulse = false)
            LiveChip("17'")
            LiveChip("45+2'")
            LiveChip("90+12'")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            LiveChip("58'", stopped = true)
            StatusChip("Abandoned")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            StatusChip("FT")
            StatusChip("HT")
            StatusChip("Postponed")
            StatusChip("TBC")
        }
    }
    InkPanel(Modifier.fillMaxWidth(), shape = RoundedCornerShape(Radii.tile)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusChip("FT")
                StatusChip("Half-time", textColor = PlTheme.colors.volt)
                LiveChip("63'")
            }
            listOf(S.firstHalf, S.live, S.halfTime).forEach { m ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(m.clockLabel.orEmpty(), style = PlType.scoreXS, color = PlTheme.colors.onInkVariant, modifier = Modifier.width(56.dp))
                    LiveProgress(m, Modifier.weight(1f).height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun Bugs() = Section("ScoreBug", "Row (72 × 36) and Mini, every state") {
    Card {
        // The minute / HT / bell hangs below the pill without taking height, so leave room under each row.
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) { S.all.forEach { ScoreBugRow(it, belled = it === S.pre) } }
        Spacer(Modifier.height(8.dp))
    }
    Card {
        Flow(gap = 10) { S.all.forEach { ScoreBugMini(it, onClick = {}) } }
    }
}

@Composable
private fun Blocks() = Section("ScoreBlock", "The match header's centre, on split club panels") {
    listOf(S.pre, S.live, S.suspended, S.halfTime, S.fullTime, S.rout, S.postponed, S.abandoned).forEach { m ->
        val (hf, af) = ClubColors.panels(m.home.club, m.away.club)
        Box(Modifier.fillMaxWidth().height(184.dp).clip(RoundedCornerShape(Radii.groupOuter))) {
            Row(Modifier.fillMaxSize()) {
                ClubPanel(m.home.club.palette, Modifier.weight(1f).fillMaxSize(), fill = hf) {
                    Column(Modifier.align(Alignment.Center).padding(end = 62.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        ClubCrest(m.home.club, 48.dp, clickable = false)
                        AutoName(m.home.club.shortName, style = PlTheme.typography.titleMedium, min = NameFloor.hero, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
                    }
                }
                ClubPanel(m.away.club.palette, Modifier.weight(1f).fillMaxSize(), fill = af) {
                    Column(Modifier.align(Alignment.Center).padding(start = 62.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        ClubCrest(m.away.club, 48.dp, clickable = false)
                        AutoName(m.away.club.shortName, style = PlTheme.typography.titleMedium, min = NameFloor.hero, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
                    }
                }
            }
            ScoreBlock(m, Modifier.align(Alignment.Center))
        }
    }
}

@Composable
private fun Rows() = Section("ScoreLineRow", "Every state · followed Spurs and Bournemouth · belled pre-match · S9 dimmed") {
    val base = LocalSettings.current
    val settings = remember(base) { base.copy(followed = setOf(S.tot.id, S.bou.id), belled = setOf(S.pre.id)) }
    CompositionLocalProvider(LocalSettings provides settings) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.groupGap)) {
            S.all.forEachIndexed { i, m ->
                ScoreLineRow(m, shape = groupShape(i, S.all.size), onClick = {})
            }
        }
    }
    Specimen("Unfollowed: live tint, tag and sub-line slots, loser weight") {
        CompositionLocalProvider(LocalSettings provides LocalSettings.current.copy(followed = emptySet(), belled = emptySet())) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.groupGap)) {
                ScoreLineRow(S.pre, shape = groupShape(0, 5), tag = "XI", subLine = "in 2 h", onClick = {})
                ScoreLineRow(S.live, shape = groupShape(1, 5), subLine = "Goal · Kluivert 61'", onClick = {})
                ScoreLineRow(S.halfTime, shape = groupShape(2, 5), tag = "MW 29", onClick = {})
                ScoreLineRow(S.fullTime, shape = groupShape(3, 5), tag = "Affects you", onClick = {})
                ScoreLineRow(S.tbcMatch, shape = groupShape(4, 5), tag = "Rearranged", subLine = "Kick-off due", onClick = {})
            }
        }
    }
}

@Composable
private fun Form() = Section("FormPills and BellToggle", "Ring inside the newest pill, in the content colour") {
    Card {
        val w = Result.Win
        val d = Result.Draw
        val l = Result.Loss
        listOf(14, 16, 18, 20).forEach { size ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label("$size", Modifier.width(32.dp))
                FormPills(listOf(w, d, l, w, w), size = size.dp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            var a by remember { mutableStateOf(false) }
            var b by remember { mutableStateOf(true) }
            BellToggle(on = a, onToggle = { a = it })
            BellToggle(on = b, onToggle = { b = it })
            BellToggle(on = false, onToggle = {}, size = 48.dp)
            BellToggle(on = true, onToggle = {}, size = 48.dp)
        }
    }
    ClubPanel(S.tot.palette, Modifier.fillMaxWidth(), shape = RoundedCornerShape(Radii.tile)) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            FormPills(listOf(Result.Loss, Result.Win, Result.Draw, Result.Win, Result.Loss), size = 18.dp)
            FormPills(listOf(Result.Win, Result.Win, Result.Win), size = 14.dp)
        }
    }
}

@Composable
private fun Stats() = Section("Stats", "StatRow, StatBar, CountUpNumber, MomentumBars") {
    val colors = PlTheme.colors
    val (home, away) = ClubColors.dataPair(S.tot.palette, S.ful.palette, colors.card, colors.isDark, colors.onSurfaceVariant)
    Card {
        StatRow("Possession", 58.0, 42.0, home, away, format = { Format.percent(it) }, index = 0)
        StatRow("Expected goals (xG)", 1.84, 0.62, home, away, format = { Format.xgMatch(it) }, index = 1)
        StatRow("Shots", 14.0, 9.0, home, away, index = 2)
        StatRow("Fouls", 8.0, 13.0, home, away, index = 3, lowerIsBetter = true)
        StatRow("Corners", 0.0, 0.0, home, away, index = 4)
    }
    Card {
        listOf(S.haaland to 11, S.isak to 7, S.calvertLewin to 6, S.mcBurnie to 6).forEachIndexed { i, (p, goals) ->
            val c = ClubColors.dataColor(p.club.palette, colors.card, colors.isDark)
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlayerAvatar(p.id, 40.dp, p.club.palette, shirt = p.shirt, name = p.name)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(p.name.display, style = PlTheme.typography.titleSmall)
                    StatBar(goals / 11f, c, index = i)
                }
                CountUpNumber(goals.toDouble(), PlType.scoreM)
            }
        }
    }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ClubCrest(S.tot, 20.dp)
            Spacer(Modifier.weight(1f))
            ClubCrest(S.ful, 20.dp)
        }
        MomentumBars(S.momentum, home, away, Modifier.fillMaxWidth().height(120.dp))
        MomentumBars(S.momentum.take(40), home, away, Modifier.width(120.dp).height(24.dp))
    }
}

@Composable
private fun States() = Section("States", "Skeleton, ErrorCard, EmptyState, StaleBanner") {
    Column(verticalArrangement = Arrangement.spacedBy(Space.groupGap)) {
        repeat(3) { i ->
            Row(
                Modifier.fillMaxWidth().height(64.dp).clip(groupShape(i, 3)).background(PlTheme.colors.card).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SkeletonLine(72.dp)
                Spacer(Modifier.weight(1f))
                Skeleton(Modifier.size(24.dp), RoundedCornerShape(50))
                Skeleton(Modifier.padding(horizontal = 8.dp).size(72.dp, 36.dp), RoundedCornerShape(50))
                Skeleton(Modifier.size(24.dp), RoundedCornerShape(50))
                Spacer(Modifier.weight(1f))
                SkeletonLine(72.dp)
            }
        }
    }
    Skeleton(Modifier.fillMaxWidth().height(120.dp), RoundedCornerShape(Radii.groupOuter))
    ErrorCard("Couldn't load results", onRetry = {})
    ErrorCard("Couldn't load the table", onRetry = null)
    StaleBanner(Instant.parse("2026-12-03T14:02:00Z"))
    StaleBanner(Instant.parse("2026-12-03T14:02:00Z"), offline = false)
    Card {
        EmptyState(PlIcons.schedule, "No matches today. Matchweek 14 starts Saturday 6 December.", actionLabel = "All matches", onAction = {})
    }
}

@Composable
private fun Chrome() = Section("Chrome", "SectionToolbar (with and without the BellFab), ImmersiveHeader, compact bars, back") {
    val colors = PlTheme.colors
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radii.groupOuter)).background(colors.well).padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        var live by remember { mutableIntStateOf(0) }
        var club by remember { mutableIntStateOf(2) }
        var bell by remember { mutableStateOf(true) }
        SectionToolbar(Sections.forMatch(S.live), live, { live = it }, fab = { BellFab(bell, { bell = it }) }, newKeys = setOf("lineups"))
        SectionToolbar(Sections.forMatch(S.pre), 1, {}, fab = { BellFab(false, {}) })
        SectionToolbar(Sections.club, club, { club = it })
    }
    Specimen("ImmersiveHeader: club field, stripes, watermark, 56 dp top row, 32 dp bottom corners") {
        Box(Modifier.fillMaxWidth()) {
            val fill = Color(S.new.palette.field)
            ImmersiveHeader(background = { ClubPanel(S.new.palette, Modifier.matchParentSize(), watermark = S.new, stroke = false) {} }) {
                Box(Modifier.fillMaxWidth().height(56.dp))
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp)) {
                    ClubCrest(S.new, 68.dp, plate = CrestPlate.Club, reservePlate = true, clickable = false)
                    Spacer(Modifier.height(12.dp))
                    Text(S.new.name, style = PlTheme.typography.headlineMedium, color = ClubColors.onPanel(S.new.palette, fill))
                }
            }
            FloatingBackButton(onColour = true, onClick = {}, modifier = Modifier.padding(start = 8.dp, top = 4.dp))
        }
    }
    Specimen("Compact bars: match (live, play stopped, abandoned), club, player") {
        CompactBarSpecimen(colors.ink) { MatchCompactBar(S.live) }
        CompactBarSpecimen(colors.ink) { MatchCompactBar(S.suspended) }
        CompactBarSpecimen(colors.ink) { MatchCompactBar(S.abandoned) }
        CompactBarSpecimen(Color(S.tot.palette.field)) { ClubCompactBar(S.tot) }
        CompactBarSpecimen(Color(S.mci.palette.field)) {
            PlayerCompactBar(S.haaland.id, S.haaland.name.display, S.mci.palette, shirt = S.haaland.shirt, personName = S.haaland.name)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        FloatingBackButton(onColour = false, onClick = {})
        ClubPanel(S.tot.palette, Modifier.size(64.dp), shape = RoundedCornerShape(Radii.smallTile)) {
            FloatingBackButton(onColour = true, onClick = {}, modifier = Modifier.align(Alignment.Center))
        }
        ClubPanel(S.mci.palette, Modifier.size(64.dp), shape = RoundedCornerShape(Radii.smallTile)) {
            FloatingBackButton(onColour = true, onClick = {}, modifier = Modifier.align(Alignment.Center))
        }
    }
}

/** A DetailScaffold compact bar as it pins: 64 dp on [fill], back button, then [content] from 64 dp in. */
@Composable
private fun CompactBarSpecimen(fill: Color, content: @Composable RowScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(Radii.smallTile)).background(fill)) {
        CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides ClubColors.bestOn(fill),
            com.plbox.app.ui.theme.LocalBackdrop provides com.plbox.app.ui.theme.Backdrop.Colour,
        ) {
            Row(
                Modifier.fillMaxSize().padding(start = 64.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
        FloatingBackButton(onColour = true, onClick = {}, modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp))
    }
}

@Composable
private fun Names() = Section("AutoName", "Steps down to the floor (13 sp in rows); two lines where allowed; ellipsis only as a last resort") {
    Card {
        listOf(140, 110, 90).forEach { w ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label("$w", Modifier.width(32.dp))
                Column(Modifier.width(w.dp).background(PlTheme.colors.well)) {
                    AutoName("Bournemouth", style = PlTheme.typography.titleSmall)
                    AutoName("Brighton and Hove Albion", style = PlTheme.typography.titleSmall)
                    AutoName("Williams-Barnett", style = PlTheme.typography.titleSmall)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("2 ln", Modifier.width(32.dp))
            Column(Modifier.width(140.dp).background(PlTheme.colors.well)) {
                AutoName("Brighton and Hove Albion", style = PlTheme.typography.headlineSmall, min = NameFloor.hero, maxLines = 2)
            }
        }
    }
}

@Composable
private fun News() = Section("NewsImage", "Sized request, 16:9 and 16:10, scrim, branded fallback") {
    val url = "https://resources.premierleague.pulselive.com/photo-resources/2026/12/02/86c367d0-56c8-4d9e-9f68-fde640c6a28d/Newcastle-United-Premier-League-Fans-Fund-Liam-v3.jpg"
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radii.groupOuter))) {
        NewsImage(url, aspect = 16f / 10f)
        PhotoScrim(Modifier.matchParentSize())
        Text(
            "Inclusion, belief and meeting the first team: Liam's journey",
            style = PlTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier.align(Alignment.BottomStart).padding(20.dp),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        NewsImage(url, Modifier.width(112.dp), aspect = 112f / 84f, shape = RoundedCornerShape(Radii.thumbnail))
        NewsImage(null, Modifier.width(112.dp), aspect = 112f / 84f, shape = RoundedCornerShape(Radii.thumbnail))
        NewsImage("https://resources.premierleague.pulselive.com/photo-resources/missing.jpg", Modifier.weight(1f), shape = RoundedCornerShape(Radii.thumbnail))
    }
}
