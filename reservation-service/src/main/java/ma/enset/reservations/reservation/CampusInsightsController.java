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
    private final NoticeService notices;
    CampusInsightsController(JdbcTemplate db,NoticeService notices){this.db=db;this.notices=notices;}
    @GetMapping("/calendar")
    String calendar(@RequestParam(required=false) String month,Model m){
        YearMonth selected;
        try{selected=month==null?YearMonth.now(DashboardController.CASABLANCA):YearMonth.parse(month);}
        catch(java.time.DateTimeException e){throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Mois invalide");}
        m.addAttribute("month",selected.toString());m.addAttribute("previous",selected.minusMonths(1).toString());m.addAttribute("next",selected.plusMonths(1).toString());
        m.addAttribute("events",db.queryForList("""
            select e.id,e.title,e.starts_at,e.location,c.name as club_name from campus_event e join campus_club c on c.id=e.club_id
            where e.status='PUBLISHED' and e.public_hidden=false and c.published=true
            and (e.requires_resources=false or exists(select 1 from campus_request q where q.event_id=e.id and q.status='CONFIRMED'))
            and e.starts_at < ? and e.ends_at >= ? order by e.starts_at
            """,selected.plusMonths(1).atDay(1).atStartOfDay(),selected.atDay(1).atStartOfDay()));
        return "calendar";
    }
    @GetMapping("/club/activity")
    String clubActivity(Principal p,Model m){
        m.addAttribute("unread",notices.unread(p.getName()));
        m.addAttribute("updates",db.queryForList("""
            select h.action,h.occurred_at,case when h.action in ('CORRECTION','REJECTED') then h.note else '' end as note,e.title from campus_request_history h join campus_request q on q.id=h.request_id
            join campus_event e on e.id=q.event_id join campus_club c on c.id=e.club_id
            where c.representative=? order by h.occurred_at desc
            """,p.getName()));
        m.addAttribute("publications",db.queryForList("""
            select h.action,h.occurred_at,e.title from campus_event_history h join campus_event e on e.id=h.event_id
            join campus_club c on c.id=e.club_id where c.representative=? order by h.occurred_at desc
            """,p.getName()));return "activity";
    }
    @PostMapping("/club/activity/read")
    String read(Principal p){notices.markRead(p.getName());return "redirect:/club/activity";}
    @GetMapping("/ade/report.csv")
    org.springframework.http.ResponseEntity<byte[]> export(){
        var csv=new StringBuilder("module,status,total\n");
        for(String table:List.of("campus_request","campus_event")){
            for(var row:db.queryForList("select status,count(*) as total from "+table+" group by status order by status"))
                csv.append(table.equals("campus_request")?"reservation":"event").append(',').append(row.get("status")).append(',').append(row.get("total")).append('\n');
        }
        return org.springframework.http.ResponseEntity.ok()
            .header("Content-Disposition","attachment; filename=enset-campus-report.csv")
            .contentType(new org.springframework.http.MediaType("text","csv",java.nio.charset.StandardCharsets.UTF_8))
            .cacheControl(org.springframework.http.CacheControl.noStore()).body(csv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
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
