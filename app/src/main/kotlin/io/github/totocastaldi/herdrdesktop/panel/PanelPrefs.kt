package io.github.totocastaldi.herdrdesktop.panel

import android.content.Context
import androidx.core.content.edit

/**
 * The side panel's local preferences (REQ-WS-004): whether it is open, its width and its division. They stay
 * in the app's private preferences and never reach the core.
 */
class PanelPrefs(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    var open: Boolean
        get() = prefs.getBoolean(KEY_OPEN, true)
        set(value) = prefs.edit { putBoolean(KEY_OPEN, value) }

    var layout: PanelLayout
        get() = PanelLayout(
            prefs.getFloat(KEY_WIDTH, PanelLayout.DEFAULT_WIDTH_DP),
            prefs.getFloat(KEY_SPLIT, PanelLayout.DEFAULT_SPLIT)
        ).clamped()
        set(value) = prefs.edit {
            putFloat(KEY_WIDTH, value.widthDp)
            putFloat(KEY_SPLIT, value.split)
        }

    private companion object {
        const val FILE = "panel"
        const val KEY_OPEN = "open"
        const val KEY_WIDTH = "width_dp"
        const val KEY_SPLIT = "split"
    }
}
