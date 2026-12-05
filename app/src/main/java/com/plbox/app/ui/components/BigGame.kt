package com.plbox.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plbox.app.model.Club
import com.plbox.app.model.Match
import com.plbox.app.model.MatchState
import com.plbox.app.ui.Format
import com.plbox.app.ui.nav.LocalAppActions
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Must watch: the matches worth watching, the same rule on Today and Matches. A match is big
 * when both clubs are among the six most followed (Arsenal, Chelsea, Liverpool, Man City, Man Utd, Spurs), when it
 * is a derby (North London, Merseyside, Manchester, Tyne–Wear, M23), or when both clubs are in the top four.
 */
object BigGames {
    private val SIX = setOf("ARS", "CHE", "LIV", "MCI", "MUN", "TOT")
    private val DERBIES = mapOf(
        setOf("ARS", "TOT") to "North London derby",
        setOf("LIV", "EVE") to "Merseyside derby",
        setOf("MCI", "MUN") to "Manchester derby",
        setOf("NEW", "SUN") to "Tyne–Wear derby",
        setOf("BHA", "CRY") to "M23 derby",
    )

    /**
     * The card's eyebrow when [m] is a must-watch match, else null: why it is one — the derby's name, "Top-four
     * clash", or "Big six clash" — with the clubs' table positions when [position] knows both ("North London derby ·
     * 8th v 1st", "Top-four clash · 2nd v 3rd"). The section is "Must watch", so the card says
     * why rather than repeating it.
     */
    fun label(m: Match, position: (String) -> Int?): String? {
        val home = m.home.club
        val away = m.away.club
        val hp = position(home.id)
        val ap = position(away.id)
        val topFour = hp != null && ap != null && hp <= 4 && ap <= 4
        val head = DERBIES[setOf(home.abbr, away.abbr)]
            ?: if (topFour) "Top-four clash" else if (home.abbr in SIX && away.abbr in SIX) "Big six clash" else return null
        return if (hp != null && ap != null) "$head · ${Format.ordinal(hp)} v ${Format.ordinal(ap)}" else head
    }
}

/** Every big game card has this one size, in a carousel or alone, in every state. */
val BigGameCardHeight: Dp = 132.dp
val BigGameCardWidth: Dp = 300.dp

/**
 * The match card (design.md 3.1, 3.2, 3.6): one compact skeleton for every state, so cards side by side never differ in height. A 44 dp ink strip with the volt [label] ("North London derby
 * · 8th v 1st", "Matchweek 14") and the bell before full time; 3 dp under it the two clubs' colour halves around a
 * 76 dp ink column. Each half stacks the crest on its plate over the name and [homeCaption] / [awayCaption]
 * ("8th · 19 pts"), on the outer side, at the height those lines need. The column holds the kick-off time over the day ("Tomorrow"), or the
 * score over the minute (volt), "HT", "FT", like every match row. Tap → Match centre.
 */
