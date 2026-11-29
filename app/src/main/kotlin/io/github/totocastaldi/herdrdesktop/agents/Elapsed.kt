package io.github.totocastaldi.herdrdesktop.agents

/** Unit in which an agent row shows how long its state has lasted. */
enum class ElapsedUnit { SECONDS, MINUTES, HOURS, DAYS }

/**
 * How long an agent has been in its state (REQ-AGT-001): whole [value] of the largest [unit] that fits, as
 * `45s`, `12m`, `3h`, `2d`.
 */
data class Elapsed(val value: Long, val unit: ElapsedUnit) {
    companion object {
        private const val SECOND = 1_000L
        private const val MINUTE = 60 * SECOND
        private const val HOUR = 60 * MINUTE
        private const val DAY = 24 * HOUR
        private const val SLOW_REFRESH = 10 * SECOND

        /**
         * The time from [sinceMs] (the core's epoch milliseconds) to [nowMs] (the device's), null when [sinceMs]
         * is unknown. A [sinceMs] after [nowMs], for clocks that disagree, counts as no time at all.
         */
        fun between(sinceMs: Long?, nowMs: Long): Elapsed? {
            sinceMs ?: return null
            val ms = (nowMs - sinceMs).coerceAtLeast(0)
            return when {
                ms < MINUTE -> Elapsed(ms / SECOND, ElapsedUnit.SECONDS)
                ms < HOUR -> Elapsed(ms / MINUTE, ElapsedUnit.MINUTES)
                ms < DAY -> Elapsed(ms / HOUR, ElapsedUnit.HOURS)
                else -> Elapsed(ms / DAY, ElapsedUnit.DAYS)
            }
        }

        /** How long to wait before the shown value is computed again: every second, every 10 s after a minute. */
        fun refreshMillis(elapsed: Elapsed?): Long = if (elapsed?.unit == ElapsedUnit.SECONDS) SECOND else SLOW_REFRESH
    }
}
