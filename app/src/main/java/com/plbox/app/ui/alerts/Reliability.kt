package com.plbox.app.ui.alerts

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.plbox.app.R
import com.plbox.app.ui.components.PlIcon
import com.plbox.app.ui.theme.PlTheme
import com.plbox.app.ui.theme.Space
import com.plbox.app.ui.theme.groupShape

/**
 * What decides whether alerts arrive with the app closed. Nothing here makes the app do
 * more work: these switches only stop the phone from cancelling the alarms and the match watcher it already uses.
 */
internal object Reliability {
    /** Xiaomi, Redmi and POCO phones run HyperOS / MIUI, which stops background apps unless Autostart is on. */
    val xiaomi: Boolean = listOf(Build.MANUFACTURER, Build.BRAND).any { b ->
        b.equals("Xiaomi", true) || b.equals("Redmi", true) || b.equals("POCO", true)
    }

    fun notifications(context: Context): Boolean {
        val runtime = Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        return runtime && context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    }

    fun exactAlarms(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun unrestricted(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    private fun pkg(context: Context) = Uri.parse("package:${context.packageName}")

    fun exactAlarmsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= 31) Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg(context))
        else appDetails(context)

    /**
     * Battery: on Xiaomi its own per-app "Battery saver" page (No restrictions), else Android's
     * "Allow to run in background?" dialog.
     */
    fun batteryIntent(context: Context): Intent {
        if (xiaomi) {
            val miui = Intent().setComponent(ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"))
                .putExtra("package_name", context.packageName)
                .putExtra("package_label", "ninety")
            if (resolves(context, miui)) return miui
        }
        @Suppress("BatteryLife")
        return Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg(context))
    }

    /** Xiaomi's Autostart list (the app's own page where the security centre offers one). */
    fun autostartIntent(context: Context): Intent {
        val candidates = listOf(
            Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
            Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.appmanager.ApplicationsDetailsActivity"))
                .putExtra("package_name", context.packageName),
        )
        return candidates.firstOrNull { resolves(context, it) } ?: appDetails(context)
    }

    fun appDetails(context: Context): Intent = Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg(context))

    private fun resolves(context: Context, intent: Intent) = intent.resolveActivity(context.packageManager) != null

    /** Autostart can't be read back, so the reader confirms it here once they've switched it on. */
    private fun sp(context: Context) = context.getSharedPreferences("reliability", Context.MODE_PRIVATE)
    fun autostartConfirmed(context: Context) = sp(context).getBoolean("autostart", false)
    fun confirmAutostart(context: Context, on: Boolean) = sp(context).edit().putBoolean("autostart", on).apply()
}

/** One requirement on the card. */
internal data class Check(
    val key: String,
    val title: String,
    /** Why it matters, in a few words; shown only while it needs doing. */
    val why: String,
    val ok: Boolean,
    val fixLabel: String,
    val onFix: () -> Unit,
)

/**
 * "Will alerts arrive?": the requirements as one connected block — a status icon (a volt
 * check when done, a warning otherwise), the name, why it matters while it needs doing, and its Fix button. The
 * header says "All set" or how many are left. On a phone that needs nothing, the block is the one "All set" row.
 */
@Composable
internal fun ReliabilityCard(checks: List<Check>, modifier: Modifier = Modifier) {
    val colors = PlTheme.colors
    val left = checks.count { !it.ok }
    Column(modifier.padding(horizontal = Space.screen).fillMaxWidth().testTag("reliability"), verticalArrangement = Arrangement.spacedBy(Space.groupGap)) {
        val rows = if (left == 0) emptyList() else checks
        val n = rows.size + 1
        Row(
            Modifier.fillMaxWidth().clip(groupShape(0, n)).background(if (left == 0) colors.card else colors.ink).padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusIcon(left == 0)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Will alerts arrive?", style = PlTheme.typography.labelMedium,
                    color = if (left == 0) colors.onSurfaceVariant else colors.onInkVariant,
                )
                Text(
                    when (left) {
                        0 -> "All set, even with the app closed"
                        1 -> "1 thing to fix"
                        else -> "$left things to fix"
                    },
                    style = PlTheme.typography.titleMedium, color = if (left == 0) colors.onSurface else colors.onInk,
                )
            }
        }
        rows.forEachIndexed { i, c ->
            Row(
                Modifier.fillMaxWidth().clip(groupShape(i + 1, n)).background(colors.card).heightIn(min = 64.dp)
                    .padding(start = 18.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)
                    .testTag("check-${c.key}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusIcon(c.ok)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(c.title, style = PlTheme.typography.titleSmall, color = colors.onSurface)
                    if (!c.ok) Text(c.why, style = PlTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                if (!c.ok) {
                    TextButton(onClick = c.onFix, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(c.fixLabel, style = PlTheme.typography.labelLarge, color = colors.primary)
                    }
                } else {
                    Spacer(Modifier.width(12.dp))
                }
            }
        }
    }
}

@Composable
private fun StatusIcon(ok: Boolean) {
    val colors = PlTheme.colors
    Box(
        Modifier.size(28.dp).clip(CircleShape).background(if (ok) colors.volt else colors.liveContainer),
        contentAlignment = Alignment.Center,
    ) {
        PlIcon(if (ok) R.drawable.ic_check else R.drawable.ic_error, null, size = 18.dp, tint = if (ok) colors.onVolt else colors.onLiveContainer)
    }
}
