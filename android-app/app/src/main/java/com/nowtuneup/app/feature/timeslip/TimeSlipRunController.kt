package com.nowtuneup.app.feature.timeslip

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One source-owned run; no UI collector or rendering clock participates in measurement. */
internal class TimeSlipRunController(private val save: (TimeSlipRecord) -> Unit) {
    private val engine = TimeSlipEngine()
    private val state = MutableStateFlow(engine.snapshot())
    val snapshot = state.asStateFlow()
    private var lastNanos = 0L

    @Synchronized
    fun arm(config: TimeSlipConfig, sample: TimeSlipTelemetrySample, nowNanos: Long): Boolean {
        if (state.value.active || sample.timeNanos <= 0 ||
            nowNanos - sample.timeNanos !in 0..MAX_GAP_NANOS) return false
        lastNanos = sample.timeNanos
        state.value = engine.arm(config, sample.obdSpeedKmh, sample.timeNanos, sample.wallClockMillis)
        return state.value.active
    }

    @Synchronized
    fun ingest(sample: TimeSlipTelemetrySample) {
        if (!state.value.active || sample.timeNanos <= lastNanos) return
        if (sample.timeNanos - lastNanos > MAX_GAP_NANOS) {
            state.value = engine.telemetryInterrupted()
            return
        }
        lastNanos = sample.timeNanos
        val next = engine.ingestTelemetry(sample)
        // Save only terminal, valid records, exactly once; source IO thread, not Compose.
        next.record?.takeIf { next.status == TimeSlipStatus.COMPLETED && it.measurementQuality != MeasurementQuality.INVALID }?.let(save)
        state.value = next
    }

    @Synchronized
    fun expire(nowNanos: Long) {
        if (state.value.active && nowNanos - lastNanos > MAX_GAP_NANOS) {
            state.value = engine.telemetryInterrupted()
        }
    }

    @Synchronized fun cancel() { state.value = engine.cancel() }
    @Synchronized fun connectionLost() { state.value = engine.connectionLost() }
    @Synchronized fun interrupt() { state.value = engine.telemetryInterrupted() }
    @Synchronized fun reset() { if (!state.value.active) state.value = engine.reset() }

    companion object {
        // Same gap boundary as the existing engine; live runs cannot bridge a missing interval.
        const val MAX_GAP_NANOS = 1_500_000_000L
    }
}
