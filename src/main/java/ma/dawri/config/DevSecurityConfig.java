package ma.dawri.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 *  CONFIGURATION TEMPORAIRE DE DÉVELOPPEMENT
 * Autorise toutes les requêtes sans authentification pour pouvoir tester l'API avec Postman.
 * À SUPPRIMER quand la configuration JWT d'Adnan sera fusionnée (étape 14).
 */
@Configuration
public class DevSecurityConfig {

    @Bean
    public SecurityFilterChain devSecurityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        return http.build();
    }
}