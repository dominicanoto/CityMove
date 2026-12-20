package ua.citymove.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

val transportTypes = listOf("metro", "tram", "trolleybus", "bus")
fun typeLabel(type: String) = tr(when (type) {
    "metro" -> "Метро"
    "tram" -> "Трамвай"
    "trolleybus" -> "Тролейбус"
    "bus" -> "Автобус"
    else -> "Транспорт"
})
fun typeColor(type: String) = when (type) {
    "metro" -> Color(0xFF8B63CE)
    "tram" -> Color(0xFFD41943)
    "trolleybus" -> Color(0xFF087FD1)
    "bus" -> Color(0xFF087C69)
    else -> CityAccent
}
fun routeNumber(route: CachedRoute) = route.number.removePrefix("М").removePrefix("M")

@Composable
fun CityTheme(content: @Composable () -> Unit) {
    val palette = if (Appearance.dark) darkColorScheme(
        primary = CityAccent, secondary = CityGreen, background = CityBg,
        surface = CityPanel, onBackground = CityText, onSurface = CityText,
        onPrimary = CityBg, outline = CityLine
    ) else lightColorScheme(primary = CityAccent, secondary = CityGreen, background = CityBg,
        surface = CityPanel, onBackground = CityText, onSurface = CityText, onPrimary = Color.White, outline = CityLine)
    MaterialTheme(colorScheme = palette, content = content)
}

@Composable
fun TransitIcon(type: String, modifier: Modifier = Modifier.size(28.dp), color: Color = CityText) {
    Canvas(modifier) {
        val k = size.width / 24f
        fun p(x: Float, y: Float) = Offset(x*k, y*k)
        fun line(x: Float, y: Float, a: Float, b: Float) =
            drawLine(color, p(x,y), p(a,b), 1.7f*k, cap = StrokeCap.Round)
        fun rect(x: Float, y: Float, w: Float, h: Float) =
            drawRoundRect(color, p(x,y), Size(w*k,h*k), androidx.compose.ui.geometry.CornerRadius(2*k), style = Stroke(1.7f*k))
        when(type) {
            "metro" -> {
                rect(5f,5f,14f,15f); line(8f,22f,10f,19f); line(16f,22f,14f,19f)
                line(6f,13f,18f,13f); line(8f,8f,16f,8f)
                drawCircle(color, 1.1f*k, p(8.5f,16f)); drawCircle(color, 1.1f*k, p(15.5f,16f))
            }
            else -> {
                val top = if (type == "bus") 4f else 7f
                rect(4f,top,16f,13f); line(5f,top+7f,19f,top+7f)
                line(7f,top+13f,7f,top+16f); line(17f,top+13f,17f,top+16f)
                drawCircle(color, 1.1f*k, p(7.5f,top+10f)); drawCircle(color, 1.1f*k, p(16.5f,top+10f))
                if (type == "trolleybus") { line(9f,7f,6f,2f); line(15f,7f,18f,2f) }
                if (type == "tram") { line(8f,7f,12f,3f); line(12f,3f,16f,7f); line(9f,2f,15f,2f) }
            }
        }
    }
}

