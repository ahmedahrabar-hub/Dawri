package ma.dawri.security;

import ma.dawri.config.SecurityConfig;
import ma.dawri.controller.AgentController;
import ma.dawri.controller.AuthController;
import ma.dawri.controller.BranchController;
import ma.dawri.controller.ClosureController;
import ma.dawri.controller.LiveStatsController;
import ma.dawri.controller.PushNotificationController;
import ma.dawri.controller.StaffController;
import ma.dawri.controller.TicketController;
import ma.dawri.dto.ComptePersonnel;
import ma.dawri.dto.HeatmapResponse;
import ma.dawri.dto.LoginRequest;
import ma.dawri.entity.Role;
import ma.dawri.exception.BranchClosedException;
import ma.dawri.exception.BusinessRuleException;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.service.BranchService;
import ma.dawri.service.AgentWorkspaceService;
import ma.dawri.service.AdminService;
import ma.dawri.controller.AdminController;
import ma.dawri.controller.ActionLogController;
import ma.dawri.controller.AppointmentController;
import ma.dawri.service.AppointmentService;
import ma.dawri.service.ActionLogService;
import ma.dawri.service.CounterService;
import ma.dawri.service.ClosureService;
import ma.dawri.service.LiveStatsService;
import ma.dawri.service.HistoricalStatsService;
import ma.dawri.service.QueueBroadcastService;
import ma.dawri.service.PushNotificationService;
import ma.dawri.service.TicketService;
import ma.dawri.service.UserService;
import ma.dawri.service.push.WebPushClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.LockedException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({AgentController.class, AuthController.class, BranchController.class,
        LiveStatsController.class, StaffController.class, TicketController.class, AdminController.class,
        ActionLogController.class, AppointmentController.class, PushNotificationController.class, ClosureController.class})
@Import({SecurityConfig.class, JwtService.class})
@TestPropertySource(properties = "dawri.jwt.secret=${random.value}${random.value}")
class StaffSecurityTest {

    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwt;
    @MockitoBean private Clock clock;
    @MockitoBean private UserService users;
    @MockitoBean private AgentWorkspaceService agents;
    @MockitoBean private TicketService tickets;
    @MockitoBean private CounterService counters;
    @MockitoBean private QueueBroadcastService files;
    @MockitoBean private BranchService branches;
    @MockitoBean private LiveStatsService stats;
    @MockitoBean private HistoricalStatsService historiques;
    @MockitoBean private AdminService admin;
    @MockitoBean private ActionLogService journal;
    @MockitoBean private AppointmentService appointments;
    @MockitoBean private ClosureService closures;
    @MockitoBean private PushNotificationService notifications;
    @MockitoBean private WebPushClient push;

    @BeforeEach
    void preparer() {
        when(clock.instant()).thenReturn(Instant.parse("2026-11-28T12:00:00Z"));
    }

