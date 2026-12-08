package ma.enset.reservations.reservation;

import java.security.Principal;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@Controller @Profile("demo")
class MediaController {
    private final MediaService media;
    private final ClubVisualService visuals;
    MediaController(MediaService media,ClubVisualService visuals){this.media=media;this.visuals=visuals;}
    @GetMapping("/media/{id}")
    ResponseEntity<byte[]> publicImage(@PathVariable long id){return jpeg(media.image(id,false));}
    @GetMapping("/ade/media/{id}")
    ResponseEntity<byte[]> privateImage(@PathVariable long id){return jpeg(media.image(id,true));}
    private static ResponseEntity<byte[]> jpeg(byte[] image){
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).cacheControl(CacheControl.noStore())
            .header("X-Content-Type-Options","nosniff").body(image);
    }
    @PostMapping("/club/events/{id}/media")
    String upload(Principal p,@PathVariable long id,@RequestParam String caption,@RequestParam MultipartFile file){
        media.upload(p.getName(),id,caption,file);return "redirect:/club/events";
    }
    @GetMapping("/ade/media")
    String pending(Model model){model.addAttribute("media",media.pending());model.addAttribute("visuals",visuals.moderation());return "media-moderation";}
    @PostMapping("/ade/media/{id}")
    String moderate(@PathVariable long id,@RequestParam String decision){media.moderate(id,decision);return "redirect:/ade/media";}
}
