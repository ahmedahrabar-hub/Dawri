package ma.dawri.service;

import ma.dawri.dto.AdminBranchRequest;
import ma.dawri.dto.AdminCounterRequest;
import ma.dawri.dto.AdminServiceRequest;
import ma.dawri.dto.AdminUserRequest;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.entity.Agent;
import ma.dawri.entity.Branch;
import ma.dawri.entity.Counter;
import ma.dawri.entity.CounterStatus;
import ma.dawri.entity.Organization;
import ma.dawri.entity.Role;
import ma.dawri.entity.ServiceType;
import ma.dawri.entity.TicketStatus;
import ma.dawri.exception.BusinessRuleException;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.CounterRepository;
import ma.dawri.repository.OrganizationRepository;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import ma.dawri.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminServiceTest {
    private final BranchRepository branches = mock(BranchRepository.class);
    private final OrganizationRepository organizations = mock(OrganizationRepository.class);
    private final ServiceTypeRepository services = mock(ServiceTypeRepository.class);
    private final CounterRepository counters = mock(CounterRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final TicketRepository tickets = mock(TicketRepository.class);
    private final AdminService service = new AdminService(branches, organizations, services, counters, users,
            tickets, mock(ApplicationEventPublisher.class), mock(ActionLogService.class));
    private final ComptePersonnel admin = new ComptePersonnel(1L, "admin@dawri.test", Role.ADMINISTRATEUR, 1L);
    private final Organization organisation = new Organization("Organisation de test");
    private final Branch agence = new Branch("Agence", "Adresse", LocalTime.of(8, 0), LocalTime.of(17, 0), organisation);
    private final Counter guichet = new Counter(1, agence);
    private final Agent agent = new Agent("agent@dawri.test", "hash", organisation);

    @BeforeEach
    void preparer() {
        organisation.setId(1L);
        agence.setId(2L);
        guichet.setId(3L);
        ReflectionTestUtils.setField(agent, "id", 4L);
        when(branches.findByIdAndOrganizationId(2L, 1L)).thenReturn(Optional.of(agence));
        when(counters.findByIdForUpdate(3L)).thenReturn(Optional.of(guichet));
        when(users.findByIdAndOrganizationId(4L, 1L)).thenReturn(Optional.of(agent));
        when(users.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(counters.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(branches.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void lesAgencesSontListeesDansLOrganisationEtUnAgentEstRefuse() {
        when(branches.findByOrganizationIdOrderByIdAsc(1L)).thenReturn(List.of(agence));
        assertThat(service.agences(admin)).extracting("id").containsExactly(2L);
        assertThatThrownBy(() -> service.agences(new ComptePersonnel(4L, agent.getEmail(), Role.AGENT, 1L)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void uneAgenceEtrangereEstInvisiblePourLesServicesEtLeQr() {
        assertThatThrownBy(() -> service.services(admin, 99L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.guichets(admin, 99L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.verifierAgence(admin, 99L)).isInstanceOf(ResourceNotFoundException.class);
        verify(services, never()).findByBranchIdOrderByIdAsc(99L);
    }

    @Test
    void lesHorairesInversesSontRefusesEtLaDesactivationConserveLAgence() {
        assertThatThrownBy(() -> service.enregistrerAgence(admin, 2L,
                new AdminBranchRequest("Agence", "Adresse", LocalTime.of(17, 0), LocalTime.of(8, 0), true)))
                .isInstanceOf(BusinessRuleException.class);
        var resultat = service.enregistrerAgence(admin, 2L,
                new AdminBranchRequest("Agence", "Adresse", LocalTime.of(8, 0), LocalTime.of(17, 0), false));
        assertThat(resultat.id()).isEqualTo(2L);
        assertThat(resultat.active()).isFalse();
        verify(branches, never()).delete(any());
    }

    @Test
    void leGuichetRefuseUnServiceDuneAutreAgence() {
        Branch etrangere = new Branch();
        etrangere.setId(99L);
        ServiceType autre = new ServiceType("Autre", "Z", 60, etrangere);
        autre.setId(7L);
        when(services.findAllById(Set.of(7L))).thenReturn(List.of(autre));
        assertThatThrownBy(() -> service.enregistrerGuichet(admin, 2L, 3L,
                new AdminCounterRequest(1, Set.of(7L), true))).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void unGuichetAvecUnTicketAppeLeNePeutPasEtreModifie() {
        when(tickets.existsByCounterIdAndStatus(3L, TicketStatus.CALLED)).thenReturn(true);
        assertThatThrownBy(() -> service.enregistrerGuichet(admin, 2L, 3L,
                new AdminCounterRequest(1, Set.of(), false))).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void laDesactivationFermeLeGuichetEtEmpecheSaReouverture() {
        guichet.open();
        service.enregistrerGuichet(admin, 2L, 3L, new AdminCounterRequest(1, Set.of(), false));
        assertThat(guichet.isActive()).isFalse();
        assertThat(guichet.getStatus()).isEqualTo(CounterStatus.CLOSED);
        assertThatThrownBy(guichet::open).isInstanceOf(BusinessRuleException.class);
        verify(counters, never()).delete(any());
    }

    @Test
    void uneLettreDeServiceDejaUtiliseeEstRefusee() {
        ServiceType existant = new ServiceType("Carte", "A", 300, agence);
        existant.setId(7L);
        when(services.findByBranchIdOrderByIdAsc(2L)).thenReturn(List.of(existant));
        assertThatThrownBy(() -> service.enregistrerService(admin, 2L, null,
                new AdminServiceRequest("Autre", "A", 60, true))).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void laffectationRefuseUnGuichetEtrangerOuOccupe() {
        Organization autreOrganisation = new Organization();
        autreOrganisation.setId(99L);
        Branch autreAgence = new Branch();
        autreAgence.setOrganization(autreOrganisation);
        when(counters.findByIdForUpdate(8L)).thenReturn(Optional.of(new Counter(1, autreAgence)));
        assertThatThrownBy(() -> service.affecter(admin, 4L, 8L)).isInstanceOf(ResourceNotFoundException.class);

        Agent occupant = new Agent("occupant@dawri.test", "hash", organisation);
        ReflectionTestUtils.setField(occupant, "id", 5L);
        when(users.findAgentByCounterId(3L)).thenReturn(Optional.of(occupant));
        assertThatThrownBy(() -> service.affecter(admin, 4L, 3L)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void unAgentPeutEtreAffectePuisLibereEtDesactive() {
        assertThat(service.affecter(admin, 4L, 3L).counterId()).isEqualTo(3L);
        assertThat(service.affecter(admin, 4L, null).counterId()).isNull();
        service.affecter(admin, 4L, 3L);
        var resultat = service.modifierUtilisateur(admin, 4L, new AdminUserRequest(agent.getEmail(), false));
        assertThat(resultat.active()).isFalse();
        assertThat(resultat.counterId()).isNull();
        assertThat(agent.getVersionJeton()).isEqualTo(1);
    }
}
