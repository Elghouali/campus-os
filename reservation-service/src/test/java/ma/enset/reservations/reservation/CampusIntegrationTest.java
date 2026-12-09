package ma.enset.reservations.reservation;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.provisioning.JdbcUserDetailsManager;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={
 "reservation.inventory-url=http://localhost:8081",
 "reservation.inventory-password=inventory-test-only",
 "reservation.demo.club-password=club-test-only-12",
 "reservation.demo.ade-password=ade-test-only-12"
})
@ActiveProfiles("demo")
@AutoConfigureMockMvc
@Transactional
class CampusIntegrationTest {
 @Autowired CampusService campus;
 @Autowired AccountService accounts;
 @Autowired MediaService media;
 @Autowired ClubVisualService visuals;
 @Autowired JdbcTemplate db;
 @Autowired JdbcUserDetailsManager users;
 @Autowired MockMvc mvc;

 @Test void visualModerationAndRoleBoundaries() throws Exception {
   String suffix=UUID.randomUUID().toString().substring(0,8);
   String owner="visual-"+suffix;
   campus.createClub("Visual club "+suffix,"Technology","A club",owner,"strong-test-pass-123");
   long club=((Number)campus.ownClub(owner).get("id")).longValue();
   String publicPath="/clubs/"+club+"/visual/LOGO";
   var stream=new ByteArrayOutputStream();
   ImageIO.write(new BufferedImage(8,8,BufferedImage.TYPE_INT_RGB),"png",stream);
   var file=new MockMultipartFile("file","test.png","image/png",stream.toByteArray());
   mvc.perform(multipart("/club/visuals").file(file).param("kind","LOGO").with(user(owner).roles("CLUB")))
      .andExpect(status().isForbidden());
   mvc.perform(multipart("/club/visuals").file(file).param("kind","LOGO").with(user("ade-demo").roles("ADE")).with(csrf()))
      .andExpect(status().isForbidden());
   mvc.perform(multipart("/club/visuals").file(file).param("kind","LOGO").with(user(owner).roles("CLUB")).with(csrf()))
      .andExpect(status().is3xxRedirection());
   long pending=db.queryForObject("select id from campus_club_visual where club_id=? and status='PENDING'",Long.class,club);
   mvc.perform(get(publicPath)).andExpect(status().isNotFound());
   mvc.perform(get("/ade/club-visuals/"+pending+"/image").with(user(owner).roles("CLUB"))).andExpect(status().isForbidden());
   mvc.perform(post("/ade/club-visuals/"+pending).param("decision","APPROVED").with(user(owner).roles("CLUB")).with(csrf()))
      .andExpect(status().isForbidden());
   mvc.perform(post("/ade/club-visuals/"+pending).param("decision","APPROVED").with(user("ade-demo").roles("ADE")))
      .andExpect(status().isForbidden());
   visuals.upload(owner,"LOGO",file);
   assertThrows(ResponseStatusException.class,()->visuals.moderate(pending,"APPROVED"));
   long replacement=db.queryForObject("select id from campus_club_visual where club_id=? and status='PENDING'",Long.class,club);
   mvc.perform(post("/ade/club-visuals/"+replacement).param("decision","APPROVED").with(user("ade-demo").roles("ADE")).with(csrf()))
      .andExpect(status().is3xxRedirection());
   mvc.perform(get(publicPath)).andExpect(status().isOk()).andExpect(content().contentType("image/jpeg"))
      .andExpect(header().string("Cache-Control","no-store")).andExpect(header().string("X-Content-Type-Options","nosniff"));
   byte[] approved=visuals.publicImage(club,"LOGO");
   visuals.upload(owner,"LOGO",file);
   assertArrayEquals(approved,visuals.publicImage(club,"LOGO"));
   db.update("update campus_club set published=false where id=?",club);
   mvc.perform(get(publicPath)).andExpect(status().isNotFound());
   assertThrows(ResponseStatusException.class,()->visuals.upload(owner,"INVALID",file));
   var fake=new MockMultipartFile("file","fake.png","image/png","not an image".getBytes(java.nio.charset.StandardCharsets.UTF_8));
   assertThrows(ResponseStatusException.class,()->visuals.upload(owner,"COVER",fake));
   assertEquals(0L,db.queryForObject("select count(*) from campus_club_visual where club_id=? and kind='COVER'",Long.class,club));
 }

 @Test void publicGalleryRequiresApprovalAndHandoverRevokesAccess() throws Exception{
   String suffix=UUID.randomUUID().toString().substring(0,8);
   String owner="owner-"+suffix, replacement="new-"+suffix;
   campus.createClub("Test club "+suffix,"Technology","A club",owner,"strong-test-pass-123");
   long club=((Number)campus.ownClub(owner).get("id")).longValue();
   campus.createEvent(owner,"Event "+suffix,"Description",LocalDateTime.parse("2030-05-15T10:00"),LocalDateTime.parse("2030-05-15T11:00"),"External venue",false);
   long event=((Number)campus.ownEvents(owner).getFirst().get("id")).longValue();
   assertThrows(ResponseStatusException.class,()->campus.publicEvent(event));
   // Tests use a real JPEG re-encoded from a small PNG, not a claimed MIME type.
   var stream=new ByteArrayOutputStream();
   ImageIO.write(new BufferedImage(8,8,BufferedImage.TYPE_INT_RGB),"png",stream);
   var file=new MockMultipartFile("file","test.png","image/png",stream.toByteArray());
   media.upload(owner,event,"Test photo",file);
   long photo=db.queryForObject("select id from campus_media where event_id=?",Long.class,event);
   assertThrows(ResponseStatusException.class,()->media.image(photo,false));
   campus.submit(owner,event);campus.moderate("ade-demo",event,"PUBLISHED");
   assertTrue(media.gallery(event).isEmpty());
   media.moderate(photo,"APPROVED");
   assertEquals(1,media.gallery(event).size());
   assertTrue(media.image(photo,false).length>0);
   campus.moderate("ade-demo",event,"HIDE");
   assertThrows(ResponseStatusException.class,()->campus.publicEvent(event));
   assertThrows(ResponseStatusException.class,()->media.image(photo,false));
   assertTrue(media.gallery(event).isEmpty());
   campus.moderate("ade-demo",event,"RESTORE");
   assertEquals(1,media.gallery(event).size());
   media.moderate(photo,"REJECTED");
   assertTrue(media.gallery(event).isEmpty());
   accounts.handover(club,replacement,"new-strong-test-pass-123");
   assertFalse(users.loadUserByUsername(owner).isEnabled());
   assertTrue(users.loadUserByUsername(replacement).isEnabled());
   assertEquals(event,((Number)campus.ownEvents(replacement).getFirst().get("id")).longValue());
   assertTrue(campus.ownEvents(owner).isEmpty());
   mvc.perform(get("/club/home").with(user(owner).roles("CLUB"))).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
 }
}
