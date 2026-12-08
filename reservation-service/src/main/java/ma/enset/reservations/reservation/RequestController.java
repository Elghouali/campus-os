package ma.enset.reservations.reservation;

import java.security.Principal;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;

@Controller @Profile("demo")
class RequestController {
    private final RequestService requests;
    RequestController(RequestService requests){this.requests=requests;}
    @GetMapping("/club/requests")
    String mine(Principal p,Model m){m.addAttribute("requests",requests.own(p.getName()));return "my-requests";}
    @GetMapping("/club/events/{id}/request")
    String form(Principal p,@PathVariable long id,Model m){
        var event=requests.event(p.getName(),id);m.addAttribute("event",event);
        try{m.addAttribute("resources",requests.available(event));}catch(RestClientException e){m.addAttribute("resources",List.of());m.addAttribute("down",true);}
        return "request-form";
    }
    @PostMapping("/club/events/{id}/request")
    String submit(Principal p,@PathVariable long id,@RequestParam List<String> resource,@RequestParam List<Integer> units){
        requests.submit(p.getName(),id,resource,units);return "redirect:/club/requests";
    }
    @PostMapping("/club/requests/{id}/withdraw")
    String withdraw(Principal p,@PathVariable long id){requests.withdraw(p.getName(),id);return "redirect:/club/requests";}
    @GetMapping("/ade/requests")
    String all(Model m){var list=requests.all();m.addAttribute("requests",list);
        var items=new java.util.HashMap<Long,List<java.util.Map<String,Object>>>();
        for(var row:list){long id=((Number)row.get("id")).longValue();items.put(id,requests.items(id));}
        m.addAttribute("items",items);return "ade-requests";}
    @PostMapping("/ade/requests/{id}")
    String decide(Principal p,@PathVariable long id,@RequestParam String action,@RequestParam(defaultValue="") String note){
        requests.decision(p.getName(),id,action,note);return "redirect:/ade/requests";}
}
