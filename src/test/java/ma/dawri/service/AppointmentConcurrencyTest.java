package ma.dawri.service;

import ma.dawri.dto.AppointmentResponse;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.dto.CreateAppointmentRequest;
import ma.dawri.entity.Appointment;
import ma.dawri.entity.Branch;
import ma.dawri.entity.Organization;
import ma.dawri.entity.Role;
import ma.dawri.entity.ServiceType;
import ma.dawri.exception.BusinessRuleException;
import ma.dawri.repository.AppointmentRepository;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.OrganizationRepository;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** Transactions réelles en parallèle : une seule réservation et un seul ticket par rendez-vous. */
@SpringBootTest
@ActiveProfiles("test")
class AppointmentConcurrencyTest {
    @Autowired private AppointmentService service;
    @Autowired private AppointmentRepository appointments;
    @Autowired private OrganizationRepository organizations;
    @Autowired private BranchRepository branches;
    @Autowired private ServiceTypeRepository services;
    @Autowired private TicketRepository tickets;

    private ServiceType creerService() {
        var org = organizations.save(new Organization("Concurrence RDV " + UUID.randomUUID()));
        var branch = branches.save(new Branch("Agence", "Adresse", LocalTime.of(8, 0), LocalTime.of(17, 0), org));
        return services.save(new ServiceType("Carte", "R", 180, branch));
    }

    @RepeatedTest(3)
    void douzeCitoyensNeReserventPasDeuxFoisLeMemeCreneau() throws Exception {
        var prestation = creerService();
        var debut = LocalDate.now(ZoneId.of("Africa/Casablanca")).plusDays(1).atTime(9, 0)
                .atZone(ZoneId.of("Africa/Casablanca")).toInstant();
        var request = new CreateAppointmentRequest(prestation.getId(), debut, null);
        long avant = appointments.count();
        var depart = new CountDownLatch(1);
        var prets = new CountDownLatch(12);
        try (var pool = Executors.newFixedThreadPool(12)) {
            var resultats = new ArrayList<Future<Boolean>>();
            for (int i = 0; i < 12; i++) {
                resultats.add(pool.submit(() -> {
                    prets.countDown();
                    if (!depart.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Départ simultané impossible");
                    try { service.book(request); return true; }
                    catch (BusinessRuleException e) { return false; }
                }));
            }
            assertThat(prets.await(10, TimeUnit.SECONDS)).isTrue();
            depart.countDown();
            int reserves = 0;
            for (var resultat : resultats) if (resultat.get(30, TimeUnit.SECONDS)) reserves++;
            assertThat(reserves).isEqualTo(1);
            assertThat(appointments.count()).isEqualTo(avant + 1);
        } finally { depart.countDown(); }
    }

    @Test
    void huitPointagesConcurrentsNeCreentQuUnTicket() throws Exception {
        var prestation = creerService();
        Instant debut = Instant.now().minusSeconds(60);
        var appointment = appointments.saveAndFlush(new Appointment(prestation, debut, debut.plusSeconds(900),
                null, UUID.randomUUID().toString(), debut.minusSeconds(7200)));
        var agent = new ComptePersonnel(9000L, "agent@dawri.test", Role.AGENT, prestation.getBranch().getOrganization().getId());
        var depart = new CountDownLatch(1);
        long avant = tickets.count();
        try (var pool = Executors.newFixedThreadPool(8)) {
            var resultats = new ArrayList<Future<AppointmentResponse>>();
            for (int i = 0; i < 8; i++) resultats.add(pool.submit(() -> {
                if (!depart.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Départ simultané impossible");
                return service.checkIn(agent, appointment.getAccessToken());
            }));
            depart.countDown();
            var jetons = new HashSet<String>();
            for (var resultat : resultats) jetons.add(resultat.get(30, TimeUnit.SECONDS).ticketAccessToken());
            assertThat(jetons).hasSize(1).doesNotContainNull();
            assertThat(tickets.count()).isEqualTo(avant + 1);
        } finally { depart.countDown(); }
    }
}
