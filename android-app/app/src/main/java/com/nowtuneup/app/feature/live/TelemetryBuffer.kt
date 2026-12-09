package com.nowtuneup.app.feature.live

import com.nowtuneup.app.domain.model.VehicleReading
import com.nowtuneup.app.domain.model.TelemetryFreshness

/** Invalid events carry no numerical value. Times are from the source monotonic clock. */
enum class SampleQuality { VALID, INVALID, DISCONNECTED }
data class TelemetrySample(
    val recordingId: String,
    val sourceTimeNanos: Long,
    val sourceTimestampMillis: Long,
    val pid: Int,
    val name: String,
    val value: Double?,
    val unit: String,
    val quality: SampleQuality,
)
data class TelemetryRecording(
    val id: String,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val samples: List<TelemetrySample>,
    val stopReason: String = "Stopped by user",
    val dataSource: String = "OBD",
    val totalSampleCount: Int = samples.size,
)

/** Collection depends on source updates, never frame rendering. Duplicate/delayed responses are rejected. */
class TelemetryBuffer(val capacity: Int = 20_000, private val rolling: Boolean = true, private val retainSamples: Boolean = true) {
    init { require(capacity > 0) }
    private val samples = ArrayDeque<TelemetrySample>()
    private val latestTime = mutableMapOf<Int, Long>()
    private val latestReading = mutableMapOf<Int, VehicleReading>()
    private var disconnected = false
    var rejected = 0; private set
    val size get() = samples.size
    fun clear() { samples.clear(); latestTime.clear(); latestReading.clear(); disconnected = false; rejected = 0 }
    fun accept(readings: List<VehicleReading>, connected: Boolean, nowNanos: Long,
        nowMillis: Long, recordingId: String): List<TelemetrySample> {
        val accepted = mutableListOf<TelemetrySample>()
        if (!connected) {
            if (!disconnected) latestReading.values.forEach { reading ->
                accepted += TelemetrySample(recordingId, nowNanos, nowMillis, reading.pid, reading.name, null, reading.unit, SampleQuality.DISCONNECTED)
                latestTime[reading.pid] = maxOf(latestTime[reading.pid] ?: 0, nowNanos)
            }
            disconnected = true
        } else {
            disconnected = false
            readings.forEach { reading ->
                val time = reading.sourceTimeNanos ?: return@forEach
                if (time <= (latestTime[reading.pid] ?: 0L)) return@forEach
                val maxAgeNanos = if (reading.freshnessSources.isEmpty()) 3_000_000_000L else
                    TelemetryFreshness.MAX_LEARNED_INTERVAL_MILLIS * 3_000_000L
                if (time <= 0 || time > nowNanos || nowNanos - time > maxAgeNanos) { rejected++; return@forEach }
                latestTime[reading.pid] = time
                latestReading[reading.pid] = reading
                val valid = reading.supported && reading.value?.isFinite() == true
                accepted += TelemetrySample(recordingId, time, reading.updatedAt, reading.pid, reading.name,
                    reading.value.takeIf { valid }, reading.unit, if (valid) SampleQuality.VALID else SampleQuality.INVALID)
            }
        }
        if (!retainSamples) return accepted
        val retained = if (rolling) accepted else accepted.take((capacity - samples.size).coerceAtLeast(0))
        retained.forEach { samples.addLast(it); while(samples.size > capacity) samples.removeFirst() }
        return retained
    }
    fun snapshot(): List<TelemetrySample> = samples.toList()
}

internal const val TELEMETRY_CSV_HEADER = "recording_id,source_timestamp_ms,source_elapsed_nanos,pid,name,value,unit,quality"

internal fun telemetryCsvRow(s: TelemetrySample): String {
    fun quote(value: String) = "\"" + value.replace("\"", "\"\"") + "\""
    return listOf(quote(s.recordingId), s.sourceTimestampMillis, s.sourceTimeNanos,
        s.pid, quote(s.name), s.value?.toString().orEmpty(), quote(s.unit), s.quality).joinToString(",")
}

fun telemetryCsv(recording: TelemetryRecording): String = buildString {
    appendLine(TELEMETRY_CSV_HEADER)
    recording.samples.forEach { appendLine(telemetryCsvRow(it)) }
}
