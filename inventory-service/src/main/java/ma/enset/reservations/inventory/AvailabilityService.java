package ma.enset.reservations.inventory;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class AvailabilityService {
    enum Status { AVAILABLE, OCCUPIED, UNAVAILABLE }
    record Row(String code, String name, Resource.Kind kind, Status status, int freeUnits, int stock) {}

    private final ResourceRepository resources;
    private final OccupancyRepository occupancy;

    AvailabilityService(ResourceRepository resources, OccupancyRepository occupancy) {
        this.resources = resources;
        this.occupancy = occupancy;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<Row> list(Instant start, Instant end) {
        if (!start.isBefore(end) || Duration.between(start, end).compareTo(Duration.ofHours(25)) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid time interval");
        }
        var overlaps = occupancy.findOverlaps(start, end).stream()
                .collect(Collectors.groupingBy(o -> o.resourceCode));
        return resources.findAll().stream()
                .sorted(Comparator.comparing((Resource r) -> r.kind).thenComparing(r -> r.name).thenComparing(r -> r.code))
                .map(r -> {
                    int free = r.active ? (int) Math.max(0, r.stock - peak(start, end, overlaps.getOrDefault(r.code, List.of()))) : 0;
                    var status = !r.active ? Status.UNAVAILABLE : free == 0 ? Status.OCCUPIED : Status.AVAILABLE;
                    return new Row(r.code, r.name, r.kind, status, free, r.stock);
                }).toList();
    }

    static long peak(Instant start, Instant end, List<Occupancy> entries) {
        var changes = new TreeMap<Instant, Long>();
        for (var entry : entries) {
            Instant from = entry.startsAt.isBefore(start) ? start : entry.startsAt;
            Instant to = entry.endsAt.isAfter(end) ? end : entry.endsAt;
            if (from.isBefore(to)) {
                changes.merge(from, (long) entry.units, Long::sum);
                changes.merge(to, -(long) entry.units, Long::sum);
            }
        }
        long inUse = 0, max = 0;
        for (long delta : changes.values()) {
            inUse += delta;
            max = Math.max(max, inUse);
        }
        return max;
    }
}
