package com.example.matchdelay

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the real activity and verifies that its master switch persists its setting. */
@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun mainScreenLoadsAndMasterSwitchPersists() {
        compose.onNodeWithText("MATCH DELAY").assertIsDisplayed()
        compose.onNodeWithText("DOMYŚLNE OPÓŹNIENIE").assertIsDisplayed()
        compose.onNodeWithTag("delay_enabled_switch").performScrollTo().assertIsDisplayed()

        val prefs = compose.activity.getSharedPreferences(MainActivity.PREFS, 0)
        // Verify the switch reflects the stored value, then that tapping persists its inverse.
        val initiallyEnabled = prefs.getBoolean("delay_enabled", true)
        val toggle = compose.onNodeWithTag("delay_enabled_switch")
        if (initiallyEnabled) toggle.assertIsOn() else toggle.assertIsOff()
        toggle.performClick()
        compose.waitForIdle()
        assertFalse(prefs.getBoolean("delay_enabled", true) == initiallyEnabled)

        toggle.performClick()
        compose.waitForIdle()
        assertTrue(prefs.getBoolean("delay_enabled", true) == initiallyEnabled)
    }
}
