package com.nowtuneup.app.data.obd.session

import org.junit.Assert.assertEquals
import org.junit.Test

class CommandPacingTest {
    private val healthy = AdapterHealthState(grade = AdapterHealthGrade.GOOD, recommendedMode = AdaptivePollingMode.FAST)
    @Test fun healthyStandardPollingHasNoFixedDelay() {
        for (elapsed in listOf(0L, 10L, 25L, 50L, 100L, 250L)) {
            assertEquals(0L, CommandPacing.remainingDelayMillis(elapsed, 500L, healthy, false, true))
        }
    }
    @Test fun slowPreferenceAndUnprovenAdapterKeepConservativePacing() {
        assertEquals(110L, CommandPacing.remainingDelayMillis(10L, 1000L, healthy, false, true))
        assertEquals(70L, CommandPacing.remainingDelayMillis(10L, 500L, AdapterHealthState(), false, true))
    }
    @Test fun failureAndDegradedAdapterRetainBackoff() {
        assertEquals(130L, CommandPacing.remainingDelayMillis(10L, 500L, healthy, false, false))
        val poor = AdapterHealthState(grade = AdapterHealthGrade.POOR, recommendedMode = AdaptivePollingMode.STABLE)
        assertEquals(130L, CommandPacing.remainingDelayMillis(10L, 500L, poor, false, true))
        assertEquals(0L, CommandPacing.remainingDelayMillis(250L, 500L, poor, false, true))
    }
    @Test fun performanceKeepsExistingPacing() {
        assertEquals(35L, CommandPacing.remainingDelayMillis(10L, 500L, healthy, true, true))
        assertEquals(65L, CommandPacing.remainingDelayMillis(10L, 500L, AdapterHealthState(), true, true))
    }
}
