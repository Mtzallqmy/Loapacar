package com.masalik.yemen.ui.components

import org.junit.Assert.*
import org.junit.Test

class DashboardRangeTest {
    @Test fun rangeIsUnknownOnAShortTrip() {
        assertNull(dashboardRangeKm(0.5f, 0.2f, 60f))
        assertNull(dashboardRangeKm(0f, 5f, 60f))
    }

    @Test fun rangeFollowsMeasuredConsumption() {
        // 1 L over 10 km = 10 km/L, 40 L left -> 400 km
        assertEquals(400f, dashboardRangeKm(1f, 10f, 40f)!!, 0.01f)
        assertEquals(0f, dashboardRangeKm(1f, 10f, -3f)!!, 0.01f)
    }
}
