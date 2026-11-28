package ma.dawri.service;

import ma.dawri.dto.ClosureDayResponse;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.dto.CreateAppointmentRequest;
import ma.dawri.dto.CreateTicketRequest;
import ma.dawri.entity.ActionType;
import ma.dawri.entity.AppointmentStatus;
import ma.dawri.entity.Branch;
import ma.dawri.entity.Organization;
import ma.dawri.entity.Priority;
import ma.dawri.entity.Role;
import ma.dawri.entity.ServiceType;
import ma.dawri.exception.BranchClosedException;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.OrganizationRepository;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = "dawri.controle-horaires=false")
@ActiveProfiles("test")
class ClosurePersistenceTest {
    private static final ZoneId FUSEAU = ZoneId.of("Africa/Casablanca");
    private static final Instant MAINTENANT = Instant.parse("2026-11-28T23:30:00Z");
    private static final LocalDate AUJOURD_HUI = MAINTENANT.atZone(FUSEAU).toLocalDate();

    @Autowired private ClosureService calendrier;
    @Autowired private ActionLogService journal;
    @Autowired private BranchService agences;
    @Autowired private TicketService file;
    @Autowired private AppointmentService rendezVous;
    @Autowired private OrganizationRepository organizations;
    @Autowired private BranchRepository branches;
    @Autowired private ServiceTypeRepository services;
    @Autowired private TicketRepository tickets;
    @MockitoBean private Clock clock;

    @BeforeEach
    void preparer() {
        when(clock.instant()).thenReturn(MAINTENANT);
    }

    @Test
    void leJourFerieBloqueLesAgencesDeSonOrganisationLeJourMarocain() {
        Organization org = creerOrganisation();
        var premier = creerService(org);
        var second = creerService(org);
        var etranger = creerService(creerOrganisation());
        assertThat(AUJOURD_HUI).isEqualTo(LocalDate.parse("2026-11-29"));

        var admin = compte(org, Role.ADMINISTRATEUR);
        calendrier.enregistrerJourFerie(admin, AUJOURD_HUI.minusDays(1), true);
        assertThat(file.create(new CreateTicketRequest(premier.getId(), Priority.NORMAL, null))).isNotNull();

        calendrier.enregistrerJourFerie(admin, AUJOURD_HUI, true);
        assertThatThrownBy(() -> file.create(new CreateTicketRequest(premier.getId(), Priority.NORMAL, null)))
                .isInstanceOf(BranchClosedException.class);
        assertThatThrownBy(() -> file.create(new CreateTicketRequest(second.getId(), Priority.NORMAL, null)))
                .isInstanceOf(BranchClosedException.class);
        var agence = agences.getPublicView(premier.getBranch().getId());
        assertThat(agence.closedToday()).isTrue();
        assertThat(agence.openNow()).isFalse();
        assertThat(file.create(new CreateTicketRequest(etranger.getId(), Priority.NORMAL, null))).isNotNull();
        assertThat(calendrier.joursFeries(compte(etranger.getBranch().getOrganization(), Role.ADMINISTRATEUR))).isEmpty();
    }

    @Test
    void laFermetureExceptionnelleBloqueLesReservationsDuJourDansUneSeuleAgence() {
        Organization org = creerOrganisation();
        var prestation = creerService(org);
        var voisine = creerService(org);
        LocalDate date = AUJOURD_HUI.plusDays(1);
        Instant debut = date.atTime(9, 0).atZone(FUSEAU).toInstant();
        Long agenceId = prestation.getBranch().getId();
        var responsable = compte(org, Role.RESPONSABLE);
        calendrier.enregistrerFermeture(responsable, agenceId, date, true);

        var calendrierFerme = rendezVous.slots(prestation.getId(), date);
        assertThat(calendrierFerme.closedForDate()).isTrue();
        assertThat(calendrierFerme.slots()).isEmpty();
        assertThatThrownBy(() -> rendezVous.book(new CreateAppointmentRequest(prestation.getId(), debut, null)))
                .isInstanceOf(BranchClosedException.class);
        assertThat(rendezVous.book(new CreateAppointmentRequest(voisine.getId(), debut, null)).status())
                .isEqualTo(AppointmentStatus.BOOKED);
        assertThat(rendezVous.slots(prestation.getId(), date.plusDays(1)).closedForDate()).isFalse();
        assertThat(agences.getPublicView(agenceId).closedToday()).isFalse();

        calendrier.enregistrerFermeture(responsable, agenceId, AUJOURD_HUI, true);
        assertThatThrownBy(() -> file.create(new CreateTicketRequest(prestation.getId(), Priority.NORMAL, null)))
                .isInstanceOf(BranchClosedException.class);
        assertThat(file.create(new CreateTicketRequest(voisine.getId(), Priority.NORMAL, null))).isNotNull();
    }

