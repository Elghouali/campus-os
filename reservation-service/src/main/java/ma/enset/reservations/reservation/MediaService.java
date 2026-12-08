package ma.enset.reservations.reservation;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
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
    MediaService(JdbcTemplate db){this.db=db;}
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
    @Transactional
    public void upload(String username,long eventId,String caption,MultipartFile file){
        if(caption==null||caption.isBlank()||caption.strip().length()>180||file==null||file.isEmpty()||file.getSize()>3_000_000)
            throw bad();
        if(db.queryForObject("select count(*) from campus_event e join campus_club c on c.id=e.club_id where e.id=? and c.representative=? and e.status not in ('CANCELLED','REJECTED')",Long.class,eventId,username)!=1)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        byte[] bytes=sanitize(file);
        var rows=db.queryForList("select e.id from campus_event e join campus_club c on c.id=e.club_id where e.id=? and c.representative=? and e.status not in ('CANCELLED','REJECTED') for update",Long.class,eventId,username);
        if(rows.size()!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if(db.queryForObject("select count(*) from campus_media where event_id=? and status<>'REJECTED'",Long.class,eventId)>=6)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Six images maximum");
        db.update("insert into campus_media(event_id,caption,image_data,status) values (?,?,?,'PENDING')",eventId,caption.strip(),Base64.getEncoder().encodeToString(bytes));
    }
    static byte[] sanitize(MultipartFile file){
        if(file==null||file.isEmpty()||file.getSize()>3_000_000)throw bad();
        // Re-encode supported raster images; remove embedded metadata, reject huge pixel dimensions.
        byte[] bytes;
        try(var input=ImageIO.createImageInputStream(file.getInputStream())){
            if(input==null)throw bad();
            var readers=ImageIO.getImageReaders(input);
            if(!readers.hasNext())throw bad();
            var reader=readers.next();
            try{
                reader.setInput(input,true,true);
                String format=reader.getFormatName().toLowerCase(Locale.ROOT);
                if(!List.of("jpeg","jpg","png").contains(format)||reader.getWidth(0)>2000||reader.getHeight(0)>2000)throw bad();
                BufferedImage source=reader.read(0);
                BufferedImage safe=new BufferedImage(source.getWidth(),source.getHeight(),BufferedImage.TYPE_INT_RGB);
                var g=safe.createGraphics();
                try{g.setColor(Color.WHITE);g.fillRect(0,0,safe.getWidth(),safe.getHeight());g.drawImage(source,0,0,null);}
                finally{g.dispose();}
                var out=new ByteArrayOutputStream();
                if(!ImageIO.write(safe,"jpeg",out))throw bad();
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
