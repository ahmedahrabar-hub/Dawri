package ma.dawri.service;

import jakarta.validation.Validator;
import ma.dawri.dto.ChangePasswordRequest;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.dto.CreateUserRequest;
import ma.dawri.dto.LoginRequest;
import ma.dawri.entity.Agent;
import ma.dawri.entity.Administrateur;
import ma.dawri.entity.Organization;
import ma.dawri.entity.Role;
import ma.dawri.entity.User;
import ma.dawri.exception.BusinessRuleException;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.repository.OrganizationRepository;
import ma.dawri.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class UserServiceTest {

    private static final Instant DEBUT = Instant.parse("2026-11-28T12:00:00Z");
    private static final String EMAIL = "agent@dawri.test";
    private static final String MOT_DE_PASSE = "MotDePasseTest";

    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(4);
    private final UserRepository users = mock(UserRepository.class);
    private final OrganizationRepository organizations = mock(OrganizationRepository.class);
    private final Clock clock = mock(Clock.class);
    private final ActionLogService journal = mock(ActionLogService.class);
    private final UserService service = new UserService(users, organizations, bcrypt, mock(Validator.class), clock, journal);
    private final Organization organisation = new Organization("Organisation de test");
    private final ComptePersonnel admin = new ComptePersonnel(2L, "admin@dawri.test", Role.ADMINISTRATEUR, 1L);
    private final Agent agent = new Agent(EMAIL, bcrypt.encode(MOT_DE_PASSE), organisation);

    @BeforeEach
    void preparer() {
        organisation.setId(1L);
        ReflectionTestUtils.setField(agent, "id", 3L);
        when(clock.instant()).thenReturn(DEBUT);
    }

    @Test
    void leCinquiemeEchecBloqueExactementQuinzeMinutes() {
        when(users.findByEmailForUpdate(EMAIL)).thenReturn(Optional.of(agent));
        LoginRequest mauvais = new LoginRequest(EMAIL, "mot-incorrect");
        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> service.connecter(mauvais)).isExactlyInstanceOf(BadCredentialsException.class);
        }
        assertThatThrownBy(() -> service.connecter(mauvais)).isInstanceOf(LockedException.class);
        assertThat(agent.getBloqueJusquAu()).isEqualTo(DEBUT.plus(Duration.ofMinutes(15)));

        LoginRequest bon = new LoginRequest("AGENT@DAWRI.TEST", MOT_DE_PASSE);
        when(clock.instant()).thenReturn(DEBUT.plus(Duration.ofMinutes(14)));
        assertThatThrownBy(() -> service.connecter(bon)).isInstanceOf(LockedException.class);
        when(clock.instant()).thenReturn(DEBUT.plus(Duration.ofMinutes(15)));
        assertThat(service.connecter(bon).compte().role()).isEqualTo(Role.AGENT);
        assertThat(agent.getEchecsConnexion()).isZero();
        assertThat(agent.getBloqueJusquAu()).isNull();
    }

    @Test
    void uneConnexionReussieEffaceLesEchecsPrecedents() {
        when(users.findByEmailForUpdate(EMAIL)).thenReturn(Optional.of(agent));
        agent.enregistrerEchec(DEBUT);
        service.connecter(new LoginRequest(EMAIL, MOT_DE_PASSE));
        assertThat(agent.getEchecsConnexion()).isZero();
    }

    @Test
    void recupererLAdministrateurChangeLeMotDePasseEtDebloqueLeCompte() {
        var administrateur = new Administrateur("admin@dawri.test", bcrypt.encode(MOT_DE_PASSE), organisation);
        for (int i = 0; i < 5; i++) administrateur.enregistrerEchec(DEBUT);
        when(users.findByEmailForUpdate("admin@dawri.test")).thenReturn(Optional.of(administrateur));

        service.reinitialiserAdministrateur("ADMIN@DAWRI.TEST", "NouveauMotDePasse");

        assertThat(bcrypt.matches("NouveauMotDePasse", administrateur.getPasswordHash())).isTrue();
        assertThat(administrateur.estBloque(DEBUT)).isFalse();
        assertThat(administrateur.getVersionJeton()).isEqualTo(1);
    }

    @Test
    void laRecuperationLocaleRefuseUnCompteAgent() {
        when(users.findByEmailForUpdate(EMAIL)).thenReturn(Optional.of(agent));
        assertThatThrownBy(() -> service.reinitialiserAdministrateur(EMAIL, "NouveauMotDePasse"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(bcrypt.matches(MOT_DE_PASSE, agent.getPasswordHash())).isTrue();
    }

    @Test
    void inscriptionHacheLeMotDePasseEtReprendLOrganisationDeLAdministrateur() {
        when(organizations.getReferenceById(1L)).thenReturn(organisation);
        when(users.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User nouveau = invocation.getArgument(0);
            assertThat(nouveau.getPasswordHash()).startsWith("$2a$").isNotEqualTo(MOT_DE_PASSE);
            assertThat(bcrypt.matches(MOT_DE_PASSE, nouveau.getPasswordHash())).isTrue();
            return nouveau;
        });

        ComptePersonnel resultat = service.inscrire(admin,
                new CreateUserRequest("NOUVEAU@DAWRI.TEST", MOT_DE_PASSE, Role.RESPONSABLE));

        assertThat(resultat.email()).isEqualTo("nouveau@dawri.test");
        assertThat(resultat.role()).isEqualTo(Role.RESPONSABLE);
        assertThat(resultat.organizationId()).isEqualTo(1L);
    }

    @Test
    void seulUnAdministrateurPeutInscrire() {
        assertThatThrownBy(() -> service.inscrire(ComptePersonnel.of(agent),
                new CreateUserRequest("nouveau@dawri.test", MOT_DE_PASSE, Role.AGENT)))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(users, organizations);
    }

    @Test
    void lInstallationCreeUnSeulPremierAdministrateur() {
        when(users.count()).thenReturn(0L, 0L, 1L);
        when(organizations.findFirstByOrderByIdAsc()).thenReturn(Optional.of(organisation));
        when(organizations.count()).thenReturn(1L);
        when(users.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User nouveau = invocation.getArgument(0);
            assertThat(nouveau.getRole()).isEqualTo(Role.ADMINISTRATEUR);
            assertThat(nouveau.getOrganization()).isEqualTo(organisation);
            assertThat(bcrypt.matches(MOT_DE_PASSE, nouveau.getPasswordHash())).isTrue();
            return nouveau;
        });

        service.initialiserAdministrateur("admin@dawri.test", MOT_DE_PASSE, null);
        service.initialiserAdministrateur("autre@dawri.test", MOT_DE_PASSE, null);

        verify(users).saveAndFlush(any(User.class));
    }

    @Test
    void leDeblocageEstLimiteALOrganisation() {
        for (int i = 0; i < 5; i++) agent.enregistrerEchec(DEBUT);
        assertThatThrownBy(() -> service.debloquer(admin, 9L)).isInstanceOf(ResourceNotFoundException.class);
        assertThat(agent.estBloque(DEBUT)).isTrue();
        when(users.findByIdAndOrganizationId(3L, 1L)).thenReturn(Optional.of(agent));
        service.debloquer(admin, 3L);
        assertThat(agent.estBloque(DEBUT)).isFalse();
    }

    @Test
    void leChangementVerifieLeMotDePasseEtInvalideLeJetonPrecedent() {
        when(users.findByIdForUpdate(3L)).thenReturn(Optional.of(agent));
        when(users.findById(3L)).thenReturn(Optional.of(agent));
        assertThatThrownBy(() -> service.changerMotDePasse(3L, new ChangePasswordRequest("incorrect", MOT_DE_PASSE)))
                .isInstanceOf(BadCredentialsException.class);
        assertThatThrownBy(() -> service.changerMotDePasse(3L, new ChangePasswordRequest(MOT_DE_PASSE, "court")))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.changerMotDePasse(3L, new ChangePasswordRequest(MOT_DE_PASSE, "é".repeat(37))))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(service.verifierJeton(3L, 0)).isPresent();

        service.changerMotDePasse(3L, new ChangePasswordRequest(MOT_DE_PASSE, "UnNouveauMotDePasse"));

        assertThat(bcrypt.matches("UnNouveauMotDePasse", agent.getPasswordHash())).isTrue();
        assertThat(service.verifierJeton(3L, 0)).isEmpty();
        assertThat(service.verifierJeton(3L, 1)).isPresent();
    }
}
