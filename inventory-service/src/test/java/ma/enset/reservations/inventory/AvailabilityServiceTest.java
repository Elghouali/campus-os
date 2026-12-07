package ma.enset.reservations.inventory;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AvailabilityServiceTest {
    private static final Instant START = Instant.parse("2026-12-16T10:00:00Z");

    @Test
    void returnsZeroWithoutOccupancies() {
        assertEquals(0L, AvailabilityService.peak(START, minute(120), List.of()));
    }

    @Test
    void addsQuantitiesOnlyWhileOccupanciesOverlap() {
        var first = occupancy(0, 60, 2);
        var second = occupancy(30, 90, 3);
        var third = occupancy(60, 120, 1);
        assertEquals(5L, AvailabilityService.peak(START, minute(120), List.of(third, first, second)));
    }

    @Test
    void clipsOccupanciesToTheRequestedWindowAndExcludesTouchingBoundaries() {
        var endsAtStart = occupancy(-60, 0, 10);
        var spansWindow = occupancy(-15, 90, 2);
        var endsAfterWindow = occupancy(30, 120, 3);
        var startsAtEnd = occupancy(60, 90, 10);
        assertEquals(5L, AvailabilityService.peak(
                START, minute(60), List.of(startsAtEnd, endsAfterWindow, endsAtStart, spansWindow)));
    }

    @Test
    void doesNotDoubleCountAdjacentOccupancies() {
        assertEquals(3L, AvailabilityService.peak(
                START, minute(120), List.of(occupancy(0, 60, 3), occupancy(60, 120, 3))));
    }

    private static Occupancy occupancy(int from, int to, int units) {
        var occupancy = new Occupancy();
        occupancy.startsAt = minute(from);
        occupancy.endsAt = minute(to);
        occupancy.units = units;
        return occupancy;
    }

    private static Instant minute(int offset) {
        return START.plusSeconds(offset * 60L);
    }
}