@Composable
fun CityHeader(title: String, back: Boolean = false, onBack: () -> Unit = {},
               onMenu: ((String) -> Unit)? = null, onSearch: (() -> Unit)? = null,
               routeType: String? = null, favorite: Boolean? = null, onFavorite: (() -> Unit)? = null, onShare: (() -> Unit)? = null) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().background(CityHeader).statusBarsPadding().height(60.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box {
            IconButton(onClick = { if (back) onBack() else menu = true }) {
                Icon(if (back) Icons.Default.ArrowBack else Icons.Default.Menu,
                    if (back) tr("Назад") else tr("Меню"), tint = CityText)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(CityPanel)) {
                listOf("list" to "Маршрути", "favorites" to "Улюблені", "settings" to "Налаштування").forEach { (key,label) ->
                    DropdownMenuItem(text = { Text(tr(label), color = CityText) }, onClick = { menu = false; onMenu?.invoke(key) })
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        if (routeType != null) { TransitIcon(routeType, Modifier.size(28.dp)); Spacer(Modifier.width(8.dp)) }
        Text(title, Modifier.weight(1f), color = CityText, style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (onSearch != null) IconButton(onClick = onSearch) { Icon(Icons.Default.Search, tr("Пошук"), tint = CityText) }
        if (onShare != null) IconButton(onClick = onShare) { Icon(Icons.Default.Share, tr("Поділитися"), tint = CityAccent) }
        if (favorite != null && onFavorite != null) IconButton(onClick = onFavorite) {
            if (favorite) Icon(Icons.Default.Star, tr("Видалити з улюблених"), tint = CityAccent) else Icon(Icons.Default.Star, tr("Додати до улюблених"), tint = CityMuted)
        }
    }
}

@Composable
private fun CityTab(label: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.height(52.dp).drawBehind { if (active) drawRect(CityAccent, Offset(0f, size.height - 3.dp.toPx()), androidx.compose.ui.geometry.Size(size.width, 3.dp.toPx())) }.clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label.uppercase(), Modifier.padding(horizontal = 16.dp),
            color = if (active) CityText else CityAccent, style = MaterialTheme.typography.labelLarge,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1)

    }
}
@Composable
fun CityTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    if (labels.size <= 2) {
        Row(Modifier.fillMaxWidth().background(CityPanel)) {
            labels.forEachIndexed { i, label -> CityTab(label, i == selected, Modifier.weight(1f)) { onSelect(i) } }
        }
    } else {
        Row(Modifier.fillMaxWidth().background(CityPanel).horizontalScroll(rememberScrollState())) {
            labels.forEachIndexed { i, label -> CityTab(label, i == selected, Modifier) { onSelect(i) } }
        }
    }
}

data class ScheduleKey(val direction: String, val day: String, val source: String, val date: String, val dateKind: String, val notes: String = "", val published: Boolean = false)
data class TripTiming(val id: String, val arrival: String?, val departure: String?, val serviceId: String = "")
data class MetroHeadway(val period: String, val weekdays: String, val weekends: String)
data class StopTime(
    val name: String, val times: List<String>, val estimated: List<String> = emptyList(),
    val point: GeoPoint? = null, val arrivals: List<String> = emptyList(),
    val trips: List<TripTiming> = emptyList(), val firstLastOnly: Boolean = false, val firstTime: String = "", val lastTime: String = "",
    val headways: List<MetroHeadway> = emptyList(), val hasPublishedTimes: Boolean = false
) {
    val displayTimes get() = times.ifEmpty { arrivals }.ifEmpty { estimated }
}
data class RouteSchedule(val key: ScheduleKey, val stops: List<StopTime>)
private val timePattern = Regex("""\b\d{2}:\d{2}[A-Za-zА-Яа-я*]*""")
fun schedulesFor(route: CachedRoute): List<RouteSchedule> {
    val a = JSONArray(route.stops)
    val pairs = (0 until a.length()).map { i ->
        val s = a.getJSONObject(i)
        val notes = s.optString("notes").lineSequence()
            .filterNot { it.contains(Regex("""[\"“]?[ABАБ][\"”]?\s*[-–]""")) || it.contains("Позначки рейсів збережено.", ignoreCase = true) }
            .joinToString("\n").trim()
        fun times(field: String) = timePattern.findAll(s.optString(field)).map { match ->
            listOf("A", "B", "А", "Б").fold(match.value) { value, marker -> value.removeSuffix(marker) }
        }.distinct().sorted().toList()
        ScheduleKey(s.optString("direction", route.name), s.optString("day", "Щоденно"),
            s.optString("source"), s.optString("updated"), s.optString("dateKind"), notes, s.optBoolean("published")) to
            StopTime(s.getString("name"),
                times("departure"),
                times("estimatedDeparture"),
                if (s.has("lat") && s.has("lng")) GeoPoint(s.optDouble("lat"), s.optDouble("lng")) else null,
                times("arrival"),
                s.optJSONArray("tripTimes")?.let { trips ->
                    (0 until trips.length()).mapNotNull { j ->
                        val trip = trips.optJSONObject(j) ?: return@mapNotNull null
                        val id = trip.optString("tripId").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        TripTiming(id, trip.optString("arrival").takeIf { it.isNotBlank() },
                            trip.optString("departure").takeIf { it.isNotBlank() }, trip.optString("serviceId"))
                    }
                }.orEmpty(), s.optBoolean("firstLastOnly"), s.optString("firstTime"), s.optString("lastTime"),
                s.optJSONArray("headways")?.let { h -> (0 until h.length()).map { j -> h.getJSONObject(j).let { MetroHeadway(it.optString("period"),it.optString("weekdays"),it.optString("weekends")) } } }.orEmpty(),
                s.optBoolean("hasPublishedTimes"))
    }
    return pairs.groupBy({ it.first }, { it.second }).map { RouteSchedule(it.key, it.value) }
}

