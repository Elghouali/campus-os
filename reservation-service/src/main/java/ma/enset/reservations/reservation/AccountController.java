package ma.enset.reservations.reservation;

import java.security.Principal;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.JdbcUserDetailsManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Controller @Profile("demo")
class AccountController {
    private final AccountService accounts;
    AccountController(AccountService accounts){this.accounts=accounts;}
    @PostMapping("/ade/clubs/{id}/handover")
    String handover(@PathVariable long id,@RequestParam String username,@RequestParam String password){
        accounts.handover(id,username,password);return "redirect:/ade/clubs";
    }
}

@org.springframework.stereotype.Service @Profile("demo")
class AccountService {
    private final JdbcTemplate db;
    private final JdbcUserDetailsManager users;
    private final PasswordEncoder encoder;
    AccountService(JdbcTemplate db,JdbcUserDetailsManager users,PasswordEncoder encoder){this.db=db;this.users=users;this.encoder=encoder;}
    @Transactional
    public void handover(long id,String username,String password){
        if(username==null||!username.matches("[a-zA-Z0-9._-]{3,80}")||password==null||
            password.length()<12||password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Compte invalide");
        var rows=db.queryForList("select representative from campus_club where id=? for update",String.class,id);
        if(rows.size()!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if(users.userExists(username))throw new ResponseStatusException(HttpStatus.CONFLICT,"Identifiant déjà utilisé");
        String old=rows.getFirst();
        users.createUser(User.withUsername(username).password(encoder.encode(password)).roles("CLUB").build());
        db.update("update campus_club set representative=? where id=?",username,id);
        db.update("update users set enabled=false where username=?",old);
    }
}
