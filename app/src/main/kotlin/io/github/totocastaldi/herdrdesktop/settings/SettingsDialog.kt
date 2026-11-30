package io.github.totocastaldi.herdrdesktop.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.totocastaldi.herdrdesktop.R

/** The sections of the settings window, in the order of its list (REQ-WS-004). */
enum class SettingsSection(@param:StringRes val title: Int, val tag: String) {
    MACHINES(R.string.machines_title, "settings-section-machines"),
    GENERAL(R.string.general_title, "settings-section-general")
}

/** Test tags of the settings window. */
object SettingsTags {
    const val WINDOW = "settings-window"
    const val CLOSE = "settings-close"
    const val CONTENT = "settings-content"
}

/**
 * The settings window (REQ-WS-004): a modal window over the app's window, with the list of the sections at
 * the left and the [content] of the [selected] one at the right. The close icon, Esc and Back call [onClose];
 * what the app's window shows stays composed under it, so spaces, tabs and terminals do not change.
 */
@Composable
fun SettingsDialog(
    selected: SettingsSection,
    onSelect: (SettingsSection) -> Unit,
    onClose: () -> Unit,
    content: @Composable (SettingsSection) -> Unit
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            Modifier.fillMaxWidth(WINDOW_FRACTION).fillMaxHeight(WINDOW_FRACTION).testTag(SettingsTags.WINDOW),
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp
        ) {
            Row(Modifier.fillMaxSize()) {
                SectionList(selected, onSelect)
                VerticalDivider()
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    val close = stringResource(R.string.settings_close)
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.align(Alignment.End).padding(4.dp).testTag(SettingsTags.CLOSE)
                    ) { Icon(painterResource(R.drawable.ic_close), contentDescription = close) }
                    Box(Modifier.weight(1f).fillMaxWidth().testTag(SettingsTags.CONTENT)) { content(selected) }
                }
            }
        }
    }
}

@Composable
private fun SectionList(selected: SettingsSection, onSelect: (SettingsSection) -> Unit) {
    Column(Modifier.width(SECTIONS_WIDTH.dp).fillMaxHeight().padding(12.dp)) {
        Text(
            stringResource(R.string.settings_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 16.dp)
        )
        SettingsSection.entries.forEach { section ->
            NavigationDrawerItem(
                label = { Text(stringResource(section.title)) },
                selected = section == selected,
                onClick = { onSelect(section) },
                modifier = Modifier.widthIn(max = SECTIONS_WIDTH.dp).testTag(section.tag)
            )
        }
    }
}

/** Share of the app's window that the settings window takes, in width and height. */
private const val WINDOW_FRACTION = 0.9f

/** Width of the list of the sections, in dp. */
private const val SECTIONS_WIDTH = 200
