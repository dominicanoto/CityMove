package ua.citymove.app

import android.content.Context
import org.json.JSONArray

data class RoutePattern(val source: String, val directions: List<List<String>>)

fun loadPatterns(context: Context): Map<String, RoutePattern> {
    val a = JSONArray(context.assets.open("patterns.json").bufferedReader().use { it.readText() })
    return (0 until a.length()).associate { i ->
        val p = a.getJSONObject(i)
        val dirs = p.getJSONArray("directions")
        (p.getString("type") + ":" + p.getString("number")) to RoutePattern(p.getString("source"),
            (0 until dirs.length()).map { j ->
                val stops = dirs.getJSONArray(j)
                (0 until stops.length()).map { stops.getString(it) }
            })
    }
}

private fun stopKey(s: String): String = s.lowercase()
    .replace(Regex("""^(ст\.\s*м\.|м\.|вул\.|пр\.|бул\.|пл\.)\s*"""), "")
    .replace(Regex("""(\d+)-й"""), "$1")
    .replace(Regex("""[^\p{L}\p{N}]"""), "")

fun completeSchedules(route: CachedRoute, pattern: RoutePattern?): List<RouteSchedule> {
    val old = schedulesFor(route)
    if (pattern == null || JSONArray(route.stops).optJSONObject(0)?.optBoolean("expanded") == true || JSONArray(route.stops).optJSONObject(0)?.optBoolean("published") == true) return old
    return pattern.directions.flatMap { names ->
        val keys = names.map(::stopKey)
        // Match archived directions using ordered stop names. Only attach times to matching stops.
        val candidates = old.groupBy { it.key.direction }
        fun score(group: List<RouteSchedule>): Int {
            val sample = group.first().stops.map { stopKey(it.name) }
            val positions = sample.map { keys.indexOf(it) }.filter { it >= 0 }
            val forward = positions.zipWithNext().count { (a,b) -> b > a }
            val backward = positions.zipWithNext().count { (a,b) -> b < a }
            val end = stopKey(group.first().key.direction.substringAfterLast(" - "))
            return positions.size + 3 * (forward - backward) + if (end == keys.lastOrNull()) 4 else 0
        }
        val matched = candidates.values.maxByOrNull(::score)?.takeIf { score(it) >= 3 }
        val direction = names.first() + " - " + names.last()
        if (matched == null) listOf(RouteSchedule(ScheduleKey(direction, "Немає", "", "", ""),
            names.map { StopTime(it, emptyList()) }))
        else matched.distinctBy { it.key.day }.map { schedule ->
            fun matchedStop(name: String): StopTime? {
                val exact = schedule.stops.filter { exactStopIdentity(it.name) == exactStopIdentity(name) }
                if (exact.size == 1) return exact.single()
                if (exact.size > 1) return null
                val loose = schedule.stops.filter { stopKey(it.name) == stopKey(name) }
                return loose.singleOrNull()
            }
            RouteSchedule(schedule.key.copy(direction = direction), names.map { name ->
                val sourceStop = matchedStop(name)
                StopTime(name, sourceStop?.times.orEmpty(), estimated = sourceStop?.estimated.orEmpty())
            })
        }
    }
}

