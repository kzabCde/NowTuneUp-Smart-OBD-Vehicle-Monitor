package com.nowtuneup.app.data.obd.polling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PidPollingSchedulerTest {
    @Test
    fun pollsOnlySupportedPids() {
        val supported = setOf(0x0C, 0x0D, 0x05, 0x42)
        val scheduler = PidPollingScheduler(supported, setOf(0x0C, 0x42, 0x99))
        assertEquals(listOf(0x0C, 0x42), scheduler.snapshot().map { it.pid })
        assertFalse(scheduler.isEmpty())
    }

    @Test
    fun demandLimitsPollingToVisibleWidgetPids() {
        val supported = setOf(0x0C, 0x0D, 0x05, 0x0B, 0x42)
        val scheduler = PidPollingScheduler(supported, setOf(0x0C, 0x05))
        assertEquals(listOf(0x05, 0x0C), scheduler.snapshot().map { it.pid })
    }

    @Test
    fun demandCanChangeWithoutRecreatingScheduler() {
        val scheduler = PidPollingScheduler(setOf(0x0C, 0x0D, 0x05, 0x42), setOf(0x0C))
        assertEquals(0x0C, scheduler.next()?.pid)
        scheduler.updateDemand(setOf(0x0D, 0x42))
        assertEquals(listOf(0x0D, 0x42), scheduler.snapshot().map { it.pid })
        assertEquals(0x0D, scheduler.next()?.pid)
        assertEquals(0x42, scheduler.next()?.pid)
    }

    @Test
    fun unsupportedAndEmptyDemandDoNotPollUnrequestedCorePids() {
        val scheduler = PidPollingScheduler(setOf(0x0C, 0x0D, 0x05), setOf(0x99))
        assertTrue(scheduler.isEmpty())
        assertEquals(null, scheduler.next())
        scheduler.updateDemand(emptySet())
        assertTrue(scheduler.isEmpty())
        assertEquals(null, scheduler.next())
        scheduler.updateDemand(null)
        assertEquals(listOf(0x05, 0x0C, 0x0D), scheduler.snapshot().map { it.pid })
    }

    @Test
    fun everyStableRoundContainsEachPhysicalPidExactlyOnce() {
        for (count in listOf(0, 1, 3, 5, 10, 20, 30, 50)) {
            val supported = (1..count).reversed().toSet()
            val scheduler = PidPollingScheduler(supported)
            val expected = supported.sorted()
            assertEquals(expected, scheduler.snapshot().map { it.pid })
            repeat(10) {
                assertEquals(expected, List(count) { scheduler.next()?.pid })
            }
            if (count == 0) assertEquals(null, scheduler.next())
        }
    }

    @Test
    fun formerPriorityGroupsHaveEqualFrequencyButRetainTimeoutMetadata() {
        val scheduler = PidPollingScheduler(setOf(0x0C, 0x05, 0x42))
        val expected = listOf(
            PollingSlot(0x05, PollingGroup.NORMAL),
            PollingSlot(0x0C, PollingGroup.FAST),
            PollingSlot(0x42, PollingGroup.SLOW),
        )
        assertEquals(expected, scheduler.snapshot())
        assertEquals(List(4) { expected }.flatten(), List(12) { scheduler.next() })
    }

    @Test
    fun repeatedDemandChangesDoNotStarveContinuouslyRequestedPids() {
        val core = setOf(0x05, 0x0C, 0x42)
        val scheduler = PidPollingScheduler(core + 0x0D, core)
        val observations = List(120) { i ->
            scheduler.updateDemand(if (i % 2 == 0) core + 0x0D else core)
            scheduler.next()?.pid
        }
        // In this four-PID universe every four consecutive selections include all
        // three continuously demanded PIDs, despite changes before every selection.
        assertTrue(observations.windowed(4).all { it.containsAll(core) })
    }

    @Test
    fun unchangedDemandPreservesCursorAndMembershipChangesDoNotResetIt() {
        val supported = setOf(0x05, 0x0C, 0x0D, 0x42)
        val scheduler = PidPollingScheduler(supported, setOf(0x05, 0x0C, 0x42))
        assertEquals(0x05, scheduler.next()?.pid)
        scheduler.updateDemand(setOf(0x42, 0x05, 0x0C))
        assertEquals(0x0C, scheduler.next()?.pid)
        scheduler.updateDemand(supported)
        assertEquals(0x0D, scheduler.next()?.pid)
        scheduler.updateDemand(setOf(0x05, 0x42))
        assertEquals(0x42, scheduler.next()?.pid)
        assertEquals(0x05, scheduler.next()?.pid)
    }

    @Test
    fun emptySupportSetDoesNotProduceRequests() {
        val scheduler = PidPollingScheduler(emptySet())
        assertTrue(scheduler.isEmpty())
        assertEquals(null, scheduler.next())
    }

    @Test
    fun mutableInputSetsCannotChangeSchedulerWithoutUpdateDemand() {
        val supported = mutableSetOf(0x05, 0x0C, 0x42)
        val demand = mutableSetOf(0x05, 0x0C)
        val scheduler = PidPollingScheduler(supported, demand)
        demand.add(0x42)
        supported.add(0x99)
        assertEquals(listOf(0x05, 0x0C), scheduler.snapshot().map { it.pid })
        scheduler.updateDemand(demand + 0x99)
        assertEquals(listOf(0x05, 0x0C, 0x42), scheduler.snapshot().map { it.pid })
    }
}
