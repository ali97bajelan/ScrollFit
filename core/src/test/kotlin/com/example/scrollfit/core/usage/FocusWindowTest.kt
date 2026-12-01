package com.example.scrollfit.core.usage

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class FocusWindowTest {
    private fun instant(value: String) = Instant.parse(value)

    @Test fun normalAndOvernightBoundaries() {
        val normal = FocusWindow(setOf(DayOfWeek.MONDAY), 9 * 60, 17 * 60)
        assertFalse(normal.isActive(instant("2026-11-30T08:59:59Z"), ZoneOffset.UTC))
        assertTrue(normal.isActive(instant("2026-11-30T09:00:00Z"), ZoneOffset.UTC))
        assertFalse(normal.isActive(instant("2026-11-30T17:00:00Z"), ZoneOffset.UTC))
        assertEquals(instant("2026-11-30T17:00:00Z"),
            normal.nextTransition(instant("2026-11-30T09:00:00Z"), ZoneOffset.UTC))

        val overnight = FocusWindow(setOf(DayOfWeek.MONDAY), 22 * 60, 2 * 60)
        assertTrue(overnight.isActive(instant("2026-12-01T01:59:59Z"), ZoneOffset.UTC))
        assertFalse(overnight.isActive(instant("2026-12-01T02:00:00Z"), ZoneOffset.UTC))
        assertFalse(overnight.isActive(instant("2026-12-02T01:00:00Z"), ZoneOffset.UTC))
    }

    @Test fun gapAndOverlapUseActualWallMinutes() {
        val zone = ZoneId.of("America/New_York")
        val gap = FocusWindow(setOf(DayOfWeek.SUNDAY), 150, 210)
        assertEquals(instant("2026-03-08T07:00:00Z"),
            gap.nextTransition(instant("2026-03-08T06:59:00Z"), zone))
        val overlap = FocusWindow(setOf(DayOfWeek.SUNDAY), 90, 105)
        assertTrue(overlap.isActive(instant("2026-11-01T05:30:00Z"), zone))
        assertTrue(overlap.isActive(instant("2026-11-01T06:30:00Z"), zone))
        assertEquals(instant("2026-11-01T06:30:00Z"),
            overlap.nextTransition(instant("2026-11-01T05:45:00Z"), zone))
    }

    @Test fun zoneIsSuppliedForEachDecision() {
        val window = FocusWindow(setOf(DayOfWeek.MONDAY), 9 * 60, 10 * 60)
        val now = instant("2026-11-30T09:30:00Z")
        assertTrue(window.isActive(now, ZoneOffset.UTC))
        assertFalse(window.isActive(now, ZoneId.of("America/New_York")))
    }

    @Test fun invalidSettingsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { FocusWindow(emptySet(), 1, 2) }
        assertThrows(IllegalArgumentException::class.java) { FocusWindow(setOf(DayOfWeek.MONDAY), 1, 1) }
        assertThrows(IllegalArgumentException::class.java) { FocusWindow(setOf(DayOfWeek.MONDAY), -1, 2) }
        assertThrows(IllegalArgumentException::class.java) { FocusWindow(setOf(DayOfWeek.MONDAY), 1, 1440) }
    }
}
