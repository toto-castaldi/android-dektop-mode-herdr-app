package io.github.totocastaldi.herdrdesktop

import android.view.Display
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * When a window of the app is in Desktop Mode (REQ-DM-004).
 *
 * Criterion: a window is in Desktop Mode when its display is not the built-in one. On the Pixel the built-in
 * display ([Display.DEFAULT_DISPLAY]) is the phone screen, which never runs the desktop; Desktop Mode runs on the
 * external monitor, a display with another id. An unknown display (window not attached yet) does not block.
 */
object DesktopMode {
    /**
     * Set only by the instrumented tests' runner, which launches windows on the built-in display: `true` treats
     * every window as in Desktop Mode, `null` (production) applies the criterion.
     */
    @VisibleForTesting
    @Volatile
    var testOverride: Boolean? = null

    fun isDesktop(displayId: Int?): Boolean = testOverride ?: (displayId != Display.DEFAULT_DISPLAY)

    /**
     * What the gate shows: the content is composed from the first time the window is in Desktop Mode and then
     * stays composed, also behind the message, so that it comes back as it was.
     */
    data class Gate(val desktop: Boolean, val contentStarted: Boolean) {
        val showsMessage: Boolean get() = !desktop
        val composesContent: Boolean get() = contentStarted || desktop

        /** The content keeps the size and density of its last Desktop Mode layout while behind the message. */
        val freezesLayout: Boolean get() = !desktop && contentStarted

        fun next(desktop: Boolean): Gate = Gate(desktop, contentStarted || desktop)
    }
}

/** The last Desktop Mode layout of the content, kept while the content is behind the message. */
private class LastLayout {
    var size: IntSize = IntSize.Zero
    var density: Density? = null
}

/**
 * Shows [content] in Desktop Mode and, outside of it, only a message that cannot be dismissed (REQ-DM-004).
 * Behind the message the content stays composed with its last Desktop Mode size and density, receives no pointer
 * events, no focus and no semantics, so terminals are neither resized nor closed and come back as they were.
 * Keys are held back by the activity.
 */
@Composable
fun DesktopModeGate(desktop: Boolean, content: @Composable () -> Unit) {
    var started by remember { mutableStateOf(false) }
    val gate = DesktopMode.Gate(desktop, started)
    SideEffect { started = gate.next(desktop).contentStarted }
    val last = remember { LastLayout() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(gate.showsMessage) { if (gate.showsMessage) focusManager.clearFocus(force = true) }
    Box(Modifier.fillMaxSize()) {
        if (gate.composesContent) {
            val density = LocalDensity.current
            val frozenDensity = last.density.takeIf { gate.freezesLayout }
            val layoutModifier = if (frozenDensity != null) {
                Modifier.clipToBounds().clearAndSetSemantics {}.layout { measurable, constraints ->
                    val placeable = measurable.measure(Constraints.fixed(last.size.width, last.size.height))
                    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
                }
            } else {
                Modifier.onSizeChanged {
                    if (desktop) {
                        last.size = it
                        last.density = density
                    }
                }
            }
            CompositionLocalProvider(LocalDensity provides (frozenDensity ?: density)) {
                Box(Modifier.fillMaxSize().then(layoutModifier)) { content() }
            }
        }
        if (gate.showsMessage) OutsideDesktopModeMessage()
    }
}

/** The message shown instead of the interface outside of Desktop Mode; it takes every pointer event. */
@Composable
private fun OutsideDesktopModeMessage() {
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            }
            .testTag(DESKTOP_MODE_MESSAGE_TAG),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.widthIn(max = 480.dp).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                stringResource(R.string.desktop_mode_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Text(
                stringResource(R.string.desktop_mode_message),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
        }
    }
}

const val DESKTOP_MODE_MESSAGE_TAG = "desktop_mode_message"
