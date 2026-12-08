package ma.enset.reservations.reservation;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
class InventoryClient {
    enum Kind {
        ROOM("Salle"), FIELD("Terrain"), EQUIPMENT("Matériel");
        private final String label;
        Kind(String label) { this.label = label; }
        public String getLabel() { return label; }
    }

    enum Status {
        AVAILABLE("Disponible"), OCCUPIED("Occupé"), UNAVAILABLE("Indisponible");
        private final String label;
        Status(String label) { this.label = label; }
        public String getLabel() { return label; }
    }

    record Row(String code, String name, Kind kind, Status status, int freeUnits, int stock) {
        public boolean isEquipment() { return kind == Kind.EQUIPMENT; }
        public String getKindLabel() { return kind.getLabel(); }
        public String getStatusLabel() {
            return kind == Kind.ROOM && status == Status.OCCUPIED ? "Occupée" : status.getLabel();
        }
    }

    private final RestClient client;

    InventoryClient(RestClient.Builder builder,
                    @Value("${reservation.inventory-url}") URI baseUrl,
                    @Value("${reservation.inventory-password}") String password) {
        if (baseUrl.getHost() == null || !List.of("http", "https").contains(baseUrl.getScheme())
                || baseUrl.getUserInfo() != null || password.length() < 16) {
            throw new IllegalArgumentException("Invalid Inventory connection configuration");
        }
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.client = builder.baseUrl(baseUrl.toString()).requestFactory(factory)
                .defaultHeaders(h -> h.setBasicAuth("inventory-client", password)).build();
    }

    record AllocationCommand(String operationId,String requestKey,String action,java.time.Instant start,java.time.Instant end,java.util.Map<String,Integer> items) {}
    record AllocationResult(String result) {}
    String allocate(AllocationCommand command){
        var result=client.post().uri("/internal/v1/allocations").body(command).retrieve().body(AllocationResult.class);
        if(result==null || !List.of("SUCCESS","CONFLICT").contains(result.result()))
            throw new org.springframework.web.client.RestClientException("Invalid allocation response");
        return result.result();
    }
    record ResourceInput(String code,String name,String kind,int stock,boolean active){}
    record BlockInput(String resourceCode,java.time.Instant start,java.time.Instant end,int units){}
    java.util.List<java.util.Map<String,Object>> catalogue(String path){
        var rows=client.get().uri(path).retrieve().body(new ParameterizedTypeReference<java.util.List<java.util.Map<String,Object>>>() {});
        if(rows==null)throw new org.springframework.web.client.RestClientException("Invalid catalogue response");
        return rows;
    }
    void saveResource(ResourceInput x){client.post().uri("/internal/v1/catalogue").body(x).retrieve().toBodilessEntity();}
    void addBlock(BlockInput x){client.post().uri("/internal/v1/blocks").body(x).retrieve().toBodilessEntity();}
    void removeBlock(long id){client.delete().uri("/internal/v1/blocks/{id}",id).retrieve().toBodilessEntity();}
    List<Row> availability(OffsetDateTime start, OffsetDateTime end) {
        var rows = client.get()
                .uri(b -> b.path("/internal/v1/availability").queryParam("start", "{start}")
                        .queryParam("end", "{end}").build(start.toString(), end.toString()))
                .retrieve().body(new ParameterizedTypeReference<List<Row>>() {});
        if (rows == null || rows.stream().anyMatch(r -> r == null || r.kind() == null
                || r.status() == null || r.name() == null || r.freeUnits() < 0 || r.freeUnits() > r.stock())) {
            throw new org.springframework.web.client.RestClientException("Invalid Inventory response");
        }
        return rows;
    }
}
