package ua.citymove.app

import org.junit.Assert.*
import org.junit.Test

class LiveArrivalTest {
    private val stops = listOf(
        StopTime("A", emptyList(), point = GeoPoint(49.95, 36.200)),
        StopTime("B", emptyList(), point = GeoPoint(49.95, 36.202)),
        StopTime("C", emptyList(), point = GeoPoint(49.95, 36.204))
    )
    private val fix = VehicleFix(GeoPoint(49.95, 36.201), 20.0, 90.0, 1000)
    @Test fun freshAlignedVehicleProducesEstimate() {
        val estimate = estimateArrival(stops, 2, fix, 1000)
        assertNotNull(estimate)
        assertEquals(1, estimate!!.minutes)
        assertTrue(estimate.distanceMeters > 100)
    }
    @Test fun rejectsStaleFutureStoppedAndOppositeVehicles() {
        assertNull(estimateArrival(stops, 2, fix, 1046))
        assertNull(estimateArrival(stops, 2, fix.copy(timestamp = 1001), 1000))
        assertNull(estimateArrival(stops, 2, fix.copy(speed = 0.0), 1000))
        assertNull(estimateArrival(stops, 2, fix.copy(bearing = 270.0), 1000))
    }
    @Test fun rejectsMissingGeometryAndOffRoute() {
        assertNull(estimateArrival(stops.mapIndexed { i, s -> if (i == 2) s.copy(point = null) else s }, 2, fix, 1000))
        assertNull(estimateArrival(stops, 2, fix.copy(point = GeoPoint(49.96, 36.201)), 1000))
        assertNull(estimateArrival(stops, 0, fix, 1000))
    }
    @Test fun usesOtherSourceOnlyForSameUniqueStopAndDay() {
        val key = ScheduleKey("A - C", "Будні", "one", "", "")
        val main = RouteSchedule(key, stops)
        val alt = RouteSchedule(key.copy(source = "two"), stops.map { if (it.name == "B") it.copy(times = listOf("08:00")) else it })
        assertEquals(alt to 1, scheduleAtStop(main, listOf(alt), 1))
        assertEquals(main to 1, scheduleAtStop(main, listOf(alt.copy(key = key.copy(day = "Вихідні"))), 1))
        val repeated = main.copy(stops = stops + stops[1])
        assertEquals(repeated to 1, scheduleAtStop(repeated, listOf(alt), 1))
    }
    @Test fun nextScheduledDepartureCanBeTomorrow() {
        val now = java.time.ZonedDateTime.parse("2026-12-19T21:53:00+02:00[Europe/Kyiv]")
        val key = ScheduleKey("A - C", "Вихідні", "source", "", "")
        val schedule = RouteSchedule(key, listOf(StopTime("A", listOf("06:30", "21:19"))))
        assertEquals(ScheduledNext(517, 1, "06:30"), nextGroundScheduled(listOf(schedule), "A", now))
    }
}