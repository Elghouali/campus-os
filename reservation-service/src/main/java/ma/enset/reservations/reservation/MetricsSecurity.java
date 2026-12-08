package ma.enset.reservations.reservation;

import org.springframework.boot.actuate.autoconfigure.security.servlet.EndpointRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@ConditionalOnProperty(name="campus.metrics.enabled",havingValue="true")
class MetricsSecurity {
    @Bean @Order(1)
    SecurityFilterChain metricsFilter(HttpSecurity http,@Value("${campus.metrics.password}") String password) throws Exception {
        if(password.length()<24 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)
            throw new IllegalArgumentException("METRICS_PASSWORD must be 24-72 UTF-8 bytes");
        var encoder=PasswordEncoderFactories.createDelegatingPasswordEncoder();
        var users=new InMemoryUserDetailsManager(User.withUsername("metrics-scraper").password(encoder.encode(password)).roles("METRICS").build());
        var provider=new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(encoder);
        return http.securityMatcher(EndpointRequest.toAnyEndpoint())
            .authenticationProvider(provider)
            .sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(r->r.requestMatchers(org.springframework.http.HttpMethod.GET,"/actuator/prometheus","/actuator/health").hasRole("METRICS").anyRequest().denyAll())
            .httpBasic(Customizer.withDefaults()).build();
    }
}
