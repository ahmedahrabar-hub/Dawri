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
 * @param estimatedWaitSeconds attente estimée MAINTENANT, en secondes (null si plus en attente ou service fermé)
 * @param estimatedWaitLabel   la même attente en texte : « environ 15 à 20 min », « Service momentanément fermé »
 * @param counterNumber        guichet où se présenter (null tant que le ticket n'est pas appelé)
 */
public record TicketResponse(
        String number,
        TicketStatus status,
        Priority priority,
        TicketSource source,
        String serviceName,
        String branchName,
        String accessToken,
        Integer position,
        Integer estimatedWaitSeconds,
        String estimatedWaitLabel,
        Integer counterNumber,
        Instant createdAt,
        Instant calledAt,
        Integer rating
) {
}
