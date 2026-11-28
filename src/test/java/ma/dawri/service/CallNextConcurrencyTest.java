package ma.dawri.service;

import ma.dawri.dto.AgentTicketResponse;
import ma.dawri.dto.CreateTicketRequest;
import ma.dawri.entity.Branch;
import ma.dawri.entity.Counter;
import ma.dawri.entity.Organization;
import ma.dawri.entity.Priority;
import ma.dawri.entity.ServiceType;
import ma.dawri.entity.Ticket;
import ma.dawri.entity.TicketStatus;
import ma.dawri.exception.EmptyQueueException;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.CounterRepository;
import ma.dawri.repository.OrganizationRepository;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Preuve que « appeler le suivant » est sûr en concurrence :
 * 50 agents appellent EN MÊME TEMPS dans une file de 200 tickets.
 * Attendu : chaque ticket est appelé exactement une fois (aucun doublon, aucun oubli).
 *
 * C'est FOR UPDATE SKIP LOCKED (TicketRepository.findNextWaitingForUpdate) qui le garantit :
 * un agent saute les tickets déjà verrouillés par un autre au lieu de les prendre aussi.
 *
 * Le test tourne sur une vraie base MySQL (dawri_test, profil « test ») :
 * le verrouillage de lignes ne peut pas être prouvé avec une base en mémoire.
 */
@SpringBootTest
@ActiveProfiles("test")
class CallNextConcurrencyTest {

    private static final int NB_TICKETS = 200;
    private static final int NB_AGENTS = 50;

    @Autowired private TicketService ticketService;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private BranchRepository branchRepository;
    @Autowired private ServiceTypeRepository serviceTypeRepository;
    @Autowired private CounterRepository counterRepository;
    @Autowired private TicketRepository ticketRepository;

    private Long serviceId;
    private final List<Long> counterIds = new ArrayList<>();

    /** Avant chaque répétition : une agence neuve, 1 service, 50 guichets ouverts et 200 tickets en attente. */
    @BeforeEach
    void preparerLaFile() {
        String suffixe = UUID.randomUUID().toString().substring(0, 8);
        Organization org = organizationRepository.save(new Organization("Test concurrence " + suffixe));
        Branch agence = branchRepository.save(new Branch("Agence " + suffixe, null,
                LocalTime.of(0, 0), LocalTime.of(23, 59), org));
        ServiceType service = serviceTypeRepository.save(new ServiceType("Service test", "C", 300, agence));
        serviceId = service.getId();

        counterIds.clear();
        for (int numero = 1; numero <= NB_AGENTS; numero++) {
            Counter guichet = new Counter(numero, agence);
            guichet.addService(service);
            guichet.open();
            counterIds.add(counterRepository.save(guichet).getId());
        }

        for (int i = 0; i < NB_TICKETS; i++) {
            ticketService.create(new CreateTicketRequest(serviceId, Priority.NORMAL, null));
        }
    }

    @RepeatedTest(value = 10, name = "Répétition {currentRepetition}/{totalRepetitions}")
    void cinquanteAgentsNAppellentJamaisDeuxFoisLeMemeTicket() throws Exception {
        Queue<Long> ticketsAppeles = new ConcurrentLinkedQueue<>();
        CountDownLatch depart = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(NB_AGENTS);

        // Chaque agent : appeler, servir, recommencer… jusqu'à ce que la file soit vide
        List<Future<Integer>> agents = new ArrayList<>();
        for (Long counterId : counterIds) {
            agents.add(pool.submit(() -> {
                depart.await();                       // tous les agents démarrent au même instant
                int servis = 0;
                while (true) {
                    AgentTicketResponse ticket;
                    try {
                        ticket = ticketService.callNext(counterId);
                    } catch (EmptyQueueException fileVide) {
                        return servis;
                    }
                    ticketsAppeles.add(ticket.id());
                    ticketService.serve(ticket.id());
                    servis++;
                }
            }));
        }

        long debut = System.nanoTime();
        depart.countDown();                           // top départ : 50 agents en parallèle
        int agentsActifs = 0;
        for (Future<Integer> agent : agents) {
            if (agent.get(2, TimeUnit.MINUTES) > 0) { // relance ici toute exception inattendue d'un agent
                agentsActifs++;
            }
        }
        long dureeMs = (System.nanoTime() - debut) / 1_000_000;
        pool.shutdown();

        // 1. Aucun doublon : chaque ticket appelé une seule fois
        Set<Long> distincts = new HashSet<>(ticketsAppeles);
        assertThat(ticketsAppeles).hasSize(NB_TICKETS);
        assertThat(distincts).hasSize(NB_TICKETS);

        // 2. Aucun oubli : en base, les 200 tickets du service sont SERVED
        Map<TicketStatus, Long> parStatut = ticketRepository.findAll().stream()
                .filter(t -> t.getServiceType().getId().equals(serviceId))
                .collect(Collectors.groupingBy(Ticket::getStatus, Collectors.counting()));
        assertThat(parStatut).containsExactly(Map.entry(TicketStatus.SERVED, (long) NB_TICKETS));

        // 3. Le travail a bien été réparti entre les agents (vraie concurrence)
        assertThat(agentsActifs).isGreaterThan(1);

        System.out.printf("✅ %d tickets, %d agents en parallèle, %d agents ont servi, 0 doublon, %d ms%n",
                NB_TICKETS, NB_AGENTS, agentsActifs, dureeMs);
    }
}
