package io.github.totocastaldi.herdrdesktop.agents

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ElapsedTest {
    private val now = 1_800_000_000_000L

    private fun ago(ms: Long) = Elapsed.between(now - ms, now)

    @Test
    fun theLargestUnitThatFitsIsShownInWholeValues() {
        assertEquals(Elapsed(0, ElapsedUnit.SECONDS), ago(999))
        assertEquals(Elapsed(59, ElapsedUnit.SECONDS), ago(59_999))
        assertEquals(Elapsed(1, ElapsedUnit.MINUTES), ago(60_000))
        assertEquals(Elapsed(59, ElapsedUnit.MINUTES), ago(3_599_999))
        assertEquals(Elapsed(1, ElapsedUnit.HOURS), ago(3_600_000))
        assertEquals(Elapsed(23, ElapsedUnit.HOURS), ago(86_399_999))
        assertEquals(Elapsed(1, ElapsedUnit.DAYS), ago(86_400_000))
        assertEquals(Elapsed(10, ElapsedUnit.DAYS), ago(864_000_000))
    }

    @Test
    fun anUnknownTimeShowsNothing() {
        assertNull(Elapsed.between(null, now))
    }

    @Test
    fun aTimeAheadOfTheDeviceClockCountsAsNone() {
        assertEquals(Elapsed(0, ElapsedUnit.SECONDS), Elapsed.between(now + 5_000, now))
    }

    @Test
    fun theRowIsRefreshedAsOftenAsItsValueCanChange() {
        assertEquals(1_000L, Elapsed.refreshMillis(ago(5_000)))
        assertEquals(10_000L, Elapsed.refreshMillis(ago(120_000)))
        assertEquals(10_000L, Elapsed.refreshMillis(null))
    }
}
