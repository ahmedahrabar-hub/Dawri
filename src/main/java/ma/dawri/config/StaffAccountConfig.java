package ma.dawri.config;

import ma.dawri.service.UserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class StaffAccountConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    ApplicationListener<ApplicationReadyEvent> premierAdministrateur(UserService service,
            @Value("${dawri.admin.email:}") String email,
            @Value("${dawri.admin.password:}") String password,
            @Value("${dawri.admin.organization-id:}") Long organizationId) {
        return event -> {
            if (!email.isBlank() || !password.isEmpty()) {
                service.initialiserAdministrateur(email, password, organizationId);
            }
        };
    }
}
