package ma.enset.reservations.inventory;

import java.time.Instant;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
class AllocationController {
    record Command(String operationId,String requestKey,String action,Instant start,Instant end,Map<String,Integer> items) {}
    record Result(String result) {}
    private final AllocationService service;
    AllocationController(AllocationService service){this.service=service;}
    @PostMapping("/internal/v1/allocations")
    Result execute(@RequestBody Command command){return new Result(service.execute(command));}
}
