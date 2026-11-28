package ma.dawri.config;

import lombok.extern.slf4j.Slf4j;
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
@Slf4j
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
            @Value("${dawri.admin.organization-id:}") Long organizationId,
            @Value("${dawri.admin.reset-password:false}") boolean resetPassword) {
        return event -> {
            if (resetPassword) {
                service.reinitialiserAdministrateur(email, password);
                log.info("Mot de passe administrateur reinitialise, compte debloque.");
            } else if (!email.isBlank() || !password.isEmpty()) {
                service.initialiserAdministrateur(email, password, organizationId);
            }
        };
    }
}
