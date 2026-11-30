package io.github.totocastaldi.herdrdesktop.machines

import android.content.Context
import androidx.core.content.edit
import io.github.totocastaldi.herdrdesktop.coreclient.machine.LocalMachineOption

/**
 * The "Use this device" option of the Machines section (REQ-CONN-002), in the app's private preferences:
 * disabled until the user enables it, also after an update from a version that always showed the local machine.
 */
class MachinePrefs(context: Context) : LocalMachineOption {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override fun load(): Boolean = prefs.getBoolean(KEY_USE_THIS_DEVICE, false)

    override fun save(enabled: Boolean) = prefs.edit { putBoolean(KEY_USE_THIS_DEVICE, enabled) }

    private companion object {
        const val FILE = "machines"
        const val KEY_USE_THIS_DEVICE = "use_this_device"
    }
}