@Composable
fun BigGameCard(
    m: Match,
    label: String,
    homeCaption: String?,
    awayCaption: String?,
    modifier: Modifier = Modifier,
    sharedFrom: String? = null,
    now: Instant = Instant.now(),
    zone: ZoneId = Format.zone(),
) {
    val colors = PlTheme.colors
    val nav = LocalNavigator.current
    val settings = LocalSettings.current
    val actions = LocalAppActions.current
    val (homeFill, awayFill) = remember(m.home.club.id, m.away.club.id) { ClubColors.panels(m.home.club, m.away.club) }
    val bell = !m.isFinished && !m.abandoned && m.state != MatchState.Postponed
    Column(
        modifier
            .height(BigGameCardHeight)
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClickLabel = "Open match") { nav.openMatch(m.id, from = sharedFrom) }
            .testTag("big-game"),
    ) {
        InkPanel(Modifier.fillMaxWidth().height(44.dp)) {
            Row(
                Modifier.fillMaxSize().padding(start = 18.dp, end = if (bell) 2.dp else 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = PlTheme.typography.labelLarge, color = colors.volt, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (bell) BellToggle(settings.alertsOn(m), onToggle = { actions.setMatchAlerts(m, it) }, size = 40.dp)
            }
        }
        Spacer(Modifier.height(3.dp))
        Row(
            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(6.dp, 6.dp, 0.dp, 0.dp)),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            BigHalf(m.home.club, homeFill, homeCaption, start = true, Modifier.weight(1f).fillMaxHeight())
            InkPanel(Modifier.width(76.dp).fillMaxHeight()) {
                BigCentre(m, now, zone, Modifier.align(Alignment.Center))
            }
            BigHalf(m.away.club, awayFill, awayCaption, start = false, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

/**
 * One club's half: the crest at the top, the name and the caption at the bottom, on the outer side; the half is only
 * as tall as those three lines need, so nothing is cut at carousel width and nothing floats in empty space.
 */
@Composable
private fun BigHalf(club: Club, fill: Color, caption: String?, start: Boolean, modifier: Modifier) {
    ClubPanel(club.palette, modifier, fill = fill, stripes = false, stroke = false) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = if (start) Alignment.Start else Alignment.End,
        ) {
            ClubCrest(club, 24.dp, plate = CrestPlate.Circle, clickable = false, contentDescription = null)
            Column(horizontalAlignment = if (start) Alignment.Start else Alignment.End) {
                AutoName(
                    club.shortName, style = PlTheme.typography.titleSmall, min = 11.sp, color = LocalContentColor.current,
                    fontWeight = FontWeight.Bold, textAlign = if (start) TextAlign.Start else TextAlign.End,
                )
                caption?.let {
                    Text(it, style = PlTheme.typography.labelSmall, color = LocalContentColor.current.copy(alpha = 0.85f), maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** The ink column: the time over the day, or the score over the minute / "HT" / "FT" ("P–P" when postponed). */
@Composable
private fun BigCentre(m: Match, now: Instant, zone: ZoneId, modifier: Modifier) {
    val colors = PlTheme.colors
    val score = m.abandonedScore ?: if (m.hasScore) (m.home.score ?: 0) to (m.away.score ?: 0) else null
    val (top, sub) = when {
        m.state == MatchState.Postponed -> "P${Format.DASH}P" to "Postponed"
        score == null -> BugText.time(m) to run {
            when (ChronoUnit.DAYS.between(Format.date(now, zone), Format.date(m.kickoff, zone))) {
                0L -> "Today"
                1L -> "Tomorrow"
                else -> java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.UK).format(m.kickoff.atZone(zone))
            }
        }
        else -> "${score.first}${Format.DASH}${score.second}" to when {
            m.abandoned -> "Abandoned"
            m.state == MatchState.HalfTime -> "HT"
            m.isLive -> BugText.label(m)
            m.isFinished -> "FT"
            else -> null
        }
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(top, style = if (score != null) PlType.scoreM else PlType.scoreS, color = colors.onInk, maxLines = 1, softWrap = false)
        sub?.let {
            Spacer(Modifier.height(2.dp))
            Text(
                it, style = PlTheme.typography.labelSmall, maxLines = 1, softWrap = false,
                color = if (m.isLive && m.state != MatchState.HalfTime) colors.volt else colors.onInkVariant,
            )
        }
    }
}

/** Must-watch matches side by side: one width and height each (a lone card takes the full width at the same height). */
@Composable
fun BigGameRow(count: Int, modifier: Modifier = Modifier, card: @Composable (index: Int, modifier: Modifier) -> Unit) {
    if (count == 1) {
        Box(modifier.fillMaxWidth().padding(horizontal = com.plbox.app.ui.theme.Space.screen)) { card(0, Modifier.fillMaxWidth()) }
        return
    }
    androidx.compose.foundation.lazy.LazyRow(
        modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = com.plbox.app.ui.theme.Space.screen),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(count) { i -> card(i, Modifier.width(BigGameCardWidth)) }
    }
}
