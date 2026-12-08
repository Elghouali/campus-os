package ma.enset.reservations.reservation;

import java.time.LocalDateTime;
import java.time.Instant;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Controller @Profile("demo")
class CatalogueWebController {
    private final InventoryClient inventory;
    CatalogueWebController(InventoryClient inventory){this.inventory=inventory;}
    @GetMapping("/ade/catalogue")
    String home(Model m){
        try{
            m.addAttribute("resources",inventory.catalogue("/internal/v1/catalogue"));
            m.addAttribute("blocks",inventory.catalogue("/internal/v1/blocks"));
        }catch(RestClientException e){m.addAttribute("resources",List.of());m.addAttribute("blocks",List.of());m.addAttribute("down",true);}
        return "catalogue";
    }
    @PostMapping("/ade/catalogue")
    String save(@RequestParam String code,@RequestParam String name,@RequestParam String kind,@RequestParam int stock,
        @RequestParam(defaultValue="false") boolean active,RedirectAttributes flash){
        try{inventory.saveResource(new InventoryClient.ResourceInput(code,name,kind,stock,active));}
        catch(RestClientException e){flash.addFlashAttribute("problem","Modification refusée ou inventaire indisponible. Vérifiez les occupations existantes.");}
        return "redirect:/ade/catalogue";
    }
    @PostMapping("/ade/catalogue/blocks")
    String add(@RequestParam String resourceCode,@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) LocalDateTime end,@RequestParam int units,RedirectAttributes flash){
        try{inventory.addBlock(new InventoryClient.BlockInput(resourceCode,instant(start),instant(end),units));}
        catch(RestClientException e){flash.addFlashAttribute("problem","Blocage refusé ou inventaire indisponible. Vérifiez les occupations existantes.");}
        return "redirect:/ade/catalogue";
    }
    @PostMapping("/ade/catalogue/blocks/{id}/remove")
    String remove(@PathVariable long id,RedirectAttributes flash){
        try{inventory.removeBlock(id);}catch(RestClientException e){flash.addFlashAttribute("problem","Suppression non confirmée.");}
        return "redirect:/ade/catalogue";
    }
    private static Instant instant(LocalDateTime t){
        var offsets=DashboardController.CASABLANCA.getRules().getValidOffsets(t);
        if(offsets.size()!=1)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Heure invalide");
        return t.toInstant(offsets.getFirst());
    }
}
