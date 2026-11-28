package ma.dawri.service;

import ma.dawri.dto.PushSubscriptionRequest;
import ma.dawri.entity.Branch;
import ma.dawri.entity.Notification;
import ma.dawri.entity.NotificationStatus;
import ma.dawri.entity.Organization;
import ma.dawri.entity.Priority;
import ma.dawri.entity.ServiceType;
import ma.dawri.entity.Ticket;
import ma.dawri.entity.TicketSource;
import ma.dawri.event.TurnApproachingEvent;
import ma.dawri.exception.BusinessRuleException;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.repository.BranchRepository;
import ma.dawri.repository.NotificationRepository;
import ma.dawri.repository.OrganizationRepository;
import ma.dawri.repository.PushSubscriptionRepository;
import ma.dawri.repository.ServiceTypeRepository;
import ma.dawri.repository.TicketRepository;
import ma.dawri.scheduler.PushNotificationScheduler;
import ma.dawri.service.push.WebPushClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class PushNotificationPersistenceTest {
    private static final Instant MAINTENANT = Instant.parse("2026-11-28T12:00:00Z");
    private static final PushSubscriptionRequest DEMANDE = new PushSubscriptionRequest(
            "https://fcm.googleapis.com/fcm/send/test", "cle", "auth", "ar");

    @Autowired private PushNotificationService service;
    @Autowired private PushNotificationScheduler taches;
    @Autowired private ApplicationEventPublisher events;
    @Autowired private TicketRepository tickets;
    @Autowired private OrganizationRepository organizations;
    @Autowired private BranchRepository branches;
    @Autowired private ServiceTypeRepository services;
    @Autowired private PushSubscriptionRepository abonnements;
    @Autowired private NotificationRepository notifications;
    @MockitoBean private WebPushClient push;
    @MockitoBean private Clock clock;

    @BeforeEach
    void preparer() {
        when(clock.instant()).thenReturn(MAINTENANT);
        when(push.actif()).thenReturn(true);
        when(push.abonnementValide(anyString(), anyString(), anyString())).thenReturn(true);
    }

    @Test
    void seulLeLienSecretDUnTicketEnAttentePermetDeSAbonner() {
        Ticket ticket = creerTickets(1).getFirst();
        assertThatThrownBy(() -> service.abonner("lien-inconnu", DEMANDE)).isInstanceOf(ResourceNotFoundException.class);
        ticket.cancel();
        tickets.save(ticket);
        assertThatThrownBy(() -> service.abonner(ticket.getAccessToken(), DEMANDE)).isInstanceOf(BusinessRuleException.class);
        assertThat(abonnements.findByTicketIdAndActiveTrue(ticket.getId())).isEmpty();
    }

    @Test
    void leSeuilDeclencheUnSeulEnvoiParAbonnement() {
        List<Ticket> file = creerTickets(5);
        Ticket dernier = file.getLast();
        service.abonner(dernier.getAccessToken(), DEMANDE);
        service.abonner(dernier.getAccessToken(), DEMANDE);
        Long idAbonnement = abonnement(dernier);
        assertThat(notifications.findBySubscriptionId(idAbonnement)).isEmpty();
        annulerPremier(file);
        events.publishEvent(new TurnApproachingEvent(dernier.getId(), 3));
        await().untilAsserted(() -> assertThat(notification(idAbonnement).getStatus()).isEqualTo(NotificationStatus.PENDING));
        Long id = notification(idAbonnement).getId();
        service.programmerPourTicket(dernier.getId());
        assertThat(notification(idAbonnement).getId()).isEqualTo(id);
    }

    @Test
    void laTacheRetrouveUnEvenementManqueEtReessaieLEnvoi() {
        List<Ticket> file = creerTickets(5);
        Ticket dernier = file.getLast();
        service.abonner(dernier.getAccessToken(), DEMANDE);
        Long idAbonnement = abonnement(dernier);
        annulerPremier(file);
        taches.rattraper();
        Long id = notification(idAbonnement).getId();
        when(push.envoyer(any(), any(), any())).thenReturn(
                new WebPushClient.Resultat(WebPushClient.Etat.A_REESSAYER, MAINTENANT.plusSeconds(30)),
                new WebPushClient.Resultat(WebPushClient.Etat.ENVOYE, null));
        service.envoyer(id);
        assertThat(notification(idAbonnement).getStatus()).isEqualTo(NotificationStatus.FAILED);
        assertThat(notification(idAbonnement).getAttempts()).isEqualTo(1);
        assertThat(notification(idAbonnement).getNextAttemptAt()).isEqualTo(MAINTENANT.plusSeconds(30));
        service.envoyer(id);
        verify(push, times(1)).envoyer(any(), any(), any());
        when(clock.instant()).thenReturn(MAINTENANT.plusSeconds(30));
        service.envoyer(id);
        service.envoyer(id);
        verify(push, times(2)).envoyer(any(), any(), any());
        assertThat(notification(idAbonnement).getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(notification(idAbonnement).getAttempts()).isEqualTo(2);
    }

    @Test
    void unAbonnementExpireEstDesactiveAvecSonHistorique() {
        Ticket ticket = creerTickets(1).getFirst();
        service.abonner(ticket.getAccessToken(), DEMANDE);
        Long idAbonnement = abonnement(ticket);
        when(push.envoyer(any(), any(), any())).thenReturn(new WebPushClient.Resultat(WebPushClient.Etat.EXPIRE, null));
        service.envoyer(notification(idAbonnement).getId());
        assertThat(abonnements.findById(idAbonnement).orElseThrow().isActive()).isFalse();
        assertThat(notification(idAbonnement).getStatus()).isEqualTo(NotificationStatus.DISCARDED);
        assertThat(notification(idAbonnement).getAttempts()).isEqualTo(1);
    }

    @Test
    void laNotificationDevenuePerimeeNestPasEnvoyee() {
        Ticket ticket = creerTickets(1).getFirst();
        service.abonner(ticket.getAccessToken(), DEMANDE);
        Long idAbonnement = abonnement(ticket);
        annulerPremier(List.of(ticket));
        service.envoyer(notification(idAbonnement).getId());
        verify(push, never()).envoyer(any(), any(), any());
        assertThat(notification(idAbonnement).getStatus()).isEqualTo(NotificationStatus.DISCARDED);
        assertThat(notification(idAbonnement).getAttempts()).isZero();
    }

    @Test
    void deuxTachesConcurrentesNEnvoientQuUneFois() throws Exception {
        Ticket ticket = creerTickets(1).getFirst();
        service.abonner(ticket.getAccessToken(), DEMANDE);
        Long idAbonnement = abonnement(ticket);
        Long id = notification(idAbonnement).getId();
        when(push.envoyer(any(), any(), any())).thenReturn(new WebPushClient.Resultat(WebPushClient.Etat.ENVOYE, null));
        CountDownLatch depart = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var premier = pool.submit(() -> {
                depart.await();
                service.envoyer(id);
                return null;
            });
            var second = pool.submit(() -> {
                depart.await();
                service.envoyer(id);
                return null;
            });
            depart.countDown();
            premier.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        }
        verify(push, times(1)).envoyer(any(), any(), any());
        assertThat(notification(idAbonnement).getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(notification(idAbonnement).getAttempts()).isEqualTo(1);
    }

    private List<Ticket> creerTickets(int nombre) {
        var org = organizations.save(new Organization("Push " + UUID.randomUUID()));
        var agence = branches.save(new Branch("Agence Push", "Adresse", LocalTime.of(8, 0), LocalTime.of(17, 0), org));
        var prestation = services.save(new ServiceType("Carte", "P", 180, agence));
        List<Ticket> file = new ArrayList<>();
        for (int i = 1; i <= nombre; i++) {
            file.add(tickets.save(new Ticket("P00" + i, prestation, Priority.NORMAL, TicketSource.EN_LIGNE,
                    null, UUID.randomUUID().toString())));
        }
        return file;
    }

    private void annulerPremier(List<Ticket> file) {
        Ticket premier = file.getFirst();
        premier.cancel();
        tickets.save(premier);
    }

    private Long abonnement(Ticket ticket) {
        var actifs = abonnements.findByTicketIdAndActiveTrue(ticket.getId());
        assertThat(actifs).hasSize(1);
        return actifs.getFirst().getId();
    }

    private Notification notification(Long idAbonnement) {
        return notifications.findBySubscriptionId(idAbonnement).orElseThrow(AssertionError::new);
    }
}
