package com.nowtuneup.app.ui.screens

import org.junit.Assert.*
import org.junit.Test

class PickerRgbTest {
    @Test fun opaqueColorsRoundTripExactly() {
        listOf(0xFF000000L, 0xFFFFFFFFL, 0xFF227BD2L, 0xFF171A20L).forEach {
            assertEquals(it, PickerRgb.fromArgb(it).toArgb())
        }
        assertEquals(PickerRgb(34, 123, 210), PickerRgb.fromArgb(0xFF227BD2L))
    }

    @Test fun channelBoundsNeverIntroduceTransparency() {
        assertEquals(0xFF00FF00L, PickerRgb(-5, 300, 0).toArgb())
        assertEquals(0xFFFFFFFFL, PickerRgb(255, 255, 255).toArgb())
    }
}