// The Kyiv metro publishes first/last train times and hourly headway ranges, not each train's departures.
// Build a clearly estimated clock table so the screen can match Kharkiv's timetable layout without
// presenting generated values as official exact departures.
fun kyivMetroClockSchedules(route: CachedRoute): List<RouteSchedule> = listOf("Будні", "Вихідні").flatMap { day ->
    schedulesFor(route).map { schedule ->
        val stops = schedule.stops.map { stop ->
            val first = clockMinutes(stop.firstTime) ?: return@map stop
            var last = clockMinutes(stop.lastTime) ?: return@map stop
            if (last <= first) last += 24 * 60
            val ranges = stop.headways.mapNotNull { item ->
                val bounds = item.period.split("-").mapNotNull { clockMinutes(it.trim()) }
                val raw = if (day == "Вихідні") item.weekends else item.weekdays
                val values = raw.split("-").mapNotNull { headwaySeconds(it.trim()) }
                if (bounds.size != 2 || values.size != 2) null
                else Triple(bounds[0], bounds[1], ((values[0] + values[1]) / 2.0).coerceAtLeast(60.0))
            }.sortedBy { it.first }
            if (ranges.isEmpty()) return@map stop
            val departures = mutableListOf<String>()
            var t = first.toDouble()
            var guard = 0
            while (t <= last && guard++ < 400) {
                val clockHour = t.toInt() % (24 * 60)
                val range = ranges.firstOrNull { clockHour >= it.first && clockHour < it.second }
                    ?: ranges.minByOrNull { minOf(kotlin.math.abs(clockHour - it.first), kotlin.math.abs(clockHour - it.second)) }
                    ?: break
                departures += "%02d:%02d".format(t.toInt() / 60, clockHour % 60)
                t += range.third.coerceAtLeast(60.0) / 60.0
            }
            stop.copy(times = emptyList(), arrivals = emptyList(), estimated = departures.distinct(), firstLastOnly = false)
        }
        RouteSchedule(schedule.key.copy(day = day), stops)
    }
}

private fun clockMinutes(value: String): Int? {
    val match = Regex("""^(\d{1,2}):(\d{2})$""").matchEntire(value.trim()) ?: return null
    val hour = match.groupValues[1].toIntOrNull() ?: return null
    val minute = match.groupValues[2].toIntOrNull() ?: return null
    return if (hour in 0..47 && minute in 0..59) hour * 60 + minute else null
}

private fun headwaySeconds(value: String): Int? {
    val match = Regex("""^(\d{1,2}):(\d{2})$""").matchEntire(value.trim()) ?: return null
    val minute = match.groupValues[1].toIntOrNull() ?: return null
    val second = match.groupValues[2].toIntOrNull() ?: return null
    return if (minute in 0..59 && second in 0..59) minute * 60 + second else null
}
fun directionName(direction: String): String = direction.split(" - ").joinToString(" → ") { placeName(it) }

