package ma.dawri.scheduler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ma.dawri.entity.TicketStatus;
import ma.dawri.event.TurnApproachingEvent;
import ma.dawri.repository.NotificationRepository;
import ma.dawri.repository.PushSubscriptionRepository;
import ma.dawri.service.PushNotificationService;
import ma.dawri.service.push.WebPushClient;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;

@Slf4j
@Component
@EnableAsync
@RequiredArgsConstructor
public class PushNotificationScheduler {
    private final PushSubscriptionRepository abonnements;
    private final NotificationRepository notifications;
    private final PushNotificationService service;
    private final WebPushClient push;
    private final Clock clock;

    /** La diffusion WebSocket ne dépend ni du stockage ni de l'envoi des notifications. */
    @Async
    @EventListener(condition = "@webPushClient.actif()")
    public void tourApprochant(TurnApproachingEvent evenement) {
        programmer(evenement.ticketId());
    }

    @Scheduled(fixedDelay = 15_000)
    public void rattraper() {
        if (!push.actif()) return;
        for (Long id : abonnements.trouverTicketsSansNotification(TicketStatus.WAITING, TurnApproachingEvent.SEUIL,
                PageRequest.of(0, 50))) {
            programmer(id);
        }
    }

    private void programmer(Long id) {
        try {
            service.programmerPourTicket(id);
        } catch (RuntimeException e) {
            log.warn("Impossible de programmer le Web Push du ticket {} ({})", id, e.getClass().getSimpleName());
        }
    }

    @Scheduled(fixedDelay = 5_000)
    public void envoyer() {
        if (!push.actif()) return;
        long debut = System.nanoTime();
        for (Long id : notifications.trouverEnvoisDus(clock.instant(), PageRequest.of(0, 20))) {
            try {
                service.envoyer(id);
            } catch (RuntimeException e) {
                log.warn("Impossible de traiter la notification {} ({})", id, e.getClass().getSimpleName());
            }
            // Le même ordonnanceur exécute les tâches de la file et des rendez-vous.
            if (System.nanoTime() - debut >= 4_000_000_000L) break;
        }
    }
}
