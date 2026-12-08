package com.nowtuneup.app.data.obd.session

import com.nowtuneup.app.data.obd.polling.PollingSlot
import com.nowtuneup.app.data.obd.polling.PollingGroup

/** Maintain the existing 2 speed : 1 RPM policy, never insert recording/alert PIDs. */
internal class TimeSlipPollingSchedule {
    private var index = 0
    fun reset() { index = 0 }
    fun next(supported: Set<Int>): PollingSlot? {
        if (0x0D !in supported) return null
        val pid = if (0x0C in supported && index == 2) 0x0C else 0x0D
        index = (index + 1) % 3
        return PollingSlot(pid, PollingGroup.FAST)
    }
}
