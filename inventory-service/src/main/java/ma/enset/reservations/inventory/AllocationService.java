package ma.enset.reservations.inventory;

import java.time.Duration;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class AllocationService {
    private final JdbcTemplate db;
    private final ResourceRepository resources;
    private final OccupancyRepository occupancy;
    AllocationService(JdbcTemplate db,ResourceRepository resources,OccupancyRepository occupancy){
        this.db=db;this.resources=resources;this.occupancy=occupancy;
    }
    private static ResponseStatusException bad(){return new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid allocation command");}
    @Transactional
    public String execute(AllocationController.Command c){
        if(c==null || c.operationId()==null || !c.operationId().matches("[a-zA-Z0-9-]{1,80}") ||
            c.requestKey()==null || !c.requestKey().matches("[a-zA-Z0-9-]{1,80}") ||
            !List.of("ALLOCATE","CANCEL").contains(c.action()==null?"":c.action())) throw bad();
        var items=new TreeMap<String,Integer>();
        if(c.action().equals("ALLOCATE")){
            if(c.start()==null || c.end()==null || !c.start().isBefore(c.end()) ||
                Duration.between(c.start(),c.end()).compareTo(Duration.ofHours(25))>0 ||
                c.items()==null || c.items().isEmpty() || c.items().size()>50) throw bad();
            c.items().forEach((k,v)->{if(k==null||!k.matches("[a-zA-Z0-9_-]{1,40}")||v==null||v<1||v>10000)throw bad();items.put(k,v);});
        }
        String fingerprint;
        try {
            fingerprint=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(
                (c.requestKey()+"|"+c.action()+"|"+c.start()+"|"+c.end()+"|"+items).getBytes(StandardCharsets.UTF_8)));
        }catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
        // Serialize all allocation writes at pilot scale, including concurrent retries.
        db.queryForObject("select id from inventory_allocation_lock where id=1 for update",Integer.class);
        var prior=db.queryForList("select fingerprint,result from inventory_operation where operation_id=?",c.operationId());
        if(!prior.isEmpty()){
            if(!fingerprint.equals(prior.getFirst().get("fingerprint"))) throw new ResponseStatusException(HttpStatus.CONFLICT,"Operation key reused");
            return (String)prior.getFirst().get("result");
        }
        var existing=db.queryForList("select state from inventory_allocation where request_key=?",String.class,c.requestKey());
        String result="CONFLICT";
        if(c.action().equals("CANCEL")){
            if(!existing.isEmpty()){
                db.update("delete from inventory_occupancy where request_key=? and source='CONFIRMED'",c.requestKey());
                db.update("update inventory_allocation set state='CANCELLED' where request_key=?",c.requestKey());
                result="SUCCESS";
            }
        } else if(existing.isEmpty()) {
            var overlaps=occupancy.findOverlaps(c.start(),c.end());
            boolean fits=true;
            for(var item:items.entrySet()){
                var resource=resources.findById(item.getKey()).orElse(null);
                if(resource==null || !resource.active || item.getValue()>resource.stock-
                    AvailabilityService.peak(c.start(),c.end(),overlaps.stream().filter(o->o.resourceCode.equals(item.getKey())).toList())){
                    fits=false;break;
                }
            }
            if(fits){
                db.update("insert into inventory_allocation(request_key,state) values (?,'ACTIVE')",c.requestKey());
                for(var item:items.entrySet()) db.update("insert into inventory_occupancy(resource_code,starts_at,ends_at,units,source,request_key) values (?,?,?,?,?,?)",
                    item.getKey(),java.sql.Timestamp.from(c.start()),java.sql.Timestamp.from(c.end()),item.getValue(),"CONFIRMED",c.requestKey());
                result="SUCCESS";
            }
        }
        db.update("insert into inventory_operation(operation_id,fingerprint,result) values (?,?,?)",c.operationId(),fingerprint,result);
        return result;
    }
}
