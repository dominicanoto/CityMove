package ua.citymove.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.*

data class GeoPoint(val lat: Double, val lng: Double)
data class VehicleFix(val point: GeoPoint, val speed: Double, val bearing: Double, val timestamp: Long)
data class LiveEstimate(val minutes: Int, val distanceMeters: Int)

private const val EARTH = 6371000.0
private fun xy(origin: GeoPoint, p: GeoPoint): Pair<Double, Double> =
    Pair(Math.toRadians(p.lng - origin.lng) * EARTH * cos(Math.toRadians(origin.lat)),
         Math.toRadians(p.lat - origin.lat) * EARTH)
private fun distance(a: GeoPoint, b: GeoPoint): Double {
    val (x,y) = xy(a,b)
    return hypot(x,y)
}
private fun angleDifference(a: Double, b: Double): Double = abs((a - b + 540.0) % 360.0 - 180.0)

// Only a fresh moving vehicle aligned with the ordered route can produce an estimate.
fun estimateArrival(stops: List<StopTime>, target: Int, fix: VehicleFix, now: Long): LiveEstimate? {
    if (target !in stops.indices || target == 0 || fix.timestamp !in (now-45)..now ||
        fix.speed !in 5.0..60.0 || fix.bearing !in 0.0..360.0) return null
    val points = stops.map { it.point }
    val candidates = mutableListOf<Triple<Int, Double, Double>>()
    for (i in 0 until target) {
        val a = points[i] ?: continue
        val b = points[i+1] ?: continue
        val (bx,by) = xy(a,b)
        val (vx,vy) = xy(a,fix.point)
        val len2 = bx*bx + by*by
        if (len2 < 100.0) continue
        val bearing = (Math.toDegrees(atan2(bx,by)) + 360.0) % 360.0
        if (angleDifference(bearing, fix.bearing) > 35.0) continue
        val t = ((vx*bx + vy*by)/len2).coerceIn(0.0,1.0)
        val lateral = hypot(vx-t*bx,vy-t*by)
        if (lateral <= 70.0) candidates.add(Triple(i,t,lateral))
    }
    val best = candidates.minByOrNull { it.third } ?: return null
    if (candidates.any { abs(it.first-best.first)>2 && abs(it.third-best.third)<15.0 }) return null
    var remaining = distance(points[best.first]!!, points[best.first+1]!!) * (1.0-best.second)
    for (i in best.first+1 until target) {
        val a = points[i] ?: return null
        val b = points[i+1] ?: return null
        remaining += distance(a,b)
    }
    val speedMps = fix.speed / 3.6
    remaining -= speedMps * (now-fix.timestamp)
    if (remaining !in 20.0..5000.0) return null
    val minutes = ceil(remaining/speedMps/60.0).toInt()
    if (minutes !in 1..45) return null
    return LiveEstimate(minutes, remaining.toInt())
}

private fun normalizedNumber(s: String) = s.trim().uppercase().replace('E','Е')

suspend fun loadVehicleFixes(route: CachedRoute): List<VehicleFix> = withContext(Dispatchers.IO) {
    val path = when (route.type) {
        "bus" -> "bus/bus"
        "tram" -> "tram/tram"
        "trolleybus" -> "troll/trol"
        else -> return@withContext emptyList()
    }
    try {
        val connection = URL("http://91.201.182.66/$path.json").openConnection() as HttpURLConnection
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        val body = try { connection.inputStream.bufferedReader().use { it.readText().trimStart('\uFEFF') } }
            finally { connection.disconnect() }
        val positions = JSONObject(body).optJSONArray("positions") ?: return@withContext emptyList()
        (0 until positions.length()).mapNotNull { i ->
            val p = positions.optJSONObject(i) ?: return@mapNotNull null
            if (normalizedNumber(p.optString("number")) != normalizedNumber(route.number)) return@mapNotNull null
            val lat = p.optDouble("lat")
            val lng = p.optDouble("lng")
            if (lat !in 49.7..50.2 || lng !in 35.9..36.6) return@mapNotNull null
            VehicleFix(GeoPoint(lat,lng),p.optDouble("speed"),p.optDouble("bearing"),p.optLong("timestamp"))
        }
    } catch (_: Exception) { emptyList() }
}

suspend fun loadLiveEstimate(route: CachedRoute, schedule: RouteSchedule, target: Int): LiveEstimate? {
    if (schedule.stops.getOrNull(target)?.point == null) return null
    val fixes = loadVehicleFixes(route)
    val now = System.currentTimeMillis()/1000
    return fixes.mapNotNull { estimateArrival(schedule.stops,target,it,now) }.minByOrNull { it.minutes }
}