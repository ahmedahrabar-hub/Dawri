package ma.dawri.service;

import ma.dawri.dto.AgentTicketResponse;
import ma.dawri.dto.CreateTicketRequest;
import ma.dawri.dto.TicketResponse;
import ma.dawri.entity.Branch;
import ma.dawri.entity.Counter;
import ma.dawri.entity.Organization;
import ma.dawri.entity.Priority;
import ma.dawri.entity.ServiceType;
import ma.dawri.entity.TicketStatus;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.CounterRepository;
import ma.dawri.repository.OrganizationRepository;
import ma.dawri.repository.ServiceTypeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Les tâches planifiées, appelées directement avec l'heure de notre choix :
 * on ne va pas attendre 5 minutes, ni la fermeture de l'agence.
 */
@SpringBootTest
@ActiveProfiles("test")
class TachesPlanifieesTest {

    @Autowired private TicketService ticketService;
    @Autowired private CounterService counterService;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private BranchRepository branchRepository;
    @Autowired private ServiceTypeRepository serviceTypeRepository;
    @Autowired private CounterRepository counterRepository;

    private Long agenceId;
    private Long serviceId;
    private Long guichetId;

    /** Une agence neuve pour chaque test : un service, un guichet ouvert. */
    @BeforeEach
    void preparer() {
        String suffixe = UUID.randomUUID().toString().substring(0, 8);
        Organization org = organizationRepository.save(new Organization("Test tâches " + suffixe));
        Branch agence = branchRepository.save(new Branch("Agence " + suffixe, null,
                LocalTime.of(0, 0), LocalTime.of(23, 59), org));
        ServiceType service = serviceTypeRepository.save(new ServiceType("Service test", "T", 300, agence));
        Counter guichet = new Counter(1, agence);
        guichet.addService(service);
        guichet.open();
        agenceId = agence.getId();
        serviceId = service.getId();
        guichetId = counterRepository.save(guichet).getId();
    }

    private TicketResponse prendre() {
        return ticketService.create(new CreateTicketRequest(serviceId, Priority.NORMAL, null));
    }

    @Test
    void unTicketAppeleSansReponseDepuis5MinutesPasseAbsentEtLibereLeGuichet() {
        prendre();
        AgentTicketResponse appele = ticketService.callNext(guichetId);

        // 6 minutes plus tard, la tâche passe : limite = maintenant + 6 min − 5 min
        int absents = ticketService.marquerAbsencesAutomatiques(Instant.now().plus(Duration.ofMinutes(1)));

        assertThat(absents).isEqualTo(1);
        assertThat(ticketService.getByToken(tokenDe(appele)).status()).isEqualTo(TicketStatus.NO_SHOW);
        assertThat(counterService.currentTicket(guichetId)).isEmpty();   // le guichet peut appeler le suivant
    }

    @Test
    void unTicketAppeleIlYAMoinsDe5MinutesNEstPasTouche() {
        prendre();
        ticketService.callNext(guichetId);

        int absents = ticketService.marquerAbsencesAutomatiques(Instant.now().minus(Duration.ofMinutes(5)));

        assertThat(absents).isZero();
        assertThat(counterService.currentTicket(guichetId)).isPresent();
    }

    @Test
    void laClotureFaitExpirerLesTicketsJamaisAppeles() {
        TicketResponse enAttente = prendre();
        TicketResponse aussi = prendre();

        int expires = ticketService.cloturerJournee(agenceId, LocalDate.now(ZoneId.of("Africa/Casablanca")));

        assertThat(expires).isEqualTo(2);
        assertThat(ticketService.getByToken(enAttente.accessToken()).status()).isEqualTo(TicketStatus.EXPIRED);
        assertThat(ticketService.getByToken(aussi.accessToken()).status()).isEqualTo(TicketStatus.EXPIRED);
    }

    @Test
    void laClotureDeLaVeilleNeTouchePasLesTicketsDuJour() {
        TicketResponse duJour = prendre();

        int expires = ticketService.cloturerJournee(agenceId, LocalDate.now(ZoneId.of("Africa/Casablanca")).minusDays(1));

        assertThat(expires).isZero();
        assertThat(ticketService.getByToken(duJour.accessToken()).status()).isEqualTo(TicketStatus.WAITING);
    }

    /** L'agent ne voit pas le jeton : on le retrouve par le numéro, unique dans ce service aujourd'hui. */
    @Autowired private ma.dawri.repository.TicketRepository ticketRepository;

    private String tokenDe(AgentTicketResponse ticket) {
        return ticketRepository.findById(ticket.id()).orElseThrow().getAccessToken();
    }
}
