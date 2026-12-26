package ma.enset.reservations.reservation;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.JdbcUserDetailsManager;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Profile;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service @Profile("demo")
class CampusService {
    private final JdbcTemplate db;
    private final JdbcUserDetailsManager users;
    private final PasswordEncoder encoder;
    private final RequestService requests;
    CampusService(JdbcTemplate db, JdbcUserDetailsManager users, PasswordEncoder encoder, RequestService requests) {
        this.db=db; this.users=users; this.encoder=encoder; this.requests=requests;
    }
    private static String required(String value, int max) {
        if(value==null || value.isBlank() || value.strip().length()>max)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Champ invalide");
        return value.strip();
    }
    private static Map<String,Object> one(List<Map<String,Object>> rows) {
        if(rows.size()!=1) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return rows.getFirst();
    }
    List<Map<String,Object>> publicClubs() {
        return db.queryForList("select c.id,c.name,c.category,c.description,c.recruiting,exists(select 1 from campus_club_visual v where v.club_id=c.id and v.kind='LOGO' and v.status='APPROVED') as has_logo from campus_club c where published=true order by name");
    }
    Map<String,Object> publicClub(long id) {
        return one(db.queryForList("select c.id,c.name,c.category,c.description,c.recruiting,exists(select 1 from campus_club_visual v where v.club_id=c.id and v.kind='LOGO' and v.status='APPROVED') as has_logo,exists(select 1 from campus_club_visual v where v.club_id=c.id and v.kind='COVER' and v.status='APPROVED') as has_cover from campus_club c where published=true and id=?",id));
    }
    private static final String PUBLIC_EVENTS = """
        select e.id,e.club_id,e.title,e.description,e.starts_at,e.ends_at,e.location,c.name as club_name
        from campus_event e join campus_club c on c.id=e.club_id
        where e.status='PUBLISHED' and e.public_hidden=false and c.published=true and (e.requires_resources=false or exists (select 1 from campus_request q where q.event_id=e.id and q.status='CONFIRMED'))
        """;
    List<Map<String,Object>> publicEvents(boolean past) {
        var now=LocalDateTime.now(DashboardController.CASABLANCA);
        return db.queryForList(PUBLIC_EVENTS+(past?" and e.ends_at < ? order by e.starts_at desc":" and e.ends_at >= ? order by e.starts_at"),now);
    }
    List<Map<String,Object>> publicClubEvents(long id) {
        return db.queryForList(PUBLIC_EVENTS+" and e.club_id=? order by e.starts_at desc",id);
    }
    List<Map<String,Object>> publicClubEvents(long id,boolean past) {
        var now=LocalDateTime.now(DashboardController.CASABLANCA);
        return db.queryForList(PUBLIC_EVENTS+" and e.club_id=?"+(past?" and e.ends_at < ? order by e.starts_at desc":" and e.ends_at >= ? order by e.starts_at"),id,now);
    }
    Map<String,Object> publicEvent(long id) { return one(db.queryForList(PUBLIC_EVENTS+" and e.id=?",id)); }
    Map<String,Object> ownClub(String username) { return one(db.queryForList("select * from campus_club where representative=?",username)); }
    List<Map<String,Object>> ownEvents(String username) {
        return db.queryForList("select e.* from campus_event e join campus_club c on c.id=e.club_id where c.representative=? order by e.starts_at desc",username);
    }
    List<Map<String,Object>> allClubs() { return db.queryForList("select * from campus_club order by name"); }
    List<Map<String,Object>> allEvents() {
        return db.queryForList("select e.*,c.name as club_name from campus_event e join campus_club c on c.id=e.club_id order by e.starts_at desc");
    }
    @Transactional
    public void createClub(String name,String category,String description,String username,String password) {
        name=required(name,100); category=required(category,60); description=required(description,2000);
        username=required(username,80);
        if(!username.matches("[a-zA-Z0-9._-]{3,80}") || password==null || password.length()<12 || password.length()>72 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Identifiant ou mot de passe invalide");
        if(users.userExists(username)) throw new ResponseStatusException(HttpStatus.CONFLICT,"Compte déjà existant");
        try {
            users.createUser(User.withUsername(username).password(encoder.encode(password)).roles("CLUB").build());
            db.update("insert into campus_club(name,category,description,representative,published) values (?,?,?,?,?)",name,category,description,username,true);
        } catch(DuplicateKeyException e) { throw new ResponseStatusException(HttpStatus.CONFLICT,"Club ou compte déjà existant"); }
    }
    @Transactional
    public void editOwnClub(String username,String description,String category,boolean recruiting) {
        int n=db.update("update campus_club set description=?,category=?,recruiting=? where representative=?",
            required(description,2000),required(category,60),recruiting,username);
        if(n!=1) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    @Transactional
    public void editClub(long id,String name,String category,String description) {
        try {
            if(db.update("update campus_club set name=?,category=?,description=? where id=?",required(name,100),required(category,60),required(description,2000),id)!=1)
                throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        } catch(DuplicateKeyException ex) {throw new ResponseStatusException(HttpStatus.CONFLICT,"Nom de club déjà utilisé");}
    }
    List<Long> editableDrafts(String username) {
        return db.queryForList("select e.id from campus_event e join campus_club c on c.id=e.club_id where c.representative=? and e.status='DRAFT' and not exists(select 1 from campus_request q where q.event_id=e.id)",Long.class,username);
    }
    @Transactional
    public void editDraft(String username,long id,String title,String description,LocalDateTime start,LocalDateTime end,String location,boolean requiresResources) {
        validateSlot(start,end,requiresResources);
        one(db.queryForList("select e.id from campus_event e join campus_club c on c.id=e.club_id where e.id=? and e.status='DRAFT' and c.representative=? for update of e,c",id,username));
        if(db.queryForObject("select count(*) from campus_request where event_id=?",Long.class,id)>0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Un brouillon avec demande ne peut pas être modifié");
        db.update("update campus_event set title=?,description=?,starts_at=?,ends_at=?,location=?,requires_resources=? where id=?",
            required(title,140),required(description,4000),start,end,required(location,160),requiresResources,id);
    }
    private static void validateSlot(LocalDateTime start,LocalDateTime end,boolean requiresResources) {
        if(start==null || end==null || !start.isBefore(end) || (requiresResources && java.time.Duration.between(start,end).compareTo(java.time.Duration.ofHours(24))>0) ||
            DashboardController.CASABLANCA.getRules().getValidOffsets(start).size()!=1 ||
            DashboardController.CASABLANCA.getRules().getValidOffsets(end).size()!=1)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Créneau invalide");
    }
    @Transactional
    public void createEvent(String username,String title,String description,LocalDateTime start,LocalDateTime end,String location,boolean requiresResources) {
        validateSlot(start,end,requiresResources);
        long club=((Number)ownClub(username).get("id")).longValue();
        db.update("insert into campus_event(club_id,title,description,starts_at,ends_at,location,status,requires_resources) values (?,?,?,?,?,?,?,?)",
            club,required(title,140),required(description,4000),start,end,required(location,160),"DRAFT",requiresResources);
    }
    @Transactional
    public void submit(String username,long id) {
        int n=db.update("update campus_event set status='SUBMITTED' where id=? and status='DRAFT' and club_id in (select id from campus_club where representative=?)",id,username);
        if(n!=1) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        history(id,username,"SUBMITTED");
    }
    @Transactional
    public void moderate(String username,long id,String decision) {
        var event=one(db.queryForList("select * from campus_event where id=? for update",id));
        String state=(String)event.get("status");
        boolean hidden=Boolean.TRUE.equals(event.get("public_hidden"));
        if(List.of("HIDE","RESTORE").contains(decision)){
            if(!state.equals("PUBLISHED") || hidden==decision.equals("HIDE"))throw transitionConflict();
            if(decision.equals("RESTORE"))requireConfirmed(id);
            db.update("update campus_event set public_hidden=? where id=?",decision.equals("HIDE"),id);
            history(id,username,decision);
            return;
        }
        if(decision.equals("PUBLISHED") && state.equals("SUBMITTED")){
            requireConfirmed(id);
        }else if(decision.equals("REJECTED") && state.equals("SUBMITTED")){
            requests.closeForEvent(username,id);
        }else if(decision.equals("CANCELLED") && List.of("DRAFT","SUBMITTED","PUBLISHED").contains(state)){
            requests.closeForEvent(username,id);
        }else throw transitionConflict();
        db.update("update campus_event set status=?,public_hidden=false where id=?",decision,id);
        history(id,username,decision);
    }
    private void requireConfirmed(long id){
        if(db.queryForObject("select count(*) from campus_event e where e.id=? and (e.requires_resources=false or exists (select 1 from campus_request q where q.event_id=e.id and q.status='CONFIRMED'))",Long.class,id)!=1)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Confirmez d'abord la réservation");
    }
    private static ResponseStatusException transitionConflict(){
        return new ResponseStatusException(HttpStatus.CONFLICT,"Transition non autorisée");
    }
    private void history(long id,String username,String action) {
        db.update("insert into campus_event_history(event_id,actor,action) values (?,?,?)",id,username,action);
    }
}
