package com.nowtuneup.app.data.obd.session

import com.nowtuneup.app.domain.model.ReadingStats
import com.nowtuneup.app.domain.model.VehicleReading
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Source-side min/max; UI snapshot conflation cannot erase a brief observed peak. */
internal class SourceReadingStats {
    private val state = MutableStateFlow<Map<Int, ReadingStats>>(emptyMap())
    val values = state.asStateFlow()

    @Synchronized
    fun record(reading: VehicleReading) {
        val value = reading.value?.takeIf { it.isFinite() && reading.supported } ?: return
        val previous = state.value[reading.pid]
        val next = ReadingStats(
            minimum = previous?.minimum?.let { minOf(it, value) } ?: value,
            maximum = previous?.maximum?.let { maxOf(it, value) } ?: value,
            peak = null,
            updatedAt = reading.updatedAt,
        )
        if (previous != next) state.value = state.value + (reading.pid to next)
    }

    @Synchronized fun reset() { state.value = emptyMap() }
}

data class SpeedObservation(
    val sample: ObdSpeedSample,
    val rpm: VehicleReading?,
    val throttle: VehicleReading?,
)
