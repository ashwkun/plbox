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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.plbox.app.app
import com.plbox.app.data.Alert
import com.plbox.app.data.Settings
import com.plbox.app.data.model.Club
import com.plbox.app.data.model.EventKind
import com.plbox.app.data.model.Match
import com.plbox.app.data.model.MatchEvent
import com.plbox.app.data.model.MatchState
import com.plbox.app.data.model.Side
import com.plbox.app.live.MatchNotifier
import com.plbox.app.live.ScheduleWorker
import com.plbox.app.ui.components.ClubCrest
import com.plbox.app.ui.components.groupShape
import com.plbox.app.ui.theme.Pl
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlertsScreen(settings: Settings) {
    val context = LocalContext.current
    val prefs = context.app.prefs
    val scope = rememberCoroutineScope()
    var clubs by remember { mutableStateOf<List<Club>>(emptyList()) }
    LaunchedEffect(Unit) {
        clubs = runCatching { context.app.repository.standings() }.getOrDefault(emptyList())
            .map { it.club }.sortedBy { it.shortName }
    }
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

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp)) {
        item {
            Column(Modifier.padding(start = 8.dp, top = 24.dp, bottom = 16.dp)) {
                Text("Matches you follow buzz your phone", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Alerts", style = MaterialTheme.typography.displayMedium)
            }
        }
        if (!notificationsOn) {
            item {
                Surface(shape = RoundedCornerShape(28.dp), color = Pl.colors.ink, contentColor = Pl.colors.onInk, modifier = Modifier.padding(bottom = 16.dp)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Notifications are off", style = MaterialTheme.typography.titleLarge)
                        Text("Turn them on to get goals, red cards and results for your clubs.", style = MaterialTheme.typography.bodyMedium)
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= 33) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                else context.startActivity(appNotificationSettings(context))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Pl.colors.volt, contentColor = Pl.colors.onVolt),
                            shapes = ButtonDefaults.shapes(),
                        ) { Text("Turn on notifications") }
                    }
                }
            }
        }
        item {
            Text("Your clubs", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 8.dp, top = 4.dp))
            Text(
                "Every match they play gets alerts. Bell any other match from Today or Fixtures.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, top = 2.dp, bottom = 12.dp),
            )
        }
        item {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                maxItemsInEachRow = 4,
            ) {
                clubs.forEach { club ->
                    ClubTile(club, club.id in settings.followed, Modifier.weight(1f)) {
                        scope.launch {
                            prefs.toggleFollow(club.id)
                            ScheduleWorker.runNow(context)
                        }
                        if (!notificationsOn && Build.VERSION.SDK_INT >= 33) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
        }
        item {
            Text("What to send", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 8.dp, top = 28.dp, bottom = 12.dp))
        }
        val alerts = Alert.entries
        alerts.forEachIndexed { i, a ->
            item(key = a.key) {
                SwitchRow(
                    title = a.title, subtitle = a.subtitle, checked = settings.alert(a),
                    shape = groupShape(i, alerts.size), enabled = notificationsOn,
                ) { on ->
                    scope.launch {
                        prefs.setAlert(a, on)
                        ScheduleWorker.runNow(context)
                    }
                }
            }
        }
        item {
            Text("Live score", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 8.dp, top = 28.dp, bottom = 12.dp))
            SwitchRow(
                title = "Live Update",
                subtitle = if (MatchNotifier.promotionSupported) {
                    "Pin the score to your lock screen and status bar while your match is on"
                } else {
                    "Keep the score in a pinned notification while your match is on"
                },
                checked = settings.liveUpdates,
                shape = if (MatchNotifier.promotionSupported && !promotedOn) groupShape(0, 2) else RoundedCornerShape(24.dp),
                enabled = notificationsOn,
            ) { on -> scope.launch { prefs.setLiveUpdates(on) } }
            if (MatchNotifier.promotionSupported && !promotedOn && notificationsOn) {
                Surface(shape = groupShape(1, 2), color = Pl.colors.card, modifier = Modifier.padding(top = 2.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Android has Live Updates turned off for plbox.", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                        )
                        FilledTonalButton(onClick = { context.startActivity(promotionSettings(context)) }, shapes = ButtonDefaults.shapes()) { Text("Allow") }
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(24.dp))
            FilledTonalButton(
                onClick = { scope.launch { sendTest(context, settings) } },
                enabled = notificationsOn && clubs.size >= 2,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Icon(Icons.Rounded.NotificationsActive, null, Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text("Send a test goal", style = MaterialTheme.typography.labelLarge)
            }
            Text(
                "Scores come from ESPN and can lag the TV by up to a minute.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun ClubTile(club: Club, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else Pl.colors.card, MaterialTheme.motionScheme.fastEffectsSpec(), label = "bg")
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val radius by animateDpAsState(if (selected) 32.dp else 20.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "r")
    Surface(
        onClick = onClick, shape = RoundedCornerShape(radius), color = bg, contentColor = fg,
        modifier = modifier.semantics { this.selected = selected; role = Role.Checkbox },
    ) {
        Box {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ClubCrest(club, 44.dp, showCode = false)
                Text(club.shortName, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (selected) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(8.dp).size(22.dp).clip(MaterialShapes.Sunny.toShape()).background(Pl.colors.volt),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Check, "Following", Modifier.size(14.dp), tint = Pl.colors.onVolt) }
            }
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
    Surface(
        onClick = { onChange(!checked) }, enabled = enabled, shape = shape, color = Pl.colors.card,
        modifier = Modifier.padding(vertical = 1.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = checked, onCheckedChange = onChange, enabled = enabled,
                thumbContent = if (checked) { { Icon(Icons.Rounded.Check, null, Modifier.size(SwitchDefaults.IconSize)) } } else null,
            )
        }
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

/** A pretend goal between two real clubs, plus the pinned live score for 20 seconds. */
private suspend fun sendTest(context: Context, settings: Settings) {
    val clubs = com.plbox.app.model.Clubs.current
    val followed = settings.followed.map { com.plbox.app.model.Clubs.fromEspn[it] ?: it }
    val home = clubs.firstOrNull { it.id in followed } ?: clubs[0]
    val away = clubs.first { it.id != home.id }
    val scorer = com.plbox.app.model.PersonName("Test", "Player", "Test Player")
    val goal = com.plbox.app.model.MatchEvent(
        "test:g2", com.plbox.app.model.EventKind.Goal, com.plbox.app.model.Half.Second, 83, home.id, "0", "1",
        player = scorer, other = com.plbox.app.model.PersonName("Another", "Player", "Another Player"),
    )
    val events = listOf(
        com.plbox.app.model.MatchEvent("test:a1", com.plbox.app.model.EventKind.Goal, com.plbox.app.model.Half.First, 34, away.id, "2", null),
        goal.copy(key = "test:g1", minute = 61),
        goal,
    )
    val match = com.plbox.app.model.Match(
        id = "test", matchweek = 0, kickoff = Instant.now().minusSeconds(98 * 60L), tbc = false,
        state = com.plbox.app.model.MatchState.Live, clockMinutes = 83,
        home = com.plbox.app.model.Side(home, 2, 0, 0), away = com.plbox.app.model.Side(away, 1, 1, 0),
        venue = null, attendance = null, half = com.plbox.app.model.Half.Second,
    )
    val notifier = MatchNotifier(context)
    notifier.goal(match, goal, events)
    notifier.postLive(notifier.live(match, events, emptyList(), settings.liveUpdates, muted = true))
    try {
        delay(20_000)
    } finally {
        notifier.cancelLive()
    }
}
