package com.plbox.app.ui.club

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plbox.app.R
import com.plbox.app.app
import com.plbox.app.model.Club
import com.plbox.app.model.Clubs
import com.plbox.app.ui.ClubData
import com.plbox.app.ui.ClubViewModel
import com.plbox.app.ui.Format
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ClubPanel
import com.plbox.app.ui.components.CrestPlate
import com.plbox.app.ui.components.FormPills
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.feedViewModel
import com.plbox.app.ui.nav.ClubCompactBar
import com.plbox.app.ui.nav.DetailScaffold
import com.plbox.app.ui.nav.ImmersiveHeader
import com.plbox.app.ui.nav.LocalAppActions
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.nav.Sections
import com.plbox.app.ui.nav.SharedKeys
import com.plbox.app.ui.theme.ClubColors
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.PlType

/**
 * Club page (design.md 3.6), route `club/{teamId}?section=`.
 *
 * Fixed signature (the shell calls it): [teamId] is the PL team id; [section] is `overview`, `matches`, `squad`,
 * `news` or null (overview). [from] is the shared-element origin (null for deep links): the header crest's key is
 * `SharedKeys.clubCrest(teamId, from)`. The header renders instantly from `Clubs.get(teamId)`.
 *
 * Foundation version: header (field, stripes, watermark, crest plate, name, ground, position/points/form,
 * Follow), compact bar and section stubs. The Club builder owns this package.
 */
@Composable
fun ClubScreen(teamId: String, section: String?, from: String? = null) {
    val app = LocalContext.current.app
    val vm = feedViewModel(key = teamId) { ClubViewModel(app, teamId) }
    val load by vm.club.state.collectAsStateWithLifecycle()
    val data = load.value
    val club = data?.profile?.club ?: Clubs.get(teamId)
    val fill = Color(club.palette.field)
    DetailScaffold(
        sections = Sections.club,
        section = section,
        header = { ClubHeader(club, data, from) },
        compactBarFill = fill,
        compactBar = { ClubCompactBar(club, fill) },
        headerLuminanceLight = ClubColors.lightStatusIcons(fill),
    ) { s, padding ->
        when (s.key) {
            Sections.matches.key -> ClubMatchesSection(data, padding)
            Sections.squad.key -> ClubSquadSection(data, padding)
            Sections.news.key -> ClubNewsSection(data, padding)
            else -> ClubOverviewSection(data, padding)
        }
    }
}

@Composable
private fun ClubHeader(club: Club, data: ClubData?, from: String?) {
    val row = data?.table?.rows?.firstOrNull { it.club.id == club.id }
    val ground = data?.profile?.fixtures?.firstOrNull { it.home.club.id == club.id }?.venue
    ImmersiveHeader(
        background = { ClubPanel(club.palette, Modifier.matchParentSize(), watermark = club, stroke = false) {} },
    ) {
        val on = ClubColors.onPanel(club.palette, Color(club.palette.field))
        Box(Modifier.fillMaxWidth().height(56.dp).padding(end = 16.dp), contentAlignment = Alignment.CenterEnd) {
            FollowToggle(club)
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp)) {
            ClubCrest(club, 68.dp, plate = CrestPlate.Club, reservePlate = true, clickable = false, sharedKey = SharedKeys.clubCrest(club.id, from))
            Spacer(Modifier.height(12.dp))
            Text(
                club.name,
                style = PlTheme.typography.headlineMedium,
                color = on,
                maxLines = 2,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(22.sp, 28.sp, 1.sp),
            )
            Format.ground(ground)?.let { Text(it, style = PlTheme.typography.bodyMedium, color = on.copy(alpha = 0.8f)) }
            if (row != null) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(row.position.toString(), style = PlType.scoreL, color = on)
                        Text(Format.ordinal(row.position).dropWhile(Char::isDigit), style = PlTheme.typography.labelMedium, color = on, modifier = Modifier.padding(start = 2.dp, bottom = 4.dp))
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(row.overall.points.toString(), style = PlType.scoreL, color = on)
                        Text("pts", style = PlTheme.typography.labelMedium, color = on, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
                    }
                    FormPills(row.form, Modifier.padding(bottom = 6.dp), size = 18.dp)
                }
            }
        }
    }
}

/**
 * The header's Follow toggle (3.6): white 20 % + bell + "Follow", or volt + check + "Following". 40 dp tall inside
 * a 48 dp touch target.
 */
@Composable
private fun FollowToggle(club: Club) {
    val colors = PlTheme.colors
    val settings = LocalSettings.current
    val actions = LocalAppActions.current
    val haptics = LocalHapticFeedback.current
    val on = club.id in settings.followed
    val bg by animateColorAsState(if (on) colors.volt else Color.White.copy(alpha = 0.2f), PlTheme.motion.fastEffectsSpec(), label = "follow")
    val fg = if (on) colors.onVolt else Color.White
    Row(
        Modifier
            .minimumInteractiveComponentSize()
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .semantics { role = Role.Switch; stateDescription = if (on) "Following" else "Not following" }
            .testTag("follow")
            .clickable {
                haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                actions.toggleFollow(club.id)
            }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PlIcon(if (on) R.drawable.ic_check else R.drawable.ic_notifications, null, size = 18.dp, tint = fg)
        Text(if (on) "Following" else "Follow", style = PlTheme.typography.labelLarge, color = fg)
    }
}
