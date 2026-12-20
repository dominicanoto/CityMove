package ua.citymove.server;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class RoutesController {
    public record Route(long id, String type, String number, String name, JsonNode stops) {}
    private final JdbcTemplate db;
    private final ObjectMapper json;
    public RoutesController(JdbcTemplate db, ObjectMapper json) {
        this.db = db; this.json = json;
    }
    private Route map(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        try {
            JsonNode stops = json.readTree(rs.getString("stops_json"));
            if (rs.getLong("id") >= 20000000000L && rs.getLong("id") < 25000000000L && stops.isArray()) {
                ArrayNode compact = json.createArrayNode();
                for (JsonNode stop : stops) {
                    ObjectNode item = stop.deepCopy();
                    item.remove("tripTimes");
                    compact.add(item);
                }
                stops = compact;
            }
            return new Route(rs.getLong("id"), rs.getString("type"), rs.getString("number"),
                rs.getString("name"), stops);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) { throw new IllegalStateException(e); }
    }
    @GetMapping("/routes")
    public ResponseEntity<List<Route>> routes() { return ResponseEntity.ok().header("X-CityMove-Data-Revision", "8").body(db.query("SELECT * FROM transit_routes ORDER BY id", this::map)); }
    @GetMapping("/routes/{id}")
    public Route route(@PathVariable long id) {
        return db.query("SELECT * FROM transit_routes WHERE id=?", this::map, id).stream().findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
