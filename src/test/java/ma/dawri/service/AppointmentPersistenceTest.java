package ma.dawri.service;

import ma.dawri.dto.CreateAppointmentRequest;
import ma.dawri.dto.CreateTicketRequest;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.entity.Appointment;
import ma.dawri.entity.AppointmentStatus;
import ma.dawri.entity.Branch;
import ma.dawri.entity.Organization;
import ma.dawri.entity.Priority;
import ma.dawri.entity.Role;
import ma.dawri.entity.ServiceType;
import ma.dawri.exception.BusinessRuleException;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.repository.AppointmentRepository;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.OrganizationRepository;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class AppointmentPersistenceTest {
    private static final ZoneId FUSEAU = ZoneId.of("Africa/Casablanca");
    @Autowired private AppointmentService service;
    @Autowired private AppointmentRepository appointments;
    @Autowired private OrganizationRepository organizations;
    @Autowired private BranchRepository branches;
    @Autowired private ServiceTypeRepository services;
    @Autowired private TicketRepository tickets;
    @Autowired private TicketService ticketService;

    private ServiceType creerService() {
        var org = organizations.save(new Organization("Rendez-vous " + UUID.randomUUID()));
        var branch = branches.save(new Branch("Agence RDV", "Adresse", LocalTime.of(8, 0), LocalTime.of(17, 0), org));
        return services.save(new ServiceType("Carte", "R", 180, branch));
    }

    @Test
    void reservationPuisAnnulationLibereLeCreneauSansSupprimerLHistorique() {
        var prestation = creerService();
        LocalDate demain = LocalDate.now(FUSEAU).plusDays(1);
        var disponibles = service.slots(prestation.getId(), demain);
        assertThat(disponibles.slots()).hasSize(36);
        var slot = disponibles.slots().getFirst();
        var request = new CreateAppointmentRequest(prestation.getId(), slot.startsAt(), "0612345678");
        var premier = service.book(request);
        assertThatThrownBy(() -> service.book(request)).isInstanceOf(BusinessRuleException.class);
        assertThat(service.slots(prestation.getId(), demain).slots()).doesNotContain(slot);

        service.cancel(premier.accessToken());
        var second = service.book(request);
        assertThat(second.accessToken()).isNotEqualTo(premier.accessToken());
        assertThat(service.get(premier.accessToken()).status()).isEqualTo(AppointmentStatus.CANCELLED);
        assertThat(service.get(second.accessToken()).status()).isEqualTo(AppointmentStatus.BOOKED);
    }

    @Test
    void pointageRepeteRetrouveLeMemeTicketPrioritaire() {
        var prestation = creerService();
        Instant debut = Instant.now().minusSeconds(60);
        var appointment = appointments.saveAndFlush(new Appointment(prestation, debut, debut.plusSeconds(900),
                null, UUID.randomUUID().toString(), debut.minusSeconds(7200)));
        var agent = new ComptePersonnel(9000L, "agent-rdv@dawri.test", Role.AGENT, prestation.getBranch().getOrganization().getId());
        long avant = tickets.count();

        var premier = service.checkIn(agent, appointment.getAccessToken());
        var second = service.checkIn(agent, appointment.getAccessToken());

        assertThat(premier.status()).isEqualTo(AppointmentStatus.CHECKED_IN);
        assertThat(second.ticketAccessToken()).isEqualTo(premier.ticketAccessToken());
        assertThat(tickets.count()).isEqualTo(avant + 1);
        assertThat(tickets.findByAccessToken(premier.ticketAccessToken()).orElseThrow().getPriority()).isEqualTo(Priority.PRIORITAIRE);
    }

    @Test
    void pointageLimiteAuRoleAgentEtALOrganisationDuRendezVous() {
        var prestation = creerService();
        Instant debut = Instant.now();
        var appointment = appointments.saveAndFlush(new Appointment(prestation, debut, debut.plusSeconds(900),
                null, UUID.randomUUID().toString(), debut.minusSeconds(7200)));
        var responsable = new ComptePersonnel(9000L, "responsable@dawri.test", Role.RESPONSABLE, prestation.getBranch().getOrganization().getId());
        var etranger = new ComptePersonnel(9001L, "autre@dawri.test", Role.AGENT, responsable.organizationId() + 1000);
        assertThatThrownBy(() -> service.checkIn(responsable, appointment.getAccessToken())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.checkIn(etranger, appointment.getAccessToken())).isInstanceOf(ResourceNotFoundException.class);
        assertThat(service.get(appointment.getAccessToken()).status()).isEqualTo(AppointmentStatus.BOOKED);
    }

    @Test
    void laTacheMarqueUniquementLesRetardsDeQuinzeMinutes() {
        var prestation = creerService();
        Instant maintenant = Instant.now();
        var ancien = appointments.saveAndFlush(new Appointment(prestation, maintenant.minusSeconds(960), maintenant,
                null, UUID.randomUUID().toString(), maintenant.minusSeconds(7200)));
        var recent = appointments.saveAndFlush(new Appointment(prestation, maintenant.minusSeconds(840), maintenant.plusSeconds(60),
                null, UUID.randomUUID().toString(), maintenant.minusSeconds(7200)));
        service.marquerAbsences();
        assertThat(service.get(ancien.getAccessToken()).status()).isEqualTo(AppointmentStatus.NO_SHOW);
        assertThat(service.get(recent.getAccessToken()).status()).isEqualTo(AppointmentStatus.BOOKED);
    }

    @Test
    void unEchecDeCreationDeTicketConserveLaReservation() {
        var prestation = creerService();
        String telephone = String.format("07%08d", prestation.getId());
        ticketService.create(new CreateTicketRequest(prestation.getId(), Priority.NORMAL, telephone));
        ticketService.create(new CreateTicketRequest(prestation.getId(), Priority.NORMAL, telephone));
        Instant debut = Instant.now().minusSeconds(60);
        var appointment = appointments.saveAndFlush(new Appointment(prestation, debut, debut.plusSeconds(900),
                telephone, UUID.randomUUID().toString(), debut.minusSeconds(7200)));
        var agent = new ComptePersonnel(9000L, "agent-rdv@dawri.test", Role.AGENT, prestation.getBranch().getOrganization().getId());
        long avant = tickets.count();
        assertThatThrownBy(() -> service.checkIn(agent, appointment.getAccessToken())).isInstanceOf(BusinessRuleException.class);
        assertThat(service.get(appointment.getAccessToken()).status()).isEqualTo(AppointmentStatus.BOOKED);
        assertThat(tickets.count()).isEqualTo(avant);
    }

    @Test
    void unChangementDHorairesNePermetPasDeReservationsQuiSeChevauchent() {
        var prestation = creerService();
        LocalDate demain = LocalDate.now(FUSEAU).plusDays(1);
        service.book(new CreateAppointmentRequest(prestation.getId(), demain.atTime(9, 0).atZone(FUSEAU).toInstant(), null));
        var branch = prestation.getBranch();
        branch.setOpeningTime(LocalTime.of(8, 10));
        branches.saveAndFlush(branch);
        var chevauchement = demain.atTime(9, 10).atZone(FUSEAU).toInstant();
        assertThatThrownBy(() -> service.book(new CreateAppointmentRequest(prestation.getId(), chevauchement, null)))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(service.slots(prestation.getId(), demain).slots()).noneMatch(slot -> slot.startsAt().equals(chevauchement));
    }

    @Test
    void datesHorsLimitesEtServicesDesactivesRefusentLesReservations() {
        var prestation = creerService();
        LocalDate demain = LocalDate.now(FUSEAU).plusDays(1);
        assertThatThrownBy(() -> service.slots(prestation.getId(), demain.plusDays(30))).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.book(new CreateAppointmentRequest(prestation.getId(),
                demain.atTime(7, 0).atZone(FUSEAU).toInstant(), null))).isInstanceOf(BusinessRuleException.class);
        prestation.setActive(false);
        services.saveAndFlush(prestation);
        assertThatThrownBy(() -> service.book(new CreateAppointmentRequest(prestation.getId(),
                demain.atTime(9, 0).atZone(FUSEAU).toInstant(), null))).isInstanceOf(BusinessRuleException.class);
    }
}
