package ma.dawri.service;

import ma.dawri.dto.AdminBranchRequest;
import ma.dawri.dto.AdminCounterRequest;
import ma.dawri.dto.AdminServiceRequest;
import ma.dawri.dto.AdminUserRequest;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.dto.CreateUserRequest;
import ma.dawri.entity.Organization;
import ma.dawri.entity.Role;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.repository.OrganizationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import java.time.LocalTime;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class AdminPersistenceTest {
    @Autowired private AdminService adminService;
    @Autowired private UserService userService;
    @Autowired private OrganizationRepository organizations;

    @Test
    void configurationEtAffectationRestentDansLOrganisationSansSuppression() {
        Organization org = organizations.save(new Organization("Test administration"));
        var admin = new ComptePersonnel(9000L, "admin-config@dawri.test", Role.ADMINISTRATEUR, org.getId());
        var branche = adminService.enregistrerAgence(admin, null,
                new AdminBranchRequest("Agence de test", "Adresse", LocalTime.of(8, 0), LocalTime.of(17, 0), true));
        var service = adminService.enregistrerService(admin, branche.id(), null,
                new AdminServiceRequest("Service de test", "T", 180, true));
        var counter = adminService.enregistrerGuichet(admin, branche.id(), null,
                new AdminCounterRequest(1, Set.of(service.id()), true));
        var user = userService.inscrire(admin, new CreateUserRequest("agent-config@dawri.test", "MotDePasseTest", Role.AGENT));
        assertThat(adminService.affecter(admin, user.id(), counter.id()).counterId()).isEqualTo(counter.id());
        assertThat(adminService.utilisateurs(admin)).hasSize(1);

        var etranger = new ComptePersonnel(9001L, "autre@dawri.test", Role.ADMINISTRATEUR, org.getId() + 1000);
        assertThatThrownBy(() -> adminService.verifierAgence(etranger, branche.id())).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> adminService.modifierUtilisateur(etranger, user.id(), new AdminUserRequest(user.email(), false)))
                .isInstanceOf(ResourceNotFoundException.class);

        adminService.modifierUtilisateur(admin, user.id(), new AdminUserRequest(user.email(), false));
        adminService.enregistrerGuichet(admin, branche.id(), counter.id(), new AdminCounterRequest(1, Set.of(service.id()), false));
        adminService.enregistrerService(admin, branche.id(), service.id(), new AdminServiceRequest("Service de test", "T", 180, false));
        adminService.enregistrerAgence(admin, branche.id(), new AdminBranchRequest("Agence de test", "Adresse",
                LocalTime.of(8, 0), LocalTime.of(17, 0), false));
        assertThat(adminService.agences(admin)).singleElement().extracting("active").isEqualTo(false);
        assertThat(adminService.services(admin, branche.id())).hasSize(1);
        assertThat(adminService.guichets(admin, branche.id())).hasSize(1);
        assertThat(adminService.utilisateurs(admin)).singleElement().satisfies(compte -> {
            assertThat(compte.active()).isFalse();
            assertThat(compte.counterId()).isNull();
        });
    }
}
