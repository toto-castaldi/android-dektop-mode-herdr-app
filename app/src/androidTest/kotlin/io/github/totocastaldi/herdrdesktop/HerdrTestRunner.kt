package io.github.totocastaldi.herdrdesktop

import android.os.Bundle
import androidx.test.runner.AndroidJUnitRunner

/**
 * The app's instrumented tests runner. The tests open windows on the built-in display, where the app shows
 * only the Desktop Mode message (REQ-DM-004): unless `-e desktopModeGate real` is given, every window is treated
 * as in Desktop Mode. The tests of the message set [DesktopMode.testOverride] themselves.
 */
class HerdrTestRunner : AndroidJUnitRunner() {
    override fun onCreate(arguments: Bundle?) {
        if (arguments?.getString("desktopModeGate") != "real") DesktopMode.testOverride = true
        super.onCreate(arguments)
    }
}
