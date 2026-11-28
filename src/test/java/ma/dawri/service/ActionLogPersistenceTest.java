package ma.dawri.service;

import jakarta.persistence.EntityManager;
import ma.dawri.dto.AdminBranchRequest;
import ma.dawri.dto.AdminCounterRequest;
import ma.dawri.dto.AdminServiceRequest;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.dto.CreateTicketRequest;
import ma.dawri.dto.CreateUserRequest;
import ma.dawri.dto.LoginRequest;
import ma.dawri.dto.TransferRequest;
import ma.dawri.entity.ActionLog;
import ma.dawri.entity.ActionType;
import ma.dawri.entity.Organization;
import ma.dawri.entity.Priority;
import ma.dawri.entity.Role;
import ma.dawri.repository.OrganizationRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class ActionLogPersistenceTest {
    @Autowired private ActionLogService journal;
    @Autowired private AdminService administration;
    @Autowired private UserService users;
    @Autowired private TicketService tickets;
    @Autowired private CounterService counters;
    @Autowired private OrganizationRepository organizations;
    @Autowired private PlatformTransactionManager transactions;
    @Autowired private EntityManager entityManager;

    @AfterEach
    void nettoyer() {
        SecurityContextHolder.clearContext();
    }

    private ComptePersonnel administrateur() {
        Organization org = organizations.save(new Organization("Journal " + UUID.randomUUID()));
        return new ComptePersonnel(9000L, "admin-journal@dawri.test", Role.ADMINISTRATEUR, org.getId());
    }

    private AdminBranchRequest agence() {
        return new AdminBranchRequest("Agence du journal", "Adresse", LocalTime.of(8, 0), LocalTime.of(17, 0), true);
    }

    @Test
    void configurationEtEchecsDeConnexionSontConservesEtFiltresParOrganisation() {
        var admin = administrateur();
        var branche = administration.enregistrerAgence(admin, null, agence());
        var compte = users.inscrire(admin, new CreateUserRequest("agent-" + admin.organizationId() + "@dawri.test",
                "MotDePasseTest", Role.AGENT));
        assertThatThrownBy(() -> users.connecter(new LoginRequest(compte.email(), "incorrect")))
                .isInstanceOf(BadCredentialsException.class);
        users.connecter(new LoginRequest(compte.email(), "MotDePasseTest"));

        assertThat(journal.rechercher(admin, null, compte.id(), ActionType.ECHEC_CONNEXION, null, null, 0).totalElements()).isEqualTo(1);
        assertThat(journal.rechercher(admin, null, compte.id(), ActionType.CONNEXION, null, null, 0).totalElements()).isEqualTo(1);
        assertThat(journal.rechercher(admin, branche.id(), null, ActionType.CREATION, null, null, 0).totalElements()).isEqualTo(1);
        assertThat(journal.rechercher(administrateur(), null, compte.id(), null, null, null, 0).content()).isEmpty();
        assertThat(journal.options(admin).users()).extracting("id").containsExactly(compte.id());
    }

    @Test
    void uneOperationAnnuleeNeLaissePasDeTraceDeSucces() {
        var admin = administrateur();
        var transaction = new TransactionTemplate(transactions);
        assertThatThrownBy(() -> transaction.execute(status -> {
            administration.enregistrerAgence(admin, null, agence());
            throw new IllegalStateException("Annulation de test");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(journal.rechercher(admin, null, null, null, null, null, 0).content()).isEmpty();
    }

    @Test
    void leJournalIgnoreLesModificationsEtRefuseLaSuppressionOrm() {
        var admin = administrateur();
        administration.enregistrerAgence(admin, null, agence());
        Long id = journal.rechercher(admin, null, null, null, null, null, 0).content().getFirst().id();
        var transaction = new TransactionTemplate(transactions);
        transaction.executeWithoutResult(status -> {
            ActionLog entree = entityManager.find(ActionLog.class, id);
            ReflectionTestUtils.setField(entree, "actorEmail", "modifie@dawri.test");
            entityManager.flush();
        });
        assertThat(journal.rechercher(admin, null, null, null, null, null, 0).content().getFirst().actorEmail())
                .isEqualTo(admin.email());
        assertThatThrownBy(() -> transaction.executeWithoutResult(status ->
                entityManager.remove(entityManager.find(ActionLog.class, id)))).isInstanceOf(IllegalStateException.class);
        assertThat(journal.rechercher(admin, null, null, null, null, null, 0).totalElements()).isEqualTo(1);
        var instant = journal.rechercher(admin, null, null, null, null, null, 0).content().getFirst().occurredAt();
        assertThat(journal.rechercher(admin, null, null, null, instant, null, 0).totalElements()).isEqualTo(1);
        assertThat(journal.rechercher(admin, null, null, null, null, instant, 0).totalElements()).isZero();
    }

    @Test
    void leJournalEstPagineDuPlusRecentAuPlusAncien() {
        var admin = administrateur();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            for (long id = 1; id <= 26; id++) {
                journal.enregistrer(admin, ActionType.MODIFICATION, "AGENCE", id, null, null);
            }
        });
        var premiere = journal.rechercher(admin, null, null, null, null, null, 0);
        var seconde = journal.rechercher(admin, null, null, null, null, null, 1);
        assertThat(premiere.totalElements()).isEqualTo(26);
        assertThat(premiere.totalPages()).isEqualTo(2);
        assertThat(premiere.content()).hasSize(25);
        assertThat(seconde.content()).singleElement().extracting("targetId").isEqualTo(1L);
        assertThat(premiere.content().getFirst().targetId()).isEqualTo(26L);
    }

    @Test
    void lesActionsAgentPassentParLesServicesExistants() {
        var admin = administrateur();
        var branche = administration.enregistrerAgence(admin, null, agence());
        var service = administration.enregistrerService(admin, branche.id(), null, new AdminServiceRequest("Carte", "T", 180, true));
        var destination = administration.enregistrerService(admin, branche.id(), null, new AdminServiceRequest("Autre", "Z", 180, true));
        var counter = administration.enregistrerGuichet(admin, branche.id(), null,
                new AdminCounterRequest(1, Set.of(service.id()), true));
        var agent = users.inscrire(admin, new CreateUserRequest("passage-" + admin.organizationId() + "@dawri.test",
                "MotDePasseTest", Role.AGENT));
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(agent, null, List.of()));
        counters.open(counter.id());
        tickets.create(new CreateTicketRequest(service.id(), Priority.NORMAL, null));
        var premier = tickets.callNext(counter.id());
        tickets.recall(premier.id());
        tickets.serve(premier.id());
        tickets.create(new CreateTicketRequest(service.id(), Priority.NORMAL, null));
        var absent = tickets.callNext(counter.id());
        tickets.markNoShow(absent.id());
        tickets.create(new CreateTicketRequest(service.id(), Priority.NORMAL, null));
        var transfere = tickets.callNext(counter.id());
        tickets.transfer(transfere.id(), new TransferRequest(destination.id()));
        counters.pause(counter.id());
        counters.close(counter.id());

        var entrees = journal.rechercher(admin, branche.id(), agent.id(), null, null, null, 0).content();
        assertThat(entrees).extracting("action").contains(ActionType.OUVERTURE, ActionType.PAUSE, ActionType.FERMETURE,
                ActionType.APPEL, ActionType.RAPPEL, ActionType.SERVI, ActionType.ABSENT, ActionType.TRANSFERT);
        assertThat(entrees).hasSize(10);
    }
}
