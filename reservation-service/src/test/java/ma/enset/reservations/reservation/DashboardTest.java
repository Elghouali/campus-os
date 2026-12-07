package ma.enset.reservations.reservation;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestClientException;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "reservation.inventory-url=http://localhost:8081",
    "reservation.inventory-password=inventory-test-only",
    "reservation.demo.club-password=club-test-only-12",
    "reservation.demo.ade-password=ade-test-only-12"
})
@ActiveProfiles("demo")
@AutoConfigureMockMvc
class DashboardTest {
    @Autowired MockMvc mvc;
    @MockitoBean InventoryClient inventory;

    @Test
    void requiresLogin() throws Exception {
        mvc.perform(get("/disponibilites")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void bothDemoAccountsCanLogIn() throws Exception {
        mvc.perform(formLogin().user("club-demo").password("club-test-only-12"))
                .andExpect(redirectedUrl("/disponibilites"));
        mvc.perform(formLogin().user("ade-demo").password("ade-test-only-12"))
                .andExpect(redirectedUrl("/disponibilites"));
    }

    @Test
    void rendersVerifiedInventoryAndUsesCasablancaOffset() throws Exception {
        when(inventory.availability(any(), any())).thenReturn(List.of(
                new InventoryClient.Row("a", "Salle A", InventoryClient.Kind.ROOM, InventoryClient.Status.OCCUPIED, 0, 1),
                new InventoryClient.Row("b", "Salle B", InventoryClient.Kind.ROOM, InventoryClient.Status.AVAILABLE, 1, 1),
                new InventoryClient.Row("m", "Micros", InventoryClient.Kind.EQUIPMENT, InventoryClient.Status.AVAILABLE, 1, 3)));
        mvc.perform(get("/disponibilites").param("date", "2026-12-16").param("start", "10:00").param("end", "12:00")
                .with(user("club-demo").roles("CLUB")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Salle A")))
                .andExpect(content().string(containsString("Occupée")))
                .andExpect(content().string(containsString("1 / 3")));
        var casablanca = ZoneId.of("Africa/Casablanca");
        verify(inventory).availability(LocalDateTime.parse("2026-12-16T10:00:00").atZone(casablanca).toOffsetDateTime(),
                LocalDateTime.parse("2026-12-16T12:00:00").atZone(casablanca).toOffsetDateTime());
    }

    @Test
    void displaysOutageWithoutInventingAvailability() throws Exception {
        when(inventory.availability(any(), any())).thenThrow(new RestClientException("internal"));
        mvc.perform(get("/disponibilites").with(user("ade-demo").roles("ADE")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Disponibilité non vérifiée")))
                .andExpect(content().string(not(containsString("Aucune ressource n’est encore enregistrée"))));
    }

    @Test
    void validatesTimeRangeBeforeQuery() throws Exception {
        mvc.perform(get("/disponibilites").param("date", "2026-12-16").param("start", "12:00").param("end", "10:00")
                .with(user("ade-demo").roles("ADE")))
                .andExpect(status().isOk()).andExpect(model().attributeExists("validationError"));
        verifyNoInteractions(inventory);
    }

    @Test
    void authenticatedAccountWithoutClubOrAdeRoleCannotSeeDashboard() throws Exception {
        mvc.perform(get("/disponibilites").with(user("viewer").roles("VIEWER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(inventory);
    }

    @Test
    void invalidCalendarDateDoesNotCallInventory() throws Exception {
        mvc.perform(get("/disponibilites").param("date", "2026-02-30")
                .with(user("club-demo").roles("CLUB")))
                .andExpect(status().isOk()).andExpect(model().attributeExists("validationError"));
        verifyNoInteractions(inventory);
    }
}
