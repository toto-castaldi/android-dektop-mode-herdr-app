package io.github.totocastaldi.herdrdesktop

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopModeTest {
    @Test
    fun theBuiltInDisplayIsNotDesktopMode() {
        assertFalse(DesktopMode.isDesktop(0))
    }

    @Test
    fun anExternalDisplayIsDesktopMode() {
        assertTrue(DesktopMode.isDesktop(2))
        assertTrue(DesktopMode.isDesktop(11))
    }

    @Test
    fun anUnknownDisplayDoesNotBlock() {
        assertTrue(DesktopMode.isDesktop(null))
    }

    @Test
    fun launchedOnThePhoneScreenOnlyTheMessageIsShownAndTheContentDoesNotStart() {
        val gate = DesktopMode.Gate(desktop = false, contentStarted = false)
        assertTrue(gate.showsMessage)
        assertFalse(gate.composesContent)
        assertFalse(gate.freezesLayout)
    }

    @Test
    fun inDesktopModeTheContentStartsWithoutMessage() {
        val gate = DesktopMode.Gate(desktop = false, contentStarted = false).next(desktop = true)
        assertFalse(gate.showsMessage)
        assertTrue(gate.composesContent)
        assertTrue(gate.contentStarted)
    }

    @Test
    fun leavingDesktopModeKeepsTheContentFrozenBehindTheMessage() {
        val gate = DesktopMode.Gate(desktop = true, contentStarted = true).next(desktop = false)
        assertTrue(gate.showsMessage)
        assertTrue(gate.composesContent)
        assertTrue(gate.freezesLayout)
    }

    @Test
    fun comingBackToDesktopModeRemovesTheMessage() {
        val gate = DesktopMode.Gate(desktop = false, contentStarted = true).next(desktop = true)
        assertFalse(gate.showsMessage)
        assertTrue(gate.composesContent)
        assertFalse(gate.freezesLayout)
    }
}
