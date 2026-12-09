package com.nowtuneup.app.feature.live

/** Uses observed timestamps, not fabricated/interpolated samples. 0 means the entire retained buffer. */
internal fun telemetryWindow(samples: List<TelemetrySample>, seconds: Int): List<TelemetrySample> {
    if (seconds <= 0 || samples.isEmpty()) return samples
    val latest = samples.maxOf { it.sourceTimeNanos }
    val cutoff = latest - seconds.toLong() * 1_000_000_000L
    return samples.filter { it.sourceTimeNanos >= cutoff }
}