@Composable
fun KyivNow(): ZonedDateTime {
    val zone = remember { ZoneId.of("Europe/Kyiv") }
    var now by remember { mutableStateOf(ZonedDateTime.now(zone)) }
    LaunchedEffect(zone) { while (true) { now = ZonedDateTime.now(zone); delay(15000) } }
    return now
}
fun appliesToday(day: String, now: ZonedDateTime): Boolean {
    if (day.matches(Regex("""\d{4}-\d{2}-\d{2}"""))) return day == now.toLocalDate().toString()
    val weekend = now.dayOfWeek == DayOfWeek.SATURDAY || now.dayOfWeek == DayOfWeek.SUNDAY
    return day == "Щоденно" || (day == "Вихідні" && weekend) || (day == "Будні" && !weekend) ||
        (day == "Пн–Сб" && now.dayOfWeek != DayOfWeek.SUNDAY) || (day == "Субота" && now.dayOfWeek == DayOfWeek.SATURDAY) || (day == "Неділя" && now.dayOfWeek == DayOfWeek.SUNDAY)
}
fun minutes(time: String): Int = (time.substringBefore(":").toIntOrNull() ?: 0)*60 + (time.substringAfter(":").take(2).toIntOrNull() ?: 0)
fun nextDeparture(stop: StopTime, day: String, now: ZonedDateTime): String? {
    if (!appliesToday(day, now)) return null
    if (day.matches(Regex("""\d{4}-\d{2}-\d{2}"""))) {
        val date = runCatching { java.time.LocalDate.parse(day) }.getOrNull() ?: return null
        val current = now.truncatedTo(java.time.temporal.ChronoUnit.MINUTES)
        return stop.displayTimes.firstOrNull { time ->
            val h = time.substringBefore(":").toIntOrNull() ?: return@firstOrNull false
            val m = time.substringAfter(":").take(2).toIntOrNull() ?: return@firstOrNull false
            if (h !in 0..47 || m !in 0..59) return@firstOrNull false
            !date.plusDays((h/24).toLong()).atTime(h%24,m).atZone(now.zone).isBefore(current)
        }
    }
    val current = now.hour*60 + now.minute
    return stop.displayTimes.minByOrNull { time ->
        val raw = minutes(time)
        val normalized = if (raw >= 24*60) raw % (24*60) else raw
        if (normalized >= current) normalized - current else normalized + 24*60 - current
    }
}




// Prefer the selected stop's published times from another source for the same direction and day.
// Repeated names are ambiguous, so they are never matched across sources.
fun stopIdentity(name: String): String = name.lowercase()
    .replace('i', 'і')
    .replace(Regex("""^(станція метро|станція|ст\.\s*м\.?|м\.|вул\.|пр\.|бул\.)\s*"""), "")
    .replace(Regex("""[^\p{L}\p{N}]"""), "")

// Preserve station prefixes so "Палац Спорту" and "ст. м. Палац Спорту" stay distinct.
fun exactStopIdentity(name: String): String = name.lowercase()
    .replace('i', 'і')
    .replace(Regex("""[^\p{L}\p{N}]"""), "")

fun scheduleAtStop(primary: RouteSchedule, alternatives: List<RouteSchedule>, index: Int): Pair<RouteSchedule, Int> {
    val stop = primary.stops.getOrNull(index) ?: return primary to index
    if (stop.times.isNotEmpty() || stop.arrivals.isNotEmpty()) return primary to index
    val key = stopIdentity(stop.name)
    if (primary.stops.count { stopIdentity(it.name) == key } != 1) return primary to index
    for (other in alternatives) {
        if (other.key.direction != primary.key.direction || other.key.day != primary.key.day) continue
        val matches = other.stops.withIndex().filter { stopIdentity(it.value.name) == key }
        if (matches.size == 1 && (matches[0].value.times.isNotEmpty() || matches[0].value.arrivals.isNotEmpty()))
            return other to matches[0].index
    }
    return primary to index
}



