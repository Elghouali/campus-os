package ma.enset.reservations.reservation;

import java.time.LocalDateTime;
import java.time.Instant;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.client.RestClientException;

@Service @Profile("demo")
class RequestService {
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final InventoryClient inventory;
    RequestService(JdbcTemplate db,TransactionTemplate tx,InventoryClient inventory){this.db=db;this.tx=tx;this.inventory=inventory;}
    static Map<String,Object> one(List<Map<String,Object>> rows){
        if(rows.size()!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return rows.getFirst();
    }
    private static ResponseStatusException conflict(){return new ResponseStatusException(HttpStatus.CONFLICT,"Action non autorisée dans cet état");}
    private static String note(String n){
        if(n==null||n.isBlank()||n.strip().length()>1000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Motif ou référence obligatoire");
        return n.strip();
    }
    Map<String,Object> event(String user,long eventId){
        return one(db.queryForList("select e.* from campus_event e join campus_club c on e.club_id=c.id where e.id=? and c.representative=? and e.requires_resources=true",eventId,user));
    }
    private static LocalDateTime time(Map<String,Object> row,String field){return ((java.sql.Timestamp)row.get(field)).toLocalDateTime();}
    private static java.time.OffsetDateTime offset(LocalDateTime t){return t.atZone(DashboardController.CASABLANCA).toOffsetDateTime();}
    List<InventoryClient.Row> available(Map<String,Object> event){
        return inventory.availability(offset(time(event,"starts_at")),offset(time(event,"ends_at")));
    }
    List<Map<String,Object>> own(String user){
        return db.queryForList("select q.id,q.event_id,q.status,e.title,case when q.status in ('CORRECTION','REJECTED') then q.note else '' end as note from campus_request q join campus_event e on e.id=q.event_id join campus_club c on e.club_id=c.id where c.representative=? order by q.id desc",user);
    }
    List<Map<String,Object>> all(){
        return db.queryForList("select q.*,e.title,c.name as club_name from campus_request q join campus_event e on e.id=q.event_id join campus_club c on e.club_id=c.id order by q.id desc");
    }
    List<Map<String,Object>> items(long id){return db.queryForList("select resource_code,units from campus_request_item where request_id=? order by resource_code",id);}
    void submit(String user,long eventId,List<String> codes,List<Integer> units){
        if(codes.size()!=units.size()||codes.size()>50)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var requested=new TreeMap<String,Integer>();
        for(int k=0;k<codes.size();k++){
            String code=codes.get(k); Integer qty=units.get(k);
            if(code==null||!code.matches("[a-zA-Z0-9_-]{1,40}")||qty==null||qty<0||qty>10000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            if(qty>0 && requested.putIfAbsent(code,qty)!=null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        if(requested.isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Choisissez au moins une ressource");
        tx.executeWithoutResult(t->{
            one(db.queryForList("select id from campus_event where id=? for update",eventId));
            var event=event(user,eventId);
            if(!List.of("DRAFT","SUBMITTED").contains(event.get("status")))throw conflict();
            var existing=db.queryForList("select * from campus_request where event_id=? for update",eventId);
            long id;
            if(existing.isEmpty()){
                db.update("insert into campus_request(event_id,status) values (?,'SUBMITTED')",eventId);
                id=db.queryForObject("select id from campus_request where event_id=?",Long.class,eventId);
            }else{
                var row=existing.getFirst();
                if(!"CORRECTION".equals(row.get("status")))throw conflict();
                id=((Number)row.get("id")).longValue();
                db.update("delete from campus_request_item where request_id=?",id);
                db.update("update campus_request set status='SUBMITTED',note='' where id=?",id);
            }
            for(var item:requested.entrySet())db.update("insert into campus_request_item(request_id,resource_code,units) values (?,?,?)",id,item.getKey(),item.getValue());
            history(id,user,"SUBMITTED","");
        });
    }
    void withdraw(String user,long id){
        tx.executeWithoutResult(t->{
            if(db.update("update campus_request set status='WITHDRAWN' where id=? and status in ('SUBMITTED','CORRECTION') and event_id in (select e.id from campus_event e join campus_club c on e.club_id=c.id where c.representative=?)",id,user)!=1)throw conflict();
            history(id,user,"WITHDRAWN","");
        });
    }
    void decision(String user,long id,String action,String rawNote){
        if("RETRY".equals(action)){execute(user,id);return;}
        String n=note(rawNote);
        tx.executeWithoutResult(t->{
            long eventId=eventId(id);
            var event=one(db.queryForList("select status from campus_event where id=? for update",eventId));
            var q=one(db.queryForList("select * from campus_request where id=? for update",id));
            if(!action.equals("CANCEL") && !List.of("DRAFT","SUBMITTED").contains(event.get("status")))throw conflict();
            String state=(String)q.get("status");
            String next=switch(action){
                case "CORRECTION" -> state.equals("SUBMITTED")?"CORRECTION":null;
                case "TRANSMIT" -> state.equals("SUBMITTED")?"TRANSMITTED":null;
                case "REJECT" -> state.equals("TRANSMITTED")?"REJECTED":null;
                case "APPROVE" -> List.of("TRANSMITTED","CONFLICT").contains(state)?"CONFIRMING":null;
                case "CANCEL" -> state.equals("CONFIRMED")?"CANCELLING":null;
                default -> null;
            };
            if(next==null)throw conflict();
            String op=List.of("CONFIRMING","CANCELLING").contains(next)?UUID.randomUUID().toString():null;
            db.update("update campus_request set status=?,note=?,operation_id=? where id=?",next,n,op,id);
            history(id,user,next,n);
            if(action.equals("CANCEL") && List.of("DRAFT","SUBMITTED","PUBLISHED").contains(event.get("status"))){
                db.update("update campus_event set status='CANCELLED',public_hidden=false where id=?",eventId);
                db.update("insert into campus_event_history(event_id,actor,action) values (?,?,'CANCELLED')",eventId,user);
            }
        });
        if(List.of("APPROVE","CANCEL").contains(action))execute(user,id);
    }
    void recoverPending(){
        for(Long id:db.queryForList("select id from campus_request where status in ('CONFIRMING','CANCELLING') order by last_attempt_at nulls first,id limit 20",Long.class)){
            try{execute("system-recovery",id);}
            catch(RuntimeException ex){org.slf4j.LoggerFactory.getLogger(RequestService.class).warn("Pending request {} could not be resumed",id);}
        }
    }
    private long eventId(long id){
        return ((Number)one(db.queryForList("select event_id from campus_request where id=?",id)).get("event_id")).longValue();
    }
    // Called under the event lock in the terminal event transaction.
    void closeForEvent(String user,long eventId){
        var rows=db.queryForList("select id,status from campus_request where event_id=? for update",eventId);
        if(rows.isEmpty())return;
        var row=rows.getFirst();
        long id=((Number)row.get("id")).longValue();
        String state=(String)row.get("status");
        if(state.equals("CONFIRMED")){
            db.update("update campus_request set status='CANCELLING',operation_id=?,last_attempt_at=null,note='' where id=?",UUID.randomUUID().toString(),id);
            history(id,user,"CANCELLING","");
        }else if(List.of("SUBMITTED","CORRECTION","TRANSMITTED","CONFLICT").contains(state)){
            db.update("update campus_request set status='WITHDRAWN',operation_id=null,note='' where id=?",id);
            history(id,user,"WITHDRAWN","");
        }
        // CONFIRMING may have succeeded remotely; replay before compensating.
    }
    void resumeEvent(String user,long eventId){
        var pending=db.queryForList("select id from campus_request where event_id=? and status in ('CONFIRMING','CANCELLING')",Long.class,eventId);
        for(long id:pending)execute(user,id);
    }
    private void execute(String user,long id){
        var q=tx.execute(t->{
            long eventId=eventId(id);
            one(db.queryForList("select id from campus_event where id=? for update",eventId));
            var row=one(db.queryForList("select q.*,e.starts_at,e.ends_at from campus_request q join campus_event e on e.id=q.event_id where q.id=?",id));
            if(List.of("CONFIRMING","CANCELLING").contains(row.get("status")))
                db.update("update campus_request set last_attempt_at=CURRENT_TIMESTAMP where id=?",id);
            return row;
        });
        String state=(String)q.get("status"); String op=(String)q.get("operation_id");
        if(!List.of("CONFIRMING","CANCELLING").contains(state)||op==null)return;
        var itemMap=new TreeMap<String,Integer>();
        for(var item:items(id))itemMap.put((String)item.get("resource_code"),((Number)item.get("units")).intValue());
        String result;
        try{
            result=inventory.allocate(new InventoryClient.AllocationCommand(op,"campus-"+id,state.equals("CONFIRMING")?"ALLOCATE":"CANCEL",offset(time(q,"starts_at")).toInstant(),offset(time(q,"ends_at")).toInstant(),itemMap));
        }catch(RestClientException ex){return;} // durable pending operation; ADE may safely replay
        if(state.equals("CANCELLING") && result.equals("CONFLICT")) return;
        boolean compensate=Boolean.TRUE.equals(tx.execute(t->{
            long eventId=eventId(id);
            var event=one(db.queryForList("select status from campus_event where id=? for update",eventId));
            boolean terminal=List.of("CANCELLED","REJECTED").contains(event.get("status"));
            String next=state.equals("CONFIRMING")?(result.equals("SUCCESS")?(terminal?"CANCELLING":"CONFIRMED"):(terminal?"WITHDRAWN":"CONFLICT")):"CANCELLED";
            String nextOp=next.equals("CANCELLING")?UUID.randomUUID().toString():op;
            if(db.update("update campus_request set status=?,operation_id=?,last_attempt_at=null where id=? and status=? and operation_id=?",next,nextOp,id,state,op)==1){
                history(id,user,next,"");
                return next.equals("CANCELLING");
            }
            return false;
        }));
        if(compensate)execute(user,id);
    }
    private void history(long id,String actor,String action,String note){db.update("insert into campus_request_history(request_id,actor,action,note) values (?,?,?,?)",id,actor,action,note);}
}
