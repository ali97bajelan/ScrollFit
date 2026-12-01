package com.example.scrollfit.platform.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.scrollfit.core.usage.FocusWindow
import java.time.DayOfWeek
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FocusWindowCodecTest {
    @Test fun roundTripPreservesEachTarget() {
        val windows = mapOf(
            "example.first" to FocusWindow(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), 540, 1020),
            "example.second" to FocusWindow(setOf(DayOfWeek.SUNDAY), 1380, 60),
        )
        assertEquals(windows, FocusWindowCodec.decode(FocusWindowCodec.encode(windows)))
        assertEquals(emptyMap<String, FocusWindow>(), FocusWindowCodec.decode(FocusWindowCodec.encode(emptyMap())))
    }

    @Test fun rejectsUnknownVersionAndInvalidWindow() {
        assertThrows(IllegalArgumentException::class.java) {
            FocusWindowCodec.decode("""{"version":2,"windows":[]}""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            FocusWindowCodec.decode("""{"version":1,"windows":[{"package":"app","days":[],"start":1,"end":2}]}""")
        }
    }
}
