package com.idm.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedTrackerTest {

    @Test
    fun speed_menjumlahkanSampelDanResetMengembalikanNol() {
        val tracker = SpeedTracker()
        tracker.add(1_024)
        tracker.add(2_048)
        assertTrue(tracker.speed() > 0L)
        tracker.reset()
        assertEquals(0L, tracker.speed())
    }
}
