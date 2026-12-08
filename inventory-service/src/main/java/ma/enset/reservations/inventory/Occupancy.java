package ma.enset.reservations.inventory;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "inventory_occupancy")
class Occupancy {
    @Id Long id;
    String resourceCode;
    Instant startsAt;
    Instant endsAt;
    int units;

    protected Occupancy() {}
}
