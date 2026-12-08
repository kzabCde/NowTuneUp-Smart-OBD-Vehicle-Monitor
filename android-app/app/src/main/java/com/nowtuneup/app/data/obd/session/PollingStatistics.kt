package com.nowtuneup.app.data.obd.session

import com.nowtuneup.app.data.obd.command.CommandAttempt
import com.nowtuneup.app.data.obd.command.CommandOutcome
import kotlin.math.ceil

data class PidPollingStatistics(
    val pid: Int,
    val samplingHz: Double?,
    val lastUpdateAgeMillis: Long?,
)

data class PollingStatistics(
    val connected: Boolean = false,
    val performance: Boolean = false,
    val activePidCount: Int = 0,
    val commandsPerSecond: Double? = null,
    val responsesPerSecond: Double? = null,
    val averageRoundMillis: Double? = null,
    val averageLatencyMillis: Double? = null,
    val p95LatencyMillis: Double? = null,
    val successRate: Double? = null,
    val transmitted: Long = 0,
    val successful: Long = 0,
    val timeouts: Long = 0,
    val errors: Long = 0,
    val retries: Long = 0,
    val cancelled: Long = 0,
    val pids: List<PidPollingStatistics> = emptyList(),
)

/** Session counters plus bounded, policy-scoped 10 s windows; all times are monotonic ms. */
internal class PollingStatisticsTracker {
    private data class Event(val at: Long, val pid: Int, val attempt: CommandAttempt?, val success: Boolean = false)
    private val events = ArrayDeque<Event>()
    private val rounds = ArrayDeque<Pair<Long, Long>>()
    private val latest = mutableMapOf<Int, Long>()
    private var active = emptySet<Int>()
    private var performance = false
    private var epoch: Long? = null
    private var transmitted = 0L
    private var successful = 0L
    private var timeouts = 0L
    private var errors = 0L
    private var retries = 0L
    private var cancelled = 0L
    private var completed = 0L
    private var roundStart: Long? = null
    private val seen = mutableSetOf<Int>()

    @Synchronized fun reset() {
        events.clear(); rounds.clear(); latest.clear(); active = emptySet(); epoch = null
        performance = false; transmitted = 0; successful = 0; timeouts = 0
        errors = 0; retries = 0; cancelled = 0; completed = 0
        roundStart = null; seen.clear()
    }

    @Synchronized fun policy(pids: Set<Int>, priority: Boolean, now: Long) {
        if (active == pids && performance == priority && epoch != null) return
        active = pids.toSet(); performance = priority; epoch = now
        events.clear(); rounds.clear(); seen.clear(); roundStart = null
    }

    @Synchronized fun attempt(pid: Int, attempt: CommandAttempt, now: Long) {
        if (attempt.transmitted) transmitted++
        if (attempt.retry) retries++
        when (attempt.outcome) {
            CommandOutcome.RESPONSE -> completed++
            CommandOutcome.TIMEOUT -> { completed++; timeouts++ }
            CommandOutcome.ERROR -> { completed++; errors++ }
            CommandOutcome.CANCELLED -> cancelled++
        }
        push(Event(now, pid, attempt))
    }

    @Synchronized fun parsed(pid: Int, now: Long) {
        successful++
        latest[pid] = now
        push(Event(now, pid, null, true))
    }

    // A completed prompt with an ECU/parser error is not a successful observation.
    @Synchronized fun parseError() { errors++ }

    @Synchronized fun slotStarted(pid: Int, now: Long) {
        if (performance || pid !in active) return
        if (roundStart == null || pid in seen) { roundStart = now; seen.clear() }
        seen.add(pid)
    }

    @Synchronized fun slotFinished(now: Long) {
        val start = roundStart ?: return
        if (!performance && active.isNotEmpty() && seen == active) {
            rounds.addLast(now to (now - start).coerceAtLeast(0))
            while (rounds.size > MAX_EVENTS) rounds.removeFirst()
            roundStart = null; seen.clear()
        }
    }

    @Synchronized fun snapshot(now: Long, connected: Boolean): PollingStatistics {
        prune(now)
        val seconds = epoch?.let { (now - it).coerceIn(0, WINDOW) / 1000.0 }
        val measurable = connected && active.isNotEmpty() && seconds != null && seconds >= 1.0
        val observations = events.filter { it.success }
        val latencies = events.mapNotNull { it.attempt?.latencyMillis }.sorted()
        return PollingStatistics(
            connected = connected, performance = connected && performance,
            activePidCount = if (connected) active.size else 0,
            commandsPerSecond = if (measurable) events.count { it.attempt?.transmitted == true } / seconds!! else null,
            responsesPerSecond = if (measurable) observations.size / seconds!! else null,
            averageRoundMillis = if (connected && !performance && rounds.isNotEmpty()) rounds.map { it.second }.average() else null,
            averageLatencyMillis = if (connected && latencies.isNotEmpty()) latencies.average() else null,
            p95LatencyMillis = if (connected && latencies.isNotEmpty()) latencies[(ceil(latencies.size * .95).toInt() - 1).coerceAtLeast(0)] else null,
            successRate = if (connected && completed > 0) successful.toDouble() / completed else null,
            transmitted = transmitted, successful = successful, timeouts = timeouts,
            errors = errors, retries = retries, cancelled = cancelled,
            pids = if (connected) active.sorted().map { pid ->
                PidPollingStatistics(pid,
                    if (measurable) observations.count { it.pid == pid } / seconds!! else null,
                    latest[pid]?.let { (now - it).coerceAtLeast(0) })
            } else emptyList(),
        )
    }

    private fun push(event: Event) {
        events.addLast(event)
        prune(event.at)
        while (events.size > MAX_EVENTS) events.removeFirst()
    }
    private fun prune(now: Long) {
        while (events.firstOrNull()?.let { now - it.at > WINDOW } == true) events.removeFirst()
        while (rounds.firstOrNull()?.let { now - it.first > WINDOW } == true) rounds.removeFirst()
    }
    private companion object { const val WINDOW = 10_000L; const val MAX_EVENTS = 2048 }
}
