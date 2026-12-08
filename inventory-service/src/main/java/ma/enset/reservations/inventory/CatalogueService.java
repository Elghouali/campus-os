package ma.enset.reservations.inventory;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class CatalogueService {
    private final JdbcTemplate db;
    private final OccupancyRepository occupancy;
    private final ResourceRepository resources;
    CatalogueService(JdbcTemplate db,OccupancyRepository occupancy,ResourceRepository resources){this.db=db;this.occupancy=occupancy;this.resources=resources;}
    List<Map<String,Object>> resources(){return db.queryForList("select code,name,kind,stock,active from inventory_resource order by kind,name");}
    List<Map<String,Object>> blocks(){return db.queryForList("select id,resource_code,starts_at,ends_at,units from inventory_occupancy where source='EXTERNAL' order by starts_at desc");}
    private void lock(){db.queryForObject("select id from inventory_allocation_lock where id=1 for update",Integer.class);}
    private static ResponseStatusException bad(){return new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid resource or block");}
    private static ResponseStatusException conflict(){return new ResponseStatusException(HttpStatus.CONFLICT,"Existing occupation would be affected");}
    @Transactional
    public void save(CatalogueController.ResourceInput x){
        if(x==null||x.code()==null||!x.code().matches("[a-zA-Z0-9_-]{1,40}")||x.name()==null||x.name().isBlank()||x.name().length()>120||
            !List.of("ROOM","FIELD","EQUIPMENT").contains(x.kind()==null?"":x.kind())||x.stock()<1||x.stock()>10000||(!x.kind().equals("EQUIPMENT")&&x.stock()!=1))throw bad();
        lock();
        var old=resources.findById(x.code()).orElse(null);
        if(old==null){
            db.update("insert into inventory_resource(code,name,kind,stock,active) values (?,?,?,?,?)",x.code(),x.name().strip(),x.kind(),x.stock(),x.active());return;
        }
        if(!old.kind.name().equals(x.kind()))throw bad();
        Instant start=Instant.now(),end=Instant.parse("9999-01-01T00:00:00Z");
        var future=occupancy.findOverlaps(start,end).stream().filter(o->o.resourceCode.equals(x.code())).toList();
        long peak=AvailabilityService.peak(start,end,future);
        if(peak>x.stock()||(!x.active()&&peak>0))throw conflict();
        db.update("update inventory_resource set name=?,stock=?,active=? where code=?",x.name().strip(),x.stock(),x.active(),x.code());
    }
    @Transactional
    public void add(CatalogueController.BlockInput x){
        if(x==null||x.resourceCode()==null||x.start()==null||x.end()==null||!x.start().isBefore(x.end())||x.units()<1)throw bad();
        lock();
        var resource=resources.findById(x.resourceCode()).orElseThrow(CatalogueService::bad);
        var overlaps=occupancy.findOverlaps(x.start(),x.end()).stream().filter(o->o.resourceCode.equals(x.resourceCode())).toList();
        if(!resource.active||x.units()>resource.stock-AvailabilityService.peak(x.start(),x.end(),overlaps))throw conflict();
        db.update("insert into inventory_occupancy(resource_code,starts_at,ends_at,units,source) values (?,?,?,?,?)",
            x.resourceCode(),java.sql.Timestamp.from(x.start()),java.sql.Timestamp.from(x.end()),x.units(),"EXTERNAL");
    }
    @Transactional
    public void remove(long id){lock();if(db.update("delete from inventory_occupancy where id=? and source='EXTERNAL'",id)!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND);}
}
