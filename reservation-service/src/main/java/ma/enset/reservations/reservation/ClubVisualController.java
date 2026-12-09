package ma.enset.reservations.reservation;

import java.security.Principal;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Controller @Profile("demo")
class ClubVisualController {
    private final ClubVisualService visuals;
    ClubVisualController(ClubVisualService visuals){this.visuals=visuals;}
    @GetMapping("/clubs/{id}/visual/{kind}")
    ResponseEntity<byte[]> publicVisual(@PathVariable long id,@PathVariable String kind){return jpeg(visuals.publicImage(id,kind));}
    @GetMapping("/ade/club-visuals/{id}/image")
    ResponseEntity<byte[]> adminVisual(@PathVariable long id){return jpeg(visuals.adminImage(id));}
    @PostMapping("/club/visuals")
    String upload(Principal p,@RequestParam String kind,@RequestParam MultipartFile file){
        visuals.upload(p.getName(),kind,file);return "redirect:/club/profile";
    }
    @PostMapping("/ade/club-visuals/{id}")
    String moderate(@PathVariable long id,@RequestParam String decision){
        visuals.moderate(id,decision);return "redirect:/ade/media";
    }
    private static ResponseEntity<byte[]> jpeg(byte[] bytes){
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).cacheControl(CacheControl.noStore())
            .header("X-Content-Type-Options","nosniff").body(bytes);
    }
}

@Service @Profile("demo")
class ClubVisualService {
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    ClubVisualService(JdbcTemplate db,TransactionTemplate tx){this.db=db;this.tx=tx;}
    private static void kind(String kind){
        if(!List.of("LOGO","COVER").contains(kind))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    }
    private static <T> T one(List<T> rows){
        if(rows.size()!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return rows.getFirst();
    }
    List<Map<String,Object>> moderation(){
        return db.queryForList("select v.id,v.kind,v.status,c.name as club_name from campus_club_visual v join campus_club c on c.id=v.club_id order by v.status desc,v.id");
    }
    List<Map<String,Object>> own(String user){
        return db.queryForList("select v.id,v.kind,v.status from campus_club_visual v join campus_club c on c.id=v.club_id where c.representative=? order by v.kind,v.status",user);
    }
    byte[] publicImage(long club,String kind){
        kind(kind);
        return Base64.getDecoder().decode(one(db.queryForList("select v.image_data from campus_club_visual v join campus_club c on c.id=v.club_id where c.id=? and c.published=true and v.kind=? and v.status='APPROVED'",String.class,club,kind)));
    }
    byte[] adminImage(long id){
        return Base64.getDecoder().decode(one(db.queryForList("select image_data from campus_club_visual where id=?",String.class,id)));
    }
    public void upload(String user,String kind,MultipartFile file){
        kind(kind);
        long club=one(db.queryForList("select id from campus_club where representative=?",Long.class,user));
        byte[] bytes=MediaService.sanitize(file);
        tx.executeWithoutResult(status -> {
            one(db.queryForList("select id from campus_club where id=? and representative=? for update",Long.class,club,user));
            // New ID on every replacement: a stale moderation action cannot approve different bytes.
            db.update("delete from campus_club_visual where club_id=? and kind=? and status='PENDING'",club,kind);
            db.update("insert into campus_club_visual(club_id,kind,status,image_data) values (?,?,'PENDING',?)",club,kind,Base64.getEncoder().encodeToString(bytes));
        });
    }
    @Transactional
    public void moderate(long id,String decision){
        if(!List.of("APPROVED","REJECTED").contains(decision))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        long club=one(db.queryForList("select club_id from campus_club_visual where id=?",Long.class,id));
        one(db.queryForList("select id from campus_club where id=? for update",Long.class,club));
        var row=one(db.queryForList("select kind,status from campus_club_visual where id=?",id));
        if(decision.equals("REJECTED")){db.update("delete from campus_club_visual where id=?",id);return;}
        if(!row.get("status").equals("PENDING"))throw new ResponseStatusException(HttpStatus.CONFLICT);
        db.update("delete from campus_club_visual where club_id=? and kind=? and status='APPROVED'",club,row.get("kind"));
        db.update("update campus_club_visual set status='APPROVED' where id=?",id);
    }
}
