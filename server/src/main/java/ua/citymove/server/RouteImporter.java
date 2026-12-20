package ua.citymove.server;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class RouteImporter implements ApplicationRunner {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    public RouteImporter(JdbcTemplate db, ObjectMapper json) { this.db = db; this.json = json; }
    @Override
    @Transactional
    public void run(ApplicationArguments args) throws Exception {
        JsonNode routes;
        try (var stream = new ClassPathResource("routes.json").getInputStream()) {
            routes = json.readTree(stream);
        }
        for (JsonNode r : routes) {
            db.update("INSERT INTO transit_routes(id,type,number,name,stops_json) VALUES (?,?,?,?,?) " +
                "ON CONFLICT (id) DO UPDATE SET type=EXCLUDED.type,number=EXCLUDED.number,name=EXCLUDED.name,stops_json=EXCLUDED.stops_json",
                r.path("id").asLong(), r.path("type").asText(), r.path("number").asText(),
                r.path("name").asText(), r.path("stops").toString());
        }
    }
}
