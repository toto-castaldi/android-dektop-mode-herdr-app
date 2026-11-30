package io.github.totocastaldi.herdrdesktop.settings

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where a boolean preference of the app is kept. */
interface BooleanPreference {
    fun load(): Boolean

    fun save(value: Boolean)
}

/**
 * The "Confirm before closing spaces, tabs and panes" option of the General section (REQ-WS-001, REQ-WS-004):
 * a local preference of the app, shared by all its windows and effective at once; it never reaches the core.
 */
class CloseConfirmation(private val store: BooleanPreference) {
    private val state = MutableStateFlow(store.load())

    /** Whether closing a space, a tab or a pane asks for confirmation. */
    val enabled: StateFlow<Boolean> = state.asStateFlow()

    fun set(enabled: Boolean) {
        store.save(enabled)
        state.value = enabled
    }
}

/**
 * The options of the General section in the app's private preferences: the confirmation of the closes is
 * disabled until the user enables it, also after an update from a version that always asked.
 */
class GeneralPrefs(context: Context) : BooleanPreference {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override fun load(): Boolean = prefs.getBoolean(KEY_CONFIRM_CLOSE, false)

    override fun save(value: Boolean) = prefs.edit { putBoolean(KEY_CONFIRM_CLOSE, value) }

    private companion object {
        const val FILE = "general"
        const val KEY_CONFIRM_CLOSE = "confirm_close"
    }
}
