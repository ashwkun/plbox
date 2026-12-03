package com.plbox.app.ui.alerts

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.plbox.app.R
import com.plbox.app.app
import com.plbox.app.data.Alert
import com.plbox.app.live.MatchNotifier
import com.plbox.app.live.ScheduleWorker
import com.plbox.app.model.Club
import com.plbox.app.model.Clubs
import com.plbox.app.ui.components.AutoName
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.ClubPanel
import com.plbox.app.ui.components.CrestPlate
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.components.PlIcons
import com.plbox.app.ui.components.SectionHeader
import com.plbox.app.ui.nav.LocalAppActions
import com.plbox.app.ui.nav.LocalNavigator
import com.plbox.app.ui.nav.LocalSettings
import com.plbox.app.ui.theme.OnNeutral
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Radii
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape
import kotlinx.coroutines.launch

/**
 * Alerts and settings (design.md 3.10), route `alerts` (pushed from every root top bar).
 *
 * Fixed signature (the shell calls it): no arguments. This is the foundation's functional port of the old
 * screen onto the new model and components (follow clubs, alert switches, Live Update, test goal); the Alerts
 * builder restyles it per 3.10 (ClubTile, SwitchRow, NotificationPreview).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlertsScreen() {
    val context = LocalContext.current
    val prefs = context.app.prefs
    val settings = LocalSettings.current
    val actions = LocalAppActions.current
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val colors = PlTheme.colors
    val clubs = remember { Clubs.current.sortedBy { it.shortName } }
    var notificationsOn by remember { mutableStateOf(notificationsAllowed(context)) }
    var promotedOn by remember { mutableStateOf(promotedAllowed(context)) }
    LifecycleResumeEffect(Unit) {
        notificationsOn = notificationsAllowed(context)
        promotedOn = promotedAllowed(context)
        onPauseOrDispose { }
    }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsOn = granted
        if (!granted) context.startActivity(appNotificationSettings(context))
    }
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + Space.listEnd

    Scaffold(
        containerColor = colors.surface,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text("Alerts") },
                navigationIcon = {
                    IconButton(onClick = nav::back, modifier = Modifier.testTag("back")) { PlIcon(PlIcons.back, "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surface),
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = bottom)) {
            if (!notificationsOn) {
                item {
                    Column(
                        Modifier
                            .padding(horizontal = Space.screen)
                            .clip(RoundedCornerShape(Radii.card))
                            .background(colors.ink)
                            .padding(Space.heroPadding),
                        verticalArrangement = Arrangement.spacedBy(Space.m),
                    ) {
                        Text("Notifications are off", style = PlTheme.typography.titleLarge, color = colors.onInk)
                        Text("Turn them on to get goals, red cards and results for your clubs.", style = PlTheme.typography.bodyMedium, color = colors.onInkVariant)
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= 33) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                else context.startActivity(appNotificationSettings(context))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.volt, contentColor = colors.onVolt),
                            shapes = ButtonDefaults.shapes(),
                        ) { Text("Turn on notifications") }
                    }
                }
            }
            item { SectionHeader("Your clubs", subtitle = "Every match they play gets alerts. Bell any other match.", top = Space.s) }
            item {
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = Space.screen),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = 4,
                ) {
                    clubs.forEach { club ->
                        ClubTile(club, club.id in settings.followed, Modifier.weight(1f)) {
                            actions.toggleFollow(club.id)
                        }
                    }
                }
            }
            item { SectionHeader("What to send") }
            Alert.entries.forEachIndexed { i, a ->
                item(key = a.key) {
                    SwitchRow(a.title, a.subtitle, settings.alert(a), groupShape(i, Alert.entries.size), notificationsOn) { on ->
                        scope.launch {
                            prefs.setAlert(a, on)
                            runCatching { ScheduleWorker.runNow(context) }
                        }
                    }
                }
            }
            item {
                SectionHeader("Live score")
                SwitchRow(
                    "Live Update",
                    if (MatchNotifier.promotionSupported) "Pin the score to your lock screen and status bar while your match is on"
                    else "Keep the score in a pinned notification while your match is on",
                    settings.liveUpdates,
                    RoundedCornerShape(Radii.groupOuter),
                    notificationsOn,
                ) { on -> scope.launch { prefs.setLiveUpdates(on) } }
                if (MatchNotifier.promotionSupported && !promotedOn && notificationsOn) {
                    Row(
                        Modifier.padding(horizontal = Space.screen, vertical = Space.s).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Android has Live Updates turned off for plbox.", style = PlTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                        FilledTonalButton(onClick = { context.startActivity(promotionSettings(context)) }, shapes = ButtonDefaults.shapes()) { Text("Allow") }
                    }
                }
            }
            item {
                Spacer(Modifier.height(Space.xxl))
                FilledTonalButton(
                    onClick = { scope.launch { com.plbox.app.live.TestAlert.send(context, settings) } },
                    enabled = notificationsOn,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Space.screen).height(56.dp),
                ) {
                    PlIcon(PlIcons.notificationsActive, null, size = 20.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Send a test goal", style = PlTheme.typography.labelLarge)
                }
                Text(
                    "Scores come from the Premier League and can lag the TV by up to a minute.",
                    style = PlTheme.typography.bodySmall,
                    color = colors.caption,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.m),
                )
            }
        }
    }
}

/** Placeholder ClubTile (4.1): crest 40 and the short name; followed = field fill with the crest on its plate. */
@Composable
private fun ClubTile(club: Club, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = PlTheme.colors
    val radius by animateDpAsState(if (selected) Radii.tile else Radii.smallTile, PlTheme.motion.fastSpatialSpec(), label = "r")
    val shape = RoundedCornerShape(radius)
    val body: @Composable () -> Unit = {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ClubCrest(club, 40.dp, clickable = false, contentDescription = null)
            AutoName(club.shortName, Modifier.fillMaxWidth(), style = PlTheme.typography.labelMedium, min = 11.sp, textAlign = TextAlign.Center)
        }
    }
    Box(
        modifier
            .height(100.dp)
            .clip(shape)
            .semantics { this.selected = selected; role = Role.Checkbox }
            .clickable(onClickLabel = if (selected) "Unfollow ${club.shortName}" else "Follow ${club.shortName}", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            ClubPanel(club.palette, Modifier.fillMaxSize(), shape = shape, stripes = false) { Box(Modifier.align(Alignment.Center)) { body() } }
            Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp).background(colors.volt, PlTheme.shapes.on),
                contentAlignment = Alignment.Center,
            ) { PlIcon(R.drawable.ic_check, "Following", size = 14.dp, tint = colors.onVolt) }
        } else {
            OnNeutral { Box(Modifier.fillMaxSize().background(colors.card), contentAlignment = Alignment.Center) { body() } }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val colors = PlTheme.colors
    Row(
        Modifier
            .padding(horizontal = Space.screen, vertical = 1.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(colors.card)
            .clickable(enabled = enabled) { onChange(!checked) }
            .heightIn(min = 72.dp)
            .padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = PlTheme.typography.bodyLarge, color = colors.onSurface)
            Text(subtitle, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

private fun notificationsAllowed(context: Context): Boolean {
    val runtime = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    return runtime && context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
}

private fun promotedAllowed(context: Context): Boolean =
    Build.VERSION.SDK_INT < 36 || context.getSystemService(NotificationManager::class.java).canPostPromotedNotifications()

private fun appNotificationSettings(context: Context) = Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
    .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

private fun promotionSettings(context: Context): Intent =
    if (Build.VERSION.SDK_INT >= 36) {
        Intent(AndroidSettings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
            .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    } else {
        appNotificationSettings(context)
    }
