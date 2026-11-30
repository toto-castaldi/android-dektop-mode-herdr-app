package io.github.totocastaldi.herdrdesktop.panel

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.totocastaldi.herdrdesktop.R

/** Test tags of the side panel. */
object PanelTags {
    const val PANEL = "side-panel"
    const val CLOSE = "panel-close"
    const val OPEN = "panel-open"
    const val EDGE = "panel-edge"
    const val DIVIDER = "panel-divider"
    const val SETTINGS = "panel-settings"
    const val SPACES = "panel-spaces"
}

/**
 * Whether the panel is [open] and how it opens or closes ([onOpen]); [layout] is its width and division,
 * changed while the user drags its edge or its divider.
 */
class PanelControl(val open: Boolean, val onOpen: (Boolean) -> Unit, val layout: MutableState<PanelLayout>)

/** The window's areas: the Spaces and Agents sections of the panel and the [content] at its right. */
class PanelSlots(
    val spaces: @Composable () -> Unit,
    val agents: @Composable () -> Unit,
    val content: @Composable () -> Unit
)

/**
 * The side panel at the left of the window (REQ-WS-004): Spaces above Agents with a draggable divider,
 * the Settings command at the bottom, an icon that closes it and a draggable right edge. Closed, only the
 * icon that opens it again is left, and the content takes the rest of the width.
 */
@Composable
fun PanelFrame(control: PanelControl, onSettings: () -> Unit, slots: PanelSlots) {
    Row(Modifier.fillMaxSize()) {
        if (control.open) {
            OpenPanel(control, onSettings, slots)
        } else {
            val label = stringResource(R.string.panel_show)
            Surface(Modifier.fillMaxHeight()) {
                Column(Modifier.safeDrawingPadding()) {
                    IconButton(
                        onClick = { control.onOpen(true) },
                        modifier = Modifier.testTag(PanelTags.OPEN).semantics { contentDescription = label }
                    ) { Text("»") }
                }
            }
            VerticalDivider()
        }
        Box(Modifier.weight(1f).fillMaxHeight()) { slots.content() }
    }
}

@Composable
private fun OpenPanel(control: PanelControl, onSettings: () -> Unit, slots: PanelSlots) {
    var layout by control.layout
    val density = LocalDensity.current.density
    var sectionsHeight by remember { mutableFloatStateOf(0f) }
    val hide = stringResource(R.string.panel_hide)
    Surface(Modifier.width(layout.widthDp.dp).fillMaxHeight().testTag(PanelTags.PANEL)) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.workspace_spaces),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { control.onOpen(false) },
                    modifier = Modifier.testTag(PanelTags.CLOSE).semantics { contentDescription = hide }
                ) { Text("«") }
            }
            Column(Modifier.weight(1f).fillMaxWidth().onSizeChanged { sectionsHeight = it.height.toFloat() }) {
                Box(Modifier.weight(layout.split).fillMaxWidth().testTag(PanelTags.SPACES)) { slots.spaces() }
                Box(
                    Modifier.fillMaxWidth().height(9.dp)
                        .draggable(
                            rememberDraggableState { delta -> layout = layout.divided(delta, sectionsHeight) },
                            Orientation.Vertical
                        )
                        .pointerHoverIcon(PointerIcon(android.view.PointerIcon.TYPE_VERTICAL_DOUBLE_ARROW))
                        .testTag(PanelTags.DIVIDER),
                    contentAlignment = Alignment.Center
                ) { HorizontalDivider() }
                Box(Modifier.weight(1f - layout.split).fillMaxWidth()) { slots.agents() }
            }
            HorizontalDivider()
            TextButton(
                onClick = onSettings,
                modifier = Modifier.fillMaxWidth().padding(4.dp).testTag(PanelTags.SETTINGS)
            ) {
                Icon(painterResource(R.drawable.ic_settings), contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.panel_settings))
            }
        }
    }
    Box(
        Modifier.width(7.dp).fillMaxHeight()
            .draggable(
                rememberDraggableState { delta -> layout = layout.resized(delta / density) },
                Orientation.Horizontal
            )
            .pointerHoverIcon(PointerIcon(android.view.PointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW))
            .testTag(PanelTags.EDGE),
        contentAlignment = Alignment.Center
    ) { VerticalDivider() }
}
