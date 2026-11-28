package ma.dawri.service;

import lombok.RequiredArgsConstructor;
import ma.dawri.dto.PushSubscriptionRequest;
import ma.dawri.entity.Notification;
import ma.dawri.entity.PushSubscription;
import ma.dawri.entity.Ticket;
import ma.dawri.entity.TicketStatus;
import ma.dawri.event.TurnApproachingEvent;
import ma.dawri.exception.BusinessRuleException;
import ma.dawri.exception.ResourceNotFoundException;
import ma.dawri.repository.NotificationRepository;
import ma.dawri.repository.PushSubscriptionRepository;
import ma.dawri.repository.TicketRepository;
import ma.dawri.service.push.WebPushClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PushNotificationService {
    private final PushSubscriptionRepository abonnements;
    private final NotificationRepository notifications;
    private final TicketRepository tickets;
    private final WebPushClient push;
    private final JsonMapper json;
    private final Clock clock;

    @Transactional
    public void abonner(String jeton, PushSubscriptionRequest demande) {
        if (!push.actif()) throw new BusinessRuleException("Les notifications ne sont pas disponibles");
        if (!push.abonnementValide(demande.endpoint(), demande.p256dh(), demande.auth())) {
            throw new BusinessRuleException("Cet abonnement Web Push est invalide ou non pris en charge");
        }
        Ticket ticket = tickets.findByAccessTokenForUpdate(jeton)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket introuvable"));
        if (ticket.getStatus() != TicketStatus.WAITING) {
            throw new BusinessRuleException("Seul un ticket en attente peut recevoir des notifications");
        }

        String empreinte = empreinte(demande.endpoint());
        PushSubscription abonnement = abonnements.findByTicketIdAndEndpointHash(ticket.getId(), empreinte)
                .orElseGet(() -> abonnements.save(new PushSubscription(ticket, demande.endpoint(), empreinte,
                        demande.p256dh(), demande.auth(), demande.language())));
        boolean reactive = !abonnement.isActive();
        abonnement.activer(demande.p256dh(), demande.auth(), demande.language());
        if (tourApproche(ticket)) programmer(abonnement, reactive);
    }

    @Transactional
    public void programmerPourTicket(Long ticketId) {
        tickets.findByIdForUpdate(ticketId).filter(this::tourApproche).ifPresent(ticket ->
                abonnements.findByTicketIdAndActiveTrue(ticket.getId()).forEach(s -> programmer(s, false)));
    }

    private boolean tourApproche(Ticket ticket) {
        return ticket.getStatus() == TicketStatus.WAITING
                && tickets.countAhead(ticket.getServiceType().getId(), ticket.getQueueRank(), ticket.getId(),
                        TicketStatus.WAITING) <= TurnApproachingEvent.SEUIL;
    }

    private void programmer(PushSubscription abonnement, boolean reactive) {
        Instant maintenant = clock.instant();
        notifications.findBySubscriptionId(abonnement.getId()).ifPresentOrElse(notification -> {
            if (reactive) notification.reprogrammer(maintenant);
        }, () -> notifications.save(new Notification(abonnement, maintenant)));
    }

    @Transactional
    public void envoyer(Long id) {
        if (!push.actif()) return;
        // Le verrou d'abonnement ordonne les envois concurrents et la mise à jour des clés par le navigateur.
        var trouve = notifications.trouverAbonnement(id).flatMap(abonnements::findByIdForUpdate);
        if (trouve.isEmpty()) return;
        PushSubscription abonnement = trouve.get();
        Notification notification = notifications.findById(id).orElseThrow();
        Instant maintenant = clock.instant();
        if (!notification.aEnvoyer(maintenant)) return;

        Ticket ticket = abonnement.getTicket();
        if (!abonnement.isActive() || ticket.getStatus() != TicketStatus.WAITING) {
            notification.abandonner();
            return;
        }
        boolean arabe = "ar".equals(abonnement.getLanguage());
        byte[] message = json.writeValueAsBytes(Map.of(
                "title", arabe ? "دورك يقترب" : "Votre tour approche",
                "body", arabe ? "افتح تذكرتك لمتابعة دورك." : "Ouvrez votre ticket pour suivre la file.",
                "lang", abonnement.getLanguage(),
                "ticket", ticket.getAccessToken(),
                "tag", "dawri-" + id));
        WebPushClient.Resultat resultat = push.envoyer(abonnement, message, maintenant);
        switch (resultat.etat()) {
            case ENVOYE -> notification.markSent();
            case EXPIRE -> {
                abonnement.desactiver();
                notification.markFailed(null);
            }
            case REFUSE -> notification.markFailed(null);
            case A_REESSAYER -> {
                long secondes = Math.min(300, 10L << Math.min(5, notification.getAttempts()));
                Instant prochain = clock.instant().plusSeconds(secondes);
                Instant fournisseur = resultat.reessayerApres();
                notification.markFailed(fournisseur != null && fournisseur.isAfter(prochain) ? fournisseur : prochain);
            }
        }
    }

    private static String empreinte(String endpoint) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(endpoint.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
