package ma.dawri.dto;

import ma.dawri.entity.Priority;
import ma.dawri.entity.TicketSource;
import ma.dawri.entity.TicketStatus;

import java.time.Instant;

/**
 * Ticket renvoyé au citoyen (création et consultation de son propre ticket).
 * Contient le jeton d'accès : ne jamais l'utiliser pour les écrans publics.
 *
 * @param position             personnes devant le citoyen (null si le ticket n'est plus en attente)
 * @param estimatedWaitSeconds attente estimée en secondes (null tant qu'elle n'est pas calculée)
 * @param counterNumber        guichet où se présenter (null tant que le ticket n'est pas appelé)
 */
public record TicketResponse(
        String number,
        TicketStatus status,
        Priority priority,
        TicketSource source,
        String serviceName,
        String accessToken,
        Integer position,
        Integer estimatedWaitSeconds,
        Integer counterNumber,
        Instant createdAt,
        Instant calledAt
) {
}