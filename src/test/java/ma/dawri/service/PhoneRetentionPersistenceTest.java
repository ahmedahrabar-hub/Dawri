package ma.dawri.service;

import ma.dawri.dto.ComptePersonnel;
import ma.dawri.entity.Appointment;
import ma.dawri.entity.AppointmentStatus;
import ma.dawri.entity.Branch;
import ma.dawri.entity.Organization;
import ma.dawri.entity.Priority;
import ma.dawri.entity.Role;
import ma.dawri.entity.ServiceType;
import ma.dawri.entity.Ticket;
import ma.dawri.entity.TicketSource;
import ma.dawri.entity.TicketStatus;
import ma.dawri.repository.AppointmentRepository;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.OrganizationRepository;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class PhoneRetentionPersistenceTest {
    private static final Instant MAINTENANT = Instant.parse("2026-11-28T12:00:00Z");
    private static final Instant LIMITE = MAINTENANT.minus(Duration.ofDays(30));
    private static final String TELEPHONE = "0612345678";

    @Autowired private PhoneRetentionService conservation;
    @Autowired private AppointmentService rendezVous;
    @Autowired private TicketRepository tickets;
    @Autowired private AppointmentRepository appointments;
    @Autowired private BranchRepository branches;
    @Autowired private ServiceTypeRepository services;
    @Autowired private OrganizationRepository organizations;
    @Autowired private PlatformTransactionManager transactions;
    @MockitoBean private Clock clock;

    @BeforeEach
    void preparer() {
        when(clock.instant()).thenReturn(MAINTENANT);
    }

    @Test
    void laPurgeEffaceLesTelephonesEchusEtGardeLesEnregistrements() {
        var service = service();
        var ancien = ticket(service, LIMITE.minusSeconds(1));
        var recent = ticket(service, LIMITE.plusSeconds(1));
        var ancienRdv = rendezVous(service, LIMITE, MAINTENANT.plusSeconds(3600));
        var recentRdv = rendezVous(service, LIMITE.plusSeconds(1), MAINTENANT.plusSeconds(7200));
        appointments.save(ancienRdv);
        appointments.save(recentRdv);

        assertThat(conservation.purger()).isEqualTo(2);
        assertThat(conservation.purger()).isZero();
        var conserve = tickets.findByAccessToken(ancien.getAccessToken()).orElseThrow();
        assertThat(conserve.getPhone()).isNull();
        assertThat(conserve.getStatus()).isEqualTo(TicketStatus.WAITING);
        assertThat(conserve.getNumber()).isEqualTo(ancien.getNumber());
        assertThat(tickets.findByAccessToken(recent.getAccessToken()).orElseThrow().getPhone()).isEqualTo(TELEPHONE);
        var reservation = appointments.findByAccessToken(ancienRdv.getAccessToken()).orElseThrow();
        assertThat(reservation.getPhone()).isNull();
        assertThat(reservation.getStatus()).isEqualTo(AppointmentStatus.BOOKED);
        assertThat(reservation.getSlotKey()).isEqualTo(ancienRdv.getSlotKey());
        assertThat(appointments.findByAccessToken(recentRdv.getAccessToken()).orElseThrow().getPhone())
                .isEqualTo(TELEPHONE);
    }

    @Test
    void unNumeroCopieGardeLaDateDeCollecteDuRendezVous() {
        var service = service();
        var ticket = ticket(service, MAINTENANT.minusSeconds(60));
        var reservation = rendezVous(service, LIMITE.minusSeconds(60), MAINTENANT.minusSeconds(60));
        reservation.pointer(ticket, MAINTENANT.minusSeconds(60));
        appointments.save(reservation);

        assertThat(conservation.purger()).isEqualTo(2);
        assertThat(tickets.findByAccessToken(ticket.getAccessToken()).orElseThrow().getPhone()).isNull();
        var pointee = appointments.findByAccessToken(reservation.getAccessToken()).orElseThrow();
        assertThat(pointee.getPhone()).isNull();
        assertThat(pointee.getStatus()).isEqualTo(AppointmentStatus.CHECKED_IN);
        assertThat(pointee.getTicket().getId()).isEqualTo(ticket.getId());
    }

    @Test
    void unPointageNeRecopiePasUnNumeroDejaEchuMemeAvantLaPurge() {
        var service = service();
        var reservation = appointments.save(rendezVous(service, LIMITE, MAINTENANT));
        var agent = new ComptePersonnel(8000L, "agent-purge@dawri.test", Role.AGENT,
                service.getBranch().getOrganization().getId());

        var pointee = rendezVous.checkIn(agent, reservation.getAccessToken());
        assertThat(pointee.status()).isEqualTo(AppointmentStatus.CHECKED_IN);
        assertThat(tickets.findByAccessToken(pointee.ticketAccessToken()).orElseThrow().getPhone()).isNull();
        conservation.purger();
    }

    @Test
    void lesModificationsDeStatutNeReintroduisentPasLesTelephonesEffaces() {
        var service = service();
        var ticket = ticket(service, LIMITE);
        var reservation = appointments.save(rendezVous(service, LIMITE, MAINTENANT.plusSeconds(7200)));
        var lecture = new TransactionTemplate(transactions);
        var purge = new TransactionTemplate(transactions);
        purge.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        lecture.executeWithoutResult(transaction -> {
            var ticketAvantPurge = tickets.findById(ticket.getId()).orElseThrow();
            var rendezVousAvantPurge = appointments.findById(reservation.getId()).orElseThrow();
            assertThat(ticketAvantPurge.getPhone()).isEqualTo(TELEPHONE);
            assertThat(rendezVousAvantPurge.getPhone()).isEqualTo(TELEPHONE);
            purge.executeWithoutResult(nouvelleTransaction -> conservation.purger());
            ticketAvantPurge.cancel();
            rendezVousAvantPurge.annuler(MAINTENANT);
        });

        var conserve = tickets.findById(ticket.getId()).orElseThrow();
        var conservee = appointments.findById(reservation.getId()).orElseThrow();
        assertThat(conserve.getStatus()).isEqualTo(TicketStatus.CANCELLED);
        assertThat(conservee.getStatus()).isEqualTo(AppointmentStatus.CANCELLED);
        assertThat(conserve.getPhone()).isNull();
        assertThat(conservee.getPhone()).isNull();
    }

    private ServiceType service() {
        var org = organizations.save(new Organization("Conservation " + UUID.randomUUID()));
        var agence = branches.save(new Branch("Agence conservation", null, LocalTime.of(8, 0), LocalTime.of(17, 0), org));
        return services.save(new ServiceType("Accueil", "A", 180, agence));
    }

    private Ticket ticket(ServiceType service, Instant creation) {
        String token = UUID.randomUUID().toString();
        var ticket = new Ticket(token.substring(0, 8), service, Priority.NORMAL, TicketSource.EN_LIGNE, TELEPHONE, token);
        ReflectionTestUtils.setField(ticket, "createdAt", creation);
        return tickets.save(ticket);
    }

    private Appointment rendezVous(ServiceType service, Instant creation, Instant debut) {
        return new Appointment(service, debut, debut.plusSeconds(900), TELEPHONE, UUID.randomUUID().toString(), creation);
    }
}
