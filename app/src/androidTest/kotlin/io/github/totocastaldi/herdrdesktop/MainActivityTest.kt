package io.github.totocastaldi.herdrdesktop

import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.totocastaldi.herdrdesktop.coreclient.keys.SshKeyStore
import io.github.totocastaldi.herdrdesktop.coreclient.machine.LocalMachine
import io.github.totocastaldi.herdrdesktop.machines.MachinePrefs
import io.github.totocastaldi.herdrdesktop.machines.USE_THIS_DEVICE_TAG
import io.github.totocastaldi.herdrdesktop.machines.machineDotTag
import io.github.totocastaldi.herdrdesktop.machines.machineRowTag
import io.github.totocastaldi.herdrdesktop.machines.machineStatusTag
import io.github.totocastaldi.herdrdesktop.panel.PanelTags
import io.github.totocastaldi.herdrdesktop.settings.CONFIRM_CLOSE_TAG
import io.github.totocastaldi.herdrdesktop.settings.GeneralPrefs
import io.github.totocastaldi.herdrdesktop.settings.SettingsSection
import io.github.totocastaldi.herdrdesktop.settings.SettingsTags
import io.github.totocastaldi.herdrdesktop.workspace.NO_SPACE_MESSAGE_TAG
import io.github.totocastaldi.herdrdesktop.workspace.StatusBarTags
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun text(id: Int) = composeRule.activity.getString(id)

    private val container get() = (composeRule.activity.application as HerdrApp).container

    /** Runs [block] with "Use this device" set to [enabled], then gives the device back its own setting. */
    private fun withThisDevice(enabled: Boolean, block: () -> Unit) {
        val before = container.machines.localEnabled.value
        composeRule.runOnUiThread { container.setUseThisDevice(enabled) }
        composeRule.waitForIdle()
        try {
            block()
        } finally {
            composeRule.runOnUiThread { container.setUseThisDevice(before) }
        }
    }

    private val localRow get() = hasText(text(R.string.local_machine_name)) and
        hasAnyAncestor(hasTestTag(machineRowTag(LocalMachine.ID)))

    /** The General section's option (US-031): off by default here, saved at once and put back afterwards. */
    @Test
    fun theCloseConfirmationOptionIsInGeneralAndIsRemembered() {
        val before = container.closeConfirmation.enabled.value
        composeRule.runOnUiThread { container.closeConfirmation.set(false) }
        try {
            composeRule.onNodeWithTag(PanelTags.SETTINGS).performClick()
            composeRule.onNodeWithTag(SettingsSection.GENERAL.tag).performClick()
            composeRule.onNodeWithTag(SettingsSection.GENERAL.tag).assertIsSelected()
            composeRule.onNodeWithText(text(R.string.confirm_close)).assertIsDisplayed()
            composeRule.onNodeWithTag(CONFIRM_CLOSE_TAG).assertIsOff()

            composeRule.onNodeWithTag(CONFIRM_CLOSE_TAG).performClick()
            composeRule.onNodeWithTag(CONFIRM_CLOSE_TAG).assertIsOn()
            assertTrue(container.closeConfirmation.enabled.value)
            assertTrue(GeneralPrefs(composeRule.activity).load())

            composeRule.onNodeWithTag(CONFIRM_CLOSE_TAG).performClick()
            composeRule.onNodeWithTag(CONFIRM_CLOSE_TAG).assertIsOff()
            assertFalse(container.closeConfirmation.enabled.value)
            assertFalse(GeneralPrefs(composeRule.activity).load())
        } finally {
            composeRule.runOnUiThread { container.closeConfirmation.set(before) }
        }
    }

    @Test
    fun withoutThisDeviceTheMessageIsShownToo() = withThisDevice(false) {
        composeRule.onNodeWithTag(NO_SPACE_MESSAGE_TAG).assertIsDisplayed()
        composeRule.onNodeWithTag(StatusBarTags.BAR).assertIsDisplayed()
        composeRule.onNodeWithTag(StatusBarTags.BRANCH).assertDoesNotExist()
        composeRule.onNodeWithTag(PanelTags.SETTINGS).assertIsDisplayed()
    }

    @Test
    fun useThisDeviceShowsAndHidesTheLocalMachineAndIsRemembered() = withThisDevice(false) {
        composeRule.openMachinesSettings()
        composeRule.onNodeWithTag(USE_THIS_DEVICE_TAG).assertIsOff()
        composeRule.onNode(localRow).assertDoesNotExist()

        composeRule.onNodeWithTag(USE_THIS_DEVICE_TAG).performClick()
        composeRule.onNodeWithTag(USE_THIS_DEVICE_TAG).assertIsOn()
        composeRule.onNode(localRow).assertIsDisplayed()
        assertTrue(MachinePrefs(composeRule.activity).load())

        composeRule.onNodeWithTag(USE_THIS_DEVICE_TAG).performClick()
        composeRule.onNodeWithTag(USE_THIS_DEVICE_TAG).assertIsOff()
        composeRule.onNode(localRow).assertDoesNotExist()
        assertFalse(MachinePrefs(composeRule.activity).load())
        // Hidden everywhere: not in the side panel either, and not connected.
        composeRule.onNodeWithText(text(R.string.local_machine_name)).assertDoesNotExist()
        assertFalse(LocalMachine.ID in container.connections.sessions.value)
    }

    @Test
    fun withoutASpaceShowsTheMessageWithPanelAndStatusBar() {
        composeRule.onNodeWithTag(NO_SPACE_MESSAGE_TAG).assertIsDisplayed()
        composeRule.onNodeWithTag(NO_SPACE_MESSAGE_TAG).assertTextEquals("No space open. Make one (Ctrl+Shift+N).")
        composeRule.onNodeWithTag(PanelTags.SETTINGS).assertIsDisplayed()
        composeRule.onNodeWithTag(StatusBarTags.BAR).assertIsDisplayed()
        composeRule.onNodeWithTag(StatusBarTags.AGENTS).assertIsDisplayed()
        composeRule.onNodeWithTag(StatusBarTags.BRANCH).assertDoesNotExist()
        // The Shortcuts button at the right of the bar opens the shortcuts help (US-033).
        composeRule.onNodeWithTag(StatusBarTags.SHORTCUTS).performClick()
        composeRule.onNodeWithTag("shortcut-help").assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.close)).performClick()
        composeRule.onNodeWithTag("shortcut-help").assertDoesNotExist()
        // The machines' configuration is no longer in its place: it is in Settings.
        composeRule.onNodeWithText(text(R.string.machines_title)).assertDoesNotExist()
        composeRule.openMachinesSettings()
        composeRule.onNodeWithText(text(R.string.key_title)).assertIsDisplayed()
    }

    @Test
    fun localMachineIsListedWithItsFixedEndpointAndCannotBeEdited() = withThisDevice(true) {
        composeRule.openMachinesSettings()
        // The side panel lists the machine too: the card of the machines' configuration is the one checked.
        composeRule.onNode(localRow).assertIsDisplayed()
        composeRule.onNodeWithText(
            composeRule.activity.getString(R.string.local_machine_endpoint, "droid@127.0.0.1:2222")
        )
            .assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.local_setup)).assertIsDisplayed()
        // Only the local machine is listed: no edit or remove action is offered for it.
        if (container.machines.machines.value.size == 1) {
            composeRule.onNodeWithText(text(R.string.machine_edit)).assertDoesNotExist()
            composeRule.onNodeWithText(text(R.string.machine_remove)).assertDoesNotExist()
        }
    }

    @Test
    fun setupDialogShowsTheCommandWithTheAppKey() = withThisDevice(true) {
        composeRule.openMachinesSettings()
        composeRule.onNodeWithText(text(R.string.local_setup)).performClick()
        composeRule.onNodeWithText(text(R.string.local_setup_title)).assertIsDisplayed()
        val key = container.keys.publicKey(SshKeyStore.DEFAULT_ALIAS)
        if (key != null) {
            composeRule.onNodeWithText(LocalMachine.setupCommand(key.authorizedKeysLine())).assertIsDisplayed()
        } else {
            composeRule.onNodeWithText(text(R.string.local_setup_no_key)).assertIsDisplayed()
        }
        composeRule.onNodeWithText(text(R.string.close)).performClick()
    }

    @Test
    fun addsAndRemovesAMachineWithPassword() {
        val name = "ui-test-machine"
        composeRule.openMachinesSettings()
        composeRule.onNodeWithText(text(R.string.machine_add)).performClick()
        composeRule.onNodeWithText(text(R.string.field_name)).performTextInput(name)
        composeRule.onNodeWithText(text(R.string.field_host)).performTextInput("192.0.2.1")
        composeRule.onNodeWithText(text(R.string.field_user)).performTextInput("tester")
        composeRule.onNodeWithText(text(R.string.auth_password)).performClick()
        composeRule.onNode(
            hasText(text(R.string.field_password)) and hasSetTextAction()
        ).performTextInput("not-a-real-password")
        composeRule.onNodeWithText(text(R.string.save)).performClick()

        val container = (composeRule.activity.application as HerdrApp).container
        val saved = container.machines.machines.value.first { it.name == name }
        composeRule.onNode(hasText(name) and hasAnyAncestor(hasTestTag(machineRowTag(saved.id)))).assertIsDisplayed()
        composeRule.onNodeWithText("tester@192.0.2.1:22").assertIsDisplayed()
        // A machine never reached shows the grey dot next to its full status (REQ-WS-004).
        composeRule.onNodeWithTag(machineDotTag(saved.id))
            .assertContentDescriptionEquals(text(R.string.status_dot_not_connected))
        composeRule.onNodeWithTag(machineStatusTag(saved.id)).assertIsDisplayed()

        container.connections.forget(saved.id)
        container.machines.remove(saved.id)
        composeRule.waitForIdle()
        composeRule.onNodeWithText(name).assertDoesNotExist()
    }

    @Test
    fun settingsAddsAndRemovesAMachineAndClosesWithEsc() {
        val name = "ui-test-settings-machine"
        val container = (composeRule.activity.application as HerdrApp).container
        composeRule.onNodeWithTag(PanelTags.SETTINGS).performClick()
        composeRule.onNodeWithTag(SettingsTags.WINDOW).assertIsDisplayed()
        composeRule.onNodeWithTag(SettingsSection.MACHINES.tag).assertIsSelected()
        val inSettings = hasAnyAncestor(hasTestTag(SettingsTags.CONTENT))
        // Without an open machine the window shows the message: the only configuration is the one in Settings.
        composeRule.onAllNodesWithText(text(R.string.key_title)).assertCountEquals(1)
        composeRule.onNode(hasText(text(R.string.key_title)) and inSettings).assertIsDisplayed()

        composeRule.onNode(hasText(text(R.string.machine_add)) and inSettings).performClick()
        composeRule.onNodeWithText(text(R.string.field_name)).performTextInput(name)
        composeRule.onNodeWithText(text(R.string.field_host)).performTextInput("192.0.2.2")
        composeRule.onNodeWithText(text(R.string.field_user)).performTextInput("tester")
        composeRule.onNodeWithText(text(R.string.auth_password)).performClick()
        composeRule.onNode(
            hasText(text(R.string.field_password)) and hasSetTextAction()
        ).performTextInput("not-a-real-password")
        composeRule.onNodeWithText(text(R.string.save)).performClick()
        val saved = container.machines.machines.value.first { it.name == name }
        val row = hasAnyAncestor(hasTestTag(machineRowTag(saved.id)))
        composeRule.onNode(hasText(name) and row and inSettings).assertIsDisplayed()

        composeRule.onNode(hasText(text(R.string.machine_remove)) and row).performClick()
        composeRule.onNode(hasText(text(R.string.machine_remove)) and !inSettings).performClick()
        composeRule.waitUntil(TIMEOUT_MILLIS) { container.machines.machines.value.none { it.name == name } }
        composeRule.onNodeWithTag(machineRowTag(saved.id)).assertDoesNotExist()

        // Esc closes the settings and the window shows again what it showed before.
        val now = SystemClock.uptimeMillis()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.sendKeySync(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ESCAPE, 0))
        instrumentation.sendKeySync(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ESCAPE, 0))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(SettingsTags.WINDOW).assertDoesNotExist()
        composeRule.onNodeWithTag(NO_SPACE_MESSAGE_TAG).assertIsDisplayed()
    }

    @Test
    fun theCloseIconClosesTheSettings() {
        composeRule.onNodeWithTag(PanelTags.SETTINGS).performClick()
        composeRule.onNodeWithTag(SettingsTags.WINDOW).assertIsDisplayed()
        composeRule.onNodeWithTag(SettingsTags.CLOSE).performClick()
        composeRule.onNodeWithTag(SettingsTags.WINDOW).assertDoesNotExist()
        composeRule.onNodeWithTag(NO_SPACE_MESSAGE_TAG).assertIsDisplayed()
    }

    private companion object {
        const val TIMEOUT_MILLIS = 5_000L
    }
}
