package ma.enset.reservations.inventory;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
class CatalogueController {
    record ResourceInput(String code,String name,String kind,int stock,boolean active){}
    record BlockInput(String resourceCode,Instant start,Instant end,int units){}
    private final CatalogueService catalogue;
    CatalogueController(CatalogueService catalogue){this.catalogue=catalogue;}
    @GetMapping("/internal/v1/catalogue")
    List<Map<String,Object>> resources(){return catalogue.resources();}
    @GetMapping("/internal/v1/blocks")
    List<Map<String,Object>> blocks(){return catalogue.blocks();}
    @PostMapping("/internal/v1/catalogue")
    void save(@RequestBody ResourceInput input){catalogue.save(input);}
    @PostMapping("/internal/v1/blocks")
    void add(@RequestBody BlockInput input){catalogue.add(input);}
    @DeleteMapping("/internal/v1/blocks/{id}")
    void remove(@PathVariable long id){catalogue.remove(id);}
}
