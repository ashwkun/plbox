package com.plbox.app

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.plbox.app.ui.nav.AppShell
import com.plbox.app.ui.nav.DeepLink
import com.plbox.app.ui.theme.PlTheme
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

/**
 * The single activity. `plbox://` links (notifications, adb, the emulator script) are parsed with
 * [DeepLink.parse]: navigation targets go to the shell, `plbox://debug/…` hooks run here (debug builds only).
 * The first link becomes the shell's start (synthetic stack [Today, X]); later ones arrive through [links].
 */
class MainActivity : ComponentActivity() {

    private val links = MutableSharedFlow<DeepLink>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val start = if (savedInstanceState == null) route(intent) else null
        setContent {
            // Light, Dark or System from Settings (Alerts screen); the system setting until the store answers.
            val settings by app.prefs.settings.collectAsStateWithLifecycle(initialValue = null)
            val system = isSystemInDarkTheme()
            PlTheme(dark = settings?.theme?.dark(system) ?: system) {
                AppShell(start = start, links = links, onExit = ::finish)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        route(intent)?.let { links.tryEmit(it) }
    }

    /**
     * Parses [intent]'s link; runs debug hooks here and returns navigation targets for the shell. Debug hooks and
     * the component gallery (`plbox://gallery`) exist in debug builds only.
     */
    private fun route(intent: Intent?): DeepLink? {
        val link = DeepLink.parse(intent?.dataString) ?: return null
        val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (link == DeepLink.OpenGallery) return link.takeIf { debuggable }
        if (link !is DeepLink.Debug) return link
        if (!debuggable) return null
        when (link.action) {
            "follow" -> link.arg?.let { id -> lifecycleScope.launch { app.prefs.follow(id) } }
            "testgoal" -> lifecycleScope.launch { com.plbox.app.live.TestAlert.send(this@MainActivity, app.prefs.current(), hold = 60_000) }
            // plbox://debug/replay/<scene> plays a recorded match state; /replay/off goes live again.
            "replay" -> app.replay(link.arg?.takeUnless { it == "off" })
            // plbox://debug/live-sample posts a sample Live Update (Man Utd 3–1 Coventry) to check the chip.
            "live-sample" -> lifecycleScope.launch {
                val n = com.plbox.app.live.MatchNotifier(this@MainActivity)
                val model = com.plbox.app.live.LiveUpdateModel(
                    matchId = "2645331", phase = com.plbox.app.live.LivePhase.Live, title = "Man Utd 3–1 Coventry",
                    text = "88' · Matheus Cunha 10' · Bruno Fernandes 30' · Rudoni 53'", chip = "MUN\u20093–1",
                    scoreChip = com.plbox.app.live.ScoreChip("MUN", "COV", "3–1"), countdownTo = null,
                    segments = listOf(45, 45), progress = 88, points = emptyList(), tracker = true,
                    homeClub = "1", awayClub = "9", subText = "Matchweek 14", muted = true,
                )
                n.postLive(1, n.live(model, promote = true))
            }
        }
        return null
    }
}
