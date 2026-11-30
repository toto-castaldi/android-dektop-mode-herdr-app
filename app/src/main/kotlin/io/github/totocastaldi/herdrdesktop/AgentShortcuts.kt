package io.github.totocastaldi.herdrdesktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import io.github.totocastaldi.herdrdesktop.agents.AgentRows
import io.github.totocastaldi.herdrdesktop.agents.rememberAgentRows
import io.github.totocastaldi.herdrdesktop.agents.selectAgent
import io.github.totocastaldi.herdrdesktop.keyboard.KeyboardLink
import io.github.totocastaldi.herdrdesktop.keyboard.Shortcut

/**
 * Alt+Down and Alt+Up of the window's [keyboard] select the next and previous agent of the sidebar, starting from
 * the one the keyboard is in, as a click on the row does (REQ-AGT-001).
 */
@Composable
fun AgentShortcuts(container: AppContainer, view: WindowView, keyboard: KeyboardLink) {
    val rows by rememberUpdatedState(rememberAgentRows(container))
    LaunchedEffect(keyboard) {
        keyboard.shortcuts.collect { shortcut ->
            val step = when (shortcut) {
                Shortcut.NEXT_AGENT -> 1
                Shortcut.PREVIOUS_AGENT -> -1
                else -> return@collect
            }
            AgentRows.step(rows, view.currentAgent, step)?.let { selectAgent(it, view::focus, view::peek) }
        }
    }
}
