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
    private final ClubVisualService visuals;
    CampusController(CampusService campus,MediaService media,NoticeService notices,RequestService requests,ClubVisualService visuals) { this.campus=campus; this.media=media; this.notices=notices; this.requests=requests; this.visuals=visuals; }

    @GetMapping({"/","/clubs","/events"})
    String home(@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="") String category,jakarta.servlet.http.HttpServletRequest request,Model model) {
        if(q.length()>100)throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Recherche trop longue");
        String term=q.strip().toLowerCase(java.util.Locale.ROOT);
        model.addAttribute("q",q);
        if(category.length()>60)throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST);
        var clubs=campus.publicClubs();
        model.addAttribute("categories",clubs.stream().map(row->String.valueOf(row.get("category"))).distinct().sorted().toList());
        model.addAttribute("category",category);
        model.addAttribute("clubs",clubs.stream().filter(row->matches(row,term,"name","category","description")&&(category.isBlank()||category.equals(row.get("category")))).toList());
        model.addAttribute("upcoming",campus.publicEvents(false).stream().filter(row->matches(row,term,"title","description","club_name","location")).toList());
        model.addAttribute("past",campus.publicEvents(true).stream().filter(row->matches(row,term,"title","description","club_name","location")).toList());
        return switch(request.getServletPath()){case "/clubs"->"public-directory";case "/events"->"public-events";default->"campus";};
    }
    private static boolean matches(java.util.Map<String,Object> row,String term,String... keys){return term.isEmpty()||java.util.Arrays.stream(keys).anyMatch(k->String.valueOf(row.get(k)).toLowerCase(java.util.Locale.ROOT).contains(term));}
    @GetMapping("/clubs/{id}")
    String club(@PathVariable long id,Model model) {
        model.addAttribute("club",campus.publicClub(id));
        model.addAttribute("upcoming",campus.publicClubEvents(id,false));
        model.addAttribute("past",campus.publicClubEvents(id,true));
        model.addAttribute("gallery",media.clubGallery(id));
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
    @GetMapping({"/club/home","/club/profile","/club/events","/club/gallery"})
    String clubHome(Principal p,jakarta.servlet.http.HttpServletRequest request,Model model) {
        model.addAttribute("club",campus.ownClub(p.getName()));
        model.addAttribute("unread",notices.unread(p.getName()));
        var events=campus.ownEvents(p.getName());
        var ownRequests=requests.own(p.getName());
        model.addAttribute("events",events);
        model.addAttribute("recentEvents",events.stream().limit(5).toList());
        model.addAttribute("requests",ownRequests);
        model.addAttribute("confirmedCount",ownRequests.stream().filter(r->"CONFIRMED".equals(r.get("status"))).count());
        model.addAttribute("pendingCount",ownRequests.stream().filter(r->java.util.List.of("SUBMITTED","TRANSMITTED","CORRECTION","CONFLICT","CONFIRMING").contains(r.get("status"))).count());
        model.addAttribute("editableDrafts",campus.editableDrafts(p.getName()));
        return switch(request.getServletPath()){
            case "/club/profile"->{model.addAttribute("visuals",visuals.own(p.getName()));yield "club-profile";}
            case "/club/events"->"club-events";
            case "/club/gallery"->{model.addAttribute("gallery",media.ownGallery(p.getName()));yield "club-gallery";}
            default->"club-workspace";
        };
    }
    @PostMapping("/club/profile")
    String edit(Principal p,@RequestParam String description,@RequestParam String category,
                @RequestParam(defaultValue="false") boolean recruiting) {
        campus.editOwnClub(p.getName(),description,category,recruiting); return "redirect:/club/profile";
    }
    @PostMapping("/club/events")
    String create(Principal p,@RequestParam String title,@RequestParam String description,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) LocalDateTime end,@RequestParam String location,@RequestParam(defaultValue="true") boolean requiresResources) {
        campus.createEvent(p.getName(),title,description,start,end,location,requiresResources); return "redirect:/club/events";
    }
    @PostMapping("/club/events/{id}/edit")
    String editDraft(Principal p,@PathVariable long id,@RequestParam String title,@RequestParam String description,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) LocalDateTime end,@RequestParam String location,@RequestParam(defaultValue="true") boolean requiresResources){
        campus.editDraft(p.getName(),id,title,description,start,end,location,requiresResources);return "redirect:/club/events";
    }
    @PostMapping("/club/events/{id}/submit")
    String submit(Principal p,@PathVariable long id) {
        campus.submit(p.getName(),id); return "redirect:/club/events";
    }
    @GetMapping({"/ade/home","/ade/clubs","/ade/events"})
    String ade(jakarta.servlet.http.HttpServletRequest request,Model model) {
        model.addAttribute("clubs",campus.allClubs());
        model.addAttribute("events",campus.allEvents());
        var allRequests=requests.all();
        model.addAttribute("recentRequests",allRequests.stream().limit(5).toList());
        model.addAttribute("pendingCount",allRequests.stream().filter(r->java.util.List.of("SUBMITTED","TRANSMITTED","CONFLICT").contains(r.get("status"))).count());
        return switch(request.getServletPath()){case "/ade/clubs"->"ade-clubs";case "/ade/events"->"ade-events";default->"ade-workspace";};
    }
    @PostMapping("/ade/clubs")
    String createClub(@RequestParam String name,@RequestParam String category,@RequestParam String description,
                      @RequestParam String username,@RequestParam String password) {
        campus.createClub(name,category,description,username,password); return "redirect:/ade/clubs";
    }
    @PostMapping("/ade/clubs/{id}/edit")
    String editClub(@PathVariable long id,@RequestParam String name,@RequestParam String category,@RequestParam String description){
        campus.editClub(id,name,category,description);return "redirect:/ade/clubs";
    }
    @PostMapping("/ade/events/{id}/decision")
    String decision(Principal p,@PathVariable long id,@RequestParam String decision) {
        campus.moderate(p.getName(),id,decision);
        if(java.util.List.of("CANCELLED","REJECTED").contains(decision))requests.resumeEvent(p.getName(),id);
        return "redirect:/ade/events";
    }
}
