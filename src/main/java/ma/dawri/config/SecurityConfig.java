package ma.dawri.config;

import jakarta.servlet.DispatcherType;
import ma.dawri.security.JwtAuthenticationFilter;
import ma.dawri.security.JwtService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwtService,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver erreurs) throws Exception {
        AuthenticationEntryPoint entree = (request, response, exception) ->
                erreurs.resolveException(request, response, null, exception);

        return http
                // Le navigateur transmet le jeton explicitement, sans cookie ni session.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(entree)
                        .accessDeniedHandler((request, response, exception) ->
                                erreurs.resolveException(request, response, null, exception)))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        .requestMatchers("/api/auth/me", "/api/auth/password").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/action-logs", "/api/action-logs/options")
                            .hasAnyRole("RESPONSABLE", "ADMINISTRATEUR")
                        .requestMatchers(HttpMethod.GET, "/api/admin/holidays").hasRole("ADMINISTRATEUR")
                        .requestMatchers(HttpMethod.PUT, "/api/admin/holidays/*").hasRole("ADMINISTRATEUR")
                        .requestMatchers("/api/admin/holidays", "/api/admin/holidays/**").denyAll()
                        .requestMatchers("/api/admin/**", "/api/branches/*/qr").hasRole("ADMINISTRATEUR")
                        .requestMatchers(HttpMethod.GET, "/api/stats/live", "/api/stats/history").hasRole("RESPONSABLE")
                        .requestMatchers(HttpMethod.GET, "/api/stats/heatmap").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/responsable/branches", "/api/responsable/branches/*/closures")
                            .hasRole("RESPONSABLE")
                        .requestMatchers(HttpMethod.PUT, "/api/responsable/branches/*/closures/*")
                            .hasRole("RESPONSABLE")
                        .requestMatchers("/api/agent/appointments/*/check-in").hasRole("AGENT")
                        .requestMatchers(HttpMethod.GET, "/api/agent/counter").hasRole("AGENT")
                        .requestMatchers(HttpMethod.POST, "/api/agent/tickets").hasRole("AGENT")
                        .requestMatchers(HttpMethod.GET, "/api/appointments/slots", "/api/appointments/*").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/appointments").permitAll()
                        .requestMatchers(HttpMethod.DELETE, "/api/appointments/*").permitAll()
                        .requestMatchers("/api/counters/**", "/api/branches/*/counters", "/api/services/*/queue",
                                "/api/tickets/*/serve", "/api/tickets/*/no-show", "/api/tickets/*/recall",
                                "/api/tickets/*/transfer").hasRole("AGENT")
                        .requestMatchers(HttpMethod.GET, "/api/branches/*", "/api/branches/*/calls",
                                "/api/branches/*/qr", "/api/tickets/*").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/tickets", "/api/tickets/*/rating").permitAll()
                        .requestMatchers(HttpMethod.DELETE, "/api/tickets/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/push/config").permitAll()
                        .requestMatchers(HttpMethod.PUT, "/api/tickets/*/push-subscription").permitAll()
                        .requestMatchers("/api/**").denyAll()
                        .anyRequest().permitAll())
                .addFilterBefore(new JwtAuthenticationFilter(jwtService, entree), UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
