package ma.enset.reservations.inventory;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface OccupancyRepository extends JpaRepository<Occupancy, Long> {
    @Query("select o from Occupancy o where o.startsAt < :end and o.endsAt > :start")
    List<Occupancy> findOverlaps(@Param("start") Instant start, @Param("end") Instant end);
}
