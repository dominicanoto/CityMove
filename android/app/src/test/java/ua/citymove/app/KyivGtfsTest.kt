package ua.citymove.app

import java.time.LocalDate
import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test

class KyivGtfsTest {
    @Test fun calendarHonorsWeekdaysAndExceptions() {
        val service = GtfsService(31, "20261220", "20261231", mapOf("20261221" to 2, "20261220" to 1))
        assertTrue(service.active(LocalDate.parse("2026-12-20")))
        assertFalse(service.active(LocalDate.parse("2026-12-21")))
        assertTrue(service.active(LocalDate.parse("2026-12-22")))
        assertFalse(service.active(LocalDate.parse("2027-01-01")))
    }
    @Test fun afterMidnightTripBelongsToPreviousServiceDate() {
        val now = ZonedDateTime.parse("2026-12-21T00:10:00+02:00[Europe/Kyiv]")
        val schedule = RouteSchedule(ScheduleKey("A - B", "2026-12-20", "", "", ""),
            listOf(StopTime("A", listOf("24:25"))))
        assertEquals(ScheduledNext(15, 0, "00:25"), nextGroundScheduled(listOf(schedule), "A", now, 0))
    }
    @Test fun indexedLookupHandlesRepeatedStopNames() {
        val now = ZonedDateTime.parse("2026-12-21T08:00:00+02:00[Europe/Kyiv]")
        val schedule = RouteSchedule(ScheduleKey("A - A", "2026-12-21", "", "", ""),
            listOf(StopTime("A", listOf("08:05")), StopTime("B", emptyList()), StopTime("A", listOf("08:20"))))
        assertEquals(ScheduledNext(20, 0, "08:20"), nextGroundScheduled(listOf(schedule), "A", now, 2))
    }
}
