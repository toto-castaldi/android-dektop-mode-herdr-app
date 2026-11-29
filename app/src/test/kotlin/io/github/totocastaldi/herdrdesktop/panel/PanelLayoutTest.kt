package io.github.totocastaldi.herdrdesktop.panel

import org.junit.Assert.assertEquals
import org.junit.Test

class PanelLayoutTest {
    @Test
    fun widthFollowsTheDragWithinItsLimits() {
        val layout = PanelLayout(widthDp = 300f)
        assertEquals(340f, layout.resized(40f).widthDp)
        assertEquals(PanelLayout.MAX_WIDTH_DP, layout.resized(1_000f).widthDp)
        assertEquals(PanelLayout.MIN_WIDTH_DP, layout.resized(-1_000f).widthDp)
    }

    @Test
    fun divisionFollowsTheDragAsAShareOfTheHeightWithinItsLimits() {
        val layout = PanelLayout(split = 0.5f)
        assertEquals(0.6f, layout.divided(100f, 1_000f).split, 1e-6f)
        assertEquals(PanelLayout.MAX_SPLIT, layout.divided(10_000f, 1_000f).split)
        assertEquals(PanelLayout.MIN_SPLIT, layout.divided(-10_000f, 1_000f).split)
    }

    @Test
    fun aPanelWithoutHeightKeepsItsDivision() {
        assertEquals(0.5f, PanelLayout(split = 0.5f).divided(100f, 0f).split)
    }

    @Test
    fun savedValuesOutsideTheLimitsAreBroughtBackWithinThem() {
        assertEquals(PanelLayout(PanelLayout.MAX_WIDTH_DP, PanelLayout.MIN_SPLIT), PanelLayout(9_999f, -1f).clamped())
        assertEquals(PanelLayout(PanelLayout.MIN_WIDTH_DP, PanelLayout.MAX_SPLIT), PanelLayout(10f, 3f).clamped())
        assertEquals(PanelLayout(), PanelLayout(Float.NaN, Float.NaN).clamped())
    }
}
