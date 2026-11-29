package io.github.totocastaldi.herdrdesktop

import android.app.ActivityOptions
import android.content.Intent
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.IntSize
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The message shown instead of the interface outside of Desktop Mode (REQ-DM-004). */
@RunWith(AndroidJUnit4::class)
class DesktopModeGateTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun text(id: Int) = rule.activity.getString(id)

    private var desktop by mutableStateOf(false)
    private val instances = mutableListOf<Any>()
    private val sizes = mutableListOf<IntSize>()
    private var clicks = 0

    private fun setGate() = rule.setContent {
        MaterialTheme {
            DesktopModeGate(desktop) {
                val instance = remember { Any() }
                instances += instance
                Box(
                    Modifier.fillMaxSize().testTag(CONTENT).onSizeChanged { sizes += it }.clickable { clicks++ }
                )
            }
        }
    }

    private fun assertMessageOnly() {
        rule.onNodeWithTag(DESKTOP_MODE_MESSAGE_TAG).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.desktop_mode_title)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.desktop_mode_message)).assertIsDisplayed()
        rule.onNodeWithTag(CONTENT).assertDoesNotExist()
    }

    @Test
    fun outsideDesktopModeOnlyTheMessageIsShownAndTheContentIsNotStarted() {
        setGate()
        assertMessageOnly()
        assertEquals(0, instances.size)
    }

    @Test
    fun inDesktopModeThereIsNoMessage() {
        desktop = true
        setGate()
        rule.onNodeWithTag(CONTENT).assertIsDisplayed()
        rule.onNodeWithTag(DESKTOP_MODE_MESSAGE_TAG).assertDoesNotExist()
    }

    @Test
    fun leavingDesktopModeHidesTheContentAndComingBackRestoresItAsItWas() {
        desktop = true
        setGate()
        rule.onNodeWithTag(CONTENT).performClick()
        assertEquals(1, clicks)
        val first = instances.first()
        val size = sizes.last()

        desktop = false
        rule.waitForIdle()
        assertMessageOnly()
        // The message takes every pointer event: there is no way to go on.
        rule.onRoot().performClick()
        assertEquals(1, clicks)

        desktop = true
        rule.waitForIdle()
        rule.onNodeWithTag(CONTENT).assertIsDisplayed()
        rule.onNodeWithTag(DESKTOP_MODE_MESSAGE_TAG).assertDoesNotExist()
        // Same composition, same size: nothing was recreated nor resized.
        instances.forEach { assertSame(first, it) }
        sizes.forEach { assertEquals(size, it) }
    }

    private companion object {
        const val CONTENT = "gate_content"
    }
}

/** A real window on the built-in display, with the real criterion: it shows only the message. */
@RunWith(AndroidJUnit4::class)
class DesktopModeWindowTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    @Test
    fun aWindowOnThePhoneScreenShowsOnlyTheMessage() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val previous = DesktopMode.testOverride
        DesktopMode.testOverride = null
        try {
            ActivityScenario.launch<MainActivity>(
                Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle()
            ).use {
                rule.onNodeWithTag(DESKTOP_MODE_MESSAGE_TAG).assertIsDisplayed()
                rule.onNodeWithText(app.getString(R.string.machines_title)).assertDoesNotExist()
            }
        } finally {
            DesktopMode.testOverride = previous
        }
    }
}
