package com.plbox.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The one bell rule (Settings.watches) and Prefs.setMatchAlerts, which every bell writes through. */
@RunWith(RobolectricTestRunner::class)
class SettingsTest {
    private val prefs = Prefs(ApplicationProvider.getApplicationContext<Context>())

    @Test fun `followed clubs' matches alert unless muted, others only when belled`() {
        val s = Settings(followed = setOf("6"), belled = setOf("m2"), muted = setOf("m3"))
        assertTrue(s.watches("m1", "6", "54"))   // via Spurs
        assertTrue(s.watches("m1", "54", "6"))   // away too
        assertFalse(s.watches("m3", "6", "54"))  // muted
        assertTrue(s.watches("m2", "1", "3"))    // belled on its own
        assertFalse(s.watches("m4", "1", "3"))   // neither
        assertFalse(Settings(belled = setOf("m5"), muted = setOf("m5")).watches("m5", "1", "3"))
    }

    @Test fun `main club is the one picked, else the club followed first`() {
        assertNull(Settings().main)
        // Following order decides, never the id: City (43) followed before Spurs (6) stays main.
        assertEquals("43", Settings(followed = setOf("43", "6"), followOrder = listOf("43", "6")).main)
        // Follows made before the order was kept fall back to the lowest id.
        assertEquals("6", Settings(followed = setOf("54", "6", "14")).main)
        assertEquals("54", Settings(followed = setOf("54", "6"), mainClub = "54").main)
        // A main club no longer followed is ignored.
        assertEquals("6", Settings(followed = setOf("6"), mainClub = "54").main)
    }

    @Test fun `setMatchAlerts mutes and unmutes a followed club's match`() = runBlocking {
        prefs.follow("6")
        prefs.setMatchAlerts("m1", "6", "54", on = false)
        prefs.current().let {
            assertTrue("m1" in it.muted)
            assertTrue("m1" !in it.belled)
            assertFalse(it.watches("m1", "6", "54"))
        }
        prefs.setMatchAlerts("m1", "6", "54", on = true)
        prefs.current().let {
            assertTrue("m1" !in it.muted && "m2" !in it.muted)
            assertTrue("m1" !in it.belled && "m2" !in it.belled)
            assertTrue(it.watches("m1", "6", "54"))
        }
    }

    @Test fun `setMatchAlerts bells and unbells any other match`() = runBlocking {
        prefs.setMatchAlerts("m2", "1", "3", on = true)
        prefs.current().let {
            assertTrue("m2" in it.belled)
            assertTrue("m1" !in it.muted && "m2" !in it.muted)
            assertTrue(it.watches("m2", "1", "3"))
        }
        prefs.setMatchAlerts("m2", "1", "3", on = false)
        prefs.current().let {
            assertTrue("m1" !in it.belled && "m2" !in it.belled)
            assertTrue("m1" !in it.muted && "m2" !in it.muted)
            assertFalse(it.watches("m2", "1", "3"))
        }
    }

    @Test fun `picking a main club follows it`() = runBlocking {
        prefs.setMainClub("14")
        val s = prefs.current()
        assertTrue("14" in s.followed)
        assertEquals("14", s.main)
        prefs.setTheme(ThemePref.Dark)
        assertEquals(ThemePref.Dark, prefs.current().theme)
        assertTrue(prefs.current().theme.dark(system = false))
    }
}
