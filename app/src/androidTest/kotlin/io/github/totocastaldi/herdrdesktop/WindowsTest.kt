package io.github.totocastaldi.herdrdesktop

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The app has one window (REQ-DM-001): opening it again from the launcher while it is open brings back the same
 * window, in the same task and with the same activity instance, instead of a new one.
 */
@RunWith(AndroidJUnit4::class)
class WindowsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val app = context.applicationContext as Application
    private val tasks get() = context.getSystemService(ActivityManager::class.java).appTasks
    private val windows get() = tasks.filter { it.taskInfo?.baseActivity?.className == MainActivity::class.java.name }
    private val created = mutableListOf<Activity>()
    private val destroyed = mutableListOf<Activity>()

    private val callbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            if (activity is MainActivity) synchronized(created) { created += activity }
        }

        override fun onActivityDestroyed(activity: Activity) {
            if (activity is MainActivity) synchronized(destroyed) { destroyed += activity }
        }

        override fun onActivityStarted(activity: Activity) = Unit

        override fun onActivityResumed(activity: Activity) = Unit

        override fun onActivityPaused(activity: Activity) = Unit

        override fun onActivityStopped(activity: Activity) = Unit

        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    }

    @Before
    fun setUp() {
        app.registerActivityLifecycleCallbacks(callbacks)
    }

    @After
    fun closeWindows() {
        windows.forEach { it.finishAndRemoveTask() }
        app.unregisterActivityLifecycleCallbacks(callbacks)
    }

    @Test
    fun openingTheAppAgainBringsBackTheSameWindow() {
        open()
        waitUntil { windows.size == 1 && synchronized(created) { created.size } == 1 }
        val task = windows.single().taskInfo?.taskId
        open()
        // Even an intent asking for a separate task, as the old New window did, reaches the same window.
        open(Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        instrumentation.waitForIdleSync()
        assertEquals(1, windows.size)
        assertEquals(task, windows.single().taskInfo?.taskId)
        assertEquals(1, synchronized(created) { created.size })
        assertTrue(synchronized(destroyed) { destroyed.isEmpty() })
    }

    /** The launcher's intent, as the launcher and the taskbar send it. */
    private fun open(flags: Int = 0) {
        val intent = checkNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or flags)
        context.startActivity(intent)
        instrumentation.waitForIdleSync()
    }

    private fun waitUntil(condition: () -> Boolean) {
        repeat(WAIT_STEPS) {
            if (condition()) return
            Thread.sleep(WAIT_STEP_MILLIS)
        }
        assertTrue("timed out", condition())
    }

    private companion object {
        const val WAIT_STEPS = 50
        const val WAIT_STEP_MILLIS = 100L
    }
}
