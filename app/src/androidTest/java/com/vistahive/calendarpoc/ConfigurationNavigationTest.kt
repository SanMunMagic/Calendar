package com.vistahive.calendarpoc

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs on the phone (connectedAndroidTest). The fingerprint prompt is replaced by an
 * always-approve stand-in for these tests only; the installed app always uses the real one.
 */
@RunWith(AndroidJUnit4::class)
class ConfigurationNavigationTest {
    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        *buildList {
            add(Manifest.permission.READ_CALENDAR)
            add(Manifest.permission.WRITE_CALENDAR)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray()
    )

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        AuthGate.authenticator = Authenticator { _, onSuccess, _ -> onSuccess() }
    }

    @After
    fun tearDown() {
        context.stopService(Intent(context, CalendarMonitorService::class.java))
        waitUntil("service to stop") { !CalendarMonitorService.isRunning }
        AuthGate.authenticator = BiometricAuthenticator
    }

    @Test
    fun returningToReminderScreenKeepsMonitoring() {
        ActivityScenario.launch(ReminderActivity::class.java).use {
            val session = openConfigurationAndStartMonitoring()

            pressBack()
            onView(withContentDescription(ReminderActivity.SETTINGS_DESCRIPTION)).check(matches(isDisplayed()))

            assertTrue(CalendarMonitorService.isRunning)
            assertTrue(AppStateStore.isActive(context))
            assertEquals(session, CalendarMonitorService.monitoringSessionId)
        }
    }

    @Test
    fun reopeningConfigurationDoesNotRestartMonitoring() {
        ActivityScenario.launch(ReminderActivity::class.java).use {
            val session = openConfigurationAndStartMonitoring()

            repeat(2) {
                onView(withText(ConfigurationActivity.BACK_LABEL)).perform(click())
                onView(withContentDescription(ReminderActivity.SETTINGS_DESCRIPTION)).perform(click())
                onView(withText(ConfigurationActivity.ACTIVE_STATUS)).check(matches(isDisplayed()))
            }

            assertTrue(CalendarMonitorService.isRunning)
            assertEquals(session, CalendarMonitorService.monitoringSessionId)
        }
    }

    private fun openConfigurationAndStartMonitoring(): Int {
        onView(withContentDescription(ReminderActivity.SETTINGS_DESCRIPTION)).perform(click())
        onView(withText(ConfigurationActivity.START_LABEL)).perform(scrollTo(), click())
        waitUntil("monitoring to start") { CalendarMonitorService.isRunning && AppStateStore.isActive(context) }
        return CalendarMonitorService.monitoringSessionId
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!condition()) {
            check(System.currentTimeMillis() < deadline) { "Timed out waiting for $what" }
            Thread.sleep(100)
        }
    }
}
