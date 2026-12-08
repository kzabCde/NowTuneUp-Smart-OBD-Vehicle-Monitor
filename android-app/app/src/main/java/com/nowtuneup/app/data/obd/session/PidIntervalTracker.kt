package com.nowtuneup.app.data.obd.session

import com.nowtuneup.app.domain.model.TelemetryFreshness

/**
 * Per-PID median of recent successful round intervals, using monotonic receipt times.
 * Reset at demand/mode changes, pause/restart, or any failed exchange. No failed,
 * cross-epoch or unbounded silent interval can increase a freshness window.
 */
internal class PidIntervalTracker {
    private data class History(var lastNanos: Long, val intervals: ArrayDeque<Long> = ArrayDeque())
    private val histories = mutableMapOf<Int, History>()

    fun reset() = histories.clear()

    fun record(pid: Int, receivedNanos: Long): Long? {
        if (receivedNanos <= 0) return null
        val history = histories.getOrPut(pid) { History(receivedNanos) }
        val delta = receivedNanos - history.lastNanos
        history.lastNanos = receivedNanos
        if (delta <= 0L || delta > TelemetryFreshness.MAX_LEARNED_INTERVAL_MILLIS * 1_000_000L) {
            history.intervals.clear()
            return null
        }
        history.intervals.addLast((delta / 1_000_000L).coerceAtLeast(1L))
        while (history.intervals.size > 5) history.intervals.removeFirst()
        if (history.intervals.size < 3) return null
        return history.intervals.sorted()[history.intervals.size / 2]
    }
}
