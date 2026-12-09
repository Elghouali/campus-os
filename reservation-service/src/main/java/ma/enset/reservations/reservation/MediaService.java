package ma.enset.reservations.reservation;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.util.concurrent.Semaphore;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service @Profile("demo")
class MediaService {
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    // Shared by gallery and club visuals: bound simultaneous untrusted raster decoding.
    private static final Semaphore DECODERS = new Semaphore(2);
    MediaService(JdbcTemplate db,TransactionTemplate tx){this.db=db;this.tx=tx;}
    private static final String PUBLIC="m.status='APPROVED' and e.status='PUBLISHED' and e.public_hidden=false and c.published=true and (e.requires_resources=false or exists(select 1 from campus_request q where q.event_id=e.id and q.status='CONFIRMED'))";
    private static final String JOIN=" from campus_media m join campus_event e on e.id=m.event_id join campus_club c on c.id=e.club_id ";
    List<Map<String,Object>> gallery(long eventId){
        return db.queryForList("select m.id,m.caption"+JOIN+"where e.id=? and "+PUBLIC+" order by m.id",eventId);
    }
    List<Map<String,Object>> clubGallery(long clubId){
        return db.queryForList("select m.id,m.caption,e.title"+JOIN+"where c.id=? and "+PUBLIC+" order by e.starts_at desc,m.id",clubId);
    }
    List<Map<String,Object>> ownGallery(String user){
        return db.queryForList("select m.id,m.caption,m.status,e.title from campus_media m join campus_event e on e.id=m.event_id join campus_club c on c.id=e.club_id where c.representative=? order by m.id desc",user);
    }
    List<Map<String,Object>> pending(){
        return db.queryForList("select m.id,m.caption,m.status,e.title,c.name as club_name"+JOIN+"where m.status in ('PENDING','APPROVED') order by m.id");
    }
    byte[] image(long id,boolean admin){
        String sql="select m.image_data"+JOIN+"where m.id=?"+(admin?"":" and "+PUBLIC);
        var rows=db.queryForList(sql,String.class,id);
        if(rows.size()!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return Base64.getDecoder().decode(rows.getFirst());
    }
    public void upload(String username,long eventId,String caption,MultipartFile file){
        if(caption==null||caption.isBlank()||caption.strip().length()>180||file==null||file.isEmpty()||file.getSize()>3_000_000)
            throw bad();
        if(db.queryForObject("select count(*) from campus_event e join campus_club c on c.id=e.club_id where e.id=? and c.representative=? and e.status not in ('CANCELLED','REJECTED')",Long.class,eventId,username)!=1)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        byte[] bytes=sanitize(file);
        tx.executeWithoutResult(status -> {
            var rows=db.queryForList("select e.id from campus_event e join campus_club c on c.id=e.club_id where e.id=? and c.representative=? and e.status not in ('CANCELLED','REJECTED') for update of e,c",Long.class,eventId,username);
            if(rows.size()!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            if(db.queryForObject("select count(*) from campus_media where event_id=? and status<>'REJECTED'",Long.class,eventId)>=6)
                throw new ResponseStatusException(HttpStatus.CONFLICT,"Six images maximum");
            db.update("insert into campus_media(event_id,caption,image_data,status) values (?,?,?,'PENDING')",eventId,caption.strip(),Base64.getEncoder().encodeToString(bytes));
        });
    }
    static byte[] sanitize(MultipartFile file){
        if(file==null||file.isEmpty()||file.getSize()>3_000_000)throw bad();
        if(!DECODERS.tryAcquire())
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Traitement des images occupé, réessayez");
        try {
            return decodeRaster(file);
        } finally {
            DECODERS.release();
        }
    }
    private static byte[] decodeRaster(MultipartFile file){
        // Bounded input size, no ImageIO disk cache, strip all original metadata.
        byte[] bytes;
        try(var stream=file.getInputStream();var input=new MemoryCacheImageInputStream(stream)){
            var readers=ImageIO.getImageReaders(input);
            if(!readers.hasNext())throw bad();
            var reader=readers.next();
            try{
                reader.setInput(input,true,true);
                String format=reader.getFormatName().toLowerCase(Locale.ROOT);
                int width=reader.getWidth(0),height=reader.getHeight(0);
                if(!List.of("jpeg","jpg","png").contains(format)||width<1||height<1||width>2000||height>2000)throw bad();
                BufferedImage source=reader.read(0);
                if(source==null)throw bad();
                BufferedImage safe=new BufferedImage(source.getWidth(),source.getHeight(),BufferedImage.TYPE_INT_RGB);
                var g=safe.createGraphics();
                try{g.setColor(Color.WHITE);g.fillRect(0,0,safe.getWidth(),safe.getHeight());g.drawImage(source,0,0,null);}
                finally{g.dispose();source.flush();}
                var out=new ByteArrayOutputStream();
                try{if(!ImageIO.write(safe,"jpeg",out))throw bad();}
                finally{safe.flush();}
                bytes=out.toByteArray();
                if(bytes.length>1_500_000)throw bad();
            }finally{reader.dispose();}
        }catch(IOException ex){throw bad();}
        return bytes;
    }
    @Transactional
    public void moderate(long id,String decision){
        if(!List.of("APPROVED","REJECTED").contains(decision))throw bad();
        if(db.update("update campus_media set status=?,image_data=case when ?='REJECTED' then '' else image_data end where id=? and (status='PENDING' or (status='APPROVED' and ?='REJECTED'))",decision,decision,id,decision)!=1)
            throw new ResponseStatusException(HttpStatus.CONFLICT);
    }
    private static ResponseStatusException bad(){return new ResponseStatusException(HttpStatus.BAD_REQUEST,"Image JPEG/PNG invalide (max 3 Mo et 2000×2000)");}
}
