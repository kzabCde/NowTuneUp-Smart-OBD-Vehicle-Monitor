package com.nowtuneup.app.data.obd.session

/** Prompt-complete healthy standard telemetry needs no artificial pacing.
 * Preserve explicit slow refresh, startup/degraded floors and the Time Slip baseline. */
internal object CommandPacing {
    fun remainingDelayMillis(
        elapsedMillis: Long,
        refreshIntervalMillis: Long,
        health: AdapterHealthState,
        performance: Boolean,
        succeeded: Boolean,
    ): Long {
        val base = when {
            performance -> 45L
            refreshIntervalMillis <= 300L -> 55L
            refreshIntervalMillis <= 700L -> 80L
            else -> 120L
        }
        val floor = when (health.recommendedMode) {
            AdaptivePollingMode.FAST -> 45L
            AdaptivePollingMode.BALANCED -> 75L
            AdaptivePollingMode.STABLE -> 140L
        }
        val minimum = when {
            performance -> maxOf(base, floor)
            !succeeded -> maxOf(base, floor, 140L)
            health.grade == AdapterHealthGrade.GOOD &&
                health.recommendedMode == AdaptivePollingMode.FAST &&
                refreshIntervalMillis <= 700L -> 0L
            else -> maxOf(base, floor)
        }
        return (minimum - elapsedMillis.coerceAtLeast(0L)).coerceAtLeast(0L)
    }
}