    @Test
    void laReouvertureConserveLHistoriqueEtRespecteLesAutresFermetures() {
        Organization org = creerOrganisation();
        var prestation = creerService(org);
        Long agenceId = prestation.getBranch().getId();
        var admin = compte(org, Role.ADMINISTRATEUR);
        var responsable = compte(org, Role.RESPONSABLE);
        LocalDate date = AUJOURD_HUI.plusDays(1);
        calendrier.enregistrerJourFerie(admin, date, true);
        calendrier.enregistrerJourFerie(admin, date, true);
        calendrier.enregistrerFermeture(responsable, agenceId, date, true);
        calendrier.enregistrerFermeture(responsable, agenceId, date, false);
        assertThat(calendrier.fermetures(responsable, agenceId)).containsExactly(new ClosureDayResponse(date, false));
        assertThat(rendezVous.slots(prestation.getId(), date).slots()).isEmpty();

        calendrier.enregistrerJourFerie(admin, date, false);
        assertThat(rendezVous.slots(prestation.getId(), date).slots()).isNotEmpty();
        calendrier.enregistrerJourFerie(admin, date, true);
        assertThat(calendrier.joursFeries(admin)).containsExactly(new ClosureDayResponse(date, true));
        assertThat(journal.rechercher(admin, null, admin.id(), null, null, null, 0).content())
                .extracting("action").containsExactly(ActionType.REACTIVATION, ActionType.DESACTIVATION, ActionType.CREATION);
        assertThat(journal.rechercher(responsable, agenceId, responsable.id(), null, null, null, 0).content())
                .extracting("action").containsExactly(ActionType.DESACTIVATION, ActionType.CREATION);
    }

    @Test
    void leResponsableNePeutPasConsulterOuFermerUneAgenceEtrangere() {
        Organization org = creerOrganisation();
        var locale = creerService(org);
        var etrangere = creerService(creerOrganisation());
        var responsable = compte(org, Role.RESPONSABLE);
        Long agenceEtrangere = etrangere.getBranch().getId();
        assertThat(calendrier.agences(responsable)).extracting("id").containsExactly(locale.getBranch().getId());
        assertThatThrownBy(() -> calendrier.fermetures(responsable, agenceEtrangere)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> calendrier.enregistrerFermeture(responsable, agenceEtrangere, AUJOURD_HUI, true))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> calendrier.enregistrerJourFerie(responsable, AUJOURD_HUI, true))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> calendrier.enregistrerFermeture(compte(org, Role.ADMINISTRATEUR), locale.getBranch().getId(),
                AUJOURD_HUI, true)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void uneReservationExistanteResteVisibleMaisSonPointageEstBloquePendantLaFermeture() {
        Organization org = creerOrganisation();
        var service = creerService(org);
        Instant debut = AUJOURD_HUI.atTime(9, 0).atZone(FUSEAU).toInstant();
        var reservation = rendezVous.book(new CreateAppointmentRequest(service.getId(), debut, null));
        calendrier.enregistrerJourFerie(compte(org, Role.ADMINISTRATEUR), AUJOURD_HUI, true);
        when(clock.instant()).thenReturn(debut);
        long avant = tickets.count();
        assertThatThrownBy(() -> rendezVous.checkIn(compte(org, Role.AGENT), reservation.accessToken()))
                .isInstanceOf(BranchClosedException.class);
        var conservee = rendezVous.get(reservation.accessToken());
        assertThat(conservee.status()).isEqualTo(AppointmentStatus.BOOKED);
        assertThat(conservee.closedForDate()).isTrue();
        assertThat(tickets.count()).isEqualTo(avant);
    }

    private Organization creerOrganisation() {
        return organizations.save(new Organization("Calendrier " + UUID.randomUUID()));
    }

    private ServiceType creerService(Organization org) {
        var agence = branches.save(new Branch("Agence calendrier", "Adresse", LocalTime.of(8, 0), LocalTime.of(17, 0), org));
        return services.save(new ServiceType("Carte", "F", 180, agence));
    }

    private ComptePersonnel compte(Organization org, Role role) {
        return new ComptePersonnel(9000L + role.ordinal(), role.name() + "@dawri.test", role, org.getId());
    }
}
