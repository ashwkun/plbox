package com.plbox.app

import android.Manifest
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.plbox.app.data.Settings
import com.plbox.app.live.ScheduleWorker
import com.plbox.app.ui.alerts.AlertsScreen
import com.plbox.app.ui.fixtures.FixturesScreen
import com.plbox.app.ui.fixtures.FixturesViewModel
import com.plbox.app.ui.match.MatchScreen
import com.plbox.app.ui.match.MatchViewModel
import com.plbox.app.ui.table.TableScreen
import com.plbox.app.ui.table.TableViewModel
import com.plbox.app.ui.theme.Pl
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.today.TodayScreen
import com.plbox.app.ui.today.TodayViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.reflect.KClass

@Serializable object TodayRoute
@Serializable object FixturesRoute
@Serializable object TableRoute
@Serializable object AlertsRoute
@Serializable data class MatchRoute(val id: String)

private data class Tab(val route: Any, val type: KClass<*>, val label: String, val on: ImageVector, val off: ImageVector)

private val tabs = listOf(
    Tab(TodayRoute, TodayRoute::class, "Today", Icons.Rounded.Home, Icons.Outlined.Home),
    Tab(FixturesRoute, FixturesRoute::class, "Fixtures", Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth),
    Tab(TableRoute, TableRoute::class, "Table", Icons.Rounded.Leaderboard, Icons.Outlined.Leaderboard),
    Tab(AlertsRoute, AlertsRoute::class, "Alerts", Icons.Rounded.Notifications, Icons.Outlined.NotificationsNone),
)

class MainActivity : ComponentActivity() {

    /** A plbox:// link (from a notification, or adb in CI) waiting for the nav graph. */
    private val pendingLink = MutableStateFlow<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handle(intent)
        setContent {
            PlTheme {
                val settings by app.prefs.settings.collectAsStateWithLifecycle(initialValue = Settings())
                App(settings, pendingLink)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "plbox") pendingLink.value = data
    }
}

@Composable
private fun App(settings: Settings, pendingLink: MutableStateFlow<Uri?>) {
    val context = LocalContext.current
    val app = context.app
    val nav = rememberNavController()
    val scope = rememberCoroutineScope()
    val pending by pendingLink.collectAsStateWithLifecycle()
    LaunchedEffect(pending) {
        val link = pending ?: return@LaunchedEffect
        pendingLink.value = null
        val arg = link.lastPathSegment.orEmpty()
        when (link.host) {
            "match" -> nav.navigate(MatchRoute(arg)) { launchSingleTop = true }
            "tab" -> tabs.firstOrNull { it.label.equals(arg, ignoreCase = true) }?.let { nav.switchTab(it.route) }
            // Debug-only hooks so CI can set the app up on an emulator.
            "debug" -> if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
                when (link.pathSegments.firstOrNull()) {
                    "follow" -> app.prefs.follow(arg)
                    "testgoal" -> scope.launch { com.plbox.app.live.TestAlert.send(context, app.prefs.current(), hold = 60_000) }
                    // plbox://debug/replay/<scene> plays a recorded match state; /replay/off goes live again.
                    "replay" -> app.replay(arg.takeUnless { it == "off" })
                }
            }
        }
    }
    LifecycleResumeEffect(Unit) {
        // Re-plan alarms whenever the app comes to the front (cheap, and catches
        // matches that started while alarms were unavailable).
        ScheduleWorker.runNow(context)
        onPauseOrDispose { }
    }

    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun ensureNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    val onBell: (String) -> Unit = { id ->
        ensureNotifications()
        scope.launch {
            app.prefs.toggleBell(id)
            ScheduleWorker.runNow(context)
        }
    }
    val onMatch: (String) -> Unit = { id -> nav.navigate(MatchRoute(id)) }

    val entry by nav.currentBackStackEntryAsState()
    val destination = entry?.destination
    val showBar = destination == null || tabs.any { destination.hasRoute(it.type) }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = MaterialTheme.colorScheme.surface,
        bottomBar = {
            if (showBar) {
                ShortNavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    tabs.forEach { tab ->
                        val selected = destination?.hasRoute(tab.type) == true
                        ShortNavigationBarItem(
                            selected = selected,
                            onClick = { nav.switchTab(tab.route) },
                            icon = { Icon(if (selected) tab.on else tab.off, null) },
                            label = { Text(tab.label) },
                            colors = ShortNavigationBarItemDefaults.colors(
                                selectedIndicatorColor = Pl.colors.volt,
                                selectedIconColor = Pl.colors.onVolt,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = TodayRoute, modifier = Modifier.padding(padding)) {
            composable<TodayRoute> {
                val vm = viewModel { TodayViewModel(app) }
                LifecycleResumeEffect(vm) {
                    vm.resume()
                    onPauseOrDispose { vm.pause() }
                }
                Box(Modifier.statusBarsPadding()) {
                    TodayScreen(
                        vm, settings, onMatch = onMatch, onBell = onBell,
                        onFixtures = { nav.switchTab(FixturesRoute) },
                        onTable = { nav.switchTab(TableRoute) },
                        header = {
                            Column {
                                Header(onAlerts = { nav.switchTab(AlertsRoute) })
                                if (settings.followed.isEmpty()) PickClubCard { nav.switchTab(AlertsRoute) }
                            }
                        },
                    )
                }
            }
            composable<FixturesRoute> {
                val vm = viewModel { FixturesViewModel(app) }
                Box(Modifier.statusBarsPadding()) { FixturesScreen(vm, settings, onMatch, onBell) }
            }
            composable<TableRoute> {
                val vm = viewModel { TableViewModel(app) }
                Box(Modifier.statusBarsPadding()) { TableScreen(vm, settings) }
            }
            composable<AlertsRoute> {
                Box(Modifier.statusBarsPadding()) { AlertsScreen(settings) }
            }
            composable<MatchRoute> { e ->
                val id = e.toRoute<MatchRoute>().id
                val vm = viewModel(key = id) { MatchViewModel(app, id) }
                MatchScreen(vm, settings, onBack = { if (!nav.popBackStack()) nav.navigate(TodayRoute) }, onBell = onBell)
            }
        }
    }
}

private fun NavHostController.switchTab(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun Header(onAlerts: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp)) {
            Box(Modifier.fillMaxSize().clip(MaterialShapes.Sunny.toShape()).background(Pl.colors.volt))
            Box(Modifier.fillMaxSize().padding(11.dp).clip(RoundedCornerShape(4.dp)).background(Pl.colors.ink))
        }
        Spacer(Modifier.width(10.dp))
        Text("plbox", style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp), modifier = Modifier.weight(1f))
        Surface(onClick = onAlerts, shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.size(48.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.NotificationsNone, "Alerts", Modifier.size(22.dp)) }
        }
    }
}

@Composable
private fun PickClubCard(onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 16.dp),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Who do you support?", style = MaterialTheme.typography.titleLarge)
            Text("Pick your club and plbox will alert you to every goal, red card and result.", style = MaterialTheme.typography.bodyMedium)
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(containerColor = Pl.colors.volt, contentColor = Pl.colors.onVolt),
                shapes = ButtonDefaults.shapes(),
            ) { Text("Pick your club") }
        }
    }
}