    @Test
    void leCitoyenConserveLesRoutesExistantesSansJetonPersonnel() throws Exception {
        mvc.perform(get("/api/branches/1/qr")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/tickets/jeton-citoyen")).andExpect(status().isOk());
        mvc.perform(delete("/api/tickets/jeton-citoyen")).andExpect(status().isOk());
        mvc.perform(post("/api/tickets").contentType(MediaType.APPLICATION_JSON).content("{\"serviceTypeId\":1}"))
                .andExpect(status().isCreated());
    }

    @Test
    void laNoteCitoyennePasseParLeLienSecretEtValideLaNoteEntiere() throws Exception {
        String adresse = "/api/tickets/jeton-citoyen/rating";
        mvc.perform(post(adresse).contentType(MediaType.APPLICATION_JSON).content("{\"rating\":4}"))
                .andExpect(status().isOk());
        verify(tickets).rate("jeton-citoyen", 4);
        for (String invalide : List.of("{}", "{\"rating\":0}", "{\"rating\":6}", "{\"rating\":4.5}")) {
            mvc.perform(post(adresse).contentType(MediaType.APPLICATION_JSON).content(invalide))
                    .andExpect(status().isBadRequest());
        }
        when(tickets.rate("jeton-citoyen", 4)).thenThrow(new BusinessRuleException("Ce ticket a déjà été noté"));
        mvc.perform(post(adresse).contentType(MediaType.APPLICATION_JSON).content("{\"rating\":4}"))
                .andExpect(status().isConflict());
        when(tickets.rate("inconnu", 4)).thenThrow(new ResourceNotFoundException("Ticket introuvable"));
        mvc.perform(post("/api/tickets/inconnu/rating").contentType(MediaType.APPLICATION_JSON).content("{\"rating\":4}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void lesNotificationsSActiventAvecLeLienCitoyenSansJetonDuPersonnel() throws Exception {
        when(push.actif()).thenReturn(true);
        when(push.clePublique()).thenReturn("cle-publique");
        mvc.perform(get("/api/push/config")).andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.publicKey").value("cle-publique"))
                .andExpect(jsonPath("$.privateKey").doesNotExist());
        mvc.perform(put("/api/tickets/jeton-citoyen/push-subscription").contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/tickets/jeton-citoyen/push-subscription").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"endpoint":"https://fcm.googleapis.com/push","p256dh":"%s","auth":"%s","language":"ar"}
                                """.formatted("A".repeat(87), "A".repeat(22))))
                .andExpect(status().isNoContent());
        verify(notifications).abonner(eq("jeton-citoyen"), any());
    }

    @Test
    void laReservationRestePubliqueEtLePointageExigeLeRoleAgent() throws Exception {
        mvc.perform(get("/api/appointments/slots").param("serviceTypeId", "1").param("date", "2026-12-01"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/appointments").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serviceTypeId\":1,\"startsAt\":\"2026-12-01T09:00:00Z\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/appointments").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serviceTypeId\":1,\"startsAt\":\"2026-12-01T09:00:00Z\",\"phone\":\"abc\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/appointments/jeton-citoyen")).andExpect(status().isOk());
        mvc.perform(delete("/api/appointments/jeton-citoyen")).andExpect(status().isOk());
        mvc.perform(post("/api/agent/appointments/jeton-citoyen/check-in")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/agent/appointments/jeton-citoyen/check-in")
                        .header(HttpHeaders.AUTHORIZATION, jeton(Role.ADMINISTRATEUR)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/agent/appointments/jeton-citoyen/check-in")
                        .header(HttpHeaders.AUTHORIZATION, jeton(Role.AGENT)))
                .andExpect(status().isOk());
    }

    @Test
    void leJournalEstEnLectureSeulePourResponsableEtAdministrateur() throws Exception {
        mvc.perform(get("/api/action-logs")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/action-logs").header(HttpHeaders.AUTHORIZATION, jeton(Role.AGENT)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/action-logs").header(HttpHeaders.AUTHORIZATION, jeton(Role.RESPONSABLE)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/action-logs/options").header(HttpHeaders.AUTHORIZATION, jeton(Role.ADMINISTRATEUR)))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/action-logs/1").header(HttpHeaders.AUTHORIZATION, jeton(Role.ADMINISTRATEUR)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/action-logs").header(HttpHeaders.AUTHORIZATION, jeton(Role.ADMINISTRATEUR)))
                .andExpect(status().isForbidden());
    }

    @Test
    void administrationEtQrExigentUnAdministrateur() throws Exception {
        mvc.perform(get("/api/admin/branches")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/branches").header(HttpHeaders.AUTHORIZATION, jeton(Role.AGENT)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/branches/1/qr").header(HttpHeaders.AUTHORIZATION, jeton(Role.RESPONSABLE)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/branches/1/qr").header(HttpHeaders.AUTHORIZATION, jeton(Role.ADMINISTRATEUR)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/branches").header(HttpHeaders.AUTHORIZATION, jeton(Role.ADMINISTRATEUR)))
                .andExpect(status().isOk());
    }

    @Test
    void chaqueCalendrierExigeLeBonRoleEtAccepteUniquementLaDesactivation() throws Exception {
        String admin = jeton(Role.ADMINISTRATEUR);
        String responsable = jeton(Role.RESPONSABLE);
        String agent = jeton(Role.AGENT);
        String ferie = "/api/admin/holidays/2026-12-01";
        String fermeture = "/api/responsable/branches/1/closures/2026-12-01";
        mvc.perform(get("/api/admin/holidays")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/holidays").header(HttpHeaders.AUTHORIZATION, responsable))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/responsable/branches").header(HttpHeaders.AUTHORIZATION, agent))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/responsable/branches/1/closures").header(HttpHeaders.AUTHORIZATION, responsable))
                .andExpect(status().isOk());
        mvc.perform(put(ferie).header(HttpHeaders.AUTHORIZATION, admin).contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isBadRequest());
        mvc.perform(put(ferie).header(HttpHeaders.AUTHORIZATION, admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":true}")).andExpect(status().isOk());
        mvc.perform(put(fermeture).header(HttpHeaders.AUTHORIZATION, admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":true}")).andExpect(status().isForbidden());
        mvc.perform(put(fermeture).header(HttpHeaders.AUTHORIZATION, responsable).contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":false}")).andExpect(status().isOk());
        mvc.perform(delete(ferie).header(HttpHeaders.AUTHORIZATION, admin)).andExpect(status().isForbidden());
        mvc.perform(delete(fermeture).header(HttpHeaders.AUTHORIZATION, responsable)).andExpect(status().isForbidden());
    }

    @Test
    void leConflitDeFermetureEstIdentifiableParLesPagesCitoyennes() throws Exception {
        when(tickets.create(any())).thenThrow(new BranchClosedException());
        when(appointments.book(any())).thenThrow(new BranchClosedException());
        mvc.perform(post("/api/tickets").contentType(MediaType.APPLICATION_JSON).content("{\"serviceTypeId\":1}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BRANCH_CLOSED"));
        mvc.perform(post("/api/appointments").contentType(MediaType.APPLICATION_JSON)
                .content("{\"serviceTypeId\":1,\"startsAt\":\"2026-12-01T09:00:00Z\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BRANCH_CLOSED"));
    }

    @Test
    void seulesLesRoutesDeLAgentAcceptentSonJeton() throws Exception {
        mvc.perform(post("/api/counters/1/call-next")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        String agent = jeton(Role.AGENT);
        mvc.perform(post("/api/counters/1/call-next").header(HttpHeaders.AUTHORIZATION, agent))
                .andExpect(status().isOk());
        mvc.perform(get("/api/stats/live").param("branchId", "1").header(HttpHeaders.AUTHORIZATION, agent))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value(403));
        mvc.perform(post("/api/admin/users/1/unlock").header(HttpHeaders.AUTHORIZATION, agent))
                .andExpect(status().isForbidden());
    }

    @Test
    void lesRolesResponsableEtAdministrateurOntDesAccesDistincts() throws Exception {
        String responsable = jeton(Role.RESPONSABLE);
        String administrateur = jeton(Role.ADMINISTRATEUR);
        mvc.perform(get("/api/stats/live").param("branchId", "1").header(HttpHeaders.AUTHORIZATION, responsable))
                .andExpect(status().isOk());
        mvc.perform(post("/api/tickets/1/serve").header(HttpHeaders.AUTHORIZATION, responsable))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/users/1/unlock").header(HttpHeaders.AUTHORIZATION, administrateur))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/admin/users").header(HttpHeaders.AUTHORIZATION, administrateur)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nouveau@dawri.test\",\"password\":\"MotDePasseTest\",\"role\":\"AGENT\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/admin/users")).andExpect(status().isUnauthorized());
    }

    @Test
    void seuleLaCarteAgregeeEstPubliqueEtLeDirectVerifieLAgence() throws Exception {
        String responsable = jeton(Role.RESPONSABLE);
        String agent = jeton(Role.AGENT);
        String admin = jeton(Role.ADMINISTRATEUR);
        LocalDate date = LocalDate.parse("2026-11-25");
        when(historiques.cartePublique(1L, null)).thenReturn(new HeatmapResponse(date, date, List.of()));
        doThrow(new ResourceNotFoundException("Agence introuvable")).when(historiques).verifierAgence(any(), eq(2L));
        mvc.perform(get("/api/stats/live").param("branchId", "2").header(HttpHeaders.AUTHORIZATION, responsable))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/stats/history").param("branchId", "1")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/stats/history").param("branchId", "1").header(HttpHeaders.AUTHORIZATION, agent))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/stats/history").param("branchId", "1").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/stats/history").param("branchId", "1").header(HttpHeaders.AUTHORIZATION, responsable))
                .andExpect(status().isOk());
        mvc.perform(get("/api/stats/heatmap").param("branchId", "1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.weekdays").isArray()).andExpect(jsonPath("$.agents").doesNotExist());
    }

    @Test
    void laConnexionRenvoieUnJetonNonMisEnCacheEtSignaleLeBlocage() throws Exception {
        var compte = new ComptePersonnel(1L, "agent@dawri.test", Role.AGENT, 1L);
        var login = new LoginRequest(compte.email(), "MotDePasseTest");
        when(users.connecter(login)).thenReturn(new UserService.Session(compte, 0))
                .thenThrow(new LockedException("Compte temporairement bloqué"));
        String corps = "{\"email\":\"agent@dawri.test\",\"password\":\"MotDePasseTest\"}";

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isOk()).andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.token").isNotEmpty()).andExpect(jsonPath("$.user.role").value("AGENT"));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().is(423));
    }

    @Test
    void leMotDePasseExigeUneSessionValide() throws Exception {
        String corps = "{\"currentPassword\":\"MotDePasseTest\",\"newPassword\":\"NouveauMotDePasse\"}";
        mvc.perform(patch("/api/auth/password").header(HttpHeaders.AUTHORIZATION, "Bearer invalide")
                        .contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/auth/password").header(HttpHeaders.AUTHORIZATION, jeton(Role.AGENT))
                        .contentType(MediaType.APPLICATION_JSON).content(corps))
                .andExpect(status().isNoContent());
    }

    private String jeton(Role role) {
        long id = role.ordinal() + 1L;
        var compte = new ComptePersonnel(id, "personnel@dawri.test", role, 1L);
        when(users.verifierJeton(id, 0)).thenReturn(Optional.of(compte));
        return "Bearer " + jwt.emettre(new UserService.Session(compte, 0));
    }
}
