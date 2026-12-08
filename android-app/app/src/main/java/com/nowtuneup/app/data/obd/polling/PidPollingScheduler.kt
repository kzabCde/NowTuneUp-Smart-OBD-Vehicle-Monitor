package com.nowtuneup.app.data.obd.polling

// Group is retained for command timeout selection, not polling frequency.
enum class PollingGroup { FAST, NORMAL, SLOW }

data class PollingSlot(val pid: Int, val group: PollingGroup)

/**
 * Equal round-robin for standard telemetry. Null demand means all supported PIDs;
 * explicit demand (including an empty set) is intersected with supported PIDs.
 * Time Slip uses its separate speed-priority schedule in ObdSessionManager.
 *
 * The cursor is the last selected PID rather than an index into a mutable list.
 * Demand changes therefore cannot reset progress or starve a continuously
 * requested PID: selection advances in sorted PID order and wraps at the end.
 */
class PidPollingScheduler(
    supportedPids: Set<Int>,
    requestedPids: Set<Int>? = null,
) {
    private val supportedPids = supportedPids.toSet()
    private var requested = requestedPids?.toSet()
    private var schedule = buildSchedule()
    private var lastPid: Int? = null

    @Synchronized
    fun updateDemand(requestedPids: Set<Int>?) {
        if (requestedPids == requested) return
        requested = requestedPids?.toSet()
        schedule = buildSchedule()
    }

    @Synchronized
    fun next(): PollingSlot? {
        if (schedule.isEmpty()) return null
        val previous = lastPid
        val slot = if (previous == null) {
            schedule.first()
        } else {
            schedule.firstOrNull { it.pid > previous } ?: schedule.first()
        }
        lastPid = slot.pid
        return slot
    }

    @Synchronized
    fun isEmpty(): Boolean = schedule.isEmpty()

    /** Canonical sorted membership of a stable round, not the live cursor. */
    @Synchronized
    fun snapshot(): List<PollingSlot> = schedule.toList()

    private fun buildSchedule(): List<PollingSlot> =
        (requested?.intersect(supportedPids) ?: supportedPids).sorted().map { pid ->
            PollingSlot(pid, when (pid) {
                in FAST_PIDS -> PollingGroup.FAST
                in SLOW_PIDS -> PollingGroup.SLOW
                else -> PollingGroup.NORMAL
            })
        }

    private companion object {
        val FAST_PIDS = setOf(0x0C, 0x0D, 0x11)
        val SLOW_PIDS = setOf(0x2F, 0x42, 0x33)
    }
}
