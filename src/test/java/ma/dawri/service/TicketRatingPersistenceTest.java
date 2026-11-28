package ma.dawri.service;

import ma.dawri.dto.CreateTicketRequest;
import ma.dawri.dto.TicketResponse;
import ma.dawri.entity.Branch;
import ma.dawri.entity.Counter;
import ma.dawri.entity.Organization;
import ma.dawri.entity.Priority;
import ma.dawri.entity.ServiceType;
import ma.dawri.entity.TicketStatus;
import ma.dawri.exception.BusinessRuleException;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.CounterRepository;
import ma.dawri.repository.OrganizationRepository;
import ma.dawri.repository.ServiceTypeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalTime;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class TicketRatingPersistenceTest {
    @Autowired private TicketService tickets;
    @Autowired private BranchRepository branches;
    @Autowired private ServiceTypeRepository services;
    @Autowired private OrganizationRepository organizations;
    @Autowired private CounterRepository counters;

    private Long serviceId;
    private Long guichetId;

    @BeforeEach
    void preparer() {
        var organisation = organizations.save(new Organization("Notation " + UUID.randomUUID()));
        var agence = branches.save(new Branch("Agence notation", null, LocalTime.of(0, 0), LocalTime.of(23, 59), organisation));
        var service = services.save(new ServiceType("Accueil", "A", 180, agence));
        var guichet = new Counter(1, agence);
        guichet.addService(service);
        guichet.open();
        serviceId = service.getId();
        guichetId = counters.save(guichet).getId();
    }

    @Test
    void seuleUneNoteValideEstConserveePourUnTicketServi() {
        var ticket = tickets.create(new CreateTicketRequest(serviceId, Priority.NORMAL, null));
        assertThat(ticket.rating()).isNull();
        assertThatThrownBy(() -> tickets.rate("jeton-inconnu", 4)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> tickets.rate(ticket.accessToken(), 4)).isInstanceOf(BusinessRuleException.class);
        var appele = tickets.callNext(guichetId);
        assertThatThrownBy(() -> tickets.rate(ticket.accessToken(), 4)).isInstanceOf(BusinessRuleException.class);
        tickets.serve(appele.id());
        assertThatThrownBy(() -> tickets.rate(ticket.accessToken(), 0)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> tickets.rate(ticket.accessToken(), 6)).isInstanceOf(BusinessRuleException.class);

        assertThat(tickets.rate(ticket.accessToken(), 4).rating()).isEqualTo(4);
        assertThatThrownBy(() -> tickets.rate(ticket.accessToken(), 5)).isInstanceOf(BusinessRuleException.class);
        var conserve = tickets.getByToken(ticket.accessToken());
        assertThat(conserve.status()).isEqualTo(TicketStatus.SERVED);
        assertThat(conserve.rating()).isEqualTo(4);
    }

    @Test
    void deuxSoumissionsConcurrentesNePeuventPasRemplacerLaPremiereNote() throws Exception {
        var ticket = tickets.create(new CreateTicketRequest(serviceId, Priority.NORMAL, null));
        tickets.serve(tickets.callNext(guichetId).id());
        var depart = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var premiere = pool.submit(() -> noter(ticket, 1, depart));
            var seconde = pool.submit(() -> noter(ticket, 5, depart));
            depart.countDown();
            int a = premiere.get(10, TimeUnit.SECONDS);
            int b = seconde.get(10, TimeUnit.SECONDS);
            assertThat(new int[]{a, b}).contains(0);
            assertThat(a + b).isIn(1, 5);
            assertThat(tickets.getByToken(ticket.accessToken()).rating()).isEqualTo(a + b);
        }
    }

    private int noter(TicketResponse ticket, int note, CountDownLatch depart) throws InterruptedException {
        depart.await();
        try {
            return tickets.rate(ticket.accessToken(), note).rating();
        } catch (BusinessRuleException e) {
            return 0;
        }
    }
}
