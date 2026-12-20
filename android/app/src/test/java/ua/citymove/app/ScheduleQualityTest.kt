package ua.citymove.app

import org.junit.Assert.assertEquals
import org.junit.Test

class ScheduleQualityTest {
    @Test fun completeRequiresExactTimesAtEveryListedStop() {
        assertEquals(ScheduleQuality.COMPLETE, classifyScheduleQuality(10, 10, false))
        assertEquals(ScheduleQuality.PARTIAL, classifyScheduleQuality(10, 9, false))
        assertEquals(ScheduleQuality.PARTIAL, classifyScheduleQuality(10, 0, true))
        assertEquals(ScheduleQuality.MISSING, classifyScheduleQuality(10, 0, false))
        assertEquals(ScheduleQuality.MISSING, classifyScheduleQuality(0, 0, false))
    }

    @Test fun headwayRangesAreOrderedChronologically() {
        assertEquals("3:30–4:30", formatHeadwayRange("4:30-3:30"))
        assertEquals("10:00–10:15", formatHeadwayRange("10:15 - 10:00"))
        assertEquals("—", formatHeadwayRange("—"))
    }
}
