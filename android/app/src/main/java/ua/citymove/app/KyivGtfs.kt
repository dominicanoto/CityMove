package ua.citymove.app

import android.content.Context
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

const val KHARKIV = "kharkiv"
const val KYIV = "kyiv"
val CachedRoute.city: String get() = if (id >= 20000000000L) KYIV else KHARKIV
fun cityName(city: String) = tr(if (city == KYIV) "Київ" else "Харків")

data class GtfsService(val mask: Int, val start: String, val end: String, val exceptions: Map<String, Int>) {
    fun active(date: LocalDate): Boolean {
        val value = date.format(DateTimeFormatter.BASIC_ISO_DATE)
        exceptions[value]?.let { return it == 1 }
        return value >= start && value <= end && (mask and (1 shl (date.dayOfWeek.value - 1))) != 0
    }
}
data class KyivFeed(val start: LocalDate, val end: LocalDate, val services: Map<String, GtfsService>)

fun loadKyivFeed(context: Context): KyivFeed {
    val json = JSONObject(context.assets.open("kyiv-calendars.json").bufferedReader().use { it.readText() })
    fun date(s: String) = LocalDate.parse(s, DateTimeFormatter.BASIC_ISO_DATE)
    val services = json.getJSONObject("services")
    val map = mutableMapOf<String, GtfsService>()
    for (id in services.keys()) {
        val s = services.getJSONObject(id)
        val exceptions = s.getJSONObject("exceptions")
        val overrides = exceptions.keys().asSequence().associateWith { exceptions.getInt(it) }
        map[id] = GtfsService(s.getInt("mask"), s.optString("start"), s.optString("end"), overrides)
    }
    return KyivFeed(date(json.getString("start")), date(json.getString("end")), map)
}

fun loadKyivRouteTrips(context: Context, route: CachedRoute): CachedRoute {
    if (route.city != KYIV) return route
    val stops = runCatching {
        context.assets.open("kyiv-schedules/${route.id}.json").bufferedReader().use { it.readText() }
    }.getOrNull() ?: return route
    return route.copy(stops = stops)
}

// Materialize each published service date using its GTFS calendar and exceptions.
fun kyivSchedules(route: CachedRoute, feed: KyivFeed, today: LocalDate): List<RouteSchedule> {
    if (route.type == "metro") return schedulesFor(route)
    val raw = schedulesFor(route)
    val first = maxOf(feed.start, today.minusDays(1))
    val last = minOf(feed.end, today.plusDays(13))
    if (first > last) return emptyList()
    val dates = generateSequence(first) { it.plusDays(1) }.takeWhile { it <= last }.toList()
    return raw.flatMap { schedule ->
        dates.mapNotNull { date ->
            val stops = schedule.stops.map { stop ->
                val trips = stop.trips.filter { feed.services[it.serviceId]?.active(date) == true }
                fun display(value: String?) = value?.takeIf { it.matches(Regex("""\d{2}:\d{2}:\d{2}""")) }?.take(5)
                stop.copy(
                    times = trips.mapNotNull { display(it.departure) }.distinct().sorted(),
                    arrivals = trips.mapNotNull { display(it.arrival) }.distinct().sorted(),
                    trips = trips
                )
            }
            if (stops.none { it.times.isNotEmpty() || it.arrivals.isNotEmpty() }) null
            else if (date < today && stops.none { s -> (s.times + s.arrivals).any { it.startsWith("24:") || it.startsWith("25:") || it.startsWith("26:") || it.startsWith("27:") || it.startsWith("28:") || it.startsWith("29:") || it.startsWith("3") || it.startsWith("4") } }) null
            else RouteSchedule(schedule.key.copy(day = date.toString()), stops)
        }
    }
}

fun dayLabel(day: String): String = if (day.matches(Regex("""\d{4}-\d{2}-\d{2}"""))) {
    runCatching { LocalDate.parse(day).format(DateTimeFormatter.ofPattern("dd.MM")) }.getOrDefault(day)
} else tr(day)

