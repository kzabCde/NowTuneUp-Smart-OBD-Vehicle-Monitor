package com.nowtuneup.app.data.obd.session

import com.nowtuneup.app.data.obd.command.CommandAttempt
import com.nowtuneup.app.data.obd.command.CommandOutcome
import org.junit.Assert.*
import org.junit.Test

class PollingStatisticsTest {
    private fun response(latency: Double, retry: Boolean = false) = CommandAttempt(true, retry, latency, CommandOutcome.RESPONSE)
    @Test fun countsAndRatesAreMeasuredSeparately() {
        val tracker = PollingStatisticsTracker()
        tracker.policy(setOf(12,13), false, 0)
        assertNull(tracker.snapshot(0,true).successRate)
        tracker.slotStarted(12, 0)
        tracker.attempt(12,response(20.0),20); tracker.parsed(12,20); tracker.slotFinished(50)
        tracker.slotStarted(13,50)
        tracker.attempt(13,response(40.0),90); tracker.parsed(13,90); tracker.slotFinished(100)
        tracker.attempt(12,CommandAttempt(true,false,null,CommandOutcome.TIMEOUT),300)
        tracker.attempt(12,response(100.0,true),400); tracker.parseError()
        val s=tracker.snapshot(1000,true)
        assertEquals(4.0,s.commandsPerSecond!!,0.0)
        assertEquals(2.0,s.responsesPerSecond!!,0.0)
        assertEquals(0.5,s.successRate!!,0.0)
        assertEquals(100.0,s.p95LatencyMillis!!,0.0)
        assertEquals(100.0,s.averageRoundMillis!!,0.0)
        assertEquals(1L,s.timeouts); assertEquals(1L,s.errors); assertEquals(1L,s.retries)
        assertEquals(1.0,s.pids.first().samplingHz!!,0.0)
        assertEquals(980L,s.pids.first().lastUpdateAgeMillis!!)
    }
    @Test fun policyChangesDiscardPartialRoundsAndExpireRollingWindow() {
        val tracker=PollingStatisticsTracker()
        tracker.policy(setOf(12,13),false,0)
        tracker.slotStarted(12,0)
        tracker.attempt(12,response(20.0),20); tracker.parsed(12,20)
        tracker.policy(setOf(13),true,50)
        tracker.slotStarted(13,50); tracker.slotFinished(100)
        val s=tracker.snapshot(11000,true)
        assertNull(s.averageRoundMillis); assertNull(s.averageLatencyMillis)
        assertEquals(0.0,s.commandsPerSecond!!,0.0)
        assertEquals(1L,s.transmitted)
        assertNull(tracker.snapshot(11000,false).commandsPerSecond)
        tracker.reset()
        assertEquals(0L,tracker.snapshot(12000,true).transmitted)
    }
    @Test fun failedWriteAndCancellationAreNotSuccessfulTransmissions() {
        val tracker=PollingStatisticsTracker()
        tracker.policy(setOf(12),false,0)
        tracker.attempt(12,CommandAttempt(false,false,null,CommandOutcome.ERROR),10)
        tracker.attempt(12,CommandAttempt(true,false,null,CommandOutcome.CANCELLED),20)
        val s=tracker.snapshot(1000,true)
        assertEquals(1L,s.transmitted); assertEquals(1L,s.cancelled)
        assertEquals(1L,s.errors); assertEquals(0.0,s.successRate!!,0.0)
        assertNull(s.p95LatencyMillis)
    }
}
