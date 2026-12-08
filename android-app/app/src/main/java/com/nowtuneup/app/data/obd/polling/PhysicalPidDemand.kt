package com.nowtuneup.app.data.obd.polling

import com.nowtuneup.app.data.obd.pid.DerivedPids
import com.nowtuneup.app.data.obd.pid.StandardPids

/** Resolves logical demand once per change, against the session's discovered physical catalog. */
internal object PhysicalPidDemand {
    fun resolve(requested: Set<Int>?, pollable: Set<Int>): Set<Int> {
        if (requested == null) return pollable.toSet()
        val result = requested.intersect(pollable).toMutableSet()
        // A boost gauge requires both physical pressure sources. RPM is optional
        // input for the existing key-on/engine-off calibration, not a pressure source.
        if (DerivedPids.TURBO_PRESSURE in requested &&
            DerivedPids.MAP in pollable && DerivedPids.BAROMETRIC_PRESSURE in pollable
        ) {
            result += DerivedPids.MAP
            result += DerivedPids.BAROMETRIC_PRESSURE
            if (StandardPids.ENGINE_RPM in pollable) result += StandardPids.ENGINE_RPM
        }
        return result
    }
}
