package io.github.totocastaldi.herdrdesktop.keyboard

import android.view.KeyEvent

/** An action of the app reachable from the physical keyboard (REQ-DM-002). */
enum class Shortcut {
    NEW_SPACE,
    CLOSE_SPACE,
    NEXT_SPACE,
    PREVIOUS_SPACE,
    NEW_TAB,
    CLOSE_TAB,
    NEXT_TAB,
    PREVIOUS_TAB,
    SPLIT_RIGHT,
    SPLIT_DOWN,
    CLOSE_PANE,
    NEXT_PANE,
    PREVIOUS_PANE,
    TOGGLE_SIDEBAR,
    HELP,
    NEXT_AGENT,
    PREVIOUS_AGENT,

    /** Not a key: the keyboard goes back to the focused pane, for example after the help panel closes. */
    REFOCUS
}

/**
 * The app's keyboard shortcuts. Almost all of them are Ctrl+Shift with a letter or a punctuation key, and nothing
 * else held: in the legacy encoding Ctrl+Shift+letter sends the same byte as Ctrl+letter, so programs cannot tell
 * them apart anyway, while Ctrl+letter (Ctrl+C, Ctrl+D, Ctrl+Z, Ctrl+R...), Alt, Esc, Tab, function keys and
 * arrows with modifiers reach the terminal. The exception are Alt+Down and Alt+Up, which move to the next and
 * previous agent as in the Herdr desktop app (REQ-AGT-001) and repeat while held.
 */
object Shortcuts {
    private val bindings: Map<Int, Shortcut> = mapOf(
        KeyEvent.KEYCODE_N to Shortcut.NEW_SPACE,
        KeyEvent.KEYCODE_X to Shortcut.CLOSE_SPACE,
        KeyEvent.KEYCODE_EQUALS to Shortcut.NEXT_SPACE,
        KeyEvent.KEYCODE_MINUS to Shortcut.PREVIOUS_SPACE,
        KeyEvent.KEYCODE_T to Shortcut.NEW_TAB,
        KeyEvent.KEYCODE_Q to Shortcut.CLOSE_TAB,
        KeyEvent.KEYCODE_PERIOD to Shortcut.NEXT_TAB,
        KeyEvent.KEYCODE_COMMA to Shortcut.PREVIOUS_TAB,
        KeyEvent.KEYCODE_D to Shortcut.SPLIT_RIGHT,
        KeyEvent.KEYCODE_E to Shortcut.SPLIT_DOWN,
        KeyEvent.KEYCODE_W to Shortcut.CLOSE_PANE,
        KeyEvent.KEYCODE_RIGHT_BRACKET to Shortcut.NEXT_PANE,
        KeyEvent.KEYCODE_LEFT_BRACKET to Shortcut.PREVIOUS_PANE,
        KeyEvent.KEYCODE_A to Shortcut.TOGGLE_SIDEBAR,
        KeyEvent.KEYCODE_SLASH to Shortcut.HELP
    )

    /** Alt (left or right) with an arrow and nothing else held; a held key repeats the shortcut. */
    private val altBindings: Map<Int, Shortcut> = mapOf(
        KeyEvent.KEYCODE_DPAD_DOWN to Shortcut.NEXT_AGENT,
        KeyEvent.KEYCODE_DPAD_UP to Shortcut.PREVIOUS_AGENT
    )

    private const val REQUIRED = KeyEvent.META_CTRL_ON or KeyEvent.META_SHIFT_ON
    private const val FORBIDDEN = KeyEvent.META_ALT_ON or KeyEvent.META_META_ON
    private const val ALT_FORBIDDEN = KeyEvent.META_CTRL_ON or KeyEvent.META_SHIFT_ON or KeyEvent.META_META_ON

    /** Every shortcut with the keys the help panel shows, in the order of the panel. */
    val all: List<Pair<Shortcut, String>> = (
        bindings.entries.map { it.value to label(it.key) } +
            altBindings.entries.map { it.value to altLabel(it.key) }
        ).sortedBy { it.first.ordinal }

    /**
     * The shortcut of a key going down with [keyCode] and Android [metaState], or null when the key belongs to
     * the terminal. Repeats ([repeatCount] > 0) trigger only the agent shortcuts again.
     */
    fun match(keyCode: Int, metaState: Int, repeatCount: Int = 0): Shortcut? {
        val ctrlShift = metaState and REQUIRED == REQUIRED && metaState and FORBIDDEN == 0
        val alt = metaState and KeyEvent.META_ALT_ON != 0 && metaState and ALT_FORBIDDEN == 0
        return when {
            ctrlShift && repeatCount == 0 -> bindings[keyCode]
            alt -> altBindings[keyCode]
            else -> null
        }
    }

    /** Whether the key belongs to a shortcut, also while it repeats or goes up: then it never reaches the terminal. */
    fun owns(keyCode: Int, metaState: Int): Boolean = match(keyCode, metaState) != null

    /** The key combination as the help panel shows it, for example `Ctrl+Shift+T`. */
    fun label(keyCode: Int): String = "Ctrl+Shift+" + when (keyCode) {
        KeyEvent.KEYCODE_EQUALS -> "="
        KeyEvent.KEYCODE_MINUS -> "-"
        KeyEvent.KEYCODE_PERIOD -> "."
        KeyEvent.KEYCODE_COMMA -> ","
        KeyEvent.KEYCODE_RIGHT_BRACKET -> "]"
        KeyEvent.KEYCODE_LEFT_BRACKET -> "["
        KeyEvent.KEYCODE_SLASH -> "/"
        else -> ('A' + (keyCode - KeyEvent.KEYCODE_A)).toString()
    }

    private fun altLabel(keyCode: Int): String = if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) "Alt+Down" else "Alt+Up"
}

/**
 * The entry [step] places after [current] in [entries], wrapping around; when [current] is absent, the first one
 * going forward and the last one going back. Used for the agents, whose current one may not be listed.
 */
fun <T> stepFrom(entries: List<T>, current: T?, step: Int): T? = when {
    entries.isEmpty() -> null
    current !in entries -> if (step >= 0) entries.first() else entries.last()
    else -> cycle(entries, current, step)
}

/** The entry [step] places after [current] in [entries], wrapping around; the first one when [current] is absent. */
fun <T> cycle(entries: List<T>, current: T?, step: Int): T? {
    val index = entries.indexOf(current)
    return when {
        entries.isEmpty() -> null
        index < 0 -> entries.first()
        else -> entries[Math.floorMod(index + step, entries.size)]
    }
}
