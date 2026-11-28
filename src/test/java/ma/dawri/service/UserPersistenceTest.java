package ma.dawri.service;

import ma.dawri.dto.ComptePersonnel;
import ma.dawri.dto.CreateUserRequest;
import ma.dawri.dto.LoginRequest;
import ma.dawri.entity.Organization;
import ma.dawri.entity.Role;
import ma.dawri.repository.OrganizationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class UserPersistenceTest {

    @Autowired private UserService service;
    @Autowired private OrganizationRepository organizations;

    @Test
    void lesEchecsRestentEnBaseMalgreLesErreursDeConnexion() {
        Organization organisation = organizations.save(new Organization("Test des comptes du personnel"));
        ComptePersonnel administrateur = new ComptePersonnel(1L, "admin@dawri.test", Role.ADMINISTRATEUR, organisation.getId());
        var inscription = new CreateUserRequest("blocage@dawri.test", "MotDePasseTest", Role.AGENT);
        ComptePersonnel compte = service.inscrire(administrateur, inscription);

        LoginRequest mauvais = new LoginRequest(compte.email(), "mot-incorrect");
        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> service.connecter(mauvais)).isExactlyInstanceOf(BadCredentialsException.class);
        }
        assertThatThrownBy(() -> service.connecter(mauvais)).isInstanceOf(LockedException.class);

        LoginRequest bon = new LoginRequest(compte.email(), inscription.password());
        assertThatThrownBy(() -> service.connecter(bon)).isInstanceOf(LockedException.class);
        service.debloquer(administrateur, compte.id());
        assertThat(service.connecter(bon).compte()).isEqualTo(compte);
    }
}