enum class ScheduleQuality { COMPLETE, PARTIAL, MISSING }
fun classifyScheduleQuality(totalStops: Int, exactStops: Int, hasPartial: Boolean): ScheduleQuality = when {
    totalStops <= 0 -> ScheduleQuality.MISSING
    exactStops >= totalStops -> ScheduleQuality.COMPLETE
    exactStops > 0 || hasPartial -> ScheduleQuality.PARTIAL
    else -> ScheduleQuality.MISSING
}
fun formatHeadwayRange(value: String): String {
    val parts = value.split("-").map { it.trim() }.filter { it.matches(Regex("""\d{1,2}:\d{2}""")) }
    if (parts.size != 2) return value.trim().replace(Regex("""\s*-\s*"""), "–")
    fun seconds(part: String) = part.substringBefore(":").toInt() * 60 + part.substringAfter(":").toInt()
    return parts.sortedBy(::seconds).joinToString("–")
}
fun scheduleQuality(route: CachedRoute, pattern: RoutePattern?): ScheduleQuality {
    if (route.city == KHARKIV && route.type == "metro") return ScheduleQuality.COMPLETE
    if (route.city == KYIV && route.type == "metro") return ScheduleQuality.COMPLETE
    val schedules = if (route.city == KHARKIV) completeSchedules(route, pattern).map(::fillKharkivScheduleGaps) else schedulesFor(route)
    val stops = schedules.flatMap { it.stops }
    if (stops.isEmpty()) return ScheduleQuality.MISSING
    val exact = stops.count { !it.firstLastOnly && (it.times.isNotEmpty() || it.arrivals.isNotEmpty() || it.trips.isNotEmpty() || it.hasPublishedTimes) }
    val coverage = schedules.flatMap { schedule -> schedule.stops.map { (schedule.key.direction to exactStopIdentity(it.name)) to it } }
        .groupBy({ it.first }, { it.second })
    if (coverage.isNotEmpty() && coverage.values.all { copies -> copies.any { stop ->
            stop.times.isNotEmpty() || stop.arrivals.isNotEmpty() || stop.estimated.isNotEmpty() || stop.trips.isNotEmpty() || stop.headways.isNotEmpty() || stop.firstLastOnly
        } }) return ScheduleQuality.COMPLETE
    val partial = stops.any { it.firstLastOnly || it.headways.isNotEmpty() || it.estimated.isNotEmpty() }
    return classifyScheduleQuality(stops.size, exact, partial)
}
fun scheduleQualityColor(quality: ScheduleQuality): Color = when (quality) {
    ScheduleQuality.COMPLETE -> if (Appearance.dark) Color(0xFF69C878) else Color(0xFF25823A)
    ScheduleQuality.PARTIAL -> if (Appearance.dark) Color(0xFFFFD166) else Color(0xFFB87A00)
    ScheduleQuality.MISSING -> if (Appearance.dark) Color(0xFFFF6B6B) else Color(0xFFC62828)
}

data class ScheduledNext(val minutes: Int, val dayOffset: Int, val time: String, val estimated: Boolean = false)

// Search the published schedules for the next service day, including after the last departure today.
fun nextGroundScheduled(schedules: List<RouteSchedule>, name: String, now: ZonedDateTime, index: Int = -1, includeEstimated: Boolean = false): ScheduledNext? {
    val key = stopIdentity(name)
    val minuteNow = now.truncatedTo(java.time.temporal.ChronoUnit.MINUTES)
    var best: ScheduledNext? = null
    for (offset in -1..7) {
        val date = now.toLocalDate().plusDays(offset.toLong())
        val day = date.atStartOfDay(now.zone)
        for (schedule in schedules) {
            if (!appliesToday(schedule.key.day, day)) continue
            val direct = schedule.stops.getOrNull(index)
            val stop = if (direct != null && direct.name == name) direct else {
                val exactKey = exactStopIdentity(name)
                val exactMatches = schedule.stops.filter { exactStopIdentity(it.name) == exactKey }
                val matches = exactMatches.ifEmpty { schedule.stops.filter { stopIdentity(it.name) == key } }
                if (matches.size != 1) continue
                matches.first()
            }
            val publishedTimes = stop.times.ifEmpty { stop.arrivals }
            val isEstimate = publishedTimes.isEmpty() && includeEstimated && stop.estimated.isNotEmpty()
            val times = publishedTimes.ifEmpty { if (includeEstimated) stop.estimated else emptyList() }
            for (time in times) {
                val h = time.substringBefore(":").toIntOrNull() ?: continue
                val m = time.substringAfter(":").take(2).toIntOrNull() ?: continue
                if (h !in 0..47 || m !in 0..59) continue
                val at = date.plusDays((h/24).toLong()).atTime(h%24,m).atZone(now.zone)
                if (at.isBefore(minuteNow)) continue
                val minutes = java.time.Duration.between(minuteNow, at).toMinutes().toInt()
                val dayOffset = java.time.temporal.ChronoUnit.DAYS.between(now.toLocalDate(), at.toLocalDate()).toInt()
                if (best == null || minutes < best.minutes) best = ScheduledNext(minutes, dayOffset, "%02d:%02d".format(h%24,m), isEstimate)
            }
        }
    }
    return best
}

