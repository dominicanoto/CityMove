package ua.citymove.app
import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.URL

@Entity(tableName = "routes")
data class CachedRoute(@PrimaryKey val id: Long, val type: String, val number: String, val name: String, val stops: String, val demo: Boolean)
@Entity(tableName = "favorites")
data class Favorite(@PrimaryKey val id: Long)
@Dao
interface CityDao {
    @Query("SELECT * FROM routes ORDER BY id") fun routes(): Flow<List<CachedRoute>>
    @Query("SELECT * FROM routes WHERE id IN (:ids)") suspend fun favoriteRoutes(ids: List<Long>): List<CachedRoute>
    @Query("SELECT COUNT(*) FROM routes WHERE id < 10000") suspend fun legacyCount(): Int
    @Query("SELECT COUNT(*) FROM routes") suspend fun count(): Int
    @Query("SELECT * FROM favorites") fun favorites(): Flow<List<Favorite>>
    @Query("SELECT * FROM favorites") suspend fun allFavorites(): List<Favorite>
    @Query("DELETE FROM favorites") suspend fun clearFavorites()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertRoutes(routes: List<CachedRoute>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addFavorite(favorite: Favorite)
    @Delete suspend fun removeFavorite(favorite: Favorite)
    @Query("DELETE FROM routes") suspend fun clearRoutes()
    @Transaction suspend fun replaceRoutes(routes: List<CachedRoute>) { clearRoutes(); insertRoutes(routes) }
}
@Database(entities = [CachedRoute::class, Favorite::class], version = 1, exportSchema = false)
abstract class CityDatabase : RoomDatabase() { abstract fun dao(): CityDao }
object RouteData {
    private fun parse(json: JSONArray): List<CachedRoute> = (0 until json.length()).map { i ->
        val obj = json.getJSONObject(i)
        CachedRoute(obj.getLong("id"), obj.getString("type"), obj.getString("number"),
            obj.getString("name"), obj.getJSONArray("stops").toString(), false)
    }
    suspend fun initialize(dao: CityDao, context: Context) = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences("route_data", Context.MODE_PRIVATE)
        if (dao.count() == 0 || dao.legacyCount() > 0 || prefs.getInt("revision", 0) < 8) {
            val favorites = dao.allFavorites()
            val old = if (favorites.isEmpty()) emptyList() else dao.favoriteRoutes(favorites.map { it.id })
            val content = context.assets.open("routes.json").bufferedReader().use { it.readText() }
            val routes = parse(JSONArray(content))
            dao.replaceRoutes(routes)
            if (old.isNotEmpty()) {
                dao.clearFavorites()
                favorites.forEach { favorite ->
                    val previous = old.find { it.id == favorite.id }
                    val match = routes.find { it.id == favorite.id } ?: previous?.let { prior ->
                        routes.find { it.type == prior.type && it.number.removePrefix("М") == prior.number.removePrefix("М") }
                    }
                    if (match != null) dao.addFavorite(Favorite(match.id))
                }
            }
            prefs.edit().putInt("revision", 8).apply()
        }
    }
    suspend fun refresh(dao: CityDao): Boolean = withContext(Dispatchers.IO) {
        try {
            val connection = URL(BuildConfig.API_URL.trimEnd('/') + "/api/routes").openConnection()
            connection.connectTimeout = 5000
            connection.readTimeout = 10000
            if (connection.getHeaderField("X-CityMove-Data-Revision")?.toIntOrNull()?.let { it >= 8 } != true) return@withContext false
            val data = connection.getInputStream().bufferedReader().use { it.readText() }
            val routes = parse(JSONArray(data))
            if (routes.isEmpty() || routes.none { it.stops.contains("published") }) return@withContext false
            dao.replaceRoutes(routes)
            true
        } catch (e: Exception) { false }
    }
}


