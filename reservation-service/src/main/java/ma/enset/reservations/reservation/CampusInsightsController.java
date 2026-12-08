package ma.enset.reservations.reservation;

import java.security.Principal;
import java.time.YearMonth;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller @Profile("demo")
class CampusInsightsController {
    private final JdbcTemplate db;
    CampusInsightsController(JdbcTemplate db){this.db=db;}
    @GetMapping("/calendar")
    String calendar(@RequestParam(required=false) String month,Model m){
        YearMonth selected;
        try{selected=month==null?YearMonth.now(DashboardController.CASABLANCA):YearMonth.parse(month);}
        catch(java.time.DateTimeException e){throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Mois invalide");}
        m.addAttribute("month",selected.toString());m.addAttribute("previous",selected.minusMonths(1).toString());m.addAttribute("next",selected.plusMonths(1).toString());
        m.addAttribute("events",db.queryForList("""
            select e.id,e.title,e.starts_at,e.location,c.name as club_name from campus_event e join campus_club c on c.id=e.club_id
            where e.status='PUBLISHED' and c.published=true
            and (e.requires_resources=false or exists(select 1 from campus_request q where q.event_id=e.id and q.status='CONFIRMED'))
            and e.starts_at < ? and e.ends_at >= ? order by e.starts_at
            """,selected.plusMonths(1).atDay(1).atStartOfDay(),selected.atDay(1).atStartOfDay()));
        return "calendar";
    }
    @GetMapping("/club/activity")
    String clubActivity(Principal p,Model m){
        m.addAttribute("updates",db.queryForList("""
            select h.action,h.occurred_at,h.note,e.title from campus_request_history h join campus_request q on q.id=h.request_id
            join campus_event e on e.id=q.event_id join campus_club c on c.id=e.club_id
            where c.representative=? order by h.occurred_at desc
            """,p.getName()));
        m.addAttribute("publications",db.queryForList("""
            select h.action,h.occurred_at,e.title from campus_event_history h join campus_event e on e.id=h.event_id
            join campus_club c on c.id=e.club_id where c.representative=? order by h.occurred_at desc
            """,p.getName()));return "activity";
    }
    @GetMapping("/ade/report")
    String report(Model m){
        m.addAttribute("requests",db.queryForList("select status,count(*) as total from campus_request group by status order by status"));
        m.addAttribute("events",db.queryForList("select status,count(*) as total from campus_event group by status order by status"));
        m.addAttribute("clubs",db.queryForObject("select count(*) from campus_club",Long.class));
        m.addAttribute("updates",db.queryForList("""
            select h.action,h.actor,h.occurred_at,h.note,e.title from campus_request_history h join campus_request q on q.id=h.request_id
            join campus_event e on e.id=q.event_id order by h.occurred_at desc
            """));return "report";
    }
}