// Estimate only gaps between published Kharkiv timetable anchors. Keep estimates separate from source times.
fun fillKharkivScheduleGaps(schedule: RouteSchedule): RouteSchedule {
    val stops = schedule.stops.toMutableList()
    for (target in stops.indices) {
        if (stops[target].times.isNotEmpty() || stops[target].arrivals.isNotEmpty() || stops[target].estimated.isNotEmpty()) continue
        val left = (target - 1 downTo 0).firstOrNull { stops[it].times.isNotEmpty() || stops[it].arrivals.isNotEmpty() || stops[it].trips.isNotEmpty() } ?: continue
        val right = (target + 1 until stops.size).firstOrNull { stops[it].times.isNotEmpty() || stops[it].arrivals.isNotEmpty() || stops[it].trips.isNotEmpty() } ?: continue
        if (right - left > 12) continue
        val tripA = stops[left].trips.associateBy { it.id }
        val tripB = stops[right].trips.associateBy { it.id }
        val common = tripA.keys.intersect(tripB.keys)
        val estimated = mutableListOf<String>()
        val fraction = kharkivRouteFraction(stops, left, target, right) ?: continue
        if (common.isNotEmpty()) {
            common.forEach { id ->
                val start = transitSeconds(tripA[id]?.departure ?: tripA[id]?.arrival) ?: return@forEach
                var end = transitSeconds(tripB[id]?.arrival ?: tripB[id]?.departure) ?: return@forEach
                if (end <= start) end += 24 * 3600
                val value = start + ((end - start) * fraction).toInt()
                estimated += "%02d:%02d".format(value / 3600, (value / 60) % 60)
            }
        } else {
            val startTimes = stops[left].times.ifEmpty { stops[left].arrivals }
            val endTimes = stops[right].times.ifEmpty { stops[right].arrivals }
            if (startTimes.size < 2 || startTimes.size != endTimes.size) continue
            startTimes.indices.forEach { i ->
                val start = transitSeconds(startTimes[i]) ?: return@forEach
                var end = transitSeconds(endTimes[i]) ?: return@forEach
                if (end <= start) end += 24 * 3600
                val duration = end - start
                if (duration !in 60..(3 * 3600)) return@forEach
                val value = start + (duration * fraction).toInt()
                estimated += "%02d:%02d".format(value / 3600, (value / 60) % 60)
            }
        }
        if (estimated.isNotEmpty()) stops[target] = stops[target].copy(estimated = estimated.distinct().sortedBy(::transitTimeValue))
    }
    return schedule.copy(stops = stops)
}

private fun transitTimeValue(value: String): Int = (value.substringBefore(":").toIntOrNull() ?: 0) * 60 + (value.substringAfter(":").take(2).toIntOrNull() ?: 0)
private fun transitSeconds(value: String?): Int? {
    val parts = value?.split(":") ?: return null
    if (parts.size !in 2..3) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    return if (hour in 0..47 && minute in 0..59) hour * 3600 + minute * 60 else null
}
private fun kharkivRouteFraction(stops: List<StopTime>, left: Int, target: Int, right: Int): Double? {
    val points = (left..right).map { stops[it].point }
    if (points.all { it != null }) {
        fun distance(a: GeoPoint, b: GeoPoint): Double {
            val lat = Math.toRadians(b.lat - a.lat)
            val lng = Math.toRadians(b.lng - a.lng) * kotlin.math.cos(Math.toRadians((a.lat + b.lat) / 2))
            return kotlin.math.sqrt(lat * lat + lng * lng)
        }
        val lengths = (0 until points.lastIndex).map { distance(points[it]!!, points[it + 1]!!) }
        val total = lengths.sum()
        if (total > 0) return lengths.take(target - left).sum() / total
    }
    val gap = right - left
    return if (gap in 2..4) (target - left).toDouble() / gap else null
}
