package ma.enset.reservations.inventory;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "inventory_resource")
class Resource {
    enum Kind { ROOM, FIELD, EQUIPMENT }

    @Id String code;
    String name;
    @Enumerated(EnumType.STRING) Kind kind;
    int stock;
    boolean active;

    protected Resource() {}
}
