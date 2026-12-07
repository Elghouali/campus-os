package ma.enset.reservations.reservation;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.client.RestClientException;

@Controller
class DashboardController {
    static final ZoneId CASABLANCA = ZoneId.of("Africa/Casablanca");
    private final InventoryClient inventory;

    DashboardController(InventoryClient inventory) {
        this.inventory = inventory;
    }

    @GetMapping("/login")
    String login() { return "login"; }

    @GetMapping({"/", "/disponibilites"})
    String dashboard(@RequestParam(name = "date", required = false) String date,
                     @RequestParam(name = "start", required = false) String start,
                     @RequestParam(name = "end", required = false) String end,
                     Model model) {
        date = date == null ? LocalDate.now(CASABLANCA).toString() : date;
        start = start == null ? "10:00" : start;
        end = end == null ? "12:00" : end;
        model.addAttribute("date", date);
        model.addAttribute("start", start);
        model.addAttribute("end", end);
        model.addAttribute("rows", List.of());
        model.addAttribute("inventoryDown", false);

        try {
            var day = LocalDate.parse(date);
            var from = LocalTime.parse(start);
            var to = LocalTime.parse(end);
            if (!from.isBefore(to)) {
                throw new DateTimeException("Invalid time interval");
            }
            model.addAttribute("rows", inventory.availability(inCasablanca(day, from), inCasablanca(day, to)));
        } catch (DateTimeException e) {
            model.addAttribute("validationError", "Choisissez une date et deux heures valides, avec une fin après le début.");
        } catch (RestClientException e) {
            model.addAttribute("inventoryDown", true);
        }
        return "dashboard";
    }

    private static OffsetDateTime inCasablanca(LocalDate date, LocalTime time) {
        var local = LocalDateTime.of(date, time);
        var offsets = CASABLANCA.getRules().getValidOffsets(local);
        if (offsets.size() != 1) {
            throw new DateTimeException("Ambiguous or nonexistent local time");
        }
        return OffsetDateTime.of(local, offsets.getFirst());
    }
}
