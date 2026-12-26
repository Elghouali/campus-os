package ma.enset.reservations.reservation;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
@ControllerAdvice @Profile("demo")
class WorkspaceViewAdvice {
 @ModelAttribute("workspaceRole") String role(Authentication auth){
  if(auth==null)return "";
  return auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_ADE"))?"ADE":auth.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_CLUB"))?"CLUB":"";
 }
 @ModelAttribute("activePath") String path(HttpServletRequest request){return request.getServletPath();}
}