package ma.enset.reservations.reservation;

import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.JdbcUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration
class WebSecurity {
    @Bean PasswordEncoder passwordEncoder() { return PasswordEncoderFactories.createDelegatingPasswordEncoder(); }

    @Bean @Profile("demo")
    JdbcUserDetailsManager campusUsers(DataSource dataSource) { return new JdbcUserDetailsManager(dataSource); }

    @Bean @Profile("demo")
    ApplicationRunner seedDemo(JdbcUserDetailsManager users, PasswordEncoder encoder, JdbcTemplate db,
        TransactionTemplate tx,
        @Value("${reservation.demo.club-password}") String clubPassword,
        @Value("${reservation.demo.ade-password}") String adePassword) {
        if (clubPassword.length() < 12 || adePassword.length() < 12 || clubPassword.equals(adePassword)) {
            throw new IllegalArgumentException("The two demo passwords must be different and have at least 12 characters");
        }
        return args -> tx.executeWithoutResult(status -> {
            if (!users.userExists("club-demo")) users.createUser(User.withUsername("club-demo").password(encoder.encode(clubPassword)).roles("CLUB").build());
            if (!users.userExists("ade-demo")) users.createUser(User.withUsername("ade-demo").password(encoder.encode(adePassword)).roles("ADE").build());
            if (db.queryForObject("select count(*) from campus_club where name = ?", Long.class, "Club démo") == 0) {
                db.update("insert into campus_club(name,category,description,representative,published) values (?,?,?,?,?)",
                    "Club démo", "Technologie", "Profil fictif pour tester le portail ENSET Campus.", "club-demo", true);
            }
        });
    }

    @Bean @Profile("!demo")
    SecurityFilterChain disabledOutsideDemo(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(registry -> registry.anyRequest().denyAll()).build();
    }

    @Bean @Profile("demo")
    SecurityFilterChain demoWebFilter(HttpSecurity http, JdbcTemplate db) throws Exception {
        return http.headers(h->h.contentSecurityPolicy(c->c.policyDirectives("default-src 'self'; script-src 'none'; style-src 'self'; img-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'"))).addFilterAfter(new org.springframework.web.filter.OncePerRequestFilter() {
            @Override protected void doFilterInternal(jakarta.servlet.http.HttpServletRequest request,jakarta.servlet.http.HttpServletResponse response,jakarta.servlet.FilterChain chain) throws java.io.IOException,jakarta.servlet.ServletException {
                var auth=org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
                if(auth!=null && auth.isAuthenticated() && !(auth instanceof org.springframework.security.authentication.AnonymousAuthenticationToken)) {
                    if(db.queryForObject("select count(*) from users where username=? and enabled=false",Long.class,auth.getName())>0) {
                        var session=request.getSession(false);if(session!=null)session.invalidate();
                        org.springframework.security.core.context.SecurityContextHolder.clearContext();
                        response.sendRedirect(request.getContextPath()+"/login");return;
                    }
                }
                chain.doFilter(request,response);
            }
        }, org.springframework.security.web.context.SecurityContextHolderFilter.class).authorizeHttpRequests(registry -> registry
            .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
            .requestMatchers(HttpMethod.GET, "/", "/clubs", "/clubs/*", "/clubs/*/visual/*", "/events", "/events/*", "/calendar", "/media/*", "/login", "/css/**").permitAll()
            .requestMatchers("/ade/**").hasRole("ADE")
            .requestMatchers("/club/**").hasRole("CLUB")
            .requestMatchers(HttpMethod.GET, "/workspace", "/disponibilites").hasAnyRole("CLUB","ADE")
            .anyRequest().denyAll())
            .formLogin(form -> form.loginPage("/login").defaultSuccessUrl("/workspace"))
            .logout(logout -> logout.logoutSuccessUrl("/login?logout"))
            .build();
    }
}
