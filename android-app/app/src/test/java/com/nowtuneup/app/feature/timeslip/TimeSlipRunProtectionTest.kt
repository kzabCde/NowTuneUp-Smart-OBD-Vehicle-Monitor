package com.nowtuneup.app.feature.timeslip

import com.nowtuneup.app.data.obd.session.TimeSlipPollingSchedule
import com.nowtuneup.app.data.obd.polling.PidPollingScheduler
import org.junit.Assert.*
import org.junit.Test

class TimeSlipRunProtectionTest {
    private fun sample(ms: Long, speed: Double) = TimeSlipTelemetrySample(
        timeNanos = ms * 1_000_000, wallClockMillis = ms, obdSpeedKmh = speed, transportLatencyMillis = 50,
    )

    @Test fun speedPriorityRetainsTwoSpeedSlotsAndDoesNotInsertOtherDemand() {
        val schedule = TimeSlipPollingSchedule()
        val supported = setOf(5, 12, 13, 17, 66)
        assertEquals(listOf(13,13,12,13,13,12), List(6) { schedule.next(supported)?.pid })
        schedule.reset()
        assertEquals(13, schedule.next(supported)?.pid)
        assertEquals(List(6) { 13 }, List(6) { schedule.next(setOf(13,5))?.pid })
        assertNull(schedule.next(setOf(12,5)))
        val standard = PidPollingScheduler(supported)
        assertEquals(supported.sorted(), List(supported.size) { standard.next()?.pid })
    }

    @Test fun standingTargetsAllDistanceSplitsAndRolloutUseSourceTime() {
        for (target in DistanceTarget.entries) {
            for (rollout in listOf(false, true)) {
                val saved = mutableListOf<TimeSlipRecord>()
                val run = TimeSlipRunController { saved += it }
                assertTrue(run.arm(TimeSlipConfig(selectedDistanceTarget = target, oneFootRollout = rollout), sample(1000,0.0), 1_000_000_000))
                for (i in 1..10) run.ingest(sample(1000 + i * 100L, 0.0))
                for (i in 1..1000) {
                    run.ingest(sample(2000 + i * 100L, minOf(i * 3.0, 120.0)))
                    if (!run.snapshot.value.active) break
                }
                assertEquals(TimeSlipStatus.COMPLETED, run.snapshot.value.status)
                val record = saved.single()
                assertEquals(target.meters, record.totalDistanceMeters, 0.0001)
                assertEquals(DistanceTarget.entries.filter { it.meters <= target.meters }, record.distanceSplits.map { it.target })
                assertTrue(record.elapsedMillis > 0)
                assertEquals(rollout, record.oneFootRolloutEnabled)
                if (rollout) assertTrue(record.rolloutMillis > 0)
                run.ingest(sample(200_000, 120.0))
                assertEquals(1, saved.size)
            }
        }
    }

    @Test fun rollingAndRepeatedRunsDoNotRequireUiCollectors() {
        val saved = mutableListOf<TimeSlipRecord>()
        val run = TimeSlipRunController { saved += it }
        val config = TimeSlipConfig(mode = PerformanceMode.ROLLING_START, selectedDistanceTarget = null,
            rollingStartKmh = 60.0, rollingTargetKmh = 100.0)
        repeat(2) { index ->
            val t = 1000L + index * 10_000L
            assertTrue(run.arm(config, sample(t,50.0), t * 1_000_000))
            run.ingest(sample(t+1000,70.0))
            run.ingest(sample(t+2000,90.0))
            run.ingest(sample(t+2500,100.0))
            assertEquals(TimeSlipStatus.COMPLETED,run.snapshot.value.status)
            assertEquals(2000L,saved.last().elapsedMillis)
        }
        assertEquals(2,saved.size)
        assertNotEquals(saved.first().id,saved.last().id)
    }

    @Test fun cancellationLossStaleArmAndSilentGapCannotSaveResult() {
        val saved = mutableListOf<TimeSlipRecord>()
        val run = TimeSlipRunController { saved += it }
        val config = TimeSlipConfig(selectedDistanceTarget = null)
        assertFalse(run.arm(config,sample(1000,0.0),3_000_000_000))
        assertTrue(run.arm(config,sample(4000,0.0),4_000_000_000))
        run.cancel()
        assertEquals(TimeSlipStatus.CANCELLED,run.snapshot.value.status)
        assertTrue(run.arm(config,sample(5000,0.0),5_000_000_000))
        run.connectionLost()
        assertEquals(TimeSlipStatus.CONNECTION_LOST,run.snapshot.value.status)
        assertTrue(run.arm(config,sample(6000,0.0),6_000_000_000))
        run.expire(7_500_000_001)
        assertEquals(TimeSlipStatus.INVALID_RUN,run.snapshot.value.status)
        assertTrue(run.arm(config,sample(8000,0.0),8_000_000_000))
        run.ingest(sample(10000,100.0))
        assertEquals(TimeSlipStatus.INVALID_RUN,run.snapshot.value.status)
        assertTrue(saved.isEmpty())
    }

    @Test fun duplicateAndPreArmSamplesDoNotAdvanceMeasurement() {
        val run = TimeSlipRunController { error("must not save") }
        assertTrue(run.arm(TimeSlipConfig(),sample(1000,0.0),1_000_000_000))
        run.ingest(sample(999,100.0))
        run.ingest(sample(1000,100.0))
        assertEquals(0,run.snapshot.value.sampleCount)
        run.ingest(sample(1100,0.0))
        assertEquals(1,run.snapshot.value.sampleCount)
        run.interrupt()
        assertEquals(TimeSlipStatus.INVALID_RUN,run.snapshot.value.status)
    }
}
