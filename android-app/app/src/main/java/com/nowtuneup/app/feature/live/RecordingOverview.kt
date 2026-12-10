package com.nowtuneup.app.feature.live

/** Overview retains measured extrema, first and last points per time bucket, not interpolated values. */
internal data class RecordedPoint(val timeNanos: Long, val value: Double, val segment: Int)
internal data class RecordedSignal(
    val pid: Int, val name: String, val unit: String,
    val totalCount: Int, val validCount: Int,
    val minimum: Double?, val maximum: Double?, val average: Double?,
    val points: List<RecordedPoint>,
)
internal data class RecordingOverview(
    val dataSource: String, val totalSamples: Int, val firstNanos: Long,
    val lastNanos: Long, val signals: List<RecordedSignal>,
) {
    val spanNanos: Long get() = (lastNanos - firstNanos).coerceAtLeast(0L)
}

private const val OVERVIEW_BUCKETS = 256
private const val MAX_SIGNALS = 256
private const val GAP_NANOS = 1_500_000_000L

private class Bucket {
    var first: RecordedPoint? = null
    var last: RecordedPoint? = null
    var min: RecordedPoint? = null
    var max: RecordedPoint? = null
    fun add(p: RecordedPoint) {
        if (first == null) first = p
        last = p
        if (min == null || p.value < min!!.value) min = p
        if (max == null || p.value > max!!.value) max = p
    }
    fun points() = listOfNotNull(first, min, max, last).distinct().sortedBy { it.timeNanos }
}

private class SignalBuilder(private val pid: Int, private val name: String, private val unit: String) {
    private val buckets = arrayOfNulls<Bucket>(OVERVIEW_BUCKETS)
    private var count = 0
    private var validCount = 0
    private var min = Double.POSITIVE_INFINITY
    private var max = Double.NEGATIVE_INFINITY
    private var sum = 0.0
    private var prior: Long? = null
    private var segment = 0
    fun accept(sample: TelemetrySample, first: Long, span: Long) {
        count++
        val v = sample.value?.takeIf { it.isFinite() && sample.quality == SampleQuality.VALID }
        if (v == null) {
            prior = null
            segment++
            return
        }
        prior?.let { if (sample.sourceTimeNanos <= it || sample.sourceTimeNanos - it > GAP_NANOS) segment++ }
        prior = sample.sourceTimeNanos
        validCount++
        min = minOf(min, v)
        max = maxOf(max, v)
        sum += v
        val index = (((sample.sourceTimeNanos - first).toDouble() / span.coerceAtLeast(1L)) * OVERVIEW_BUCKETS)
            .toInt().coerceIn(0, OVERVIEW_BUCKETS - 1)
        val bucket = buckets[index] ?: Bucket().also { buckets[index] = it }
        bucket.add(RecordedPoint(sample.sourceTimeNanos, v, segment))
    }
    fun build(): RecordedSignal = RecordedSignal(pid, name, unit, count, validCount,
        min.takeIf { validCount > 0 }, max.takeIf { validCount > 0 },
        (sum / validCount.coerceAtLeast(1)).takeIf { validCount > 0 },
        buckets.filterNotNull().flatMap { it.points() }.sortedBy { it.timeNanos })
}

/** Two sequential passes over committed chunks. No mixed-unit axes, no live snapshots, no full-session allocation. */
internal fun recordingOverview(source: String, expectedCount: Int,
    read: ((TelemetrySample) -> Unit) -> Unit): RecordingOverview {
    require(expectedCount in 1..RecordingLimits.MAX_SAMPLES)
    var first = Long.MAX_VALUE
    var last = Long.MIN_VALUE
    var count = 0
    read { sample ->
        check(++count <= expectedCount) { "Unexpected recording samples" }
        first = minOf(first, sample.sourceTimeNanos)
        last = maxOf(last, sample.sourceTimeNanos)
    }
    check(count == expectedCount) { "Recording sample count mismatch" }
    val builders = linkedMapOf<Int, SignalBuilder>()
    count = 0
    read { sample ->
        check(++count <= expectedCount) { "Unexpected recording samples" }
        val builder = builders.getOrPut(sample.pid) {
            check(builders.size < MAX_SIGNALS) { "Too many recorded signals" }
            SignalBuilder(sample.pid, sample.name, sample.unit)
        }
        builder.accept(sample, first, last - first)
    }
    check(count == expectedCount) { "Recording sample count mismatch" }
    return RecordingOverview(source, count, first, last, builders.values.map { it.build() }.sortedBy { it.name })
}
