package io.github.totocastaldi.herdrdesktop

import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import io.github.totocastaldi.herdrdesktop.panel.PanelTags
import io.github.totocastaldi.herdrdesktop.settings.SettingsTags

/**
 * Opens the settings window on its Machines section, unless it is already open: the machines' configuration is
 * reached only from there (REQ-WS-004), the window without a space shows the message of REQ-WS-001.
 */
fun SemanticsNodeInteractionsProvider.openMachinesSettings() {
    val open = runCatching { onNodeWithTag(SettingsTags.WINDOW).assertExists() }.isSuccess
    if (!open) onNodeWithTag(PanelTags.SETTINGS).performClick()
}
