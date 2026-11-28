package ma.dawri.security;

import ma.dawri.dto.ComptePersonnel;
import ma.dawri.entity.Role;
import ma.dawri.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtServiceTest {

    private static final Instant DEBUT = Instant.parse("2026-11-28T12:00:00Z");
    private static final ComptePersonnel COMPTE = new ComptePersonnel(1L, "agent@dawri.test", Role.AGENT, 1L);

    private final Clock clock = mock(Clock.class);
    private final UserService users = mock(UserService.class);
    private final JwtService jwt = new JwtService(UUID.randomUUID().toString(), clock, users);

    @Test
    void leJetonSigneRetrouveLeCompteEtSonRoleActuel() {
        when(clock.instant()).thenReturn(DEBUT);
        when(users.verifierJeton(1L, 2)).thenReturn(Optional.of(COMPTE));
        String token = jwt.emettre(new UserService.Session(COMPTE, 2));

        var authentication = jwt.authentifier("Bearer " + token);

        assertThat(authentication.getPrincipal()).isEqualTo(COMPTE);
        assertThat(authentication.getAuthorities()).extracting("authority").containsExactly("ROLE_AGENT");
    }

    @Test
    void leJetonExpireAuBoutDUneHeure() {
        when(clock.instant()).thenReturn(DEBUT);
        String token = jwt.emettre(new UserService.Session(COMPTE, 2));
        when(clock.instant()).thenReturn(DEBUT.plus(Duration.ofHours(1)));

        assertThatThrownBy(() -> jwt.authentifier("Bearer " + token)).isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void unJetonSigneAvecUneAutreCleEstRefuse() {
        when(clock.instant()).thenReturn(DEBUT);
        var autre = new JwtService(UUID.randomUUID().toString(), clock, users);
        String token = autre.emettre(new UserService.Session(COMPTE, 0));

        assertThatThrownBy(() -> jwt.authentifier("Bearer " + token)).isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void leJetonEstRefuseSiLeCompteOuSaVersionNestPlusValide() {
        when(clock.instant()).thenReturn(DEBUT);
        String token = jwt.emettre(new UserService.Session(COMPTE, 0));

        assertThatThrownBy(() -> jwt.authentifier("Bearer " + token)).isInstanceOf(BadCredentialsException.class);
    }
}
