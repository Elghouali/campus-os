package ma.enset.reservations.inventory;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=${TEST_INVENTORY_JDBC_URL:jdbc:h2:mem:inventory_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
    "spring.datasource.username=${TEST_INVENTORY_DB_USER:sa}",
    "spring.datasource.password=${TEST_INVENTORY_DB_PASSWORD:}",
    "inventory.api-password=inventory-test-only"
})
@AutoConfigureMockMvc
@Transactional(isolation = Isolation.REPEATABLE_READ)
class AvailabilityIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void seed() {
        jdbc.update("""
            insert into inventory_resource(code, name, kind, stock, active) values
            ('a', 'Salle A', 'ROOM', 1, true), ('b', 'Salle B', 'ROOM', 1, true),
            ('c', 'Salle C', 'ROOM', 1, false), ('m', 'Micros', 'EQUIPMENT', 3, true)
            """);
        occupy("a", "09:00", "10:00", 1);
        occupy("m", "09:00", "10:00", 2);
        occupy("m", "10:00", "11:00", 2);
    }

    void occupy(String resource, String start, String end, int units) {
        jdbc.update("insert into inventory_occupancy(resource_code, starts_at, ends_at, units, source) values (?,?,?,?,?)",
                resource, java.sql.Timestamp.from(Instant.parse("2026-12-16T" + start + ":00Z")),
                java.sql.Timestamp.from(Instant.parse("2026-12-16T" + end + ":00Z")), units, "EXTERNAL");
    }

    @Test
    void classifiesRoomsAndUsesPeakRatherThanSumForEquipment() throws Exception {
        mvc.perform(get("/internal/v1/availability").param("start", "2026-12-16T10:00:00+01:00")
                .param("end", "2026-12-16T12:00:00+01:00").with(httpBasic("inventory-client", "inventory-test-only")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].status").value("OCCUPIED"))
                .andExpect(jsonPath("$[1].status").value("AVAILABLE"))
                .andExpect(jsonPath("$[2].status").value("UNAVAILABLE"))
                .andExpect(jsonPath("$[3].freeUnits").value(1))
                .andExpect(jsonPath("$[0].source").doesNotExist());
    }

    @Test
    void adjacentRoomOccupancyDoesNotOverlap() throws Exception {
        mvc.perform(get("/internal/v1/availability").param("start", "2026-12-16T10:00:00Z")
                .param("end", "2026-12-16T11:00:00Z").with(httpBasic("inventory-client", "inventory-test-only")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].status").value("AVAILABLE"));
    }

    @Test
    void refusesUnauthenticatedRequests() throws Exception {
        mvc.perform(get("/internal/v1/availability")).andExpect(status().isUnauthorized());
    }

    @Test
    void refusesReversedInterval() throws Exception {
        mvc.perform(get("/internal/v1/availability").param("start", "2026-12-16T11:00:00Z")
                .param("end", "2026-12-16T10:00:00Z").with(httpBasic("inventory-client", "inventory-test-only")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void returnsZeroFreeUnitsWhenConcurrentOccupanciesUseAllStock() throws Exception {
        occupy("m", "09:30", "10:30", 1);
        mvc.perform(get("/internal/v1/availability").param("start", "2026-12-16T09:00:00Z")
                .param("end", "2026-12-16T11:00:00Z").with(httpBasic("inventory-client", "inventory-test-only")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[3].freeUnits").value(0))
                .andExpect(jsonPath("$[3].status").value("OCCUPIED"));
    }

    @Test
    void rejectsIntervalsLongerThanTheDashboardSupports() throws Exception {
        mvc.perform(get("/internal/v1/availability").param("start", "2026-12-16T09:00:00Z")
                .param("end", "2026-12-17T10:01:00Z").with(httpBasic("inventory-client", "inventory-test-only")))
                .andExpect(status().isBadRequest());
    }
}
