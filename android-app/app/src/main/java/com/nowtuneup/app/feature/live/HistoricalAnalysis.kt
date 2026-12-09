package com.nowtuneup.app.feature.live

internal const val HISTORY_PAGE_SIZE = 2_000

internal data class HistoricalPage(
    val dataSource: String,
    val totalSamples: Int,
    val pageIndex: Int,
    val samples: List<TelemetrySample>,
    val sessionFirstNanos: Long,
    val sessionLastNanos: Long,
) {
    val pageCount: Int get() = ((totalSamples + HISTORY_PAGE_SIZE - 1) / HISTORY_PAGE_SIZE).coerceAtLeast(1)
}

/** One pass, bounded memory. Source order is retained for pagination; the chart sorts per PID. */
internal fun historicalPage(
    pageIndex: Int, source: String, expectedCount: Int,
    read: ((TelemetrySample) -> Unit) -> Unit,
): HistoricalPage {
    require(pageIndex >= 0 && expectedCount in 1..RecordingLimits.MAX_SAMPLES)
    require(pageIndex < (expectedCount + HISTORY_PAGE_SIZE - 1) / HISTORY_PAGE_SIZE)
    val begin = pageIndex * HISTORY_PAGE_SIZE
    val selected = ArrayList<TelemetrySample>(HISTORY_PAGE_SIZE)
    var count = 0
    var first = Long.MAX_VALUE
    var last = Long.MIN_VALUE
    read { sample ->
        check(count < expectedCount) { "Recording contains unexpected samples" }
        first = minOf(first, sample.sourceTimeNanos)
        last = maxOf(last, sample.sourceTimeNanos)
        if (count in begin until begin + HISTORY_PAGE_SIZE) selected.add(sample)
        count++
    }
    check(count == expectedCount) { "Recording sample count mismatch" }
    return HistoricalPage(source, count, pageIndex, selected, first, last)
}

internal data class HistoricalViewport(val first: Long, val last: Long) {
    val span: Long get() = (last - first).coerceAtLeast(1L)
}

internal fun historicalViewport(samples: List<TelemetrySample>, zoom: Int, pan: Float): HistoricalViewport {
    val first = samples.minOfOrNull { it.sourceTimeNanos } ?: 0L
    val last = samples.maxOfOrNull { it.sourceTimeNanos } ?: first
    val full = (last - first).coerceAtLeast(0L)
    val width = full / zoom.coerceIn(1, 64)
    val start = first + ((full - width) * pan.coerceIn(0f, 1f).toDouble()).toLong()
    return HistoricalViewport(start, start + width)
}

internal fun historicalValueAt(samples: List<TelemetrySample>, time: Long): TelemetrySample? =
    samples.minByOrNull { kotlin.math.abs(it.sourceTimeNanos - time) }
        ?.takeIf { kotlin.math.abs(it.sourceTimeNanos - time) <= 1_500_000_000L &&
            it.quality == SampleQuality.VALID && it.value?.isFinite() == true }

internal fun replayCursor(cursor: Double, elapsedNanos: Long, span: Long, speed: Int): Double =
    (cursor + elapsedNanos.coerceAtLeast(0L).toDouble() * speed / span.coerceAtLeast(1L)).coerceIn(0.0, 1.0)
