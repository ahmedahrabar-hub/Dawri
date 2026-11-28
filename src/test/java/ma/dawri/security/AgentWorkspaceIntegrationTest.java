package ma.dawri.security;

import ma.dawri.dto.ComptePersonnel;
import ma.dawri.dto.CreateTicketRequest;
import ma.dawri.entity.ActionType;
import ma.dawri.entity.Agent;
import ma.dawri.entity.Appointment;
import ma.dawri.entity.AppointmentStatus;
import ma.dawri.entity.Branch;
import ma.dawri.entity.Counter;
import ma.dawri.entity.CounterStatus;
import ma.dawri.entity.Organization;
import ma.dawri.entity.Priority;
import ma.dawri.entity.Role;
import ma.dawri.entity.ServiceType;
import ma.dawri.entity.TicketSource;
import ma.dawri.entity.TicketStatus;
import ma.dawri.repository.AppointmentRepository;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.CounterRepository;
import ma.dawri.repository.OrganizationRepository;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import ma.dawri.repository.UserRepository;
import ma.dawri.service.ActionLogService;
import ma.dawri.service.AdminService;
import ma.dawri.service.ClosureService;
import ma.dawri.service.TicketService;
import ma.dawri.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AgentWorkspaceIntegrationTest {
    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwt;
    @Autowired private UserRepository users;
    @Autowired private OrganizationRepository organizations;
    @Autowired private BranchRepository branches;
    @Autowired private ServiceTypeRepository services;
    @Autowired private CounterRepository counters;
    @Autowired private TicketRepository tickets;
    @Autowired private AppointmentRepository appointments;
    @Autowired private TicketService file;
    @Autowired private AdminService administration;
    @Autowired private ClosureService calendrier;
    @Autowired private ActionLogService journal;

    private Organization organisation;
    private Branch agence;
    private ServiceType accueil;
    private ServiceType autreService;
    private Counter premier;
    private Counter second;
    private Agent agent;

    @BeforeEach
    void preparer() {
        organisation = organizations.save(new Organization("Intégration " + UUID.randomUUID()));
        agence = branche();
        accueil = services.save(new ServiceType("Accueil", "A", 180, agence));
        autreService = services.save(new ServiceType("Autre", "B", 180, agence));
        premier = guichet(1, accueil);
        second = guichet(2, autreService);
        agent = agent(premier);
    }

    @Test
    void lesRoutesNeDonnentAccesQuAuGuichetEtAuxServicesAffectes() throws Exception {
        String autorisation = jeton(agent);
        mvc.perform(get("/api/agent/counter")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/agent/counter").header(HttpHeaders.AUTHORIZATION, autorisation))
                .andExpect(status().isOk()).andExpect(jsonPath("$.branchId").value(agence.getId()))
                .andExpect(jsonPath("$.counter.id").value(premier.getId()))
                .andExpect(jsonPath("$.serviceIds[0]").value(accueil.getId()));
        mvc.perform(get("/api/branches/{id}/counters", agence.getId()).header(HttpHeaders.AUTHORIZATION, autorisation))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(premier.getId()));
        mvc.perform(get("/api/counters/{id}/current", premier.getId()).header(HttpHeaders.AUTHORIZATION, autorisation))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/counters/{id}/current", second.getId()).header(HttpHeaders.AUTHORIZATION, autorisation))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/counters/{id}/close", second.getId()).header(HttpHeaders.AUTHORIZATION, autorisation))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/counters/{id}/call-next", second.getId()).header(HttpHeaders.AUTHORIZATION, autorisation))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/services/{id}/queue", autreService.getId()).header(HttpHeaders.AUTHORIZATION, autorisation))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/services/{id}/queue", accueil.getId()).header(HttpHeaders.AUTHORIZATION, autorisation))
                .andExpect(status().isOk());
        assertThat(users.agentAutorisePourFile(agent.getId(), organisation.getId(), accueil.getId())).isTrue();
        assertThat(users.agentAutorisePourFile(agent.getId(), organisation.getId(), autreService.getId())).isFalse();
        assertThat(counters.findById(second.getId()).orElseThrow().getStatus()).isEqualTo(CounterStatus.OPEN);
    }

    @Test
    void unChangementDAffectationPrendEffetAvecLeMemeJeton() throws Exception {
        String autorisation = jeton(agent);
        administration.affecter(admin(), agent.getId(), second.getId());
        mvc.perform(get("/api/agent/counter").header(HttpHeaders.AUTHORIZATION, autorisation))
                .andExpect(status().isOk()).andExpect(jsonPath("$.counter.id").value(second.getId()));
        mvc.perform(post("/api/counters/{id}/pause", premier.getId()).header(HttpHeaders.AUTHORIZATION, autorisation))
                .andExpect(status().isForbidden());
        assertThat(users.agentAutorisePourFile(agent.getId(), organisation.getId(), accueil.getId())).isFalse();
        assertThat(users.agentAutorisePourFile(agent.getId(), organisation.getId(), autreService.getId())).isTrue();
        administration.affecter(admin(), agent.getId(), null);
        mvc.perform(get("/api/agent/counter").header(HttpHeaders.AUTHORIZATION, autorisation))
                .andExpect(status().isConflict());
    }

    @Test
    void seulLAgentDuGuichetPeutTraiterLeTicketEtLeJournalConserveSonIdentite() throws Exception {
        var citoyen = file.create(new CreateTicketRequest(accueil.getId(), Priority.NORMAL, null));
        mvc.perform(post("/api/counters/{id}/call-next", premier.getId()).header(HttpHeaders.AUTHORIZATION, jeton(agent)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.number").value(citoyen.number()));
        var appele = tickets.findByAccessToken(citoyen.accessToken()).orElseThrow();
        String intrus = jeton(agent(second));
        for (String action : new String[]{"serve", "no-show", "recall"}) {
            mvc.perform(post("/api/tickets/{id}/{action}", appele.getId(), action).header(HttpHeaders.AUTHORIZATION, intrus))
                    .andExpect(status().isNotFound());
        }
        mvc.perform(post("/api/tickets/{id}/transfer", appele.getId()).header(HttpHeaders.AUTHORIZATION, intrus)
                        .contentType(MediaType.APPLICATION_JSON).content(demande(autreService.getId())))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/tickets/{id}/serve", appele.getId()).header(HttpHeaders.AUTHORIZATION, jeton(agent)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SERVED"));
        assertThat(tickets.findById(appele.getId()).orElseThrow().getServedBy().getId()).isEqualTo(agent.getId());
        assertThat(journal.rechercher(admin(), agence.getId(), agent.getId(), ActionType.SERVI, null, null, 0).content())
                .singleElement().satisfies(entree -> assertThat(entree.targetId()).isEqualTo(appele.getId()));
    }

    @Test
    void leTicketGuichetEstAttribueAuBonServiceEtNeContientPasLeJetonCitoyen() throws Exception {
        String autorisation = jeton(agent);
        mvc.perform(post("/api/agent/tickets").contentType(MediaType.APPLICATION_JSON).content(demande(accueil.getId())))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/agent/tickets").header(HttpHeaders.AUTHORIZATION, autorisation)
                        .contentType(MediaType.APPLICATION_JSON).content(demande(autreService.getId())))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/agent/tickets").header(HttpHeaders.AUTHORIZATION, autorisation)
                        .contentType(MediaType.APPLICATION_JSON).content(demande(accueil.getId())))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.source").value("GUICHET"))
                .andExpect(jsonPath("$.accessToken").doesNotExist());
        assertThat(tickets.findByServiceTypeIdAndStatusOrderByQueueRankAscIdAsc(accueil.getId(), TicketStatus.WAITING))
                .singleElement().satisfies(ticket -> {
                    assertThat(ticket.getSource()).isEqualTo(TicketSource.GUICHET);
                    assertThat(ticket.getPhone()).isNull();
                    assertThat(ticket.getCounter()).isNull();
                });
        assertThat(journal.rechercher(admin(), agence.getId(), agent.getId(), ActionType.CREATION, null, null, 0).content())
                .singleElement().satisfies(entree -> assertThat(entree.details()).isEqualTo("Source GUICHET"));
        mvc.perform(post("/api/tickets").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serviceTypeId\":" + accueil.getId() + ",\"source\":\"GUICHET\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.source").value("EN_LIGNE"));
    }

    @Test
    void laCreationAuGuichetRefuseLesGuichetsFermesEtLesJoursFeries() throws Exception {
        String autorisation = jeton(agent);
        mvc.perform(post("/api/counters/{id}/close", premier.getId()).header(HttpHeaders.AUTHORIZATION, autorisation))
                .andExpect(status().isOk());
        mvc.perform(post("/api/agent/tickets").header(HttpHeaders.AUTHORIZATION, autorisation)
                        .contentType(MediaType.APPLICATION_JSON).content(demande(accueil.getId())))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/counters/{id}/open", premier.getId()).header(HttpHeaders.AUTHORIZATION, autorisation))
                .andExpect(status().isOk());
        calendrier.enregistrerJourFerie(admin(), LocalDate.now(ZoneId.of("Africa/Casablanca")), true);
        mvc.perform(post("/api/agent/tickets").header(HttpHeaders.AUTHORIZATION, autorisation)
                        .contentType(MediaType.APPLICATION_JSON).content(demande(accueil.getId())))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BRANCH_CLOSED"));
    }

    @Test
    void lePointageEstLimiteALAgenceDuGuichetAffecte() throws Exception {
        var voisine = branche();
        var serviceVoisin = services.save(new ServiceType("Accueil", "A", 180, voisine));
        var voisin = rendezVous(serviceVoisin);
        var local = rendezVous(accueil);
        String autorisation = jeton(agent);
        mvc.perform(post("/api/agent/appointments/{token}/check-in", voisin.getAccessToken())
                        .header(HttpHeaders.AUTHORIZATION, autorisation)).andExpect(status().isNotFound());
        mvc.perform(post("/api/agent/appointments/{token}/check-in", local.getAccessToken())
                        .header(HttpHeaders.AUTHORIZATION, autorisation)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHECKED_IN"));
        assertThat(appointments.findById(voisin.getId()).orElseThrow().getStatus()).isEqualTo(AppointmentStatus.BOOKED);
    }

    private Branch branche() {
        return branches.save(new Branch("Agence " + UUID.randomUUID(), null, LocalTime.MIN, LocalTime.of(23, 59), organisation));
    }

    private Counter guichet(int numero, ServiceType service) {
        var counter = new Counter(numero, agence);
        counter.addService(service);
        counter.open();
        return counters.save(counter);
    }

    private Agent agent(Counter counter) {
        var titulaire = new Agent("agent-" + UUID.randomUUID() + "@dawri.test", "hash-inutilise", organisation);
        titulaire.setCounter(counter);
        return users.save(titulaire);
    }

    private String jeton(Agent titulaire) {
        return "Bearer " + jwt.emettre(new UserService.Session(ComptePersonnel.of(titulaire), titulaire.getVersionJeton()));
    }

    private ComptePersonnel admin() {
        return new ComptePersonnel(9000L, "admin@dawri.test", Role.ADMINISTRATEUR, organisation.getId());
    }

    private Appointment rendezVous(ServiceType service) {
        var maintenant = Instant.now();
        return appointments.save(new Appointment(service, maintenant, maintenant.plusSeconds(900), null,
                UUID.randomUUID().toString(), maintenant.minusSeconds(3600)));
    }

    private String demande(Long serviceId) {
        return "{\"serviceTypeId\":" + serviceId + "}";
    }
}
