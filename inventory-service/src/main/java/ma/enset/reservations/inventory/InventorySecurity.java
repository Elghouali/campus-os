package ma.enset.reservations.inventory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class InventorySecurity {
    @Bean
    InMemoryUserDetailsManager inventoryClient(@Value("${inventory.api-password}") String password) {
        if (password.length() < 16) {
            throw new IllegalArgumentException("INVENTORY_API_PASSWORD must have at least 16 characters");
        }
        var encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        return new InMemoryUserDetailsManager(
                User.withUsername("inventory-client").password(encoder.encode(password)).roles("INVENTORY_READ","INVENTORY_WRITE").build());
    }

    @Bean
    SecurityFilterChain inventoryFilter(HttpSecurity http) throws Exception {
        return http.csrf(csrf -> csrf.ignoringRequestMatchers("/internal/v1/allocations","/internal/v1/catalogue","/internal/v1/blocks","/internal/v1/blocks/*"))
                .sessionManagement(config -> config.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(registry -> registry
                        .requestMatchers(HttpMethod.GET, "/internal/v1/availability").hasRole("INVENTORY_READ")
                        .requestMatchers(HttpMethod.POST, "/internal/v1/allocations").hasRole("INVENTORY_WRITE")
                        .requestMatchers("/internal/v1/catalogue","/internal/v1/blocks","/internal/v1/blocks/*").hasRole("INVENTORY_WRITE")
                        .anyRequest().denyAll())
                .httpBasic(Customizer.withDefaults())
                .build();
    }
}
