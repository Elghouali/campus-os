package ma.enset.reservations.reservation;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class WebSecurity {
    @Bean
    @Profile("demo")
    InMemoryUserDetailsManager demoUsers(
            @Value("${reservation.demo.club-password}") String clubPassword,
            @Value("${reservation.demo.ade-password}") String adePassword) {
        if (clubPassword.length() < 12 || adePassword.length() < 12 || clubPassword.equals(adePassword)) {
            throw new IllegalArgumentException("The two demo passwords must be different and have at least 12 characters");
        }
        var encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        return new InMemoryUserDetailsManager(
                User.withUsername("club-demo").password(encoder.encode(clubPassword)).roles("CLUB").build(),
                User.withUsername("ade-demo").password(encoder.encode(adePassword)).roles("ADE").build());
    }

    @Bean
    @Profile("!demo")
    SecurityFilterChain disabledOutsideDemo(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(registry -> registry.anyRequest().denyAll()).build();
    }

    @Bean
    @Profile("demo")
    SecurityFilterChain demoWebFilter(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(registry -> registry
                        .requestMatchers(HttpMethod.GET, "/login", "/css/app.css").permitAll()
                        .requestMatchers(HttpMethod.GET, "/", "/disponibilites").hasAnyRole("CLUB", "ADE")
                        .anyRequest().denyAll())
                .formLogin(form -> form.loginPage("/login").defaultSuccessUrl("/disponibilites"))
                .logout(logout -> logout.logoutSuccessUrl("/login?logout"))
                .build();
    }
}
