package ma.enset.reservations.reservation;

import java.security.Principal;
import java.time.LocalDateTime;
import org.springframework.context.annotation.Profile;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller @Profile("demo")
class CampusController {
    private final CampusService campus;
    private final MediaService media;
    private final NoticeService notices;
    private final RequestService requests;
    CampusController(CampusService campus,MediaService media,NoticeService notices,RequestService requests) { this.campus=campus; this.media=media; this.notices=notices; this.requests=requests; }

    @GetMapping({"/","/clubs","/events"})
    String home(@RequestParam(defaultValue="") String q,Model model) {
        if(q.length()>100)throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Recherche trop longue");
        String term=q.strip().toLowerCase(java.util.Locale.ROOT);
        model.addAttribute("q",q);
        model.addAttribute("clubs",campus.publicClubs().stream().filter(row->matches(row,term,"name","category","description")).toList());
        model.addAttribute("upcoming",campus.publicEvents(false).stream().filter(row->matches(row,term,"title","description","club_name","location")).toList());
        model.addAttribute("past",campus.publicEvents(true).stream().filter(row->matches(row,term,"title","description","club_name","location")).toList());
        return "campus";
    }
    private static boolean matches(java.util.Map<String,Object> row,String term,String... keys){return term.isEmpty()||java.util.Arrays.stream(keys).anyMatch(k->String.valueOf(row.get(k)).toLowerCase(java.util.Locale.ROOT).contains(term));}
    @GetMapping("/clubs/{id}")
    String club(@PathVariable long id,Model model) {
        model.addAttribute("club",campus.publicClub(id));
        model.addAttribute("events",campus.publicClubEvents(id));
        return "public-club";
    }
    @GetMapping("/events/{id}")
    String event(@PathVariable long id,Model model) {
        model.addAttribute("event",campus.publicEvent(id)); model.addAttribute("gallery",media.gallery(id)); return "public-event";
    }
    @GetMapping("/workspace")
    String workspace(org.springframework.security.core.Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_ADE"))?"redirect:/ade/home":"redirect:/club/home";
    }
    @GetMapping("/club/home")
    String clubHome(Principal p,Model model) {
        model.addAttribute("club",campus.ownClub(p.getName()));
        model.addAttribute("unread",notices.unread(p.getName()));
        model.addAttribute("events",campus.ownEvents(p.getName())); return "club-workspace";
    }
    @PostMapping("/club/profile")
    String edit(Principal p,@RequestParam String description,@RequestParam String category,
                @RequestParam(defaultValue="false") boolean recruiting) {
        campus.editOwnClub(p.getName(),description,category,recruiting); return "redirect:/club/home";
    }
    @PostMapping("/club/events")
    String create(Principal p,@RequestParam String title,@RequestParam String description,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) LocalDateTime end,@RequestParam String location,@RequestParam(defaultValue="true") boolean requiresResources) {
        campus.createEvent(p.getName(),title,description,start,end,location,requiresResources); return "redirect:/club/home";
    }
    @PostMapping("/club/events/{id}/submit")
    String submit(Principal p,@PathVariable long id) {
        campus.submit(p.getName(),id); return "redirect:/club/home";
    }
    @GetMapping("/ade/home")
    String ade(Model model) {
        model.addAttribute("clubs",campus.allClubs());
        model.addAttribute("events",campus.allEvents()); return "ade-workspace";
    }
    @PostMapping("/ade/clubs")
    String createClub(@RequestParam String name,@RequestParam String category,@RequestParam String description,
                      @RequestParam String username,@RequestParam String password) {
        campus.createClub(name,category,description,username,password); return "redirect:/ade/home";
    }
    @PostMapping("/ade/events/{id}/decision")
    String decision(Principal p,@PathVariable long id,@RequestParam String decision) {
        campus.moderate(p.getName(),id,decision);
        if(java.util.List.of("CANCELLED","REJECTED").contains(decision))requests.resumeEvent(p.getName(),id);
        return "redirect:/ade/home";
    }
}
